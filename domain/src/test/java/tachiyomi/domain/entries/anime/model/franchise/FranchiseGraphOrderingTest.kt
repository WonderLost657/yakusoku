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

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class FranchiseGraphOrderingTest {

    @Test
    fun `linear prequel-sequel chain orders canonically with VALID integrity`() {
        val s1 = FranchiseNode(
            anilistId = 101,
            title = "Attack on Titan Season 1",
            format = "TV",
            startDate = FranchiseDate(2013, 4, 7),
            sequels = listOf(102),
        )
        val s2 = FranchiseNode(
            anilistId = 102,
            title = "Attack on Titan Season 2",
            format = "TV",
            startDate = FranchiseDate(2017, 4, 1),
            prequels = listOf(101),
            sequels = listOf(103),
        )
        val s3 = FranchiseNode(
            anilistId = 103,
            title = "Attack on Titan Season 3",
            format = "TV",
            startDate = FranchiseDate(2018, 7, 23),
            prequels = listOf(102),
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(s3, s1, s2), // Purposely unordered input
            primaryAnilistId = 101,
        )

        graph.integrity shouldBe GraphIntegrity.VALID
        graph.rootAnilistId shouldBe 101
        graph.primaryAnilistId shouldBe 101
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(101, 102, 103)
        graph.relatedMedia.isEmpty() shouldBe true
    }

    @Test
    fun `tie breaking uses startDate then seasonYear then anilistId deterministically`() {
        val sA = FranchiseNode(
            anilistId = 200,
            title = "Independent OVA Alpha",
            format = "MOVIE",
            startDate = FranchiseDate(2020, 1, 1),
        )
        val sB = FranchiseNode(
            anilistId = 100,
            title = "Independent OVA Beta",
            format = "MOVIE",
            startDate = FranchiseDate(2020, 1, 1),
        )
        val sC = FranchiseNode(
            anilistId = 300,
            title = "Independent OVA Gamma",
            format = "MOVIE",
            startDate = FranchiseDate(2021, 5, 1),
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(sA, sC, sB),
            primaryAnilistId = 100,
        )

        // All are MOVIE so primary becomes canon, sA and sC are related, sorted by date then id
        graph.relatedMedia.map { it.anilistId } shouldContainExactly listOf(200, 300)
    }

    @Test
    fun `branching detects when node has multiple canon sequels`() {
        val parent = FranchiseNode(
            anilistId = 1,
            title = "Main Series Root",
            format = "TV",
            sequels = listOf(2, 3),
        )
        val branch1 = FranchiseNode(
            anilistId = 2,
            title = "Main Series Route A",
            format = "TV",
            prequels = listOf(1),
        )
        val branch2 = FranchiseNode(
            anilistId = 3,
            title = "Main Series Route B",
            format = "TV",
            prequels = listOf(1),
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(parent, branch1, branch2),
            primaryAnilistId = 1,
        )

        graph.integrity shouldBe GraphIntegrity.BRANCHED
        graph.canonSeasons.size shouldBe 3
        graph.canonSeasons.first().anilistId shouldBe 1
    }

    @Test
    fun `directed cycle detection flags CYCLIC integrity`() {
        val n1 = FranchiseNode(
            anilistId = 1,
            title = "Cycle Node 1",
            format = "TV",
            sequels = listOf(2),
        )
        val n2 = FranchiseNode(
            anilistId = 2,
            title = "Cycle Node 2",
            format = "TV",
            sequels = listOf(3),
        )
        val n3 = FranchiseNode(
            anilistId = 3,
            title = "Cycle Node 3",
            format = "TV",
            sequels = listOf(1),
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(n1, n2, n3),
            primaryAnilistId = 1,
        )

        graph.integrity shouldBe GraphIntegrity.CYCLIC
        graph.canonSeasons.size shouldBe 3
    }

    @Test
    fun `reciprocal contradiction flags CONFLICTED integrity`() {
        val n1 = FranchiseNode(
            anilistId = 1,
            title = "Conflict Node 1",
            format = "TV",
            sequels = listOf(2),
        )
        val n2 = FranchiseNode(
            anilistId = 2,
            title = "Conflict Node 2",
            format = "TV",
            sequels = listOf(1), // Reciprocal sequel declaration
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(n1, n2),
            primaryAnilistId = 1,
        )

        graph.integrity shouldBe GraphIntegrity.CONFLICTED
    }

    @Test
    fun `missing referenced relation node flags INCOMPLETE integrity`() {
        val n1 = FranchiseNode(
            anilistId = 1,
            title = "Series Incomplete",
            format = "TV",
            sequels = listOf(999), // Node 999 not provided
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(n1),
            primaryAnilistId = 1,
        )

        graph.integrity shouldBe GraphIntegrity.INCOMPLETE
        graph.canonSeasons.size shouldBe 1
    }

    @Test
    fun `partitions canonSeasons and relatedMedia by format and title keywords`() {
        val tvSeason = FranchiseNode(
            anilistId = 1,
            title = "Demon Slayer Season 1",
            format = "TV",
            startDate = FranchiseDate(2019, 4, 6),
            sequels = listOf(2),
        )
        val movie = FranchiseNode(
            anilistId = 2,
            title = "Demon Slayer: Mugen Train the Movie",
            format = "MOVIE",
            startDate = FranchiseDate(2020, 10, 16),
            prequels = listOf(1),
        )
        val special = FranchiseNode(
            anilistId = 3,
            title = "Demon Slayer Special Recap",
            format = "SPECIAL",
            startDate = FranchiseDate(2021, 9, 1),
        )
        val tvSeason2 = FranchiseNode(
            anilistId = 4,
            title = "Demon Slayer Entertainment District Arc",
            format = "TV",
            startDate = FranchiseDate(2021, 12, 5),
            prequels = listOf(2),
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(tvSeason, movie, special, tvSeason2),
            primaryAnilistId = 1,
        )

        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 4)
        graph.relatedMedia.map { it.anilistId } shouldContainExactly listOf(2, 3)
    }

    @Test
    fun `single node graph returns VALID integrity and root equals primary`() {
        val single = FranchiseNode(
            anilistId = 42,
            title = "Cowboy Bebop",
            format = "TV",
            startDate = FranchiseDate(1998, 4, 3),
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(single),
            primaryAnilistId = 42,
        )

        graph.integrity shouldBe GraphIntegrity.VALID
        graph.rootAnilistId shouldBe 42
        graph.primaryAnilistId shouldBe 42
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(42)
        graph.relatedMedia.isEmpty() shouldBe true
        graph.franchiseId shouldBe "anilist:42"
    }

    @Test
    fun `directed edge normalization - only sequel declaration A to B normalizes to A before B`() {
        val nodeA = FranchiseNode(anilistId = 1, title = "Season 1", format = "TV", sequels = listOf(2))
        val nodeB = FranchiseNode(anilistId = 2, title = "Season 2", format = "TV")

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeB, nodeA), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.VALID
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2)
    }

    @Test
    fun `directed edge normalization - only prequel declaration B to A normalizes to A before B`() {
        val nodeA = FranchiseNode(anilistId = 1, title = "Season 1", format = "TV")
        val nodeB = FranchiseNode(anilistId = 2, title = "Season 2", format = "TV", prequels = listOf(1))

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeB, nodeA), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.VALID
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2)
    }

    @Test
    fun `reciprocal relationship declarations deduplicate without false contradictions or double counting`() {
        // Node A declares B as SEQUEL; Node B declares A as PREQUEL
        val nodeA = FranchiseNode(anilistId = 1, title = "Season 1", format = "TV", sequels = listOf(2))
        val nodeB = FranchiseNode(anilistId = 2, title = "Season 2", format = "TV", prequels = listOf(1))

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeA, nodeB), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.VALID
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2)
    }

    @Test
    fun `duplicate edge declarations are deduplicated`() {
        // Node A has duplicated sequels [2, 2]
        val nodeA = FranchiseNode(anilistId = 1, title = "Season 1", format = "TV", sequels = listOf(2, 2))
        val nodeB = FranchiseNode(anilistId = 2, title = "Season 2", format = "TV", prequels = listOf(1, 1))

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeA, nodeB), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.VALID
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2)
    }

    @Test
    fun `self-referencing prequel flags CONFLICTED integrity`() {
        val selfPrequel = FranchiseNode(anilistId = 10, title = "Loop", format = "TV", prequels = listOf(10))
        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(selfPrequel), primaryAnilistId = 10)
        graph.integrity shouldBe GraphIntegrity.CONFLICTED
    }

    @Test
    fun `same target as both prequel and sequel flags CONFLICTED integrity`() {
        val nodeA =
            FranchiseNode(anilistId = 1, title = "Node A", format = "TV", prequels = listOf(2), sequels = listOf(2))
        val nodeB = FranchiseNode(anilistId = 2, title = "Node B", format = "TV")

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeA, nodeB), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.CONFLICTED
    }

    @Test
    fun `reciprocal prequel contradiction flags CONFLICTED integrity`() {
        val nodeA = FranchiseNode(anilistId = 1, title = "Node A", format = "TV", prequels = listOf(2))
        val nodeB = FranchiseNode(anilistId = 2, title = "Node B", format = "TV", prequels = listOf(1))

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeA, nodeB), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.CONFLICTED
    }

    @Test
    fun `ONA and TV_SHORT formats are treated as canon mainline season candidates`() {
        val tvShort = FranchiseNode(anilistId = 1, title = "Teekyuu Season 1", format = "TV_SHORT", sequels = listOf(2))
        val ona = FranchiseNode(anilistId = 2, title = "Teekyuu Season 2", format = "ONA", prequels = listOf(1))

        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(tvShort, ona), primaryAnilistId = 1)
        graph.integrity shouldBe GraphIntegrity.VALID
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2)
        graph.relatedMedia.isEmpty() shouldBe true
    }

    @Test
    fun `deterministic tie-breaking works when dates are missing entirely`() {
        // Three unlinked nodes with null dates, differing IDs
        val nodeA = FranchiseNode(anilistId = 30, title = "No Date C", format = "TV")
        val nodeB = FranchiseNode(anilistId = 10, title = "No Date A", format = "TV")
        val nodeC = FranchiseNode(anilistId = 20, title = "No Date B", format = "TV")

        // Input in reverse order (30, 20, 10)
        val graph = FranchiseGraphOrdering.orderAndValidate(listOf(nodeA, nodeC, nodeB), primaryAnilistId = 10)
        // Deterministic sort by anilistId: 10, 20, 30
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(10)
        graph.relatedMedia.map { it.anilistId } shouldContainExactly listOf(20, 30)
    }
}
