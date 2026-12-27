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
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.toDomain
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
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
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
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.get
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
    private val mockOnlineSource = mockk<AnimeHttpSource>(relaxed = true)
    private val mockRecommendationPreferences = mockk<RecommendationPreferences>(relaxed = true)
    private val mockDismissedPreference = mockk<Preference<Set<String>>>(relaxed = true)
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
        uy.kohesive.injekt.Injekt.addSingleton<
            eu.kanade.tachiyomi.metadata.anilist
                .AnilistMetadataService,
            >(mockMetadataService)
        uy.kohesive.injekt.Injekt.addSingleton<
            tachiyomi.domain.source.anime.service
                .AnimeSourceManager,
            >(mockSourceManager)
        eu.kanade.tachiyomi.ui.discovery.CandidateCatalogRepository.SHARED_INSTANCE.clear()
        every { mockContext.packageName } returns "eu.kanade.tachiyomi"
        every { mockGetAnimeHistory.subscribe("") } returns flowOf(emptyList())
        coEvery { mockGetAnimeHistory.await(any()) } returns emptyList()
        coEvery { mockGetLibraryAnime.await() } returns emptyList()
        coEvery { mockGetEpisode.await(any()) } returns null
        every { mockSourceManager.getOnlineSources() } returns listOf(mockOnlineSource)
        every { mockSourceManager.get(any()) } returns mockOnlineSource
        every { mockMetadataService.clearCache() } returns Unit
        coEvery {
            mockOnlineSource
                .getPopularAnime(any())
        } throws RuntimeException("Online source offline in fallback tests")
        coEvery { mockOnlineSource.getLatestUpdates(any()) } returns AnimesPage(emptyList(), false)

        every { mockRecommendationPreferences.dismissedAnimeIds() } returns mockDismissedPreference
        every { mockDismissedPreference.get() } returns emptySet()
        every { mockDismissedPreference.changes() } returns flowOf(emptySet())
        every { mockRecommendationPreferences.dismissAnime(any(), any()) } returns Unit
        every { mockRecommendationPreferences.dismissAnime(any()) } returns Unit
        every { mockRecommendationPreferences.clearDismissedAnime() } returns Unit
        Injekt.addSingleton<RecommendationPreferences>(mockRecommendationPreferences)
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

        coEvery { mockOnlineSource.getPopularAnime(1) } returns AnimesPage(
            listOf(sFeatured, sSpotlight, sPopular, sTrending),
            false,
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
        assertEquals("source_1000004979", state.heroItem?.id)

        assertEquals(4, state.spotlight.size)
        assertEquals("Bleach TYBW", state.spotlight[1].title)

        assertEquals(4, state.popular.size)
        assertEquals("Frieren", state.popular[2].title)

        // AniList was NOT called because online primary succeeded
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
        coEvery { mockOnlineSource.getPopularAnime(1) } returns AnimesPage(listOf(sAnime), false)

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
        coEvery { mockOnlineSource.getPopularAnime(any()) } throws RuntimeException("Online catalog error")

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
        coEvery { mockOnlineSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)

        val localAnime = mockk<Anime>(relaxed = true)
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
        coEvery { mockOnlineSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)

        val localAnime = mockk<Anime>(relaxed = true)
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
        coEvery { mockOnlineSource.getPopularAnime(any()) } returns AnimesPage(emptyList(), false)
        coEvery { mockOnlineSource.getFilterList() } returns mockk(relaxed = true)
        coEvery { mockOnlineSource.getSearchAnime(1, "Unknown Anime", any()) } returns AnimesPage(emptyList(), false)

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

        val localAnime = mockk<Anime>(relaxed = true)
        every { localAnime.id } returns 777L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

        screenModel.playOrResolveAnime(item, mockContext, mockNavigator)
        advanceUntilIdle()

        // Should resolve directly to AnimeScreen backed by AniDB without any fuzzy title search
        coVerify(exactly = 0) { mockOnlineSource.getSearchAnime(any(), any(), any()) }
        coVerify(exactly = 1) { mockNetworkToLocalAnime.await(match { it.url == "1000004979" }) }
        val screenSlot = slot<AnimeScreen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertNotNull(screenSlot.captured)
        assertTrue(screenSlot.captured.fromSource)
    }

    @Test
    fun `dismissRecommendation immediately removes item from recommended list and persists to preferences`() = runTest {
        val mockPref = mockk<Preference<Set<String>>>(relaxed = true)
        every { mockPref.get() } returns emptySet()
        val mockRecPrefs = mockk<RecommendationPreferences>(relaxed = true)
        every { mockRecPrefs.dismissedAnimeIds() } returns mockPref

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecPrefs,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item1 = HomeMediaItem(
            id = "anidb_1001",
            title = "Recommendation 1",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
            explanation = "Because you like Fantasy",
        )
        val item2 = HomeMediaItem(
            id = "anidb_1002",
            title = "Recommendation 2",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
            explanation = "Popular in 2026",
        )

        // Prepopulate recommended list
        screenModel.setRecommendedForTest(listOf(item1, item2))
        assertEquals(2, screenModel.state.value.recommended.size)
        assertEquals("Because you like Fantasy", screenModel.state.value.recommended[0].explanation)

        // Dismiss item 1
        screenModel.dismissRecommendation(item1)
        advanceUntilIdle()

        // 1. Immediately removed from UI state
        assertEquals(1, screenModel.state.value.recommended.size)
        assertEquals("anidb_1002", screenModel.state.value.recommended[0].id)

        // 2. Persisted via preferences with title token
        verify(exactly = 1) { mockRecPrefs.dismissAnime("anidb_1001", "Recommendation 1") }
    }

    @Test
    fun `M7C-01 pull-to-refresh clears cache, sets isRefreshing, reloads Home data and recomputes recommendations`() =
        runTest {
            val sFeatured = SAnime.create().apply {
                title = "Refreshed Hero"
                url = "1000009999"
                status = SAnime.ONGOING
            }
            val sPopular = SAnime.create().apply {
                title = "Refreshed Popular"
                url = "1000008888"
                status = SAnime.COMPLETED
            }
            coEvery { mockOnlineSource.getPopularAnime(1) } returns AnimesPage(
                listOf(sFeatured, sPopular),
                false,
            )

            val screenModel = HomeScreenModel(
                anilistMetadataService = mockMetadataService,
                sourceManager = mockSourceManager,
                networkToLocalAnime = mockNetworkToLocalAnime,
                getAnimeHistory = mockGetAnimeHistory,
                getLibraryAnime = mockGetLibraryAnime,
                getEpisode = mockGetEpisode,
                recommendationPreferences = mockRecommendationPreferences,
                ioDispatcher = testDispatcher,
                scope = this,
            )
            advanceUntilIdle()

            // Trigger pull-to-refresh
            screenModel.loadData(refresh = true)
            advanceUntilIdle()

            // Verify caches cleared on refresh
            verify(atLeast = 1) { mockMetadataService.clearCache() }

            val state = screenModel.state.value
            assertFalse(state.isLoading)
            assertFalse(state.isRefreshing)
            assertEquals("Refreshed Hero", state.heroItem?.title)
            assertEquals(2, state.popular.size)
            assertEquals("Refreshed Popular", state.popular[1].title)
        }

    @Test
    fun `M7C-02 pull-to-refresh preserves existing content on error and stops isRefreshing`() = runTest {
        val sFeatured = SAnime.create().apply {
            title = "Initial Content"
            url = "1000001111"
        }
        coEvery { mockOnlineSource.getPopularAnime(1) } returns AnimesPage(
            listOf(sFeatured),
            false,
        )

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        assertEquals("Initial Content", screenModel.state.value.heroItem?.title)

        // Make subsequent feed fail during refresh
        coEvery { mockOnlineSource.getPopularAnime(any()) } throws IOException("Network timeout")
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } throws IOException("AniList down")

        screenModel.loadData(refresh = true)
        advanceUntilIdle()

        val state = screenModel.state.value
        // isRefreshing must stop
        assertFalse(state.isRefreshing)
        // Existing content preserved
        assertEquals("Initial Content", state.heroItem?.title)
        // Error reported
        assertNotNull(state.error)
    }

    @Test
    fun `M7C-03 new HomeScreenModel instance reads persisted dismissals and excludes candidate`() = runTest {
        val mockPref = mockk<Preference<Set<String>>>(relaxed = true)
        // Simulate persisted dismissal of "Refreshed Candidate" via canonical tokens
        every { mockPref.get() } returns setOf("anidb_1000007777", "title:refreshedcandidate")
        every { mockPref.changes() } returns flowOf(setOf("anidb_1000007777", "title:refreshedcandidate"))
        val mockRecPrefs = mockk<RecommendationPreferences>(relaxed = true)
        every { mockRecPrefs.dismissedAnimeIds() } returns mockPref

        val sCandidate1 = SAnime.create().apply {
            title = "Refreshed Candidate"
            url = "1000007777"
            genre = "Action"
        }
        val sCandidate2 = SAnime.create().apply {
            title = "Eligible Candidate"
            url = "1000008888"
            genre = "Action"
        }

        coEvery { mockOnlineSource.getPopularAnime(1) } returns AnimesPage(
            listOf(sCandidate1, sCandidate2),
            false,
        )

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecPrefs,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val recommended = screenModel.state.value.recommended
        // Dismissed candidate must be excluded
        assertTrue(recommended.none { it.id == "anidb_1000007777" || it.title == "Refreshed Candidate" })
        assertTrue(recommended.any { it.title == "Eligible Candidate" })
    }

    @Test
    fun `M7C-04 observeDismissals automatically filters recommended list when preference changes`() = runTest {
        val dismissFlow = kotlinx.coroutines.flow.MutableSharedFlow<Set<String>>(replay = 1)
        dismissFlow.emit(emptySet())

        val mockPref = mockk<Preference<Set<String>>>(relaxed = true)
        every { mockPref.get() } returns emptySet()
        every { mockPref.changes() } returns dismissFlow
        val mockRecPrefs = mockk<RecommendationPreferences>(relaxed = true)
        every { mockRecPrefs.dismissedAnimeIds() } returns mockPref

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecPrefs,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item1 = HomeMediaItem(
            id = "anidb_1000005555",
            title = "Title To Dismiss",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )
        val item2 = HomeMediaItem(
            id = "anidb_1000006666",
            title = "Title To Keep",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )
        screenModel.setRecommendedForTest(listOf(item1, item2))
        assertEquals(2, screenModel.state.value.recommended.size)

        // Preference changes externally (e.g. from Settings or another process)
        dismissFlow.emit(setOf("title:titletodismiss"))
        advanceUntilIdle()

        // Recommended list automatically updated without full reload
        val updated = screenModel.state.value.recommended
        assertEquals(1, updated.size)
        assertEquals("Title To Keep", updated[0].title)

        coroutineContext.cancelChildren()
    }

    @Test
    fun `M7C-05 concurrent refresh requests cancel previous in-flight job safely without state corruption`() = runTest {
        coEvery { mockOnlineSource.getPopularAnime(any()) } returns AnimesPage(
            emptyList(),
            false,
        )

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )

        // Multiple rapid refresh triggers
        screenModel.loadData(refresh = true)
        screenModel.loadData(refresh = true)
        screenModel.loadData(refresh = true)
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isRefreshing)
        assertFalse(state.isLoading)
    }

    @Test
    fun `M7C-06 clearRecommendationFeedback resets preferences and triggers reload`() = runTest {
        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        screenModel.clearRecommendationFeedback(null)
        advanceUntilIdle()

        verify(atLeast = 1) { mockRecommendationPreferences.clearDismissedAnime() }
    }

    @Test
    fun `M7C-07 persistence failure during dismissal does not crash and keeps in-memory state responsive`() = runTest {
        every {
            mockRecommendationPreferences.dismissAnime(
                any(),
                any(),
            )
        } throws RuntimeException("Disk full / SharedPreferences error")

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val item = HomeMediaItem(
            id = "anidb_999",
            title = "Resilient Item",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = null,
            year = null,
            status = null,
        )
        screenModel.setRecommendedForTest(listOf(item))

        // Must not throw an unhandled exception
        screenModel.dismissRecommendation(item, null)
        advanceUntilIdle()

        // UI state is still immediately responsive and removes the item
        assertEquals(0, screenModel.state.value.recommended.size)
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M24B-01 returning users receive personalized recommendations on initial Home loading with synchronized history`() = runTest {
        val profile = RecommendationTestProfiles.profileA
        every { mockGetAnimeHistory.subscribe("") } returns flowOf(profile.history)
        coEvery { mockGetLibraryAnime.await() } returns profile.library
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
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertTrue(
            state.isPersonalizedRecommendation,
            "Returning user with history must produce personalized recommendations on cold start",
        )
        assertTrue(state.recommended.isNotEmpty(), "Personalized recommendations must not be empty")
    }

    @Test
    fun `M24B-02 cold-start users receive baseline recommendations when history is empty`() = runTest {
        every { mockGetAnimeHistory.subscribe("") } returns flowOf(emptyList())
        coEvery { mockGetLibraryAnime.await() } returns emptyList()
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
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertFalse(
            state.isPersonalizedRecommendation,
            "Cold-start user without history must produce baseline unpersonalized recommendations",
        )
        assertTrue(state.recommended.isNotEmpty(), "Baseline recommendations must not be empty")
    }

    @Test
    fun `M24B-03 watch history changes trigger automatic recommendation refresh with updated candidates`() = runTest {
        val historyFlow = kotlinx.coroutines.flow.MutableSharedFlow<List<AnimeHistoryWithRelations>>(replay = 1)
        val initialHistory = RecommendationTestProfiles.profileA.history.take(1)
        historyFlow.emit(initialHistory)

        every { mockGetAnimeHistory.subscribe("") } returns historyFlow
        coEvery { mockGetLibraryAnime.await() } returns RecommendationTestProfiles.profileA.library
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
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val initialRecs = screenModel.state.value.recommended
        assertTrue(initialRecs.isNotEmpty())
        assertTrue(screenModel.state.value.isPersonalizedRecommendation)

        // User watches multiple additional anime episodes, history flow emits updated activity
        val fullHistory = RecommendationTestProfiles.profileA.history
        historyFlow.emit(fullHistory)
        advanceUntilIdle()

        // Recommendations automatically re-evaluate in background with updated history
        val updatedRecs = screenModel.state.value.recommended
        assertTrue(updatedRecs.isNotEmpty())
        assertTrue(screenModel.state.value.isPersonalizedRecommendation)

        coroutineContext.cancelChildren()
    }

    @Test
    fun `M24B-04 concurrent refresh requests use generation counter and do not overwrite newer results`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns samplePopular
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        val candidate1 = HomeMediaItem(
            id = "gen_1",
            title = "First Generation Title",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = "9.0",
            format = "TV",
            year = "2024",
            status = "Ongoing",
        )
        val candidate2 = HomeMediaItem(
            id = "gen_2",
            title = "Second Generation Title",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = "9.5",
            format = "TV",
            year = "2024",
            status = "Ongoing",
        )

        // Rapid concurrent refresh calls: generation 2 supersedes generation 1
        screenModel.refreshRecommendations(
            candidates = listOf(candidate1),
            history = emptyList(),
        )
        screenModel.refreshRecommendations(
            candidates = listOf(candidate2),
            history = emptyList(),
        )
        advanceUntilIdle()

        val recommended = screenModel.state.value.recommended
        assertEquals(1, recommended.size)
        assertEquals("Second Generation Title", recommended[0].title)
    }

    @Test
    fun `M24B-05 manual pull to refresh forces fresh history synchronization and cache clearance`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns samplePopular
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()

        val screenModel = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
        )
        advanceUntilIdle()

        // Trigger manual pull-to-refresh
        screenModel.loadData(refresh = true)
        advanceUntilIdle()

        // Verify cache was cleared and state is refreshed
        verify(atLeast = 1) { mockMetadataService.clearCache() }
        assertFalse(screenModel.state.value.isRefreshing)
        assertFalse(screenModel.state.value.isLoading)
    }

    @Test
    fun `Returner Home feed uses the same canonical grouping as Search and Details`() = runTest {
        val json = Json { ignoreUnknownKeys = true }
        val media =
            json.parseToJsonElement(requireNotNull(javaClass.getResource("/milestone30-returner.json")).readText())
                .jsonObject.getValue("data").jsonObject.getValue("Page").jsonObject.getValue("media").jsonArray
                .map { json.decodeFromJsonElement<AnilistMediaDto>(it).toDomain() }
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns media
        val model = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            ioDispatcher = testDispatcher,
            scope =
            this,
        )
        advanceUntilIdle()
        val trending = model.state.value.trending
        assertEquals(2, trending.size)
        val ids = trending.map { it.anilistId }.toSet()
        assertEquals(setOf(163142, 172192), ids)
        assertEquals(2, trending.distinctBy { it.anilistId }.size)
        assertTrue(trending.all { it.seriesGroup == null })
    }

    @Test
    fun `feedback changes refresh Home recommendations and neutral restores eligibility`() = runTest {
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns (sampleTrending + samplePopular)
        val feedback =
            eu.kanade.domain.feedback.FeedbackRepository(tachiyomi.core.common.preference.InMemoryPreferenceStore())
        feedback.selectAccount("00000000-0000-0000-0000-000000000001")
        val model = HomeScreenModel(
            anilistMetadataService = mockMetadataService, sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime, getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime, getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences, ioDispatcher = testDispatcher,
            scope = this, feedbackRepository = feedback,
        )
        advanceUntilIdle()
        val chosen = model.state.value.recommended.first()
        val target = eu.kanade.domain.feedback.FeedbackTarget.anime(chosen)!!
        feedback.toggle(target, eu.kanade.domain.feedback.Reaction.DISLIKE)
        advanceUntilIdle()
        assertFalse(
            model.state.value.recommended
                .any { eu.kanade.domain.feedback.FeedbackTarget.anime(it)?.animeKey == target.animeKey },
        )
        feedback.toggle(target, eu.kanade.domain.feedback.Reaction.DISLIKE)
        advanceUntilIdle()
        assertTrue(
            model.state.value.recommended
                .any { eu.kanade.domain.feedback.FeedbackTarget.anime(it)?.animeKey == target.animeKey },
        )
        coroutineContext.cancelChildren()
    }

    @Test
    fun `continue watching dismissal hides entry persists and reappears on newer watch`() = runTest {
        val prefStore = tachiyomi.core.common.preference.InMemoryPreferenceStore()
        val basePrefs = eu.kanade.domain.base.BasePreferences(mockContext, prefStore)
        val historyFlow = kotlinx.coroutines.flow.MutableStateFlow(
            listOf(
                AnimeHistoryWithRelations(
                    id = 1L,
                    episodeId = 10L,
                    animeId = 100L,
                    title = "Cowboy Bebop",
                    episodeNumber = 1.0,
                    seenAt = Date(1_000L),
                    coverData = mockk(relaxed = true),
                ),
            ),
        )
        every { mockGetAnimeHistory.subscribe("") } returns historyFlow
        coEvery { mockGetEpisode.await(10L) } returns Episode.create().copy(
            id = 10L,
            animeId = 100L,
            lastSecondSeen = 115_000L,
            totalSeconds = 1_430_000L,
        )
        coEvery { mockMetadataService.getCuratedAnime(any(), any(), any()) } returns emptyList()

        val model = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
            basePreferences = basePrefs,
        )
        advanceUntilIdle()
        assertEquals(1, model.state.value.continueWatching.size)

        val item = model.state.value.continueWatching.single()
        model.dismissContinueWatching(item)
        advanceUntilIdle()
        assertTrue(model.state.value.continueWatching.isEmpty())

        // Recreate model against same preference store to confirm persistence across restarts.
        val restarted = HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            networkToLocalAnime = mockNetworkToLocalAnime,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = this,
            basePreferences = eu.kanade.domain.base.BasePreferences(mockContext, prefStore),
        )
        advanceUntilIdle()
        assertTrue(restarted.state.value.continueWatching.isEmpty())

        // Newer seenAt after dismissal brings the item back automatically.
        val futureSeenAt = System.currentTimeMillis() + 60_000L
        historyFlow.value = listOf(
            historyFlow.value.single().copy(seenAt = Date(futureSeenAt)),
        )
        advanceUntilIdle()
        assertEquals(1, restarted.state.value.continueWatching.size)
        assertEquals(100L, restarted.state.value.continueWatching.single().animeId)

        coroutineContext.cancelChildren()
    }

    @Test
    fun `continue reading dismissal hides entry persists and reappears on newer read`() = runTest {
        val prefStore = tachiyomi.core.common.preference.InMemoryPreferenceStore()
        val basePrefs = eu.kanade.domain.base.BasePreferences(mockContext, prefStore)
        runCatching { Injekt.get<eu.kanade.domain.source.service.SourcePreferences>() }
            .onFailure { Injekt.addSingleton(eu.kanade.domain.source.service.SourcePreferences(prefStore)) }
        val manga = tachiyomi.domain.entries.manga.model.Manga.create().copy(
            id = 50L,
            source = 1L,
            title = "Monster",
        )
        val chapter = tachiyomi.domain.items.chapter.model.Chapter.create().copy(
            id = 500L,
            mangaId = 50L,
            name = "Ch. 1",
            chapterNumber = 1.0,
            lastPageRead = 4L,
            read = false,
        )
        val historyFlow = kotlinx.coroutines.flow.MutableStateFlow(
            listOf(
                tachiyomi.domain.history.manga.model.MangaHistoryWithRelations(
                    id = 1L,
                    chapterId = 500L,
                    mangaId = 50L,
                    title = "Monster",
                    chapterNumber = 1.0,
                    readAt = Date(1_000L),
                    readDuration = 100L,
                    coverData = mockk(relaxed = true),
                ),
            ),
        )
        val getMangaHistory = mockk<tachiyomi.domain.history.manga.interactor.GetMangaHistory> {
            every { subscribe("") } returns historyFlow
        }
        val getManga = mockk<tachiyomi.domain.entries.manga.interactor.GetManga> {
            coEvery { await(50L) } returns manga
        }
        val getChapter = mockk<tachiyomi.domain.items.chapter.interactor.GetChapter> {
            coEvery { await(500L) } returns chapter
        }
        val sourceManager = mockk<tachiyomi.domain.source.manga.service.MangaSourceManager>(relaxed = true) {
            every { getOrStub(any()) } returns tachiyomi.domain.source.manga.model.StubMangaSource(1L, "Test", "en")
        }
        val model = MangaHomeScreenModel(
            getMangaHistory = getMangaHistory,
            getNextChapters = mockk(relaxed = true),
            getChapter = getChapter,
            getManga = getManga,
            sourceManager = sourceManager,
            basePreferences = basePrefs,
        )

        val initial = model.buildContinueReading(historyFlow.value)
        assertEquals(1, initial.size)

        val dismissedAt = 5_000L
        eu.kanade.domain.base.BasePreferences.recordDismissedTimestamp(
            basePrefs.dismissedContinueReading(),
            id = 50L,
            dismissedAtUtcMs = dismissedAt,
        )
        val dismissedMap = eu.kanade.domain.base.BasePreferences.decodeDismissedTimestamps(
            basePrefs.dismissedContinueReading().get(),
        )
        assertTrue(model.buildContinueReading(historyFlow.value, dismissedMap).isEmpty())

        val rereadRows = listOf(historyFlow.value.single().copy(readAt = Date(dismissedAt + 1_000L)))
        assertEquals(1, model.buildContinueReading(rereadRows, dismissedMap).size)
    }

    @Test
    fun `dismissed continue map caps at 200 most recent entries`() {
        val rawMap = (1L..250L).associateWith { it * 10L }
        val encoded = eu.kanade.domain.base.BasePreferences.encodeDismissedTimestamps(rawMap)
        val decoded = eu.kanade.domain.base.BasePreferences.decodeDismissedTimestamps(encoded)

        assertEquals(eu.kanade.domain.base.BasePreferences.MAX_DISMISSED_CONTINUE_ENTRIES, decoded.size)
        assertFalse(1L in decoded)
        assertFalse(50L in decoded)
        assertTrue(51L in decoded)
        assertTrue(250L in decoded)
        assertEquals(2_500L, decoded[250L])
    }
}
