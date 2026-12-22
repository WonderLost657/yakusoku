package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.PauseInterpretation
import tachiyomi.domain.behavioursense.model.RepeatViewingClassification
import tachiyomi.domain.behavioursense.model.ReplayIntervalInterpretation
import tachiyomi.domain.behavioursense.model.SkipIntervalInterpretation
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.contentsense.model.TimelineAlignmentEngine
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import kotlin.math.abs

/**
 * Classifies rewatches, replays, pauses, seeks, and skips using timeline intervals,
 * session context, technical confounders, and ContentSense scene annotations/alignments.
 *
 * Principle: a replay is a candidate interest signal, not proof of positive preference;
 * OP/ED/recap skips never imply dislike of narrative features; technical restarts are
 * separated from deliberate rewatches.
 */
class PlaybackInteractionInterpreter {

    fun interpretReplays(
        timelines: List<EpisodeTimeline>,
        sessions: List<PlaybackSessionRecord>,
        content: HierarchicalAnimeContent? = null,
        alignmentsByKey: Map<String, EditionTimelineAlignment> = emptyMap(),
        includeSpoilers: Boolean = false,
    ): List<ReplayIntervalInterpretation> {
        val results = mutableListOf<ReplayIntervalInterpretation>()
        val sessionsByEp = sessions.filter { !it.isImported }.groupBy { it.episodeKey }

        for (tl in timelines.filter { !it.isImported }) {
            val epSessions = sessionsByEp[tl.episodeKey].orEmpty().sortedBy { it.startedAtUtcMs }
            val scenes = content?.scenesForEpisode(tl.episodeKey)
                ?.filter { includeSpoilers || !it.isSpoilerSensitive }
                .orEmpty()

            // Episode-level rewatch vs error restart classification
            if (tl.rewatchCount > 0) {
                val hasCleanRewatchSession = epSessions.count {
                    it.errorCategory == TechnicalErrorCategory.NONE && it.activeWatchMs >= 60_000L
                } >= 2
                val classification = if (hasCleanRewatchSession) {
                    RepeatViewingClassification.DELIBERATE_EPISODE_REWATCH
                } else {
                    RepeatViewingClassification.AMBIGUOUS_REPEAT
                }
                val dur = tl.episodeDurationMs ?: tl.uniqueCoverageMs.coerceAtLeast(1L)
                results.add(
                    ReplayIntervalInterpretation(
                        episodeKey = tl.episodeKey,
                        editionKey = tl.editionKey,
                        startMs = 0L,
                        endMs = dur,
                        repeatCount = tl.rewatchCount + 1,
                        classification = classification,
                        confidence = if (hasCleanRewatchSession && !tl.isIncomplete) 0.85f else 0.45f,
                        crossSessionConsistent = epSessions.map { it.appSessionId }.distinct().size > 1,
                        isConfounded = tl.isIncomplete,
                        recoveredDialogueCandidate = false,
                    ),
                )
            }

            // Interval-level replays
            for (interval in tl.replayIntervals()) {
                val dur = interval.mediaDurationMs
                val confounded = tl.isIncomplete || hasErrorNearInterval(epSessions, interval.startMs, interval.endMs)
                val crossSessionOverlapCount = epSessions.count { s ->
                    s.intervals.any { si ->
                        minOf(si.endMs, interval.endMs) - maxOf(si.startMs, interval.startMs) >= 3_000L
                    }
                }
                val matchingBackSeeks = epSessions.flatMap { it.seeks }.filter { seek ->
                    seek.direction == SeekDirection.BACKWARD &&
                        abs(seek.toMs - interval.startMs) <= 8_000L
                }
                val isDialogueRecovery = interval.visitCount == 2 &&
                    dur in 3_000L..DIALOGUE_RECOVERY_MAX_MS &&
                    crossSessionOverlapCount <= 1 &&
                    matchingBackSeeks.size == 1

                val classification = when {
                    dur < MIN_MEANINGFUL_REPLAY_MS -> RepeatViewingClassification.DUPLICATE_OR_JITTER
                    confounded && crossSessionOverlapCount <= 1 -> RepeatViewingClassification.TECHNICAL_ERROR_RESTART
                    isDialogueRecovery -> RepeatViewingClassification.DIALOGUE_RECOVERY_REWIND
                    interval.visitCount >= 3 || (crossSessionOverlapCount >= 2 && dur >= MIN_MEANINGFUL_REPLAY_MS) ->
                        RepeatViewingClassification.DELIBERATE_SCENE_REPLAY
                    matchingBackSeeks.isNotEmpty() &&
                        dur >= 25_000L -> RepeatViewingClassification.DELIBERATE_SCENE_REPLAY
                    else -> RepeatViewingClassification.AMBIGUOUS_REPEAT
                }

                val matchedScene = findAlignedScene(
                    scenes = scenes,
                    episodeKey = tl.episodeKey,
                    observedEditionKey = tl.editionKey,
                    observedStartMs = interval.startMs,
                    observedEndMs = interval.endMs,
                    observedDurationMs = tl.episodeDurationMs,
                    alignmentsByKey = alignmentsByKey,
                )
                val matchedFeatures = matchedScene?.let { sc ->
                    (sc.features + sc.dialogueDerivedFeatures).map { it.featureId }.distinct()
                }.orEmpty()

                val baseConf = when (classification) {
                    RepeatViewingClassification.DELIBERATE_SCENE_REPLAY ->
                        if (crossSessionOverlapCount >= 2) 0.78f else 0.62f
                    RepeatViewingClassification.DIALOGUE_RECOVERY_REWIND -> 0.70f
                    RepeatViewingClassification.TECHNICAL_ERROR_RESTART -> 0.75f
                    RepeatViewingClassification.DUPLICATE_OR_JITTER -> 0.80f
                    else -> 0.42f
                }

                results.add(
                    ReplayIntervalInterpretation(
                        episodeKey = tl.episodeKey,
                        editionKey = tl.editionKey,
                        startMs = interval.startMs,
                        endMs = interval.endMs,
                        repeatCount = interval.visitCount,
                        classification = classification,
                        confidence = if (confounded) (baseConf * 0.7f).coerceAtLeast(0.25f) else baseConf,
                        crossSessionConsistent = crossSessionOverlapCount >= 2,
                        isConfounded = confounded,
                        recoveredDialogueCandidate = isDialogueRecovery,
                        matchedSceneId = matchedScene?.sceneId,
                        matchedFeatureIds = matchedFeatures,
                    ),
                )
            }
        }

        // Upgrade single episode rewatches to DELIBERATE_ANIME_REWATCH if >= 2 distinct episodes were deliberately
        // rewatched
        val deliberateEpRewatches = results.count {
            it.classification == RepeatViewingClassification.DELIBERATE_EPISODE_REWATCH
        }
        if (deliberateEpRewatches >= 2) {
            return results.map { item ->
                if (item.classification == RepeatViewingClassification.DELIBERATE_EPISODE_REWATCH) {
                    item.copy(
                        classification = RepeatViewingClassification.DELIBERATE_ANIME_REWATCH,
                        confidence = (item.confidence + 0.07f).coerceAtMost(0.92f),
                    )
                } else {
                    item
                }
            }
        }
        return results
    }

