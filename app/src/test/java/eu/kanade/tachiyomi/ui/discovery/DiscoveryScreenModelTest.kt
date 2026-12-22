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

package eu.kanade.tachiyomi.ui.discovery

import android.content.Context
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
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
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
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
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DiscoveryScreenModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourceManager = mockk<AnimeSourceManager>()
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>()
    private val mockGetAnimeHistory = mockk<GetAnimeHistory>()
    private val mockGetLibraryAnime = mockk<GetLibraryAnime>()
    private val mockRecommendationPreferences = mockk<RecommendationPreferences>(relaxed = true)
    private val mockDismissedPreference = mockk<Preference<Set<String>>>(relaxed = true)
    private val mockNavigator = mockk<Navigator>(relaxed = true)
    private val mockContext = mockk<Context>(relaxed = true)
    private val mockOnlineSource = mockk<AnimeHttpSource>(relaxed = true)

    private lateinit var repository: CandidateCatalogRepository
    private lateinit var screenModel: DiscoveryScreenModel

    private val sampleTrendingMedia = listOf(
        AnilistMedia(
            id = 101,
            idMal = 101,
            preferredTitle = "Chainsaw Man",
            romajiTitle = "Chainsaw Man",
            englishTitle = "Chainsaw Man",
            nativeTitle = "チェンソーマン",
            synonyms = emptyList(),
            description = "Devils and hunters",
            status = SAnime.COMPLETED,
            averageScore = 86,
            episodes = 12,
            seasonYear = 2022,
            format = "TV",
            coverImageUrl = "https://example.com/csm.jpg",
            bannerImageUrl = "https://example.com/csm_banner.jpg",
            genres = listOf("Action", "Supernatural", "Gore"),
        ),
        AnilistMedia(
            id = 102,
            idMal = 102,
            preferredTitle = "Jujutsu Kaisen",
            romajiTitle = "Jujutsu Kaisen",
            englishTitle = "Jujutsu Kaisen",
            nativeTitle = "呪術廻戦",
            synonyms = emptyList(),
            description = "Curses and sorcerers",
            status = SAnime.COMPLETED,
            averageScore = 87,
            episodes = 24,
            seasonYear = 2020,
            format = "TV",
            coverImageUrl = "https://example.com/jjk.jpg",
            bannerImageUrl = "https://example.com/jjk_banner.jpg",
            genres = listOf("Action", "Supernatural"),
        ),
    )

    private val sampleGenreMedia = listOf(
        AnilistMedia(
            id = 201,
            idMal = 201,
            preferredTitle = "Kaguya-sama: Love is War",
            romajiTitle = "Kaguya-sama wa Kokurasetai",
            englishTitle = "Kaguya-sama: Love is War",
            nativeTitle = "かぐや様は告らせたい",
            synonyms = emptyList(),
            description = "Romantic mind games",
            status = SAnime.COMPLETED,
            averageScore = 88,
            episodes = 12,
            seasonYear = 2019,
            format = "TV",
            coverImageUrl = "https://example.com/kaguya.jpg",
            bannerImageUrl = null,
            genres = listOf("Comedy", "Romance", "Psychological"),
        ),
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(PlayerActivity)

        every { mockRecommendationPreferences.dismissedAnimeIds() } returns mockDismissedPreference
        every { mockDismissedPreference.get() } returns emptySet()
        coEvery { mockGetLibraryAnime.await() } returns emptyList()
        coEvery { mockGetAnimeHistory.await(any()) } returns emptyList()
        every { mockGetAnimeHistory.subscribe(any()) } returns flowOf(emptyList())
        every { mockSourceManager.getOnlineSources() } returns listOf(mockOnlineSource)
        every { mockSourceManager.get(any()) } returns mockOnlineSource

        coEvery {
            mockMetadataService.getCuratedAnime(any(), any(), any())
        } returns sampleTrendingMedia

        coEvery {
            mockMetadataService.getExploreAnime(any(), any(), any(), any(), any(), any())
        } returns sampleTrendingMedia

        repository = CandidateCatalogRepository(
            anilistMetadataService = mockMetadataService,
            sourceManager = mockSourceManager,
            ioDispatcher = testDispatcher,
        )
        repository.clear()

        screenModel = DiscoveryScreenModel(
            candidateCatalogRepository = repository,
            recommendationEngine = LocalAnimeRecommendationEngine(),
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            recommendationPreferences = mockRecommendationPreferences,
            seriesGrouper = AnimeSeriesGrouper(),
            networkToLocalAnime = mockNetworkToLocalAnime,
            sourceManager = mockSourceManager,
            ioDispatcher = testDispatcher,
            scope = kotlinx.coroutines.CoroutineScope(testDispatcher),
        )
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkObject(PlayerActivity)
        repository.clear()
    }

    @Test
    fun `M25-01 default state initializes with RECOMMENDED category and seeds candidates`() = runTest {
        val state = screenModel.state.value
        assertEquals(DiscoveryCategory.RECOMMENDED, state.selectedCategory)
        assertFalse(state.isLoading)
        assertTrue(state.items.isNotEmpty())
        assertTrue(repository.getCandidatesCount() > 0)
    }

    @Test
    fun `M25-02 selectCategory switches to TRENDING and POPULAR collections`() = runTest {
        screenModel.selectCategory(DiscoveryCategory.TRENDING)
        var state = screenModel.state.value
        assertEquals(DiscoveryCategory.TRENDING, state.selectedCategory)
        assertFalse(state.isLoading)
        assertTrue(state.items.isNotEmpty())

        screenModel.selectCategory(DiscoveryCategory.POPULAR)
        state = screenModel.state.value
        assertEquals(DiscoveryCategory.POPULAR, state.selectedCategory)
        assertFalse(state.isLoading)
        assertTrue(state.items.isNotEmpty())
    }

    @Test
    fun `M25-03 selectGenre fetches paginated genre candidates and updates state`() = runTest {
        coEvery {
            mockMetadataService.getExploreAnime(sort = any(), genre = "Romance", page = 1, perPage = 20)
        } returns sampleGenreMedia

        screenModel.selectCategory(DiscoveryCategory.GENRES)
        screenModel.selectGenre("Romance")

        val state = screenModel.state.value
        assertEquals(DiscoveryCategory.GENRES, state.selectedCategory)
        assertEquals("Romance", state.selectedGenre)
        assertFalse(state.isLoading)
        assertEquals(1, state.items.size)
        assertEquals("Kaguya-sama: Love is War", state.items.first().title)
    }

    @Test
    fun `M25-04 selectSeason queries seasonal candidates for selected season and year`() = runTest {
        coEvery {
            mockMetadataService.getExploreAnime(
                sort = listOf("POPULARITY_DESC"),
                season = "WINTER",
                seasonYear = 2026,
                page = 1,
                perPage = 20,
            )
        } returns sampleTrendingMedia

        screenModel.selectCategory(DiscoveryCategory.SEASONAL)
        screenModel.selectSeason(AnimeSeason.WINTER, 2026)

        val state = screenModel.state.value
        assertEquals(DiscoveryCategory.SEASONAL, state.selectedCategory)
        assertEquals(AnimeSeason.WINTER, state.selectedSeason)
        assertEquals(2026, state.selectedYear)
        assertFalse(state.isLoading)
        assertTrue(state.items.isNotEmpty())
    }

    @Test
    fun `M25-05 selectStudio filters catalog candidates matching verified studio metadata`() = runTest {
        val studioItems = listOf(
            HomeMediaItem(
                id = "1",
                title = "Attack on Titan Final Season",
                coverUrl = null,
                bannerUrl = null,
                description = "Titans",
                score = "89%",
                format = "TV",
                year = "2020",
                status = "Completed",
                studio = "MAPPA",
            ),
            HomeMediaItem(
                id = "2",
                title = "Demon Slayer",
                coverUrl = null,
                bannerUrl = null,
                description = "Demons",
                score = "88%",
                format = "TV",
                year = "2019",
                status = "Completed",
                studio = "ufotable",
            ),
        )
        repository.addCandidates(studioItems)

        screenModel.selectCategory(DiscoveryCategory.STUDIOS)
        screenModel.selectStudio("MAPPA")

        val state = screenModel.state.value
        assertEquals(DiscoveryCategory.STUDIOS, state.selectedCategory)
        assertEquals("MAPPA", state.selectedStudio)
        assertFalse(state.isLoading)
        assertEquals(1, state.items.size)
        assertEquals("Attack on Titan Final Season", state.items.first().title)
    }

    @Test
    fun `M25-06 selectCategory FRANCHISES displays catalog candidates without eager franchise grouping`() = runTest {
        val franchiseCandidates = listOf(
            HomeMediaItem(
                id = "a1",
                title = "Vinland Saga",
                coverUrl = null,
                bannerUrl = null,
                description = "Vikings",
                score = "88%",
                format = "TV",
                year = "2019",
                status = "Completed",
            ),
            HomeMediaItem(
                id = "a2",
                title = "Vinland Saga Season 2",
                coverUrl = null,
                bannerUrl = null,
                description = "Vikings season 2",
                score = "90%",
                format = "TV",
                year = "2023",
                status = "Completed",
            ),
        )
        repository.addCandidates(
            franchiseCandidates.map { item ->
                item.copy(relatedIds = franchiseCandidates.filterNot { it.id == item.id }.map { it.id })
            },
        )

        screenModel.selectCategory(DiscoveryCategory.FRANCHISES)

        val state = screenModel.state.value
        assertEquals(DiscoveryCategory.FRANCHISES, state.selectedCategory)
        assertFalse(state.isLoading)
        assertEquals(4, state.items.size)
        assertEquals(4, state.items.distinctBy { it.id }.size)
        assertTrue(state.items.any { it.title == "Vinland Saga" })
        assertTrue(state.items.any { it.title == "Vinland Saga Season 2" })
        assertTrue(state.items.any { it.title == "Chainsaw Man" })
        assertTrue(state.items.any { it.title == "Jujutsu Kaisen" })
        // Global franchise grouping must not be triggered eagerly during Browse/Discovery;
        // individual anime identities are preserved for on-demand grouping upon selection.
        assertTrue(state.items.all { it.seriesGroup == null })
        assertEquals(state.items, state.franchiseGroups)
    }

    @Test
    fun `M25-07 loadMore increments currentPage and appends unique items`() = runTest {
        val page2Media = listOf(
            AnilistMedia(
                id = 301,
                idMal = 301,
                preferredTitle = "Bleach: Thousand-Year Blood War",
                romajiTitle = "Bleach: Sennen Kessen-hen",
                englishTitle = "Bleach: Thousand-Year Blood War",
                nativeTitle = "BLEACH 千年血戦篇",
                synonyms = emptyList(),
                description = "Quincy war",
                status = SAnime.COMPLETED,
                averageScore = 90,
                episodes = 13,
                seasonYear = 2022,
                format = "TV",
                coverImageUrl = "https://example.com/bleach.jpg",
                bannerImageUrl = null,
                genres = listOf("Action", "Supernatural"),
            ),
        )
        coEvery {
            mockMetadataService.getCuratedAnime(sort = any(), page = 2, perPage = 20)
        } returns page2Media
        coEvery {
            mockMetadataService.getExploreAnime(sort = any(), page = 2, perPage = 20)
        } returns page2Media

        screenModel.selectCategory(DiscoveryCategory.TRENDING)
        val initialCount = screenModel.state.value.items.size

        screenModel.loadMore()

        val state = screenModel.state.value
        assertEquals(2, state.currentPage)
        assertEquals(initialCount + 1, state.items.size)
        assertTrue(state.items.any { it.title == "Bleach: Thousand-Year Blood War" })
    }

    @Test
    fun `M25-08 candidate catalog repository deduplicates by canonical identity and merges richer metadata`() =
        runTest {
            repository.clear()
            val itemA = HomeMediaItem(
                id = "anilist_1",
                anilistId = 16498,
                title = "Attack on Titan",
                coverUrl = "https://example.com/cover1.jpg",
                bannerUrl = null,
                description = null,
                score = "85%",
                format = "Anime",
                year = null,
                status = null,
                genres = listOf("Action"),
            )
            val itemB = HomeMediaItem(
                id = "animekai_aot",
                anilistId = 16498,
                title = "Attack on Titan!",
                coverUrl = "https://example.com/cover1.jpg",
                bannerUrl = "https://example.com/banner.jpg",
                description = "Humanity behind walls",
                score = null,
                format = "TV",
                year = "2013",
                status = "Completed",
                genres = listOf("Action", "Drama", "Fantasy"),
                studio = "Wit Studio",
            )

            repository.addCandidates(listOf(itemA, itemB))

            assertEquals(1, repository.getCandidatesCount())
            val merged = repository.getCandidates().first()
            assertEquals("Attack on Titan", merged.title)
            assertEquals("85%", merged.score)
            assertEquals("Humanity behind walls", merged.description)
            assertEquals("https://example.com/banner.jpg", merged.bannerUrl)
            assertEquals("Wit Studio", merged.studio)
            assertEquals(listOf("Action", "Drama", "Fantasy"), merged.genres)
        }

    @Test
    fun `M25-09 TTL query cache serves cached query without redundant network call`() = runTest {
        coEvery {
            mockMetadataService.getExploreAnime(sort = any(), genre = "Fantasy", page = 1, perPage = 20)
        } returns sampleGenreMedia

        val call1 = repository.fetchGenreCandidates("Fantasy", page = 1)
        val call2 = repository.fetchGenreCandidates("Fantasy", page = 1)

        assertEquals(call1.size, call2.size)
        // Verify only 1 network exploration call was made due to query cache
        coVerify(exactly = 1) {
            mockMetadataService.getExploreAnime(sort = any(), genre = "Fantasy", page = 1, perPage = 20)
        }
    }

    @Test
    fun `M25-10 network failure sets error state gracefully without crashing`() = runTest {
        coEvery {
            mockMetadataService.getExploreAnime(sort = any(), genre = "BrokenGenre", page = 1, perPage = 20)
        } throws IOException("Network unreachable")

        screenModel.selectCategory(DiscoveryCategory.GENRES)
        screenModel.selectGenre("BrokenGenre")

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertTrue(state.items.isEmpty())
        assertNotNull(state.error)
    }

    @Test
    fun `M25-11 playOrResolveAnime resumes directly to PlayerActivity for tracked history`() = runTest {
        val testItem = HomeMediaItem(
            id = "1",
            title = "Chainsaw Man",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = "TV",
            year = null,
            status = null,
            localAnimeId = 42L,
        )

        val historyItem = mockk<AnimeHistory>()
        every { historyItem.episodeId } returns 101L
        every { historyItem.seenAt } returns java.util.Date()
        coEvery { mockGetAnimeHistory.await(42L) } returns listOf(historyItem)

        val intentSlot = slot<android.content.Intent>()
        every { mockContext.startActivity(capture(intentSlot)) } returns Unit
        every { PlayerActivity.newIntent(mockContext, 42L, 101L) } returns mockk(relaxed = true)

        screenModel.playOrResolveAnime(testItem, mockContext, mockNavigator)

        coVerify { mockContext.startActivity(any()) }
    }

    @Test
    fun `M25-12 playOrResolveAnime resolves direct AnimeKai URL to AnimeScreen`() = runTest {
        val testItem = HomeMediaItem(
            id = "animekai_csm-direct-watch",
            title = "Chainsaw Man",
            coverUrl = "https://example.com/csm.jpg",
            bannerUrl = null,
            description = "Devils",
            score = null,
            format = "TV",
            year = null,
            status = null,
        )

        val mockLocalAnime = mockk<Anime>()
        every { mockLocalAnime.id } returns 999L
        coEvery { mockNetworkToLocalAnime.await(any()) } returns mockLocalAnime

        screenModel.playOrResolveAnime(testItem, mockContext, mockNavigator)

        val screenSlot = slot<cafe.adriel.voyager.core.screen.Screen>()
        coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
        assertTrue(screenSlot.captured is AnimeScreen)
    }

    @Test
    fun `M25-13 recommendation impressions are recorded for displayed Explore items`() = runTest {
        val engine = mockk<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>(relaxed = true)
        every {
            engine.recordRecommendationListGenerated(any(), any(), any(), any(), any(), any())
        } returns "req-discovery-1"

        val model = DiscoveryScreenModel(
            candidateCatalogRepository = repository,
            recommendationEngine = LocalAnimeRecommendationEngine(),
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            recommendationPreferences = mockRecommendationPreferences,
            seriesGrouper = AnimeSeriesGrouper(),
            networkToLocalAnime = mockNetworkToLocalAnime,
            sourceManager = mockSourceManager,
            ioDispatcher = testDispatcher,
            scope = kotlinx.coroutines.CoroutineScope(testDispatcher),
            ytieEngine = engine,
        )

        val state = model.state.value
        assertEquals(DiscoveryCategory.RECOMMENDED, state.selectedCategory)
        val displayed = state.items.first()

        model.onRecommendationItemDisplayed(displayed, positionIndex = 0)

        verify(exactly = 1) {
            engine.recordRecommendationImpression(
                requestId = "req-discovery-1",
                item = displayed,
                positionIndex = 0,
                originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY,
                algorithmVersion = any(),
                profileRevision = any(),
                recommendationContext = any(),
                isPersonalized = any(),
            )
        }

        // Impressions must be suppressed when the current category is not the ranked feed.
        model.selectCategory(DiscoveryCategory.TRENDING)
        model.onRecommendationItemDisplayed(displayed, positionIndex = 0)

        verify(exactly = 1) {
            engine.recordRecommendationImpression(
                requestId = any(),
                item = any(),
                positionIndex = any(),
                originScreen = any(),
                algorithmVersion = any(),
                profileRevision = any(),
                recommendationContext = any(),
                isPersonalized = any(),
            )
        }
        coroutineContext.cancelChildren()
    }

    @Test
    fun `feedback refreshes Discovery from cached candidates without new network requests`() = runTest {
        val feedback =
            eu.kanade.domain.feedback.FeedbackRepository(tachiyomi.core.common.preference.InMemoryPreferenceStore())
        feedback.selectAccount("00000000-0000-0000-0000-000000000001")
        val model = DiscoveryScreenModel(
            candidateCatalogRepository = repository, recommendationEngine = LocalAnimeRecommendationEngine(),
            getAnimeHistory = mockGetAnimeHistory, getLibraryAnime = mockGetLibraryAnime,
            recommendationPreferences = mockRecommendationPreferences, seriesGrouper = AnimeSeriesGrouper(),
            networkToLocalAnime = mockNetworkToLocalAnime, sourceManager = mockSourceManager,
            ioDispatcher = testDispatcher, scope = this, feedbackRepository = feedback,
        )
        advanceUntilIdle()
        val chosen = model.state.value.recommendedRail.first()
        val target = eu.kanade.domain.feedback.FeedbackTarget.anime(chosen)!!
        io.mockk.clearMocks(mockMetadataService, answers = false, recordedCalls = true)
        feedback.toggle(target, eu.kanade.domain.feedback.Reaction.DISLIKE)
        advanceUntilIdle()
        assertFalse(
            model.state.value.items.any {
                eu.kanade.domain.feedback.FeedbackTarget.anime(it)?.animeKey == target
                    .animeKey
            },
        )
        coVerify(exactly = 0) { mockMetadataService.getCuratedAnime(any(), any(), any()) }
        coroutineContext.cancelChildren()
    }
}
