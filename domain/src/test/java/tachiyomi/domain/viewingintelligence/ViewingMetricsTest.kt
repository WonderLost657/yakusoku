package tachiyomi.domain.viewingintelligence

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.ytie.model.ActiveViewingWindow
import tachiyomi.domain.ytie.model.EpisodeTimelineReconstructor
import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.WatchedInterval
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ViewingMetricsTest {
    @Test
    fun `overlaps are counted once for unique coverage and seek gaps remain unobserved or seeked`() {
        val spans = editionCoverage(
            durationMs = 100,
            intervals = listOf(WatchedInterval(0, 40), WatchedInterval(30, 60)),
            seeks = listOf(SeekObservation(40, 80, SeekDirection.FORWARD, 0)),
        )
        assertEquals(60L, spans.filter { it.visits > 0 }.sumOf { it.endMs - it.startMs })
        assertEquals(10L, spans.filter { it.kind == CoverageKind.REPLAYED }.sumOf { it.endMs - it.startMs })
        assertEquals(20L, spans.filter { it.kind == CoverageKind.SEEKED }.sumOf { it.endMs - it.startMs })
        assertEquals(20L, spans.filter { it.kind == CoverageKind.UNOBSERVED }.sumOf { it.endMs - it.startMs })
    }

    @Test
    fun `activity buckets use local date and hour even with fractional timezone offsets`() {
        val activity = ViewingActivity(ZoneId.of("Asia/Kolkata"))
        activity.addStart(Instant.parse("2026-01-01T18:29:00Z").toEpochMilli())
        activity.addStart(Instant.parse("2026-01-01T18:30:00Z").toEpochMilli())
        activity.addStart(Instant.parse("2026-01-01T18:35:00Z").toEpochMilli())
        assertEquals(mapOf(LocalDate.of(2026, 1, 1) to 1L, LocalDate.of(2026, 1, 2) to 2L), activity.days)
        assertEquals(1L, activity.hours[23])
        assertEquals(2L, activity.hours[0])
    }

    @Test
    fun `timed checkpoints exclude pause buffering seeks and distinguish double speed`() {
        val playback = EpisodeTimelineReconstructor("edition")
        playback.onPlaybackStarted(0, 0, speed = 2f)
        playback.onPositionCheckpoint(2_000, 1_000)
        playback.onPause(2_000, 1_000, 11_000)
        playback.onResume(2_000, 4_000)
        playback.onPositionCheckpoint(4_000, 5_000)
        playback.onBufferingChanged(true, 4_000, 5_000)
        playback.onBufferingChanged(false, 4_000, 8_000)
        playback.onSeek(4_000, 15_000, 8_000, 18_000)
        playback.onPositionCheckpoint(17_000, 9_000)
        playback.onStopped(17_000, 9_000)
        assertEquals(
            listOf(
                ActiveViewingWindow(10_000, 11_000),
                ActiveViewingWindow(14_000, 15_000),
                ActiveViewingWindow(18_000, 19_000),
            ),
            playback.snapshotActiveViewingWindows(10_000, 0),
        )
        assertEquals(3_000L, playback.totalActiveWatchMs)
        assertEquals(6_000L, playback.totalMediaConsumedMs)
        assertEquals(3_000L, playback.totalPausedMs)
        assertEquals(3_000L, playback.totalBufferingMs)
    }

    @Test
    fun `timed activity clips to filters and splits observed milliseconds at midnight`() {
        val zone = ZoneId.of("Asia/Kolkata")
        val day = LocalDate.of(2026, 1, 1)
        val range = ViewingDateRange.fromLocalDates(day, day.plusDays(1), zone)
        val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val activity = ViewingActivity(zone)
        activity.addTimedWindow(midnight - 1500, midnight + 2000, range)
        assertEquals(mapOf(day to 1500L, day.plusDays(1) to 2000L), activity.timedActiveDays)
        val clipped = ViewingActivity(zone)
        clipped.addTimedWindow(midnight - 1500, midnight + 2000, ViewingDateRange.fromLocalDates(day, day, zone))
        assertEquals(mapOf(day to 1500L), clipped.timedActiveDays)
    }

    @Test
    fun yearBoundaryAndRepeatedHour() {
        val zone = ZoneId.of("America/New_York")
        for (day in listOf(LocalDate.of(2025, 12, 31), LocalDate.of(2026, 11, 1))) {
            val range = ViewingDateRange.fromLocalDates(day, day, zone)
            val activity = ViewingActivity(zone)
            activity.addTimedWindow(range.startUtcMs - 1000, range.endExclusiveUtcMs + 1000, range)
            val hours = if (day.monthValue == 11) 25L else 24L
            assertEquals(mapOf(day to hours * 3_600_000L), activity.timedActiveDays)
        }
    }

    @Test
    fun `range intersections use half open UTC bounds across timezone dates`() {
        val zone = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 3, 8)
        val range = ViewingDateRange.fromLocalDates(day, day, zone)
        assertEquals(23 * 60 * 60 * 1000L, range.endExclusiveUtcMs - range.startUtcMs)
        assertEquals(1_000L, range.intersectionDuration(range.startUtcMs - 1_000, range.startUtcMs + 1_000))
        assertEquals(0L, range.intersectionDuration(range.endExclusiveUtcMs, range.endExclusiveUtcMs + 1_000))
        assertEquals(0L, range.intersectionDuration(range.startUtcMs - 1_000, range.startUtcMs))
    }

    @Test
    fun `outcome ratios report insufficient coverage and do not change the denominator`() {
        assertNull(observedRatio(0, 0))
        assertNull(observedRatio(2, 2, 10))
        assertEquals(0.8, observedRatio(8, 10, 10))
    }

    @Test
    fun `median resamples unsorted gaps and averages the middle pair`() {
        assertNull(median(emptyList()))
        assertEquals(7L, median(listOf(9, 1, 7)))
        assertEquals(5L, median(listOf(9, 1, 7, 3)))
        assertEquals(0L, median(listOf(0, 0)))
    }
}
