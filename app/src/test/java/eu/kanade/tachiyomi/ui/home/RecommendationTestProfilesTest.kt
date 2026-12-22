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

class RecommendationTestProfilesTest {

    private val engine = LocalAnimeRecommendationEngine()

    @Test
    fun `all 4 user profiles are well-formed and contain all required activity states`() {
        val profiles = RecommendationTestProfiles.getAllProfiles()
        assertEquals(4, profiles.size)

        for (profile in profiles) {
            assertNotNull(profile.profileId)
            assertNotNull(profile.name)
            assertTrue(profile.targetGenres.isNotEmpty())
            assertTrue(profile.library.isNotEmpty())
            assertTrue(profile.history.isNotEmpty())
            assertTrue(profile.localAnimeById.isNotEmpty())
            assertTrue(profile.episodes.isNotEmpty())
            assertTrue(profile.userRatings.isNotEmpty())
            assertTrue(profile.dismissedTokens.isNotEmpty())

            // Verify Completed state exists
            val hasCompleted = profile.library.any { lib ->
                (lib.totalCount > 0 && lib.seenCount >= lib.totalCount) ||
                    (lib.anime.status == SAnime.COMPLETED.toLong() && lib.seenCount >= lib.totalCount)
            }
            assertTrue(hasCompleted, "Profile ${profile.profileId} must contain completed anime")

            // Verify Currently Watching state exists
            val hasCurrentlyWatching = profile.library.any { lib ->
                lib.seenCount > 0 && lib.seenCount < lib.totalCount && lib.anime.favorite
            }
            assertTrue(hasCurrentlyWatching, "Profile ${profile.profileId} must contain currently watching anime")

            // Verify Partially Watched state exists
            val hasPartiallyWatched = profile.library.any { lib ->
                lib.seenCount > 0 && lib.seenCount < lib.totalCount && !lib.anime.favorite
            }
            assertTrue(hasPartiallyWatched, "Profile ${profile.profileId} must contain partially watched anime")

            // Verify Dropped / Negative state exists (rating <= 4.0)
            val hasNegativeRating = profile.userRatings.values.any { it <= 4.0 }
            assertTrue(hasNegativeRating, "Profile ${profile.profileId} must contain dropped/negative rating <= 4.0")

            // Verify Episode progress counters exist
            val hasEpisodeProgress = profile.episodes.any { ep ->
                ep.totalSeconds > 0 && ep.lastSecondSeen > 0 && !ep.seen
            }
            assertTrue(hasEpisodeProgress, "Profile ${profile.profileId} must contain active episode playback progress")

            // Verify Dismissal tokens include title: and ID formats
            assertTrue(
                profile.dismissedTokens.any {
                    it.startsWith("title:")
                },
                "Profile ${profile.profileId} must contain title token",
            )
            assertTrue(
                profile.dismissedTokens.any {
                    it.startsWith("anidb_")
                },
                "Profile ${profile.profileId} must contain candidate ID token",
            )
        }
    }

    @Test
    fun `Profile A (Shounen Enthusiast) correctly prioritizes Shounen and Action candidates`() {
        val profile = RecommendationTestProfiles.profileA
        val prefs = RecommendationTestProfiles.createIsolatedPreferences(profile.dismissedTokens)

        val result = engine.computeRecommendations(
            candidates = RecommendationTestProfiles.candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = prefs.dismissedAnimeIds().get(),
        )

        assertTrue(result.isPersonalized)
        assertTrue(result.items.isNotEmpty())

        // Top recommendations must be Shounen / Action
        val topIds = result.items.take(3).map { it.id }
        assertTrue(
            topIds.any { it in listOf("anidb_9001", "anidb_9002", "anidb_9003", "anidb_9004", "anidb_9022") },
            "Top recommendations should include Shounen/Action candidates, got: $topIds",
        )

        // Dismissed / excluded items must not be present
        val allResultIds = result.items.map { it.id }.toSet()
        assertFalse(allResultIds.contains("anidb_8801"), "Dismissed candidate anidb_8801 must be excluded")

        // Completed library items must be excluded
        assertFalse(allResultIds.contains("local_101"))
        assertFalse(allResultIds.contains("local_102"))
        assertFalse(result.items.any { it.title.equals("Demon Slayer: Kimetsu no Yaiba", ignoreCase = true) })
    }

