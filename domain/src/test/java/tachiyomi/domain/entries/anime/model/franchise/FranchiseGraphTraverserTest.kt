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
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

class FranchiseGraphTraverserTest {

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
        coverUrl: String? = "https://example.com/cover/$id.jpg",
        bannerUrl: String? = "https://example.com/banner/$id.jpg",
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
            coverImageUrl = coverUrl,
            bannerImageUrl = bannerUrl,
            genres = listOf("Action", "Drama"),
            format = format,
            averageScore = 85,
            relations = relations,
            startDate = startDate,
        )
    }

    @Test
    fun `traversal orders linear chain from root node`() = runTest {
        val relTo2 = AnilistRelation(id = 2, relationType = "SEQUEL", format = "TV", title = "Season 2")
        val relTo1 = AnilistRelation(id = 1, relationType = "PREQUEL", format = "TV", title = "Season 1")
        val relTo3 = AnilistRelation(id = 3, relationType = "SEQUEL", format = "TV", title = "Season 3")
        val relFrom3To2 = AnilistRelation(id = 2, relationType = "PREQUEL", format = "TV", title = "Season 2")

        val m1 = createMedia(1, "Season 1", relations = listOf(relTo2), startDate = AnilistDateDto(2020, 1, 1))
        val m2 = createMedia(2, "Season 2", relations = listOf(relTo1, relTo3), startDate = AnilistDateDto(2021, 1, 1))
        val m3 = createMedia(3, "Season 3", relations = listOf(relFrom3To2), startDate = AnilistDateDto(2022, 1, 1))

        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns m2
        coEvery { mockService.getAnimeById(3) } returns m3

        val graph = traverser.traverse(seedAnilistId = 1)

        graph.integrity shouldBe GraphIntegrity.VALID
        graph.rootAnilistId shouldBe 1
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2, 3)
    }

    @Test
    fun `traversal orders linear chain from middle node bidirectionally`() = runTest {
        val relTo2 = AnilistRelation(id = 2, relationType = "SEQUEL", format = "TV", title = "Season 2")
        val relTo1 = AnilistRelation(id = 1, relationType = "PREQUEL", format = "TV", title = "Season 1")
        val relTo3 = AnilistRelation(id = 3, relationType = "SEQUEL", format = "TV", title = "Season 3")
        val relFrom3To2 = AnilistRelation(id = 2, relationType = "PREQUEL", format = "TV", title = "Season 2")

        val m1 = createMedia(1, "Season 1", relations = listOf(relTo2), startDate = AnilistDateDto(2020, 1, 1))
        val m2 = createMedia(2, "Season 2", relations = listOf(relTo1, relTo3), startDate = AnilistDateDto(2021, 1, 1))
        val m3 = createMedia(3, "Season 3", relations = listOf(relFrom3To2), startDate = AnilistDateDto(2022, 1, 1))

        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns m2
        coEvery { mockService.getAnimeById(3) } returns m3

        // Start traversal from middle node 2
        val graph = traverser.traverse(seedAnilistId = 2)

        graph.integrity shouldBe GraphIntegrity.VALID
        graph.rootAnilistId shouldBe 1
        graph.primaryAnilistId shouldBe 2
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2, 3)
    }

    @Test
    fun `traversal orders linear chain from leaf node backwards`() = runTest {
        val relTo2 = AnilistRelation(id = 2, relationType = "SEQUEL", format = "TV", title = "Season 2")
        val relTo1 = AnilistRelation(id = 1, relationType = "PREQUEL", format = "TV", title = "Season 1")
        val relTo3 = AnilistRelation(id = 3, relationType = "SEQUEL", format = "TV", title = "Season 3")
        val relFrom3To2 = AnilistRelation(id = 2, relationType = "PREQUEL", format = "TV", title = "Season 2")

        val m1 = createMedia(1, "Season 1", relations = listOf(relTo2), startDate = AnilistDateDto(2020, 1, 1))
        val m2 = createMedia(2, "Season 2", relations = listOf(relTo1, relTo3), startDate = AnilistDateDto(2021, 1, 1))
        val m3 = createMedia(3, "Season 3", relations = listOf(relFrom3To2), startDate = AnilistDateDto(2022, 1, 1))

        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns m2
        coEvery { mockService.getAnimeById(3) } returns m3

        // Start traversal from leaf node 3
        val graph = traverser.traverse(seedAnilistId = 3)

        graph.integrity shouldBe GraphIntegrity.VALID
        graph.rootAnilistId shouldBe 1
        graph.primaryAnilistId shouldBe 3
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2, 3)
    }

    @Test
    fun `maxDepth boundary truncates multi-hop exploration`() = runTest {
        val m1 = createMedia(1, "S1", relations = listOf(AnilistRelation(2, "SEQUEL", "TV", "S2")))
        val m2 = createMedia(2, "S2", relations = listOf(AnilistRelation(3, "SEQUEL", "TV", "S3")))
        val m3 = createMedia(3, "S3", relations = listOf(AnilistRelation(4, "SEQUEL", "TV", "S4")))
        val m4 = createMedia(4, "S4", relations = emptyList())

        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns m2
        coEvery { mockService.getAnimeById(3) } returns m3
        coEvery { mockService.getAnimeById(4) } returns m4

        // maxDepth = 1 only visits 1 (depth 0) and 2 (depth 1), node 3 is depth 2 so not visited
        val graph = traverser.traverse(seedAnilistId = 1, maxDepth = 1)

        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1, 2)
    }

    @Test
    fun `cycle protection prevents infinite recursion`() = runTest {
        // Directed cycle: 1 -> 2 -> 1
        val m1 = createMedia(1, "Cycle 1", relations = listOf(AnilistRelation(2, "SEQUEL", "TV", "Cycle 2")))
        val m2 = createMedia(2, "Cycle 2", relations = listOf(AnilistRelation(1, "SEQUEL", "TV", "Cycle 1")))

        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns m2

        val graph = traverser.traverse(seedAnilistId = 1)

        graph.canonSeasons.size shouldBe 2
        // Should be CONFLICTED or CYCLIC
        (graph.integrity == GraphIntegrity.CYCLIC || graph.integrity == GraphIntegrity.CONFLICTED) shouldBe true
    }

    @Test
    fun `network exception on neighbor marks graph INCOMPLETE`() = runTest {
        val m1 = createMedia(1, "Root", relations = listOf(AnilistRelation(2, "SEQUEL", "TV", "Missing Neighbor")))
        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } throws IOException("AniList connection timed out")

        val graph = traverser.traverse(seedAnilistId = 1)

        graph.integrity shouldBe GraphIntegrity.INCOMPLETE
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1)
    }

    @Test
    fun `null return on neighbor marks graph INCOMPLETE`() = runTest {
        val m1 = createMedia(1, "Root", relations = listOf(AnilistRelation(2, "SEQUEL", "TV", "Missing Neighbor")))
        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns null

        val graph = traverser.traverse(seedAnilistId = 1)

        graph.integrity shouldBe GraphIntegrity.INCOMPLETE
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1)
    }

    @Test
    fun `non-prequel-sequel relations are routed to relatedMedia without expanding hops`() = runTest {
        val sideStoryRel =
            AnilistRelation(id = 10, relationType = "SIDE_STORY", format = "OVA", title = "Side Story OVA")
        val spinOffRel =
            AnilistRelation(id = 20, relationType = "SPIN_OFF", format = "SPECIAL", title = "Chibi Spin-off")

        val m1 = createMedia(1, "Main TV", format = "TV", relations = listOf(sideStoryRel, spinOffRel))
        coEvery { mockService.getAnimeById(1) } returns m1

        val graph = traverser.traverse(seedAnilistId = 1)

        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(1)
        graph.relatedMedia.map { it.anilistId } shouldContainExactly listOf(10, 20)
    }

    @Test
    fun `deduplication avoids re-querying nodes reached via multiple paths`() = runTest {
        // Diamond graph: 1 -> 2 -> 4, and 1 -> 3 -> 4
        val m1 = createMedia(
            1,
            "Root",
            relations = listOf(
                AnilistRelation(2, "SEQUEL", "TV", "Branch A"),
                AnilistRelation(3, "SEQUEL", "TV", "Branch B"),
            ),
        )
        val m2 = createMedia(2, "Branch A", relations = listOf(AnilistRelation(4, "SEQUEL", "TV", "Merge D")))
        val m3 = createMedia(3, "Branch B", relations = listOf(AnilistRelation(4, "SEQUEL", "TV", "Merge D")))
        val m4 = createMedia(4, "Merge D", relations = emptyList())

        coEvery { mockService.getAnimeById(1) } returns m1
        coEvery { mockService.getAnimeById(2) } returns m2
        coEvery { mockService.getAnimeById(3) } returns m3
        coEvery { mockService.getAnimeById(4) } returns m4

        val graph = traverser.traverse(seedAnilistId = 1)

        // All 4 unique nodes collected without duplicate instances
        graph.canonSeasons.size shouldBe 4
        graph.canonSeasons.map { it.anilistId }.toSet() shouldBe setOf(1, 2, 3, 4)
    }

    @Test
    fun `preserves rich node metadata status episodes startDate coverUrl bannerUrl`() = runTest {
        val m1 = createMedia(
            id = 77,
            title = "Metadata Rich Anime",
            format = "TV",
            startDate = AnilistDateDto(2023, 10, 4),
            episodes = 24,
            status = 2,
            coverUrl = "https://example.com/cover77.jpg",
            bannerUrl = "https://example.com/banner77.jpg",
        )
        coEvery { mockService.getAnimeById(77) } returns m1

        val graph = traverser.traverse(seedAnilistId = 77)

        val node = graph.canonSeasons.first()
        node.anilistId shouldBe 77
        node.title shouldBe "Metadata Rich Anime"
        node.format shouldBe "TV"
        node.episodes shouldBe 24
        node.status shouldBe 2
        node.startDate shouldBe FranchiseDate(2023, 10, 4)
        node.coverUrl shouldBe "https://example.com/cover77.jpg"
        node.bannerUrl shouldBe "https://example.com/banner77.jpg"
    }

    @Test
    fun `self-referencing node handled safely and flagged`() = runTest {
        // Node lists itself as sequel
        val m1 = createMedia(
            id = 88,
            title = "Self Referencing",
            format = "TV",
            relations = listOf(AnilistRelation(88, "SEQUEL", "TV", "Self Referencing")),
        )
        coEvery { mockService.getAnimeById(88) } returns m1

        val graph = traverser.traverse(seedAnilistId = 88)

        graph.canonSeasons.size shouldBe 1
        (graph.integrity == GraphIntegrity.CONFLICTED || graph.integrity == GraphIntegrity.CYCLIC) shouldBe true
    }

    @Test
    fun `standalone media with no relations returns single node graph`() = runTest {
        val m1 = createMedia(99, "Standalone Anime", format = "TV", relations = emptyList())
        coEvery { mockService.getAnimeById(99) } returns m1

        val graph = traverser.traverse(seedAnilistId = 99)

        graph.integrity shouldBe GraphIntegrity.VALID
        graph.rootAnilistId shouldBe 99
        graph.primaryAnilistId shouldBe 99
        graph.canonSeasons.map { it.anilistId } shouldContainExactly listOf(99)
        graph.relatedMedia.isEmpty() shouldBe true
    }
}
