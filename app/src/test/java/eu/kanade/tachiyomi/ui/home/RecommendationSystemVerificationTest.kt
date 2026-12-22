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

import eu.kanade.tachiyomi.animesource.model.SAnime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.Date

/**
 * Formal Verification Test Suite for Yakusoku's Recommendation System.
 *
 * Verifies end-to-end functionality, mathematical correctness, deterministic stability,
 * behavioral adaptation, genre divergence, dynamic shifts, dismissal filters, and edge cases.
 */
class RecommendationSystemVerificationTest {

    private val engine = LocalAnimeRecommendationEngine()
    private val candidateCatalog = RecommendationTestProfiles.candidateCatalog

    // =========================================================================
    // 1. Cold-Start / Baseline Profile
    // =========================================================================

    @Test
    fun `VERIFY-01 Baseline cold-start produces deterministic non-personalized recommendations`() {
        println("\n========================================================")
        println("VERIFY-01: Cold-Start / Baseline Profile Verification")
        println("========================================================")

        val coldResult = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            userRatings = emptyMap(),
            dismissedAnimeIds = emptySet(),
            limit = 10,
        )

        assertFalse(coldResult.isPersonalized, "Baseline with no history/library must NOT be personalized")
        assertTrue(coldResult.items.isNotEmpty(), "Baseline must produce recommendations")
        assertEquals(10, coldResult.items.size)

        println("Rank | ID         | Score | Year | Title                          | Explanation")
        println("-----+------------+-------+------+--------------------------------+---------------------------")
        coldResult.items.forEachIndexed { idx, item ->
            val explanation = coldResult.explanations[item.id] ?: item.explanation ?: ""
            println(
                String.format(
                    "%4d | %-10s | %-5s | %-4s | %-30s | %s",
                    idx + 1,
                    item.id,
                    item.score ?: "N/A",
                    item.year ?: "N/A",
                    item.title,
                    explanation,
                ),
            )
        }

