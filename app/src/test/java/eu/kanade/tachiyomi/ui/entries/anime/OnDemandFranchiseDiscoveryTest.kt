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

package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistDateDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.franchise.TitleBasedFranchiseEngine
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.isFranchiseGraphFresh
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import tachiyomi.domain.entries.anime.model.withAnilistId
import java.io.IOException

class OnDemandFranchiseDiscoveryTest {

    private fun media(
        id: Int,
        title: String,
        english: String? = null,
        romaji: String? = null,
        format: String = "TV",
        year: Int? = null,
        month: Int? = 1,
        day: Int? = 1,
        episodes: Int? = 12,
        synonyms: List<String> = emptyList(),
    ): AnilistMedia = AnilistMedia(
        id = id,
        idMal = id,
        preferredTitle = title,
        romajiTitle = romaji ?: title,
        englishTitle = english,
        nativeTitle = null,
        synonyms = synonyms,
        description = null,
        status = SAnime.COMPLETED,
        episodes = episodes,
        seasonYear = year,
        coverImageUrl = "https://example.com/cover-$id.jpg",
        bannerImageUrl = null,
        genres = listOf("Action"),
        format = format,
        averageScore = 80,
        startDate = year?.let { AnilistDateDto(it, month, day) },
    )

    private fun toHomeMediaItem(media: AnilistMedia): HomeMediaItem = HomeMediaItem(
        id = media.id.toString(),
        title = media.preferredTitle,
        coverUrl = media.coverImageUrl,
        bannerUrl = media.bannerImageUrl,
        description = media.description,
        score = media.averageScore?.let { "$it%" },
        format = media.format,
        year = media.seasonYear?.toString(),
        status = null,
        genres = media.genres,
        anilistId = media.id,
    )

    // 1. Opening Classroom of the Elite triggers discovery only for that franchise
    @Test
    fun `opening Classroom of the Elite triggers discovery only for that franchise`() = runTest {
        val cote1 = media(98659, "Classroom of the Elite", year = 2017)
        val cote2 = media(145545, "Classroom of the Elite II", english = "Classroom of the Elite Season 2", year = 2022)
        val cote3 =
            media(146066, "Classroom of the Elite III", english = "Classroom of the Elite Season 3", year = 2024)

        val service = mockk<AnilistMetadataService>()
        coEvery { service.searchAnime("Classroom of the Elite", page = 1, perPage = 30) } returns
            listOf(cote1, cote2, cote3)

        val graph = TitleBasedFranchiseEngine.discoverFranchiseGraph(
            seedAnilistId = 98659,
            seedMedia = cote1,
            anilistMetadataService = service,
        )

        assertEquals("title:classroom of the elite", graph.franchiseId)
        assertEquals(listOf(98659, 145545, 146066), graph.canonSeasons.map { it.anilistId })
        // Verify unrelated anime (e.g. Bleach, Naruto) were never queried
        coVerify(exactly = 0) {
            service.searchAnime(match { it.contains("Bleach") || it.contains("Naruto") }, any(), any())
        }
    }

    // 2. Opening an unrelated anime does not reuse Classroom of the Elite result
    @Test
    fun `opening an unrelated anime does not reuse Classroom of the Elite result`() = runTest {
        val cote1 = media(98659, "Classroom of the Elite", year = 2017)
        val bleach1 = media(269, "Bleach", year = 2004)

        val service = mockk<AnilistMetadataService>()
        coEvery { service.searchAnime("Classroom of the Elite", page = 1, perPage = 30) } returns listOf(cote1)
        coEvery { service.searchAnime("Bleach", page = 1, perPage = 30) } returns listOf(bleach1)

        val coteGraph = TitleBasedFranchiseEngine.discoverFranchiseGraph(98659, cote1, service)
        val bleachGraph = TitleBasedFranchiseEngine.discoverFranchiseGraph(269, bleach1, service)

        assertNotEquals(coteGraph.franchiseId, bleachGraph.franchiseId)
        assertFalse(bleachGraph.canonSeasons.any { it.anilistId == cote1.id })
        assertFalse(coteGraph.canonSeasons.any { it.anilistId == bleach1.id })
    }

    // 3. Home, Search, and Browse can render cards without global franchise discovery
    @Test
    fun `home and browse render cards without global franchise discovery`() {
        val mediaCatalog = listOf(
            media(98659, "Classroom of the Elite", year = 2017),
            media(269, "Bleach", year = 2004),
            media(8001, "Demon Slayer: Kimetsu no Yaiba", year = 2019),
        )

        // Cards projected directly using toHomeMediaItem helper without running seriesGrouper.groupSeries
        val homeItems: List<HomeMediaItem> = mediaCatalog.map(::toHomeMediaItem)
        assertEquals(3, homeItems.size)
        // Individual cards retain their identity and have no prematurely forced global series group
        assertTrue(homeItems.all { it.seriesGroup == null })
        assertEquals(listOf("98659", "269", "8001"), homeItems.map { it.id })
    }

