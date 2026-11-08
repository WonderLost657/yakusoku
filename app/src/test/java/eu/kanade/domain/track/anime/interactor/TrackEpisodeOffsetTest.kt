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

package eu.kanade.domain.track.anime.interactor

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.franchise.CachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.CatalogLayout

class TrackEpisodeOffsetTest {

    private val targetAnilistId = 1000

    @Test
    fun `1 Continuous Part 2 with offset 12 maps provider episode 13 to AniList episode 1`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "part-2",
            anilistId = targetAnilistId,
            layout = CatalogLayout.CONTINUOUS_PART,
            appliedCourOffset = 12,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 13.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(1.0, result)
    }

    @Test
    fun `2 Merged Season 2 with offset 24 maps provider episode 25 to AniList episode 1`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "merged-s2",
            anilistId = targetAnilistId,
            layout = CatalogLayout.MERGED_SEASON,
            appliedMergedOffset = 24,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 25.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(1.0, result)
    }

    @Test
    fun `3 Merged Season 3 with offset 36 maps provider episode 37 to AniList episode 1`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "merged-s3",
            anilistId = targetAnilistId,
            layout = CatalogLayout.MERGED_SEASON,
            appliedMergedOffset = 36,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 37.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(1.0, result)
    }

    @Test
    fun `4 Absolute root with absolute offset 37 maps provider episode 38 to AniList episode 1`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "root-entry",
            anilistId = targetAnilistId,
            layout = CatalogLayout.ABSOLUTE_ROOT,
            appliedAbsoluteOffset = 37,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 38.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(1.0, result)
    }

    @Test
    fun `5 Unknown offset produces no subtraction and preserves raw episode number`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "unknown-offset",
            anilistId = targetAnilistId,
            layout = CatalogLayout.CONTINUOUS_PART,
            appliedCourOffset = null,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 13.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(13.0, result)
    }

    @Test
    fun `6 Conflicting offset where episode number is less than or equal to offset preserves raw episode number`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "conflict",
            anilistId = targetAnilistId,
            layout = CatalogLayout.CONTINUOUS_PART,
            appliedCourOffset = 12,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 5.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(5.0, result)
    }

    @Test
    fun `7 Wrong AniList installment preserves raw episode number`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "other-anime",
            anilistId = 9999, // Mismatched installment
            layout = CatalogLayout.CONTINUOUS_PART,
            appliedCourOffset = 12,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 13.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(13.0, result)
    }

    @Test
    fun `8 Standalone anime without cached layout preserves raw episode number`() {
        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 5.0,
            cachedLayout = null,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(5.0, result)
    }

    @Test
    fun `9 Exact part layout preserves episode number with zero offset`() {
        val layout = CachedCatalogLayout(
            providerId = "provider",
            providerEntryId = "exact-part",
            anilistId = targetAnilistId,
            layout = CatalogLayout.EXACT_PART,
            appliedCourOffset = 0,
            timestamp = System.currentTimeMillis(),
        )

        val result = TrackEpisode.computeCanonicalEpisodeNumber(
            episodeNumber = 12.0,
            cachedLayout = layout,
            targetAnilistId = targetAnilistId,
        )

        assertEquals(12.0, result)
    }
}