    @Test
    fun `Profile B (Romance Enthusiast) correctly prioritizes Romance and Drama candidates and grants sequel bonus`() {
        val profile = RecommendationTestProfiles.profileB
        val prefs = RecommendationTestProfiles.createIsolatedPreferences(profile.dismissedTokens)

        val result = engine.computeRecommendations(
            candidates = RecommendationTestProfiles.candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = prefs.dismissedAnimeIds().get(),
        )

        assertTrue(result.isPersonalized)
        assertTrue(result.items.isNotEmpty())

        val topTitles = result.items.take(4).map { it.title }
        assertTrue(
            topTitles.any {
                it.contains("Dangers in My Heart") ||
                    it.contains("Kimi ni Todoke") ||
                    it.contains("Fruits Basket") ||
                    it.contains("Kaguya-sama")
            },
            "Top items should be Romance/Drama, got: $topTitles",
        )

        // Kaguya-sama Season 2 should get sequel bonus because Profile B completed Season 1
        val kaguya = result.items.firstOrNull { it.id == "anidb_9008" }
        assertNotNull(kaguya, "Kaguya-sama Season 2 should be recommended")
        assertEquals("Next season of an anime you completed.", kaguya?.explanation)

        // Dismissed Rent-a-Girlfriend must be excluded
        assertFalse(result.items.any { it.id == "anidb_7701" })
    }

    @Test
    fun `Profile C (Psychological Enthusiast) correctly prioritizes Mystery and Thriller candidates`() {
        val profile = RecommendationTestProfiles.profileC
        val prefs = RecommendationTestProfiles.createIsolatedPreferences(profile.dismissedTokens)

        val result = engine.computeRecommendations(
            candidates = RecommendationTestProfiles.candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = prefs.dismissedAnimeIds().get(),
        )

        assertTrue(result.isPersonalized)
        assertTrue(result.items.isNotEmpty())

        val topIds = result.items.take(4).map { it.id }
        assertTrue(
            topIds.any { it in listOf("anidb_9009", "anidb_9010", "anidb_9011", "anidb_9012") },
            "Top items should be Psychological/Mystery/Thriller, got: $topIds",
        )

        // Dismissed Future Diary must be excluded
        assertFalse(result.items.any { it.id == "anidb_6601" })
    }

    @Test
    fun `Profile D (Mixed Multi-Genre Enthusiast) balances Action, Sci-Fi, and Comedy with sequel prioritization`() {
        val profile = RecommendationTestProfiles.profileD
        val prefs = RecommendationTestProfiles.createIsolatedPreferences(profile.dismissedTokens)

        val result = engine.computeRecommendations(
            candidates = RecommendationTestProfiles.candidateCatalog,
            library = profile.library,
            history = profile.history,
            localAnimeById = profile.localAnimeById,
            userRatings = profile.userRatings,
            dismissedAnimeIds = prefs.dismissedAnimeIds().get(),
        )

        assertTrue(result.isPersonalized)
        assertTrue(result.items.isNotEmpty())

        val topIds = result.items.take(4).map { it.id }
        assertTrue(
            topIds.any { it in listOf("anidb_9013", "anidb_9014", "anidb_9015", "anidb_9016", "anidb_9024") },
            "Top items should balance Action, Sci-Fi, and Comedy, got: $topIds",
        )

        // Mob Psycho 100 II should get sequel bonus because Profile D completed Mob Psycho 100
        val mob2 = result.items.firstOrNull { it.id == "anidb_9016" }
        assertNotNull(mob2, "Mob Psycho 100 II should be recommended")
        assertEquals("Next season of an anime you completed.", mob2?.explanation)

        // Dismissed Ex-Arm must be excluded
        assertFalse(result.items.any { it.id == "anidb_5501" })
    }

    @Test
    fun `signal audit report correctly lists consumable and non-consumable signals`() {
        val audit = RecommendationTestProfiles.signalAudit
        assertTrue(audit.consumedSignals.isNotEmpty())
        assertTrue(audit.nonConsumedSignals.isNotEmpty())
        assertTrue(audit.technicalRationale.containsKey("Episode.lastSecondSeen"))
        assertTrue(audit.technicalRationale.containsKey("Temporal Decay"))
        assertTrue(audit.technicalRationale.containsKey("Dropped Status"))
    }
}
