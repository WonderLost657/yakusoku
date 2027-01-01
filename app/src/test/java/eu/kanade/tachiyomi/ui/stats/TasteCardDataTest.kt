package eu.kanade.tachiyomi.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteCardDataTest {

    @Test
    fun `cold start empty library produces safe defaults`() {
        val data = TasteCardData.fromRawStats(
            profileName = "   ",
            animeCompleted = -2,
            episodesWatched = 0,
            mangaCompleted = 0,
            chaptersRead = -5,
            genreWeights = emptyMap(),
            signatureCandidates = emptyList(),
        )

        assertTrue(data.isColdStart)
        assertNull(data.profileName)
        assertEquals(0, data.animeCompleted)
        assertEquals(0, data.chaptersRead)
        assertTrue(data.topGenres.isEmpty())
        assertTrue(data.signatureTitles.isEmpty())
        assertEquals("0", TasteCardData.formatStatValue(data.animeCompleted))
        assertEquals("100% Local-First · getyakusoku.vercel.app", TasteCardData.FOOTER_TEXT)
    }

    @Test
    fun `normalizes top 5 genres and deduplicates top 3 signature titles`() {
        val data = TasteCardData.fromRawStats(
            profileName = "Bhaswat",
            animeCompleted = 42,
            episodesWatched = 1234,
            mangaCompleted = 18,
            chaptersRead = 2500,
            genreWeights = mapOf(
                "action" to 10.0,
                "Action" to 5.0,
                "Drama" to 10.0,
                "Mystery" to 8.0,
                "Fantasy" to 6.0,
                "Sci-Fi" to 4.0,
                "Comedy" to 1.0,
                "Ignored" to 0.0,
                "Negative" to -3.0,
            ),
            signatureCandidates = listOf(
                "Monster" to 180L,
                "monster" to 120L,
                "Frieren" to 220L,
                "Vagabond" to 200L,
                "Pluto" to 150L,
                "   " to 999L,
            ),
        )

        assertFalse(data.isColdStart)
        assertEquals("Bhaswat", data.profileName)
        assertEquals("1,234", TasteCardData.formatStatValue(data.episodesWatched))
        assertEquals(5, data.topGenres.size)
        assertEquals("Action", data.topGenres.first().first)
        assertEquals(listOf("Frieren", "Vagabond", "Monster"), data.signatureTitles)
        val fractionSum = data.topGenres.sumOf { it.second.toDouble() }
        assertEquals(1.0, fractionSum, 0.01)
    }
}
