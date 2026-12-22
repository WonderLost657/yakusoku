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
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.flow.MutableSharedFlow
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
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.io.IOException
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
class HomeScreenModelRuntimeIntegrationTest {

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
            preferredTitle = "Jujutsu Kaisen",
            romajiTitle = "Jujutsu Kaisen",
            englishTitle = "Jujutsu Kaisen",
            nativeTitle = "呪術廻戦",
            synonyms = emptyList(),
            description = "Curses and sorcerers",
            status = SAnime.COMPLETED,
            episodes = 24,
            seasonYear = 2020,
            coverImageUrl = "https://example.com/cover1.jpg",
            bannerImageUrl = "https://example.com/banner1.jpg",
            genres = listOf("Action", "Fantasy", "Shounen"),
            format = "TV",
            averageScore = 86,
        ),
        AnilistMedia(
            id = 2,
            idMal = 2,
            preferredTitle = "Haikyuu!!",
            romajiTitle = "Haikyuu!!",
            englishTitle = "Haikyuu!!",
            nativeTitle = "ハイキュー!!",
            synonyms = emptyList(),
            description = "Volleyball passion",
            status = SAnime.COMPLETED,
            episodes = 25,
            seasonYear = 2014,
            coverImageUrl = "https://example.com/cover2.jpg",
            bannerImageUrl = "https://example.com/banner2.jpg",
            genres = listOf("Sports", "Comedy", "Drama"),
            format = "TV",
            averageScore = 87,
        ),
    )

    private val samplePopular = listOf(
        AnilistMedia(
            id = 3,
            idMal = 3,
            preferredTitle = "Solo Leveling",
            romajiTitle = "Ore dake Level Up na Ken",
            englishTitle = "Solo Leveling",
            nativeTitle = "俺だけレベルアップな件",
            synonyms = emptyList(),
            description = "Weakest hunter levels up",
            status = SAnime.ONGOING,
            episodes = 12,
            seasonYear = 2024,
            coverImageUrl = "https://example.com/cover3.jpg",
            bannerImageUrl = "https://example.com/banner3.jpg",
            genres = listOf("Action", "Fantasy"),
            format = "TV",
            averageScore = 84,
        ),
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        Injekt.addSingleton<eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService>(mockMetadataService)
        Injekt.addSingleton<tachiyomi.domain.source.anime.service.AnimeSourceManager>(mockSourceManager)
        eu.kanade.tachiyomi.ui.discovery.CandidateCatalogRepository.SHARED_INSTANCE.clear()
        every { mockContext.packageName } returns "eu.kanade.tachiyomi"
        every { mockGetAnimeHistory.subscribe("") } returns flowOf(emptyList())
        coEvery { mockGetAnimeHistory.await(any()) } returns emptyList()
        coEvery { mockGetLibraryAnime.await() } returns emptyList()
        coEvery { mockGetEpisode.await(any()) } returns null
        every { mockSourceManager.getOnlineSources() } returns listOf(mockOnlineSource)
        every { mockSourceManager.get(any()) } returns mockOnlineSource
        every { mockMetadataService.clearCache() } returns Unit

        every { mockRecommendationPreferences.dismissedAnimeIds() } returns mockDismissedPreference
        every { mockDismissedPreference.get() } returns emptySet()
        every { mockDismissedPreference.changes() } returns flowOf(emptySet())
        every { mockRecommendationPreferences.dismissAnime(any(), any()) } returns Unit
        every { mockRecommendationPreferences.clearDismissedAnime() } returns Unit
        Injekt.addSingleton<RecommendationPreferences>(mockRecommendationPreferences)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createHistoryItem(
        episodeId: Long,
        animeId: Long,
        seenAt: Date?,
        title: String = "Test Anime",
        episodeNumber: Double = 1.0,
    ): AnimeHistoryWithRelations {
        return AnimeHistoryWithRelations(
            id = episodeId,
            episodeId = episodeId,
            animeId = animeId,
            title = title,
            episodeNumber = episodeNumber,
            seenAt = seenAt,
            coverData = AnimeCover(animeId, 1L, true, "https://example.com/cover.jpg", 0L),
        )
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M24C-01 initial recommendations use synchronized history to deliver personalized results on initial home load`() = runTest {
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
            "Returning user with history must produce personalized recommendations",
        )
        assertTrue(state.recommended.isNotEmpty(), "Personalized recommendation list must not be empty")

        // First recommendation should align with user's action/shounen preferences (e.g. Jujutsu Kaisen or Solo
        // Leveling)
        val topRec = state.recommended.first()
        assertTrue(
            topRec.genres.any { it.equals("Action", ignoreCase = true) || it.equals("Fantasy", ignoreCase = true) },
            "Top recommendation should match user profile genres: ${topRec.genres}",
        )
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M24C-02 timeout recovery - initial history timeout falls back to cold start then recovers personalized recommendations when observeContinueWatching delivers history`() = runTest {
        val historyFlow = MutableSharedFlow<List<AnimeHistoryWithRelations>>(replay = 0)
        every { mockGetAnimeHistory.subscribe("") } returns historyFlow

        val profile = RecommendationTestProfiles.profileA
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
        screenModel.setCachedLocalAnimeMapForTest(profile.localAnimeById)

        // Advance coroutines past the 2000ms history synchronization timeout without emitting from historyFlow
        advanceUntilIdle()

        // 1. Verify cold-start baseline fallback while history was delayed/timed out
        val coldState = screenModel.state.value
        assertFalse(coldState.isLoading)
        assertFalse(
            coldState.isPersonalizedRecommendation,
            "Should fall back to non-personalized cold start upon history timeout",
        )
        assertTrue(coldState.recommended.isNotEmpty(), "Cold start recommendations must be available")

        // 2. Now DB delivers history via observeContinueWatching flow
        historyFlow.emit(profile.history)
        advanceUntilIdle()

        // 3. Verify automatic recovery to personalized recommendations
        val recoveredState = screenModel.state.value
        assertTrue(
            recoveredState.isPersonalizedRecommendation,
            "Must automatically recover to personalized recommendations when history is delivered",
        )
        assertTrue(
            recoveredState.recommended.isNotEmpty(),
            "Personalized recommendations must be populated upon recovery",
        )

        coroutineContext.cancelChildren()
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M24C-03 excessive refresh prevention - minor playback progress updates on the same episode do not trigger recommendation recomputation`() = runTest {
        val historyFlow = MutableSharedFlow<List<AnimeHistoryWithRelations>>(replay = 1)
        val t0 = 1700000000000L
        val episodeId = 501L
        val animeId = 1001L

        val initialHistory = listOf(createHistoryItem(episodeId = episodeId, animeId = animeId, seenAt = Date(t0)))
        historyFlow.emit(initialHistory)

        every { mockGetAnimeHistory.subscribe("") } returns historyFlow
        coEvery { mockGetLibraryAnime.await() } returns RecommendationTestProfiles.profileA.library
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns samplePopular
        coEvery { mockMetadataService.getCuratedAnime(listOf("START_DATE_DESC"), 1, 15) } returns emptyList()
        coEvery { mockMetadataService.getCuratedAnime(listOf("SCORE_DESC"), 1, 15) } returns emptyList()

        val mockEp = mockk<Episode>()
        every { mockEp.totalSeconds } returns 1440L
        every { mockEp.lastSecondSeen } returns 10L
        coEvery { mockGetEpisode.await(episodeId) } returns mockEp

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

        val initialGeneration = screenModel.getRecommendationGenerationForTest()
        assertTrue(initialGeneration > 0, "Initial generation should be > 0 after load")

        // Simulate frequent playback progress updates (e.g. every 5-10 seconds) on the same episode
        val progressTimes = listOf(
            t0 + 5_000L, // +5s
            t0 + 10_000L, // +10s
            t0 + 30_000L, // +30s
            t0 + 60_000L, // +1m
            t0 + 300_000L, // +5m
        )

        for (progressTime in progressTimes) {
            val progressHistory = listOf(
                createHistoryItem(
                    episodeId = episodeId,
                    animeId = animeId,
                    seenAt = Date(progressTime),
                ),
            )

            // Verify helper function directly rejects minor progress
            assertFalse(
                screenModel.hasHistoryMeaningfullyChanged(initialHistory, progressHistory),
                "Minor progress delta ${(progressTime - t0) / 1000}s must NOT be considered a meaningful change",
            )

            // Emit to flow
            historyFlow.emit(progressHistory)
            advanceUntilIdle()
        }

        // Generation counter must NOT have incremented because re-computation was prevented
        val currentGeneration = screenModel.getRecommendationGenerationForTest()
        assertEquals(
            initialGeneration,
            currentGeneration,
            "Frequent playback updates on the same episode must NOT trigger recommendation recomputation",
        )

        coroutineContext.cancelChildren()
    }

    @Test
    fun `M24C-04 new episode watch triggers recommendation refresh`() = runTest {
        val historyFlow = MutableSharedFlow<List<AnimeHistoryWithRelations>>(replay = 1)
        val t0 = 1700000000000L
        val episode1 = createHistoryItem(episodeId = 501L, animeId = 1001L, seenAt = Date(t0), episodeNumber = 1.0)
        historyFlow.emit(listOf(episode1))

        every { mockGetAnimeHistory.subscribe("") } returns historyFlow
        coEvery { mockGetLibraryAnime.await() } returns RecommendationTestProfiles.profileA.library
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns samplePopular
        coEvery { mockMetadataService.getCuratedAnime(listOf("START_DATE_DESC"), 1, 15) } returns emptyList()
        coEvery { mockMetadataService.getCuratedAnime(listOf("SCORE_DESC"), 1, 15) } returns emptyList()

        val mockEp1 = mockk<Episode>()
        every { mockEp1.totalSeconds } returns 1440L
        every { mockEp1.lastSecondSeen } returns 1440L
        coEvery { mockGetEpisode.await(501L) } returns mockEp1

        val mockEp2 = mockk<Episode>()
        every { mockEp2.totalSeconds } returns 1440L
        every { mockEp2.lastSecondSeen } returns 60L
        coEvery { mockGetEpisode.await(502L) } returns mockEp2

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

        val generationBefore = screenModel.getRecommendationGenerationForTest()

        // User advances to Episode 2 (new episodeId)
        val episode2 = createHistoryItem(
            episodeId = 502L,
            animeId = 1001L,
            seenAt = Date(t0 + 1500_000L),
            episodeNumber = 2.0,
        )
        val newHistory = listOf(episode2, episode1)

        assertTrue(
            screenModel.hasHistoryMeaningfullyChanged(listOf(episode1), newHistory),
            "Watching a new episode must be recognized as a meaningful history change",
        )

        historyFlow.emit(newHistory)
        advanceUntilIdle()

        val generationAfter = screenModel.getRecommendationGenerationForTest()
        assertTrue(
            generationAfter > generationBefore,
            "Watching a new episode must increment recommendation generation and refresh recommendations",
        )

        coroutineContext.cancelChildren()
    }

    @Test
    fun `M24C-05 rewatch of episode after rewatch threshold triggers recommendation refresh`() = runTest {
        val historyFlow = MutableSharedFlow<List<AnimeHistoryWithRelations>>(replay = 1)
        val t0 = 1700000000000L
        val episodeId = 501L
        val animeId = 1001L

        val initialHistory = listOf(createHistoryItem(episodeId = episodeId, animeId = animeId, seenAt = Date(t0)))
        historyFlow.emit(initialHistory)

        every { mockGetAnimeHistory.subscribe("") } returns historyFlow
        coEvery { mockGetLibraryAnime.await() } returns RecommendationTestProfiles.profileA.library
        coEvery { mockMetadataService.getCuratedAnime(listOf("TRENDING_DESC"), 1, 15) } returns sampleTrending
        coEvery { mockMetadataService.getCuratedAnime(listOf("POPULARITY_DESC"), 1, 15) } returns samplePopular
        coEvery { mockMetadataService.getCuratedAnime(listOf("START_DATE_DESC"), 1, 15) } returns emptyList()
        coEvery { mockMetadataService.getCuratedAnime(listOf("SCORE_DESC"), 1, 15) } returns emptyList()

        val mockEp = mockk<Episode>()
        every { mockEp.totalSeconds } returns 1440L
        every { mockEp.lastSecondSeen } returns 100L
        coEvery { mockGetEpisode.await(episodeId) } returns mockEp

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

        val genBefore = screenModel.getRecommendationGenerationForTest()

        // Rewatch session: user watches the episode again 2 hours later (> 30 min threshold)
        val rewatchTime = t0 + (2 * 60 * 60 * 1000L)
        val rewatchHistory = listOf(
            createHistoryItem(
                episodeId = episodeId,
                animeId = animeId,
                seenAt = Date(rewatchTime),
            ),
        )

        assertTrue(
            screenModel.hasHistoryMeaningfullyChanged(initialHistory, rewatchHistory),
            "Rewatch after significant time gap must be recognized as a meaningful change",
        )

        historyFlow.emit(rewatchHistory)
        advanceUntilIdle()

        val genAfter = screenModel.getRecommendationGenerationForTest()
        assertTrue(genAfter > genBefore, "Rewatch event must trigger recommendation refresh and increment generation")

        coroutineContext.cancelChildren()
    }

    @Test
    fun `M24C-06 concurrent refreshes with monotonic generation counter strictly prevent stale overwrites`() = runTest {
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

        val initialGen = screenModel.getRecommendationGenerationForTest()

        val candidateGen1 = HomeMediaItem(
            id = "gen_first",
            title = "First Generation Candidate",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = "8.0",
            format = "TV",
            year = "2024",
            status = "Ongoing",
        )
        val candidateGen2 = HomeMediaItem(
            id = "gen_second",
            title = "Second Generation Candidate",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = "9.0",
            format = "TV",
            year = "2024",
            status = "Ongoing",
        )

        // Launch generation 1 then immediately generation 2
        eu.kanade.tachiyomi.ui.discovery.CandidateCatalogRepository.SHARED_INSTANCE.clear()
        screenModel.refreshRecommendations(
            candidates = listOf(candidateGen1),
            history = emptyList(),
            fallbackPool = emptyList(),
        )
        val gen1Id = screenModel.getRecommendationGenerationForTest()

        eu.kanade.tachiyomi.ui.discovery.CandidateCatalogRepository.SHARED_INSTANCE.clear()
        screenModel.refreshRecommendations(
            candidates = listOf(candidateGen2),
            history = emptyList(),
            fallbackPool = emptyList(),
        )
        val gen2Id = screenModel.getRecommendationGenerationForTest()

        assertTrue(gen2Id > gen1Id, "Generation counter must increment monotonically")
        advanceUntilIdle()

        val recommended = screenModel.state.value.recommended
        assertEquals(1, recommended.size)
        assertEquals("Second Generation Candidate", recommended[0].title, "Latest generation must strictly prevail")
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M24C-07 lifecycle and offline - cached candidates and library data allow instant recommendation refresh when offline`() = runTest {
        // Initial online load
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

        val cachedCandidates = screenModel.getCachedCandidatesForTest()
        assertTrue(cachedCandidates.isNotEmpty(), "Catalog candidates must be cached after initial online load")
        val onlineRecs = screenModel.state.value.recommended
        assertTrue(onlineRecs.isNotEmpty(), "Recommendations must be available online")

        // Network goes offline: online sources and AniList fail
        coEvery {
            mockMetadataService.getCuratedAnime(
                any(),
                any(),
                any(),
            )
        } throws IOException("No internet connection")
        coEvery { mockOnlineSource.getPopularAnime(any()) } throws IOException("No internet connection")

        // User triggers reload while offline
        screenModel.loadData(refresh = false)
        advanceUntilIdle()

        // Candidates must NOT have been wiped out by the offline failure
        val candidatesAfterOffline = screenModel.getCachedCandidatesForTest()
        assertEquals(
            cachedCandidates.size,
            candidatesAfterOffline.size,
            "Offline load must preserve cached candidates and not wipe them out",
        )

        // Recommendations remain intact and can refresh from cached candidates
        val offlineRecs = screenModel.state.value.recommended
        assertTrue(
            offlineRecs.isNotEmpty(),
            "Recommendations must remain available from cached candidates while offline",
        )

        // Direct refresh while offline uses cached data successfully
        screenModel.refreshRecommendations()
        advanceUntilIdle()

        assertTrue(
            screenModel.state.value.recommended.isNotEmpty(),
            "Cached recommendation refresh while offline must succeed",
        )
    }
}
