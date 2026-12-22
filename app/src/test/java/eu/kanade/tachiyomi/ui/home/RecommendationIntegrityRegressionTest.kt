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

import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.items.episode.model.Episode

/**
 * Direct Kotlin unit regression tests verifying Milestone 31D.25R recommendation integrity:
 * 1. Distinct synthetic preferences (Profile A vs Profile B).
 * 2. Dynamic preference reversal and hard candidate exclusion.
 * 3. Episode feedback contribution and strict candidate exclusion isolation (Milestone 31D.24).
 * 4. Cold-start ranking without artificial taste hallucination.
 * 5. Account switching isolation in feedback storage and recommendation profiles.
 * 6. Score boundedness [0.0, 1.0] and ranking determinism.
 */
class RecommendationIntegrityRegressionTest {

    private val engine = LocalAnimeRecommendationEngine()

    private fun testAnime(id: Int, title: String, genres: List<String>) =
        Anime.create().copy(id = id.toLong(), source = 17, url = "/anime/$id", genre = genres).withAnilistId(id)

    private fun candidate(
        id: String,
        title: String,
        genres: List<String>,
        score: String = "85%",
        year: String = "2024",
        status: String = "Completed",
        format: String = "TV",
        anilistId: Int? = null,
    ) = HomeMediaItem(
        id = id,
        title = title,
        coverUrl = null,
        bannerUrl = null,
        description = "Description for $title",
        score = score,
        format = format,
        year = year,
        status = status,
        genres = genres,
        anilistId = anilistId,
    )

    // =========================================================================
    // 1. Distinct Synthetic Preferences (Action vs Sports)
    // =========================================================================

    @Test
    fun `distinct synthetic preferences produce contrasting recommendations with low overlap`() {
        val candidates = listOf(
            candidate("action_1", "Solo Leveling", listOf("Action", "Fantasy"), anilistId = 151807),
            candidate("action_2", "Chainsaw Man", listOf("Action", "Supernatural"), anilistId = 127230),
            candidate("sports_1", "Blue Lock", listOf("Sports", "Drama"), anilistId = 137822),
            candidate("sports_2", "Haikyuu!!", listOf("Sports", "Comedy"), anilistId = 20464),
            candidate("romance_1", "The Dangers in My Heart", listOf("Romance", "Comedy"), anilistId = 153152),
        )

        // Action User feedback
        val actionFeedback = listOf(
            FeedbackRecord(
                "anime|anilist:101",
                FeedbackTarget.anime(testAnime(101, "Demon Slayer", listOf("Action", "Fantasy")))!!,
                Reaction.LIKE,
                1L,
                "devA",
            ),
            FeedbackRecord(
                "anime|anilist:102",
                FeedbackTarget.anime(testAnime(102, "Jujutsu Kaisen", listOf("Action", "Supernatural")))!!,
                Reaction.LIKE,
                2L,
                "devA",
            ),
        )

        // Sports User feedback
        val sportsFeedback = listOf(
            FeedbackRecord(
                "anime|anilist:201",
                FeedbackTarget.anime(testAnime(201, "Slam Dunk", listOf("Sports", "School")))!!,
                Reaction.LIKE,
                1L,
                "devB",
            ),
            FeedbackRecord(
                "anime|anilist:202",
                FeedbackTarget.anime(testAnime(202, "Kuroko", listOf("Sports", "Comedy")))!!,
                Reaction.LIKE,
                2L,
                "devB",
            ),
        )

        val actionRecs = engine.computeRecommendations(
            candidates,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = actionFeedback,
        )
        val sportsRecs = engine.computeRecommendations(
            candidates,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = sportsFeedback,
        )

        assertTrue(actionRecs.isPersonalized)
        assertTrue(sportsRecs.isPersonalized)

        val topActionIds = actionRecs.items.take(2).map { it.id }.toSet()
        val topSportsIds = sportsRecs.items.take(2).map { it.id }.toSet()

        assertTrue(topActionIds.contains("action_1") || topActionIds.contains("action_2"))
        assertTrue(topSportsIds.contains("sports_1") || topSportsIds.contains("sports_2"))

        // Zero overlap between top picks
        val overlap = topActionIds.intersect(topSportsIds)
        assertEquals(0, overlap.size, "Top picks for contrasting profiles must not collide")
    }