    fun interpretSkips(
        timelines: List<EpisodeTimeline>,
        sessions: List<PlaybackSessionRecord>,
        content: HierarchicalAnimeContent? = null,
        alignmentsByKey: Map<String, EditionTimelineAlignment> = emptyMap(),
        includeSpoilers: Boolean = false,
    ): List<SkipIntervalInterpretation> {
        val results = mutableListOf<SkipIntervalInterpretation>()
        val sessionsByEp = sessions.filter { !it.isImported }.groupBy { it.episodeKey }

        for (tl in timelines.filter { !it.isImported }) {
            val epSessions = sessionsByEp[tl.episodeKey].orEmpty()
            val scenes = content?.scenesForEpisode(tl.episodeKey)
                ?.filter { includeSpoilers || !it.isSpoilerSensitive }
                .orEmpty()
            val epDur = tl.episodeDurationMs

            for (skip in tl.skippedIntervals()) {
                if (skip.durationMs < MIN_MEANINGFUL_SKIP_MS) continue
                val matchedScene = findAlignedScene(
                    scenes = scenes,
                    episodeKey = tl.episodeKey,
                    observedEditionKey = tl.editionKey,
                    observedStartMs = skip.startMs,
                    observedEndMs = skip.endMs,
                    observedDurationMs = epDur,
                    alignmentsByKey = alignmentsByKey,
                )
                val isKnownOpEd = matchedScene?.sceneType == SceneType.OPENING_ENDING_RECAP
                val isSuspectedOpEd = isHeuristicOpEdWindow(skip.startMs, skip.endMs, epDur)
                val confounded = tl.isIncomplete ||
                    hasErrorNearInterval(epSessions, skip.startMs, skip.endMs) ||
                    epSessions.any { it.bufferingMs > 30_000L }

                // Automatic skip / jump: massive forward skip without multiple deliberate forward seeks
                val matchingForwardSeeks = epSessions.flatMap { it.seeks }.count { seek ->
                    seek.direction == SeekDirection.FORWARD &&
                        seek.fromMs <= skip.startMs + 10_000L &&
                        seek.toMs >= skip.endMs - 10_000L
                }
                val isAutoSkip = matchingForwardSeeks == 0 ||
                    (epDur != null && epDur > 0L && skip.durationMs >= (epDur * 0.85).toLong())

                val isSelective = !isKnownOpEd &&
                    !isSuspectedOpEd &&
                    !isAutoSkip &&
                    !confounded &&
                    matchedScene != null &&
                    matchingForwardSeeks >= 1

                val features = matchedScene?.let { sc ->
                    (sc.features + sc.dialogueDerivedFeatures).map { it.featureId }.distinct()
                }.orEmpty()

                val conf = when {
                    isKnownOpEd -> 0.85f
                    isSuspectedOpEd -> 0.65f
                    confounded || isAutoSkip -> 0.30f
                    isSelective -> 0.70f
                    else -> 0.45f
                }

                results.add(
                    SkipIntervalInterpretation(
                        episodeKey = tl.episodeKey,
                        editionKey = tl.editionKey,
                        startMs = skip.startMs,
                        endMs = skip.endMs,
                        skipCount = maxOf(skip.count, matchingForwardSeeks),
                        isKnownOpEdRecap = isKnownOpEd,
                        isSuspectedOpEdHeuristic = isSuspectedOpEd,
                        isRepeatedSelectiveSkip = isSelective && maxOf(skip.count, matchingForwardSeeks) >= 2,
                        isAutomaticSkip = isAutoSkip,
                        isConfounded = confounded,
                        confidence = conf,
                        matchedSceneId = matchedScene?.sceneId,
                        matchedFeatureIds = features,
                    ),
                )
            }
        }
        return results
    }

