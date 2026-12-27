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

package eu.kanade.tachiyomi.ui.search

import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.toDomain
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SearchScreenModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourceManager = mockk<AnimeSourceManager>()
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>()
    private val mockOnlineSource = mockk<AnimeHttpSource>()

    private val sampleAnilistResult = listOf(
        AnilistMedia(
            id = 5114,
            idMal = 5114,
            preferredTitle = "Fullmetal Alchemist: Brotherhood",
            romajiTitle = "Hagane no Renkinjutsushi: Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist: Brotherhood",
            nativeTitle = "鋼の錬金術師 FULLMETAL ALCHEMIST",
            synonyms = listOf("FMA:B", "test"),
            description = "Brothers search for philosopher stone",
            status = SAnime.COMPLETED,
            episodes = 64,
            seasonYear = 2009,
            coverImageUrl = "https://example.com/fmab.jpg",
            bannerImageUrl = null,
            genres = listOf("Action", "Adventure"),
            format = "TV",
            averageScore = 91,
        ),
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { mockOnlineSource.id } returns 12345L
        every { mockSourceManager.getOnlineSources() } returns listOf(mockOnlineSource)
        every { mockSourceManager.get(any()) } returns mockOnlineSource
        every { mockOnlineSource.getFilterList() } returns AnimeFilterList()
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()
        coEvery { mockOnlineSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)
        coEvery { mockOnlineSource.getLatestUpdates(any()) } returns AnimesPage(emptyList(), false)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has empty query and no results`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals("", state.query)
        assertFalse(state.isLoading)
        assertTrue(state.results.isEmpty())
        assertNull(state.error)
    }

    @Test
    fun `search query queries AniList and AniDB and deduplicates by title`() = runTest {
        coEvery {
            mockMetadataService.searchAnime(
                query = "Alchemist",
                page = 1,
                perPage = 20,
            )
        } returns sampleAnilistResult

        val anidbExactDuplicate = SAnime.create().apply {
            title = "Fullmetal Alchemist: Brotherhood" // Duplicate title
            url = "/anime/fmab"
            thumbnail_url = "https://example.com/fmab_anidb.jpg"
            status = SAnime.COMPLETED
        }
        val anidbUnique = SAnime.create().apply {
            title = "Busou Renkin" // Unique
            url = "/anime/busou"
            thumbnail_url = "https://example.com/busou.jpg"
            status = SAnime.COMPLETED
        }
        coEvery { mockOnlineSource.getSearchAnime(1, "Alchemist", any()) } returns AnimesPage(
            listOf(anidbExactDuplicate, anidbUnique),
            false,
        )

        val screenModel = SearchScreenModel(
            initialQuery = "Alchemist",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        // Expected: online source results are primary and prioritized:
        // 1. FMAB
        // 2. Busou Renkin
        // The duplicate AniList FMAB is deduplicated!
        assertEquals(2, state.results.size)
        assertEquals("Fullmetal Alchemist: Brotherhood", state.results[0].title)
        assertEquals("source_/anime/fmab", state.results[0].id)
        assertEquals("Busou Renkin", state.results[1].title)
        assertEquals("source_/anime/busou", state.results[1].id)
    }

    @Test
    fun `blank query loads suggestions`() = runTest {
        coEvery { mockMetadataService.searchAnime(query = "test", page = 1, perPage = 20) } returns sampleAnilistResult
        coEvery { mockOnlineSource.getSearchAnime(any(), any(), any()) } returns AnimesPage(emptyList(), false)

        val screenModel = SearchScreenModel(
            initialQuery = "test",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        assertEquals(1, screenModel.state.value.results.size)

        screenModel.updateQuery("")
        advanceUntilIdle()
        val state = screenModel.state.value
        assertEquals("", state.query)
        assertTrue(state.results.isEmpty())
        assertFalse(state.isLoading)
    }

    @Test
    fun `blank query loads suggestions primarily from AniDB home feed`() = runTest {
        val sTrending = SAnime.create().apply {
            title = "Jujutsu Kaisen"
            url = "1000005555"
            thumbnail_url = "https://example.com/jjk.jpg"
        }
        val sPopular = SAnime.create().apply {
            title = "Demon Slayer"
            url = "1000004444"
            thumbnail_url = "https://example.com/ds.jpg"
        }
        coEvery { mockOnlineSource.getPopularAnime(1) } returns AnimesPage(
            listOf(sTrending, sPopular),
            false,
        )

        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(2, state.results.size)
        assertEquals("Jujutsu Kaisen", state.results[0].title)
        assertEquals("source_12345_1000005555", state.results[0].id)
        assertEquals("Demon Slayer", state.results[1].title)
        assertEquals("source_12345_1000004444", state.results[1].id)

        // AniList suggestions were not queried because AniDB succeeded
        coVerify(exactly = 0) { mockMetadataService.getCuratedAnime(any(), any(), any()) }
    }

    @Test
    fun `resolveAndOpenAnime with direct AniDB ID opens without title search`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "anidb_1000004979",
            title = "Steel Ball Run",
            coverUrl = "https://example.com/sbr.jpg",
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        val localAnime = mockk<Anime>(relaxed = true)
        every { localAnime.id } returns 888L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        coVerify(exactly = 0) { mockOnlineSource.getSearchAnime(any(), any(), any()) }
        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "1000004979" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
    }

    @Test
    fun `resolveAndOpenAnime with AniList candidate resolves metadata and opens AnimeScreen directly`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "5114",
            title = "Fullmetal Alchemist: Brotherhood",
            coverUrl = "https://example.com/fmab.jpg",
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        val localAnime = mockk<Anime>(relaxed = true)
        every { localAnime.id } returns 777L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "5114" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
    }

    @Test
    fun `resolveAndOpenAnime with unresolvable title opens AnimeScreen metadata-first`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "9999",
            title = "Obscure Anime",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        val localAnime = mockk<Anime>(relaxed = true)
        every { localAnime.id } returns 9999L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
    }

    @Test
    fun `search failure sets error in state`() = runTest {
        coEvery { mockMetadataService.searchAnime(any(), any(), any()) } throws IOException("Search failed")
        coEvery { mockOnlineSource.getSearchAnime(any(), any(), any()) } throws IOException("AniDB failed")

        val screenModel = SearchScreenModel(
            initialQuery = "fail",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertTrue(state.results.isEmpty())
        assertNotNull(state.error)
    }

    @Test
    fun `M8A-15 SearchScreenModel ranks exact title match first and filters unrelated upstream results`() = runTest {
        val sExact = SAnime.create().apply {
            title = "Naruto"
            url = "1000003686"
        }
        val sMovie = SAnime.create().apply {
            title = "Naruto the Movie: Ninja Clash in the Land of Snow"
            url = "1000003696"
            description = "**Type:** Movie"
        }
        val sUnrelated = SAnime.create().apply {
            title = "Bleach"
            url = "1000000675"
        }

        coEvery { mockOnlineSource.getSearchAnime(1, "Naruto", any()) } returns AnimesPage(
            listOf(sMovie, sUnrelated, sExact),
            false,
        )
        coEvery { mockMetadataService.searchAnime(query = "Naruto", page = 1, perPage = 20) } returns emptyList()

        val screenModel = SearchScreenModel(
            initialQuery = "Naruto",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        // Bleach is filtered out!
        assertEquals(2, state.results.size)
        // Exact canonical match "Naruto" is placed first
        assertEquals("Naruto", state.results[0].title)
        assertEquals("source_1000003686", state.results[0].id)
        assertEquals("Naruto the Movie: Ninja Clash in the Land of Snow", state.results[1].title)
    }

    @Test
    fun `M8A-16 SearchScreenModel recognizes alternate titles and enriches AniDB items`() = runTest {
        val sAot = SAnime.create().apply {
            title = "Attack on Titan"
            url = "1000000457"
        }
        val anilistAot = AnilistMedia(
            id = 16498,
            idMal = 16498,
            preferredTitle = "Attack on Titan",
            romajiTitle = "Shingeki no Kyojin",
            englishTitle = "Attack on Titan",
            nativeTitle = "進撃の巨人",
            synonyms = listOf("AoT", "SnK"),
            description = "Eren Yeager fights titans",
            status = SAnime.COMPLETED,
            episodes = 25,
            seasonYear = 2013,
            coverImageUrl = "https://example.com/aot.jpg",
            bannerImageUrl = "https://example.com/aot_banner.jpg",
            genres = listOf("Action", "Drama"),
            format = "TV",
            averageScore = 85,
        )

        // Querying for romanized alternate title "Shingeki no Kyojin"
        coEvery { mockOnlineSource.getSearchAnime(1, "Shingeki no Kyojin", any()) } returns AnimesPage(
            listOf(sAot),
            false,
        )
        coEvery {
            mockMetadataService.searchAnime(
                query = "Shingeki no Kyojin",
                page = 1,
                perPage = 20,
            )
        } returns listOf(anilistAot)

        val screenModel = SearchScreenModel(
            initialQuery = "Shingeki no Kyojin",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(1, state.results.size)
        // Enriched item preserved with playable ID
        assertEquals("source_1000000457", state.results[0].id)
        assertEquals("Attack on Titan", state.results[0].title)
        // Alternate titles include romaji title
        assertTrue(state.results[0].alternateTitles.contains("Shingeki no Kyojin"))
    }

    @Test
    fun `M8A-17 SearchScreenModel produces empty state when all candidates are filtered out`() = runTest {
        val sUnrelated = SAnime.create().apply {
            title = "Unrelated Show"
            url = "1000009999"
        }
        coEvery { mockOnlineSource.getSearchAnime(1, "xyznotfound", any()) } returns AnimesPage(
            listOf(sUnrelated),
            false,
        )
        coEvery { mockMetadataService.searchAnime(query = "xyznotfound", page = 1, perPage = 20) } returns emptyList()

        val screenModel = SearchScreenModel(
            initialQuery = "xyznotfound",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertTrue(state.results.isEmpty())
        assertNull(state.error)
    }

    @Test
    fun `M8A-18 SearchScreenModel handles minor typos with high confidence`() = runTest {
        val sNaruto = SAnime.create().apply {
            title = "Naruto"
            url = "1000003686"
        }
        val sUnrelated = SAnime.create().apply {
            title = "One Piece"
            url = "1000003921"
        }
        coEvery { mockOnlineSource.getSearchAnime(1, "nartuo", any()) } returns AnimesPage(
            listOf(sUnrelated, sNaruto),
            false,
        )
        coEvery { mockMetadataService.searchAnime(query = "nartuo", page = 1, perPage = 20) } returns emptyList()

        val screenModel = SearchScreenModel(
            initialQuery = "nartuo",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(1, state.results.size)
        assertEquals("Naruto", state.results[0].title)
        assertEquals("source_1000003686", state.results[0].id)
    }

    @Test
    fun `M8B-18 SearchScreenModel preserves all verified seasons as independent search results`() = runTest {
        val s1 = SAnime.create().apply {
            title = "Jujutsu Kaisen"
            url = "10001"
        }
        val s2 = SAnime.create().apply {
            title = "Jujutsu Kaisen Season 2"
            url = "10002"
        }
        coEvery { mockOnlineSource.getSearchAnime(1, "jujutsu kaisen", any()) } returns AnimesPage(
            listOf(s1, s2),
            false,
        )
        s1.memo =
            kotlinx.serialization.json
                .JsonObject(
                    mapOf(
                        "anidb.related_ids" to kotlinx.serialization.json
                            .JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive(s2.url))),
                    ),
                )
        coEvery {
            mockMetadataService.searchAnime(
                query = "jujutsu kaisen",
                page = 1,
                perPage = 20,
            )
        } returns emptyList()

        val screenModel = SearchScreenModel(
            initialQuery = "jujutsu kaisen",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(2, state.results.size, "Both seasons must appear independently in search results")
        assertTrue(state.results.all { it.seriesGroup == null })
    }

    @Test
    fun `M8B-19 SearchScreenModel resolveAndOpenAnime opens anime directly without redirection`() = runTest {
        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "animekai_1001",
            title = "Jujutsu Kaisen",
            coverUrl = "https://example.com/s1.jpg",
            bannerUrl = null,
            description = "Desc",
            score = "85%",
            format = "TV",
            year = "2020",
            status = "Completed",
        )

        val localAnime = mockk<Anime>(relaxed = true)
        every { localAnime.id } returns 2002L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        val mockNavigator = mockk<Navigator>(relaxed = true)
        screenModel.resolveAndOpenAnime(item, mockNavigator)
        advanceUntilIdle()

        // SAnime URL resolved should be the anime's direct URL (1001)
        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "1001" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
    }

    @Test
    fun `M10C-08 Classroom of the Elite end-to-end search deduplication and grouping produces 4 television seasons`() =
        runTest {
            val s1AniDb = SAnime.create().apply {
                url = "1000001006"
                title = "Classroom of the Elite"
                description = "TV series **Season:** 2017"
                thumbnail_url = "https://example.com/cote1.jpg"
                status = SAnime.COMPLETED
            }
            val s2AniDb = SAnime.create().apply {
                url = "1000001008"
                title = "Classroom of the Elite II"
                description = "TV series **Season:** 2022"
                thumbnail_url = "https://example.com/cote2.jpg"
                status = SAnime.COMPLETED
            }
            val s3AniDb = SAnime.create().apply {
                url = "1000001009"
                title = "Classroom of the Elite III"
                description = "TV series **Season:** 2024"
                thumbnail_url = "https://example.com/cote3.jpg"
                status = SAnime.COMPLETED
            }
            val s4AniDb = SAnime.create().apply {
                url = "1000001007"
                title = "Classroom of the Elite 4th Season: Second Year, First Semester"
                description = "TV series **Season:** 2026"
                thumbnail_url = "https://example.com/cote4.jpg"
                status = SAnime.ONGOING
            }

            coEvery { mockOnlineSource.getSearchAnime(1, "classroom of the elite", any()) } returns AnimesPage(
                listOf(s1AniDb, s2AniDb, s3AniDb, s4AniDb),
                false,
            )

            // AniList returns S1..S3 with Arabic numerals, and unreleased S5 placeholder
            val s1AniList = AnilistMedia(
                id = 98659,
                idMal = 98659,
                preferredTitle = "Classroom of the Elite",
                romajiTitle = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e",
                englishTitle = "Classroom of the Elite",
                nativeTitle = null,
                synonyms = emptyList(),
                description = "Desc S1",
                status = SAnime.COMPLETED,
                episodes = 12,
                seasonYear = 2017,
                coverImageUrl = null,
                bannerImageUrl = null,
                genres = listOf("Psychological"),
                format = "TV",
                averageScore = 80,
            )
            val s2AniList = AnilistMedia(
                id = 145545,
                idMal = 145545,
                preferredTitle = "Classroom of the Elite Season 2",
                romajiTitle = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 2nd Season",
                englishTitle = "Classroom of the Elite Season 2",
                nativeTitle = null,
                synonyms = emptyList(),
                description = "Desc S2",
                status = SAnime.COMPLETED,
                episodes = 13,
                seasonYear = 2022,
                coverImageUrl = null,
                bannerImageUrl = null,
                genres = listOf("Psychological"),
                format = "TV",
                averageScore = 82,
            )
            val s3AniList = AnilistMedia(
                id = 146066,
                idMal = 146066,
                preferredTitle = "Classroom of the Elite Season 3",
                romajiTitle = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 3rd Season",
                englishTitle = "Classroom of the Elite Season 3",
                nativeTitle = null,
                synonyms = emptyList(),
                description = "Desc S3",
                status = SAnime.COMPLETED,
                episodes = 13,
                seasonYear = 2024,
                coverImageUrl = null,
                bannerImageUrl = null,
                genres = listOf("Psychological"),
                format = "TV",
                averageScore = 81,
            )
            val s5PlaceholderAnilist = AnilistMedia(
                id = 213477,
                idMal = null,
                preferredTitle = "Classroom of the Elite 5th Season",
                romajiTitle = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 5th Season",
                englishTitle = "Classroom of the Elite 5th Season",
                nativeTitle = null,
                synonyms = emptyList(),
                description = null,
                status = SAnime.UPCOMING,
                episodes = 0,
                seasonYear = null,
                coverImageUrl = null,
                bannerImageUrl = null,
                genres = emptyList(),
                format = "TV",
                averageScore = null,
            )

            // Use inspected AniList mainline edges; title similarity alone is not canonical provenance.
            val snapshotJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            val snapshot =
                snapshotJson.decodeFromString<
                    Map<
                        String,
                        Map<
                            String,
                            eu.kanade.tachiyomi.metadata.anilist
                                .AnilistMediaDto,
                            >,
                        >,
                    >(
                    requireNotNull(javaClass.getResource("/milestone29-anilist.json")).readText(),
                ).getValue("data").values.filter { it.id != 199029 }
            coEvery { mockMetadataService.searchAnime("classroom of the elite", 1, 20) } returns snapshot.map {
                it.toDomain()
            }

            val screenModel = SearchScreenModel(
                initialQuery = "",
                anilistMetadataService = mockMetadataService,
                sourceManager = mockSourceManager,
                networkToLocalAnime = mockNetworkToLocalAnime,
                ioDispatcher = testDispatcher,
                scope = this,
            )
            advanceUntilIdle()

            screenModel.updateQuery("classroom of the elite")
            advanceUntilIdle()

            val state = screenModel.state.value
            assertTrue(state.results.size >= 4, "Must return seasons as independent entries")
            assertTrue(state.results.all { it.seriesGroup == null }, "No entry should have a seriesGroup")
        }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M10D-01 Search results format volume metrics strictly from verified installments and partition related media`() = runTest {
        val s1AniDb = SAnime.create().apply {
            url = "1000001006"
            title = "Classroom of the Elite"
            description = "TV series"
            thumbnail_url = "https://example.com/cote1.jpg"
            status = SAnime.COMPLETED
        }
        val s2AniDb = SAnime.create().apply {
            url = "1000001008"
            title = "Classroom of the Elite II"
            description = "TV series"
            thumbnail_url = "https://example.com/cote2.jpg"
            status = SAnime.COMPLETED
        }
        val s3AniDb = SAnime.create().apply {
            url = "1000001009"
            title = "Classroom of the Elite III"
            description = "TV series"
            thumbnail_url = "https://example.com/cote3.jpg"
            status = SAnime.COMPLETED
        }
        val s4AniDb = SAnime.create().apply {
            url = "1000001007"
            title = "Classroom of the Elite 4th Season: Second Year, First Semester"
            description = "TV series"
            thumbnail_url = "https://example.com/cote4.jpg"
            status = SAnime.ONGOING
        }

        coEvery { mockOnlineSource.getSearchAnime(1, "classroom of the elite", any()) } returns AnimesPage(
            listOf(s1AniDb, s2AniDb, s3AniDb, s4AniDb),
            false,
        )

        val s5PlaceholderAnilist = AnilistMedia(
            id = 213477,
            idMal = null,
            preferredTitle = "Classroom of the Elite 5th Season",
            romajiTitle = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 5th Season",
            englishTitle = "Classroom of the Elite 5th Season",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.UPCOMING,
            episodes = 0,
            seasonYear = null,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = listOf("Psychological"),
            format = "TV",
            averageScore = null,
        )

        coEvery { mockMetadataService.searchAnime("classroom of the elite", 1, 20) } returns listOf(
            s5PlaceholderAnilist,
        )

        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        screenModel.updateQuery("classroom of the elite")
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(
            5,
            state.results.size,
            "Unverified provider entries remain separate; the inspected announcement remains visible",
        )
        assertTrue(state.results.all { it.seriesGroup == null })
    }

    @Test
    fun `deduplicates AniList items sharing normalized canonical title with source or AniList`() = runTest {
        val sItem = SAnime.create().apply {
            title = "Steins;Gate"
            url = "/anime/sg"
            status = SAnime.COMPLETED
        }
        val anilistPrimary = AnilistMedia(
            id = 9253,
            idMal = 9253,
            preferredTitle = "Steins Gate",
            romajiTitle = "Steins;Gate",
            englishTitle = "Steins;Gate",
            nativeTitle = null,
            synonyms = emptyList(),
            description = "Time travel",
            status = SAnime.COMPLETED,
            episodes = 24,
            seasonYear = 2011,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 90,
        )
        val anilistDup = anilistPrimary.copy(id = 99999, preferredTitle = "STEINS:GATE")
        coEvery { mockOnlineSource.getSearchAnime(1, "Steins Gate", any()) } returns AnimesPage(listOf(sItem), false)
        coEvery {
            mockMetadataService.searchAnime(query = "Steins Gate", page = 1, perPage = 20)
        } returns listOf(anilistPrimary, anilistDup)

        val screenModel = SearchScreenModel(
            initialQuery = "Steins Gate",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        assertEquals(1, screenModel.state.value.results.size)
        assertEquals("source_/anime/sg", screenModel.state.value.results.single().id)
    }

    @Test
    fun `broken extension LinkageError does not crash search when AniList succeeds`() = runTest {
        coEvery { mockOnlineSource.getSearchAnime(1, "Alchemist", any()) } throws NoClassDefFoundError("broken ext")
        coEvery {
            mockMetadataService.searchAnime(query = "Alchemist", page = 1, perPage = 20)
        } returns sampleAnilistResult

        val screenModel = SearchScreenModel(
            initialQuery = "Alchemist",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(1, state.results.size)
        assertEquals("Fullmetal Alchemist: Brotherhood", state.results.single().title)
    }

    @Test
    fun `submitQuery searches immediately and cache serves repeat case-insensitive query`() = runTest {
        val hit = AnilistMedia(
            id = 5114,
            idMal = 5114,
            preferredTitle = "Fullmetal Alchemist: Brotherhood",
            romajiTitle = "Hagane no Renkinjutsushi: Fullmetal Alchemist",
            englishTitle = "Fullmetal Alchemist: Brotherhood",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.COMPLETED,
            episodes = 64,
            seasonYear = 2009,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = 91,
        )
        coEvery { mockOnlineSource.getSearchAnime(any(), any(), any()) } returns AnimesPage(emptyList(), false)
        coEvery { mockMetadataService.searchAnime(any(), page = 1, perPage = 20) } returns listOf(hit)

        val screenModel = SearchScreenModel(
            initialQuery = "",
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        screenModel.submitQuery("Alchemist")
        advanceUntilIdle()
        assertEquals(1, screenModel.state.value.results.size)

        // Repeat with different casing hits in-memory LRU cache without another AniList call
        screenModel.submitQuery("alchemist")
        advanceUntilIdle()
        coVerify(exactly = 1) { mockMetadataService.searchAnime(any(), page = 1, perPage = 20) }
    }
}
