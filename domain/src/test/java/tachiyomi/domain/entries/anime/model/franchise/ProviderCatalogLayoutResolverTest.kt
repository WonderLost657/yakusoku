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

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ProviderCatalogLayoutResolverTest {

    private fun epList(start: Int, end: Int): List<ProviderEpisode> {
        return (start..end).map { i ->
            ProviderEpisode(
                episodeId = "ep-$i",
                episodeNumber = i.toDouble(),
                name = "Episode $i",
            )
        }
    }

    private fun node(id: Int, title: String, episodes: Int?) = FranchiseNode(
        anilistId = id,
        title = title,
        englishTitle = title.replace("Slime", "That Time I Got Reincarnated as a Slime"),
        episodes = episodes,
    )

    private fun graph(canon: List<FranchiseNode>, integrity: GraphIntegrity = GraphIntegrity.VALID) = FranchiseGraph(
        franchiseId = "franchise-test",
        rootAnilistId = canon.firstOrNull()?.anilistId,
        primaryAnilistId = canon.firstOrNull()?.anilistId ?: 1,
        canonSeasons = canon,
        relatedMedia = emptyList(),
        integrity = integrity,
        lastUpdatedEpoch = System.currentTimeMillis(),
    )

    @Test
    fun `EXACT_PART layout maps local episode numbers directly with zero offset`() {
        val s2 = node(102, "Attack on Titan Season 2", episodes = 12)
        val g = graph(listOf(s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val catalogEntry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "aot-s2",
            title = "Attack on Titan Season 2",
            seasonNumber = 2,
            totalEpisodes = 12,
        )
        val episodes = epList(1, 12)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(102, g, offsets, catalogEntry, episodes)

        assertEquals(CatalogLayout.EXACT_PART, layout.layout)
        assertEquals(0, layout.appliedCourOffset)
        assertEquals(0, layout.appliedMergedSeasonOffset)
        assertTrue(layout.isOffsetVerified)
        assertEquals(LayoutConfidence.HIGH_CONFIDENCE, layout.confidence)
    }

    @Test
    fun `CONTINUOUS_PART layout applies verified cour offset`() {
        val s2p1 = node(201, "Slime Season 2 Part 1", episodes = 12)
        val s2p2 = node(202, "Slime Season 2 Part 2", episodes = 12)
        val g = graph(listOf(s2p1, s2p2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        // Provider groups entire season 2 under one entry 1..24
        val catalogEntry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "slime-s2",
            title = "That Time I Got Reincarnated as a Slime Season 2",
            seasonNumber = 2,
            totalEpisodes = 24,
        )
        val episodes = epList(1, 24)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(202, g, offsets, catalogEntry, episodes)

        assertEquals(CatalogLayout.CONTINUOUS_PART, layout.layout)
        assertEquals(12, layout.appliedCourOffset)
        assertTrue(layout.isOffsetVerified)
        assertEquals(LayoutConfidence.HIGH_CONFIDENCE, layout.confidence)
    }

    @Test
    fun `MERGED_SEASON layout applies verified preceding season offset`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val s2 = node(102, "Show Season 2", episodes = 12)
        val g = graph(listOf(s1, s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val catalogEntry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-s1-s2",
            title = "Show Seasons 1-2 Complete",
            totalEpisodes = 24,
            matchedAnilistIds = listOf(101, 102),
        )
        val episodes = epList(1, 24)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(102, g, offsets, catalogEntry, episodes)

        assertEquals(CatalogLayout.MERGED_SEASON, layout.layout)
        assertEquals(12, layout.appliedMergedSeasonOffset)
        assertTrue(layout.isOffsetVerified)
        assertEquals(LayoutConfidence.HIGH_CONFIDENCE, layout.confidence)
    }

    @Test
    fun `ABSOLUTE_ROOT layout applies verified absolute franchise offset`() {
        val s1 = node(101, "Show Season 1", episodes = 25)
        val s2 = node(102, "Show Season 2", episodes = 12)
        val s3 = node(103, "Show Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val catalogEntry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-franchise-root",
            title = "Show (Complete Series)",
            isFranchiseRoot = true,
            totalEpisodes = 49,
        )
        val episodes = epList(1, 49)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(103, g, offsets, catalogEntry, episodes)

        assertEquals(CatalogLayout.ABSOLUTE_ROOT, layout.layout)
        assertEquals(37, layout.appliedAbsoluteOffset)
        assertTrue(layout.isOffsetVerified)
        assertEquals(LayoutConfidence.HIGH_CONFIDENCE, layout.confidence)
    }

    @Test
    fun `Unknown Metadata prevents guessed absolute offset for Season 3`() {
        val s1 = node(101, "Show Season 1", episodes = 25)
        val s2 = node(102, "Show Season 2", episodes = null) // Unknown count!
        val s3 = node(103, "Show Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val catalogEntry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-franchise-root",
            title = "Show Complete",
            isFranchiseRoot = true,
            totalEpisodes = 50,
        )
        val episodes = epList(1, 50)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(103, g, offsets, catalogEntry, episodes)

        // Absolute offset for S3 cannot be guessed!
        assertEquals(LayoutConfidence.UNRESOLVED, layout.confidence)
        assertFalse(layout.isOffsetVerified)
        assertTrue(layout.missingEvidence.any { it.contains("unverified") })
    }

    @Test
    fun `Ambiguous Catalog with raw 1-24 episodes without title indicators returns AMBIGUOUS`() {
        val s1 = node(101, "Generic Title", episodes = 12)
        val s2 = node(102, "Generic Title Season 2", episodes = 12)
        val g = graph(listOf(s1, s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        // Provider entry with generic name and episodes 1..24, no season/part designator
        val catalogEntry = ProviderCatalogEntry(
            providerId = "generic_provider",
            entryId = "gen-123",
            title = "Generic Title",
            totalEpisodes = 24,
        )
        val episodes = epList(1, 24)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(102, g, offsets, catalogEntry, episodes)

        assertEquals(LayoutConfidence.AMBIGUOUS, layout.confidence)
        assertNull(layout.layout)
        assertFalse(layout.isOffsetVerified)
        assertTrue(layout.conflictingInterpretations.isNotEmpty())
    }

    @Test
    fun `Contradictory Evidence preserves provider identity over weak heuristics`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val s2 = node(102, "Show Season 2", episodes = 12)
        val g = graph(listOf(s1, s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        // Catalog entry explicitly matched to S1, despite having a confusing title
        val catalogEntry = ProviderCatalogEntry(
            providerId = "provider_a",
            entryId = "entry-s1",
            title = "Show (Complete)",
            matchedAnilistIds = listOf(101), // Explicit mapping to S1 only!
            totalEpisodes = 12,
        )
        val episodes = epList(1, 12)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(101, g, offsets, catalogEntry, episodes)

        // Matched identity takes priority over "Complete" title keyword
        assertTrue(layout.supportingEvidence.any { it.contains("explicitly matched") })
        assertEquals(LayoutConfidence.HIGH_CONFIDENCE, layout.confidence)
    }

    @Test
    fun `Cross-season protection prevents Season 2 provider entry matching Season 1 as EXACT_PART`() {
        val s1 = node(101, "Steins;Gate", episodes = 24)
        val s2 = node(102, "Steins;Gate 0", episodes = 23)
        val g = graph(listOf(s1, s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        // Provider entry explicitly titled "Steins;Gate Season 2" with 23 episodes
        val catalogEntry = ProviderCatalogEntry(
            providerId = "provider_a",
            entryId = "sg-s2",
            title = "Steins;Gate Season 2",
            seasonNumber = 2,
            totalEpisodes = 23,
        )
        val episodes = epList(1, 23)

        // Requesting layout for Season 1 (ID 101) against this Season 2 catalog entry
        val layout = ProviderCatalogLayoutResolver.resolveLayout(101, g, offsets, catalogEntry, episodes)

        // Must NOT match as EXACT_PART
        assertFalse(layout.layout == CatalogLayout.EXACT_PART)
        assertEquals(LayoutConfidence.AMBIGUOUS, layout.confidence)
    }

    @Test
    fun `Part 2 with unknown cour offset returns UNRESOLVED continuous part layout`() {
        val p1 = node(101, "Show Season 2 Part 1", episodes = null)
        val p2 = node(102, "Show Season 2 Part 2", episodes = 12)
        val g = graph(listOf(p1, p2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val catalogEntry = ProviderCatalogEntry(
            providerId = "provider_a",
            entryId = "show-s2",
            title = "Show Season 2",
            seasonNumber = 2,
            totalEpisodes = 24,
        )
        val episodes = epList(1, 24)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(102, g, offsets, catalogEntry, episodes)

        assertEquals(LayoutConfidence.UNRESOLVED, layout.confidence)
        assertFalse(layout.isOffsetVerified)
        assertNull(layout.appliedCourOffset)
    }

    @Test
    fun `Blank catalog entry ID returns UNRESOLVED layout`() {
        val s1 = node(101, "Show", episodes = 12)
        val g = graph(listOf(s1))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val catalogEntry = ProviderCatalogEntry(
            providerId = "provider_a",
            entryId = "",
            title = "Show",
            totalEpisodes = 12,
        )
        val episodes = epList(1, 12)

        val layout = ProviderCatalogLayoutResolver.resolveLayout(101, g, offsets, catalogEntry, episodes)

        assertEquals(LayoutConfidence.UNRESOLVED, layout.confidence)
        assertFalse(layout.isOffsetVerified)
    }
}
