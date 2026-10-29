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

package eu.kanade.domain.recommendation.service

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class RecommendationPreferencesTest {

    private lateinit var preferenceStore: InMemoryPreferenceStore
    private lateinit var recommendationPreferences: RecommendationPreferences

    @BeforeEach
    fun setUp() {
        preferenceStore = InMemoryPreferenceStore()
        recommendationPreferences = RecommendationPreferences(preferenceStore)
    }

    @Test
    fun `dismissAnime stores canonical tokens including exact ID and title token`() {
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")

        val stored = recommendationPreferences.dismissedAnimeIds().get()
        assertTrue(stored.contains("anidb_1000004979"), "Must contain exact candidate ID")
        assertTrue(stored.contains("title:steelballrun"), "Must contain normalized title token")
    }

    @Test
    fun `dismissAnime without title only stores ID tokens and remains backwards compatible`() {
        recommendationPreferences.dismissAnime("1000004979")

        val stored = recommendationPreferences.dismissedAnimeIds().get()
        assertTrue(stored.contains("1000004979"))
        assertFalse(stored.any { it.startsWith("title:") })
    }

    @Test
    fun `repeated dismissals are idempotent and do not duplicate or corrupt state`() {
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")

        val stored = recommendationPreferences.dismissedAnimeIds().get()
        assertEquals(2, stored.size)
        assertTrue(stored.contains("anidb_1000004979"))
        assertTrue(stored.contains("title:steelballrun"))
    }

    @Test
    fun `restoreAnime removes all canonical tokens for the given title`() {
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")
        recommendationPreferences.dismissAnime("anidb_1000001234", "Vinland Saga")

        recommendationPreferences.restoreAnime("anidb_1000004979", "Steel Ball Run")

        val stored = recommendationPreferences.dismissedAnimeIds().get()
        assertFalse(stored.contains("anidb_1000004979"))
        assertFalse(stored.contains("title:steelballrun"))
        assertTrue(stored.contains("anidb_1000001234"))
    }

    @Test
    fun `clearDismissedAnime resets all feedback`() {
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")
        recommendationPreferences.dismissAnime("anidb_1000001234", "Vinland Saga")
        assertEquals(4, recommendationPreferences.dismissedAnimeIds().get().size)

        recommendationPreferences.clearDismissedAnime()
        assertTrue(recommendationPreferences.dismissedAnimeIds().get().isEmpty())
    }

    @Test
    fun `dismissed IDs remain effective across new RecommendationPreferences instance (simulating restart)`() {
        recommendationPreferences.dismissAnime("anidb_1000004979", "Steel Ball Run")

        // Create new instance pointing to same preference store
        val newPreferencesInstance = RecommendationPreferences(preferenceStore)
        val loaded = newPreferencesInstance.dismissedAnimeIds().get()

        assertTrue(loaded.contains("anidb_1000004979"))
        assertTrue(loaded.contains("title:steelballrun"))
    }

    @Test
    fun `handles unusual ID formats safely`() {
        recommendationPreferences.dismissAnime("  /anime/1000004979  ", "Show #1!")

        val stored = recommendationPreferences.dismissedAnimeIds().get()
        assertTrue(stored.contains("/anime/1000004979"))
        assertTrue(stored.contains("title:show1"))
    }
}
