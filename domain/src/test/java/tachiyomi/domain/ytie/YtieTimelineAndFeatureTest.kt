package tachiyomi.domain.ytie

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeWithinPercentageOf
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EpisodeTimelineReconstructor
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PlaybackEdition
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.WatchLifecycleState
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieScreenContext
import tachiyomi.domain.ytie.service.YtieFeatureExtractor

class YtieTimelineAndFeatureTest {

    @Test
    fun `envelope validation rejects raw URLs, secrets, negative clocks and invalid speeds`() {
        val valid = YtieEventEnvelope(
            eventType = YtieEventType.PLAYBACK_STARTED,
            occurredAtUtcMs = 1_700_000_000_000L,
            timezoneOffsetMinutes = 0,
            timezoneId = "UTC",
            elapsedRealtimeMs = 10_000L,
            appSessionId = "app-1",
            canonicalAnimeKey = "anilist:12345",
            originScreen = YtieScreenContext.PLAYER.name,
            origin = EventOrigin.USER,
            payload = YtieEventPayload.Playback(stage = "started", positionMs = 0L, speed = 1.0f),
        )
        valid.validate().isSuccess shouldBe true

        valid.copy(canonicalAnimeKey = "https://stream.example.com/token=abc").validate().isFailure shouldBe true
        valid.copy(episodeKey = "Bearer secret-token").validate().isFailure shouldBe true
        valid.copy(occurredAtUtcMs = -1L).validate().isFailure shouldBe true
        valid.copy(payload = YtieEventPayload.Playback(stage = "started", speed = 0f)).validate().isFailure shouldBe
            true
    }

    @Test
    fun `timeline reconstruction handles continuous playback, seeks, pauses, buffering, background and 2x speed`() {
        val rec = EpisodeTimelineReconstructor(editionKey = "edition:sub-1080p")
        val epDuration = 24 * 60 * 1000L // 24m

        // Start at 0s, watch 120s at 1x speed
        rec.onPlaybackStarted(positionMs = 0L, monotonicMs = 1_000L, speed = 1.0f, durationMs = epDuration)
        rec.onPositionCheckpoint(positionMs = 60_000L, monotonicMs = 61_000L)
        rec.onPositionCheckpoint(positionMs = 120_000L, monotonicMs = 121_000L)

        // Pause for 30s at 120s -> paused time must NOT count as watched
        rec.onPause(positionMs = 120_000L, monotonicMs = 121_000L, utcMs = 1_000L)
        rec.onResume(positionMs = 120_000L, monotonicMs = 151_000L)

        // Buffering for 10s -> buffering time must NOT count as watched
        rec.onBufferingChanged(buffering = true, positionMs = 120_000L, monotonicMs = 151_000L)
        rec.onBufferingChanged(buffering = false, positionMs = 120_000L, monotonicMs = 161_000L)

        // Forward seek from 2m to 4m (skip OP/recap) -> 2m..4m must NOT count as watched
        rec.onSeek(fromMs = 120_000L, toMs = 240_000L, monotonicMs = 161_000L, utcMs = 2_000L)

        // Switch to 2x speed and watch 10m of media (4m -> 14m) in 5m real-world time
        rec.onSpeedChanged(newSpeed = 2.0f, positionMs = 240_000L, monotonicMs = 161_000L)
        rec.onPositionCheckpoint(positionMs = 840_000L, monotonicMs = 461_000L)

        // Background without PiP for 60s, position stays or drifts -> must NOT count as watched
        rec.onBackgroundedChanged(backgrounded = true, positionMs = 840_000L, monotonicMs = 461_000L)
        rec.onPositionCheckpoint(positionMs = 900_000L, monotonicMs = 521_000L)
        rec.onBackgroundedChanged(backgrounded = false, positionMs = 840_000L, monotonicMs = 521_000L)

        // Backward seek from 14m to 13m and replay 13m..14m
        rec.onSeek(fromMs = 840_000L, toMs = 780_000L, monotonicMs = 521_000L, utcMs = 3_000L)
        rec.onPositionCheckpoint(positionMs = 840_000L, monotonicMs = 551_000L)

        rec.onStopped(positionMs = 840_000L, monotonicMs = 551_000L)

        val intervals = rec.snapshotIntervals()
        // Covered: [0..120s], [240s..780s (v=1)], [780s..840s (v=2)]
        val uniqueCoverage = EpisodeTimeline.mergeNonOverlapping(intervals.map { it.startMs to it.endMs })
            .sumOf { it.second - it.first }
        uniqueCoverage shouldBe (120_000L + 600_000L) // 720_000ms = 12m, skipping [120s..240s]

        // Media consumed: 120s + 600s + 60s = 780_000ms
        rec.totalMediaConsumedMs shouldBe 780_000L
        // Real-world active watch: 120s (@1x) + 300s (@2x for 600s media) + 30s (@2x for 60s media) = 450_000ms
        rec.totalActiveWatchMs shouldBe 450_000L
        rec.totalPausedMs shouldBe 30_000L
        rec.totalBufferingMs shouldBe 10_000L
        rec.seekCount shouldBe 2
        rec.pauseCount shouldBe 1
        rec.bufferCount shouldBe 1

        val replays = intervals.filter { it.visitCount > 1 }
        replays shouldHaveSize 1
        replays.first().startMs shouldBe 780_000L
        replays.first().endMs shouldBe 840_000L
        replays.first().visitCount shouldBe 2
    }

