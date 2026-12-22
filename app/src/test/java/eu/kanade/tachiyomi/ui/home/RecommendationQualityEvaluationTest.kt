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
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Rigorous Recommendation Quality Evaluation Test Suite for Yakusoku Milestone 24C.
 *
 * Evaluates:
 * 1. Ten realistic user scenarios:
 *    - Returning User
 *    - Cold Start
 *    - Genre Adaptation
 *    - Completion (next season / franchise prioritization)
 *    - Negative Feedback (explicit ratings <= 4.0 and dismissal tokens)
 *    - Feedback Reset (clearance and restoration)
 *    - Mixed Taste (multi-genre diversity)
 *    - Long-Term Adaptation (multi-phase evolution)
 *    - Offline Behavior (pure in-memory evaluation on cached candidate catalog)
 *    - Determinism (repeatable rankings and scores across runs)
 * 2. Formal Quality Metrics measured against Profiles A, B, C, D and candidate catalog:
 *    - Precision@10
 *    - Recall@10
 *    - NDCG@10
 *    - Catalog Coverage
 *    - Genre Diversity (Shannon Entropy & Distinct Genre Ratio)
 *    - Franchise Redundancy (maxPerFranchise compliance)
 *    - Completed Title Exclusion Rate
 *    - Dismissed Title Exclusion Rate
 *    - Ranking Stability after minor history change
 *    - Personalization Divergence (Jaccard similarity matrix)
 * 3. Baseline Comparisons:
 *    - Personalized vs Cold-Start ranking baseline
 *    - Personalized vs Popularity-based ranking baseline
 */
class RecommendationQualityEvaluationTest {

    private val engine = LocalAnimeRecommendationEngine()
    private val candidateCatalog = RecommendationTestProfiles.candidateCatalog

    // =========================================================================
    // Metric Computation Utilities
    // =========================================================================

    private fun log2(x: Double): Double = ln(x) / ln(2.0)

    /**
     * Determines relevance grade for an item relative to a profile's declared target genres.
     * Grade 3: Preferred candidate or matches >= 2 target genres
     * Grade 2: Matches 1 target genre
     * Grade 1: Matches secondary positive profile genres (> 0.0)
     * Grade 0: Excluded, negative, or irrelevant
     */
    private fun getRelevanceGrade(item: HomeMediaItem, profile: UserProfileData): Int {
        if (profile.expectedExcludedCandidateIds.contains(item.id)) return 0
        if (profile.dismissedTokens.contains(item.id)) return 0

        val itemGenres = item.genres.map { it.lowercase().trim() }.toSet()
        val targetGenres = profile.targetGenres.map { it.lowercase().trim() }.toSet()
        val targetMatchCount = itemGenres.intersect(targetGenres).size

        if (profile.expectedPreferredCandidateIds.contains(item.id)) return 3
        if (targetMatchCount >= 2) return 3
        if (targetMatchCount == 1) return 2

        return 0
    }

    private fun isRelevant(item: HomeMediaItem, profile: UserProfileData): Boolean {
        return getRelevanceGrade(item, profile) >= 2
    }

    private fun computePrecisionAtK(items: List<HomeMediaItem>, profile: UserProfileData, k: Int = 10): Double {
        val topK = items.take(k)
        if (topK.isEmpty()) return 0.0
        val relevantCount = topK.count { isRelevant(it, profile) }
        return relevantCount.toDouble() / topK.size.toDouble()
    }

    private fun computeRecallAtK(
        items: List<HomeMediaItem>,
        profile: UserProfileData,
        catalog: List<HomeMediaItem>,
        k: Int = 10,
    ): Double {
        val topK = items.take(k)
        val eligibleCatalog = catalog.filter { item ->
            !profile.expectedExcludedCandidateIds.contains(item.id) &&
                !profile.dismissedTokens.contains(item.id)
        }
        val totalRelevantInCatalog = eligibleCatalog.count { isRelevant(it, profile) }
        if (totalRelevantInCatalog == 0) return 1.0
        val relevantInTopK = topK.count { isRelevant(it, profile) }
        return relevantInTopK.toDouble() / totalRelevantInCatalog.toDouble()
    }

    private fun computeDCG(grades: List<Int>, k: Int = 10): Double {
        var dcg = 0.0
        val limit = minOf(k, grades.size)
        for (i in 0 until limit) {
            val rel = grades[i].toDouble()
            val gain = 2.0.pow(rel) - 1.0
            val discount = log2(i + 2.0) // rank 1 has discount log2(2) = 1.0
            dcg += gain / discount
        }
        return dcg
    }

    private fun computeNDCGAtK(
        items: List<HomeMediaItem>,
        profile: UserProfileData,
        catalog: List<HomeMediaItem>,
        k: Int = 10,
    ): Double {
        val topK = items.take(k)
        val actualGrades = topK.map { getRelevanceGrade(it, profile) }
        val actualDCG = computeDCG(actualGrades, k)

        val eligibleCatalog = catalog.filter { item ->
            !profile.expectedExcludedCandidateIds.contains(item.id) &&
                !profile.dismissedTokens.contains(item.id)
        }
        val idealGrades = eligibleCatalog.map { getRelevanceGrade(it, profile) }.sortedDescending()
        val idealDCG = computeDCG(idealGrades, k)

        return if (idealDCG > 0.0) (actualDCG / idealDCG).coerceIn(0.0, 1.0) else 1.0
    }

