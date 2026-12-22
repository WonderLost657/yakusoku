package tachiyomi.domain.ytie.service

import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.ContentSenseAttachment
import tachiyomi.domain.ytie.model.EpisodeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.SessionBehaviouralFeatures
import tachiyomi.domain.ytie.model.SessionTerminationState
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.WatchLifecycleState
import tachiyomi.domain.ytie.model.YtieAnimeAggregateRecord
import tachiyomi.domain.ytie.model.YtieAppSessionRecord
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType

/**
 * Pure deterministic behavioural feature extractor for YTIE Phase 1A.
 *
 * Produces neutral measurements and explicit evidence-quality indicators without
 * making unsupported taste judgments, treating inactivity as dislike, or merging
 * incompatible playback editions.
 */
class YtieFeatureExtractor(
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun extractAnimeFeatures(
        canonicalAnimeKey: String,
        aggregate: YtieAnimeAggregateRecord?,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
        isFavorite: Boolean = false,
        explicitRatingNormalized: Double? = null,
        explicitReaction: String? = null,
        explicitTrackerStatus: Long? = null,
        totalKnownEpisodes: Int = 0,
    ): AnimeBehaviouralFeatures {
        val sortedEvents = events.sortedBy { it.occurredAtUtcMs }
        val detailsEnds = sortedEvents.filter { it.eventType == YtieEventType.DETAILS_VISIT_END }
        val detailsStarts = sortedEvents.filter { it.eventType == YtieEventType.DETAILS_VISIT_START }
        val visitCount = maxOf(
            aggregate?.detailsVisitCount ?: 0,
            detailsEnds.size,
            detailsStarts.size,
        )
        val totalDwellMs = maxOf(
            aggregate?.detailsDwellMs ?: 0L,
            detailsEnds.sumOf { (it.payload as? YtieEventPayload.DetailsVisit)?.dwellActiveMs ?: 0L },
        )
        val avgDwellMs = if (visitCount > 0) totalDwellMs / visitCount else 0L
        val visitsWithoutPlayback = maxOf(
            aggregate?.detailsVisitsWithoutPlayback ?: 0,
            detailsEnds.count { (it.payload as? YtieEventPayload.DetailsVisit)?.convertedToPlayback == false },
        )
        val conversionRate = if (visitCount > 0) {
            ((visitCount - visitsWithoutPlayback).coerceAtLeast(0).toFloat() / visitCount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        val visitTimes = detailsStarts.map { it.occurredAtUtcMs }.sorted()
        val timeSincePrevVisit = if (visitTimes.size >= 2) {
            visitTimes.last() - visitTimes[visitTimes.size - 2]
        } else {
            null
        }

        val searchSelectionEvents = sortedEvents.filter { it.eventType == YtieEventType.SEARCH_RESULT_SELECTED }
        val searchVisitCount = maxOf(aggregate?.searchVisitCount ?: 0, searchSelectionEvents.size)
        val searchRecurrenceSessions = searchSelectionEvents.map { it.appSessionId }.distinct().size

        val recImpressions = maxOf(
            aggregate?.recommendationImpressions ?: 0,
            sortedEvents.count { it.eventType == YtieEventType.RECOMMENDATION_IMPRESSION },
        )
        val recSelections = maxOf(
            aggregate?.recommendationSelections ?: 0,
            sortedEvents.count { it.eventType == YtieEventType.RECOMMENDATION_SELECTED },
        )

        val realSessions = sessions.filter { !it.isImported }
        val playbackSessionCount = maxOf(aggregate?.playbackSessionCount ?: 0, sessions.size)
        val activeViewingMs = maxOf(
            aggregate?.activeWatchMs ?: 0L,
            sessions.sumOf { it.activeWatchMs },
        )
        val totalMediaConsumedMs = maxOf(
            aggregate?.mediaConsumedMs ?: 0L,
            sessions.sumOf { it.mediaConsumedMs },
        )

        val episodesStarted = maxOf(
            aggregate?.episodesStarted ?: 0,
            timelines.map { it.episodeKey }.distinct().size,
        )
        val episodesCompleted = maxOf(
            aggregate?.episodesCompleted ?: 0,
            timelines.filter { it.completed }.map { it.episodeKey }.distinct().size,
        )

        val rewatchCount = maxOf(
            aggregate?.rewatchCount ?: 0,
            timelines.sumOf { it.rewatchCount },
        )

        val sessionStartTimes = sessions.map { it.startedAtUtcMs }.filter { it > 0L }.sorted()
        val avgInterEpisodeMs = computeAveragePositiveIntervals(
            sessions.groupBy { it.episodeKey }
                .values
                .mapNotNull { epSessions -> epSessions.minOfOrNull { it.startedAtUtcMs } }
                .filter { it > 0L }
                .sorted(),
        )

        val firstInteraction = listOfNotNull(
            aggregate?.firstInteractionUtcMs,
            sortedEvents.firstOrNull { it.occurredAtUtcMs > 0L }?.occurredAtUtcMs,
            sessionStartTimes.firstOrNull(),
        ).minOrNull()
        val lastInteraction = listOfNotNull(
            aggregate?.lastInteractionUtcMs,
            sortedEvents.lastOrNull { it.occurredAtUtcMs > 0L }?.occurredAtUtcMs,
            sessions.mapNotNull { it.endedAtUtcMs ?: it.startedAtUtcMs }.maxOrNull(),
        ).maxOrNull()

        val firstPlaybackUtc = sessionStartTimes.firstOrNull()
        val timeFromDiscoveryToPlayback = if (firstInteraction != null &&
            firstPlaybackUtc != null &&
            firstPlaybackUtc >= firstInteraction
        ) {
            firstPlaybackUtc - firstInteraction
        } else {
            null
        }
        val libAddUtc = sortedEvents.firstOrNull {
            it.eventType == YtieEventType.LIBRARY_ANIME_ADDED && it.occurredAtUtcMs > 0L
        }?.occurredAtUtcMs
        val timeFromLibraryToPlayback = if (libAddUtc != null &&
            firstPlaybackUtc != null &&
            firstPlaybackUtc >= libAddUtc
        ) {
            firstPlaybackUtc - libAddUtc
        } else {
            null
        }

        val spanWeeks = if (firstInteraction != null && lastInteraction != null && lastInteraction > firstInteraction) {
            ((lastInteraction - firstInteraction).toDouble() / (7.0 * 86_400_000.0)).coerceAtLeast(1.0)
        } else {
            1.0
        }
        val activeDays = (
            sortedEvents.map { it.occurredAtUtcMs / 86_400_000L } +
                sessionStartTimes.map { it / 86_400_000L }
            ).filter { it > 0L }.distinct().size
        val returnFreqPerWeek = (activeDays.toDouble() / spanWeeks).toFloat()

        val technicalFailures = maxOf(
            aggregate?.technicalFailureCount ?: 0,
            sortedEvents.count {
                it.eventType == YtieEventType.PLAYBACK_ERROR ||
                    it.eventType == YtieEventType.STREAM_RESOLUTION_FAILED
            } +
                sessions.count { it.errorCategory != TechnicalErrorCategory.NONE },
        )
        val interruptedSessions = sessions.count {
            it.completionState == "INTERRUPTED" || it.interruptionReason != null
        }

        val lastExitPos = sessions.maxByOrNull { it.endedAtUtcMs ?: it.startedAtUtcMs }?.finalPositionMs
            ?: timelines.maxByOrNull { it.lastWatchedUtcMs ?: 0L }?.lastPositionMs

        val explicitDropSignal = explicitTrackerStatus == TRACKER_STATUS_DROPPED ||
            sortedEvents.any {
                it.eventType == YtieEventType.WATCH_STATUS_CHANGED &&
                    (it.payload as? YtieEventPayload.LibraryFeedback)?.newValue == "DROPPED"
            }

        val searchSessionIds = searchSelectionEvents.mapNotNull { it.interactionSessionId }.toSet()
        val searchToPlaybackCount = sessions.count { s ->
            sortedEvents.any {
                it.playbackSessionId == s.playbackSessionId && it.interactionSessionId in searchSessionIds
            }
        }

        val hasImported = sortedEvents.any { it.isImported || it.origin == EventOrigin.IMPORTED } ||
            sessions.any { it.isImported } ||
            timelines.any { it.isImported }
        val incompleteTimelines = timelines.count { it.isIncomplete } +
            sessions.count {
                it.isIncomplete &&
                    timelines.none { t ->
                        t.editionKey == it.editionKey &&
                            t.episodeKey == it.episodeKey &&
                            t.isIncomplete
                    }
            }

        val lifecycleState = deriveWatchLifecycleState(
            explicitDropSignal = explicitDropSignal,
            explicitTrackerStatus = explicitTrackerStatus,
            episodesStarted = episodesStarted,
            episodesCompleted = episodesCompleted,
            totalKnownEpisodes = totalKnownEpisodes,
            lastInteractionUtcMs = lastInteraction,
            isFavorite = isFavorite,
        )

        val quality = when {
            realSessions.isNotEmpty() && technicalFailures > realSessions.size -> EvidenceQuality.CONFOUNDED_TECHNICAL
            realSessions.isNotEmpty() || sortedEvents.any { !it.isImported } -> {
                if ((activeViewingMs > 0L || detailsEnds.isNotEmpty()) && incompleteTimelines == 0) {
                    EvidenceQuality.CONFIRMED_RECORDED
                } else {
                    EvidenceQuality.PARTIAL_RECORDED
                }
            }
            hasImported -> EvidenceQuality.LEGACY_IMPORTED
            else -> EvidenceQuality.NO_EVIDENCE
        }

        return AnimeBehaviouralFeatures(
            canonicalAnimeKey = canonicalAnimeKey,
            localAnimeId = aggregate?.localAnimeId ?: sortedEvents.firstNotNullOfOrNull { it.localAnimeId },
            anilistId = aggregate?.anilistId ?: sortedEvents.firstNotNullOfOrNull { it.anilistId },
            firstInteractionUtcMs = firstInteraction,
            lastInteractionUtcMs = lastInteraction,
            detailsVisitCount = visitCount,
            activeDetailsDwellMs = totalDwellMs,
            avgDetailsDwellMs = avgDwellMs,
            timeSincePreviousVisitMs = timeSincePrevVisit,
            visitsWithoutPlayback = visitsWithoutPlayback,
            detailsToPlaybackConversionRate = conversionRate,
            searchRelatedVisitCount = searchVisitCount,
            searchRecurrenceSessions = searchRecurrenceSessions,
            searchToPlaybackCount = searchToPlaybackCount,
            recommendationImpressions = recImpressions,
            recommendationSelections = recSelections,
            playbackSessionCount = playbackSessionCount,
            totalActiveViewingMs = activeViewingMs,
            totalMediaConsumedMs = totalMediaConsumedMs,
            episodesStarted = episodesStarted,
            episodesCompleted = episodesCompleted,
            rewatchCount = rewatchCount,
            avgInterEpisodeIntervalMs = avgInterEpisodeMs,
            returnFrequencyPerWeek = returnFreqPerWeek,
            timeFromDiscoveryToPlaybackMs = timeFromDiscoveryToPlayback,
            timeFromLibraryAddToPlaybackMs = timeFromLibraryToPlayback,
            lastObservedExitPositionMs = lastExitPos,
            interruptedSessionCount = interruptedSessions,
            technicalFailureCount = technicalFailures,
            explicitRatingNormalized = explicitRatingNormalized,
            explicitReaction = explicitReaction,
            isFavorite = isFavorite,
            watchLifecycleState = lifecycleState,
            hasExplicitDropSignal = explicitDropSignal,
            hasLegacyImportedObservations = hasImported,
            incompleteTimelineCount = incompleteTimelines,
            evidenceQuality = quality,
        )
    }

    fun extractEpisodeFeatures(
        episodeKey: String,
        timelines: List<EpisodeTimeline>,
        sessions: List<PlaybackSessionRecord>,
    ): EpisodeBehaviouralFeatures {
        val sortedSessions = sessions.sortedBy { it.startedAtUtcMs }
        val allIntervals = timelines.flatMap { it.intervals }
        val replayIntervals = timelines.flatMap { it.replayIntervals() }
        val skipIntervals = timelines.flatMap { it.skippedIntervals() }
        val pauses = timelines.flatMap { it.pauses }
        val seeks = timelines.flatMap { it.seeks }

        val techFailures = sortedSessions.count { it.errorCategory != TechnicalErrorCategory.NONE }
        // Distinguish error restarts (short session after an error) from genuine user resumes
        var errorRestarts = 0
        var resumes = 0
        for (i in 1 until sortedSessions.size) {
            val prev = sortedSessions[i - 1]
            val curr = sortedSessions[i]
            if (prev.errorCategory != TechnicalErrorCategory.NONE || prev.completionState == "ERROR") {
                errorRestarts++
            } else if (!prev.completionState.equals("COMPLETED", ignoreCase = true) && curr.initialPositionMs > 0L) {
                resumes++
            }
        }

        val hasReal = sortedSessions.any { !it.isImported } || timelines.any { !it.isImported }
        val hasImported = sortedSessions.any { it.isImported } || timelines.any { it.isImported }
        val hasIncomplete = timelines.any { it.isIncomplete } || sortedSessions.any { it.isIncomplete }
        val quality = when {
            sortedSessions.isNotEmpty() &&
                techFailures > sortedSessions.size / 2 -> EvidenceQuality.CONFOUNDED_TECHNICAL
            hasReal -> if (hasIncomplete) EvidenceQuality.PARTIAL_RECORDED else EvidenceQuality.CONFIRMED_RECORDED
            hasImported -> EvidenceQuality.LEGACY_IMPORTED
            else -> EvidenceQuality.NO_EVIDENCE
        }

        return EpisodeBehaviouralFeatures(
            canonicalAnimeKey = timelines.firstNotNullOfOrNull { it.canonicalAnimeKey }
                ?: sortedSessions.firstNotNullOfOrNull { it.canonicalAnimeKey },
            localAnimeId = timelines.firstNotNullOfOrNull { it.localAnimeId }
                ?: sortedSessions.firstNotNullOfOrNull { it.localAnimeId },
            episodeKey = episodeKey,
            localEpisodeId = timelines.firstNotNullOfOrNull { it.localEpisodeId }
                ?: sortedSessions.firstNotNullOfOrNull { it.localEpisodeId },
            editionKeysObserved = timelines.map { it.editionKey }.distinct(),
            playbackSessionCount = maxOf(timelines.sumOf { it.sessionCount }, sortedSessions.size),
            firstWatchedUtcMs = timelines.mapNotNull { it.firstWatchedUtcMs }.minOrNull()
                ?: sortedSessions.firstOrNull()?.startedAtUtcMs,
            lastWatchedUtcMs = timelines.mapNotNull { it.lastWatchedUtcMs }.maxOrNull()
                ?: sortedSessions.lastOrNull()?.let { it.endedAtUtcMs ?: it.startedAtUtcMs },
            uniqueCoverageMs = timelines.sumOf { it.uniqueCoverageMs },
            totalMediaConsumedMs = timelines.sumOf { it.totalMediaConsumedMs },
            activeRealWorldViewingMs = timelines.sumOf { it.activeWatchMs },
            replayIntervals = replayIntervals,
            skipIntervals = skipIntervals,
            pauseLocations = pauses,
            rewindCount = seeks.count { it.direction == SeekDirection.BACKWARD },
            forwardSeekCount = seeks.count { it.direction == SeekDirection.FORWARD },
            resumeCount = resumes,
            errorRestartCount = errorRestarts,
            rewatchCount = timelines.sumOf { it.rewatchCount },
            lastObservedPositionMs = timelines.maxByOrNull { it.lastWatchedUtcMs ?: 0L }?.lastPositionMs
                ?: sortedSessions.lastOrNull()?.finalPositionMs ?: 0L,
            completed = timelines.any { it.completed } || sortedSessions.any { it.completionState == "COMPLETED" },
            technicalFailureCount = techFailures,
            hasIncompleteTimeline = hasIncomplete,
            evidenceQuality = quality,
        )
    }

    fun extractSessionFeatures(
        appSession: YtieAppSessionRecord,
        sessionEvents: List<YtieEventEnvelope>,
        playbackSessions: List<PlaybackSessionRecord>,
    ): SessionBehaviouralFeatures {
        val ordered = sessionEvents.sortedBy { it.occurredAtUtcMs }
        val duration = appSession.endedAtUtcMs?.let { (it - appSession.startedAtUtcMs).coerceAtLeast(0L) }
        val origins = ordered.map { it.originScreen }.distinct()
        val sequence = ordered.map { it.eventType.name }.take(200)
        val techInterruptions = ordered.count {
            it.eventType == YtieEventType.PLAYBACK_ERROR ||
                it.eventType == YtieEventType.PLAYBACK_INTERRUPTED ||
                it.eventType == YtieEventType.APP_INTERRUPTED
        }
        return SessionBehaviouralFeatures(
            appSessionId = appSession.sessionId,
            startedAtUtcMs = appSession.startedAtUtcMs,
            endedAtUtcMs = appSession.endedAtUtcMs,
            sessionDurationMs = duration,
            activeInteractionMs = appSession.activeForegroundMs,
            pipDurationMs = appSession.backgroundPipMs,
            inactivityMs = appSession.inactivityMs,
            playbackDurationMs = playbackSessions.sumOf { it.activeWatchMs },
            technicalInterruptions = techInterruptions,
            terminationState = appSession.terminationState,
            navigationOrigins = origins,
            interactionSequence = sequence,
        )
    }

    fun buildContentSenseAttachment(
        canonicalAnimeKey: String,
        timeline: EpisodeTimeline,
        anilistId: Int? = null,
        genres: List<String> = emptyList(),
    ): ContentSenseAttachment {
        return ContentSenseAttachment(
            canonicalAnimeKey = canonicalAnimeKey,
            episodeKey = timeline.episodeKey,
            editionKey = timeline.editionKey,
            anilistId = anilistId,
            observedIntervals = timeline.intervals,
            replayIntervals = timeline.replayIntervals(),
            pausePositionsMs = timeline.pauses.map { it.positionMs },
            genres = genres,
            evidenceQuality = when {
                timeline.isImported -> EvidenceQuality.LEGACY_IMPORTED
                timeline.isIncomplete -> EvidenceQuality.PARTIAL_RECORDED
                else -> EvidenceQuality.CONFIRMED_RECORDED
            },
        )
    }

    private fun deriveWatchLifecycleState(
        explicitDropSignal: Boolean,
        explicitTrackerStatus: Long?,
        episodesStarted: Int,
        episodesCompleted: Int,
        totalKnownEpisodes: Int,
        lastInteractionUtcMs: Long?,
        isFavorite: Boolean,
    ): WatchLifecycleState {
        if (explicitDropSignal) return WatchLifecycleState.EXPLICIT_DROPPED
        if (explicitTrackerStatus == TRACKER_STATUS_PAUSED) return WatchLifecycleState.ON_HOLD
        if (explicitTrackerStatus == TRACKER_STATUS_COMPLETED) return WatchLifecycleState.COMPLETED
        if (totalKnownEpisodes > 0 && episodesCompleted >= totalKnownEpisodes) return WatchLifecycleState.COMPLETED
        if (episodesStarted > 0 || episodesCompleted > 0) {
            val inactivityWindowMs = 30L * 86_400_000L
            val inactiveLongTime = lastInteractionUtcMs != null &&
                (nowUtcMs() - lastInteractionUtcMs) > inactivityWindowMs
            return if (inactiveLongTime) WatchLifecycleState.INACTIVE_UNFINISHED else WatchLifecycleState.IN_PROGRESS
        }
        if (explicitTrackerStatus == TRACKER_STATUS_PLANNING || isFavorite) return WatchLifecycleState.PLAN_TO_WATCH
        return WatchLifecycleState.UNWATCHED
    }

    private fun computeAveragePositiveIntervals(sortedTimestamps: List<Long>): Long? {
        if (sortedTimestamps.size < 2) return null
        val diffs = (1 until sortedTimestamps.size)
            .map { sortedTimestamps[it] - sortedTimestamps[it - 1] }
            .filter { it > 0L }
        return if (diffs.isEmpty()) null else diffs.sum() / diffs.size
    }

    companion object {
        // Matches Anilist.kt status codes conservatively without importing app-layer trackers
        const val TRACKER_STATUS_COMPLETED = 2L
        const val TRACKER_STATUS_PAUSED = 3L
        const val TRACKER_STATUS_DROPPED = 4L
        const val TRACKER_STATUS_PLANNING = 5L
    }
}
