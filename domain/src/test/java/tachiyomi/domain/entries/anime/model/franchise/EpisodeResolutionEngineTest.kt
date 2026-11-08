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
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EpisodeResolutionEngineTest {

    private fun epList(numbers: List<Double>): List<ProviderEpisode> {
        return numbers.map { num ->
            ProviderEpisode(
                episodeId = "ep-$num",
                episodeNumber = num,
                name = "Episode $num",
                isSpecial = num < 0.0,
            )
        }
    }

    private fun consecutiveEps(start: Int, end: Int): List<ProviderEpisode> {
        return (start..end).map { i ->
            ProviderEpisode(
                episodeId = "ep-$i",
                episodeNumber = i.toDouble(),
                name = "Episode $i",
                isSpecial = false,
            )
        }
    }

    private fun node(id: Int, title: String, episodes: Int?) = FranchiseNode(
        anilistId = id,
        title = title,
        episodes = episodes,
    )

    private fun graph(canon: List<FranchiseNode>, related: List<FranchiseNode> = emptyList()) = FranchiseGraph(
        franchiseId = "engine-franchise",
        rootAnilistId = canon.firstOrNull()?.anilistId,
        primaryAnilistId = canon.firstOrNull()?.anilistId ?: 1,
        canonSeasons = canon,
        relatedMedia = related,
        integrity = GraphIntegrity.VALID,
        lastUpdatedEpoch = System.currentTimeMillis(),
    )

    @Test
    fun `1 Exact local episode mapping`() {
        val s1 = node(101, "Frieren: Beyond Journey's End", episodes = 28)
        val g = graph(listOf(s1))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "frieren",
            title = "Frieren: Beyond Journey's End",
            totalEpisodes = 28,
        )
        val episodes = consecutiveEps(1, 28)

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 101,
            targetAnilistEpisodeNumber = 5.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        assertEquals(5.0, result.resolvedProviderEpisodeNumber)
        assertEquals("ep-5", result.resolvedProviderEpisodeId)
        assertEquals(CatalogLayout.EXACT_PART, result.detectedLayout)
        assertEquals(0, result.appliedCourOffset)
    }

    @Test
    fun `2 Verified cour offset mapping`() {
        val s2p1 = node(201, "Slime Season 2 Part 1", episodes = 12)
        val s2p2 = node(202, "Slime Season 2 Part 2", episodes = 12)
        val g = graph(listOf(s2p1, s2p2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "slime-s2",
            title = "That Time I Got Reincarnated as a Slime Season 2",
            seasonNumber = 2,
            totalEpisodes = 24,
        )
        val episodes = consecutiveEps(1, 24)

        // Request Season 2 Part 2 Episode 3 -> should resolve to Provider Episode 15 (3 + 12)
        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 202,
            targetAnilistEpisodeNumber = 3.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        assertEquals(15.0, result.resolvedProviderEpisodeNumber)
        assertEquals("ep-15", result.resolvedProviderEpisodeId)
        assertEquals(CatalogLayout.CONTINUOUS_PART, result.detectedLayout)
        assertEquals(12, result.appliedCourOffset)
    }

    @Test
    fun `3 Verified merged-season offset mapping`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val s2 = node(102, "Show Season 2", episodes = 12)
        val g = graph(listOf(s1, s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-s1-s2",
            title = "Show Seasons 1-2",
            matchedAnilistIds = listOf(101, 102),
            totalEpisodes = 24,
        )
        val episodes = consecutiveEps(1, 24)

        // Request Season 2 Episode 1 -> should resolve to Provider Episode 13 (1 + 12)
        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 102,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        assertEquals(13.0, result.resolvedProviderEpisodeNumber)
        assertEquals("ep-13", result.resolvedProviderEpisodeId)
        assertEquals(CatalogLayout.MERGED_SEASON, result.detectedLayout)
    }

    @Test
    fun `4 Verified absolute-root mapping`() {
        val s1 = node(101, "Show Season 1", episodes = 25)
        val s2 = node(102, "Show Season 2", episodes = 12)
        val s3 = node(103, "Show Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-root",
            title = "Show (Complete)",
            isFranchiseRoot = true,
            totalEpisodes = 49,
        )
        val episodes = consecutiveEps(1, 49)

        // Request Season 3 Episode 1 -> Absolute offset is 25 + 12 = 37. Provider ep = 1 + 37 = 38
        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 103,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        assertEquals(38.0, result.resolvedProviderEpisodeNumber)
        assertEquals("ep-38", result.resolvedProviderEpisodeId)
        assertEquals(CatalogLayout.ABSOLUTE_ROOT, result.detectedLayout)
        assertEquals(37, result.appliedAbsoluteOffset)
    }

    @Test
    fun `5 Unknown offset produces unresolved mapping`() {
        val s1 = node(101, "Show Season 1", episodes = 25)
        val s2 = node(102, "Show Season 2", episodes = null) // Unknown count!
        val s3 = node(103, "Show Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-root",
            title = "Show (Complete)",
            isFranchiseRoot = true,
            totalEpisodes = 50,
        )
        val episodes = consecutiveEps(1, 50)

        // S3 absolute offset is unverified
        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 103,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.UNRESOLVED_UNKNOWN_OFFSET, result.status)
        assertNull(result.resolvedProviderEpisodeId)
        assertNull(result.resolvedProviderEpisodeNumber)
        assertEquals(LayoutConfidence.UNRESOLVED, result.confidence)
    }

    @Test
    fun `6 Missing provider episode produces unresolved mapping`() {
        val s2p1 = node(201, "Slime Season 2 Part 1", episodes = 12)
        val s2p2 = node(202, "Slime Season 2 Part 2", episodes = 12)
        val g = graph(listOf(s2p1, s2p2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "slime-s2",
            title = "That Time I Got Reincarnated as a Slime Season 2",
            seasonNumber = 2,
            totalEpisodes = 24,
        )
        // Provider only has episodes 1..12 uploaded so far; ep 15 is missing!
        val episodes = consecutiveEps(1, 12)

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 202,
            targetAnilistEpisodeNumber = 3.0, // Expected provider ep = 15
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.UNRESOLVED_MISSING_EPISODE, result.status)
        assertEquals(15.0, result.resolvedProviderEpisodeNumber)
        assertNull(result.resolvedProviderEpisodeId)
        assertFalse(result.diagnosticExplanation.contains("ep-12")) // Must never guess nearest!
    }

    @Test
    fun `7 Ambiguous layout produces ambiguous mapping`() {
        val s1 = node(101, "Generic Title", episodes = 12)
        val s2 = node(102, "Generic Title Season 2", episodes = 12)
        val g = graph(listOf(s1, s2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        // Catalog entry with episodes 1..24 and generic title
        val entry = ProviderCatalogEntry(
            providerId = "generic",
            entryId = "gen-1",
            title = "Generic Title",
            totalEpisodes = 24,
        )
        val episodes = consecutiveEps(1, 24)

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 102,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.AMBIGUOUS, result.status)
        assertEquals(LayoutConfidence.AMBIGUOUS, result.confidence)
        assertNull(result.resolvedProviderEpisodeId)
        assertNull(result.resolvedProviderEpisodeNumber)
    }

    @Test
    fun `8 Exact provider identity takes priority over weak numbering evidence`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val g = graph(listOf(s1))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "provider_x",
            entryId = "entry-x",
            title = "Show Complete",
            totalEpisodes = 12,
        )
        val episodes = listOf(
            ProviderEpisode(episodeId = "ep-special-id-99", episodeNumber = 100.0, name = "Special Ep", kitsuId = "kitsu-ep-999")
        )

        // Explicit identity mapping pointing target to this episode
        val mappings = mapOf("101:1.0" to "ep-special-id-99")

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 101,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
            existingMappings = mappings,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        assertEquals("ep-special-id-99", result.resolvedProviderEpisodeId)
        assertTrue(result.matchedByIdentity)
    }

    @Test
    fun `9 Fractional episodes are accurately matched without integer shift`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val g = graph(listOf(s1))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-s1",
            title = "Show Season 1",
            seasonNumber = 1,
            totalEpisodes = 13,
        )
        val episodes = epList(listOf(1.0, 2.0, 3.0, 3.5, 4.0))

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 101,
            targetAnilistEpisodeNumber = 3.5,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        assertEquals(3.5, result.resolvedProviderEpisodeNumber)
        assertEquals("ep-3.5", result.resolvedProviderEpisodeId)
    }

    @Test
    fun `10 Specials and OVAs do not corrupt normal episode numbering`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val g = graph(listOf(s1))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-s1",
            title = "Show Season 1",
            seasonNumber = 1,
            totalEpisodes = 13,
        )
        // Catalog includes a Special Ep with number 1.0 but isSpecial = true, and a regular Ep 1.0
        val episodes = listOf(
            ProviderEpisode(episodeId = "sp-1", episodeNumber = 1.0, name = "Special Episode 1", isSpecial = true),
            ProviderEpisode(episodeId = "ep-1", episodeNumber = 1.0, name = "Episode 1", isSpecial = false),
            ProviderEpisode(episodeId = "ep-2", episodeNumber = 2.0, name = "Episode 2", isSpecial = false),
        )

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 101,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.RESOLVED, result.status)
        // Must resolve to the regular episode ep-1, NOT the special sp-1!
        assertEquals("ep-1", result.resolvedProviderEpisodeId)
        assertEquals(1.0, result.resolvedProviderEpisodeNumber)
    }

    @Test
    fun `11 Provider catalog entries with missing intermediate episodes are handled safely`() {
        val s1 = node(101, "Show Season 1", episodes = 12)
        val g = graph(listOf(s1))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        val entry = ProviderCatalogEntry(
            providerId = "animekai",
            entryId = "show-s1",
            title = "Show Season 1",
            seasonNumber = 1,
            totalEpisodes = 12,
        )
        // Catalog has episodes 1, 2, 4 (episode 3 is missing from provider)
        val episodes = epList(listOf(1.0, 2.0, 4.0))

        val result = EpisodeResolutionEngine.resolve(
            targetAnilistId = 101,
            targetAnilistEpisodeNumber = 3.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entry,
            providerEpisodes = episodes,
        )

        assertEquals(ResolutionStatus.UNRESOLVED_MISSING_EPISODE, result.status)
        assertEquals(3.0, result.resolvedProviderEpisodeNumber)
        assertNull(result.resolvedProviderEpisodeId)
    }

    @Test
    fun `12 Different providers can resolve the same AniList episode differently`() {
        val s2p1 = node(201, "Show Season 2 Part 1", episodes = 12)
        val s2p2 = node(202, "Show Season 2 Part 2", episodes = 12)
        val g = graph(listOf(s2p1, s2p2))
        val offsets = FranchiseOffsetCalculator.calculateOffsets(g)

        // Provider A lists Part 2 as an independent entry with 1-based episodes 1..12 (EXACT_PART)
        val entryA = ProviderCatalogEntry(
            providerId = "provider_a",
            entryId = "show-s2p2",
            title = "Show Season 2 Part 2",
            seasonNumber = 2,
            partNumber = 2,
            totalEpisodes = 12,
        )
        val episodesA = consecutiveEps(1, 12)

        // Provider B lists Season 2 as one combined continuous entry 1..24 (CONTINUOUS_PART)
        val entryB = ProviderCatalogEntry(
            providerId = "provider_b",
            entryId = "show-s2",
            title = "Show Season 2",
            seasonNumber = 2,
            totalEpisodes = 24,
        )
        val episodesB = consecutiveEps(1, 24)

        val resA = EpisodeResolutionEngine.resolve(
            targetAnilistId = 202,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entryA,
            providerEpisodes = episodesA,
        )

        val resB = EpisodeResolutionEngine.resolve(
            targetAnilistId = 202,
            targetAnilistEpisodeNumber = 1.0,
            franchiseGraph = g,
            offsetTable = offsets,
            catalogEntry = entryB,
            providerEpisodes = episodesB,
        )

        // Provider A resolves to Episode 1
        assertEquals(ResolutionStatus.RESOLVED, resA.status)
        assertEquals(1.0, resA.resolvedProviderEpisodeNumber)
        assertEquals(CatalogLayout.EXACT_PART, resA.detectedLayout)

        // Provider B resolves to Episode 13
        assertEquals(ResolutionStatus.RESOLVED, resB.status)
        assertEquals(13.0, resB.resolvedProviderEpisodeNumber)
        assertEquals(CatalogLayout.CONTINUOUS_PART, resB.detectedLayout)
    }
}