    @Test
    fun `duplicate callbacks and position discontinuities do not corrupt coverage or replay counts`() {
        val rec = EpisodeTimelineReconstructor(editionKey = "edition:test")
        rec.onPlaybackStarted(0L, monotonicMs = 1_000L, speed = 1.0f, durationMs = 1_200_000L)
        rec.onPositionCheckpoint(30_000L, monotonicMs = 31_000L)
        // Duplicate/jitter callback within 250ms
        rec.onPositionCheckpoint(29_500L, monotonicMs = 31_100L)
        rec.onPositionCheckpoint(30_000L, monotonicMs = 31_200L)
        // Unexpected huge jump without seek event (discontinuity)
        rec.onPositionCheckpoint(300_000L, monotonicMs = 32_000L)
        rec.onPositionCheckpoint(330_000L, monotonicMs = 62_000L)
        rec.onStopped(330_000L, monotonicMs = 62_000L)

        val intervals = rec.snapshotIntervals()
        intervals.none { it.visitCount > 1 } shouldBe true
        val unique = EpisodeTimeline.mergeNonOverlapping(intervals.map { it.startMs to it.endMs })
            .sumOf { it.second - it.first }
        unique shouldBe 60_000L
    }

    @Test
    fun `pip mode preserves active viewing while background without pip pauses it`() {
        val rec = EpisodeTimelineReconstructor(editionKey = "edition:pip")
        rec.onPlaybackStarted(0L, monotonicMs = 1_000L, durationMs = 1_200_000L)
        rec.onPipChanged(inPip = true, monotonicMs = 1_000L)
        rec.onBackgroundedChanged(backgrounded = true, positionMs = 0L, monotonicMs = 1_000L)
        rec.onPositionCheckpoint(60_000L, monotonicMs = 61_000L)
        rec.onPipChanged(inPip = false, monotonicMs = 61_000L)
        rec.onStopped(60_000L, monotonicMs = 61_000L)

        rec.totalActiveWatchMs shouldBe 60_000L
        rec.totalPipMs shouldBe 60_000L
    }

    @Test
    fun `missing duration works gracefully without errors`() {
        val rec = EpisodeTimelineReconstructor(editionKey = "edition:unknown-dur")
        rec.onPlaybackStarted(0L, monotonicMs = 1_000L, durationMs = null)
        rec.onPositionCheckpoint(45_000L, monotonicMs = 46_000L)
        rec.onStopped(45_000L, monotonicMs = 46_000L)

        val tl = EpisodeTimelineReconstructor.mergeIntoTimeline(
            existing = null,
            canonicalAnimeKey = "anilist:1",
            localAnimeId = 1L,
            episodeKey = "ep:1",
            localEpisodeId = 10L,
            editionKey = "edition:unknown-dur",
            sourceId = 1L,
            session = PlaybackSessionRecord(
                playbackSessionId = "s1",
                appSessionId = "a1",
                canonicalAnimeKey = "anilist:1",
                localAnimeId = 1L,
                anilistId = 1,
                episodeKey = "ep:1",
                localEpisodeId = 10L,
                sourceId = 1L,
                editionKey = "edition:unknown-dur",
                startedAtUtcMs = 1000L,
                endedAtUtcMs = 46_000L,
                startedMonotonicMs = 1000L,
                endedMonotonicMs = 46_000L,
                initialPositionMs = 0L,
                finalPositionMs = 45_000L,
                episodeDurationMs = null,
                activeWatchMs = rec.totalActiveWatchMs,
                mediaConsumedMs = rec.totalMediaConsumedMs,
                pausedMs = 0L,
                bufferingMs = 0L,
                pipMs = 0L,
                wallClockMs = 45_000L,
                completionState = "PARTIAL",
                intervals = rec.snapshotIntervals(),
            ),
        )
        tl.coverageRatio() shouldBe null
        tl.skippedIntervals().shouldBeEmpty()
        tl.uniqueCoverageMs shouldBe 45_000L
    }

    @Test
    fun `different playback editions produce distinct edition keys and timelines`() {
        val sub =
            PlaybackEdition(
                sourceId = 17L,
                hosterName = "Mega",
                variantLabel = "1080p",
                resolutionHeight = 1080,
                streamLanguage = "JapaneseSub",
            )
        val dub =
            PlaybackEdition(
                sourceId = 17L,
                hosterName = "Mega",
                variantLabel = "1080p",
                resolutionHeight = 1080,
                streamLanguage = "EnglishDub",
            )
        (sub.editionKey != dub.editionKey) shouldBe true
    }