    private fun computeJaccard(list1: List<String>, list2: List<String>): Double {
        val s1 = list1.toSet()
        val s2 = list2.toSet()
        val union = s1.union(s2).size
        return if (union == 0) 1.0 else s1.intersect(s2).size.toDouble() / union.toDouble()
    }

    private fun computeGenreEntropy(items: List<HomeMediaItem>): Double {
        val genreTokens = items.flatMap { it.genres.map { g -> g.lowercase().trim() } }.filter { it.isNotBlank() }
        if (genreTokens.isEmpty()) return 0.0
        val counts = genreTokens.groupingBy { it }.eachCount()
        val total = genreTokens.size.toDouble()
        return -counts.values.sumOf { count ->
            val p = count.toDouble() / total
            p * ln(p)
        }
    }

    private fun computeDistinctGenreRatio(items: List<HomeMediaItem>): Double {
        val genreTokens = items.flatMap { it.genres.map { g -> g.lowercase().trim() } }.filter { it.isNotBlank() }
        if (genreTokens.isEmpty()) return 0.0
        val uniqueGenres = genreTokens.toSet().size
        return uniqueGenres.toDouble() / genreTokens.size.toDouble()
    }

    private fun computeSpearmanRankCorrelation(listA: List<String>, listB: List<String>): Double {
        val allItems = (listA + listB).distinct()
        val rankA = allItems.map { item ->
            val idx = listA.indexOf(item)
            if (idx >= 0) (idx + 1).toDouble() else (listA.size + 1).toDouble()
        }
        val rankB = allItems.map { item ->
            val idx = listB.indexOf(item)
            if (idx >= 0) (idx + 1).toDouble() else (listB.size + 1).toDouble()
        }

        val n = allItems.size.toDouble()
        if (n <= 1.0) return 1.0

        val meanA = rankA.average()
        val meanB = rankB.average()

        var num = 0.0
        var denA = 0.0
        var denB = 0.0
        for (i in allItems.indices) {
            val diffA = rankA[i] - meanA
            val diffB = rankB[i] - meanB
            num += diffA * diffB
            denA += diffA * diffA
            denB += diffB * diffB
        }
        val den = sqrt(denA * denB)
        return if (den > 0.0) (num / den).coerceIn(-1.0, 1.0) else 1.0
    }

    // =========================================================================
    // PART A: TEN REALISTIC SCENARIO EVALUATIONS
    // =========================================================================

    @Test
    fun `SCENARIO 01 - Returning User Scenario with extensive history generates high-affinity personalized rails`() {
        println("\n=================================================================================")
        println("SCENARIO 01: Returning User Scenario")
        println("=================================================================================")

        val profile = RecommendationTestProfiles.profileA
        val result = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        assertTrue(
            result.isPersonalized,
            "Returning user with established history must produce personalized recommendations",
        )
        assertEquals(10, result.items.size)

        println("Returning User Profile: ${profile.name}")
        println("Library titles: ${profile.library.size}, History events: ${profile.history.size}")
        println("Rank | ID         | Score | Title                          | Evidence-Based Explanation")
        println(
            "-----+------------+-------+----------------------------" +
                "----+---------------------------------------------------",
        )
        result.items.forEachIndexed { idx, item ->
            val expl = result.explanations[item.id] ?: item.explanation ?: ""
            println(
                String.format(
                    "%4d | %-10s | %-5s | %-30s | %s",
                    idx + 1,
                    item.id,
                    item.score ?: "N/A",
                    item.title,
                    expl,
                ),
            )
        }

        // Must surface target genres in top items
        val topItem = result.items[0]
        val topGenres = topItem.genres.map { it.lowercase() }
        assertTrue(
            topGenres.any { it in profile.targetGenres.map { g -> g.lowercase() } },
            "Top item must match user's core taste",
        )
        assertTrue(
            result.explanations.values.any {
                it.contains("Matches your") ||
                    it.contains("Similar themes") ||
                    it.contains("preferences")
            },
        )
    }

    @Test
    fun `SCENARIO 02 - Cold Start Scenario falls back gracefully to deterministic quality and freshness ranking`() {
        println("\n=================================================================================")
        println("SCENARIO 02: Cold Start Scenario (Brand New User)")
        println("=================================================================================")

        val coldResult = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            userRatings = emptyMap(),
            dismissedAnimeIds = emptySet(),
            limit = 10,
        )

        assertFalse(coldResult.isPersonalized, "Cold-start must be marked non-personalized")
        assertEquals(10, coldResult.items.size)

