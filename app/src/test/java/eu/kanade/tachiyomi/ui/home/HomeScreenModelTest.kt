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

package eu.kanade.tachiyomi.ui.home

import android.content.Context
import android.content.Intent
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbHomeFeed
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbSource
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.search.SearchTab
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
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
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.io.IOException
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class HomeScreenModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourceManager = mockk<AnimeSourceManager>()
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>()
    private val mockGetAnimeHistory = mockk<GetAnimeHistory>()
    private val mockGetLibraryAnime = mockk<GetLibraryAnime>()
    private val mockGetEpisode = mockk<GetEpisode>()
    private val mockAniDbSource = mockk<AniDbSource>()
    private val mockNavigator = mockk<Navigator>(relaxed = true)
    private val mockContext = mockk<Context>(relaxed = true)

    private val sampleTrending = listOf(
        AnilistMedia(
            id = 1,
            idMal = 1,
            preferredTitle = "Cowboy Bebop",
            romajiTitle = "Cowboy Bebop",
            englishTitle = "Cowboy Bebop",
            nativeTitle = "カウボーイビバップ",
            synonyms = emptyList(),
            description = "Space western",
            status = SAnime.COMPLETED,
            episodes = 26,
            seasonYear = 1998,
            coverImageUrl = "https://example.com/cover1.jpg",
            bannerImageUrl = "https://example.com/banner1.jpg",
            genres = listOf("Action", "Sci-Fi"),
            format = "TV",
            averageScore = 89,
        ),
        AnilistMedia(
            id = 3,
            idMal = 3,
            preferredTitle = "Trigun",
            romajiTitle = "Trigun",
            englishTitle = "Trigun",
            nativeTitle = "トライガン",
            synonyms = emptyList(),
            description = "Vash the Stampede",
            status = SAnime.COMPLETED,
            episodes = 26,
            seasonYear = 1998,
            coverImageUrl = "https://example.com/cover3.jpg",
            bannerImageUrl = "https://example.com/banner3.jpg",
            genres = listOf("Action", "Comedy"),
            format = "TV",
            averageScore = 82,
        ),
    )

    private val samplePopular = listOf(
        AnilistMedia(
            id = 2,
            idMal = 2,
            preferredTitle = "Attack on Titan",
            romajiTitle = "Shingeki no Kyojin",
            englishTitle = "Attack on Titan",
            nativeTitle = "進撃の巨人",
            synonyms = emptyList(),
            description = "Titans attack humanity",
            status = SAnime.COMPLETED,
            episodes = 25,
            seasonYear = 2013,
            coverImageUrl = "https://example.com/cover2.jpg",
            bannerImageUrl = "https://example.com/banner2.jpg",
            genres = listOf("Action", "Drama"),
            format = "TV",
            averageScore = 90,
        ),
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        every { mockContext.packageName } returns "eu.kanade.tachiyomi"
        every { mockGetAnimeHistory.subscribe("") } returns flowOf(emptyList())
        coEvery { mockGetAnimeHistory.await(any()) } returns emptyList()
        coEvery { mockGetLibraryAnime.await() } returns emptyList()
        every { mockSourceManager.get(AniDbSource.ID) } returns mockAniDbSource
        coEvery { mockAniDbSource.getHomeFeed(any()) } throws RuntimeException("AniDB feed offline in fallback tests")
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial load sets state with hero and curated feeds when AniDB primary succeeds`() = runTest {
        val sFeatured = SAnime.create().apply {
            title = "Steel Ball Run"
            url = "1000004979"
            thumbnail_url = "https://example.com/sbr.jpg"
            status = SAnime.ONGOING
        }
        val sSpotlight = SAnime.create().apply {
            title = "Bleach TYBW"
            url = "1000006378"
            thumbnail_url = "https://example.com/bleach.jpg"
            status = SAnime.ONGOING
        }
        val sPopular = SAnime.create().apply {
            title = "Frieren"
            url = "1000000042"
            thumbnail_url = "https://example.com/frieren.jpg"
            status = SAnime.COMPLETED
        }
        val sTrending = SAnime.create().apply {
            title = "Chainsaw Man"
            url = "1000006550"
            thumbnail_url = "https://example.com/csm.jpg"
            status = SAnime.COMPLETED
        }

        coEvery { mockAniDbSource.getHomeFeed(any()) } returns AniDbHomeFeed(
            featured = sFeatured,
            spotlight = listOf(sSpotlight),
            trending = listOf(sTrending),
            popular = listOf(sPopular),
            topAiring = emptyList(),
        )

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.error)

        assertNotNull(state.heroItem)
        assertEquals("Steel Ball Run", state.heroItem?.title)
        assertEquals("anidb_1000004979", state.heroItem?.id)

        assertEquals(1, state.spotlight.size)
        assertEquals("Bleach TYBW", state.spotlight[0].title)

        assertEquals(1, state.trending.size)
        assertEquals("Chainsaw Man", state.trending[0].title)

        assertEquals(1, state.popular.size)
        assertEquals("Frieren", state.popular[0].title)

        // AniList was NOT called because AniDB primary succeeded
        coVerify(exactly = 0) { mockMetadataService.getCuratedAnime(any(), any(), any()) }
    }

    @Test
    fun `initial load sets state with hero and curated feeds when AniList succeeds`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns samplePopular
        coEvery { mockMetadataService.getCuratedAnime(listOf("START_DATE_DESC"), 1, 15) } returns emptyList()
        coEvery { mockMetadataService.getCuratedAnime(listOf("SCORE_DESC"), 1, 15) } returns emptyList()

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.error)

        assertNotNull(state.heroItem)
        assertEquals("Cowboy Bebop", state.heroItem?.title)
        assertEquals(2, state.trending.size)
        assertEquals("Cowboy Bebop", state.trending[0].title)
        assertEquals(1, state.popular.size)
        assertEquals("Attack on Titan", state.popular[0].title)

        // Multi-item spotlight carousel populated
        assertTrue(state.spotlight.size >= 2)
        assertEquals("Cowboy Bebop", state.spotlight[0].title)
    }

    @Test
    fun `spotlight carousel deduplicates candidates by title and ID`() = runTest {
        val duplicates = listOf(
            sampleTrending[0],
            sampleTrending[0], // exact duplicate
            sampleTrending[0].copy(id = 999, preferredTitle = "Cowboy Bebop"), // same title, different ID
        )

        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns duplicates
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns emptyList()
        coEvery { mockMetadataService.getCuratedAnime(listOf("START_DATE_DESC"), 1, 15) } returns emptyList()
        coEvery { mockMetadataService.getCuratedAnime(listOf("SCORE_DESC"), 1, 15) } returns emptyList()

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(1, state.spotlight.size)
        assertEquals("Cowboy Bebop", state.spotlight[0].title)
    }

    @Test
    fun `AniList network error falls back to AniDB popular anime`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } throws IOException("No internet")

        val sAnime = SAnime.create().apply {
            title = "Steins;Gate"
            url = "/anime/steins-gate"
            thumbnail_url = "https://example.com/sg.jpg"
            status = SAnime.COMPLETED
        }
        coEvery { mockAniDbSource.getPopularAnime(1) } returns AnimesPage(listOf(sAnime), false)

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.error)

        assertEquals("Steins;Gate", state.heroItem?.title)
        assertEquals(1, state.popular.size)
        assertEquals("Steins;Gate", state.popular[0].title)
        assertEquals(1, state.spotlight.size)
    }

    @Test
    fun `AniList and AniDB both fail sets error message in state`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } throws IOException("AniList down")
        coEvery { mockAniDbSource.getPopularAnime(any()) } throws RuntimeException("AniDB catalog error")

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertNotNull(state.error)
        assertTrue(state.error!!.isNotBlank())
    }

    @Test
    fun `Continue watching history deduplicates anime by ID`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()

        val historyItem1 = mockk<AnimeHistoryWithRelations>()
        every { historyItem1.animeId } returns 101L
        every { historyItem1.title } returns "Frieren"
        every { historyItem1.coverData } returns mockk(relaxed = true)
        every { historyItem1.episodeNumber } returns 5.0
        every { historyItem1.episodeId } returns 501L

        val historyItem2 = mockk<AnimeHistoryWithRelations>()
        every { historyItem2.animeId } returns 101L // same animeId, earlier episode
        every { historyItem2.title } returns "Frieren"
        every { historyItem2.coverData } returns mockk(relaxed = true)
        every { historyItem2.episodeNumber } returns 4.0
        every { historyItem2.episodeId } returns 500L

        val mockEp501 = mockk<Episode>()
        every { mockEp501.totalSeconds } returns 1440L
        every { mockEp501.lastSecondSeen } returns 720L
        coEvery { mockGetEpisode.await(501L) } returns mockEp501

        every { mockGetAnimeHistory.subscribe("") } returns flowOf(listOf(historyItem1, historyItem2))

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)

        // Distinct by animeId means only 1 continue watching card
        assertEquals(1, state.continueWatching.size)
        assertEquals("Frieren", state.continueWatching[0].animeTitle)
        assertEquals(5.0, state.continueWatching[0].episodeNumber)
        assertEquals(0.5f, state.continueWatching[0].progressPercent, 0.01f)
    }

    @Test
    fun `playOrResolveAnime with existing watch history resumes in PlayerActivity`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()
        coEvery { mockAniDbSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)

        val localAnime = mockk<Anime>()
        every { localAnime.id } returns 55L
        every { localAnime.title } returns "Cowboy Bebop"

        val libAnime = mockk<LibraryAnime>()
        every { libAnime.anime } returns localAnime

        coEvery { mockGetLibraryAnime.await() } returns listOf(libAnime)

        val historyEntry = mockk<AnimeHistory>()
        every { historyEntry.episodeId } returns 999L
        every { historyEntry.seenAt } returns Date(1000L)
        coEvery { mockGetAnimeHistory.await(55L) } returns listOf(historyEntry)

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "1",
            title = "Cowboy Bebop",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
            localAnimeId = 55L,
        )

        mockkObject(PlayerActivity.Companion)
        val dummyIntent = mockk<Intent>(relaxed = true)
        every { PlayerActivity.newIntent(mockContext, 55L, 999L) } returns dummyIntent

        try {
            screenModel.playOrResolveAnime(item, mockContext, mockNavigator)
            advanceUntilIdle()

            // Context should launch player activity with anime 55 and episode 999
            coVerify(exactly = 1) { mockContext.startActivity(dummyIntent) }
        } finally {
            unmockkObject(PlayerActivity.Companion)
        }
    }

    @Test
    fun `playOrResolveAnime with no watch history opens AnimeScreen`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()
        coEvery { mockAniDbSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)

        val localAnime = mockk<Anime>()
        every { localAnime.id } returns 66L
        every { localAnime.title } returns "Trigun"

        val libAnime = mockk<LibraryAnime>()
        every { libAnime.anime } returns localAnime

        coEvery { mockGetLibraryAnime.await() } returns listOf(libAnime)
        coEvery { mockGetAnimeHistory.await(66L) } returns emptyList()

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "2",
            title = "Trigun",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
            localAnimeId = 66L,
        )

        screenModel.playOrResolveAnime(item, mockContext, mockNavigator)
        advanceUntilIdle()

        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
        assertFalse(screenSlot.captured.fromSource)
    }

    @Test
    fun `playOrResolveAnime with unresolvable anime falls back to SearchTab`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()
        coEvery { mockAniDbSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)
        coEvery { mockAniDbSource.getFilterList() } returns mockk(relaxed = true)
        coEvery { mockAniDbSource.getSearchAnime(1, "Unknown Anime", any()) } returns AnimesPage(emptyList(), false)

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "99",
            title = "Unknown Anime",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )

        screenModel.playOrResolveAnime(item, mockContext, mockNavigator)
        advanceUntilIdle()

        val tabSlot = slot<SearchTab>()
        coVerify(exactly = 1) { mockNavigator.push(capture(tabSlot)) }
        assertEquals("Unknown Anime", tabSlot.captured.initialQuery)
    }

    @Test
    fun `playOrResolveAnime with direct AniDB ID resolves immediately without network search`() = runTest {
        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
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

        val localAnime = mockk<Anime>()
        every { localAnime.id } returns 777L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        screenModel.playOrResolveAnime(item, mockContext, mockNavigator)
        advanceUntilIdle()

        // Should resolve directly to AnimeScreen backed by AniDB without any fuzzy title search
        coVerify(exactly = 0) { mockAniDbSource.getSearchAnime(any(), any(), any()) }
        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "1000004979" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
        assertTrue(screenSlot.captured.fromSource)
    }
}