    @Test
    fun `feature extractor distinguishes rewatch, resume, error restart, explicit drop and inactivity`() {
        val now = 1_700_000_000_000L
        val extractor = YtieFeatureExtractor(nowUtcMs = { now })

        val errorSession = PlaybackSessionRecord(
            playbackSessionId = "p1",
            appSessionId = "a1",
            canonicalAnimeKey = "anilist:99",
            localAnimeId = 99L,
            anilistId = 99,
            episodeKey = "ep:1",
            localEpisodeId = 1L,
            sourceId = 17L,
            editionKey = "ed:1",
            startedAtUtcMs = now - 5_000_000L,
            endedAtUtcMs = now - 4_990_000L,
            startedMonotonicMs = 1000L,
            endedMonotonicMs = 11_000L,
            initialPositionMs = 0L,
            finalPositionMs = 5_000L,
            episodeDurationMs = 1_400_000L,
            activeWatchMs = 5_000L,
            mediaConsumedMs = 5_000L,
            pausedMs = 0L,
            bufferingMs = 0L,
            pipMs = 0L,
            wallClockMs = 10_000L,
            completionState = "ERROR",
            errorCategory = TechnicalErrorCategory.NETWORK_HTTP,
        )
        val completedSession = errorSession.copy(
            playbackSessionId = "p2",
            startedAtUtcMs = now - 4_000_000L,
            endedAtUtcMs = now - 2_600_000L,
            initialPositionMs = 5_000L,
            finalPositionMs = 1_400_000L,
            activeWatchMs = 1_395_000L,
            mediaConsumedMs = 1_395_000L,
            completionState = "COMPLETED",
            errorCategory = TechnicalErrorCategory.NONE,
        )
        val rewatchSession = completedSession.copy(
            playbackSessionId = "p3",
            startedAtUtcMs = now - 1_000_000L,
            endedAtUtcMs = now - 500_000L,
            initialPositionMs = 0L,
            finalPositionMs = 500_000L,
            activeWatchMs = 500_000L,
            mediaConsumedMs = 500_000L,
            completionState = "PARTIAL",
        )

        var timeline = EpisodeTimelineReconstructor.mergeIntoTimeline(
            null,
            "anilist:99",
            99L,
            "ep:1",
            1L,
            "ed:1",
            17L,
            errorSession,
        )
        timeline = EpisodeTimelineReconstructor.mergeIntoTimeline(
            timeline,
            "anilist:99",
            99L,
            "ep:1",
            1L,
            "ed:1",
            17L,
            completedSession,
        )
        timeline = EpisodeTimelineReconstructor.mergeIntoTimeline(
            timeline,
            "anilist:99",
            99L,
            "ep:1",
            1L,
            "ed:1",
            17L,
            rewatchSession,
        )

        timeline.rewatchCount shouldBe 1 // Only p3 after completion counts as rewatch; p2 was error restart!

        val epFeatures = extractor.extractEpisodeFeatures(
            "ep:1",
            listOf(timeline),
            listOf(errorSession, completedSession, rewatchSession),
        )
        epFeatures.errorRestartCount shouldBe 1
        epFeatures.rewatchCount shouldBe 1
        epFeatures.completed shouldBe true
        epFeatures.technicalFailureCount shouldBe 1

        // Inactive anime must NOT be marked EXPLICIT_DROPPED
        val inactiveAnime = extractor.extractAnimeFeatures(
            canonicalAnimeKey = "anilist:99",
            aggregate = null,
            events = emptyList(),
            sessions = listOf(
                errorSession.copy(
                    startedAtUtcMs = now - 40L * 86_400_000L,
                    endedAtUtcMs =
                    now - 40L * 86_400_000L,
                    errorCategory = TechnicalErrorCategory.NONE,
                    completionState = "PARTIAL",
                ),
            ),
            timelines = listOf(timeline.copy(completed = false)),
            explicitTrackerStatus = null,
            totalKnownEpisodes = 12,
        )
        inactiveAnime.watchLifecycleState shouldBe WatchLifecycleState.INACTIVE_UNFINISHED
        inactiveAnime.hasExplicitDropSignal shouldBe false

        // Explicit dropped status IS marked EXPLICIT_DROPPED
        val droppedAnime = extractor.extractAnimeFeatures(
            canonicalAnimeKey = "anilist:99",
            aggregate = null,
            events = emptyList(),
            sessions = listOf(completedSession),
            timelines = listOf(timeline),
            explicitTrackerStatus = YtieFeatureExtractor.TRACKER_STATUS_DROPPED,
            totalKnownEpisodes = 12,
        )
        droppedAnime.watchLifecycleState shouldBe WatchLifecycleState.EXPLICIT_DROPPED
        droppedAnime.hasExplicitDropSignal shouldBe true
    }
}