        // Verify cold-start scoring formula: totalScore = 0.60 * normalizedScore + 0.40 * freshness
        val topItem = coldResult.items[0]
        val topScore = engine.scoreColdStart(topItem)
        assertEquals(0.0, topScore.tasteSimilarity, 0.001)
        assertEquals(0.0, topScore.genreThemeMatch, 0.001)
        assertEquals(0.0, topScore.behaviorAffinity, 0.001)
        assertTrue(topScore.freshness > 0.0)
        assertTrue(topScore.discovery > 0.0)
        assertTrue(topItem.explanation == "Top-rated release." || topItem.explanation == "Popular with anime viewers.")
    }

    // =========================================================================
    // 2. Multi-Profile Independent Runs & Rankings
    // =========================================================================

    @Test
    fun `VERIFY-02 Multi-profile independent runs produce highly personalized recommendations`() {
        println("\n========================================================")
        println("VERIFY-02: Multi-Profile Independent Executions")
        println("========================================================")

        val profiles = RecommendationTestProfiles.getAllProfiles()
        val resultsByProfile = mutableMapOf<String, RecommendationResult>()

        for (profile in profiles) {
            val result = engine.computeRecommendations(
                candidates = candidateCatalog,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )

            resultsByProfile[profile.profileId] = result

            assertTrue(result.isPersonalized, "Profile ${profile.profileId} must be personalized")
            assertTrue(result.items.isNotEmpty(), "Profile ${profile.profileId} must produce items")

            println("\n--- ${profile.name} ---")
            println("Target genres: ${profile.targetGenres}")
            println("Dismissed tokens: ${profile.dismissedTokens}")
            println("Rank | ID         | Title                          | Score | Match Explanation")
            println(
                "-----+------------+--------------------------------+-------+---------------------------------------",
            )
            result.items.forEachIndexed { idx, item ->
                println(
                    String.format(
                        "%4d | %-10s | %-30s | %-5s | %s",
                        idx + 1,
                        item.id,
                        item.title,
                        item.score ?: "N/A",
                        item.explanation ?: "",
                    ),
                )
            }

            // Excluded/dismissed candidates must NOT appear in results
            for (excludedId in profile.expectedExcludedCandidateIds) {
                assertFalse(
                    result.items.any { it.id == excludedId },
                    "Excluded candidate $excludedId appeared in ${profile.profileId}",
                )
            }
        }
    }

    // =========================================================================
    // 3. Genre Divergence & Mathematical Similarity Metrics
    // =========================================================================

    @Test
    fun `VERIFY-03 Genre divergence and Jaccard similarity demonstrate meaningful personalization`() {
        println("\n========================================================")
        println("VERIFY-03: Genre Divergence & Jaccard Similarity Analysis")
        println("========================================================")

        fun computeJaccard(list1: List<String>, list2: List<String>): Double {
            val s1 = list1.toSet()
            val s2 = list2.toSet()
            val intersection = s1.intersect(s2).size
            val union = s1.union(s2).size
            return if (union == 0) 1.0 else intersection.toDouble() / union.toDouble()
        }

        val baselineResult = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 10,
        )
        val resA = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = RecommendationTestProfiles.profileA.library,
            history = RecommendationTestProfiles.profileA.history,
            localAnimeById = RecommendationTestProfiles.profileA.localAnimeById,
            userRatings = RecommendationTestProfiles.profileA.userRatings,
            dismissedAnimeIds = RecommendationTestProfiles.profileA.dismissedTokens,
            limit = 10,
        )
        val resB = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = RecommendationTestProfiles.profileB.library,
            history = RecommendationTestProfiles.profileB.history,
            localAnimeById = RecommendationTestProfiles.profileB.localAnimeById,
            userRatings = RecommendationTestProfiles.profileB.userRatings,
            dismissedAnimeIds = RecommendationTestProfiles.profileB.dismissedTokens,
            limit = 10,
        )
        val resC = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = RecommendationTestProfiles.profileC.library,
            history = RecommendationTestProfiles.profileC.history,
            localAnimeById = RecommendationTestProfiles.profileC.localAnimeById,
            userRatings = RecommendationTestProfiles.profileC.userRatings,
            dismissedAnimeIds = RecommendationTestProfiles.profileC.dismissedTokens,
            limit = 10,
        )
        val resD = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = RecommendationTestProfiles.profileD.library,
            history = RecommendationTestProfiles.profileD.history,
            localAnimeById = RecommendationTestProfiles.profileD.localAnimeById,
            userRatings = RecommendationTestProfiles.profileD.userRatings,
            dismissedAnimeIds = RecommendationTestProfiles.profileD.dismissedTokens,
            limit = 10,
        )

        val idsBase = baselineResult.items.map { it.id }
        val idsA = resA.items.map { it.id }
        val idsB = resB.items.map { it.id }
        val idsC = resC.items.map { it.id }
        val idsD = resD.items.map { it.id }

        val jaccardAB = computeJaccard(idsA, idsB)
        val jaccardAC = computeJaccard(idsA, idsC)
        val jaccardBC = computeJaccard(idsB, idsC)
        val jaccardBaseA = computeJaccard(idsBase, idsA)
        val jaccardBaseB = computeJaccard(idsBase, idsB)
        val jaccardBaseC = computeJaccard(idsBase, idsC)
        val jaccardAD = computeJaccard(idsA, idsD)

        println(String.format("Jaccard Similarity (Profile A vs Profile B - Action vs Romance): %.4f", jaccardAB))
        println(String.format("Jaccard Similarity (Profile A vs Profile C - Action vs Psychological): %.4f", jaccardAC))
        println(
            String.format(
                "Jaccard Similarity (Profile B vs Profile C - Romance vs Psychological): %.4f",
                jaccardBC,
            ),
        )
        println(String.format("Jaccard Similarity (Baseline vs Profile A): %.4f", jaccardBaseA))
        println(String.format("Jaccard Similarity (Baseline vs Profile B): %.4f", jaccardBaseB))
        println(String.format("Jaccard Similarity (Baseline vs Profile C): %.4f", jaccardBaseC))
        println(String.format("Jaccard Similarity (Profile A vs Profile D - Action vs Mixed): %.4f", jaccardAD))

        // Profile A and Profile B have orthogonal genres (Action vs Romance). Their overlap must be very low (< 0.20)
        assertTrue(
            jaccardAB <= 0.20,
            "Profile A (Action) and Profile B (Romance) must have low overlap (got $jaccardAB)",
        )
        // Profile B (Romance) and Profile C (Psychological) must have very low overlap
        assertTrue(
            jaccardBC <= 0.25,
            "Profile B (Romance) and Profile C (Psychological) must have low overlap (got $jaccardBC)",
        )

        // Genre breakdown of top 5 items for each profile
        fun getTopGenres(items: List<HomeMediaItem>): Map<String, Int> {
            return items.take(5).flatMap { it.genres }.groupingBy { it.lowercase() }.eachCount()
        }
        val topGenresA = getTopGenres(resA.items)
        val topGenresB = getTopGenres(resB.items)
        val topGenresC = getTopGenres(resC.items)

        println("\nTop 5 Items Genre Distribution:")
        println("Profile A top genres: $topGenresA")
        println("Profile B top genres: $topGenresB")
        println("Profile C top genres: $topGenresC")

        assertTrue((topGenresA["action"] ?: 0) >= 3, "Profile A must feature Action prominently")
        assertTrue((topGenresB["romance"] ?: 0) >= 3, "Profile B must feature Romance prominently")
        assertTrue(
            (topGenresC["psychological"] ?: 0) + (topGenresC["mystery"] ?: 0) >= 3,
            "Profile C must feature Psychological/Mystery prominently",
        )
    }

    // =========================================================================
    // 4. Watch History Influence & Rewatch Boost
    // =========================================================================

    @Test
    fun `VERIFY-04 Watch history and rewatch frequency measurably boost taste weights and rankings`() {
        println("\n========================================================")
        println("VERIFY-04: Watch History and Rewatch Frequency Verification")
        println("========================================================")

        val animeMecha = RecommendationTestProfiles.createAnime(
            991L,
            "Gundam Iron-Blooded",
            listOf("Mecha", "Sci-Fi"),
            favorite = false,
        )
        val localMap = mapOf(991L to animeMecha)

        // Baseline profile without Mecha history
        val libraryEmpty = emptyList<tachiyomi.domain.library.anime.LibraryAnime>()
        val historySingle = listOf(RecommendationTestProfiles.createHistory(1L, animeMecha))
        val historyRewatched = listOf(
            RecommendationTestProfiles.createHistory(1L, animeMecha),
            RecommendationTestProfiles.createHistory(2L, animeMecha),
            RecommendationTestProfiles.createHistory(3L, animeMecha),
        )

        val profileSingle = engine.buildTasteProfile(libraryEmpty, historySingle, localMap)
        val profileRewatched = engine.buildTasteProfile(libraryEmpty, historyRewatched, localMap)

        println("Single watch Mecha weight: ${profileSingle.positiveGenreWeights["mecha"]}")
        println("Rewatched (3x) Mecha weight: ${profileRewatched.positiveGenreWeights["mecha"]}")
        println("Rewatched genres in profile: ${profileRewatched.rewatchedGenres}")

        // 1 watch = 1.5 weight; 3 watches = 1.5 + (2 * 1.0) = 3.5 weight
        assertEquals(1.5, profileSingle.positiveGenreWeights["mecha"] ?: 0.0, 0.001)
        assertEquals(3.5, profileRewatched.positiveGenreWeights["mecha"] ?: 0.0, 0.001)
        assertTrue(profileRewatched.rewatchedGenres.contains("mecha"))

        // Candidate with Mecha
        val mechaCandidate = RecommendationTestProfiles.createCandidate(
            "anidb_mecha",
            "Gundam 00",
            listOf("Mecha", "Sci-Fi"),
            score = "80%",
        )
        val scoreSingle = engine.scoreCandidate(mechaCandidate, profileSingle, 0.80)
        val scoreRewatched = engine.scoreCandidate(mechaCandidate, profileRewatched, 0.80)

        println(
            String.format(
                "Candidate totalScore single watch: %.4f (behaviorAffinity: %.4f)",
                scoreSingle.totalScore,
                scoreSingle.behaviorAffinity,
            ),
        )
        println(
            String.format(
                "Candidate totalScore rewatched:    %.4f (behaviorAffinity: %.4f)",
                scoreRewatched.totalScore,
                scoreRewatched.behaviorAffinity,
            ),
        )

        assertTrue(
            scoreRewatched.behaviorAffinity > scoreSingle.behaviorAffinity,
            "Rewatching must increase behaviorAffinity",
        )
        assertTrue(scoreRewatched.totalScore > scoreSingle.totalScore, "Rewatching must increase totalScore")
    }

    // =========================================================================
    // 5. Completed Anime: Influence & Library Exclusion
    // =========================================================================

    @Test
    fun `VERIFY-05 Completed anime influence taste profile and are excluded when in library`() {
        println("\n========================================================")
        println("VERIFY-05: Completed Anime Verification")
        println("========================================================")

        val animeFrieren = RecommendationTestProfiles.createAnime(
            1L,
            "Frieren: Beyond Journey's End",
            listOf("Fantasy", "Adventure"),
            favorite = true,
        )
        val libCompleted = RecommendationTestProfiles.createLibraryAnime(animeFrieren, seenCount = 28, totalCount = 28)
        val localMap = mapOf(1L to animeFrieren)

        val profile = engine.buildTasteProfile(listOf(libCompleted), emptyList(), localMap)
        assertTrue(profile.completedTitles.contains(engine.normalizeTitle("Frieren: Beyond Journey's End")))
        assertTrue(profile.completedAnimeIds.contains(1L))
        assertTrue(profile.completedGenres.contains("fantasy"))

        val candidateFrieren = RecommendationTestProfiles.createCandidate(
            "anidb_9019",
            "Frieren: Beyond Journey's End",
            listOf("Fantasy", "Adventure"),
            localAnimeId = 1L,
        )
        val candidateOther = RecommendationTestProfiles.createCandidate(
            "anidb_9002",
            "Solo Leveling",
            listOf("Action", "Adventure", "Fantasy"),
        )

        // 1. With excludeCompleted = true: Frieren must be filtered out
        val resultExcluded = engine.computeRecommendations(
            candidates = listOf(candidateFrieren, candidateOther),
            library = listOf(libCompleted),
            history = emptyList(),
            localAnimeById = localMap,
            excludeCompleted = true,
        )
        assertEquals(1, resultExcluded.items.size)
        assertEquals("Solo Leveling", resultExcluded.items[0].title)

        // 2. With excludeCompleted = false: Frieren can be recommended if not excluded by library
        val resultIncluded = engine.computeRecommendations(
            candidates = listOf(candidateFrieren, candidateOther),
            library = listOf(libCompleted),
            history = emptyList(),
            localAnimeById = localMap,
            excludeCompleted = false,
            excludeLibrary = false,
        )
        assertTrue(resultIncluded.items.any { it.title == "Frieren: Beyond Journey's End" })
        println(
            "Successfully verified: Completed anime is excluded from recommendation rail when excludeCompleted = true",
        )
    }

    // =========================================================================
    // 6. Currently Watching vs Incomplete Watch Progress
    // =========================================================================

    @Test
    fun `VERIFY-06 Incomplete watch progress is positive engagement and not treated as dislike`() {
        println("\n========================================================")
        println("VERIFY-06: Incomplete Watch Progress Verification")
        println("========================================================")

        val animePartial = RecommendationTestProfiles.createAnime(
            2L,
            "Steins;Gate",
            listOf("Sci-Fi", "Thriller"),
            favorite = false,
            status = SAnime.ONGOING.toLong(),
        )
        val libPartial = RecommendationTestProfiles.createLibraryAnime(animePartial, seenCount = 3, totalCount = 24)
        val localMap = mapOf(2L to animePartial)

        val profile = engine.buildTasteProfile(listOf(libPartial), emptyList(), localMap)

        println("Partial watch (3/24 eps) positive weights: ${profile.positiveGenreWeights}")
        println("Partial watch negative weights: ${profile.negativeGenreWeights}")

        assertTrue((profile.positiveGenreWeights["sci-fi"] ?: 0.0) > 0.0)
        assertEquals(0, profile.negativeGenreWeights.size, "Incomplete progress must NOT generate negative weights")
    }

    // =========================================================================
    // 7. Dynamic Shift: Before and After Activity Change
    // =========================================================================

    @Test
    fun `VERIFY-07 Dynamic user activity change causes recommendations to measurably shift`() {
        println("\n========================================================")
        println("VERIFY-07: Dynamic Activity Change (Before vs After)")
        println("========================================================")

        // Initial state: User only has Action anime (Profile A subset)
        val animeAction = RecommendationTestProfiles.createAnime(
            1L,
            "Demon Slayer",
            listOf("Action", "Supernatural"),
            favorite = true,
        )
        val libraryInitial = listOf(
            RecommendationTestProfiles.createLibraryAnime(
                animeAction,
                seenCount = 26,
                totalCount = 26,
            ),
        )
        val historyInitial = listOf(RecommendationTestProfiles.createHistory(1L, animeAction))
        val localMapInitial = mapOf(1L to animeAction)

        val resultBefore = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = libraryInitial,
            history = historyInitial,
            localAnimeById = localMapInitial,
            limit = 6,
        )

        // User now binging Romance: adds Toradora and Kaguya-sama, favorites them, and completes them
        val animeRomance1 = RecommendationTestProfiles.createAnime(
            2L,
            "Toradora!",
            listOf("Romance", "Comedy", "Drama"),
            favorite = true,
        )
        val animeRomance2 = RecommendationTestProfiles.createAnime(
            3L,
            "Kaguya-sama: Love is War",
            listOf("Romance", "Comedy", "Psychological"),
            favorite = true,
        )
        val libraryAfter = libraryInitial +
            listOf(
                RecommendationTestProfiles.createLibraryAnime(animeRomance1, seenCount = 25, totalCount = 25),
                RecommendationTestProfiles.createLibraryAnime(animeRomance2, seenCount = 12, totalCount = 12),
            )
        val historyAfter = historyInitial +
            listOf(
                RecommendationTestProfiles.createHistory(2L, animeRomance1),
                RecommendationTestProfiles.createHistory(3L, animeRomance2),
                RecommendationTestProfiles.createHistory(4L, animeRomance2), // Rewatch
            )
        val localMapAfter = localMapInitial + mapOf(2L to animeRomance1, 3L to animeRomance2)
        val userRatingsAfter = mapOf(2L to 10.0, 3L to 10.0)

        val resultAfter = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = libraryAfter,
            history = historyAfter,
            localAnimeById = localMapAfter,
            userRatings = userRatingsAfter,
            limit = 6,
        )

        val titlesBefore = resultBefore.items.map { it.title }
        val titlesAfter = resultAfter.items.map { it.title }

        println("\nRank | BEFORE (Action Only)           | AFTER (Action + Romance Binge)")
        println("-----+--------------------------------+--------------------------------")
        for (i in 0 until maxOf(titlesBefore.size, titlesAfter.size)) {
            val b = titlesBefore.getOrNull(i) ?: ""
            val a = titlesAfter.getOrNull(i) ?: ""
            println(String.format("%4d | %-30s | %-30s", i + 1, b, a))
        }

        val addedTitles = titlesAfter - titlesBefore.toSet()
        val removedTitles = titlesBefore - titlesAfter.toSet()

        println("\nAdded Titles: $addedTitles")
        println("Removed Titles: $removedTitles")

        assertTrue(addedTitles.isNotEmpty(), "Recommendations must shift dynamically when user activity changes")
        assertTrue(
            addedTitles.any {
                it.contains("Dangers in My Heart") ||
                    it.contains("Kaguya-sama") ||
                    it.contains("Fruits Basket")
            },
            "New recommendations must reflect the newly added Romance preferences",
        )
    }

    // =========================================================================
    // 8. Dismissal Filtering & Restoration
    // =========================================================================

    @Test
    fun `VERIFY-08 Dismissed titles are filtered out and restore upon feedback clear`() {
        println("\n========================================================")
        println("VERIFY-08: Dismissal Filtering & Restoration Verification")
        println("========================================================")

        val profile = RecommendationTestProfiles.profileA
        val candidateToDismiss = "anidb_9001" // Chainsaw Man

        // 1. Without dismissal: Chainsaw Man is recommended near the top
        val resultBefore = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            dismissedAnimeIds = emptySet(),
            limit = 5,
        )
        assertTrue(
            resultBefore.items.any { it.id == candidateToDismiss },
            "Chainsaw Man should be recommended before dismissal",
        )

        // 2. With dismissal token: Chainsaw Man is immediately excluded
        val resultDismissed = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            dismissedAnimeIds = setOf(candidateToDismiss),
            limit = 5,
        )
        assertFalse(
            resultDismissed.items.any { it.id == candidateToDismiss },
            "Chainsaw Man must be excluded after dismissal",
        )

        // 3. Clear dismissal: Chainsaw Man returns
        val resultRestored = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            dismissedAnimeIds = emptySet(),
            limit = 5,
        )
        assertTrue(
            resultRestored.items.any { it.id == candidateToDismiss },
            "Chainsaw Man must return when dismissals are cleared",
        )
        assertEquals(
            resultBefore.items.map { it.id },
            resultRestored.items.map { it.id },
            "Ranked list must be identical before dismissal and after clearance",
        )
    }

    // =========================================================================
    // 9. Determinism and Repeatability
    // =========================================================================

    @Test
    fun `VERIFY-09 Recommendation rankings are 100 percent deterministic across repeated invocations`() {
        println("\n========================================================")
        println("VERIFY-09: Determinism and Repeatability Verification")
        println("========================================================")

        val profile = RecommendationTestProfiles.profileD
        val runs = (1..5).map {
            engine.computeRecommendations(
                candidates = candidateCatalog,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )
        }

        val firstRunIds = runs[0].items.map { it.id }
        val firstRunScores = runs[0].items.map { it.score }
        val firstRunExplanations = runs[0].explanations

        for (i in 1 until runs.size) {
            val runIds = runs[i].items.map { it.id }
            val runScores = runs[i].items.map { it.score }
            val runExplanations = runs[i].explanations

            assertEquals(firstRunIds, runIds, "Run $i item IDs differ from Run 1")
            assertEquals(firstRunScores, runScores, "Run $i scores differ from Run 1")
            assertEquals(firstRunExplanations, runExplanations, "Run $i explanations differ from Run 1")
        }

        println("Confirmed: 5 independent runs produced identical recommendations, scores, and explanations.")
    }

    // =========================================================================
    // 10. Missing / Insufficient Metadata Robustness
    // =========================================================================

    @Test
    fun `VERIFY-10 Recommendation engine handles missing or insufficient metadata gracefully without crashing`() {
        println("\n========================================================")
        println("VERIFY-10: Missing/Insufficient Metadata Robustness Verification")
        println("========================================================")

        val brokenCandidates = listOf(
            HomeMediaItem(
                id = "broken_1", title = "No Genres", coverUrl = null, bannerUrl = null, description = null,
                score = "80%", year = "2024", format = "TV", status = "Completed", genres = emptyList(),
            ),
            HomeMediaItem(
                id = "broken_2", title = "No Score", coverUrl = null, bannerUrl = null, description = null,
                score = null, year = "2024", format = "TV", status = "Completed", genres = listOf("Action"),
            ),
            HomeMediaItem(
                id = "broken_3", title = "No Year", coverUrl = null, bannerUrl = null, description = null,
                score = "85%", year = null, format = "TV", status = "Completed", genres = listOf("Action"),
            ),
            HomeMediaItem(
                id = "broken_4", title = "Malformed Year", coverUrl = null, bannerUrl = null,
                description = null, score = "85%", year = "Invalid Season", format = "TV",
                status =
                "Completed",
                genres = listOf("Action"),
            ),
            HomeMediaItem(
                id = "broken_5", title = "Malformed Score", coverUrl = null, bannerUrl = null,
                description = null, score = "N/A", year = "2024", format = "TV", status = "Completed",
                genres =
                listOf("Action"),
            ),
            HomeMediaItem(
                id = "broken_6", title = "Completely Empty Metadata", coverUrl = null, bannerUrl = null,
                description = null, score = null, year = null, status = null, format = null, genres = emptyList(),
            ),
        )

        val profile = RecommendationTestProfiles.profileA
        val result = engine.computeRecommendations(
            candidates = brokenCandidates,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
        )

        assertEquals(6, result.items.size, "All 6 broken candidates must be scored and returned safely without crash")
        println("Scored items with missing metadata:")
        result.items.forEach { item ->
            println(
                String.format(
                    "  ID: %-10s | Title: %-25s | Explanation: %s",
                    item.id,
                    item.title,
                    item.explanation,
                ),
            )
        }

        // Empty candidates check
        val emptyResult = engine.computeRecommendations(
            candidates = emptyList(),
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            fallbackPool = emptyList(),
        )
        assertTrue(emptyResult.items.isEmpty())
        assertFalse(emptyResult.isPersonalized)
    }
}