    // =========================================================================
    // 2. Preference Reversal & Candidate Exclusion
    // =========================================================================

    @Test
    fun `preference reversal dynamically excludes disliked candidate and restores on neutral`() {
        val testItem = candidate("item_100", "Chainsaw Man", listOf("Action", "Fantasy"), anilistId = 127230)
        val otherItem = candidate("item_200", "Frieren", listOf("Adventure", "Fantasy"), anilistId = 154587)
        val pool = listOf(testItem, otherItem)

        val target = FeedbackTarget.anime(testAnime(127230, "Chainsaw Man", listOf("Action", "Fantasy")))!!

        // Step 1: LIKED state
        val likedRecord = FeedbackRecord(target.key, target, Reaction.LIKE, 1L, "device-1")
        val likedResult = engine.computeRecommendations(
            pool,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = listOf(likedRecord),
        )
        assertTrue(likedResult.items.any { it.id == "item_100" }, "Liked item must be eligible")

        // Step 2: REVERSAL to DISLIKE
        val dislikedRecord = FeedbackRecord(target.key, target, Reaction.DISLIKE, 2L, "device-1")
        val dislikedResult = engine.computeRecommendations(
            pool,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = listOf(dislikedRecord),
        )
        assertFalse(dislikedResult.items.any { it.id == "item_100" }, "Disliked item must be strictly excluded")
        assertTrue(dislikedResult.items.any { it.id == "item_200" }, "Other item remains recommended")

        // Step 3: REVERSAL to NEUTRAL tombstone
        val neutralRecord = FeedbackRecord(target.key, target, Reaction.NEUTRAL, 3L, "device-1")
        val neutralResult = engine.computeRecommendations(
            pool,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = listOf(neutralRecord),
        )
        assertTrue(
            neutralResult.items.any {
                it.id == "item_100"
            },
            "Neutralized item must be restored to eligible pool",
        )
    }

    // =========================================================================
    // 3. Episode Feedback Contribution & Strict Candidate Isolation (31D.24)
    // =========================================================================

    @Test
    fun `episode dislike caps negative genre weight and does not exclude parent anime candidate`() {
        val parentAnime = testAnime(154274, "Frieren: Beyond Journey's End", listOf("Adventure", "Fantasy"))
        val candidateItem =
            candidate(
                "anidb_frieren",
                "Frieren: Beyond Journey's End",
                listOf("Adventure", "Fantasy"),
                anilistId = 154274,
            )
        val otherCandidate = candidate("anidb_other", "DanMachi", listOf("Action", "Fantasy"), anilistId = 20920)
        val pool = listOf(candidateItem, otherCandidate)

        // Generate 10 episode dislikes for Frieren
        val episodeDislikes = (1..10).map { epNum ->
            val ep = Episode.create().copy(animeId = 154274L, url = "/episode/$epNum")
            val target = FeedbackTarget.episode(parentAnime, ep)!!
            FeedbackRecord(target.key, target, Reaction.DISLIKE, epNum.toLong(), "device-1")
        }

        val profile = engine.buildTasteProfile(emptyList(), emptyList(), emptyMap(), feedback = episodeDislikes)

        // 1. Negative genre weight is capped at 1.0 (0.20 * count capped at 1.0)
        val fantasyNeg = profile.negativeGenreWeights["fantasy"] ?: 0.0
        assertEquals(1.0, fantasyNeg, 0.001, "Episode negative feedback must cap at 1.0 per anime series")

        // 2. Candidate Frieren MUST NOT be in dislikedKeys
        assertFalse(
            profile.dislikedKeys.contains("anilist:154274"),
            "Episode dislikes must not register parent animeKey in dislikedKeys",
        )

        // 3. Candidate Frieren remains eligible and recommended
        val recResult = engine.computeRecommendations(
            pool,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = episodeDislikes,
        )
        assertTrue(
            recResult.items.any {
                it.id == "anidb_frieren"
            },
            "Parent anime must not be excluded when episodes are disliked",
        )
    }