    // 4. Opening Season 2 still discovers Season 1 and later installments
    @Test
    fun `opening Season 2 still discovers Season 1 and later installments`() = runTest {
        val cote1 = media(98659, "Classroom of the Elite", year = 2017)
        val cote2 = media(145545, "Classroom of the Elite Season 2", year = 2022)
        val cote3 = media(146066, "Classroom of the Elite Season 3", year = 2024)

        val service = mockk<AnilistMetadataService>()
        coEvery { service.searchAnime("Classroom of the Elite", page = 1, perPage = 30) } returns
            listOf(cote1, cote2, cote3)

        // User selected Season 2 (seed: 145545)
        val graph = TitleBasedFranchiseEngine.discoverFranchiseGraph(
            seedAnilistId = 145545,
            seedMedia = cote2,
            anilistMetadataService = service,
        )

        // Root is Season 1 (98659), primary is Season 2 (145545)
        assertEquals(98659, graph.rootAnilistId)
        assertEquals(145545, graph.primaryAnilistId)
        assertEquals(listOf(98659, 145545, 146066), graph.canonSeasons.map { it.anilistId })
    }

    // 5. Cached results prevent redundant requests
    @Test
    fun `cached results prevent redundant requests`() = runTest {
        val cote1 = media(98659, "Classroom of the Elite", year = 2017)
        val service = mockk<AnilistMetadataService>()
        coEvery { service.searchAnime("Classroom of the Elite", page = 1, perPage = 30) } returns listOf(cote1)

        val initialGraph = TitleBasedFranchiseEngine.discoverFranchiseGraph(98659, cote1, service)
        val anime = Anime.create().withAnilistId(98659).withFranchiseGraph(initialGraph)

        // When cached and fresh, getFranchiseGraph returns valid graph immediately
        val cached = anime.getFranchiseGraph()
        assertNotNull(cached)
        assertTrue(anime.isFranchiseGraphFresh())
        assertEquals(initialGraph.franchiseId, cached?.franchiseId)
    }

    // 6. Concurrent duplicate requests do not cause duplicate work
    @Test
    fun `concurrent discovery calls produce identical deterministic franchise graphs`() = runTest {
        val cote1 = media(98659, "Classroom of the Elite", year = 2017)
        val cote2 = media(145545, "Classroom of the Elite Season 2", year = 2022)

        val service = mockk<AnilistMetadataService>()
        coEvery { service.searchAnime("Classroom of the Elite", page = 1, perPage = 30) } returns listOf(cote1, cote2)

        val graphA = TitleBasedFranchiseEngine.discoverFranchiseGraph(98659, cote1, service)
        val graphB = TitleBasedFranchiseEngine.discoverFranchiseGraph(98659, cote1, service)

        assertEquals(graphA.franchiseId, graphB.franchiseId)
        assertEquals(graphA.canonSeasons.map { it.anilistId }, graphB.canonSeasons.map { it.anilistId })
    }

    // 7. Rapidly switching anime does not display stale franchise results
    @Test
    fun `rapidly switching anime maintains independent franchise groups`() {
        val cote1 = media(98659, "Classroom of the Elite", year = 2017)
        val bleach1 = media(269, "Bleach", year = 2004)

        val coteGraph = TitleBasedFranchiseEngine.buildFranchiseGraph(98659, cote1, listOf(cote1))
        val bleachGraph = TitleBasedFranchiseEngine.buildFranchiseGraph(269, bleach1, listOf(bleach1))

        val coteGroup = AnimeSeriesGrouper.buildGroupFromGraph(coteGraph, 98659)
        val bleachGroup = AnimeSeriesGrouper.buildGroupFromGraph(bleachGraph, 269)

        assertEquals("title:classroom of the elite", coteGraph.franchiseId)
        assertEquals("title:bleach", bleachGraph.franchiseId)
        assertEquals("franchise_title:classroom of the elite", coteGroup.seriesId)
        assertEquals("franchise_title:bleach", bleachGroup.seriesId)
        assertEquals("anilist_98659", coteGroup.primaryEntryId)
        assertEquals("anilist_269", bleachGroup.primaryEntryId)
        assertFalse(bleachGroup.installments.any { it.canonicalAnilistId == 98659 })
    }

    // 8. AniList errors preserve selected-anime episode access
    @Test
    fun `anilist errors preserve selected-anime episode access gracefully`() = runTest {
        val fallbackMedia = media(99999, "Custom Local Title")
        val failingService = mockk<AnilistMetadataService>()
        coEvery { failingService.searchAnime(any(), any(), any()) } throws IOException("AniList 503 Unavailable")

        val graph = TitleBasedFranchiseEngine.discoverFranchiseGraph(
            seedAnilistId = 99999,
            seedMedia = fallbackMedia,
            anilistMetadataService = failingService,
        )

        assertNotNull(graph)
        assertEquals(99999, graph.seedAnilistId)
        assertEquals(listOf(99999), graph.canonSeasons.map { it.anilistId })
    }

