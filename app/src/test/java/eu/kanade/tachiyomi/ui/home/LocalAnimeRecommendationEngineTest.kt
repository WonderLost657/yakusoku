/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.home

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime

class LocalAnimeRecommendationEngineTest {

    private val engine = LocalAnimeRecommendationEngine()

    private fun createAnime(
        id: Long,
        title: String,
        genres: List<String>?,
    ): Anime {
        val anime = mockk<Anime>()
        every { anime.id } returns id
        every { anime.title } returns title
        every { anime.genre } returns genres
        return anime
    }

    private fun createLibraryAnime(
        id: Long,
        title: String,
        genres: List<String>?,
        seenCount: Long = 1,
        totalCount: Long = 12,
    ): LibraryAnime {
        val anime = createAnime(id, title, genres)
        val lib = mockk<LibraryAnime>()
        every { lib.id } returns id
        every { lib.anime } returns anime
        every { lib.seenCount } returns seenCount
        every { lib.totalCount } returns totalCount
        return lib
    }

    private fun createHistory(
        animeId: Long,
        title: String,
    ): AnimeHistoryWithRelations {
        val history = mockk<AnimeHistoryWithRelations>()
        every { history.animeId } returns animeId
        every { history.title } returns title
        return history
    }

    private fun createMediaItem(
        id: String,
        title: String,
        genres: List<String> = emptyList(),
        score: String? = "85%",
        bannerUrl: String? = "https://example.com/banner.jpg",
    ): HomeMediaItem {
        return HomeMediaItem(
            id = id,
            title = title,
            coverUrl = "https://example.com/cover.jpg",
            bannerUrl = bannerUrl,
            description = "Description for $title",
            score = score,
            format = "TV",
            year = "2024",
            status = "Completed",
            genres = genres,
        )
    }

    @Test
    fun `buildGenreProfile aggregates weights from history and library`() {
        val anime1 = createAnime(1L, "Cowboy Bebop", listOf("Action", "Sci-Fi"))
        val anime2 = createAnime(2L, "Trigun", listOf("Action", "Comedy"))

        val library = listOf(
            createLibraryAnime(1L, "Cowboy Bebop", listOf("Action", "Sci-Fi")),
            createLibraryAnime(2L, "Trigun", listOf("Action", "Comedy")),
        )
        val history = listOf(
            createHistory(1L, "Cowboy Bebop"),
            createHistory(1L, "Cowboy Bebop"), // 2 watch events
        )

        val localMap = mapOf(1L to anime1, 2L to anime2)

        val profile = engine.buildGenreProfile(library, history, localMap)

        // Action: 2 from library (1 each) + 4 from history (2 each * 2 events) = 6
        assertEquals(6, profile["action"])
        // Sci-Fi: 1 from library + 4 from history = 5
        assertEquals(5, profile["sci-fi"])
        // Comedy: 1 from library + 0 from history = 1
        assertEquals(1, profile["comedy"])
    }

    @Test
    fun `genre overlap ranks matching candidates higher`() {
        val anime1 = createAnime(1L, "Frieren", listOf("Fantasy", "Adventure"))
        val library = listOf(createLibraryAnime(1L, "Frieren", listOf("Fantasy", "Adventure")))
        val history = listOf(createHistory(1L, "Frieren"))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("10", "Dungeon Meshi", listOf("Fantasy", "Comedy")),
            createMediaItem("11", "Kaguya-sama", listOf("Romance", "Comedy")),
            createMediaItem("12", "Made in Abyss", listOf("Fantasy", "Adventure", "Drama")),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = history,
            localAnimeById = localMap,
        )

        assertTrue(result.isPersonalized)
        // Made in Abyss has Fantasy + Adventure (highest overlap with profile)
        assertEquals("Made in Abyss", result.items[0].title)
        // Dungeon Meshi has Fantasy (second highest)
        assertEquals("Dungeon Meshi", result.items[1].title)
    }

    @Test
    fun `candidates already in library are excluded from recommendations`() {
        val anime1 = createAnime(1L, "Jujutsu Kaisen", listOf("Action", "Supernatural"))
        val library = listOf(createLibraryAnime(1L, "Jujutsu Kaisen", listOf("Action", "Supernatural")))
        val history = listOf(createHistory(1L, "Jujutsu Kaisen"))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("1", "Jujutsu Kaisen", listOf("Action", "Supernatural")), // In library by ID & title
            createMediaItem("20", "Chainsaw Man", listOf("Action", "Supernatural")),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = history,
            localAnimeById = localMap,
        )

        assertEquals(1, result.items.size)
        assertEquals("Chainsaw Man", result.items[0].title)
    }

    @Test
    fun `duplicate candidates by ID or normalized title are deduplicated`() {
        val anime1 = createAnime(1L, "Bleach", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Bleach", listOf("Action")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("30", "Naruto: Shippuden", listOf("Action")),
            createMediaItem("30", "Naruto: Shippuden", listOf("Action")), // Exact same ID
            createMediaItem("31", "Naruto Shippuden", listOf("Action")), // Normalized title duplicate
            createMediaItem("32", "One Piece", listOf("Action", "Adventure")),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
        )

        val titles = result.items.map { it.title }
        assertEquals(2, titles.size)
        assertTrue(titles.contains("One Piece"))
        assertTrue(titles.any { engine.normalizeTitle(it) == "narutoshippuden" })
    }

    @Test
    fun `empty library and history returns non-personalized fallback`() {
        val candidates = listOf(
            createMediaItem("40", "Anime Low Score", listOf("Action"), score = "60%"),
            createMediaItem("41", "Anime High Score", listOf("Drama"), score = "95%"),
            createMediaItem("42", "Anime Mid Score", listOf("Comedy"), score = "80%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
        )

        assertFalse(result.isPersonalized)
        assertEquals(3, result.items.size)
        // Fallback sorts by score descending
        assertEquals("Anime High Score", result.items[0].title)
        assertEquals("Anime Mid Score", result.items[1].title)
        assertEquals("Anime Low Score", result.items[2].title)
    }

    @Test
    fun `missing genres or score do not crash ranking`() {
        val anime1 = createAnime(1L, "Show", null)
        val library = listOf(createLibraryAnime(1L, "Show", null))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("50", "Unknown Genres Anime", genres = emptyList(), score = null),
            createMediaItem("51", "Valid Anime", genres = listOf("Action"), score = "88%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
        )

        assertEquals(2, result.items.size)
    }

    @Test
    fun `ranking is deterministic for identical inputs`() {
        val anime1 = createAnime(1L, "Demon Slayer", listOf("Action", "Fantasy"))
        val library = listOf(createLibraryAnime(1L, "Demon Slayer", listOf("Action", "Fantasy")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("60", "Beta", listOf("Action"), score = "80%"),
            createMediaItem("61", "Alpha", listOf("Action"), score = "80%"),
            createMediaItem("62", "Gamma", listOf("Fantasy"), score = "80%"),
        )

        val run1 = engine.computeRecommendations(candidates, library, emptyList(), localMap)
        val run2 = engine.computeRecommendations(candidates, library, emptyList(), localMap)

        assertEquals(run1.items.map { it.id }, run2.items.map { it.id })
        assertEquals(run1.items.map { it.title }, run2.items.map { it.title })
    }
}
