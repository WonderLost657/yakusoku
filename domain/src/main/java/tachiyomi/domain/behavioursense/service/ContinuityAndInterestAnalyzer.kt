package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.PersonalBehaviouralBaseline
import tachiyomi.domain.behavioursense.model.RecurringInterestAnalysis
import tachiyomi.domain.behavioursense.model.TemporalPatternKind
import tachiyomi.domain.behavioursense.model.ViewingContinuityAnalysis
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventType

/**
 * Evaluates viewing continuity and long-term recurring discovery interest.
 *
 * Normalizes against available episodes (never penalizing airing shows for
 * unreleased episodes), avoids treating inactivity as dislike, and never treats
 * rapid bingeing as inherently superior to spaced viewing.
 */
class ContinuityAndInterestAnalyzer(
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun analyzeContinuity(
        canonicalAnimeKey: String,
        animeFeatures: AnimeBehaviouralFeatures?,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
        contentProfile: AnimeContentProfile? = null,
        episodeNumbersByKey: Map<String, Double> = emptyMap(),
        isCurrentlyAiring: Boolean = false,
        availableEpisodesCount: Int = 0,
        baseline: PersonalBehaviouralBaseline? = null,
        hasUserCorrection: Boolean = false,
    ): ViewingContinuityAnalysis {
        val nonImportedSessions = sessions.filter { !it.isImported }.sortedBy { it.startedAtUtcMs }
        val nonImportedTimelines = timelines.filter { !it.isImported }

        val startedEps = maxOf(
            animeFeatures?.episodesStarted ?: 0,
            nonImportedTimelines.map { it.episodeKey }.distinct().size,
            timelines.map { it.episodeKey }.distinct().size,
        )
        val completedEps = maxOf(
            animeFeatures?.episodesCompleted ?: 0,
            nonImportedTimelines.filter { it.completed }.map { it.episodeKey }.distinct().size,
            timelines.filter { it.completed }.map { it.episodeKey }.distinct().size,
        )

        val inferredAvailable = when {
            availableEpisodesCount > 0 -> availableEpisodesCount
            isCurrentlyAiring -> maxOf(startedEps, completedEps, 1)
            contentProfile?.episodeCount != null && contentProfile.episodeCount > 0 -> contentProfile.episodeCount
            else -> maxOf(startedEps, completedEps, 1)
        }
        val completionFraction = (completedEps.toFloat() / inferredAvailable.toFloat()).coerceIn(0f, 1f)

        // Sequential vs non-sequential viewing order
        val orderedEpNumbers = nonImportedSessions
            .mapNotNull { episodeNumbersByKey[it.episodeKey] }
        val sequentialRatio = if (orderedEpNumbers.size >= 2) {
            var monotonicPairs = 0
            for (i in 1 until orderedEpNumbers.size) {
                if (orderedEpNumbers[i] >= orderedEpNumbers[i - 1]) monotonicPairs++
            }
            (monotonicPairs.toFloat() / (orderedEpNumbers.size - 1).toFloat()).coerceIn(0f, 1f)
        } else {
            1.0f
        }

        // Inter-episode intervals & gaps
        val firstSessionByEp = nonImportedSessions
            .groupBy { it.episodeKey }
            .values
            .mapNotNull { eps -> eps.minOfOrNull { it.startedAtUtcMs } }
            .filter { it > 0L }
            .sorted()
        val interEpDiffs = (1 until firstSessionByEp.size)
            .map { (firstSessionByEp[it] - firstSessionByEp[it - 1]).coerceAtLeast(0L) }
            .filter { it > 0L }
        val medianInterEpMs = if (interEpDiffs.isNotEmpty()) {
            val s = interEpDiffs.sorted()
            s[s.size / 2]
        } else {
            null
        }

        val sessionGaps = (1 until nonImportedSessions.size).map { idx ->
            val prevEnd = nonImportedSessions[idx - 1].endedAtUtcMs ?: nonImportedSessions[idx - 1].startedAtUtcMs
            (nonImportedSessions[idx].startedAtUtcMs - prevEnd).coerceAtLeast(0L)
        }
        val maxGapMs = sessionGaps.maxOrNull()
        val returnedAfterProlonged = sessionGaps.any { it >= PROLONGED_INACTIVITY_MS }

        val resumptions = nonImportedTimelines.count { it.sessionCount > 1 }
        val formatKey = contentProfile?.format?.uppercase()
        val baselineInterEpMs = formatKey?.let { baseline?.formatBaselines?.get(it)?.interEpisodeIntervalMs?.median }
            ?: baseline?.interEpisodeIntervalMs?.median
        val paceRatio = if (medianInterEpMs != null && baselineInterEpMs != null && baselineInterEpMs > 0.0) {
            (medianInterEpMs.toDouble() / baselineInterEpMs).toFloat().coerceIn(0.05f, 20f)
        } else {
            null
        }

        val lastActivityMs = animeFeatures?.lastInteractionUtcMs
            ?: nonImportedSessions.lastOrNull()?.let { it.endedAtUtcMs ?: it.startedAtUtcMs }
            ?: 0L
        val ageMs = if (lastActivityMs > 0L) (nowUtcMs() - lastActivityMs).coerceAtLeast(0L) else 0L
        val firstActivityMs = animeFeatures?.firstInteractionUtcMs
            ?: nonImportedSessions.firstOrNull()?.startedAtUtcMs
            ?: lastActivityMs
        val spanMs = (lastActivityMs - firstActivityMs).coerceAtLeast(0L)

        val temporalPattern = when {
            animeFeatures?.explicitReaction != null ||
                animeFeatures?.isFavorite == true ||
                animeFeatures?.explicitRatingNormalized != null ->
                TemporalPatternKind.EXPLICIT_ENDURING
            hasUserCorrection -> TemporalPatternKind.CHANGED_PREFERENCE
            returnedAfterProlonged -> TemporalPatternKind.RETURNING_INTEREST
            spanMs >= LONG_TERM_SPAN_MS && (completedEps >= 2 || (animeFeatures?.detailsVisitCount ?: 0) >= 3) ->
                TemporalPatternKind.LONG_TERM_RECURRING
            ageMs >= HISTORICAL_AGE_MS && startedEps > 0 -> TemporalPatternKind.HISTORICAL_PREFERENCE
            startedEps <= 1 && completedEps == 0 && nonImportedSessions.size <= 1 ->
                TemporalPatternKind.TEMPORARY_EXPLORATION
            else -> TemporalPatternKind.RECENT_INTEREST
        }

        val incompletePenalty = if (nonImportedTimelines.any { it.isIncomplete }) 0.80f else 1.0f
        val baseConfidence = when {
            nonImportedSessions.isEmpty() && timelines.any { it.isImported } -> 0.35f
            nonImportedSessions.isEmpty() -> 0.15f
            else -> (0.35f + (startedEps.coerceAtMost(6) * 0.08f) + (completedEps.coerceAtMost(4) * 0.04f))
                .coerceIn(0.25f, 0.90f)
        }

        return ViewingContinuityAnalysis(
            canonicalAnimeKey = canonicalAnimeKey,
            availableEpisodes = inferredAvailable,
            isCurrentlyAiring = isCurrentlyAiring,
            episodesStarted = startedEps,
            episodesCompleted = completedEps,
            completionFractionOfAvailable = completionFraction,
            sequentialOrderRatio = sequentialRatio,
            medianInterEpisodeMs = medianInterEpMs,
            maxGapMs = maxGapMs,
            resumptionCount = resumptions,
            returnedAfterProlongedInactivity = returnedAfterProlonged,
            paceRatioVsPersonalBaseline = paceRatio,
            continuityConfidence = (baseConfidence * incompletePenalty).coerceIn(0.05f, 0.92f),
            temporalPattern = temporalPattern,
        )
    }

    fun analyzeRecurringInterest(
        canonicalAnimeKey: String,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
    ): RecurringInterestAnalysis {
        val userEvents = events.filter { !it.isImported }
        val userSessions = sessions.filter { !it.isImported }
        val timestamps = (userEvents.map { it.occurredAtUtcMs } + userSessions.map { it.startedAtUtcMs })
            .filter { it > 0L }
            .sorted()
        val distinctDays = timestamps.map { it / 86_400_000L }.distinct().size
        val revisitCount = userEvents.count { it.eventType == YtieEventType.DETAILS_VISIT_START }
        val searchRecurrence = userEvents
            .filter { it.eventType == YtieEventType.SEARCH_RESULT_SELECTED }
            .map { it.appSessionId }
            .distinct()
            .size
        val spanDays = if (timestamps.size >= 2) {
            (timestamps.last() - timestamps.first()).toDouble() / 86_400_000.0
        } else {
            0.0
        }
        val convertedToPlayback = userSessions.any { it.activeWatchMs >= 30_000L }
        val sustained = (distinctDays >= 2 && (revisitCount >= 2 || searchRecurrence >= 2 || convertedToPlayback)) ||
            (searchRecurrence >= 3 && spanDays >= 1.0)

        val confidence = when {
            !sustained && revisitCount <= 1 && searchRecurrence <= 1 -> 0.25f
            sustained && spanDays >= 3.0 -> 0.80f
            sustained -> 0.68f
            else -> 0.45f
        }

        return RecurringInterestAnalysis(
            canonicalAnimeKey = canonicalAnimeKey,
            distinctVisitDays = distinctDays,
            revisitCount = revisitCount,
            searchRecurrenceCount = searchRecurrence,
            spanDays = spanDays,
            isSustainedRecurringInterest = sustained,
            convertedToPlayback = convertedToPlayback,
            confidence = confidence,
        )
    }

    companion object {
        const val PROLONGED_INACTIVITY_MS = 14L * 86_400_000L
        const val LONG_TERM_SPAN_MS = 14L * 86_400_000L
        const val HISTORICAL_AGE_MS = 60L * 86_400_000L
    }
}