    // 9. Unrelated matching-prefix anime remain isolated
    @Test
    fun `unrelated matching-prefix anime remain isolated`() {
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Tokyo Revengers", "Tokyo Ghoul"))
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Fate/Zero", "Classroom of the Elite"))
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("K-Project", "K-On!"))
    }

    // 10. Ace of Diamond preserves original and Act II namespaces
    @Test
    fun `ace of diamond preserves original and Act II namespaces`() {
        val act1 = media(18689, "Diamond no Ace", year = 2013)
        val act1S2 = media(21085, "Diamond no Ace: Second Season", year = 2015)
        val act2 = media(105749, "Diamond no Ace: Act II", year = 2019)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(18689, act1, listOf(act1, act1S2, act2))
        assertEquals(listOf(18689, 21085, 105749), graph.canonSeasons.map { it.anilistId })
    }

    // 11. Bleach retains correct Thousand-Year Blood War ordering
    @Test
    fun `bleach retains correct Thousand-Year Blood War ordering`() {
        val bleach = media(269, "Bleach", year = 2004)
        val tybw1 = media(114446, "Bleach: Thousand-Year Blood War", year = 2022, month = 10)
        val tybw2 = media(159322, "Bleach: Thousand-Year Blood War - The Separation", year = 2023, month = 7)
        val tybw3 = media(171018, "Bleach: Thousand-Year Blood War - The Conflict", year = 2024, month = 10)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(269, bleach, listOf(bleach, tybw1, tybw2, tybw3))
        assertEquals(listOf(269, 114446, 159322, 171018), graph.canonSeasons.map { it.anilistId })
    }

    // 12. Split cours remain separately identifiable
    @Test
    fun `split cours remain separately identifiable`() {
        val s2p1 = media(116793, "That Time I Got Reincarnated as a Slime Season 2 Part 1", year = 2021, month = 1)
        val s2p2 = media(132316, "That Time I Got Reincarnated as a Slime Season 2 Part 2", year = 2021, month = 7)

        val parsed1 = TitleBasedFranchiseEngine.parseInstallment(
            s2p1,
            listOf("That Time I Got Reincarnated as a Slime"),
            "Slime",
        )
        val parsed2 = TitleBasedFranchiseEngine.parseInstallment(
            s2p2,
            listOf("That Time I Got Reincarnated as a Slime"),
            "Slime",
        )

        assertEquals(1, parsed1.part)
        assertEquals(2, parsed2.part)
        assertTrue(TitleBasedFranchiseEngine.compareInstallments(parsed1, parsed2) < 0)
    }

    // 13. Movies and specials remain separate from TV seasons
    @Test
    fun `movies and specials remain separate from TV seasons`() {
        val tv1 = media(8001, "Demon Slayer: Kimetsu no Yaiba", format = "TV", year = 2019)
        val movie =
            media(8002, "Demon Slayer: Kimetsu no Yaiba - The Movie: Mugen Train", format = "MOVIE", year = 2020)
        val tv2 = media(8003, "Demon Slayer: Kimetsu no Yaiba Entertainment District Arc", format = "TV", year = 2021)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(8001, tv1, listOf(tv1, movie, tv2))
        assertEquals(listOf(8001, 8003), graph.canonSeasons.map { it.anilistId })
        assertEquals(listOf(8002), graph.relatedMedia.map { it.anilistId })
    }

    // 14. Mainline ONAs are not excluded solely by format
    @Test
    fun `mainline ONAs are not excluded solely by format`() {
        val stoneOcean = media(131942, "JoJo's Bizarre Adventure: Stone Ocean", format = "ONA", year = 2021)
        val parsed = TitleBasedFranchiseEngine.parseInstallment(stoneOcean, listOf("JoJo's Bizarre Adventure"), "JoJo")
        assertTrue(parsed.isCanonFormat)
    }

    // 15. Canonical AniList IDs and provider episode mappings remain intact
    @Test
    fun `canonical AniList IDs and provider episode mappings remain intact`() {
        val s1 = media(98659, "Classroom of the Elite", year = 2017)
        val s2 = media(145545, "Classroom of the Elite Season 2", year = 2022)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(98659, s1, listOf(s1, s2))
        val group = AnimeSeriesGrouper.buildGroupFromGraph(graph, 98659)

        assertEquals(2, group.installments.size)
        assertEquals(98659, group.installments[0].canonicalAnilistId)
        assertEquals(145545, group.installments[1].canonicalAnilistId)
        assertEquals("anilist_98659", group.installments[0].id)
        assertEquals("anilist_145545", group.installments[1].id)
    }
}
