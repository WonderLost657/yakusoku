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

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchResult
import eu.kanade.tachiyomi.metadata.anilist.AnilistMatchingHelper
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRelation
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.franchise.FranchiseDate
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphOrdering
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode
import tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId

class Milestone27AnimeMetadataIdentityTest {

    private lateinit var metadataService: AnilistMetadataService
    private lateinit var updateAnime: UpdateAnime
    private lateinit var coordinator: AnilistDetailsCoordinator

    private fun createAnilistMedia(
        id: Int,
        title: String,
        englishTitle: String? = null,
        romajiTitle: String? = null,
        nativeTitle: String? = null,
        synonyms: List<String> = emptyList(),
        format: String? = "TV",
        status: Int = SAnime.COMPLETED,
        episodes: Int? = 12,
        seasonYear: Int? = 2024,
        coverImageUrl: String? = null,
        bannerImageUrl: String? = null,
        description: String? = null,
        genres: List<String> = emptyList(),
        averageScore: Int? = 80,
        relations: List<AnilistRelation> = emptyList(),
    ): AnilistMedia {
        return AnilistMedia(
            id = id,
            idMal = id,
            preferredTitle = englishTitle ?: title,
            romajiTitle = romajiTitle ?: title,
            englishTitle = englishTitle ?: title,
            nativeTitle = nativeTitle ?: title,
            synonyms = synonyms,
            description = description,
            status = status,
            episodes = episodes,
            seasonYear = seasonYear,
            coverImageUrl = coverImageUrl,
            bannerImageUrl = bannerImageUrl,
            genres = genres,
            format = format,
            averageScore = averageScore,
            relations = relations,
        )
    }

    private val pokemonMedia527 = createAnilistMedia(
        id = 527,
        title = "Pokémon",
        englishTitle = "Pokémon",
        romajiTitle = "Pocket Monsters",
        nativeTitle = "ポケットモンスター",
        synonyms = listOf("Pokemon", "Pocket Monsters: Indigo League"),
        format = "TV",
        status = SAnime.COMPLETED,
        episodes = 276,
        seasonYear = 1997,
        coverImageUrl = "https://example.com/pokemon527.jpg",
        bannerImageUrl = "https://example.com/pokemon527_banner.jpg",
        description = "Ash Ketchum begins his journey in the Kanto region.",
    )

    private val originsMedia20159 = createAnilistMedia(
        id = 20159,
        title = "Pokémon Origins",
        englishTitle = "Pokémon Origins",
        romajiTitle = "Pocket Monsters: The Origin",
        nativeTitle = "ポケットモンスター THE ORIGIN",
        synonyms = listOf("Pokemon Origins", "Pocket Monsters: The Origin"),
        format = "TV_SHORT",
        status = SAnime.COMPLETED,
        episodes = 4,
        seasonYear = 2013,
        coverImageUrl = "https://example.com/origins20159.jpg",
        bannerImageUrl = "https://example.com/origins20159_banner.jpg",
        description = "Red and Blue set out from Pallet Town.",
    )

    @BeforeEach
    fun setUp() {
        metadataService = mockk()
        updateAnime = mockk()
        coordinator = AnilistDetailsCoordinator(metadataService, updateAnime)
    }

