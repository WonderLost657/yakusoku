package eu.kanade.presentation.entries.anime.components

import eu.kanade.tachiyomi.data.backup.models.BackupEpisode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EpisodeProgressPresentationTest {
    private fun progress(positionMs: Long = 13_000L, durationMs: Long = 1_420_000L, seen: Boolean = false) =
        episodeProgressPresentation(positionMs, durationMs, seen)

    @Test fun `milliseconds format as seconds`() {
        assertEquals("0:13", formatEpisodeTime(13_000))
    }

    @Test fun `seconds format as minutes`() {
        assertEquals("23:40", formatEpisodeTime(1_420_000))
    }

    @Test fun `continue watching millisecond timecodes format accurately`() {
        assertEquals("1:55", formatEpisodeTime(115_000L))
        assertEquals("23:50", formatEpisodeTime(1_430_000L))
        assertEquals("1:15:00", formatEpisodeTime(4_500_000L))
        assertEquals("0:00", formatEpisodeTime(0L))
    }

    @Test fun `thirteen seconds of twenty three forty leaves twenty three twenty seven`() {
        assertEquals(1_407_000L, progress().remainingMs)
        assertEquals("23m left", progress().remainingLabel)
        assertEquals(13f / 1420f, progress().progressFraction!!, 0.00001f)
    }

    @Test fun `screenshot duration cannot produce 23366 minutes`() {
        assertEquals("23m left", progress(durationMs = 1_402_000).remainingLabel)
    }

    @Test fun `zero progress has no badge or progress bar`() {
        assertNull(progress(0).remainingLabel)
        assertNull(progress(0).progressFraction)
    }

    @Test fun `watched episode keeps full indicator without remaining badge`() {
        assertNull(progress(seen = true).remainingLabel)
        assertEquals(1f, progress(seen = true).progressFraction)
    }

    @Test fun `unknown negative duration has no badge`() {
        assertNull(progress(durationMs = -1).remainingLabel)
    }

    @Test fun `zero duration has no badge`() {
        assertNull(progress(durationMs = 0).remainingLabel)
    }

    @Test fun `negative position has no badge`() {
        assertNull(progress(-13_000).remainingLabel)
    }

    @Test fun `position beyond duration clamps indicator without subtracting below zero`() {
        assertNull(progress(2_000_000).remainingLabel)
        assertEquals(1f, progress(2_000_000).progressFraction)
    }

    @Test fun `position at duration has no remaining badge`() {
        assertNull(progress(1_420_000).remainingLabel)
    }

    @Test fun `corrupt sentinel values cannot overflow subtraction`() {
        listOf(Long.MIN_VALUE, Long.MAX_VALUE).forEach {
            assertNull(progress(it).remainingLabel)
            assertNull(progress(durationMs = it).remainingLabel)
        }
    }

    @Test fun `long valid media stays in long arithmetic`() {
        assertEquals("99999m left", progress(60_000, 6_000_000_000L).remainingLabel)
        assertEquals("1666:40:00", formatEpisodeTime(6_000_000_000L))
    }

    @Test fun `last subminute remains visible`() {
        assertEquals("<1m left", progress(1_419_999).remainingLabel)
    }

    @Test fun `restored progress keeps milliseconds and history unchanged`() {
        val stored = BackupEpisode("/1", "Episode", lastSecondSeen = 13_000, totalSeconds = 1_420_000)
        val restored = Json.decodeFromString<BackupEpisode>(Json.encodeToString(stored)).toEpisodeImpl()
        assertEquals("23m left", progress(restored.lastSecondSeen, restored.totalSeconds).remainingLabel)
        assertEquals(13_000L, restored.lastSecondSeen)
        assertEquals(1_420_000L, restored.totalSeconds)
    }

    @Test fun `corrupt restored values are omitted without rewriting history`() {
        val restored = BackupEpisode(
            "/1",
            "Episode",
            lastSecondSeen = -50,
            totalSeconds = Long.MAX_VALUE,
        ).toEpisodeImpl()
        assertNull(progress(restored.lastSecondSeen, restored.totalSeconds).remainingLabel)
        assertEquals(-50L, restored.lastSecondSeen)
        assertEquals(Long.MAX_VALUE, restored.totalSeconds)
    }
}
