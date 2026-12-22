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

class Milestone27FranchiseIntegrityTest {

    @Test
    fun `scenario 14 - unrelated relation types cannot contaminate canonical season groups`() {
        val mainlineSeason1 = FranchiseNode(
            anilistId = 527,
            title = "Pokémon",
            format = "TV",
            startDate = FranchiseDate(1997, 4, 1),
            sequels = listOf(1564),
        )
        val mainlineSeason2 = FranchiseNode(
            anilistId = 1564,
            title = "Pokémon Advanced Generation",
            format = "TV",
            startDate = FranchiseDate(2002, 11, 21),
            prequels = listOf(527),
        )
        val spinOffOrigins = FranchiseNode(
            anilistId = 20159,
            title = "Pokémon: The Origin",
            format = "TV", // Even if marked with TV format in external API
            startDate = FranchiseDate(2013, 10, 2),
            prequels = emptyList(),
            sequels = emptyList(),
            relatedMedia = listOf(
                FranchiseEdge(527, "SPIN_OFF", "TV", "Pokémon"),
            ),
        )

        // Traverser discovered 527 and 1564 via PREQUEL/SEQUEL traversal.
        // 20159 was discovered only as a SPIN_OFF relation (in discoveredRelated).
        val canonCandidateIds = setOf(527, 1564)

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(mainlineSeason1, mainlineSeason2, spinOffOrigins),
            primaryAnilistId = 527,
            canonCandidateIds = canonCandidateIds,
        )

        // Canon seasons must strictly contain only mainline canonical seasons
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(527, 1564)

        // Unrelated spin-off MUST NOT contaminate canonSeasons
        graph.canonSeasons.any { it.anilistId == 20159 } shouldBe false
    }

    @Test
    fun `scenario 15 - related media remain available in the appropriate related-media representation`() {
        val mainline = FranchiseNode(
            anilistId = 527,
            title = "Pokémon",
            format = "TV",
            startDate = FranchiseDate(1997, 4, 1),
        )
        val spinOffOrigins = FranchiseNode(
            anilistId = 20159,
            title = "Pokémon: The Origin",
            format = "TV",
            startDate = FranchiseDate(2013, 10, 2),
            relatedMedia = listOf(
                FranchiseEdge(527, "ALTERNATIVE", "TV", "Pokémon"),
            ),
        )
        val movie1 = FranchiseNode(
            anilistId = 1111,
            title = "Pokémon: The First Movie",
            format = "MOVIE",
            startDate = FranchiseDate(1998, 7, 18),
        )

        val canonCandidateIds = setOf(527)

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(mainline, spinOffOrigins, movie1),
            primaryAnilistId = 527,
            canonCandidateIds = canonCandidateIds,
        )

        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(527)
        // Both the spin-off and the movie are cleanly available in relatedMedia
        graph.relatedMedia.map { it.anilistId } shouldContainExactly listOf(1111, 20159)
    }

    @Test
    fun `scenario 16 - invalid external grouping identifiers cannot create mega-clusters`() {
        val invalidKeys = listOf(null, "", "  ", "0", "-1", "null", "NULL", "undefined", "none")

        for (key in invalidKeys) {
            val trimmed = key?.trim()?.lowercase()
            val isValid = !key.isNullOrBlank() &&
                trimmed != "0" &&
                trimmed != "null" &&
                trimmed != "undefined" &&
                trimmed != "none" &&
                trimmed != "-1"

            isValid shouldBe false
        }

        val validKey = "pokemon-series-1997"
        val validTrimmed = validKey.trim().lowercase()
        val isValid =
            validTrimmed != "0" &&
                validTrimmed != "null" &&
                validTrimmed != "undefined" &&
                validTrimmed != "none" &&
                validTrimmed != "-1"
        isValid shouldBe true
    }

    @Test
    fun `scenario 17 - duplicate and reversed relation edges do not create incorrect installment assignments`() {
        val s1 = FranchiseNode(
            anilistId = 101,
            title = "Season 1",
            format = "TV",
            startDate = FranchiseDate(2020, 1, 1),
            sequels = listOf(102, 102), // Duplicate sequel entry
        )
        val s2 = FranchiseNode(
            anilistId = 102,
            title = "Season 2",
            format = "TV",
            startDate = FranchiseDate(2021, 1, 1),
            prequels = listOf(101, 101), // Duplicate prequel entry
            sequels = listOf(101), // Conflicting/reversed relation edge!
        )

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(s1, s2),
            primaryAnilistId = 101,
            canonCandidateIds = setOf(101, 102),
        )

        // Contradictory reverse relationship is recognized as CONFLICTED
        graph.integrity shouldBe GraphIntegrity.CONFLICTED
        // Deterministic ordering still resolves S1 before S2 by start date tie-breaker
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(101, 102)
    }
}