    fun interpretPauses(
        timelines: List<EpisodeTimeline>,
        sessions: List<PlaybackSessionRecord>,
        content: HierarchicalAnimeContent? = null,
        alignmentsByKey: Map<String, EditionTimelineAlignment> = emptyMap(),
        includeSpoilers: Boolean = false,
    ): List<PauseInterpretation> {
        val results = mutableListOf<PauseInterpretation>()
        val sessionsByEp = sessions.filter { !it.isImported }.groupBy { it.episodeKey }

        for (tl in timelines.filter { !it.isImported }) {
            val epSessions = sessionsByEp[tl.episodeKey].orEmpty()
            val scenes = content?.scenesForEpisode(tl.episodeKey)
                ?.filter { includeSpoilers || !it.isSpoilerSensitive }
                .orEmpty()
            val pauses = tl.pauses.ifEmpty { epSessions.flatMap { it.pauses } }
            for (pause in pauses) {
                val repeatedCount = pauses.count { abs(it.positionMs - pause.positionMs) <= 5_000L }
                val likelyInactivity = pause.durationMs >= INACTIVITY_PAUSE_MS || pause.reason != "user"
                val confounded = tl.isIncomplete ||
                    hasErrorNearInterval(
                        epSessions,
                        (pause.positionMs - 5_000L).coerceAtLeast(0L),
                        pause.positionMs + 5_000L,
                    )
                val matchedScene = findAlignedScene(
                    scenes = scenes,
                    episodeKey = tl.episodeKey,
                    observedEditionKey = tl.editionKey,
                    observedStartMs = (pause.positionMs - 1_000L).coerceAtLeast(0L),
                    observedEndMs = pause.positionMs + 1_000L,
                    observedDurationMs = tl.episodeDurationMs,
                    alignmentsByKey = alignmentsByKey,
                )
                val conf = when {
                    confounded || likelyInactivity -> 0.25f
                    repeatedCount >= 2 -> 0.65f
                    else -> 0.45f
                }
                results.add(
                    PauseInterpretation(
                        episodeKey = tl.episodeKey,
                        editionKey = tl.editionKey,
                        positionMs = pause.positionMs,
                        durationMs = pause.durationMs,
                        repeatedCount = repeatedCount,
                        likelyInactivity = likelyInactivity,
                        isConfounded = confounded,
                        confidence = conf,
                        matchedSceneId = matchedScene?.sceneId,
                    ),
                )
            }
        }
        return results
    }

