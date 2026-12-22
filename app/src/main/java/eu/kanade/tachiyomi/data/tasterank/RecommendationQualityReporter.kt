package eu.kanade.tachiyomi.data.tasterank

import tachiyomi.domain.tasterank.service.RecommendationExposure
import tachiyomi.domain.tasterank.service.RecommendationOutcome
import tachiyomi.domain.tasterank.service.RecommendationOutcomeKind
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator
import tachiyomi.domain.tasterank.service.RecommendationQualitySnapshot
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.repository.YtieEventRepository

/**
 * On-demand reader that turns already-recorded YTIE recommendation events into
 * exposure-based quality snapshots.
 *
 * It deliberately adds no worker, dashboard, or extra data collection: the events are
 * the ones the production pipeline already persists, and evaluation only runs when a
 * caller asks for a report. Unobserved anime never appear as exposures or negatives.
 *
 * Because [YtieEventRepository.getEventsByType] is bounded, [limitPerType] caps how many
 * recent events of each type participate. A window narrower than that cap is evaluated
 * from the most recent matching events only; widen the limit for long-horizon reports.
 */
class RecommendationQualityReporter(
    private val repository: YtieEventRepository,
    private val evaluator: RecommendationQualityEvaluator = RecommendationQualityEvaluator(),
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    data class Report(
        val generatedAtUtcMs: Long,
        val exposureEventsRead: Int,
        val outcomeEventsRead: Int,
        val snapshots: List<RecommendationQualitySnapshot>,
    )

    suspend fun report(
        windowStartUtcMs: Long = Long.MIN_VALUE,
        windowEndUtcMs: Long = Long.MAX_VALUE,
        chronologicalBucketMs: Long? = null,
        limitPerType: Int = DEFAULT_LIMIT_PER_TYPE,
    ): Report = reportForWindow(
        windowStartUtcMs = windowStartUtcMs,
        windowEndUtcMs = windowEndUtcMs,
        chronologicalBucketMs = chronologicalBucketMs,
        limitPerType = limitPerType,
    )

    /** Convenience wrapper for a trailing window ending now. */
    suspend fun recentReport(
        days: Int = 7,
        chronologicalBucketMs: Long? = DAY_MS,
        limitPerType: Int = DEFAULT_LIMIT_PER_TYPE,
    ): Report {
        val end = nowUtcMs()
        val start = end - days.coerceAtLeast(1) * DAY_MS
        return reportForWindow(start, end, chronologicalBucketMs, limitPerType)
    }

    private suspend fun reportForWindow(
        windowStartUtcMs: Long,
        windowEndUtcMs: Long,
        chronologicalBucketMs: Long?,
        limitPerType: Int,
    ): Report {
        val listGeneratedEvents = read(YtieEventType.RECOMMENDATION_LIST_GENERATED, limitPerType)
        val impressionEvents = read(YtieEventType.RECOMMENDATION_IMPRESSION, limitPerType)
        val selectedEvents = read(YtieEventType.RECOMMENDATION_SELECTED, limitPerType)
        val dismissedEvents = read(YtieEventType.RECOMMENDATION_DISMISSED, limitPerType)
        val playbackStartedEvents = read(YtieEventType.PLAYBACK_STARTED, limitPerType)
        val completedEvents = read(YtieEventType.EPISODE_COMPLETED, limitPerType)

        val requestPersonalization = buildMap {
            listGeneratedEvents.forEach { ev ->
                val rec = ev.payload as? YtieEventPayload.Recommendation ?: return@forEach
                val personalized = rec.isPersonalized ?: return@forEach
                if (rec.recommendationRequestId.isNotBlank()) {
                    put(rec.recommendationRequestId, personalized)
                }
            }
        }

        val exposures = impressionEvents.mapNotNull { it.toExposure(requestPersonalization) }
        val exposedKeys = exposures.mapTo(HashSet()) { it.itemKey }

        val outcomes = buildList {
            selectedEvents.forEach { event ->
                event.toOutcome(RecommendationOutcomeKind.SELECTED, exposedKeys)?.let(::add)
            }
            dismissedEvents.forEach { event ->
                event.toOutcome(RecommendationOutcomeKind.DISMISSED, exposedKeys)?.let(::add)
            }
            playbackStartedEvents.forEach { event ->
                event.toPlaybackOutcome(RecommendationOutcomeKind.PLAYBACK_STARTED, exposedKeys)?.let(::add)
            }
            completedEvents.forEach { event ->
                event.toPlaybackOutcome(RecommendationOutcomeKind.EPISODE_COMPLETED, exposedKeys)?.let(::add)
            }
        }

        val snapshots = evaluator.evaluate(
            exposures = exposures,
            outcomes = outcomes,
            windowStartUtcMs = windowStartUtcMs,
            windowEndUtcMs = windowEndUtcMs,
            bucketSizeMs = chronologicalBucketMs,
        )

        return Report(
            generatedAtUtcMs = nowUtcMs(),
            exposureEventsRead = impressionEvents.size,
            outcomeEventsRead = selectedEvents.size +
                dismissedEvents.size +
                playbackStartedEvents.size +
                completedEvents.size,
            snapshots = snapshots,
        )
    }

    private suspend fun read(type: YtieEventType, limit: Int): List<YtieEventEnvelope> =
        runCatching { repository.getEventsByType(type, limit) }.getOrDefault(emptyList())

    private fun YtieEventEnvelope.toExposure(
        requestPersonalization: Map<String, Boolean>,
    ): RecommendationExposure? {
        val recommendation = payload as? YtieEventPayload.Recommendation ?: return null
        val position = recommendation.positionIndex ?: return null
        val itemKey = canonicalAnimeKey ?: recommendation.candidateId?.let { "candidate:$it" } ?: return null
        val requestId = recommendation.recommendationRequestId.ifBlank {
            RecommendationQualityEvaluator.UNATTRIBUTED_REQUEST
        }
        return RecommendationExposure(
            requestId = requestId,
            itemKey = itemKey,
            positionIndex = position,
            shownAtUtcMs = occurredAtUtcMs,
            algorithmVersion = recommendation.algorithmVersion ?: DEFAULT_ALGORITHM_VERSION,
            profileRevision = recommendation.profileRevision ?: 0L,
            context = recommendation.recommendationContext ?: originScreen,
            isPersonalized = recommendation.isPersonalized ?: requestPersonalization[requestId] ?: false,
            screen = originScreen,
        )
    }

    private fun YtieEventEnvelope.toOutcome(
        kind: RecommendationOutcomeKind,
        exposedKeys: Set<String>,
    ): RecommendationOutcome? {
        val recommendation = payload as? YtieEventPayload.Recommendation ?: return null
        val itemKey = canonicalAnimeKey ?: recommendation.candidateId?.let { "candidate:$it" } ?: return null
        if (itemKey !in exposedKeys) return null
        val requestId = recommendation.recommendationRequestId
            .takeIf { it.isNotBlank() && it != RecommendationQualityEvaluator.UNATTRIBUTED_REQUEST }
        return RecommendationOutcome(
            itemKey = itemKey,
            kind = kind,
            occurredAtUtcMs = occurredAtUtcMs,
            requestId = requestId,
        )
    }

    /**
     * Playback and completion events carry no recommendation request id, so they are
     * attributed to the closest preceding exposure of the same anime inside the window.
     */
    private fun YtieEventEnvelope.toPlaybackOutcome(
        kind: RecommendationOutcomeKind,
        exposedKeys: Set<String>,
    ): RecommendationOutcome? {
        val itemKey = canonicalAnimeKey ?: return null
        if (itemKey !in exposedKeys) return null
        return RecommendationOutcome(
            itemKey = itemKey,
            kind = kind,
            occurredAtUtcMs = occurredAtUtcMs,
            requestId = null,
        )
    }

    companion object {
        const val DEFAULT_LIMIT_PER_TYPE: Int = 2000
        const val DAY_MS: Long = 24 * 60 * 60 * 1000L
        const val DEFAULT_ALGORITHM_VERSION: String = "unknown"
    }
}
