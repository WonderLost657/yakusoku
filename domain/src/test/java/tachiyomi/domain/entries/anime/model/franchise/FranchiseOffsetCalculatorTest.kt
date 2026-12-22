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

class FranchiseOffsetCalculatorTest {

    private fun node(
        id: Int,
        title: String,
        episodes: Int? = 12,
        prequels: List<Int> = emptyList(),
        sequels: List<Int> = emptyList(),
    ) = FranchiseNode(
        anilistId = id,
        title = title,
        episodes = episodes,
        prequels = prequels,
        sequels = sequels,
    )

    private fun graph(
        canon: List<FranchiseNode>,
        related: List<FranchiseNode> = emptyList(),
        integrity: GraphIntegrity = GraphIntegrity.VALID,
    ) = FranchiseGraph(
        franchiseId = "franchise-1",
        rootAnilistId = canon.firstOrNull()?.anilistId,
        primaryAnilistId = canon.firstOrNull()?.anilistId ?: 1,
        canonSeasons = canon,
        relatedMedia = related,
        integrity = integrity,
        lastUpdatedEpoch = System.currentTimeMillis(),
    )

    @Test
    fun `1 Single-season anime has zero preceding offset`() {
        val s1 = node(101, "Frieren: Beyond Journey's End", episodes = 28)
        val g = graph(listOf(s1))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)
        val offset = table.getOffsets(101)