    private fun findAlignedScene(
        scenes: List<SceneContentAnnotation>,
        episodeKey: String,
        observedEditionKey: String,
        observedStartMs: Long,
        observedEndMs: Long,
        observedDurationMs: Long?,
        alignmentsByKey: Map<String, EditionTimelineAlignment>,
    ): SceneContentAnnotation? {
        for (scene in scenes) {
            val refEd = scene.referenceEditionKey ?: continue
            val align = alignmentsByKey["$episodeKey|$observedEditionKey|$refEd"]
            val res = TimelineAlignmentEngine.alignInterval(
                observedStartMs = observedStartMs,
                observedEndMs = observedEndMs,
                observedEditionKey = observedEditionKey,
                referenceEditionKey = refEd,
                alignment = align,
                observedDurationMs = observedDurationMs,
            )
            if (res.canAttachToScene &&
                res.referenceStartMs != null &&
                res.referenceEndMs != null &&
                scene.overlaps(res.referenceStartMs, res.referenceEndMs)
            ) {
                return scene
            }
        }
        return null
    }

    private fun hasErrorNearInterval(
        epSessions: List<PlaybackSessionRecord>,
        startMs: Long,
        endMs: Long,
    ): Boolean {
        return epSessions.any { s ->
            (s.errorCategory != TechnicalErrorCategory.NONE || s.completionState == "ERROR" || s.isIncomplete) &&
                s.finalPositionMs in (startMs - 15_000L)..(endMs + 15_000L)
        }
    }

    private fun isHeuristicOpEdWindow(startMs: Long, endMs: Long, episodeDurationMs: Long?): Boolean {
        val dur = (endMs - startMs).coerceAtLeast(0L)
        if (dur !in 45_000L..120_000L) return false
        val inOpWindow = startMs <= 180_000L && endMs <= 270_000L
        val inEdWindow = episodeDurationMs != null &&
            episodeDurationMs > 300_000L &&
            startMs >= (episodeDurationMs - 240_000L)
        return inOpWindow || inEdWindow
    }

    companion object {
        const val MIN_MEANINGFUL_REPLAY_MS = 3_000L
        const val DIALOGUE_RECOVERY_MAX_MS = 25_000L
        const val MIN_MEANINGFUL_SKIP_MS = 5_000L
        const val INACTIVITY_PAUSE_MS = 10L * 60_000L
    }
}