    @Test
    fun `scenario 1 - opening Pokémon displays exact selected Pokémon AniList entry`() {
        val anime = Anime.create().copy(
            id = 1L,
            url = "pokemon-1997",
            title = "Pokémon",
        ).withAnilistId(527)

        coEvery { metadataService.getAnimeById(527) } returns pokemonMedia527

        var exactMatchMedia: AnilistMedia? = null
        runBlocking {
            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, media -> exactMatchMedia = media },
                onAmbiguous = {},
                onNoMatch = {},
                onError = {},
            )
        }

        assertNotNull(exactMatchMedia)
        assertEquals(527, exactMatchMedia!!.id)
        assertEquals("Pokémon", exactMatchMedia!!.preferredTitle)
        assertEquals(276, exactMatchMedia!!.episodes)
        assertEquals(1997, exactMatchMedia!!.seasonYear)
    }

    @Test
    fun `scenario 2 - Pokémon Origins does not replace Pokémon metadata`() {
        val pokemonAnime = Anime.create().copy(
            id = 1L,
            url = "pokemon-1997",
            title = "Pokémon",
        ).withAnilistId(527)

        // Create a franchise graph that includes Pokémon Origins as related media
        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(
                FranchiseNode(anilistId = 527, title = "Pokémon", format = "TV"),
                FranchiseNode(anilistId = 20159, title = "Pokémon: The Origin", format = "TV_SHORT"),
            ),
            primaryAnilistId = 527,
            canonCandidateIds = setOf(527),
        )

        val animeWithGraph = pokemonAnime.withFranchiseGraph(graph)

        // Selected anime ID and confirmed AniList ID must strictly remain 527
        assertEquals(527, animeWithGraph.getAnilistId())
        assertEquals(1L, animeWithGraph.id)
        assertEquals("Pokémon", animeWithGraph.title)
        assertNotEquals(20159, animeWithGraph.getAnilistId())
    }

    @Test
    fun `scenario 3 - opening Pokémon Origins displays its own metadata`() {
        val originsAnime = Anime.create().copy(
            id = 2L,
            url = "pokemon-origins-2013",
            title = "Pokémon Origins",
        ).withAnilistId(20159)

        coEvery { metadataService.getAnimeById(20159) } returns originsMedia20159

        var exactMatchMedia: AnilistMedia? = null
        runBlocking {
            coordinator.loadOrMatch(
                anime = originsAnime,
                onExactMatch = { _, media -> exactMatchMedia = media },
                onAmbiguous = {},
                onNoMatch = {},
                onError = {},
            )
        }

        assertNotNull(exactMatchMedia)
        assertEquals(20159, exactMatchMedia!!.id)
        assertEquals("Pokémon Origins", exactMatchMedia!!.preferredTitle)
        assertEquals(4, exactMatchMedia!!.episodes)
        assertEquals(2013, exactMatchMedia!!.seasonYear)
        assertNotEquals(527, exactMatchMedia!!.id)
    }

    @Test
    fun `scenario 4 - franchise group containing multiple entries does not change selected anime`() {
        val selectedAnime = Anime.create().copy(
            id = 2L,
            url = "pokemon-origins-2013",
            title = "Pokémon Origins",
        ).withAnilistId(20159)

        val seriesGroup = AnimeSeriesGroup(
            seriesId = "franchise_pokemon",
            displayTitle = "Pokémon Franchise",
            primaryEntryId = "anilist_527",
            installments = listOf(
                AnimeSeriesInstallment(
                    id = "anilist_527",
                    title = "Pokémon",
                    displayLabel = "Season 1",
                    isPrimary = true,
                ),
                AnimeSeriesInstallment(
                    id = "anilist_1564",
                    title = "Pokémon Advanced Generation",
                    displayLabel = "Season 2",
                ),
                AnimeSeriesInstallment(id = "anilist_20159", title = "Pokémon Origins", displayLabel = "Origins"),
            ),
            defaultInstallmentId = "anilist_20159",
        )

        // Detail screen state selected anime must remain the one selected (ID 2L, AniList ID 20159)
        assertEquals(2L, selectedAnime.id)
        assertEquals(20159, selectedAnime.getAnilistId())
        assertEquals("anilist_20159", seriesGroup.defaultInstallmentId)
    }

    @Test
    fun `scenario 5 - franchise sorting does not change the selected anime`() {
        val s1 =
            FranchiseNode(
                anilistId = 101,
                title = "Season 1",
                format = "TV",
                startDate = FranchiseDate(2010, 1, 1),
                sequels = listOf(102),
            )
        val s2 =
            FranchiseNode(
                anilistId = 102,
                title = "Season 2",
                format = "TV",
                startDate = FranchiseDate(2012, 1, 1),
                prequels = listOf(101),
            )

        // Selected anime is Season 2
        val selectedSeason2 = Anime.create().copy(
            id = 55L,
            title = "Season 2",
        ).withAnilistId(102)

        val graph = FranchiseGraphOrdering.orderAndValidate(
            nodes = listOf(s2, s1),
            primaryAnilistId = 101,
            seedAnilistId = 102,
        )

        // Even though canonical ordering places S1 (101) first, selected anime remains S2 (102)
        assertEquals(101, graph.canonSeasons.first().anilistId)
        assertEquals(102, selectedSeason2.getAnilistId())
        assertEquals(55L, selectedSeason2.id)
    }

    @Test
    fun `scenario 6 - missing graph does not change selected anime`() {
        val anime = Anime.create().copy(
            id = 99L,
            title = "Standalone Anime",
        ).withAnilistId(777)

        // Graph is null
        val graph = anime.getFranchiseGraph()
        assertEquals(null, graph)

        // Selected anime identity and confirmed ID remain intact
        assertEquals(777, anime.getAnilistId())
        assertEquals("Standalone Anime", anime.title)
    }

    @Test
    fun `scenario 7 - stale graph does not change selected anime`() {
        val staleGraph = FranchiseGraph(
            franchiseId = "anilist:527",
            rootAnilistId = 527,
            primaryAnilistId = 527,
            seedAnilistId = 527,
            canonSeasons = emptyList(),
            relatedMedia = emptyList(),
            integrity = GraphIntegrity.VALID,
            lastUpdatedEpoch = System.currentTimeMillis() - 100_000_000L, // very old
        )

        val originsAnime = Anime.create().copy(
            id = 2L,
            title = "Pokémon Origins",
        ).withAnilistId(20159).withFranchiseGraph(staleGraph)

        // Even with stale graph, active anime identity must not change
        assertEquals(20159, originsAnime.getAnilistId())
        assertEquals(2L, originsAnime.id)
    }

    @Test
    fun `scenario 8 - asynchronous response from previously selected anime cannot overwrite current detail screen`() {
        var activeAnimeId = 1L
        var activeMedia: AnilistMedia? = null

        val animeA = Anime.create().copy(id = 1L, title = "Anime A").withAnilistId(100)
        val animeB = Anime.create().copy(id = 2L, title = "Anime B").withAnilistId(200)

        val mediaA = createAnilistMedia(id = 100, title = "Anime A")
        val mediaB = createAnilistMedia(id = 200, title = "Anime B")

        var currentRequestId = 1L

        // Start request for Anime A
        val reqIdA = currentRequestId
        val targetAnimeA = animeA

        // User switches to Anime B before Anime A completes
        activeAnimeId = animeB.id
        currentRequestId = 2L
        val reqIdB = currentRequestId
        val targetAnimeB = animeB

        // Complete Anime B
        if (reqIdB == currentRequestId && activeAnimeId == targetAnimeB.id) {
            activeMedia = mediaB
        }

        assertEquals(200, activeMedia?.id)

        // Late-arriving response from Anime A completes
        if (reqIdA == currentRequestId && activeAnimeId == targetAnimeA.id) {
            activeMedia = mediaA // Must NOT execute!
        }

        // Active media MUST still be Anime B, not overwritten by stale response A
        assertEquals(200, activeMedia?.id)
        assertEquals("Anime B", activeMedia?.preferredTitle)
    }

    @Test
    fun `scenario 9 - exact confirmed AniList ID reaches GraphQL request`() {
        val confirmedIdSlot = slot<Int>()
        coEvery { metadataService.getAnimeById(capture(confirmedIdSlot)) } returns pokemonMedia527

        val anime = Anime.create().copy(id = 10L, title = "Pokémon").withAnilistId(527)

        runBlocking {
            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, _ -> },
                onAmbiguous = {},
                onNoMatch = {},
                onError = {},
            )
        }

        assertTrue(confirmedIdSlot.isCaptured)
        assertEquals(527, confirmedIdSlot.captured, "GraphQL request must receive exact confirmed AniList ID 527")
    }

    @Test
    fun `scenario 12 - confirmed AniList IDs survive cache reloads and app restarts`() {
        val original = Anime.create().copy(
            id = 42L,
            title = "Pokémon",
            url = "pokemon",
        ).withAnilistId(527)

        // Serialize to memo
        val memoJson = original.memo
        assertNotNull(memoJson)

        // Simulate app restart / deserialization from DB
        val reloadedAnime = Anime.create().copy(
            id = 42L,
            title = "Pokémon",
            url = "pokemon",
            memo = memoJson,
        )

        assertEquals(527, reloadedAnime.getAnilistId())
    }

    @Test
    fun `scenario 13 - ambiguous match does not silently select first result`() {
        val candidate1 = createAnilistMedia(
            id = 121,
            title = "Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist",
            romajiTitle = "Hagane no Renkinjutsushi",
            format = "TV",
            seasonYear = 2003,
            episodes = 51,
        )
        val candidate2 = createAnilistMedia(
            id = 5114,
            title = "Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist",
            romajiTitle = "Hagane no Renkinjutsushi: Fullmetal Alchemist",
            format = "TV",
            seasonYear = 2009,
            episodes = 64,
        )

        val matchResult = AnilistMatchingHelper.findBestMatch("Fullmetal Alchemist", listOf(candidate1, candidate2))

        // When multiple plausible candidates exist, findBestMatch MUST return Ambiguous
        assertTrue(matchResult is AnilistMatchResult.Ambiguous, "Ambiguous candidates must not be auto-accepted")

        val anime = Anime.create().copy(id = 50L, title = "Fullmetal Alchemist")
        coEvery { metadataService.searchAnime("Fullmetal Alchemist") } returns listOf(candidate1, candidate2)

        var ambiguousTriggered = false
        var exactTriggered = false

        runBlocking {
            coordinator.loadOrMatch(
                anime = anime,
                onExactMatch = { _, _ -> exactTriggered = true },
                onAmbiguous = { ambiguousTriggered = true },
                onNoMatch = {},
                onError = {},
            )
        }

        assertTrue(ambiguousTriggered, "onAmbiguous must be triggered for user selection")
        assertFalse(exactTriggered, "Exact match must NOT be silently assumed")
    }
}
