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

package tachiyomi.domain.entries.anime.model.franchise

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.withAnilistId

class EpisodeResolutionCacheExtensionsTest {

    @Test
    fun `Caching catalog layout preserves other memo fields and verifies provider and anilist identity`() {
        val baseMemo = JsonObject(mapOf("other_key" to JsonPrimitive("preserve_me")))
        val anime = Anime.create().copy(
            id = 100L,
            memo = baseMemo,
        ).withAnilistId(12345)

        val cached = CachedCatalogLayout(
            providerId = "animekai",
            providerEntryId = "kai-12345",
            anilistId = 12345,
            layout = CatalogLayout.CONTINUOUS_PART,
            appliedCourOffset = 12,
            appliedAbsoluteOffset = null,
            timestamp = System.currentTimeMillis(),
        )

        val updatedAnime = anime.withCachedCatalogLayout(cached)

        // Preserves other memo fields
        assertEquals("preserve_me", (updatedAnime.memo["other_key"] as? JsonPrimitive)?.content)

        // Retrieval succeeds when matching provider and anilist id
        val retrieved = updatedAnime.getCachedCatalogLayout("animekai")
        assertNotNull(retrieved)
        assertEquals(CatalogLayout.CONTINUOUS_PART, retrieved?.layout)
        assertEquals(12, retrieved?.appliedCourOffset)

        // Retrieval returns null for mismatched provider
        val mismatchedProvider = updatedAnime.getCachedCatalogLayout("other_provider")
        assertNull(mismatchedProvider)

        // Retrieval returns null if anime's confirmed anilist ID changes
        val changedAnime = updatedAnime.withAnilistId(99999)
        assertNull(changedAnime.getCachedCatalogLayout("animekai"))
    }
}