    @Test
    fun `episode likes contribute up to 1 point 5 positive weight without granting dismissal immunity`() {
        val parentAnime = testAnime(154274, "Frieren", listOf("Fantasy"))
        val episodeLikes = (1..10).map { epNum ->
            val ep = Episode.create().copy(animeId = 154274L, url = "/episode/$epNum")
            val target = FeedbackTarget.episode(parentAnime, ep)!!
            FeedbackRecord(target.key, target, Reaction.LIKE, epNum.toLong(), "device-1")
        }

        val profile = engine.buildTasteProfile(emptyList(), emptyList(), emptyMap(), feedback = episodeLikes)
        val fantasyPos = profile.positiveGenreWeights["fantasy"] ?: 0.0
        assertEquals(1.5, fantasyPos, 0.001, "Episode positive feedback must cap at 1.5 per series")

        // Dismissal token test: Candidate has episode likes, but dismissed by user
        val candidateItem = candidate("frieren_1", "Frieren", listOf("Fantasy"), anilistId = 154274)
        val result = engine.computeRecommendations(
            candidates = listOf(candidateItem),
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            dismissedAnimeIds = setOf("frieren_1"),
            feedback = episodeLikes, // Only episode likes, NO anime-level LIKE
        )

        // Episode likes do NOT grant immunity against dismissal tokens (only anime LIKE grants immunity)
        assertFalse(result.items.any { it.id == "frieren_1" }, "Episode likes alone must not bypass explicit dismissal")
    }

    // =========================================================================
    // 4. Cold-Start Ranking Integrity
    // =========================================================================

    @Test
    fun `cold start produces unpersonalized ranking strictly from score and freshness`() {
        val pool = listOf(
            candidate("c1", "Classic 90s", listOf("Action"), score = "95%", year = "1998", status = "Completed"),
            candidate("c2", "Modern Hit", listOf("Action"), score = "88%", year = "2025", status = "Airing"),
            candidate("c3", "Low Scorer", listOf("Action"), score = "50%", year = "2024", status = "Completed"),
        )

        val result = engine.computeRecommendations(
            candidates = pool,
            library = emptyList(),
            history = emptyList(),
            localAnimeById = emptyMap(),
            feedback = emptyList(),
        )

        assertFalse(result.isPersonalized, "Cold start must have isPersonalized = false")
        assertEquals(3, result.items.size)

        // scoreColdStart = 0.60 * normalizedScore + 0.40 * freshness
        // c2 (Modern Hit): score 0.88 * 0.60 (0.528) + 1.0 (airing/2025) * 0.40 (0.40) = 0.928
        // c1 (Classic 90s): score 0.95 * 0.60 (0.570) + 0.40 * 0.40 (0.160) = 0.730
        // c3 (Low Scorer): score 0.50 * 0.60 (0.300) + 0.85 * 0.40 (0.340) = 0.640
        assertEquals("c2", result.items[0].id)
        assertEquals("c1", result.items[1].id)
        assertEquals("c3", result.items[2].id)

        // Explanations must be grounded
        assertTrue(
            result.explanations["c1"]?.contains("Top-rated") == true ||
                result.explanations["c1"]?.contains("Popular") == true,
        )
    }

    // =========================================================================
    // 5. Account Switching Isolation
    // =========================================================================