        assertEquals(0, offset?.courOffset)
        assertEquals(0, offset?.absoluteOffset)
        assertTrue(offset?.isAbsoluteOffsetVerified == true)
        assertEquals(EpisodeCountProvenance.VERIFIED_ANILIST, offset?.countProvenance)
    }

    @Test
    fun `2 Season 2 receives correct absolute offset when Season 1 count is verified`() {
        val s1 = node(101, "Attack on Titan", episodes = 25)
        val s2 = node(102, "Attack on Titan Season 2", episodes = 12)
        val g = graph(listOf(s1, s2))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(101)
        val o2 = table.getOffsets(102)

        assertEquals(0, o1?.absoluteOffset)
        assertEquals(25, o2?.absoluteOffset)
        assertTrue(o2?.isAbsoluteOffsetVerified == true)
        assertEquals(0, o2?.courOffset)
    }

    @Test
    fun `3 Season 3 receives correct absolute offset when all preceding counts are verified`() {
        val s1 = node(101, "Attack on Titan", episodes = 25)
        val s2 = node(102, "Attack on Titan Season 2", episodes = 12)
        val s3 = node(103, "Attack on Titan Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o3 = table.getOffsets(103)
        assertEquals(37, o3?.absoluteOffset)
        assertTrue(o3?.isAbsoluteOffsetVerified == true)
        assertEquals(0, o3?.courOffset)
    }

    @Test
    fun `4 Split-cour Part 2 receives correct cour offset`() {
        val p1 = node(201, "That Time I Got Reincarnated as a Slime Season 2 Part 1", episodes = 12)
        val p2 = node(202, "That Time I Got Reincarnated as a Slime Season 2 Part 2", episodes = 12)
        val g = graph(listOf(p1, p2))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(201)
        val o2 = table.getOffsets(202)

        assertEquals(0, o1?.courOffset)
        assertEquals(12, o2?.courOffset)
    }

    @Test
    fun `5 Unknown episode count invalidates downstream absolute offsets`() {
        val s1 = node(101, "Show Season 1", episodes = 25)
        val s2 = node(102, "Show Season 2", episodes = null) // Unknown count!
        val s3 = node(103, "Show Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(101)
        val o2 = table.getOffsets(102)
        val o3 = table.getOffsets(103)

        assertEquals(0, o1?.absoluteOffset)
        assertTrue(o1?.isAbsoluteOffsetVerified == true)

        assertEquals(25, o2?.absoluteOffset)
        assertTrue(o2?.isAbsoluteOffsetVerified == true)
        assertEquals(EpisodeCountProvenance.UNKNOWN, o2?.countProvenance)

        // S3 absolute offset must be null/unverified because S2 count is unknown
        assertNull(o3?.absoluteOffset)
        assertFalse(o3?.isAbsoluteOffsetVerified == true)
        assertTrue(table.unverifiedInstallmentIds.contains(103))
    }

    @Test
    fun `6 Unknown counts do not invalidate independent cour offsets`() {
        val s1 = node(101, "Show Season 1", episodes = null) // Unknown!
        val s2p1 = node(201, "Show Season 2 Part 1", episodes = 12)
        val s2p2 = node(202, "Show Season 2 Part 2", episodes = 12)
        val g = graph(listOf(s1, s2p1, s2p2))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o2p2 = table.getOffsets(202)
        // Cour offset of S2P2 depends on S2P1 (which is 12 verified eps), NOT S1!
        assertEquals(12, o2p2?.courOffset)
        // But absolute offset of S2P2 is unverified due to S1
        assertNull(o2p2?.absoluteOffset)
        assertFalse(o2p2?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `7 Branching graphs do not produce arbitrary linear offsets`() {
        val s1 = node(101, "Root Main", episodes = 12)
        val s2A = node(102, "Branch A Season 2", episodes = 12)
        val s2B = node(103, "Branch B Season 2", episodes = 12)
        val g = graph(listOf(s1, s2A, s2B), integrity = GraphIntegrity.BRANCHED)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        assertNull(table.getOffsets(102)?.absoluteOffset)
        assertFalse(table.getOffsets(102)?.isAbsoluteOffsetVerified == true)
        assertNull(table.getOffsets(103)?.absoluteOffset)
        assertFalse(table.getOffsets(103)?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `8 Cyclic graphs reject canonical offset calculation`() {
        val s1 = node(101, "Cycle A", episodes = 12)
        val s2 = node(102, "Cycle B", episodes = 12)
        val g = graph(listOf(s1, s2), integrity = GraphIntegrity.CYCLIC)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        assertTrue(table.offsets.isEmpty())
        assertEquals(GraphIntegrity.CYCLIC, table.integrity)
        assertTrue(table.diagnosticNotes.any { it.contains("CYCLIC") })
    }

    @Test
    fun `9 Conflicted graphs reject canonical offset calculation`() {
        val s1 = node(101, "Conflicted A", episodes = 12)
        val s2 = node(102, "Conflicted B", episodes = 12)
        val g = graph(listOf(s1, s2), integrity = GraphIntegrity.CONFLICTED)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        assertTrue(table.offsets.isEmpty())
        assertEquals(GraphIntegrity.CONFLICTED, table.integrity)
        assertTrue(table.diagnosticNotes.any { it.contains("CONFLICTED") })
    }

    @Test
    fun `10 Incomplete graphs do not claim complete franchise-wide offsets`() {
        val s1 = node(101, "Season 1", episodes = 12)
        val s2 = node(102, "Season 2", episodes = 12)
        val g = graph(listOf(s1, s2), integrity = GraphIntegrity.INCOMPLETE)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        assertNull(table.getOffsets(102)?.absoluteOffset)
        assertFalse(table.getOffsets(102)?.isAbsoluteOffsetVerified == true)
        assertTrue(table.diagnosticNotes.any { it.contains("Incomplete") })
    }

    @Test
    fun `11 Episode counts with conflicting provenance are not silently accepted`() {
        val s1 = node(101, "Season 1", episodes = 25)
        val s2 = node(102, "Season 2", episodes = 12)
        val s3 = node(103, "Season 3", episodes = 12)
        val g = graph(listOf(s1, s2, s3))

        // Provide an explicit conflicting count for Season 2
        val overrides = mapOf(
            102 to InstallmentEpisodeCount(
                count = null,
                provenance = EpisodeCountProvenance.CONFLICTING,
                notes = "Source A says 12, Source B says 13",
            ),
        )

        val table = FranchiseOffsetCalculator.calculateOffsets(g, overrides)

        val o2 = table.getOffsets(102)
        val o3 = table.getOffsets(103)

        assertEquals(EpisodeCountProvenance.CONFLICTING, o2?.countProvenance)
        assertNull(o3?.absoluteOffset)
        assertFalse(o3?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `12 Related media does not accidentally contribute to normal season offsets`() {
        val s1 = node(101, "Demon Slayer Season 1", episodes = 26)
        val s2 = node(102, "Demon Slayer Season 2", episodes = 18)
        val movie = node(901, "Demon Slayer: Mugen Train Movie", episodes = 1)
        val g = graph(listOf(s1, s2), related = listOf(movie))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o2 = table.getOffsets(102)
        val oMovie = table.getOffsets(901)

        // S2 offset must be exactly 26 (from S1), NOT 27 (ignoring movie in related media)
        assertEquals(26, o2?.absoluteOffset)
        assertNull(oMovie?.absoluteOffset)
    }

    @Test
    fun `Separate unnumbered sequels without explicit part keywords do not create false split-cour offsets`() {
        val s1 = node(101, "Steins;Gate", episodes = 24)
        val s2 = node(102, "Steins;Gate 0", episodes = 23)
        val g = graph(listOf(s1, s2))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(101)
        val o2 = table.getOffsets(102)

        // Neither is marked with Part/Cour, so courOffset must be 0 for both!
        assertEquals(0, o1?.courOffset)
        assertEquals(0, o2?.courOffset)
        // Absolute offset for S2 is verified (24 eps from S1)
        assertEquals(24, o2?.absoluteOffset)
        assertTrue(o2?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `Valid linear prefix before a branching point retains verified absolute offsets`() {
        val s1 = node(101, "Canon Season 1", episodes = 25, sequels = listOf(102))
        val s2 = node(102, "Canon Season 2", episodes = 12, prequels = listOf(101), sequels = listOf(103, 104))
        val bA = node(103, "Branch A Season 3", episodes = 12, prequels = listOf(102))
        val bB = node(104, "Branch B Season 3", episodes = 24, prequels = listOf(102))
        val g = graph(listOf(s1, s2, bA, bB), integrity = GraphIntegrity.BRANCHED)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(101)
        val o2 = table.getOffsets(102)
        val oA = table.getOffsets(103)
        val oB = table.getOffsets(104)

        // Linear prefix before branch is verified and preserved
        assertEquals(0, o1?.absoluteOffset)
        assertTrue(o1?.isAbsoluteOffsetVerified == true)
        assertEquals(25, o2?.absoluteOffset)
        assertTrue(o2?.isAbsoluteOffsetVerified == true)

        // Divergent branches reject linear absolute offsets
        assertNull(oA?.absoluteOffset)
        assertFalse(oA?.isAbsoluteOffsetVerified == true)
        assertNull(oB?.absoluteOffset)
        assertFalse(oB?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `Shared successor after divergent branches receives unverified absolute offset`() {
        val s1 = node(101, "S1", episodes = 25, sequels = listOf(102))
        val s2 = node(102, "S2", episodes = 12, prequels = listOf(101), sequels = listOf(103, 104))
        val bA = node(103, "Branch A", episodes = 12, prequels = listOf(102), sequels = listOf(105))
        val bB = node(104, "Branch B", episodes = 24, prequels = listOf(102), sequels = listOf(105))
        val sRec = node(105, "Reconverged S4", episodes = 12, prequels = listOf(103, 104))
        val g = graph(listOf(s1, s2, bA, bB, sRec), integrity = GraphIntegrity.BRANCHED)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val oRec = table.getOffsets(105)
        assertNull(oRec?.absoluteOffset)
        assertFalse(oRec?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `Branching does not affect an independently verifiable local cour offset on a branch`() {
        val s1 = node(101, "S1", episodes = 25, sequels = listOf(102))
        val s2 = node(102, "S2", episodes = 12, prequels = listOf(101), sequels = listOf(103, 104))
        val bAP1 = node(103, "Branch A Season 3 Part 1", episodes = 12, prequels = listOf(102))
        val bAP2 = node(105, "Branch A Season 3 Part 2", episodes = 12, prequels = listOf(103))
        val bB = node(104, "Branch B Season 3", episodes = 24, prequels = listOf(102))
        val g = graph(listOf(s1, s2, bAP1, bAP2, bB), integrity = GraphIntegrity.BRANCHED)

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val oP2 = table.getOffsets(105)
        // Local cour offset within Season 3 on Branch A remains 12
        assertEquals(12, oP2?.courOffset)
        assertTrue(oP2?.isCourOffsetVerified == true)
        // Absolute franchise offset is unverified due to the branch
        assertNull(oP2?.absoluteOffset)
        assertFalse(oP2?.isAbsoluteOffsetVerified == true)
    }

    @Test
    fun `Part 1 with unknown count produces unverified null cour offset for Part 2`() {
        val p1 = node(101, "Attack on Titan The Final Season Part 1", episodes = null)
        val p2 = node(102, "Attack on Titan The Final Season Part 2", episodes = 12)
        val g = graph(listOf(p1, p2))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(101)
        val o2 = table.getOffsets(102)

        // Part 1 has a legitimate verified zero cour offset
        assertEquals(0, o1?.courOffset)
        assertTrue(o1?.isCourOffsetVerified == true)

        // Part 2 has unknown cour offset - never a numerical fallback zero!
        assertNull(o2?.courOffset)
        assertFalse(o2?.isCourOffsetVerified == true)
    }

    @Test
    fun `Part 1 with conflicting count produces unverified null cour offset for Part 2`() {
        val p1 = node(101, "Show Season 2 Part 1", episodes = 12)
        val p2 = node(102, "Show Season 2 Part 2", episodes = 12)
        val g = graph(listOf(p1, p2))

        val overrides = mapOf(
            101 to InstallmentEpisodeCount(
                count = null,
                provenance = EpisodeCountProvenance.CONFLICTING,
            ),
        )

        val table = FranchiseOffsetCalculator.calculateOffsets(g, countOverrides = overrides)

        val o2 = table.getOffsets(102)
        assertNull(o2?.courOffset)
        assertFalse(o2?.isCourOffsetVerified == true)
    }

    @Test
    fun `Part 1 with derived but untrusted provider count produces unverified null cour offset for Part 2`() {
        val p1 = node(101, "Show Season 2 Part 1", episodes = 12)
        val p2 = node(102, "Show Season 2 Part 2", episodes = 12)
        val g = graph(listOf(p1, p2))

        val overrides = mapOf(
            101 to InstallmentEpisodeCount(
                count = 12,
                provenance = EpisodeCountProvenance.DERIVED_PROVIDER,
            ),
        )

        val table = FranchiseOffsetCalculator.calculateOffsets(g, countOverrides = overrides)

        val o2 = table.getOffsets(102)
        assertNull(o2?.courOffset)
        assertFalse(o2?.isCourOffsetVerified == true)
    }

    @Test
    fun `Legitimate verified zero cour offset is preserved for standalone seasons and Part 1`() {
        val s1 = node(101, "Standalone Season", episodes = 12)
        val g = graph(listOf(s1))

        val table = FranchiseOffsetCalculator.calculateOffsets(g)

        val o1 = table.getOffsets(101)
        assertEquals(0, o1?.courOffset)
        assertTrue(o1?.isCourOffsetVerified == true)
        assertTrue(o1?.isAbsoluteOffsetVerified == true)
        assertFalse(table.unverifiedInstallmentIds.contains(101))
    }

    @Test fun `unparted first cour groups with explicit Part 2 independent of encounter order`() {
        val first = node(501, "Show Season 3", episodes = 12)
        val second = node(502, "Show Season 3 Part 2", episodes = 10)
        for (ordered in listOf(listOf(first, second), listOf(second, first))) {
            val offset = FranchiseOffsetCalculator.calculateOffsets(graph(ordered)).getOffsets(502)
            assertEquals(12, offset?.courOffset)
            assertTrue(offset?.isCourOffsetVerified == true)
        }
        val unknown = FranchiseOffsetCalculator.calculateOffsets(
            graph(listOf(first.copy(episodes = null), second)),
        ).getOffsets(502)
        assertNull(unknown?.courOffset)
        assertFalse(unknown?.isCourOffsetVerified == true)
    }

    @Test fun `isolated later part never claims a verified zero cour offset`() {
        val offset = FranchiseOffsetCalculator.calculateOffsets(
            graph(listOf(node(502, "Show Season 3 Part 2"))),
        ).getOffsets(502)
        assertNull(offset?.courOffset)
        assertFalse(offset?.isCourOffsetVerified == true)
    }
}