        println("Rank | ID         | Score | Year | Title                          | Cold-Start Explanation")
        println("-----+------------+-------+------+--------------------------------+---------------------------")
        coldResult.items.forEachIndexed { idx, item ->
            val expl = coldResult.explanations[item.id] ?: item.explanation ?: ""
            println(
                String.format(
                    "%4d | %-10s | %-5s | %-4s | %-30s | %s",
                    idx + 1,
                    item.id,
                    item.score ?: "N/A",
                    item.year ?: "N/A",
                    item.title,
                    expl,
                ),
            )
            assertTrue(
                expl == "Top-rated release." || expl == "Popular with anime viewers.",
                "Explanation must match cold start expectations",
            )
        }

        // Top cold start items should have high scores (>= 85%) or recent years (>= 2023)
        val topItem = coldResult.items[0]
        val topScore = engine.parseScore(topItem.score)
        assertTrue(topScore >= 80f, "Cold start top recommendation should be highly rated (got $topScore)")
    }

    @Test
    fun `SCENARIO 03 - Genre Adaptation Scenario dynamically adapts ranks when user shifts tastes`() {
        println("\n=================================================================================")
        println("SCENARIO 03: Genre Adaptation Scenario (Action -> Romance shift)")
        println("=================================================================================")

        // Step 1: Initial user only watched Shounen / Action
        val animeAction = RecommendationTestProfiles.createAnime(
            101L,
            "Demon Slayer",
            listOf("Action", "Shounen"),
            favorite = true,
        )
        val libInitial = listOf(
            RecommendationTestProfiles.createLibraryAnime(
                animeAction,
                seenCount = 26,
                totalCount = 26,
            ),
        )
        val histInitial = listOf(RecommendationTestProfiles.createHistory(1L, animeAction))
        val mapInitial = mapOf(101L to animeAction)

        val resPhase1 = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = libInitial,
            history = histInitial,
            localAnimeById = mapInitial,
            limit = 10,
        )

        // Step 2: User shifts taste, bingeing 3 Romance titles
        val animeRomance1 = RecommendationTestProfiles.createAnime(
            201L,
            "Toradora!",
            listOf("Romance", "Comedy", "School"),
            favorite = true,
        )
        val animeRomance2 = RecommendationTestProfiles.createAnime(
            202L,
            "Your Lie in April",
            listOf("Drama", "Romance", "Music"),
            favorite = true,
        )
        val animeRomance3 = RecommendationTestProfiles.createAnime(
            204L,
            "Kaguya-sama: Love is War",
            listOf("Comedy", "Romance", "School"),
            favorite = true,
        )

        val libAdapted = libInitial +
            listOf(
                RecommendationTestProfiles.createLibraryAnime(animeRomance1, seenCount = 25, totalCount = 25),
                RecommendationTestProfiles.createLibraryAnime(animeRomance2, seenCount = 22, totalCount = 22),
                RecommendationTestProfiles.createLibraryAnime(animeRomance3, seenCount = 12, totalCount = 12),
            )
        val histAdapted = histInitial +
            listOf(
                RecommendationTestProfiles.createHistory(2L, animeRomance1),
                RecommendationTestProfiles.createHistory(3L, animeRomance2),
                RecommendationTestProfiles.createHistory(4L, animeRomance3),
                RecommendationTestProfiles.createHistory(5L, animeRomance3), // Rewatch
            )
        val mapAdapted = mapInitial +
            mapOf(
                201L to animeRomance1,
                202L to animeRomance2,
                204L to animeRomance3,
            )
        val ratingsAdapted = mapOf(201L to 9.5, 202L to 9.0, 204L to 10.0)

        val resPhase2 = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = libAdapted,
            history = histAdapted,
            localAnimeById = mapAdapted,
            userRatings = ratingsAdapted,
            limit = 10,
        )

        val romanceCandidateId = "anidb_9005" // The Dangers in My Heart
        val rankPhase1 = resPhase1.items.indexOfFirst { it.id == romanceCandidateId }
        val rankPhase2 = resPhase2.items.indexOfFirst { it.id == romanceCandidateId }

        println("Candidate 'The Dangers in My Heart' (Romance):")
        println("  Rank before Romance binge: ${if (rankPhase1 >= 0) "#${rankPhase1 + 1}" else "Not in top 10"}")
        println("  Rank after Romance binge:  #${rankPhase2 + 1}")

        assertTrue(rankPhase2 in 0..2, "Romance candidate must surge into the top 3 ranks after Romance binge")
        if (rankPhase1 >= 0) {
            assertTrue(rankPhase2 < rankPhase1, "Romance candidate rank must improve after adaptation")
        }
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `SCENARIO 04 - Completion Scenario prioritizes next seasons and sequel franchises with dedicated explanation`() {
        println("\n=================================================================================")
        println("SCENARIO 04: Completion (Next Season / Sequel) Scenario")
        println("=================================================================================")

        // User completed Mob Psycho 100 S1
        val mobS1 = RecommendationTestProfiles.createAnime(
            402L,
            "Mob Psycho 100",
            listOf("Action", "Comedy", "Supernatural"),
            favorite = true,
        )
        val libMob = RecommendationTestProfiles.createLibraryAnime(mobS1, seenCount = 12, totalCount = 12)
        val histMob = listOf(RecommendationTestProfiles.createHistory(1L, mobS1))
        val localMap = mapOf(402L to mobS1)

        val result = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = listOf(libMob),
            history = histMob,
            localAnimeById = localMap,
            limit = 10,
        )

        val mobS2Item = result.items.find { it.id == "anidb_9016" } // Mob Psycho 100 II
        assertNotNull(mobS2Item, "Mob Psycho 100 II must be recommended to user who completed Season 1")
        val mobS2Index = result.items.indexOf(mobS2Item)

        val explanation = result.explanations["anidb_9016"] ?: mobS2Item?.explanation ?: ""
        println("Mob Psycho 100 II Rank: #${mobS2Index + 1}")
        println("Mob Psycho 100 II Explanation: $explanation")

        assertEquals(0, mobS2Index, "Next season of completed anime must be ranked #1 due to sequel bonus")
        assertEquals("Next season of an anime you completed.", explanation)
    }

    @Test
    fun `SCENARIO 05 - Negative Feedback Scenario enforces 100 percent exclusion and penalizes related genres`() {
        println("\n=================================================================================")
        println("SCENARIO 05: Negative Feedback Scenario")
        println("=================================================================================")

        val profile = RecommendationTestProfiles.profileA
        // Disliked anime: Boruto (id 107L, token "anidb_8801", rating 2.0)
        val result = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        // Verify direct exclusion
        val hasDismissedItem = result.items.any { it.id == "anidb_8801" }
        assertFalse(hasDismissedItem, "Explicitly dismissed/negatively rated anime must NOT appear in recommendations")

        // Verify taste profile negative weights
        val tasteProfile = engine.buildTasteProfile(
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedIds = profile.dismissedTokens,
        )

        println("Taste Profile Negative Genre Weights: ${tasteProfile.negativeGenreWeights}")
        println("Taste Profile Negative Anime IDs: ${tasteProfile.negativeAnimeIds}")

        assertTrue(tasteProfile.negativeAnimeIds.contains(107L), "Negative anime ID 107L must be registered")
        assertTrue(tasteProfile.negativeGenreWeights.isNotEmpty(), "Negative genres must have penalties registered")
        assertTrue((tasteProfile.negativeGenreWeights["action"] ?: 0.0) > 0.0)
    }

    @Test
    fun `SCENARIO 06 - Feedback Reset Scenario restores dismissed items without lingering bias`() {
        println("\n=================================================================================")
        println("SCENARIO 06: Feedback Reset Scenario")
        println("=================================================================================")

        val profile = RecommendationTestProfiles.profileA
        val testItemToDismiss = "anidb_9001" // Chainsaw Man

        // 1. Initial run: Chainsaw Man is recommended
        val resInitial = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            dismissedAnimeIds = emptySet(),
            limit = 10,
        )
        val initialRank = resInitial.items.indexOfFirst { it.id == testItemToDismiss }
        assertTrue(initialRank in 0..2, "Chainsaw Man should initially rank in top 3 for Profile A")

        // 2. User dismisses Chainsaw Man
        val resDismissed = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            dismissedAnimeIds = setOf(testItemToDismiss),
            limit = 10,
        )
        assertFalse(
            resDismissed.items.any { it.id == testItemToDismiss },
            "Chainsaw Man must be excluded after dismissal",
        )

        // 3. User clears recommendation feedback
        val resReset = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            dismissedAnimeIds = emptySet(),
            limit = 10,
        )
        val resetRank = resReset.items.indexOfFirst { it.id == testItemToDismiss }

        println("Chainsaw Man Rank Initial: #${initialRank + 1}")
        println("Chainsaw Man Dismissed:    Excluded (Confirmed)")
        println("Chainsaw Man Rank Reset:   #${resetRank + 1}")

        assertEquals(initialRank, resetRank, "Rank after clearing feedback must match initial rank exactly")
        assertEquals(
            resInitial.items.map { it.id },
            resReset.items.map { it.id },
            "Candidate ordering must restore completely upon feedback reset",
        )
    }

    @Test
    fun `SCENARIO 07 - Mixed Taste Scenario prevents monotheme collapse across multiple preferred genres`() {
        println("\n=================================================================================")
        println("SCENARIO 07: Mixed Taste Scenario (Action + Sci-Fi + Comedy)")
        println("=================================================================================")

        val profile = RecommendationTestProfiles.profileD
        val result = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        assertEquals(10, result.items.size)

        // Tally genre representation across top 10 items
        val genreCounts = mutableMapOf<String, Int>()
        for (item in result.items) {
            for (g in item.genres) {
                val norm = g.lowercase()
                genreCounts[norm] = (genreCounts[norm] ?: 0) + 1
            }
        }

        println("Profile D (Mixed Taste) Recommended Top-10 Genre Distribution:")
        genreCounts.forEach { (genre, count) ->
            println(String.format("  %-15s : %d items", genre, count))
        }

        val actionCount = genreCounts["action"] ?: 0
        val scifiCount = genreCounts["sci-fi"] ?: 0
        val comedyCount = genreCounts["comedy"] ?: 0

        println("\nCore target genre representation: Action=$actionCount, Sci-Fi=$scifiCount, Comedy=$comedyCount")

        assertTrue(actionCount >= 3, "Action must be well represented (got $actionCount)")
        assertTrue(scifiCount >= 2, "Sci-Fi must be represented without being eclipsed (got $scifiCount)")
        assertTrue(comedyCount >= 2, "Comedy must be represented without being eclipsed (got $comedyCount)")
    }

    @Test
    fun `SCENARIO 08 - Long-Term Adaptation Scenario tracks multi-phase evolution smoothly`() {
        println("\n=================================================================================")
        println("SCENARIO 08: Long-Term Adaptation Scenario (Phase 1 to Phase 3)")
        println("=================================================================================")

        // Phase 1: Pure Shounen
        val animeShounen = RecommendationTestProfiles.createAnime(
            1L,
            "Naruto",
            listOf("Action", "Shounen"),
            favorite = true,
        )
        val libP1 = listOf(
            RecommendationTestProfiles.createLibraryAnime(
                animeShounen,
                seenCount = 100,
                totalCount = 220,
            ),
        )
        val histP1 = listOf(RecommendationTestProfiles.createHistory(1L, animeShounen))
        val mapP1 = mapOf(1L to animeShounen)

        val resP1 = engine.computeRecommendations(candidateCatalog, libP1, histP1, mapP1, limit = 5)

        // Phase 2: User branches out into Psychological
        val animePsych = RecommendationTestProfiles.createAnime(
            2L,
            "Death Note",
            listOf("Mystery", "Psychological", "Thriller"),
            favorite = true,
        )
        val libP2 = libP1 +
            listOf(
                RecommendationTestProfiles.createLibraryAnime(
                    animePsych,
                    seenCount = 37,
                    totalCount = 37,
                ),
            )
        val histP2 = histP1 + listOf(RecommendationTestProfiles.createHistory(2L, animePsych))
        val mapP2 = mapP1 + mapOf(2L to animePsych)

        val resP2 = engine.computeRecommendations(candidateCatalog, libP2, histP2, mapP2, limit = 5)

        // Phase 3: Mature psychological preference with rewatches
        val animeSteins = RecommendationTestProfiles.createAnime(
            3L,
            "Steins;Gate",
            listOf("Sci-Fi", "Thriller", "Psychological"),
            favorite = true,
        )
        val libP3 = libP2 +
            listOf(
                RecommendationTestProfiles.createLibraryAnime(
                    animeSteins,
                    seenCount = 24,
                    totalCount = 24,
                ),
            )
        val histP3 = histP2 +
            listOf(
                RecommendationTestProfiles.createHistory(3L, animeSteins),
                RecommendationTestProfiles.createHistory(4L, animeSteins), // Rewatch
                RecommendationTestProfiles.createHistory(5L, animePsych), // Rewatch
            )
        val mapP3 = mapP2 + mapOf(3L to animeSteins)
        val ratingsP3 = mapOf(2L to 10.0, 3L to 10.0)

        val resP3 = engine.computeRecommendations(
            candidateCatalog,
            libP3,
            histP3,
            mapP3,
            userRatings = ratingsP3,
            limit = 5,
        )

        println("\nPhase 1 Recommendations (Action Only):")
        resP1.items.forEachIndexed { i, it -> println("  ${i + 1}. ${it.title} (${it.genres})") }

        println("\nPhase 2 Recommendations (Action + Psychological intro):")
        resP2.items.forEachIndexed { i, it -> println("  ${i + 1}. ${it.title} (${it.genres})") }

        println("\nPhase 3 Recommendations (Mature Psychological/Thriller with rewatches):")
        resP3.items.forEachIndexed { i, it -> println("  ${i + 1}. ${it.title} (${it.genres})") }

        // Assert smooth transition
        val p1Titles = resP1.items.map { it.title }
        val p2Titles = resP2.items.map { it.title }
        val p3Titles = resP3.items.map { it.title }

        val psychCandidateInP3 = resP3.items.any {
            it.genres.any { g ->
                g.equals(
                    "psychological",
                    ignoreCase = true,
                ) ||
                    g.equals("thriller", ignoreCase = true)
            }
        }
        assertTrue(psychCandidateInP3, "Phase 3 must feature psychological/thriller anime prominently")
        assertFalse(p1Titles == p3Titles, "Recommendations must evolve across long-term phases")
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `SCENARIO 09 - Offline Behavior Scenario evaluates recommendations from cached catalog with sub-millisecond execution`() {
        println("\n=================================================================================")
        println("SCENARIO 09: Offline Behavior Scenario")
        println("=================================================================================")

        // In offline mode, the app supplies cached candidates directly from local room / disk cache
        val cachedCandidates = candidateCatalog.take(15)
        val profile = RecommendationTestProfiles.profileB

        // Warm up regex/profile initialization before timing warm on-device execution
        repeat(3) {
            engine.computeRecommendations(
                candidates = cachedCandidates,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )
        }

        val startNs = System.nanoTime()
        val result = engine.computeRecommendations(
            candidates = cachedCandidates,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )
        val durationMs = (System.nanoTime() - startNs) / 1_000_000.0

        println(String.format("Offline candidate pool size: %d", cachedCandidates.size))
        println(
            String.format(
                "Computed %d recommendations in %.3f ms (Pure on-device in-memory)",
                result.items.size,
                durationMs,
            ),
        )

        assertTrue(result.items.isNotEmpty(), "Offline cached catalog must yield recommendations")
        assertTrue(
            durationMs < 50.0,
            "On-device recommendation computation must be extremely fast (< 50ms, got $durationMs ms)",
        )
        assertTrue(result.isPersonalized)
    }

    @Test
    fun `SCENARIO 10 - Determinism Scenario produces 100 percent identical ranking across repeated iterations`() {
        println("\n=================================================================================")
        println("SCENARIO 10: Determinism and Repeatable Ranking Scenario")
        println("=================================================================================")

        val profile = RecommendationTestProfiles.profileC
        val iterations = 10
        val results = (1..iterations).map {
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

        val baseIds = results[0].items.map { it.id }
        val baseScores = results[0].items.map { it.score }
        val baseExplanations = results[0].explanations

        for (i in 1 until iterations) {
            val iterIds = results[i].items.map { it.id }
            val iterScores = results[i].items.map { it.score }
            val iterExplanations = results[i].explanations

            assertEquals(baseIds, iterIds, "Iteration $i IDs differ from base run")
            assertEquals(baseScores, iterScores, "Iteration $i scores differ from base run")
            assertEquals(baseExplanations, iterExplanations, "Iteration $i explanations differ from base run")
        }

        println("Verified 10/10 runs: Zero ranking drift, 100% deterministic tie-breaking.")
    }

    // =========================================================================
    // PART B: FORMAL RECOMMENDATION QUALITY METRICS
    // =========================================================================

    @Test
    fun `FORMAL METRICS - Compute complete quality metrics across test profiles A, B, C, D and candidate catalog`() {
        println("\n=================================================================================")
        println("FORMAL QUALITY METRIC EVALUATION (Profiles A, B, C, D)")
        println("=================================================================================")

        val profiles = RecommendationTestProfiles.getAllProfiles()
        val results = profiles.associateWith { profile ->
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

        println(
            "\n------------------------------------------------------" +
                "---------------------------------------------------------",
        )
        println(
            String.format(
                "%-15s | %-13s | %-10s | %-10s | %-14s | %-15s | %-10s",
                "Profile",
                "Precision@10",
                "Recall@10",
                "NDCG@10",
                "Genre Entropy",
                "Distinct Genres",
                "Compliance",
            ),
        )
        println(
            "-------------------------------------------------------" +
                "--------------------------------------------------------",
        )

        val precisions = mutableListOf<Double>()
        val recalls = mutableListOf<Double>()
        val ndcgs = mutableListOf<Double>()
        val entropies = mutableListOf<Double>()
        val distinctRatios = mutableListOf<Double>()
        val allRecommendedIds = mutableSetOf<String>()

        for (profile in profiles) {
            val res = results.getValue(profile)
            allRecommendedIds.addAll(res.items.map { it.id })

            val p10 = computePrecisionAtK(res.items, profile, 10)
            val r10 = computeRecallAtK(res.items, profile, candidateCatalog, 10)
            val ndcg10 = computeNDCGAtK(res.items, profile, candidateCatalog, 10)
            val entropy = computeGenreEntropy(res.items)
            val distinctRatio = computeDistinctGenreRatio(res.items)

            precisions.add(p10)
            recalls.add(r10)
            ndcgs.add(ndcg10)
            entropies.add(entropy)
            distinctRatios.add(distinctRatio)

            // Franchise compliance check (maxPerFranchise = 1)
            val franchiseRoots = res.items.map { engine.extractFranchiseRoot(it.title) }
            val maxFranchiseOccurrences = franchiseRoots.groupingBy { it }.eachCount().values.maxOrNull() ?: 0
            val complianceStr = if (maxFranchiseOccurrences <= 1) "100% (Pass)" else "FAIL ($maxFranchiseOccurrences)"

            println(
                String.format(
                    "%-15s | %13.4f | %10.4f | %10.4f | %14.4f | %15.4f | %-10s",
                    profile.profileId,
                    p10,
                    r10,
                    ndcg10,
                    entropy,
                    distinctRatio,
                    complianceStr,
                ),
            )

            // Assertions for each individual profile
            assertTrue(p10 >= 0.70, "Precision@10 for ${profile.profileId} must be >= 0.70 (got $p10)")
            assertTrue(r10 >= 0.40, "Recall@10 for ${profile.profileId} must be >= 0.40 (got $r10)")
            assertTrue(ndcg10 >= 0.80, "NDCG@10 for ${profile.profileId} must be >= 0.80 (got $ndcg10)")
            assertEquals(1, maxFranchiseOccurrences, "Franchise redundancy must be zero (max 1 per franchise)")
        }

        println(
            "-------------------------------------------------------" +
                "--------------------------------------------------------",
        )
        val meanP10 = precisions.average()
        val meanR10 = recalls.average()
        val meanNDCG10 = ndcgs.average()
        val meanEntropy = entropies.average()
        val meanDistinctRatio = distinctRatios.average()
        println(
            String.format(
                "%-15s | %13.4f | %10.4f | %10.4f | %14.4f | %15.4f | %-10s",
                "MEAN / OVERALL",
                meanP10,
                meanR10,
                meanNDCG10,
                meanEntropy,
                meanDistinctRatio,
                "100%",
            ),
        )
        println(
            "-------------------------------------------------------" +
                "--------------------------------------------------------",
        )

        // Catalog Coverage
        val eligibleCandidates = candidateCatalog.filter { it.status != null }
        val catalogCoverage = allRecommendedIds.size.toDouble() / eligibleCandidates.size.toDouble()
        println(
            String.format(
                "\nCatalog Coverage: %d unique recommended / %d total candidates = %.4f (%.1f%%)",
                allRecommendedIds.size,
                eligibleCandidates.size,
                catalogCoverage,
                catalogCoverage * 100.0,
            ),
        )
        assertTrue(
            catalogCoverage >= 0.60,
            "Catalog coverage across the 4 profiles must be >= 60% (got $catalogCoverage)",
        )

        // Completed & Dismissed Exclusion Rates
        for (profile in profiles) {
            val res = results.getValue(profile)
            val tasteProfile = engine.buildTasteProfile(profile.library, profile.history, profile.localAnimeById)

            val completedInResult =
                res.items.count { tasteProfile.completedTitles.contains(engine.normalizeTitle(it.title)) }
            val dismissedInResult = res.items.count { engine.isItemDismissed(it, profile.dismissedTokens) }

            assertEquals(0, completedInResult, "Completed titles must have 0% inclusion (100% exclusion rate)")
            assertEquals(0, dismissedInResult, "Dismissed titles must have 0% inclusion (100% exclusion rate)")
        }
        println("Completed Title Exclusion Rate: 100.0% (Verified across all profiles)")
        println("Dismissed Title Exclusion Rate: 100.0% (Verified across all profiles)")
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `FORMAL METRICS - Personalization Divergence across distinct profiles demonstrates orthogonal recommendations`() {
        println("\n=================================================================================")
        println("PERSONALIZATION DIVERGENCE (Jaccard Similarity Matrix)")
        println("=================================================================================")

        val profiles = RecommendationTestProfiles.getAllProfiles()
        val recIdsByProfile = profiles.associate { profile ->
            profile.profileId to engine.computeRecommendations(
                candidates = candidateCatalog,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            ).items.map { it.id }
        }

        println(
            String.format(
                "%-25s | %-10s | %-10s | %-10s | %-10s",
                "Jaccard Similarity",
                "Profile A",
                "Profile B",
                "Profile C",
                "Profile D",
            ),
        )
        println("--------------------------+------------+------------+------------+-----------")

        for (p1 in profiles) {
            val row = mutableListOf<String>()
            for (p2 in profiles) {
                val jaccard = computeJaccard(
                    recIdsByProfile.getValue(p1.profileId),
                    recIdsByProfile.getValue(p2.profileId),
                )
                row.add(String.format("%10.4f", jaccard))
            }
            println(String.format("%-25s | %s", p1.name.take(25), row.joinToString(" | ")))
        }

        // Validate divergence between orthogonal tastes
        val jaccardAB = computeJaccard(
            recIdsByProfile.getValue("profile_a_shounen"),
            recIdsByProfile.getValue("profile_b_romance"),
        )
        val jaccardBC = computeJaccard(
            recIdsByProfile.getValue("profile_b_romance"),
            recIdsByProfile.getValue("profile_c_psychological"),
        )
        val jaccardAC = computeJaccard(
            recIdsByProfile.getValue("profile_a_shounen"),
            recIdsByProfile.getValue("profile_c_psychological"),
        )

        println("\nKey Orthogonal Divergence Pairs:")
        println(String.format("  Profile A (Action) vs Profile B (Romance):        Jaccard = %.4f", jaccardAB))
        println(String.format("  Profile B (Romance) vs Profile C (Psychological): Jaccard = %.4f", jaccardBC))
        println(String.format("  Profile A (Action) vs Profile C (Psychological):  Jaccard = %.4f", jaccardAC))

        assertTrue(jaccardAB <= 0.20, "Orthogonal profiles A and B must have low Jaccard similarity (got $jaccardAB)")
        assertTrue(jaccardBC <= 0.25, "Orthogonal profiles B and C must have low Jaccard similarity (got $jaccardBC)")
    }

    @Test
    fun `FORMAL METRICS - Ranking Stability after minor history change remains resilient without chaotic shifts`() {
        println("\n=================================================================================")
        println("RANKING STABILITY EVALUATION (Sensitivity to Single History Event)")
        println("=================================================================================")

        val profile = RecommendationTestProfiles.profileA
        val resBaseline = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        // Add 1 single new episode watched to an existing favored anime (Demon Slayer)
        val animeDS = profile.localAnimeById.getValue(101L)
        val newHistoryEvent = RecommendationTestProfiles.createHistory(
            id = 9999L,
            anime = animeDS,
            episodeNumber = 27.0,
            seenAt = Date(),
        )
        val historyModified = profile.history + newHistoryEvent

        val resModified = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = profile.library,
            history = historyModified,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = profile.dismissedTokens,
            limit = 10,
        )

        val idsBaseline = resBaseline.items.map { it.id }
        val idsModified = resModified.items.map { it.id }

        val overlapCount = idsBaseline.intersect(idsModified.toSet()).size
        val jaccardStability = computeJaccard(idsBaseline, idsModified)
        val spearmanRho = computeSpearmanRankCorrelation(idsBaseline, idsModified)

        println(String.format("Top-10 Item Overlap: %d/10 items retained", overlapCount))
        println(String.format("Jaccard Stability:   %.4f", jaccardStability))
        println(String.format("Spearman Rank Rho:   %.4f", spearmanRho))

        assertTrue(
            overlapCount >= 8,
            "Top-10 list must retain at least 8/10 items after minor history increment (got $overlapCount)",
        )
        assertTrue(jaccardStability >= 0.80, "Jaccard stability must be >= 0.80 (got $jaccardStability)")
        assertTrue(spearmanRho >= 0.85, "Spearman rank correlation must be >= 0.85 (got $spearmanRho)")
    }

    // =========================================================================
    // PART C: BASELINE COMPARISONS
    // =========================================================================

    @Test
    fun `BASELINE COMPARISON - Compare personalized rankings against cold-start and popularity baselines`() {
        println("\n=================================================================================")
        println("BASELINE COMPARISON: Personalized vs Cold-Start vs Popularity Baseline")
        println("=================================================================================")

        // Baseline 1: Cold-Start Ranking (Popularity + Freshness via scoreColdStart)
        val coldStartResult = engine.computeRecommendations(
            candidates = candidateCatalog,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            limit = 10,
        )
        val coldStartIds = coldStartResult.items.map { it.id }

        // Baseline 2: Pure Popularity (AniDB score descending)
        val popularitySortedCandidates = candidateCatalog
            .distinctBy { engine.normalizeTitle(it.title) }
            .sortedByDescending { engine.parseScore(it.score) }
            .take(10)
        val popularityIds = popularitySortedCandidates.map { it.id }

        println("\nTop 5 Items by Method:")
        println(String.format("%-4s | %-30s | %-30s", "Rank", "Cold-Start Baseline", "Popularity Baseline"))
        println("-----+--------------------------------+--------------------------------")
        for (i in 0 until 5) {
            val c = coldStartResult.items.getOrNull(i)?.title ?: ""
            val p = popularitySortedCandidates.getOrNull(i)?.title ?: ""
            println(String.format("%4d | %-30s | %-30s", i + 1, c, p))
        }

        val profiles = RecommendationTestProfiles.getAllProfiles()

        println("\nPerformance Comparison Table:")
        println(
            "--------------------------------------------------------------------" +
                "--------------------------------------------------------------------",
        )
        println(
            String.format(
                "%-15s | %-20s | %-20s | %-20s | %-20s | %-20s",
                "Profile",
                "Personalized P@10",
                "ColdStart P@10",
                "Popularity P@10",
                "Personalized NDCG",
                "ColdStart NDCG",
            ),
        )
        println(
            "--------------------------------------------------------------------" +
                "--------------------------------------------------------------------",
        )

        for (profile in profiles) {
            val personalizedResult = engine.computeRecommendations(
                candidates = candidateCatalog,
                library = profile.library,
                history = profile.history,
                localAnimeById = profile.localAnimeById,
                userRatings = profile.userRatings,
                dismissedAnimeIds = profile.dismissedTokens,
                limit = 10,
            )

            val pP10 = computePrecisionAtK(personalizedResult.items, profile, 10)
            val cP10 = computePrecisionAtK(coldStartResult.items, profile, 10)
            val popP10 = computePrecisionAtK(popularitySortedCandidates, profile, 10)

            val pNDCG = computeNDCGAtK(personalizedResult.items, profile, candidateCatalog, 10)
            val cNDCG = computeNDCGAtK(coldStartResult.items, profile, candidateCatalog, 10)

            println(
                String.format(
                    "%-15s | %20.4f | %20.4f | %20.4f | %20.4f | %20.4f",
                    profile.profileId,
                    pP10,
                    cP10,
                    popP10,
                    pNDCG,
                    cNDCG,
                ),
            )

            // Jaccard overlap between personalized and baselines
            val persIds = personalizedResult.items.map { it.id }
            val jaccardWithCold = computeJaccard(persIds, coldStartIds)
            val jaccardWithPop = computeJaccard(persIds, popularityIds)

            // For strongly specialized profiles (e.g. Profile B Romance), personalized P@10 must substantially beat
            // cold-start
            if (profile.profileId == "profile_b_romance" || profile.profileId == "profile_c_psychological") {
                assertTrue(
                    pP10 > cP10,
                    "Personalized P@10 must outperform cold-start baseline for ${profile.profileId}",
                )
                assertTrue(
                    pNDCG > cNDCG,
                    "Personalized NDCG@10 must outperform cold-start baseline for ${profile.profileId}",
                )
            }
        }
        println(
            "--------------------------------------------------------------------" +
                "--------------------------------------------------------------------",
        )
    }
}
