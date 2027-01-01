package eu.kanade.tachiyomi.ui.home

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.ui.stats.EraBucket
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.library.anime.LibraryAnime

class EraAffinityRecommendationTest {

    private val engine = LocalAnimeRecommendationEngine()

    private fun libAnime(id: Long, title: String, genres: List<String>, favorite: Boolean = true): LibraryAnime {
        val anime = Anime.create().copy(
            id = id,
            title = title,
            genre = genres,
            favorite = favorite,
            status = SAnime.COMPLETED.toLong(),
        )
        return LibraryAnime(
            anime = anime,
            category = 0L,
            totalCount = 12L,
            seenCount = 12L,
            bookmarkCount = 0L,
            fillermarkCount = 0L,
            latestUpload = 0L,
            episodeFetchedAt = 0L,
            lastSeen = 0L,
        )
    }

    private fun candidate(id: String, title: String, year: String?, genres: List<String> = listOf("Thriller")) =
        HomeMediaItem(
            id = id,
            title = title,
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = "82%",
            format = "TV",
            year = year,
            status = "Completed",
            genres = genres,
        )

    @Test
    fun `era affinity populates dominant era and boosts matching candidate within normalized bounds`() {
        val library = listOf(
            libAnime(1L, "Monster", listOf("Thriller")),
            libAnime(2L, "Death Note", listOf("Thriller")),
        )
        val years = mapOf(1L to 2004, 2L to 2006)
        val profile = engine.buildTasteProfile(
            library = library,
            history = emptyList(),
            localAnimeById = library.associate { it.id to it.anime },
            yearByLocalAnimeId = years,
        )

        assertEquals(EraBucket.ERA_2000S, profile.dominantEra)
        assertEquals(1.0, profile.eraAffinities[EraBucket.ERA_2000S] ?: 0.0, 0.01)

        val eraMatch = engine.scoreCandidate(candidate("10", "Ergo Proxy", "2006"), profile, 0.82)
        val eraMismatch = engine.scoreCandidate(candidate("11", "Modern Thriller", "2024"), profile, 0.82)
        val missingYear = engine.scoreCandidate(candidate("12", "Timeless Thriller", null), profile, 0.82)

        assertTrue(eraMatch.totalScore in 0.0..1.0)
        assertTrue(eraMismatch.totalScore in 0.0..1.0)
        assertTrue(eraMatch.totalScore > eraMismatch.totalScore)
        assertTrue(eraMatch.totalScore > missingYear.totalScore)
    }

    @Test
    fun `cold start without release years leaves era affinities empty`() {
        val library = listOf(libAnime(1L, "Unknown Year Show", listOf("Drama")))
        val profile = engine.buildTasteProfile(
            library = library,
            history = emptyList(),
            localAnimeById = library.associate { it.id to it.anime },
        )

        assertNull(profile.dominantEra)
        assertTrue(profile.eraAffinities.isEmpty())
    }
}
