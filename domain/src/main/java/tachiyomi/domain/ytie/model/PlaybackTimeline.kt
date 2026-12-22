package tachiyomi.domain.ytie.model

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

@Serializable
data class WatchedInterval(
    val startMs: Long,
    val endMs: Long,
    val visitCount: Int = 1,
    val realWorldWatchMs: Long = (endMs - startMs).coerceAtLeast(0L),
    val editionKey: String? = null,
) {
    val mediaDurationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

@Serializable
data class PauseObservation(
    val positionMs: Long,
    val durationMs: Long,
    val occurredAtUtcMs: Long,
    val reason: String = "user",
)

@Serializable
data class SeekObservation(
    val fromMs: Long,
    val toMs: Long,
    val direction: SeekDirection,
    val occurredAtUtcMs: Long,
) {
    val deltaMs: Long get() = toMs - fromMs
}

@Serializable
data class SkippedInterval(
    val startMs: Long,
    val endMs: Long,
    val count: Int = 1,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

@Serializable
data class EpisodeTimeline(
    val canonicalAnimeKey: String?,
    val localAnimeId: Long?,
    val episodeKey: String,
    val localEpisodeId: Long?,
    val editionKey: String,
    val sourceId: Long?,
    val episodeDurationMs: Long?,
    val intervals: List<WatchedInterval> = emptyList(),
    val pauses: List<PauseObservation> = emptyList(),
    val seeks: List<SeekObservation> = emptyList(),
    val uniqueCoverageMs: Long = 0L,
    val totalMediaConsumedMs: Long = 0L,
    val activeWatchMs: Long = 0L,
    val sessionCount: Int = 0,
    val rewatchCount: Int = 0,
    val lastPositionMs: Long = 0L,
    val completed: Boolean = false,
    val firstWatchedUtcMs: Long? = null,
    val lastWatchedUtcMs: Long? = null,
    val isImported: Boolean = false,
    val isIncomplete: Boolean = false,
    val incompleteReason: String? = null,
) {
    fun replayIntervals(): List<WatchedInterval> = intervals.filter { it.visitCount > 1 }

    fun skippedIntervals(): List<SkippedInterval> {
        val dur = episodeDurationMs?.takeIf { it > 0L } ?: return emptyList()
        val covered = mergeNonOverlapping(intervals.map { it.startMs to it.endMs })
        val skips = mutableListOf<SkippedInterval>()
        var cursor = 0L
        for ((s, e) in covered) {
            if (s > cursor) {
                skips.add(SkippedInterval(cursor, s))
            }
            cursor = max(cursor, e)
        }
        if (cursor < dur && lastPositionMs > cursor) {
            skips.add(SkippedInterval(cursor, min(dur, lastPositionMs)))
        }
        return skips
    }

    fun coverageRatio(): Float? {
        val dur = episodeDurationMs?.takeIf { it > 0L } ?: return null
        return (uniqueCoverageMs.toDouble() / dur.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        fun mergeNonOverlapping(ranges: List<Pair<Long, Long>>): List<Pair<Long, Long>> {
            if (ranges.isEmpty()) return emptyList()
            val sorted = ranges.filter { it.second > it.first }.sortedBy { it.first }
            if (sorted.isEmpty()) return emptyList()
            val merged = mutableListOf<Pair<Long, Long>>()
            var current = sorted.first()
            for (i in 1 until sorted.size) {
                val next = sorted[i]
                if (next.first <= current.second) {
                    current = current.first to max(current.second, next.second)
                } else {
                    merged.add(current)
                    current = next
                }
            }
            merged.add(current)
            return merged
        }
    }
}

/** A positive-progress active interval measured by the monotonic clock. */
@Serializable
data class ActiveViewingWindow(val startUtcMs: Long, val endUtcMs: Long)

@Serializable
data class PlaybackSessionRecord(
    val playbackSessionId: String,
    val appSessionId: String,
    val canonicalAnimeKey: String?,
    val localAnimeId: Long?,
    val anilistId: Int?,
    val episodeKey: String,
    val localEpisodeId: Long?,
    val sourceId: Long?,
    val editionKey: String,
    val startedAtUtcMs: Long,
    val endedAtUtcMs: Long?,
    val startedMonotonicMs: Long,
    val endedMonotonicMs: Long?,
    val initialPositionMs: Long,
    val finalPositionMs: Long,
    val episodeDurationMs: Long?,
    val activeWatchMs: Long,
    val mediaConsumedMs: Long,
    val pausedMs: Long,
    val bufferingMs: Long,
    val pipMs: Long,
    val wallClockMs: Long,
    val completionState: String,
    val interruptionReason: String? = null,
    val errorCategory: TechnicalErrorCategory = TechnicalErrorCategory.NONE,
    val lastSpeed: Float = 1.0f,
    val selectedLanguage: String? = null,
    val selectedQuality: String? = null,
    val seekCount: Int = 0,
    val pauseCount: Int = 0,
    val bufferCount: Int = 0,
    val intervals: List<WatchedInterval> = emptyList(),
    val pauses: List<PauseObservation> = emptyList(),
    val seeks: List<SeekObservation> = emptyList(),
    val isImported: Boolean = false,
    val isIncomplete: Boolean = false,
    val incompleteReason: String? = null,
    val activeViewingWindows: List<ActiveViewingWindow> = emptyList(),
)

/**
 * Stateful, deterministic episode timeline reconstructor for a single playback session.
 *
 * Converts state transitions and periodic position checkpoints into accurate watched
 * intervals without storing per-second database records or counting seek skips, pauses,
 * buffering, or non-PiP background time as watched media.
 */
class EpisodeTimelineReconstructor(
    private val editionKey: String,
    private val mergeAdjacentGapMs: Long = DEFAULT_MERGE_GAP_MS,
    private val duplicateCallbackJitterMs: Long = DEFAULT_JITTER_MS,
    private val maxReasonableJumpWithoutSeekMs: Long = DEFAULT_DISCONTINUITY_MS,
) {
    private val rawSegments = mutableListOf<WatchedInterval>()
    private val activeMonoWindows = mutableListOf<Pair<Long, Long>>()
    private val pauseList = mutableListOf<PauseObservation>()
    private val seekList = mutableListOf<SeekObservation>()

    private var isActivelyPlaying = false
    private var isPaused = false
    private var isBuffering = false
    private var isBackgroundedNonPip = false
    private var isPip = false
    private var currentSpeed = 1.0f

    private var activeSegmentStartMediaMs: Long? = null
    private var activeSegmentLastMediaMs: Long? = null
    private var activeSegmentStartMonoMs: Long? = null
    private var activeSegmentLastMonoMs: Long? = null
    private var activeSegmentRealMs: Long = 0L

    private var pauseStartMonoMs: Long? = null
    private var pausePositionMs: Long? = null
    private var pauseUtcMs: Long = 0L
    private var pauseReason: String = "user"

    private var bufferStartMonoMs: Long? = null

    private var pipSegmentStartMonoMs: Long? = null

    var totalActiveWatchMs: Long = 0L
        private set
    var totalMediaConsumedMs: Long = 0L
        private set
    var totalPausedMs: Long = 0L
        private set
    var totalBufferingMs: Long = 0L
        private set
    var totalPipMs: Long = 0L
        private set
    var lastObservedPositionMs: Long = 0L
        private set
    var episodeDurationMs: Long? = null
        private set
    var seekCount: Int = 0
        private set
    var pauseCount: Int = 0
        private set
    var bufferCount: Int = 0
        private set
    var hasIncompleteObservation: Boolean = false
        private set
    var incompleteReason: String? = null
        private set

    fun markIncomplete(reason: String) {
        hasIncompleteObservation = true
        if (incompleteReason == null) {
            incompleteReason = reason
        }
    }

    private val isActuallyWatching: Boolean
        get() = isActivelyPlaying && !isPaused && !isBuffering && !isBackgroundedNonPip

    fun onDurationKnown(durationMs: Long) {
        if (durationMs > 0L) {
            episodeDurationMs = durationMs
        }
    }

    fun onPlaybackStarted(positionMs: Long, monotonicMs: Long, speed: Float = 1.0f, durationMs: Long? = null) {
        if (durationMs != null && durationMs > 0L) episodeDurationMs = durationMs
        val clampedPos = clampPosition(positionMs)
        currentSpeed = speed.coerceIn(0.1f, 16f)
        isActivelyPlaying = true
        isPaused = false
        isBuffering = false
        isBackgroundedNonPip = false
        lastObservedPositionMs = clampedPos
        openSegmentIfNeeded(clampedPos, monotonicMs)
    }

    fun onPositionCheckpoint(positionMs: Long, monotonicMs: Long) {
        val clampedPos = clampPosition(positionMs)
        val lastPos = lastObservedPositionMs
        lastObservedPositionMs = clampedPos

        if (!isActuallyWatching) return

        val segLastMedia = activeSegmentLastMediaMs
        val segLastMono = activeSegmentLastMonoMs
        if (segLastMedia == null || segLastMono == null) {
            openSegmentIfNeeded(clampedPos, monotonicMs)
            return
        }

        // Ignore duplicate callbacks at the same or slightly jittered position
        val mediaDelta = clampedPos - segLastMedia
        val monoDelta = (monotonicMs - segLastMono).coerceAtLeast(0L)
        if (mediaDelta in -duplicateCallbackJitterMs..0L && monoDelta < 250L) {
            return
        }

        // Large unexpected jump without explicit seek event: treat as discontinuity, not watched!
        val expectedMaxMediaAdvance = (monoDelta * currentSpeed).toLong() + maxReasonableJumpWithoutSeekMs
        if (mediaDelta < -duplicateCallbackJitterMs || mediaDelta > expectedMaxMediaAdvance) {
            closeActiveSegment(segLastMedia, segLastMono)
            openSegmentIfNeeded(clampedPos, monotonicMs)
            return
        }

        if (mediaDelta > 0L) {
            val realDelta = computeBoundedRealDelta(mediaDelta, monoDelta)
            if (monoDelta in 1L..5_000L &&
                realDelta == monoDelta &&
                mediaDelta <= monoDelta * currentSpeed + duplicateCallbackJitterMs
            ) {
                val previous = activeMonoWindows.lastOrNull()
                if (previous?.second == segLastMono) {
                    activeMonoWindows[activeMonoWindows.lastIndex] = previous.first to monotonicMs
                } else if (activeMonoWindows.size < 4096) {
                    activeMonoWindows.add(segLastMono to monotonicMs)
                }
            }
            activeSegmentLastMediaMs = clampedPos
            activeSegmentLastMonoMs = monotonicMs
            activeSegmentRealMs += realDelta
        } else {
            // Position did not advance; advance only if monotonic time barely ticked, do not count paused frame
            activeSegmentLastMonoMs = monotonicMs
        }
    }

    fun onPause(positionMs: Long, monotonicMs: Long, utcMs: Long, reason: String = "user") {
        val clampedPos = clampPosition(positionMs)
        onPositionCheckpoint(clampedPos, monotonicMs)
        if (!isPaused) {
            closeActiveSegment(clampedPos, monotonicMs)
            isPaused = true
            pauseCount++
            pauseStartMonoMs = monotonicMs
            pausePositionMs = clampedPos
            pauseUtcMs = utcMs
            pauseReason = reason
        }
    }

    fun onResume(positionMs: Long, monotonicMs: Long) {
        val clampedPos = clampPosition(positionMs)
        if (isPaused) {
            closePauseIfOpen(monotonicMs)
            isPaused = false
        }
        lastObservedPositionMs = clampedPos
        if (isActuallyWatching) {
            openSegmentIfNeeded(clampedPos, monotonicMs)
        }
    }

    fun onSeek(fromMs: Long, toMs: Long, monotonicMs: Long, utcMs: Long) {
        val clampedFrom = clampPosition(fromMs)
        val clampedTo = clampPosition(toMs)
        // Advance current segment only up to fromMs if close to current tracking
        val segLast = activeSegmentLastMediaMs
        if (isActuallyWatching &&
            segLast != null &&
            clampedFrom > segLast &&
            (clampedFrom - segLast) <= maxReasonableJumpWithoutSeekMs
        ) {
            onPositionCheckpoint(clampedFrom, monotonicMs)
        }
        closeActiveSegment(activeSegmentLastMediaMs ?: clampedFrom, monotonicMs)

        val direction = when {
            clampedTo > clampedFrom -> SeekDirection.FORWARD
            clampedTo < clampedFrom -> SeekDirection.BACKWARD
            else -> SeekDirection.JUMP
        }
        // Deduplicate rapid micro-seeks emitted from scrubber drags
        val lastSeek = seekList.lastOrNull()
        if (lastSeek != null && (utcMs - lastSeek.occurredAtUtcMs) < 400L && lastSeek.direction == direction) {
            seekList[seekList.lastIndex] = lastSeek.copy(toMs = clampedTo, occurredAtUtcMs = utcMs)
        } else {
            seekCount++
            seekList.add(SeekObservation(clampedFrom, clampedTo, direction, utcMs))
        }

        lastObservedPositionMs = clampedTo
        if (isActuallyWatching) {
            openSegmentIfNeeded(clampedTo, monotonicMs)
        }
    }

    fun onBufferingChanged(buffering: Boolean, positionMs: Long, monotonicMs: Long) {
        val clampedPos = clampPosition(positionMs)
        if (buffering == isBuffering) return
        if (buffering) {
            onPositionCheckpoint(clampedPos, monotonicMs)
            closeActiveSegment(clampedPos, monotonicMs)
            isBuffering = true
            bufferCount++
            bufferStartMonoMs = monotonicMs
        } else {
            bufferStartMonoMs?.let { start ->
                totalBufferingMs += (monotonicMs - start).coerceAtLeast(0L)
            }
            bufferStartMonoMs = null
            isBuffering = false
            lastObservedPositionMs = clampedPos
            if (isActuallyWatching) {
                openSegmentIfNeeded(clampedPos, monotonicMs)
            }
        }
    }

    fun onSpeedChanged(newSpeed: Float, positionMs: Long, monotonicMs: Long) {
        val clampedSpeed = newSpeed.coerceIn(0.1f, 16f)
        if (clampedSpeed == currentSpeed) return
        onPositionCheckpoint(positionMs, monotonicMs)
        currentSpeed = clampedSpeed
    }

    fun onPipChanged(inPip: Boolean, monotonicMs: Long) {
        if (inPip == isPip) return
        isPip = inPip
        if (inPip) {
            pipSegmentStartMonoMs = monotonicMs
            if (isBackgroundedNonPip) {
                isBackgroundedNonPip = false
                if (isActuallyWatching) {
                    openSegmentIfNeeded(lastObservedPositionMs, monotonicMs)
                }
            }
        } else {
            pipSegmentStartMonoMs?.let { start ->
                totalPipMs += (monotonicMs - start).coerceAtLeast(0L)
            }
            pipSegmentStartMonoMs = null
        }
    }

    fun onBackgroundedChanged(backgrounded: Boolean, positionMs: Long, monotonicMs: Long) {
        val effectiveBackgroundNonPip = backgrounded && !isPip
        if (effectiveBackgroundNonPip == isBackgroundedNonPip) return
        if (effectiveBackgroundNonPip) {
            onPositionCheckpoint(positionMs, monotonicMs)
            closeActiveSegment(clampPosition(positionMs), monotonicMs)
            isBackgroundedNonPip = true
        } else {
            isBackgroundedNonPip = false
            if (isActuallyWatching) {
                openSegmentIfNeeded(clampPosition(positionMs), monotonicMs)
            }
        }
    }

    fun onStopped(positionMs: Long, monotonicMs: Long) {
        val clampedPos = clampPosition(positionMs)
        onPositionCheckpoint(clampedPos, monotonicMs)
        closeActiveSegment(clampedPos, monotonicMs)
        closePauseIfOpen(monotonicMs)
        bufferStartMonoMs?.let { start ->
            totalBufferingMs += (monotonicMs - start).coerceAtLeast(0L)
        }
        bufferStartMonoMs = null
        pipSegmentStartMonoMs?.let { start ->
            totalPipMs += (monotonicMs - start).coerceAtLeast(0L)
        }
        pipSegmentStartMonoMs = null
        isActivelyPlaying = false
    }

    fun snapshotIntervals(): List<WatchedInterval> {
        val combined = rawSegments.toMutableList()
        val s = activeSegmentStartMediaMs
        val e = activeSegmentLastMediaMs
        if (s != null && e != null && e > s) {
            combined.add(
                WatchedInterval(
                    startMs = s,
                    endMs = e,
                    visitCount = 1,
                    realWorldWatchMs = activeSegmentRealMs.coerceAtLeast(0L),
                    editionKey = editionKey,
                ),
            )
        }
        return consolidateIntervals(combined, mergeAdjacentGapMs)
    }

    fun snapshotActiveViewingWindows(sessionUtcMs: Long, sessionMonotonicMs: Long): List<ActiveViewingWindow> =
        activeMonoWindows.map { (start, end) ->
            ActiveViewingWindow(sessionUtcMs + (start - sessionMonotonicMs), sessionUtcMs + (end - sessionMonotonicMs))
        }

    fun snapshotPauses(): List<PauseObservation> = pauseList.toList()

    fun snapshotSeeks(): List<SeekObservation> = seekList.toList()

    private fun openSegmentIfNeeded(positionMs: Long, monotonicMs: Long) {
        if (activeSegmentStartMediaMs == null) {
            activeSegmentStartMediaMs = positionMs
            activeSegmentLastMediaMs = positionMs
            activeSegmentStartMonoMs = monotonicMs
            activeSegmentLastMonoMs = monotonicMs
            activeSegmentRealMs = 0L
        }
    }

    private fun closeActiveSegment(endPosMs: Long, monotonicMs: Long) {
        val startPos = activeSegmentStartMediaMs ?: return
        val lastPos = activeSegmentLastMediaMs ?: startPos
        val finalEnd = max(lastPos, endPosMs)
        if (finalEnd > startPos) {
            val mediaDelta = finalEnd - startPos
            val monoDelta = (monotonicMs - (activeSegmentStartMonoMs ?: monotonicMs)).coerceAtLeast(0L)
            val realMs = if (activeSegmentRealMs > 0L) {
                activeSegmentRealMs
            } else {
                computeBoundedRealDelta(mediaDelta, monoDelta)
            }
            rawSegments.add(
                WatchedInterval(
                    startMs = startPos,
                    endMs = finalEnd,
                    visitCount = 1,
                    realWorldWatchMs = realMs,
                    editionKey = editionKey,
                ),
            )
            totalMediaConsumedMs += mediaDelta
            totalActiveWatchMs += realMs
        }
        activeSegmentStartMediaMs = null
        activeSegmentLastMediaMs = null
        activeSegmentStartMonoMs = null
        activeSegmentLastMonoMs = null
        activeSegmentRealMs = 0L
    }

    private fun closePauseIfOpen(monotonicMs: Long) {
        val startMono = pauseStartMonoMs ?: return
        val dur = (monotonicMs - startMono).coerceAtLeast(0L)
        totalPausedMs += dur
        pausePositionMs?.let { pos ->
            pauseList.add(
                PauseObservation(
                    positionMs = pos,
                    durationMs = dur,
                    occurredAtUtcMs = pauseUtcMs,
                    reason = pauseReason,
                ),
            )
        }
        pauseStartMonoMs = null
        pausePositionMs = null
    }

    private fun computeBoundedRealDelta(mediaDeltaMs: Long, monoDeltaMs: Long): Long {
        if (mediaDeltaMs <= 0L) return 0L
        val speedAdjusted = (mediaDeltaMs / currentSpeed).toLong().coerceAtLeast(1L)
        return if (monoDeltaMs > 0L) min(monoDeltaMs, speedAdjusted * 2L) else speedAdjusted
    }

    private fun clampPosition(positionMs: Long): Long {
        val nonNeg = positionMs.coerceAtLeast(0L)
        val dur = episodeDurationMs?.takeIf { it > 0L }
        return if (dur != null) min(nonNeg, dur) else nonNeg
    }

    companion object {
        const val DEFAULT_MERGE_GAP_MS = 2_000L
        const val DEFAULT_JITTER_MS = 1_500L
        const val DEFAULT_DISCONTINUITY_MS = 15_000L

        /**
         * Consolidates adjacent/overlapping intervals while preserving replay counts
         * when two distinct visits overlap significantly.
         */
        fun consolidateIntervals(
            segments: List<WatchedInterval>,
            mergeGapMs: Long = DEFAULT_MERGE_GAP_MS,
            minReplayOverlapMs: Long = 3_000L,
        ): List<WatchedInterval> {
            val valid = segments.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
            if (valid.isEmpty()) return emptyList()

            val result = mutableListOf<WatchedInterval>()
            var current = valid.first()

            for (i in 1 until valid.size) {
                val next = valid[i]
                if (next.editionKey != current.editionKey) {
                    result.add(current)
                    current = next
                    continue
                }
                val overlap = min(current.endMs, next.endMs) - max(current.startMs, next.startMs)
                if (overlap >= minReplayOverlapMs) {
                    // Genuine overlapping visit / replay: split or increment visitCount on overlapped core
                    if (next.startMs > current.startMs) {
                        result.add(
                            current.copy(
                                endMs = next.startMs,
                                realWorldWatchMs = proportionalRealMs(current, current.startMs, next.startMs),
                            ),
                        )
                    }
                    val overlapStart = max(current.startMs, next.startMs)
                    val overlapEnd = min(current.endMs, next.endMs)
                    val overlapReal = proportionalRealMs(current, overlapStart, overlapEnd) +
                        proportionalRealMs(next, overlapStart, overlapEnd)
                    result.add(
                        WatchedInterval(
                            startMs = overlapStart,
                            endMs = overlapEnd,
                            visitCount = current.visitCount + next.visitCount,
                            realWorldWatchMs = overlapReal,
                            editionKey = current.editionKey,
                        ),
                    )
                    val tailStart = overlapEnd
                    val tailEnd = max(current.endMs, next.endMs)
                    if (tailEnd > tailStart) {
                        val tailSource = if (next.endMs >= current.endMs) next else current
                        current = WatchedInterval(
                            startMs = tailStart,
                            endMs = tailEnd,
                            visitCount = tailSource.visitCount,
                            realWorldWatchMs = proportionalRealMs(tailSource, tailStart, tailEnd),
                            editionKey = current.editionKey,
                        )
                    } else {
                        current = result.removeAt(result.lastIndex)
                    }
                } else if (next.startMs <= current.endMs + mergeGapMs && next.visitCount == current.visitCount) {
                    current = current.copy(
                        endMs = max(current.endMs, next.endMs),
                        realWorldWatchMs = current.realWorldWatchMs + next.realWorldWatchMs,
                    )
                } else {
                    result.add(current)
                    current = next
                }
            }
            result.add(current)
            return result
        }

        /**
         * Merges an existing episode timeline with newly observed session intervals/pauses/seeks
         * without distorting unique coverage or double-counting duplicate segments.
         */
        fun mergeIntoTimeline(
            existing: EpisodeTimeline?,
            canonicalAnimeKey: String?,
            localAnimeId: Long?,
            episodeKey: String,
            localEpisodeId: Long?,
            editionKey: String,
            sourceId: Long?,
            session: PlaybackSessionRecord,
            mergeGapMs: Long = DEFAULT_MERGE_GAP_MS,
        ): EpisodeTimeline {
            val mergedIntervals = consolidateIntervals(
                (existing?.intervals.orEmpty() + session.intervals),
                mergeGapMs = mergeGapMs,
            )
            val uniqueCoverage = EpisodeTimeline.mergeNonOverlapping(
                mergedIntervals.map { it.startMs to it.endMs },
            ).sumOf { it.second - it.first }

            val mergedPauses = (existing?.pauses.orEmpty() + session.pauses).takeLast(200)
            val mergedSeeks = (existing?.seeks.orEmpty() + session.seeks).takeLast(200)
            val duration = session.episodeDurationMs?.takeIf { it > 0L } ?: existing?.episodeDurationMs
            val completed = (existing?.completed == true) || (session.completionState == "COMPLETED")
            val isGenuineNewSession = session.activeWatchMs > 0L || session.mediaConsumedMs > 0L
            val newSessionCount = (existing?.sessionCount ?: 0) + if (isGenuineNewSession) 1 else 0

            // Genuine rewatch: already completed previously AND a new session watched >= 20% or >= 60s
            val prevCompleted = existing?.completed == true
            val isGenuineRewatch = prevCompleted &&
                (
                    session.mediaConsumedMs >= 60_000L ||
                        (duration != null && duration > 0L && session.mediaConsumedMs >= duration * 0.20)
                    )
            val newRewatchCount = (existing?.rewatchCount ?: 0) + if (isGenuineRewatch) 1 else 0

            return EpisodeTimeline(
                canonicalAnimeKey = canonicalAnimeKey ?: existing?.canonicalAnimeKey,
                localAnimeId = localAnimeId ?: existing?.localAnimeId,
                episodeKey = episodeKey,
                localEpisodeId = localEpisodeId ?: existing?.localEpisodeId,
                editionKey = editionKey,
                sourceId = sourceId ?: existing?.sourceId,
                episodeDurationMs = duration,
                intervals = mergedIntervals,
                pauses = mergedPauses,
                seeks = mergedSeeks,
                uniqueCoverageMs = uniqueCoverage,
                totalMediaConsumedMs = (existing?.totalMediaConsumedMs ?: 0L) + session.mediaConsumedMs,
                activeWatchMs = (existing?.activeWatchMs ?: 0L) + session.activeWatchMs,
                sessionCount = newSessionCount,
                rewatchCount = newRewatchCount,
                lastPositionMs = session.finalPositionMs.takeIf { it > 0L } ?: (existing?.lastPositionMs ?: 0L),
                completed = completed,
                firstWatchedUtcMs = listOfNotNull(existing?.firstWatchedUtcMs, session.startedAtUtcMs).minOrNull(),
                lastWatchedUtcMs = listOfNotNull(
                    existing?.lastWatchedUtcMs,
                    session.endedAtUtcMs ?: session.startedAtUtcMs,
                ).maxOrNull(),
                isImported = (existing?.isImported ?: false) && session.isImported,
                isIncomplete = (existing?.isIncomplete ?: false) || session.isIncomplete,
                incompleteReason = session.incompleteReason ?: existing?.incompleteReason,
            )
        }

        private fun proportionalRealMs(interval: WatchedInterval, subStart: Long, subEnd: Long): Long {
            val total = interval.mediaDurationMs
            if (total <= 0L) return 0L
            val sub = (subEnd - subStart).coerceAtLeast(0L)
            return ((interval.realWorldWatchMs.toDouble() * sub) / total).toLong()
        }
    }
}
