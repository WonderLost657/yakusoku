package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.InteractionIntentInterpretation
import tachiyomi.domain.behavioursense.model.InteractionIntentKind
import tachiyomi.domain.behavioursense.model.ReconstructedBehaviouralSequence
import tachiyomi.domain.behavioursense.model.ReconstructedSequencePattern
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType

/**
 * Reconstructs ordered, multi-session behavioural sequences and probabilistic
 * interaction intents from raw YTIE events, playback sessions, and timelines.
 *
 * Separates user-initiated interactions from imports, syncs, and automatic transitions,
 * and deduplicates multi-event bursts representing a single user action.
 */
class BehaviouralSequenceReconstructor {

    fun reconstructSequences(
        canonicalAnimeKey: String,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
    ): List<ReconstructedBehaviouralSequence> {
        val ordered = events
            .distinctBy { it.eventId }
            .sortedWith(
                compareBy<YtieEventEnvelope> { it.occurredAtUtcMs }
                    .thenBy { it.elapsedRealtimeMs }
                    .thenBy { it.eventId },
            )
        val orderedSessions = sessions
            .distinctBy { it.playbackSessionId }
            .sortedBy { it.startedAtUtcMs }

        val sequences = mutableListOf<ReconstructedBehaviouralSequence>()

        // 0. Mark imported/sync/automatic events separately so they never inflate user intent
        val nonUserEvents = ordered.filter {
            it.isImported ||
                it.origin == EventOrigin.IMPORTED ||
                it.origin == EventOrigin.SYNC ||
                (it.payload as? YtieEventPayload.LibraryFeedback)?.isImportedOrSync == true
        }
        if (nonUserEvents.isNotEmpty()) {
            sequences.add(
                buildSequence(
                    canonicalAnimeKey = canonicalAnimeKey,
                    pattern = ReconstructedSequencePattern.AUTOMATIC_ADVANCE_OR_IMPORT,
                    eventIds = nonUserEvents.map { it.eventId },
                    appSessionIds = nonUserEvents.map { it.appSessionId }.distinct(),
                    originScreen = nonUserEvents.first().originScreen,
                    isUserInitiated = false,
                    startedAt = nonUserEvents.first().occurredAtUtcMs,
                    endedAt = nonUserEvents.last().occurredAtUtcMs,
                    confidence = 0.90f,
                    summary = "Imported or synchronized observations separated from active user sequences.",
                ),
            )
        }

        val userEvents = ordered.filterNot {
            it.isImported || it.origin == EventOrigin.IMPORTED || it.origin == EventOrigin.SYNC
        }
        val genuineUserSessions = orderedSessions.filter { !it.isImported }

        // 1. Search -> Details -> Playback (or Frequently Searched Never Watched)
        val searchSelects = userEvents.filter { it.eventType == YtieEventType.SEARCH_RESULT_SELECTED }
        val detailsVisits = userEvents.filter {
            it.eventType == YtieEventType.DETAILS_VISIT_START || it.eventType == YtieEventType.DETAILS_VISIT_END
        }
        if (searchSelects.isNotEmpty()) {
            val distinctSearchAppSessions = searchSelects.map { it.appSessionId }.distinct()
            val linkedPlaybacks = genuineUserSessions.filter { s ->
                searchSelects.any { se ->
                    se.appSessionId == s.appSessionId ||
                        (
                            s.startedAtUtcMs >= se.occurredAtUtcMs &&
                                s.startedAtUtcMs - se.occurredAtUtcMs <= SAME_INTENT_WINDOW_MS
                            )
                }
            }
            if (linkedPlaybacks.isNotEmpty()) {
                val firstSearch = searchSelects.first()
                val firstPb = linkedPlaybacks.first()
                val linkedDetails = detailsVisits.filter {
                    it.occurredAtUtcMs in firstSearch.occurredAtUtcMs..firstPb.startedAtUtcMs
                }
                val evIds = (searchSelects.map { it.eventId } + linkedDetails.map { it.eventId }).distinct()
                val appIds =
                    (searchSelects.map { it.appSessionId } + linkedPlaybacks.map { it.appSessionId }).distinct()
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.SEARCH_DETAILS_PLAYBACK,
                        eventIds = evIds,
                        playbackSessionIds = linkedPlaybacks.map { it.playbackSessionId },
                        appSessionIds = appIds,
                        originScreen = "SEARCH",
                        isUserInitiated = true,
                        startedAt = firstSearch.occurredAtUtcMs,
                        endedAt = linkedPlaybacks.last().endedAtUtcMs ?: linkedPlaybacks.last().startedAtUtcMs,
                        confidence = 0.85f,
                        summary = "Search selection led to details inspection and deliberate playback.",
                    ),
                )
            } else if (distinctSearchAppSessions.size >= 2 && genuineUserSessions.isEmpty()) {
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.FREQUENTLY_SEARCHED_NEVER_WATCHED,
                        eventIds = searchSelects.map { it.eventId },
                        appSessionIds = distinctSearchAppSessions,
                        originScreen = "SEARCH",
                        isUserInitiated = true,
                        startedAt = searchSelects.first().occurredAtUtcMs,
                        endedAt = searchSelects.last().occurredAtUtcMs,
                        confidence = 0.80f,
                        summary =
                        "Searched across ${distinctSearchAppSessions.size} sessions without initiating playback.",
                    ),
                )
            }
        }

        // 2. Recommendation -> Details -> Library addition
        val recSelects = userEvents.filter { it.eventType == YtieEventType.RECOMMENDATION_SELECTED }
        val libAdds = userEvents.filter { it.eventType == YtieEventType.LIBRARY_ANIME_ADDED }
        if (recSelects.isNotEmpty() && libAdds.isNotEmpty()) {
            val firstRec = recSelects.first()
            val matchingLib = libAdds.firstOrNull {
                it.occurredAtUtcMs >= firstRec.occurredAtUtcMs &&
                    it.occurredAtUtcMs - firstRec.occurredAtUtcMs <= SAME_INTENT_WINDOW_MS
            }
            if (matchingLib != null) {
                val midDetails = detailsVisits.filter {
                    it.occurredAtUtcMs in firstRec.occurredAtUtcMs..matchingLib.occurredAtUtcMs
                }
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.RECOMMENDATION_DETAILS_LIBRARY,
                        eventIds = (
                            listOf(
                                firstRec.eventId,
                                matchingLib.eventId,
                            ) +
                                midDetails.map { it.eventId }
                            ).distinct(),
                        appSessionIds = listOf(firstRec.appSessionId, matchingLib.appSessionId).distinct(),
                        originScreen = firstRec.originScreen,
                        isUserInitiated = true,
                        startedAt = firstRec.occurredAtUtcMs,
                        endedAt = matchingLib.occurredAtUtcMs,
                        confidence = 0.82f,
                        summary = "Selected from recommendations and saved to library after inspection.",
                    ),
                )
            }
        }

        // 3. Details visit -> Exit -> Later revisit (without immediate playback)
        val detailsEnds = userEvents.filter { it.eventType == YtieEventType.DETAILS_VISIT_END }
        val nonConvertedVisits = detailsEnds.filter {
            (it.payload as? YtieEventPayload.DetailsVisit)?.convertedToPlayback == false
        }
        val visitStartEvents = userEvents.filter { it.eventType == YtieEventType.DETAILS_VISIT_START }
        val totalVisitCount = maxOf(detailsEnds.size, visitStartEvents.size)
        if (totalVisitCount >= 2 && nonConvertedVisits.isNotEmpty()) {
            val combinedVisits = (detailsEnds.ifEmpty { visitStartEvents }).sortedBy { it.occurredAtUtcMs }
            val appIds = combinedVisits.map { it.appSessionId }.distinct()
            sequences.add(
                buildSequence(
                    canonicalAnimeKey = canonicalAnimeKey,
                    pattern = ReconstructedSequencePattern.DETAILS_EXIT_REVISIT,
                    eventIds = combinedVisits.map { it.eventId },
                    appSessionIds = appIds,
                    originScreen = (combinedVisits.first().payload as? YtieEventPayload.DetailsVisit)?.navigationOrigin
                        ?: combinedVisits.first().originScreen,
                    isUserInitiated = true,
                    startedAt = combinedVisits.first().occurredAtUtcMs,
                    endedAt = combinedVisits.last().occurredAtUtcMs,
                    confidence = 0.78f,
                    summary = "Visited details $totalVisitCount times across sessions without immediate playback.",
                ),
            )
        }

        // 4. Details visit -> Playback -> Completion
        val completedSessions = genuineUserSessions.filter { it.completionState == "COMPLETED" }
        if (completedSessions.isNotEmpty() && detailsVisits.isNotEmpty()) {
            val firstPb = completedSessions.first()
            val priorVisit = detailsVisits.lastOrNull {
                it.occurredAtUtcMs <= firstPb.startedAtUtcMs &&
                    firstPb.startedAtUtcMs - it.occurredAtUtcMs <= SAME_INTENT_WINDOW_MS
            }
            if (priorVisit != null) {
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.DETAILS_PLAYBACK_COMPLETION,
                        eventIds = listOf(priorVisit.eventId),
                        playbackSessionIds = listOf(firstPb.playbackSessionId),
                        appSessionIds = listOf(priorVisit.appSessionId, firstPb.appSessionId).distinct(),
                        originScreen = priorVisit.originScreen,
                        isUserInitiated = true,
                        startedAt = priorVisit.occurredAtUtcMs,
                        endedAt = firstPb.endedAtUtcMs ?: firstPb.startedAtUtcMs,
                        confidence = 0.88f,
                        summary = "Details visit converted directly into completed episode playback.",
                    ),
                )
            }
        }

        // 5. Playback session transitions: Failure->Retry, Exit->Return, Extended Gap->Resumption
        for (i in 1 until genuineUserSessions.size) {
            val prev = genuineUserSessions[i - 1]
            val curr = genuineUserSessions[i]
            val gapMs = (curr.startedAtUtcMs - (prev.endedAtUtcMs ?: prev.startedAtUtcMs)).coerceAtLeast(0L)
            val prevFailed = prev.errorCategory != TechnicalErrorCategory.NONE || prev.completionState == "ERROR"

            if (prevFailed && gapMs <= RETRY_WINDOW_MS) {
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.PLAYBACK_FAILURE_RETRY,
                        eventIds = emptyList(),
                        playbackSessionIds = listOf(prev.playbackSessionId, curr.playbackSessionId),
                        appSessionIds = listOf(prev.appSessionId, curr.appSessionId).distinct(),
                        originScreen = "PLAYER",
                        isUserInitiated = true,
                        startedAt = prev.startedAtUtcMs,
                        endedAt = curr.endedAtUtcMs ?: curr.startedAtUtcMs,
                        confidence = 0.90f,
                        summary = "Playback retried after ${prev.errorCategory.name.lowercase()} failure.",
                    ),
                )
            } else if (!prevFailed &&
                prev.episodeKey == curr.episodeKey &&
                prev.completionState != "COMPLETED" &&
                curr.initialPositionMs > 0L
            ) {
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.PLAYBACK_EXIT_RETURN,
                        eventIds = emptyList(),
                        playbackSessionIds = listOf(prev.playbackSessionId, curr.playbackSessionId),
                        appSessionIds = listOf(prev.appSessionId, curr.appSessionId).distinct(),
                        originScreen = "PLAYER",
                        isUserInitiated = true,
                        startedAt = prev.startedAtUtcMs,
                        endedAt = curr.endedAtUtcMs ?: curr.startedAtUtcMs,
                        confidence = 0.80f,
                        summary = "Returned to resume an unfinished episode.",
                    ),
                )
            }

            if (gapMs >= EXTENDED_GAP_MS && curr.activeWatchMs >= 30_000L) {
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.STARTED_EXTENDED_GAP_RESUMPTION,
                        eventIds = emptyList(),
                        playbackSessionIds = listOf(prev.playbackSessionId, curr.playbackSessionId),
                        appSessionIds = listOf(prev.appSessionId, curr.appSessionId).distinct(),
                        originScreen = "PLAYER",
                        isUserInitiated = true,
                        startedAt = prev.startedAtUtcMs,
                        endedAt = curr.endedAtUtcMs ?: curr.startedAtUtcMs,
                        confidence = 0.85f,
                        summary = "Resumed viewing after an extended ${gapMs / 86_400_000L}-day gap.",
                    ),
                )
            }
        }

        // 6. Playback -> Backward Seek -> Repeat Coverage
        for (s in genuineUserSessions) {
            val hasBackSeek = s.seeks.any { it.direction == SeekDirection.BACKWARD }
            val hasReplay = s.intervals.any { it.visitCount > 1 }
            if (hasBackSeek && hasReplay) {
                sequences.add(
                    buildSequence(
                        canonicalAnimeKey = canonicalAnimeKey,
                        pattern = ReconstructedSequencePattern.PLAYBACK_BACKWARD_SEEK_REPEAT,
                        eventIds = emptyList(),
                        playbackSessionIds = listOf(s.playbackSessionId),
                        appSessionIds = listOf(s.appSessionId),
                        originScreen = "PLAYER",
                        isUserInitiated = true,
                        startedAt = s.startedAtUtcMs,
                        endedAt = s.endedAtUtcMs ?: s.startedAtUtcMs,
                        confidence = 0.84f,
                        summary = "Backward seek followed by repeated playback coverage.",
                    ),
                )
            }
        }

        // 7. Episode completion -> Later genuine rewatch
        for (tl in timelines.filter { !it.isImported && it.rewatchCount > 0 }) {
            val epSessions = genuineUserSessions.filter { it.episodeKey == tl.episodeKey }
            sequences.add(
                buildSequence(
                    canonicalAnimeKey = canonicalAnimeKey,
                    pattern = ReconstructedSequencePattern.EPISODE_COMPLETION_LATER_REWATCH,
                    eventIds = emptyList(),
                    playbackSessionIds = epSessions.map { it.playbackSessionId },
                    appSessionIds = epSessions.map { it.appSessionId }.distinct(),
                    originScreen = "PLAYER",
                    isUserInitiated = true,
                    startedAt = tl.firstWatchedUtcMs ?: 0L,
                    endedAt = tl.lastWatchedUtcMs ?: 0L,
                    confidence = 0.88f,
                    summary = "Completed episode was deliberately rewatched (${tl.rewatchCount}x).",
                ),
            )
        }

        // 8. Anime started -> Explicit dropped status
        val dropEvents = userEvents.filter {
            it.eventType == YtieEventType.WATCH_STATUS_CHANGED &&
                (it.payload as? YtieEventPayload.LibraryFeedback)?.newValue == "DROPPED"
        }
        if (dropEvents.isNotEmpty() && genuineUserSessions.isNotEmpty()) {
            sequences.add(
                buildSequence(
                    canonicalAnimeKey = canonicalAnimeKey,
                    pattern = ReconstructedSequencePattern.STARTED_EXPLICIT_DROPPED,
                    eventIds = dropEvents.map { it.eventId },
                    playbackSessionIds = genuineUserSessions.map { it.playbackSessionId },
                    appSessionIds =
                    (genuineUserSessions.map { it.appSessionId } + dropEvents.map { it.appSessionId }).distinct(),
                    originScreen = dropEvents.last().originScreen,
                    isUserInitiated = true,
                    startedAt = genuineUserSessions.first().startedAtUtcMs,
                    endedAt = dropEvents.last().occurredAtUtcMs,
                    confidence = 0.92f,
                    summary = "Explicitly marked dropped after playback exposure.",
                ),
            )
        }

        return sequences.distinctBy { it.sequenceId }.sortedBy { it.startedAtUtcMs }
    }

    /**
     * Produces probabilistic, confidence-aware interaction intent interpretations
     * without asserting psychological facts. Subsequent viewing refines earlier curiosity.
     */
    fun interpretIntent(
        canonicalAnimeKey: String,
        sequences: List<ReconstructedBehaviouralSequence>,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
    ): InteractionIntentInterpretation {
        val scores = InteractionIntentKind.entries.associateWith { 0.0f }.toMutableMap()
        val hasPlayback = sessions.any { !it.isImported && it.activeWatchMs > 0L }
        val hasCompletion = timelines.any { !it.isImported && it.completed }
        val hasRewatch = timelines.any { !it.isImported && it.rewatchCount > 0 }
        val hasLibAdd = events.any { !it.isImported && it.eventType == YtieEventType.LIBRARY_ANIME_ADDED }
        val hasRelatedComparison = events.any {
            !it.isImported &&
                it.eventType == YtieEventType.DETAILS_RELATED_ANIME_SELECTED
        }
        val hasRetry = sequences.any { it.pattern == ReconstructedSequencePattern.PLAYBACK_FAILURE_RETRY }
        val hasExtendedReturn =
            sequences.any { it.pattern == ReconstructedSequencePattern.STARTED_EXTENDED_GAP_RESUMPTION }
        val hasSearchNeverWatched =
            sequences.any { it.pattern == ReconstructedSequencePattern.FREQUENTLY_SEARCHED_NEVER_WATCHED }
        val hasDetailsRevisit = sequences.any { it.pattern == ReconstructedSequencePattern.DETAILS_EXIT_REVISIT }
        val visitCount = events.count {
            it.eventType == YtieEventType.DETAILS_VISIT_START ||
                it.eventType == YtieEventType.DETAILS_VISIT_END
        }

        if (hasRewatch) scores[InteractionIntentKind.GENUINE_REWATCH] = 0.85f
        if (hasExtendedReturn) scores[InteractionIntentKind.RETURNING_INTEREST] = 0.78f
        if (hasPlayback && (hasCompletion || sessions.count { !it.isImported && it.activeWatchMs >= 120_000L } >= 1)) {
            scores[InteractionIntentKind.DELIBERATE_VIEWING] = 0.80f
        }
        if (hasRetry && !hasCompletion) {
            scores[InteractionIntentKind.TECHNICAL_RETRY] = 0.75f
        }
        if (hasRelatedComparison) {
            scores[InteractionIntentKind.CONTENT_COMPARISON] = 0.60f
        }
        if (hasLibAdd && !hasPlayback) {
            scores[InteractionIntentKind.LIBRARY_ORGANIZATION] = 0.72f
        }
        if (hasSearchNeverWatched || (hasDetailsRevisit && !hasPlayback)) {
            scores[InteractionIntentKind.SUSTAINED_DISCOVERY_INTEREST] = 0.70f
            scores[InteractionIntentKind.ACTIVE_CONSIDERATION] = 0.65f
        } else if (visitCount == 1 && !hasPlayback) {
            scores[InteractionIntentKind.INITIAL_CURIOSITY] = 0.62f
        }

        val maxRaw = scores.values.maxOrNull() ?: 0f
        if (maxRaw < 0.25f) {
            scores[InteractionIntentKind.AMBIGUOUS_INTERACTION] = 0.60f
        }

        val sum = scores.values.sum().coerceAtLeast(1e-6f)
        val normalized = scores.mapValues { (_, v) -> (v / sum).coerceIn(0f, 1f) }
            .filterValues { it > 0.01f }
        val primary = normalized.maxByOrNull { it.value }?.key ?: InteractionIntentKind.AMBIGUOUS_INTERACTION
        val refinedBySubsequent = (hasDetailsRevisit || hasSearchNeverWatched) && hasPlayback

        val supportingIds = sequences.filter { it.isUserInitiated }.map { it.sequenceId }
        val confidence = when {
            primary == InteractionIntentKind.AMBIGUOUS_INTERACTION -> 0.35f
            supportingIds.isEmpty() -> 0.40f
            else -> (maxRaw * 0.85f + (supportingIds.size.coerceAtMost(4) * 0.04f)).coerceIn(0.25f, 0.92f)
        }

        val explanation = when (primary) {
            InteractionIntentKind.GENUINE_REWATCH -> "Subsequent viewing repeated previously completed episodes."
            InteractionIntentKind.DELIBERATE_VIEWING -> "Interactions converted into sustained playback."
            InteractionIntentKind.RETURNING_INTEREST -> "Viewing resumed after a substantial inactivity gap."
            InteractionIntentKind.SUSTAINED_DISCOVERY_INTEREST ->
                "Repeated searches or details visits without playback indicate sustained curiosity, not confirmed " +
                    "enjoyment."
            InteractionIntentKind.ACTIVE_CONSIDERATION ->
                "Details visits and inspections indicate active consideration."
            InteractionIntentKind.LIBRARY_ORGANIZATION -> "Added to library without playback yet."
            InteractionIntentKind.TECHNICAL_RETRY -> "Repeated playback attempts followed technical errors."
            InteractionIntentKind.CONTENT_COMPARISON -> "Related entries were inspected during details browsing."
            InteractionIntentKind.INITIAL_CURIOSITY -> "Single exploratory visit without playback."
            InteractionIntentKind.AMBIGUOUS_INTERACTION -> "Observed signals are sparse or inconclusive."
        }

        return InteractionIntentInterpretation(
            canonicalAnimeKey = canonicalAnimeKey,
            primaryIntent = primary,
            intentProbabilities = normalized,
            confidence = confidence,
            refinedBySubsequentInteraction = refinedBySubsequent,
            supportingSequenceIds = supportingIds,
            explanation = explanation,
        )
    }

    private fun buildSequence(
        canonicalAnimeKey: String,
        pattern: ReconstructedSequencePattern,
        eventIds: List<String>,
        playbackSessionIds: List<String> = emptyList(),
        appSessionIds: List<String>,
        originScreen: String?,
        isUserInitiated: Boolean,
        startedAt: Long,
        endedAt: Long,
        confidence: Float,
        summary: String,
    ): ReconstructedBehaviouralSequence {
        val rawId =
            "$canonicalAnimeKey|${pattern.name}|$startedAt|${eventIds.firstOrNull().orEmpty()}|" +
                "${playbackSessionIds.firstOrNull().orEmpty()}"
        return ReconstructedBehaviouralSequence(
            sequenceId = "seq:${YtieContentRef.sha256(rawId).take(24)}",
            canonicalAnimeKey = canonicalAnimeKey,
            pattern = pattern,
            eventIds = eventIds,
            playbackSessionIds = playbackSessionIds,
            appSessionIds = appSessionIds,
            originScreen = originScreen,
            isCrossSession = appSessionIds.distinct().size > 1,
            isUserInitiated = isUserInitiated,
            startedAtUtcMs = startedAt,
            endedAtUtcMs = maxOf(startedAt, endedAt),
            confidence = confidence.coerceIn(0f, 1f),
            summary = summary,
        )
    }

    companion object {
        const val SAME_INTENT_WINDOW_MS = 24L * 3_600_000L
        const val RETRY_WINDOW_MS = 30L * 60_000L
        const val EXTENDED_GAP_MS = 14L * 86_400_000L
    }
}
