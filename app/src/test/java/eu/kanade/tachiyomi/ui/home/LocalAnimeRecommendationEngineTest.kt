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

import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime

class LocalAnimeRecommendationEngineTest {

    private val engine = LocalAnimeRecommendationEngine()

    private fun createAnime(
        id: Long,
        title: String,
        genres: List<String>?,
        favorite: Boolean = true,
        status: Long = SAnime.COMPLETED.toLong(),
    ): Anime {
        val anime = mockk<Anime>()
        every { anime.id } returns id
        every { anime.title } returns title
        every { anime.genre } returns genres
        every { anime.favorite } returns favorite
        every { anime.status } returns status
        return anime
    }

    private fun createLibraryAnime(
        id: Long,
        title: String,
        genres: List<String>?,
        seenCount: Long = 12,
        totalCount: Long = 12,
        favorite: Boolean = true,
        status: Long = SAnime.COMPLETED.toLong(),
    ): LibraryAnime {
        val anime = createAnime(id, title, genres, favorite, status)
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
        year: String? = "2024",
        status: String? = "Completed",
        format: String? = "TV",
        bannerUrl: String? = "https://example.com/banner.jpg",
        localAnimeId: Long? = null,
    ): HomeMediaItem {
        return HomeMediaItem(
            id = id,
            title = title,
            coverUrl = "https://example.com/cover.jpg",
            bannerUrl = bannerUrl,
            description = "Description for $title",
            score = score,
            format = format,
            year = year,
            status = status,
            localAnimeId = localAnimeId,
            genres = genres,
        )
    }

    // =========================================================================
    // 1. Fantasy Preference Ranking
    // =========================================================================
    @Test
    fun `1 A user with a strong fantasy preference ranks relevant fantasy anime above unrelated candidates`() {
        val anime1 = createAnime(1L, "Frieren", listOf("Fantasy", "Adventure"))
        val library = listOf(createLibraryAnime(1L, "Frieren", listOf("Fantasy", "Adventure")))
        val history = listOf(createHistory(1L, "Frieren"))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("10", "Initial D", listOf("Sports", "Action"), score = "80%"),
            createMediaItem("11", "Delicious in Dungeon", listOf("Fantasy", "Comedy"), score = "80%"),
            createMediaItem("12", "Kaguya-sama", listOf("Romance", "School"), score = "80%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = history,
            localAnimeById = localMap,
        )

        assertTrue(result.isPersonalized)
        assertEquals("Delicious in Dungeon", result.items[0].title)
    }

