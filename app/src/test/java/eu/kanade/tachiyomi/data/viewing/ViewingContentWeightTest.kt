package eu.kanade.tachiyomi.data.viewing

import dataanime.AnimeRows
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ViewingContentWeightTest {
    private fun row(episodes: Long, activeMs: Long?) = AnimeRows(
        anime_key = "anilist:1",
        anime_id = 1,
        title = "Fixture",
        sessions = episodes,
        episodes = episodes,
        completed = 0,
        active_ms = activeMs,
        first_start = 0,
        last_start = 0,
    )

    @Test
    fun `weighted content measures use the documented title episode and time units`() {
        val sample = row(episodes = 12, activeMs = 90_000)
        assertEquals(1L, ContentWeight.TITLES.value(sample))
        assertEquals(12L, ContentWeight.EPISODES.value(sample))
        assertEquals(90_000L, ContentWeight.ACTIVE_TIME.value(sample))
    }

    @Test
    fun `a title without measured time is excluded from time weighting instead of counting as zero`() {
        val sample = row(episodes = 3, activeMs = null)
        assertNull(ContentWeight.ACTIVE_TIME.value(sample))
        assertEquals(3L, ContentWeight.EPISODES.value(sample))
    }

    @Test
    fun `active time weights format as durations while count weights stay whole numbers`() {
        assertEquals("12", ContentWeight.EPISODES.format(12))
        assertEquals("1", ContentWeight.TITLES.format(1))
        assertEquals("1 min 30 s", ContentWeight.ACTIVE_TIME.format(90_000))
    }
}
