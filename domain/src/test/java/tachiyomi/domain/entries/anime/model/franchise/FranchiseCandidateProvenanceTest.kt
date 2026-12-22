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

import eu.kanade.tachiyomi.metadata.anilist.AnilistDateDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRelation
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class FranchiseCandidateProvenanceTest {

    private lateinit var mockService: AnilistMetadataService
    private lateinit var traverser: FranchiseGraphTraverser

    @BeforeEach
    fun setup() {
        mockService = mockk()
        traverser = FranchiseGraphTraverser(mockService)
    }

    private fun createMedia(
        id: Int,
        title: String,
        format: String? = "TV",
        relations: List<AnilistRelation> = emptyList(),
        startDate: AnilistDateDto? = null,
        episodes: Int? = 12,
        status: Int = 1,
    ): AnilistMedia {
        return AnilistMedia(
            id = id,
            idMal = id + 1000,
            preferredTitle = title,
            romajiTitle = "$title Romaji",
            englishTitle = title,
            nativeTitle = "$title Native",
            synonyms = emptyList(),
            description = "Description for $title",
            status = status,
            episodes = episodes,
            seasonYear = startDate?.year ?: 2020,
            coverImageUrl = "https://example.com/cover/$id.jpg",
            bannerImageUrl = "https://example.com/banner/$id.jpg",
            genres = listOf("Action"),
            format = format,
            averageScore = 80,
            relations = relations,
            startDate = startDate,
        )
    }

    @Test
    fun `1 Seed anime remains a canonical candidate`() = runTest {
        val seed = createMedia(10, "Original Series", format = "TV", startDate = AnilistDateDto(2020, 1, 1))
        coEvery { mockService.getAnimeById(10) } returns seed

        val graph = traverser.traverse(seedAnilistId = 10)

        graph.canonSeasons.map { it.anilistId } shouldContain 10
        graph.primaryAnilistId shouldBe 10
        graph.rootAnilistId shouldBe 10
    }

    @Test
    fun `2 A TV-format SPIN_OFF cannot enter canonical seasons`() = runTest {
        val spinOffRel = AnilistRelation(id = 20, relationType = "SPIN_OFF", format = "TV", title = "TV Spin-off")
        val seed = createMedia(
            10,
            "Main Series",
            format = "TV",
            relations = listOf(spinOffRel),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        coEvery { mockService.getAnimeById(10) } returns seed

        val graph = traverser.traverse(seedAnilistId = 10)

        graph.canonSeasons.map { it.anilistId } shouldNotContain 20
        graph.canonSeasons.map { it.anilistId } shouldContain 10
        graph.relatedMedia.map { it.anilistId } shouldContain 20
    }

    @Test
    fun `3 A TV_SHORT ALTERNATIVE cannot enter canonical seasons`() = runTest {
        val altRel = AnilistRelation(id = 30, relationType = "ALTERNATIVE", format = "TV_SHORT", title = "Alt Short")
        val seed = createMedia(
            10,
            "Main Series",
            format = "TV",
            relations = listOf(altRel),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        coEvery { mockService.getAnimeById(10) } returns seed

        val graph = traverser.traverse(seedAnilistId = 10)

        graph.canonSeasons.map { it.anilistId } shouldNotContain 30
        graph.canonSeasons.map { it.anilistId } shouldContain 10
        graph.relatedMedia.map { it.anilistId } shouldContain 30
    }

    @Test
    fun `4 A SIDE_STORY discovered through secondary traversal remains related media`() = runTest {
        val sideStoryRel = AnilistRelation(
            id = 40,
            relationType = "SIDE_STORY",
            format = "OVA",
            title = "Side Story OVA",
        )
        val seed = createMedia(
            10,
            "Main Series",
            format = "TV",
            relations = listOf(sideStoryRel),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        coEvery { mockService.getAnimeById(10) } returns seed

        val graph = traverser.traverse(seedAnilistId = 10)

        graph.canonSeasons.map { it.anilistId } shouldNotContain 40
        graph.relatedMedia.map { it.anilistId } shouldContain 40
    }

    @Test
    fun `5 A CHARACTER relation cannot promote a node into canonical seasons`() = runTest {
        val charRel = AnilistRelation(id = 50, relationType = "CHARACTER", format = "TV", title = "Character Anime TV")
        val seed = createMedia(
            10,
            "Main Series",
            format = "TV",
            relations = listOf(charRel),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        coEvery { mockService.getAnimeById(10) } returns seed

        val graph = traverser.traverse(seedAnilistId = 10)

        graph.canonSeasons.map { it.anilistId } shouldNotContain 50
        graph.relatedMedia.map { it.anilistId } shouldContain 50
    }

    @Test
    fun `6 A genuine PREQUEL SEQUEL chain remains correctly ordered`() = runTest {
        val relTo20 = AnilistRelation(id = 20, relationType = "SEQUEL", format = "TV", title = "Season 2")
        val relFrom20To10 = AnilistRelation(id = 10, relationType = "PREQUEL", format = "TV", title = "Season 1")
        val relFrom20To30 = AnilistRelation(id = 30, relationType = "SEQUEL", format = "TV", title = "Season 3")
        val relFrom30To20 = AnilistRelation(id = 20, relationType = "PREQUEL", format = "TV", title = "Season 2")

        val m10 = createMedia(
            10,
            "Season 1",
            format = "TV",
            relations = listOf(relTo20),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        val m20 = createMedia(
            20,
            "Season 2",
            format = "TV",
            relations = listOf(relFrom20To10, relFrom20To30),
            startDate = AnilistDateDto(2021, 1, 1),
        )
        val m30 = createMedia(
            30,
            "Season 3",
            format = "TV",
            relations = listOf(relFrom30To20),
            startDate = AnilistDateDto(2022, 1, 1),
        )

        coEvery { mockService.getAnimeById(10) } returns m10
        coEvery { mockService.getAnimeById(20) } returns m20
        coEvery { mockService.getAnimeById(30) } returns m30

        val graph = traverser.traverse(seedAnilistId = 10)

        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(10, 20, 30)
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `7 A node discovered through a secondary relation cannot become canonical merely because it also has a TV format`() = runTest {
        val relSpinOffTv = AnilistRelation(
            id = 70,
            relationType = "SPIN_OFF",
            format = "TV",
            title = "Spin-off Full TV Series",
            episodes = 24,
        )
        val seed = createMedia(
            10,
            "Main Series",
            format = "TV",
            relations = listOf(relSpinOffTv),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        coEvery { mockService.getAnimeById(10) } returns seed

        val graph = traverser.traverse(seedAnilistId = 10)

        // Must NOT enter canon seasons despite format="TV"
        graph.canonSeasons.map { it.anilistId } shouldNotContain 70
        graph.canonSeasons.map { it.anilistId } shouldContain 10
        // Must be preserved in related media
        graph.relatedMedia.map { it.anilistId } shouldContain 70
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `8 A node independently reachable through a valid mainline path remains eligible according to the graph existing integrity rules`() = runTest {
        // Node 10 has a secondary SPIN_OFF relation to Node 80,
        // BUT ALSO has a SEQUEL to Node 20, and Node 20 has a SEQUEL to Node 80!
        val spinOffTo80 = AnilistRelation(
            id = 80,
            relationType = "SPIN_OFF",
            format = "TV",
            title = "Season 3 (Independent Sequel)",
        )
        val sequelTo20 = AnilistRelation(id = 20, relationType = "SEQUEL", format = "TV", title = "Season 2")
        val prequelFrom20To10 = AnilistRelation(id = 10, relationType = "PREQUEL", format = "TV", title = "Season 1")
        val sequelFrom20To80 = AnilistRelation(
            id = 80,
            relationType = "SEQUEL",
            format = "TV",
            title = "Season 3 (Independent Sequel)",
        )
        val prequelFrom80To20 = AnilistRelation(id = 20, relationType = "PREQUEL", format = "TV", title = "Season 2")

        val m10 = createMedia(
            10,
            "Season 1",
            format = "TV",
            relations = listOf(spinOffTo80, sequelTo20),
            startDate = AnilistDateDto(2020, 1, 1),
        )
        val m20 = createMedia(
            20,
            "Season 2",
            format = "TV",
            relations = listOf(prequelFrom20To10, sequelFrom20To80),
            startDate = AnilistDateDto(2021, 1, 1),
        )
        val m80 = createMedia(
            80,
            "Season 3",
            format = "TV",
            relations = listOf(prequelFrom80To20),
            startDate = AnilistDateDto(2022, 1, 1),
        )

        coEvery { mockService.getAnimeById(10) } returns m10
        coEvery { mockService.getAnimeById(20) } returns m20
        coEvery { mockService.getAnimeById(80) } returns m80

        val graph = traverser.traverse(seedAnilistId = 10)

        // Because Node 80 is also reached via valid SEQUEL chain, it remains eligible and ordered in canon seasons
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(10, 20, 80)
    }
}