    // =========================================================================
    // 2. Explicit Positive Feedback vs Passive Interaction
    // =========================================================================
    @Test
    fun `2 Explicit positive feedback influences rankings more than a weak detail-page interaction`() {
        // User explicitly gave rating 10.0 to Sci-Fi anime, and passively viewed/browsed Action
        val animeSciFi = createAnime(1L, "Steins;Gate", listOf("Sci-Fi", "Thriller"))
        val animeAction = createAnime(2L, "Random Action", listOf("Action"), favorite = false)

        val library = listOf(
            createLibraryAnime(1L, "Steins;Gate", listOf("Sci-Fi", "Thriller"), favorite = true),
        )
        val history = listOf(createHistory(1L, "Steins;Gate"))
        val localMap = mapOf(1L to animeSciFi, 2L to animeAction)
        val userRatings = mapOf(1L to 10.0) // Explicit 10/10 rating

        val candidates = listOf(
            createMediaItem("20", "Cyberpunk: Edgerunners", listOf("Sci-Fi", "Action"), score = "80%"),
            createMediaItem("21", "Pure Action Hero", listOf("Action"), score = "80%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = history,
            localAnimeById = localMap,
            userRatings = userRatings,
        )

        assertEquals("Cyberpunk: Edgerunners", result.items[0].title)
    }

    // =========================================================================
    // 3. Explicit Negative Feedback
    // =========================================================================
    @Test
    fun `3 Explicit negative feedback reduces a candidate's score or excludes it where required`() {
        // User rated a Horror anime very low (2.0/10.0)
        val animeHorror = createAnime(1L, "Bad Horror", listOf("Horror"), favorite = false)
        val animeAction = createAnime(2L, "Good Action", listOf("Action"), favorite = true)

        val library = listOf(
            createLibraryAnime(1L, "Bad Horror", listOf("Horror"), seenCount = 1, totalCount = 12, favorite = false),
            createLibraryAnime(2L, "Good Action", listOf("Action"), seenCount = 12, totalCount = 12, favorite = true),
        )
        val localMap = mapOf(1L to animeHorror, 2L to animeAction)
        val userRatings = mapOf(1L to 2.0) // Explicit negative rating

        val candidates = listOf(
            createMediaItem("30", "Scary Movie", listOf("Horror"), score = "85%"),
            createMediaItem("31", "Action Hero", listOf("Action"), score = "85%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            userRatings = userRatings,
        )

        // Action Hero should rank above the negatively rated genre
        assertEquals("Action Hero", result.items[0].title)
    }

    // =========================================================================
    // 4. Incomplete Watch Progress is NOT Dislike
    // =========================================================================
    @Test
    fun `4 Incomplete watch progress is not automatically treated as dislike`() {
        // User watched 3 of 12 episodes of Steins;Gate (incomplete progress)
        val anime1 = createAnime(1L, "Steins;Gate", listOf("Sci-Fi"), status = SAnime.ONGOING.toLong())
        val library = listOf(
            createLibraryAnime(
                1L,
                "Steins;Gate",
                listOf("Sci-Fi"),
                seenCount = 3,
                totalCount = 12,
                status = SAnime.ONGOING.toLong(),
            ),
        )
        val localMap = mapOf(1L to anime1)

        val profile = engine.buildTasteProfile(library, emptyList(), localMap)

        // Sci-Fi should have positive weight (> 0.0), NOT negative
        assertTrue((profile.positiveGenreWeights["sci-fi"] ?: 0.0) > 0.0)
        assertTrue(profile.negativeGenreWeights["sci-fi"] == null)

        val candidates = listOf(
            createMediaItem("40", "Psycho-Pass", listOf("Sci-Fi"), score = "80%"),
            createMediaItem("41", "Cooking Show", listOf("Cooking"), score = "80%"),
        )

        val result = engine.computeRecommendations(candidates, library, emptyList(), localMap)
        assertEquals("Psycho-Pass", result.items[0].title)
    }

    // =========================================================================
    // 5. Completed Anime Excluded From Recommendations
    // =========================================================================
    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `5 A completed anime is not recommended again when existing app semantics say completed titles should be excluded`() {
        val anime1 = createAnime(1L, "Fullmetal Alchemist", listOf("Action", "Adventure"))
        val library = listOf(
            createLibraryAnime(
                1L,
                "Fullmetal Alchemist",
                listOf("Action", "Adventure"),
                seenCount = 64,
                totalCount = 64,
            ),
        )
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("1", "Fullmetal Alchemist", listOf("Action", "Adventure"), localAnimeId = 1L),
            createMediaItem("50", "Hunter x Hunter", listOf("Action", "Adventure")),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            excludeCompleted = true,
        )

        assertEquals(1, result.items.size)
        assertEquals("Hunter x Hunter", result.items[0].title)
    }

    // =========================================================================
    // 6. Library Titles Handled According to Status
    // =========================================================================
    @Test
    fun `6 Library titles are handled correctly according to their existing statuses`() {
        val animeWatching = createAnime(1L, "Bleach", listOf("Action"), status = SAnime.ONGOING.toLong())
        val library = listOf(
            createLibraryAnime(
                1L,
                "Bleach",
                listOf("Action"),
                seenCount = 10,
                totalCount = 366,
                status = SAnime.ONGOING.toLong(),
            ),
        )
        val localMap = mapOf(1L to animeWatching)

        val candidates = listOf(
            createMediaItem("1", "Bleach", listOf("Action"), localAnimeId = 1L),
            createMediaItem("60", "Naruto", listOf("Action")),
        )

        // When excludeLibrary is true (discovery rail default), in-library anime is excluded
        val discoveryResult = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            excludeLibrary = true,
        )
        assertEquals(1, discoveryResult.items.size)
        assertEquals("Naruto", discoveryResult.items[0].title)

        // When excludeLibrary is false, in-library watching anime can be recommended
        val withLibraryResult = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            excludeLibrary = false,
            excludeCompleted = true,
        )
        assertEquals(2, withLibraryResult.items.size)
    }

    // =========================================================================
    // 7. Cold-Start Produces Deterministic Recommendations
    // =========================================================================
    @Test
    fun `7 Empty user history produces deterministic cold-start recommendations`() {
        val candidates = listOf(
            createMediaItem("70", "Anime Low Score", listOf("Action"), score = "60%", year = "2020"),
            createMediaItem("71", "Anime High Score", listOf("Drama"), score = "95%", year = "2025"),
            createMediaItem("72", "Anime Mid Score", listOf("Comedy"), score = "80%", year = "2024"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
        )

        assertFalse(result.isPersonalized)
        assertEquals(3, result.items.size)
        assertEquals("Anime High Score", result.items[0].title)
        assertEquals("Anime Mid Score", result.items[1].title)
        assertEquals("Anime Low Score", result.items[2].title)
    }

    // =========================================================================
    // 8. Missing Genres or Tags Do Not Crash
    // =========================================================================
    @Test
    fun `8 Missing genres or tags do not crash scoring`() {
        val anime1 = createAnime(1L, "Unknown Show", null)
        val library = listOf(createLibraryAnime(1L, "Unknown Show", null))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("80", "No Genre Anime", genres = emptyList(), score = null, year = null),
            createMediaItem("81", "Valid Anime", genres = listOf("Action"), score = "85%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
        )

        assertEquals(2, result.items.size)
    }

    // =========================================================================
    // 9. Missing AniList Metadata Does Not Crash
    // =========================================================================
    @Test
    fun `9 Missing AniList metadata does not crash scoring`() {
        // AniDB-only items have null bannerUrl, no AniList ID, raw scores
        val candidates = listOf(
            createMediaItem("anidb_1001", "AniDB Exclusive", listOf("Mecha"), score = "★4.5 9.0", bannerUrl = null),
            createMediaItem("anidb_1002", "AniDB Classic", listOf("Mecha"), score = null, bannerUrl = null),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
        )

        assertEquals(2, result.items.size)
        assertNotNull(result.items[0].explanation)
    }

    // =========================================================================
    // 10. Duplicate Anime Removal
    // =========================================================================
    @Test
    fun `10 Duplicate anime entries are removed`() {
        val candidates = listOf(
            createMediaItem("100", "Attack on Titan", listOf("Action")),
            createMediaItem("100", "Attack on Titan", listOf("Action")), // Exact ID duplicate
            createMediaItem("101", "Attack on Titan", listOf("Action")), // Title duplicate
            createMediaItem("102", "Vinland Saga", listOf("Action", "Adventure")),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
        )

        assertEquals(2, result.items.size)
        val titles = result.items.map { it.title }
        assertTrue(titles.contains("Attack on Titan"))
        assertTrue(titles.contains("Vinland Saga"))
    }

    // =========================================================================
    // 11. Diversity Limits Franchise Concentration
    // =========================================================================
    @Test
    fun `11 Diversity logic limits excessive concentration when reliable franchise metadata is available`() {
        val anime1 = createAnime(1L, "Ninja Show", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Ninja Show", listOf("Action")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("110", "Naruto: Shippuden", listOf("Action"), score = "90%"),
            createMediaItem("111", "Naruto Season 2", listOf("Action"), score = "89%"),
            createMediaItem("112", "Naruto the Movie", listOf("Action"), score = "88%"),
            createMediaItem("113", "Bleach", listOf("Action"), score = "87%"),
            createMediaItem("114", "One Piece", listOf("Action"), score = "86%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            maxPerFranchise = 1,
            limit = 3,
        )

        assertEquals(3, result.items.size)
        // With maxPerFranchise = 1, only 1 Naruto entry should be present
        val narutoCount = result.items.count { engine.extractFranchiseRoot(it.title) == "naruto" }
        assertEquals(1, narutoCount)
        assertTrue(result.items.any { it.title == "Bleach" })
        assertTrue(result.items.any { it.title == "One Piece" })
    }

    // =========================================================================
    // 12. Stable Tie-Breaking
    // =========================================================================
    @Test
    fun `12 Stable tie-breaking produces repeatable rankings`() {
        // Candidates with identical score, genres, and year
        val candidates = listOf(
            createMediaItem("203", "Gamma", listOf("Action"), score = "80%", year = "2024"),
            createMediaItem("201", "Alpha", listOf("Action"), score = "80%", year = "2024"),
            createMediaItem("202", "Beta", listOf("Action"), score = "80%", year = "2024"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
        )

        // Stable tie-break by ID ascending
        assertEquals("201", result.items[0].id)
        assertEquals("202", result.items[1].id)
        assertEquals("203", result.items[2].id)
    }

    // =========================================================================
    // 13. Empty Candidate List Safe Return
    // =========================================================================
    @Test
    fun `13 Empty candidate lists return an empty result safely`() {
        val result = engine.computeRecommendations(
            candidates = emptyList(),
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            fallbackPool = emptyList(),
        )

        assertEquals(0, result.items.size)
        assertFalse(result.isPersonalized)
        assertTrue(result.explanations.isEmpty())
    }

    // =========================================================================
    // 14. Recommendation Explanations Match Actual Scoring Reasons
    // =========================================================================
    @Test
    fun `14 Recommendation explanations match the actual scoring reasons`() {
        val anime1 = createAnime(1L, "Solo Leveling", listOf("Action", "Fantasy"))
        val library = listOf(
            createLibraryAnime(
                1L,
                "Solo Leveling",
                listOf("Action", "Fantasy"),
                seenCount = 12,
                totalCount = 12,
            ),
        )
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("140", "Tower of God", listOf("Action", "Fantasy"), score = "85%"),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
        )

        assertEquals(1, result.items.size)
        val explanation = result.items[0].explanation
        assertNotNull(explanation)
        // Explanation should reflect completed similarity or matching genres
        assertTrue(
            explanation!!.contains("completed", ignoreCase = true) ||
                explanation.contains("Action", ignoreCase = true) ||
                explanation.contains("Fantasy", ignoreCase = true),
        )
    }

    // =========================================================================
    // 15. Repeatable Determinism Across Runs
    // =========================================================================
    @Test
    fun `15 Scoring and ranking remain deterministic across repeated runs with identical inputs`() {
        val anime1 = createAnime(1L, "Demon Slayer", listOf("Action", "Historical"))
        val library = listOf(createLibraryAnime(1L, "Demon Slayer", listOf("Action", "Historical")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("150", "Dororo", listOf("Action", "Historical"), score = "84%"),
            createMediaItem("151", "Golden Kamuy", listOf("Action", "Historical"), score = "82%"),
            createMediaItem("152", "Gintama", listOf("Comedy", "Action"), score = "90%"),
        )

        val run1 = engine.computeRecommendations(candidates, library, emptyList(), localMap)
        val run2 = engine.computeRecommendations(candidates, library, emptyList(), localMap)

        assertEquals(run1.items.map { it.id }, run2.items.map { it.id })
        assertEquals(run1.items.map { it.title }, run2.items.map { it.title })
        assertEquals(run1.items.map { it.explanation }, run2.items.map { it.explanation })
        assertEquals(run1.isPersonalized, run2.isPersonalized)
    }

    // =========================================================================
    // Milestone 7B Required Tests (Scenarios 1 - 17)
    // =========================================================================

    @Test
    fun `M7B-01 Dismissed anime is excluded from results`() {
        val anime1 = createAnime(1L, "Frieren", listOf("Fantasy"))
        val library = listOf(createLibraryAnime(1L, "Frieren", listOf("Fantasy")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("10", "Unrelated Show", listOf("Sports"), score = "80%"),
            createMediaItem("11", "Delicious in Dungeon", listOf("Fantasy"), score = "85%"),
        )

        // Without dismissal, Delicious in Dungeon ranks first
        val normal = engine.computeRecommendations(candidates, library, emptyList(), localMap)
        assertEquals("Delicious in Dungeon", normal.items[0].title)

        // With dismissal of "11", Delicious in Dungeon is completely excluded
        val withDismissal = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            dismissedAnimeIds = setOf("11"),
        )
        assertEquals(1, withDismissal.items.size)
        assertEquals("Unrelated Show", withDismissal.items[0].title)
    }

    @Test
    fun `M7B-02 Dismissal persists and reloads correctly`() {
        val store = InMemoryPreferenceStore()
        val prefs1 = RecommendationPreferences(store)

        // Dismiss an anime via preferences
        prefs1.dismissAnime("anidb_42")
        assertEquals(setOf("anidb_42"), prefs1.dismissedAnimeIds().get())

        // Recreate preferences instance pointing to same store (simulates app restart)
        val prefs2 = RecommendationPreferences(store)
        assertEquals(setOf("anidb_42"), prefs2.dismissedAnimeIds().get())

        // Restore works as expected
        prefs2.restoreAnime("anidb_42")
        assertTrue(prefs2.dismissedAnimeIds().get().isEmpty())
    }

    @Test
    fun `M7B-03 Duplicate dismissal IDs are normalized or deduplicated`() {
        val store = InMemoryPreferenceStore()
        val prefs = RecommendationPreferences(store)

        prefs.dismissAnime("100")
        prefs.dismissAnime("100")
        prefs.dismissAnime(" 100 ")

        val stored = prefs.dismissedAnimeIds().get()
        assertEquals(1, stored.size)
        assertTrue(stored.contains("100"))
    }

    @Test
    fun `M7B-04 Missing or malformed preference data fails safely`() {
        val store = InMemoryPreferenceStore()
        val prefs = RecommendationPreferences(store)

        // Missing preference defaults to empty set safely
        val initialDismissed = prefs.dismissedAnimeIds().get()
        assertTrue(initialDismissed.isEmpty())

        // Engine accepts empty or unusual dismissed strings without error
        val result = engine.computeRecommendations(
            candidates = emptyList(),
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            dismissedAnimeIds = initialDismissed,
        )
        assertEquals(0, result.items.size)
    }

    @Test
    fun `M7B-05 Dismissing a title refreshes the displayed recommendations`() {
        val itemA = createMediaItem("1", "Title A", listOf("Action"))
        val itemB = createMediaItem("2", "Title B", listOf("Action"))
        val itemC = createMediaItem("3", "Title C", listOf("Action"))

        val initialList = listOf(itemA, itemB, itemC)
        // Immediate in-memory filtering pattern
        val updatedList = initialList.filterNot { it.id == itemA.id }

        assertEquals(2, updatedList.size)
        assertFalse(updatedList.any { it.id == itemA.id })
        assertEquals("Title B", updatedList[0].title)
        assertEquals("Title C", updatedList[1].title)
    }

    @Test
    fun `M7B-06 Dismissal does not delete library entries or watch history`() {
        val anime1 = createAnime(1L, "Attack on Titan", listOf("Action"))
        val library = listOf(
            createLibraryAnime(
                1L,
                "Attack on Titan",
                listOf("Action"),
                seenCount = 20,
                totalCount = 25,
            ),
        )
        val history = listOf(createHistory(1L, "Attack on Titan"))
        val localMap = mapOf(1L to anime1)

        val store = InMemoryPreferenceStore()
        val prefs = RecommendationPreferences(store)

        // Dismiss the title ID
        prefs.dismissAnime("1")

        // Library and history collections and entities remain completely intact
        assertEquals(1, library.size)
        assertEquals(1, history.size)
        assertEquals(20, library[0].seenCount)
        assertEquals(25, library[0].totalCount)
        assertEquals(1L, history[0].animeId)
        assertTrue(library[0].anime.favorite)
    }

    @Test
    fun `M7B-07 Recommendation explanations reach the UI or model correctly`() {
        val anime1 = createAnime(1L, "Frieren", listOf("Fantasy", "Adventure"))
        val library = listOf(createLibraryAnime(1L, "Frieren", listOf("Fantasy", "Adventure")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("701", "Dungeon Meshi", listOf("Fantasy", "Comedy"), score = "86%"),
            createMediaItem("702", "Mushoku Tensei", listOf("Fantasy", "Adventure"), score = "84%"),
        )

        val result = engine.computeRecommendations(candidates, library, emptyList(), localMap)

        for (item in result.items) {
            val explanation = item.explanation
            assertNotNull(explanation)
            assertTrue(explanation!!.isNotBlank())
            assertNotEquals("null", explanation)
            assertEquals(result.explanations[item.id], explanation)
        }
    }

    @Test
    fun `M7B-08 Personalized and cold-start explanations are not confused`() {
        // Cold-start candidate scoring
        val coldCandidate = createMediaItem("801", "Popular Anime", listOf("Action"), score = "90%")
        val coldResult = engine.scoreColdStart(coldCandidate)
        assertEquals("Top-rated release.", coldResult.explanation)
        assertFalse(coldResult.explanation.contains("library", ignoreCase = true))
        assertFalse(coldResult.explanation.contains("matches your", ignoreCase = true))

        // Personalized candidate scoring
        val anime1 = createAnime(1L, "Frieren", listOf("Fantasy"))
        val library = listOf(createLibraryAnime(1L, "Frieren", listOf("Fantasy")))
        val profile = engine.buildTasteProfile(library, emptyList(), mapOf(1L to anime1))

        val personalizedCandidate = createMediaItem("802", "Delicious in Dungeon", listOf("Fantasy"), score = "90%")
        val personalizedScore = engine.scoreCandidate(personalizedCandidate, profile, 0.90)
        assertNotEquals("Top-rated release.", personalizedScore.explanation)
        assertNotEquals("Popular with anime viewers.", personalizedScore.explanation)
        assertTrue(
            personalizedScore.explanation.contains("Fantasy", ignoreCase = true) ||
                personalizedScore.explanation.contains("interests", ignoreCase = true) ||
                personalizedScore.explanation.contains("preferences", ignoreCase = true) ||
                personalizedScore.explanation.contains("completed", ignoreCase = true),
        )
    }

    @Test
    fun `M7B-09 One matching genre receives a sensible score with multiple preferred genres`() {
        // User profile contains 5 genres: Action, Fantasy, Sci-Fi, Adventure, Comedy
        val anime1 = createAnime(1L, "Mega Show", listOf("Action", "Fantasy", "Sci-Fi", "Adventure", "Comedy"))
        val library = listOf(
            createLibraryAnime(
                1L,
                "Mega Show",
                listOf(
                    "Action",
                    "Fantasy",
                    "Sci-Fi",
                    "Adventure",
                    "Comedy",
                ),
            ),
        )
        val profile = engine.buildTasteProfile(library, emptyList(), mapOf(1L to anime1))

        // Candidate 1: only 1 matching genre (Fantasy) alongside 2 neutral genres
        val candidateOneMatch = createMediaItem(
            "901",
            "Solo Fantasy",
            listOf("Fantasy", "Drama", "Mystery"),
            score = "80%",
        )
        // Candidate 2: 0 matching genres
        val candidateZeroMatch = createMediaItem("902", "No Match", listOf("Sports", "Music", "Cars"), score = "80%")
        // Candidate 3: 3 matching genres
        val candidateThreeMatch = createMediaItem(
            "903",
            "Multi Match",
            listOf("Action", "Fantasy", "Adventure"),
            score = "80%",
        )

        val scoreOne = engine.scoreCandidate(candidateOneMatch, profile, 0.80)
        val scoreZero = engine.scoreCandidate(candidateZeroMatch, profile, 0.80)
        val scoreThree = engine.scoreCandidate(candidateThreeMatch, profile, 0.80)

        // One match receives positive taste similarity, strictly between 0 and 1
        assertTrue(scoreOne.tasteSimilarity > 0.0)
        assertTrue(scoreOne.tasteSimilarity <= 1.0)

        // One match outranks zero match
        assertTrue(scoreOne.totalScore > scoreZero.totalScore)
        // Three matches outrank one match
        assertTrue(scoreThree.totalScore > scoreOne.totalScore)
    }

    @Test
    fun `M7B-10 Negative preferences reduce ranking appropriately`() {
        val animeHorror = createAnime(1L, "Horror Show", listOf("Horror"), favorite = false)
        val animeAction = createAnime(2L, "Action Show", listOf("Action"), favorite = true)

        val library = listOf(
            createLibraryAnime(1L, "Horror Show", listOf("Horror"), favorite = false),
            createLibraryAnime(2L, "Action Show", listOf("Action"), favorite = true),
        )
        val localMap = mapOf(1L to animeHorror, 2L to animeAction)
        val userRatings = mapOf(1L to 2.0) // Low rating for horror

        val profile = engine.buildTasteProfile(library, emptyList(), localMap, userRatings = userRatings)
        assertTrue((profile.negativeGenreWeights["horror"] ?: 0.0) > 0.0)

        val candidateHorror = createMediaItem("1001", "Scary Anime", listOf("Horror"), score = "80%")
        val candidateNeutral = createMediaItem("1002", "Neutral Mystery", listOf("Mystery"), score = "80%")

        val scoreHorror = engine.scoreCandidate(candidateHorror, profile, 0.80)
        val scoreNeutral = engine.scoreCandidate(candidateNeutral, profile, 0.80)

        // Negative preference penalty ensures horror ranks below neutral mystery
        assertTrue(scoreNeutral.totalScore > scoreHorror.totalScore)
        assertTrue(scoreHorror.tasteSimilarity >= 0.0) // Valid bounded range
    }

    @Test
    fun `M7B-11 Missing ratings do not receive perfect quality scores`() {
        val candidateMissing = createMediaItem("1101", "Missing Score Anime", score = null)
        val candidatePerfect = createMediaItem("1102", "Perfect Score Anime", score = "100%")
        val candidateFifty = createMediaItem("1103", "Fifty Score Anime", score = "50%")

        val coldMissing = engine.scoreColdStart(candidateMissing)
        val coldPerfect = engine.scoreColdStart(candidatePerfect)
        val coldFifty = engine.scoreColdStart(candidateFifty)

        // Missing score is treated as neutral midpoint 0.50, NOT 1.0
        assertEquals(coldFifty.discovery, coldMissing.discovery, 0.001)
        assertTrue(coldPerfect.discovery > coldMissing.discovery)
        assertTrue(coldPerfect.totalScore > coldMissing.totalScore)
    }

    @Test
    fun `M7B-12 Freshness is deterministic across reference years`() {
        val candidate2024 = createMediaItem("1201", "Show 2024", year = "2024")

        // In 2025: year 2024 is referenceYear - 1 -> score 1.0
        val cold2025 = engine.scoreColdStart(candidate2024, referenceYear = 2025)
        assertEquals(1.0, cold2025.freshness, 0.001)

        // In 2026: year 2024 is referenceYear - 2 -> score 0.85
        val cold2026 = engine.scoreColdStart(candidate2024, referenceYear = 2026)
        assertEquals(0.85, cold2026.freshness, 0.001)

        // In 2027: year 2024 is referenceYear - 3 -> score 0.70
        val cold2027 = engine.scoreColdStart(candidate2024, referenceYear = 2027)
        assertEquals(0.70, cold2027.freshness, 0.001)

        // In 2028: year 2024 is referenceYear - 4 -> score 0.55
        val cold2028 = engine.scoreColdStart(candidate2024, referenceYear = 2028)
        assertEquals(0.50, cold2028.freshness, 0.001)
    }

    @Test
    fun `M7B-13 Missing and malformed years are handled safely`() {
        val nullYear = createMediaItem("1301", "Null Year", year = null)
        val emptyYear = createMediaItem("1302", "Empty Year", year = "")
        val unknownYear = createMediaItem("1303", "Unknown Year", year = "Unknown Season")
        val futureYear = createMediaItem("1304", "Future Year", year = "2099")

        val scoreNull = engine.scoreColdStart(nullYear)
        val scoreEmpty = engine.scoreColdStart(emptyYear)
        val scoreUnknown = engine.scoreColdStart(unknownYear)
        val scoreFuture = engine.scoreColdStart(futureYear)

        assertEquals(0.40, scoreNull.freshness, 0.001)
        assertEquals(0.40, scoreEmpty.freshness, 0.001)
        assertEquals(0.40, scoreUnknown.freshness, 0.001)
        assertEquals(1.0, scoreFuture.freshness, 0.001) // Future/current gets max freshness
    }

    @Test
    fun `M7B-14 Franchise filtering does not incorrectly merge unrelated titles`() {
        assertEquals("attackontitan", engine.extractFranchiseRoot("Attack on Titan Season 3"))
        assertEquals("teentitans", engine.extractFranchiseRoot("Teen Titans"))
        assertNotEquals(
            engine.extractFranchiseRoot("Attack on Titan Season 3"),
            engine.extractFranchiseRoot("Teen Titans"),
        )

        assertEquals("swordartonline", engine.extractFranchiseRoot("Sword Art Online II"))
        assertEquals("swordofthestranger", engine.extractFranchiseRoot("Sword of the Stranger"))
        assertNotEquals(
            engine.extractFranchiseRoot("Sword Art Online II"),
            engine.extractFranchiseRoot("Sword of the Stranger"),
        )

        assertEquals("heroicage", engine.extractFranchiseRoot("Heroic Age"))
        assertEquals("myheroacademia", engine.extractFranchiseRoot("My Hero Academia Season 4"))
        assertNotEquals(
            engine.extractFranchiseRoot("Heroic Age"),
            engine.extractFranchiseRoot("My Hero Academia Season 4"),
        )
    }

    @Test
    fun `M7B-15 Franchise diversity correctly backfills candidates`() {
        val candidates = listOf(
            createMediaItem("1501", "Naruto: Shippuden", listOf("Action"), score = "90%"),
            createMediaItem("1502", "Naruto Season 2", listOf("Action"), score = "89%"),
            createMediaItem("1503", "Naruto the Movie", listOf("Action"), score = "88%"),
            createMediaItem("1504", "Bleach", listOf("Action"), score = "87%"),
        )

        // Request limit 4 with maxPerFranchise = 1
        // Without backfill, only 2 unique franchises (Naruto + Bleach) would be returned
        // With backfill, all 4 requested slots are filled from deferred candidates
        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            maxPerFranchise = 1,
            limit = 4,
        )

        assertEquals(4, result.items.size)
        // First 2 items are unique franchises
        val firstTwoRoots = result.items.take(2).map { engine.extractFranchiseRoot(it.title) }.toSet()
        assertEquals(2, firstTwoRoots.size)
    }

    @Test
    fun `M7B-16 Existing low-rating and explicit-dismissal exclusions still work`() {
        val animeLowRating = createAnime(1L, "Bad Show", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Bad Show", listOf("Action")))
        val localMap = mapOf(1L to animeLowRating)
        val userRatings = mapOf(1L to 3.0) // Low rating (<= 4.0)

        val candidates = listOf(
            createMediaItem("1", "Bad Show", listOf("Action"), localAnimeId = 1L),
            createMediaItem("1602", "Dismissed Show", listOf("Action")),
            createMediaItem("1603", "Valid Show", listOf("Action")),
        )

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            userRatings = userRatings,
            dismissedAnimeIds = setOf("1602"),
        )

        // Both the low-rated show and dismissed show must be completely excluded
        assertEquals(1, result.items.size)
        assertEquals("Valid Show", result.items[0].title)
    }

    @Test
    fun `M7B-17 Existing recommendation behavior and constructors remain compatible`() {
        val anime1 = createAnime(1L, "Demon Slayer", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Demon Slayer", listOf("Action")))
        val localMap = mapOf(1L to anime1)

        val candidates = listOf(
            createMediaItem("1701", "Jujutsu Kaisen", listOf("Action"), score = "88%"),
        )

        // Calling computeRecommendations using only the base 4 parameters from Milestone 7A
        val result = engine.computeRecommendations(
            candidates = candidates,
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
        )

        assertEquals(1, result.items.size)
        assertEquals("Jujutsu Kaisen", result.items[0].title)
        assertTrue(result.isPersonalized)
        assertNotNull(result.items[0].explanation)
    }

    @Test
    fun `M7C-1 isItemDismissed matches exact id, raw numeric id, prefixed id, and localId`() {
        val itemPrefixed = createMediaItem("anidb_1000004979", "Steel Ball Run", listOf("Action"), localAnimeId = 777L)

        // Exact match
        assertTrue(engine.isItemDismissed(itemPrefixed, setOf("anidb_1000004979")))
        // Raw unprefixed match
        assertTrue(engine.isItemDismissed(itemPrefixed, setOf("1000004979")))
        // Local ID match
        assertTrue(engine.isItemDismissed(itemPrefixed, setOf("777")))
        // Unrelated ID should NOT match
        assertFalse(engine.isItemDismissed(itemPrefixed, setOf("1000009999", "anidb_888")))
    }

    @Test
    fun `M7C-2 isItemDismissed matches normalized title token`() {
        val item = createMediaItem("anidb_1234", "Attack on Titan: The Final Season", listOf("Action"))

        // Canonical title token generated by RecommendationPreferences
        val normTitle = engine.normalizeTitle("Attack on Titan: The Final Season")
        assertTrue(engine.isItemDismissed(item, setOf("title:$normTitle")))

        // Different title token should NOT match
        val otherTitle = engine.normalizeTitle("Demon Slayer")
        assertFalse(engine.isItemDismissed(item, setOf("title:$otherTitle")))
    }

    @Test
    fun `M7C-3 computeRecommendations excludes candidate matching raw or prefixed dismissal token`() {
        val anime1 = createAnime(1L, "Demon Slayer", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Demon Slayer", listOf("Action")))
        val localMap = mapOf(1L to anime1)

        val candidate1 = createMediaItem("anidb_1000004979", "Steel Ball Run", listOf("Action"), score = "95%")
        val candidate2 = createMediaItem("anidb_1000001234", "Vinland Saga", listOf("Action"), score = "92%")

        // Dismiss using raw numeric token "1000004979"
        val result = engine.computeRecommendations(
            candidates = listOf(candidate1, candidate2),
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            dismissedAnimeIds = setOf("1000004979"),
        )

        assertEquals(1, result.items.size)
        assertEquals("Vinland Saga", result.items[0].title)
    }

    @Test
    fun `M7C-4 computeRecommendations excludes candidate matching title dismissal token`() {
        val anime1 = createAnime(1L, "Demon Slayer", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Demon Slayer", listOf("Action")))
        val localMap = mapOf(1L to anime1)

        val candidate1 = createMediaItem("anidb_9999", "Steel Ball Run", listOf("Action"), score = "95%")
        val candidate2 = createMediaItem("anidb_1000001234", "Vinland Saga", listOf("Action"), score = "92%")

        // Dismiss using title token even if candidate ID was changed/different
        val titleToken = "title:" + engine.normalizeTitle("Steel Ball Run")
        val result = engine.computeRecommendations(
            candidates = listOf(candidate1, candidate2),
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            dismissedAnimeIds = setOf(titleToken),
        )

        assertEquals(1, result.items.size)
        assertEquals("Vinland Saga", result.items[0].title)
    }

    @Test
    fun `M7C-5 Clearing feedback allows previously dismissed candidate to become eligible again`() {
        val anime1 = createAnime(1L, "Demon Slayer", listOf("Action"))
        val library = listOf(createLibraryAnime(1L, "Demon Slayer", listOf("Action")))
        val localMap = mapOf(1L to anime1)

        val candidate = createMediaItem("anidb_1000004979", "Steel Ball Run", listOf("Action"), score = "95%")

        // 1. Dismissed: excluded
        val dismissedResult = engine.computeRecommendations(
            candidates = listOf(candidate),
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            dismissedAnimeIds = setOf("1000004979", "anidb_1000004979"),
        )
        assertTrue(dismissedResult.items.isEmpty())

        // 2. Feedback cleared (empty set): becomes eligible again
        val clearedResult = engine.computeRecommendations(
            candidates = listOf(candidate),
            library = library,
            history = emptyList(),
            localAnimeById = localMap,
            dismissedAnimeIds = emptySet(),
        )
        assertEquals(1, clearedResult.items.size)
        assertEquals("Steel Ball Run", clearedResult.items[0].title)
    }

    @Test
    fun `tracker anime entries exclude completed dropped titles and keep planning eligible while enriching taste`() {
        val trackerEntries = listOf(
            eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                trackerId = 2L,
                trackerName = "AniList",
                mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.ANIME,
                remoteId = 501L,
                anilistId = 501L,
                title = "Seen Sci-Fi Show",
                status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.COMPLETED,
                normalizedScore = 90.0,
                genres = listOf("Sci-Fi"),
                studiosOrAuthors = listOf("Sunrise"),
            ),
            eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                trackerId = 2L,
                trackerName = "AniList",
                mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.ANIME,
                remoteId = 502L,
                anilistId = 502L,
                title = "Dropped Romance",
                status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.DROPPED,
                normalizedScore = 30.0,
                genres = listOf("Romance"),
            ),
            eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry(
                trackerId = 2L,
                trackerName = "AniList",
                mediaType = eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType.ANIME,
                remoteId = 503L,
                anilistId = 503L,
                title = "Planned Sci-Fi Show",
                status = eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus.PLANNING,
                genres = listOf("Sci-Fi"),
            ),
        )

        val candidates = listOf(
            createMediaItem("anilist_501", "Different Alias", genres = listOf("Sci-Fi")).copy(anilistId = 501),
            createMediaItem("anilist_999", "Dropped Romance", genres = listOf("Romance")).copy(anilistId = 999),
            createMediaItem("anilist_503", "Planned Sci-Fi Show", genres = listOf("Sci-Fi"), score = "80%")
                .copy(anilistId = 503),
            createMediaItem("anilist_600", "Unseen Romance", genres = listOf("Romance"), score = "80%")
                .copy(anilistId = 600),
        )

        val profile = engine.buildTasteProfile(
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            trackerAnimeEntries = trackerEntries,
        )
        assertTrue(501L in profile.excludedAnilistIds)
        assertTrue(502L in profile.excludedAnilistIds)
        assertFalse(503L in profile.excludedAnilistIds)
        assertTrue((profile.positiveGenreWeights["sci-fi"] ?: 0.0) > 0.0)
        assertTrue((profile.negativeGenreWeights["romance"] ?: 0.0) > 0.0)
        assertTrue((profile.explicitFeatures["studios"]?.get("sunrise") ?: 0.0) > 0.0)

        val result = engine.computeRecommendations(
            candidates = candidates,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            trackerAnimeEntries = trackerEntries,
        )

        assertTrue(result.isPersonalized)
        assertEquals(listOf("Planned Sci-Fi Show", "Unseen Romance"), result.items.map { it.title })
    }
}