    @Test
    fun `account switching swaps feedback state completely without cross-account leakage`() {
        val store = InMemoryPreferenceStore()
        val repo = FeedbackRepository(store, now = { 100L })
        val userA = "00000000-0000-0000-0000-00000000000a"
        val userB = "00000000-0000-0000-0000-00000000000b"

        val targetA = FeedbackTarget.anime(testAnime(101, "Anime A", listOf("Action")))!!
        val targetB = FeedbackTarget.anime(testAnime(201, "Anime B", listOf("Sports")))!!

        // Log in User A and add like
        repo.selectAccount(userA)
        repo.toggle(targetA, Reaction.LIKE)
        assertEquals(Reaction.LIKE, repo.state.value.document.records[targetA.key]?.reaction)

        // Switch to User B (initially empty)
        repo.selectAccount(userB)
        assertTrue(repo.state.value.document.records.isEmpty(), "User B must have empty document initially")

        // Add like for User B
        repo.toggle(targetB, Reaction.LIKE)
        assertEquals(Reaction.LIKE, repo.state.value.document.records[targetB.key]?.reaction)
        assertFalse(repo.state.value.document.records.containsKey(targetA.key), "User B must not see User A records")

        // Switch back to User A
        repo.selectAccount(userA)
        assertEquals(Reaction.LIKE, repo.state.value.document.records[targetA.key]?.reaction)
        assertFalse(repo.state.value.document.records.containsKey(targetB.key), "User A must not see User B records")
    }

    // =========================================================================
    // 6. Score Boundedness, Determinism & Franchise Diversity
    // =========================================================================

    @Test
    fun `scores remain strictly bounded in 0 to 1 and deterministic across repeated executions`() {
        val candidates = (1..20).map { i ->
            candidate(
                id = "anidb_$i",
                title = if (i % 2 == 0) "Naruto Episode Part $i" else "Standalone Show $i",
                genres = listOf("Action", "Fantasy", "Comedy"),
                score = "${(50 + i * 2)}%",
                year = "${2010 + (i % 15)}",
            )
        }

        val feedback = listOf(
            FeedbackRecord(
                "anime|anilist:1",
                FeedbackTarget.anime(testAnime(1, "A", listOf("Action", "Fantasy")))!!,
                Reaction.LIKE,
                1L,
                "d1",
            ),
            FeedbackRecord(
                "anime|anilist:2",
                FeedbackTarget.anime(testAnime(2, "B", listOf("Comedy")))!!,
                Reaction.DISLIKE,
                2L,
                "d1",
            ),
        )

        // Run 10 times to verify determinism
        val run1 = engine.computeRecommendations(
            candidates,
            emptyList(),
            emptyList(),
            emptyMap(),
            feedback = feedback,
            limit = 10,
        )
        for (iter in 2..10) {
            val runN = engine.computeRecommendations(
                candidates,
                emptyList(),
                emptyList(),
                emptyMap(),
                feedback = feedback,
                limit = 10,
            )
            assertEquals(
                run1.items.map {
                    it.id
                },
                runN.items.map { it.id },
                "Execution $iter must be byte-identical to execution 1",
            )
        }

        // Verify score boundedness for all scored candidates
        val profile = engine.buildTasteProfile(emptyList(), emptyList(), emptyMap(), feedback = feedback)
        for (item in candidates) {
            val scored = engine.scoreCandidate(item, profile, 0.85)
            assertTrue(scored.totalScore in 0.0..1.0, "Score ${scored.totalScore} must be within [0.0, 1.0]")
            assertFalse(scored.totalScore.isNaN(), "Score must not be NaN")
            assertFalse(scored.totalScore.isInfinite(), "Score must not be Infinite")
        }

        // Verify franchise diversity (maxPerFranchise = 1)
        val roots = run1.items.map { engine.extractFranchiseRoot(it.title) }
        assertEquals(roots.distinct().size, roots.size, "All recommended items must belong to distinct franchise roots")
    }
}
