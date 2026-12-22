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

import android.app.Application
import android.content.Context
import androidx.lifecycle.Lifecycle
import aniyomi.core.common.torrent.TorrentPreferences
import aniyomi.core.common.torrent.TorrentServerUtils
import eu.kanade.domain.entries.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.entries.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.HomeScreenModel
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.search.SearchScreenModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import mihon.domain.source.models.RemoteAnimeEpisodeUpdate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.entries.anime.interactor.GetAnimeWithEpisodesAndSeasons
import tachiyomi.domain.entries.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetRelatedAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.interactor.SetAnimeEpisodeFlags
import tachiyomi.domain.entries.anime.interactor.SetAnimeSeasonFlags
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.season.interactor.SetAnimeDefaultSeasonFlags
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class AnimeDetailsMetadataAndSourceTest {
    private val previousScope = Injekt

    private val testDispatcher = StandardTestDispatcher()

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockLifecycle = mockk<Lifecycle>(relaxed = true)
    private val mockSourceManager = mockk<AnimeSourceManager>(relaxed = true)
    private val mockExtensionManager = mockk<AnimeExtensionManager>(relaxed = true)
    private val mockSourcePreferences = mockk<SourcePreferences>(relaxed = true)
    private val mockGetAnimeAndEpisodesAndSeasons = mockk<GetAnimeWithEpisodesAndSeasons>(relaxed = true)
    private val mockUpdateAnime = mockk<UpdateAnime>(relaxed = true)
    private val mockAnilistMetadataService = mockk<AnilistMetadataService>(relaxed = true)
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>(relaxed = true)
    private val mockLibraryPreferences = mockk<LibraryPreferences>(relaxed = true)
    private val mockTrackPreferences = mockk<TrackPreferences>(relaxed = true)
    private val mockPlayerPreferences = mockk<PlayerPreferences>(relaxed = true)
    private val mockGesturePreferences = mockk<GesturePreferences>(relaxed = true)
    private val mockTorrentPreferences = mockk<TorrentPreferences>(relaxed = true)
    private val mockTrackerManager = mockk<TrackerManager>(relaxed = true)
    private val mockTrackEpisode = mockk<TrackEpisode>(relaxed = true)
    private val mockDownloadManager = mockk<AnimeDownloadManager>(relaxed = true)
    private val mockDownloadCache = mockk<AnimeDownloadCache>(relaxed = true)
    private val mockGetDuplicateLibraryAnime = mockk<GetDuplicateLibraryAnime>(relaxed = true)
    private val mockSetAnimeEpisodeFlags = mockk<SetAnimeEpisodeFlags>(relaxed = true)
    private val mockSetAnimeDefaultEpisodeFlags = mockk<SetAnimeDefaultEpisodeFlags>(relaxed = true)
    private val mockSetAnimeSeasonFlags = mockk<SetAnimeSeasonFlags>(relaxed = true)
    private val mockSetAnimeDefaultSeasonFlags = mockk<SetAnimeDefaultSeasonFlags>(relaxed = true)
    private val mockGetRelatedAnime = mockk<GetRelatedAnime>(relaxed = true)
    private val mockSyncRelatedAnimeWithSource = mockk<SyncRelatedAnimeWithSource>(relaxed = true)
    private val mockSetSeenStatus = mockk<SetSeenStatus>(relaxed = true)
    private val mockUpdateEpisode = mockk<UpdateEpisode>(relaxed = true)
    private val mockGetCategories = mockk<GetAnimeCategories>(relaxed = true)
    private val mockGetTracks = mockk<GetAnimeTracks>(relaxed = true)
    private val mockInsertTrack = mockk<InsertAnimeTrack>(relaxed = true)
    private val mockAddTracks = mockk<AddAnimeTracks>(relaxed = true)
    private val mockSetAnimeCategories = mockk<SetAnimeCategories>(relaxed = true)
    private val mockAnimeRepository = mockk<AnimeRepository>(relaxed = true)
    private val mockGetEpisodesByAnimeId = mockk<GetEpisodesByAnimeId>(relaxed = true)
    private val mockUpdateAnimeFromRemote = mockk<UpdateAnimeFromRemote>(relaxed = true)
    private val mockTorrentServerUtils = mockk<TorrentServerUtils>(relaxed = true)
    private val mockSetAnimeViewerFlags = mockk<SetAnimeViewerFlags>(relaxed = true)
    private val mockGetAnimeHistory = mockk<GetAnimeHistory>(relaxed = true)

    private val installedExtensionsFlow = MutableStateFlow<List<AnimeExtension.Installed>>(emptyList())
    private val disabledSourcesPreference = mockk<Preference<Set<String>>>(relaxed = true)
    private val disabledSourcesState = MutableStateFlow<Set<String>>(emptySet())

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        Dispatchers.setMain(testDispatcher)

        val mockSwipeEndPref = mockk<Preference<LibraryPreferences.EpisodeSwipeAction>>(relaxed = true)
        every { mockSwipeEndPref.get() } returns LibraryPreferences.EpisodeSwipeAction.Disabled
        every { mockLibraryPreferences.swipeEpisodeEndAction() } returns mockSwipeEndPref

        val mockSwipeStartPref = mockk<Preference<LibraryPreferences.EpisodeSwipeAction>>(relaxed = true)
        every { mockSwipeStartPref.get() } returns LibraryPreferences.EpisodeSwipeAction.Disabled
        every { mockLibraryPreferences.swipeEpisodeStartAction() } returns mockSwipeStartPref

        val mockAutoUpdatePref = mockk<Preference<eu.kanade.domain.track.model.AutoTrackState>>(relaxed = true)
        every { mockAutoUpdatePref.get() } returns eu.kanade.domain.track.model.AutoTrackState.NEVER
        every { mockTrackPreferences.autoUpdateTrackOnMarkRead() } returns mockAutoUpdatePref

        val mockAirTimePref = mockk<Preference<Boolean>>(relaxed = true)
        every { mockAirTimePref.get() } returns false
        every { mockTrackPreferences.showNextEpisodeAiringTime() } returns mockAirTimePref

        val mockExtPlayerPref = mockk<Preference<Boolean>>(relaxed = true)
        every { mockExtPlayerPref.get() } returns false
        every { mockPlayerPreferences.alwaysUseExternalPlayer() } returns mockExtPlayerPref

        val mockDisplayModePref = mockk<Preference<tachiyomi.domain.library.model.LibraryDisplayMode>>(relaxed = true)
        every { mockDisplayModePref.get() } returns tachiyomi.domain.library.model.LibraryDisplayMode.default
        every { mockSourcePreferences.sourceDisplayMode() } returns mockDisplayModePref

        val mockItemRestrictionsPref = mockk<Preference<Set<String>>>(relaxed = true)
        every { mockItemRestrictionsPref.get() } returns emptySet()
        every { mockLibraryPreferences.autoUpdateItemRestrictions() } returns mockItemRestrictionsPref

        every { mockExtensionManager.installedExtensionsFlow } returns installedExtensionsFlow
        every { disabledSourcesPreference.get() } answers { disabledSourcesState.value }
        every { disabledSourcesPreference.changes() } returns disabledSourcesState
        every { mockSourcePreferences.disabledAnimeSources() } returns disabledSourcesPreference
        every { mockSourceManager.getOrStub(any()) } returns mockk(relaxed = true)
        every { mockSourceManager.get(any()) } returns mockk(relaxed = true)
        every { mockDownloadCache.changes } returns MutableStateFlow(Unit)

        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(any()) } answers {
            val reqId = firstArg<Long>()
            val mockAnime = mockk<Anime>(relaxed = true)
            every { mockAnime.id } returns reqId
            every { mockAnime.title } returns "Test Anime $reqId"
            every { mockAnime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
            mockAnime
        }
        coEvery { mockGetAnimeAndEpisodesAndSeasons.subscribe(any()) } answers {
            val reqId = firstArg<Long>()
            val mockAnime = mockk<Anime>(relaxed = true)
            every { mockAnime.id } returns reqId
            every { mockAnime.title } returns "Test Anime $reqId"
            every { mockAnime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
            kotlinx.coroutines.flow.flowOf(Triple(mockAnime, emptyList(), emptyList()))
        }
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitEpisodes(any()) } returns emptyList()
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitSeasons(any()) } returns emptyList()

        Injekt.addSingleton<GetLibraryAnime>(mockk(relaxed = true))
        Injekt.addSingleton<LibraryPreferences>(mockLibraryPreferences)
        Injekt.addSingleton<TrackPreferences>(mockTrackPreferences)
        Injekt.addSingleton<PlayerPreferences>(mockPlayerPreferences)
        Injekt.addSingleton<GesturePreferences>(mockGesturePreferences)
        Injekt.addSingleton<TorrentPreferences>(mockTorrentPreferences)
        Injekt.addSingleton<SourcePreferences>(mockSourcePreferences)
        Injekt.addSingleton<TrackerManager>(mockTrackerManager)
        Injekt.addSingleton<TrackEpisode>(mockTrackEpisode)
        Injekt.addSingleton<AnimeSourceManager>(mockSourceManager)
        Injekt.addSingleton<AnimeExtensionManager>(mockExtensionManager)
        Injekt.addSingleton<AnimeDownloadManager>(mockDownloadManager)
        Injekt.addSingleton<AnimeDownloadCache>(mockDownloadCache)
        Injekt.addSingleton<GetAnimeWithEpisodesAndSeasons>(mockGetAnimeAndEpisodesAndSeasons)
        Injekt.addSingleton<GetDuplicateLibraryAnime>(mockGetDuplicateLibraryAnime)
        Injekt.addSingleton<SetAnimeEpisodeFlags>(mockSetAnimeEpisodeFlags)
        Injekt.addSingleton<SetAnimeDefaultEpisodeFlags>(mockSetAnimeDefaultEpisodeFlags)
        Injekt.addSingleton<SetAnimeSeasonFlags>(mockSetAnimeSeasonFlags)
        Injekt.addSingleton<SetAnimeDefaultSeasonFlags>(mockSetAnimeDefaultSeasonFlags)
        Injekt.addSingleton<GetRelatedAnime>(mockGetRelatedAnime)
        Injekt.addSingleton<SyncRelatedAnimeWithSource>(mockSyncRelatedAnimeWithSource)
        Injekt.addSingleton<SetSeenStatus>(mockSetSeenStatus)
        Injekt.addSingleton<UpdateEpisode>(mockUpdateEpisode)
        Injekt.addSingleton<UpdateAnime>(mockUpdateAnime)
        Injekt.addSingleton<GetAnimeCategories>(mockGetCategories)
        Injekt.addSingleton<GetAnimeTracks>(mockGetTracks)
        Injekt.addSingleton<InsertAnimeTrack>(mockInsertTrack)
        Injekt.addSingleton<AddAnimeTracks>(mockAddTracks)
        Injekt.addSingleton<SetAnimeCategories>(mockSetAnimeCategories)
        Injekt.addSingleton<AnimeRepository>(mockAnimeRepository)
        Injekt.addSingleton<GetEpisodesByAnimeId>(mockGetEpisodesByAnimeId)
        Injekt.addSingleton<UpdateAnimeFromRemote>(mockUpdateAnimeFromRemote)
        Injekt.addSingleton<TorrentServerUtils>(mockTorrentServerUtils)
        Injekt.addSingleton<SetAnimeViewerFlags>(mockSetAnimeViewerFlags)
        Injekt.addSingleton<AnilistMetadataService>(mockAnilistMetadataService)
        Injekt.addSingleton<GetAnimeHistory>(mockGetAnimeHistory)
        Injekt.addSingleton<GetEpisode>(mockk(relaxed = true))
        Injekt.addSingleton<eu.kanade.domain.recommendation.service.RecommendationPreferences>(mockk(relaxed = true))
    }

    @After
    fun tearDown() {
        Injekt = previousScope
        Dispatchers.resetMain()
    }

    @Test
    fun `anime-card navigation in HomeScreenModel opens AnimeScreen directly`() = runTest(testDispatcher) {
        val modelScope = CoroutineScope(testDispatcher + SupervisorJob())
        try {
            val homeModel = HomeScreenModel(
                sourceManager = mockSourceManager,
                networkToLocalAnime = mockNetworkToLocalAnime,
                updateAnime = mockUpdateAnime,
                anilistMetadataService = mockAnilistMetadataService,
                ioDispatcher = testDispatcher,
                scope = modelScope,
            )
            advanceUntilIdle()

            val mediaItem = HomeMediaItem(
                id = "anilist_12345",
                title = "Test Anime",
                coverUrl = "https://example.com/cover.jpg",
                bannerUrl = null,
                description = "Test description",
                score = "8.5",
                format = "TV",
                year = "2024",
                status = "RELEASING",
                anilistId = 12345,
            )

            val localAnime = mockk<Anime>(relaxed = true)
            every { localAnime.id } returns 555L
            coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

            val mockNavigator = mockk<cafe.adriel.voyager.navigator.Navigator>(relaxed = true)
            homeModel.resolveAndOpenAnime(mediaItem, mockNavigator)
            advanceUntilIdle()

            val screenSlot = slot<AnimeScreen>()
            coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
            assertNotNull(screenSlot.captured)
        } finally {
            modelScope.cancel()
        }
    }

    @Test
    fun `anime-card navigation in SearchScreenModel opens AnimeScreen directly`() = runTest(testDispatcher) {
        val modelScope = CoroutineScope(testDispatcher + SupervisorJob())
        try {
            val searchModel = SearchScreenModel(
                initialQuery = "",
                anilistMetadataService = mockAnilistMetadataService,
                sourceManager = mockSourceManager,
                networkToLocalAnime = mockNetworkToLocalAnime,
                updateAnime = mockUpdateAnime,
                ioDispatcher = testDispatcher,
                scope = modelScope,
            )
            advanceUntilIdle()

            val mediaItem = HomeMediaItem(
                id = "anilist_67890",
                title = "Search Anime Title",
                coverUrl = "https://example.com/cover2.jpg",
                bannerUrl = null,
                description = null,
                score = null,
                format = null,
                year = null,
                status = null,
                anilistId = 67890,
            )

            val localAnime = mockk<Anime>(relaxed = true)
            every { localAnime.id } returns 666L
            coEvery { mockNetworkToLocalAnime.await(any()) } returns localAnime

            val mockNavigator = mockk<cafe.adriel.voyager.navigator.Navigator>(relaxed = true)
            searchModel.resolveAndOpenAnime(mediaItem, mockNavigator)
            advanceUntilIdle()

            val screenSlot = slot<AnimeScreen>()
            coVerify(exactly = 1) { mockNavigator.push(capture(screenSlot)) }
            assertNotNull(screenSlot.captured)
        } finally {
            modelScope.cancel()
        }
    }

    @Test
    fun `AniList Details loads metadata without installed extensions`() = runTest(testDispatcher) {
        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 100L
        every { anime.title } returns "Metadata Only Anime"
        every { anime.source } returns 0L
        every { anime.initialized } returns true
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())

        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(100L) } returns anime
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitEpisodes(100L) } returns emptyList()
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitSeasons(100L) } returns emptyList()

        val anilistMedia = mockk<AnilistMedia>(relaxed = true)
        every { anilistMedia.id } returns 12345
        every { anilistMedia.preferredTitle } returns "Metadata Only Anime"
        coEvery { mockAnilistMetadataService.getAnimeById(12345) } returns anilistMedia

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 100L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        val success = withTimeout(5000) {
            model.state.filterIsInstance<AnimeScreenModel.State.Success>().first()
        }

        assertEquals(100L, success.anime.id)
        assertEquals("Metadata Only Anime", success.anime.title)
        assertEquals(0, success.selectedTab)
        assertNull(success.selectedSourceId)
        assertTrue(success.availableExtensionSources.isEmpty())
        assertFalse(success.isEpisodesLoading)
    }

    @Test
    fun `Disabled, untrusted, or incompatible extensions are excluded from available sources`() = runTest(
        testDispatcher,
    ) {
        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 200L
        every { anime.title } returns "Test Anime 200"
        every { anime.source } returns 0L
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())

        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(200L) } returns anime
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitEpisodes(200L) } returns emptyList()

        val validSource = mockk<AnimeHttpSource>(relaxed = true)
        every { validSource.id } returns 9001L
        every { validSource.name } returns "Valid Provider"

        val disabledSource = mockk<AnimeHttpSource>(relaxed = true)
        every { disabledSource.id } returns 9002L
        every { disabledSource.name } returns "Disabled Provider"

        val installedExtValid = AnimeExtension.Installed(
            name = "Valid Ext",
            pkgName = "com.valid.ext",
            versionName = "1.0",
            versionCode = 1,
            libVersion = 14.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(validSource),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )

        val installedExtDisabled = AnimeExtension.Installed(
            name = "Disabled Ext",
            pkgName = "com.disabled.ext",
            versionName = "1.0",
            versionCode = 1,
            libVersion = 14.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(disabledSource),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )

        disabledSourcesState.value = setOf("9002")
        installedExtensionsFlow.value = listOf(installedExtValid, installedExtDisabled)

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 200L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        val success = withTimeout(5000) {
            model.state.filterIsInstance<AnimeScreenModel.State.Success>().first()
        }
        assertEquals(1, success.availableExtensionSources.size)
        assertEquals(9001L, success.availableExtensionSources.first().id)
        assertEquals("Valid Provider", success.availableExtensionSources.first().name)
    }

    @Test
    fun `selectTab updates selectedTab in AnimeScreenModel State`() = runTest(testDispatcher) {
        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 300L
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())

        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(300L) } returns anime

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 300L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        val initialSuccess = withTimeout(5000) {
            model.state.filterIsInstance<AnimeScreenModel.State.Success>().first()
        }
        assertEquals(0, initialSuccess.selectedTab)

        model.selectTab(1)
        val updatedSuccess = model.state.value as AnimeScreenModel.State.Success
        assertEquals(1, updatedSuccess.selectedTab)
    }

    @Test
    fun `selectSource with null clears selected source and episodes`() = runTest(testDispatcher) {
        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 400L
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(400L) } returns anime

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 400L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        model.selectSource(null)
        advanceUntilIdle()

        val success = model.state.value as AnimeScreenModel.State.Success
        assertNull(success.selectedSourceId)
        assertTrue(success.episodes.isEmpty())
        assertFalse(success.isEpisodesLoading)
    }

    @Test
    fun `stored sourceId in memo is restored if valid and installed`() = runTest(testDispatcher) {
        val validSource = mockk<AnimeHttpSource>(relaxed = true)
        every { validSource.id } returns 8888L
        every { validSource.name } returns "Stored Extension"
        every { mockSourceManager.get(8888L) } returns validSource

        val installedExt = AnimeExtension.Installed(
            name = "Stored Ext",
            pkgName = "com.stored.ext",
            versionName = "1.0",
            versionCode = 1,
            libVersion = 14.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(validSource),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )
        installedExtensionsFlow.value = listOf(installedExt)

        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 500L
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(
            mapOf("yakusoku.selected_source_id" to kotlinx.serialization.json.JsonPrimitive("8888")),
        )
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(500L) } returns anime

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 500L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        val success = withTimeout(5000) {
            model.state.filterIsInstance<AnimeScreenModel.State.Success>().first()
        }
        assertEquals(8888L, success.selectedSourceId)
    }

    @Test
    fun `selectSource with unmapped source performs title matching and saves memo`() = runTest(testDispatcher) {
        val validSource = mockk<AnimeHttpSource>(relaxed = true)
        every { validSource.id } returns 7777L
        every { validSource.name } returns "Auto Match Source"
        every { mockSourceManager.get(7777L) } returns validSource

        val candidate = eu.kanade.tachiyomi.animesource.model.SAnime.create().apply {
            title = "Jujutsu Kaisen"
            url = "/anime/jjk"
        }
        coEvery { validSource.getSearchAnime(1, "Jujutsu Kaisen", any()) } returns
            eu.kanade.tachiyomi.animesource.model.AnimesPage(
                listOf(candidate),
                false,
            )

        val installedExt = AnimeExtension.Installed(
            name = "Auto Match Ext",
            pkgName = "com.automatch.ext",
            versionName = "1.0",
            versionCode = 1,
            libVersion = 14.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(validSource),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )
        installedExtensionsFlow.value = listOf(installedExt)

        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 600L
        every { anime.title } returns "Jujutsu Kaisen"
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(600L) } returns anime
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitEpisodes(600L) } returns listOf(mockk(relaxed = true))
        coEvery {
            mockUpdateAnimeFromRemote.awaitEpisodesUpdate(
                any<eu.kanade.tachiyomi.animesource.AnimeSource>(),
                any<Anime>(),
                any(),
                any(),
                any(),
                any(),
            )
        } returns Result.success(mockk(relaxed = true))

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 600L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        model.selectSource(7777L)
        advanceUntilIdle()

        val success = model.state.value as AnimeScreenModel.State.Success
        assertEquals(7777L, success.selectedSourceId)
        assertEquals(AnimeScreenModel.MatchingStatus.Idle, success.matchingStatus)
        assertEquals(validSource, success.source)
        assertFalse(success.isEpisodesLoading)
        assertTrue(success.episodes.isNotEmpty())
        coVerify(atLeast = 1) { mockUpdateAnime.await(any()) }

        val oldRequest = CompletableDeferred<Unit>()
        var requests = 0
        coEvery {
            mockUpdateAnimeFromRemote.awaitEpisodesUpdate(
                any<eu.kanade.tachiyomi.animesource.AnimeSource>(),
                any<Anime>(),
                any(),
                any(),
                any(),
                any(),
            )
        } coAnswers {
            if (++requests == 1) {
                withContext(NonCancellable) { oldRequest.await() }
                Result.failure(IllegalStateException("old failure"))
            } else {
                Result.success(mockk(relaxed = true))
            }
        }
        model.selectSource(7777L)
        runCurrent()
        val loading = model.state.value as AnimeScreenModel.State.Success
        assertTrue(loading.isEpisodesLoading)
        assertEquals(AnimeScreenModel.MatchingStatus.LoadingEpisodes, loading.matchingStatus)

        model.selectSource(7777L)
        runCurrent()
        oldRequest.complete(Unit)
        advanceUntilIdle()
        val latest = model.state.value as AnimeScreenModel.State.Success
        assertEquals(7777L, latest.selectedSourceId)
        assertEquals(validSource, latest.source)
        assertEquals(AnimeScreenModel.MatchingStatus.Idle, latest.matchingStatus)
        assertNull(latest.episodesError)
        assertTrue(latest.episodes.isNotEmpty())

        val cancelledRequest = CompletableDeferred<Unit>()
        coEvery {
            mockUpdateAnimeFromRemote.awaitEpisodesUpdate(
                any<eu.kanade.tachiyomi.animesource.AnimeSource>(),
                any<Anime>(),
                any(),
                any(),
                any(),
                any(),
            )
        } coAnswers {
            withContext(NonCancellable) { cancelledRequest.await() }
            Result.failure(IllegalStateException("cancelled failure"))
        }
        model.selectSource(7777L)
        runCurrent()
        model.selectSource(null)
        cancelledRequest.complete(Unit)
        advanceUntilIdle()
        val cancelled = model.state.value as AnimeScreenModel.State.Success
        assertNull(cancelled.selectedSourceId)
        assertEquals(AnimeScreenModel.MatchingStatus.Idle, cancelled.matchingStatus)
        assertNull(cancelled.episodesError)
        assertFalse(cancelled.isEpisodesLoading)
        assertTrue(cancelled.episodes.isEmpty())
    }

    @Test
    fun `selectSource with ambiguous title candidates fails safely without arbitrary selection`() = runTest(
        testDispatcher,
    ) {
        val validSource = mockk<AnimeHttpSource>(relaxed = true)
        every { validSource.id } returns 6666L
        every { validSource.name } returns "Ambiguous Source"
        every { mockSourceManager.get(6666L) } returns validSource

        val cand1 = eu.kanade.tachiyomi.animesource.model.SAnime.create().apply {
            title = "Different Title 1"
            url = "/anime/diff1"
        }
        val cand2 = eu.kanade.tachiyomi.animesource.model.SAnime.create().apply {
            title = "Different Title 2"
            url = "/anime/diff2"
        }
        coEvery { validSource.getSearchAnime(1, "Ambiguous Anime", any()) } returns
            eu.kanade.tachiyomi.animesource.model.AnimesPage(
                listOf(cand1, cand2),
                false,
            )

        val installedExt = AnimeExtension.Installed(
            name = "Ambiguous Ext",
            pkgName = "com.ambiguous.ext",
            versionName = "1.0",
            versionCode = 1,
            libVersion = 14.0,
            lang = "en",
            isNsfw = false,
            isTorrent = false,
            pkgFactory = null,
            sources = listOf(validSource),
            icon = null,
            hasUpdate = false,
            isObsolete = false,
            isShared = false,
            store = null,
        )
        installedExtensionsFlow.value = listOf(installedExt)

        val anime = mockk<Anime>(relaxed = true)
        every { anime.id } returns 700L
        every { anime.title } returns "Ambiguous Anime"
        every { anime.memo } returns kotlinx.serialization.json.JsonObject(emptyMap())
        coEvery { mockGetAnimeAndEpisodesAndSeasons.awaitAnime(700L) } returns anime

        val model = AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 700L,
            isFromSource = false,
            libraryPreferences = mockLibraryPreferences,
            trackPreferences = mockTrackPreferences,
            playerPreferences = mockPlayerPreferences,
            gesturePreferences = mockGesturePreferences,
            torrentPreferences = mockTorrentPreferences,
            sourcePreferences = mockSourcePreferences,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            downloadManager = mockDownloadManager,
            downloadCache = mockDownloadCache,
            getAnimeAndEpisodesAndSeasons = mockGetAnimeAndEpisodesAndSeasons,
            getDuplicateLibraryAnime = mockGetDuplicateLibraryAnime,
            setAnimeEpisodeFlags = mockSetAnimeEpisodeFlags,
            setAnimeDefaultEpisodeFlags = mockSetAnimeDefaultEpisodeFlags,
            setAnimeSeasonFlags = mockSetAnimeSeasonFlags,
            setAnimeDefaultSeasonFlags = mockSetAnimeDefaultSeasonFlags,
            getRelatedAnime = mockGetRelatedAnime,
            syncRelatedAnimeWithSource = mockSyncRelatedAnimeWithSource,
            setSeenStatus = mockSetSeenStatus,
            updateEpisode = mockUpdateEpisode,
            updateAnime = mockUpdateAnime,
            getCategories = mockGetCategories,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            addTracks = mockAddTracks,
            setAnimeCategories = mockSetAnimeCategories,
            animeRepository = mockAnimeRepository,
            getEpisodesByAnimeId = mockGetEpisodesByAnimeId,
            updateAnimeFromRemote = mockUpdateAnimeFromRemote,
            torrentServerUtils = mockTorrentServerUtils,
            setAnimeViewerFlags = mockSetAnimeViewerFlags,
            anilistMetadataService = mockAnilistMetadataService,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()

        model.selectSource(6666L)
        advanceUntilIdle()

        val success = model.state.value as AnimeScreenModel.State.Success
        assertEquals(6666L, success.selectedSourceId)
        assertEquals(AnimeScreenModel.MatchingStatus.Failed, success.matchingStatus)
        assertEquals(
            "No unambiguous provider identity found for Ambiguous Anime. Matching failed safely.",
            success.episodesError,
        )
    }
}
