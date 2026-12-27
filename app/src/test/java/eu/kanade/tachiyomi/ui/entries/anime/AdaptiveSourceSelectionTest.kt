package eu.kanade.tachiyomi.ui.entries.anime

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import aniyomi.core.common.torrent.TorrentPreferences
import aniyomi.core.common.torrent.TorrentServerUtils
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.entries.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.more.ExplicitPreferencesTab
import eu.kanade.presentation.more.PersonalizationSettingsScreen
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.entries.anime.interactor.GetAnimeWithEpisodesAndSeasons
import tachiyomi.domain.entries.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetRelatedAnime
import tachiyomi.domain.entries.anime.interactor.SetAnimeEpisodeFlags
import tachiyomi.domain.entries.anime.interactor.SetAnimeSeasonFlags
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.season.interactor.SetAnimeDefaultSeasonFlags
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.ytie.model.SourceUsageStat
import tachiyomi.domain.ytie.repository.YtieEventRepository
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.get
import java.io.IOException

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class AdaptiveSourceSelectionTest {

    private val previousScope = Injekt

    @get:Rule
    val compose = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var prefStore: InMemoryPreferenceStore
    private lateinit var libraryPreferences: LibraryPreferences
    private lateinit var trackPreferences: TrackPreferences
    private lateinit var sourcePreferences: SourcePreferences
    private lateinit var ytiePreferences: YtiePreferences
    private lateinit var basePreferences: BasePreferences
    private lateinit var mockContext: Context
    private lateinit var mockLifecycle: Lifecycle
    private lateinit var installedExtensionsFlow: MutableStateFlow<List<AnimeExtension.Installed>>
    private lateinit var mockExtensionManager: AnimeExtensionManager
    private lateinit var mockSourceManager: AnimeSourceManager
    private lateinit var mockGetAnime: GetAnimeWithEpisodesAndSeasons
    private lateinit var mockUpdateAnime: UpdateAnime
    private lateinit var mockUpdateRemote: UpdateAnimeFromRemote
    private lateinit var mockYtieRepo: YtieEventRepository
    private lateinit var mockYtieEngine: YtieBehaviouralEngine
    private lateinit var savedMemos: MutableList<AnimeUpdate>
    private lateinit var storedAnime: Anime

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        Dispatchers.setMain(testDispatcher)
        mockContext = ApplicationProvider.getApplicationContext()
        prefStore = InMemoryPreferenceStore()
        libraryPreferences = LibraryPreferences(prefStore)
        trackPreferences = TrackPreferences(prefStore)
        sourcePreferences = SourcePreferences(prefStore)
        ytiePreferences = YtiePreferences(prefStore)
        basePreferences = BasePreferences(mockContext, prefStore)

        mockLifecycle = mockk(relaxed = true)
        installedExtensionsFlow = MutableStateFlow(emptyList())
        mockExtensionManager = mockk(relaxed = true) {
            every { installedExtensionsFlow } returns this@AdaptiveSourceSelectionTest.installedExtensionsFlow
        }
        mockSourceManager = mockk(relaxed = true)
        mockGetAnime = mockk(relaxed = true)
        mockUpdateAnime = mockk(relaxed = true)
        mockUpdateRemote = mockk(relaxed = true)
        mockYtieRepo = mockk(relaxed = true)
        mockYtieEngine = mockk(relaxed = true)
        savedMemos = mutableListOf()

        storedAnime = Anime.create().copy(
            id = 42L,
            source = LocalAnimeSource.ID,
            title = "Frieren",
            fetchType = FetchType.Episodes,
            memo = JsonObject(emptyMap()),
        )

        coEvery { mockGetAnime.awaitAnime(42L) } answers { storedAnime }
        coEvery { mockGetAnime.subscribe(42L) } answers { flowOf(Triple(storedAnime, emptyList(), emptyList())) }
        coEvery { mockGetAnime.awaitEpisodes(42L) } returns emptyList()
        coEvery { mockGetAnime.awaitSeasons(42L) } returns emptyList()
        coEvery { mockUpdateAnime.await(any()) } answers {
            val upd = firstArg<AnimeUpdate>()
            savedMemos += upd
            upd.memo?.let { newMemo ->
                storedAnime = storedAnime.copy(memo = newMemo)
            }
            true
        }

        val playerPreferences = PlayerPreferences(prefStore)
        val gesturePreferences = GesturePreferences(prefStore)
        val torrentPreferences = TorrentPreferences(prefStore)
        val downloadCache = mockk<AnimeDownloadCache>(relaxed = true) {
            every { changes } returns MutableStateFlow(Unit)
        }

        Injekt.addSingleton<GetLibraryAnime>(mockk(relaxed = true))
        Injekt.addSingleton<LibraryPreferences>(libraryPreferences)
        Injekt.addSingleton<TrackPreferences>(trackPreferences)
        Injekt.addSingleton<PlayerPreferences>(playerPreferences)
        Injekt.addSingleton<GesturePreferences>(gesturePreferences)
        Injekt.addSingleton<TorrentPreferences>(torrentPreferences)
        Injekt.addSingleton<SourcePreferences>(sourcePreferences)
        Injekt.addSingleton<TrackerManager>(mockk(relaxed = true))
        Injekt.addSingleton<TrackEpisode>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeSourceManager>(mockSourceManager)
        Injekt.addSingleton<AnimeExtensionManager>(mockExtensionManager)
        Injekt.addSingleton<AnimeDownloadManager>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeDownloadCache>(downloadCache)
        Injekt.addSingleton<GetAnimeWithEpisodesAndSeasons>(mockGetAnime)
        Injekt.addSingleton<GetDuplicateLibraryAnime>(mockk(relaxed = true))
        Injekt.addSingleton<SetAnimeEpisodeFlags>(mockk(relaxed = true))
        Injekt.addSingleton<SetAnimeDefaultEpisodeFlags>(mockk(relaxed = true))
        Injekt.addSingleton<SetAnimeSeasonFlags>(mockk(relaxed = true))
        Injekt.addSingleton<SetAnimeDefaultSeasonFlags>(mockk(relaxed = true))
        Injekt.addSingleton<GetRelatedAnime>(mockk(relaxed = true))
        Injekt.addSingleton<SyncRelatedAnimeWithSource>(mockk(relaxed = true))
        Injekt.addSingleton<SetSeenStatus>(mockk(relaxed = true))
        Injekt.addSingleton<UpdateEpisode>(mockk(relaxed = true))
        Injekt.addSingleton<UpdateAnime>(mockUpdateAnime)
        Injekt.addSingleton<GetAnimeCategories>(mockk(relaxed = true))
        Injekt.addSingleton<GetAnimeTracks>(mockk(relaxed = true))
        Injekt.addSingleton<InsertAnimeTrack>(mockk(relaxed = true))
        Injekt.addSingleton<AddAnimeTracks>(mockk(relaxed = true))
        Injekt.addSingleton<SetAnimeCategories>(mockk(relaxed = true))
        Injekt.addSingleton<AnimeRepository>(mockk(relaxed = true))
        Injekt.addSingleton<GetEpisodesByAnimeId>(mockk(relaxed = true))
        Injekt.addSingleton<UpdateAnimeFromRemote>(mockUpdateRemote)
        Injekt.addSingleton<TorrentServerUtils>(mockk(relaxed = true))
        Injekt.addSingleton<SetAnimeViewerFlags>(mockk(relaxed = true))
        Injekt.addSingleton<AnilistMetadataService>(mockk(relaxed = true))
        Injekt.addSingleton<GetAnimeHistory>(mockk(relaxed = true))
        Injekt.addSingleton<GetEpisode>(mockk(relaxed = true))
        Injekt.addSingleton<RecommendationPreferences>(RecommendationPreferences(prefStore))
        Injekt.addSingleton<AudioPreferences>(AudioPreferences(prefStore))
        Injekt.addSingleton<SubtitlePreferences>(SubtitlePreferences(prefStore))
        Injekt.addSingleton<YtieEventRepository>(mockYtieRepo)
        Injekt.addSingleton<YtiePreferences>(ytiePreferences)
        Injekt.addSingleton<BasePreferences>(basePreferences)
        Injekt.addSingleton<TasteFusionPipeline>(
            mockk(relaxed = true) {
                every { subscribeProfile() } returns emptyFlow()
            },
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        Injekt = previousScope
    }

    private fun fakeHttpSource(
        id: Long,
        name: String,
        lang: String = "en",
        urlMatchTitle: String? = "Frieren",
    ): AnimeHttpSource {
        return mockk<AnimeHttpSource>(relaxed = true) {
            every { this@mockk.id } returns id
            every { this@mockk.name } returns name
            every { this@mockk.lang } returns lang
            if (urlMatchTitle != null) {
                coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(
                    listOf(
                        SAnime.create().apply {
                            title = urlMatchTitle
                            url = "/anime/$id"
                        },
                    ),
                    false,
                )
            } else {
                coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(emptyList(), false)
            }
        }.also { src ->
            every { mockSourceManager.get(id) } returns src
        }
    }

    private fun installedExt(
        pkg: String,
        name: String,
        sources: List<AnimeSource>,
        lang: String = "en",
        isNsfw: Boolean = false,
    ) = AnimeExtension.Installed(
        name = name,
        pkgName = pkg,
        versionName = "1.0",
        versionCode = 1L,
        libVersion = 14.0,
        lang = lang,
        isNsfw = isNsfw,
        isTorrent = false,
        pkgFactory = null,
        sources = sources,
        icon = null,
        hasUpdate = false,
        isObsolete = false,
        isShared = false,
        store = null,
    )

    private fun sampleEpisode(
        id: Long,
        seen: Boolean = false,
        lastSecondSeen: Long = 0L,
        streamUrl: String? = null,
    ): Episode {
        val memo = if (streamUrl != null) {
            JsonObject(mapOf("yakusoku.remembered_stream_url" to JsonPrimitive(streamUrl)))
        } else {
            JsonObject(emptyMap())
        }
        return Episode.create().copy(
            id = id,
            animeId = 42L,
            name = "Episode $id",
            episodeNumber = id.toDouble(),
            url = "/ep/$id",
            seen = seen,
            lastSecondSeen = lastSecondSeen,
            memo = memo,
        )
    }

    private fun createModel(isFromSource: Boolean = false): AnimeScreenModel {
        return AnimeScreenModel(
            context = mockContext,
            lifecycle = mockLifecycle,
            animeId = 42L,
            isFromSource = isFromSource,
            libraryPreferences = libraryPreferences,
            trackPreferences = trackPreferences,
            playerPreferences = PlayerPreferences(prefStore),
            gesturePreferences = GesturePreferences(prefStore),
            torrentPreferences = TorrentPreferences(prefStore),
            sourcePreferences = sourcePreferences,
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            getAnimeAndEpisodesAndSeasons = mockGetAnime,
            updateAnime = mockUpdateAnime,
            updateAnimeFromRemote = mockUpdateRemote,
            anilistMetadataService = mockk(relaxed = true),
            ioDispatcher = testDispatcher,
            ytieEngine = mockYtieEngine,
            ytieEventRepository = mockYtieRepo,
            ytiePreferences = ytiePreferences,
            basePreferences = basePreferences,
        )
    }

    @Test
    fun `rankCandidates prioritizes most-used source and breaks ties by most recent loaded timestamp`() {
        val srcA = fakeHttpSource(1001L, "Source A")
        val srcB = fakeHttpSource(1002L, "Source B")
        val srcC = fakeHttpSource(1003L, "Source C")
        val exts = listOf(
            installedExt("ext.a", "Ext A", listOf(srcA)),
            installedExt("ext.b", "Ext B", listOf(srcB)),
            installedExt("ext.c", "Ext C", listOf(srcC)),
        )
        val stats = listOf(
            SourceUsageStat(srcB.id, sessionCount = 5L, lastLoadedUtcMs = 200L),
            SourceUsageStat(srcA.id, sessionCount = 5L, lastLoadedUtcMs = 100L),
            SourceUsageStat(srcC.id, sessionCount = 2L, lastLoadedUtcMs = 999L),
        )

        val ranked = AdaptiveSourceSelector.rankCandidates(
            exts,
            stats,
            disabledSources = emptySet(),
            enabledLanguages = setOf("en"),
        )
        assertEquals(listOf(srcB.id, srcA.id, srcC.id), ranked.map { it.source.id })
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `multi-source extension promotes compatible sibling when used source disabled and skips incompatible language`() {
        val srcEn = fakeHttpSource(-501L, "Ext Multi (EN)", lang = "en")
        val srcEnBackup = fakeHttpSource(-502L, "Ext Multi Mirror (EN)", lang = "en")
        val srcEs = fakeHttpSource(-503L, "Ext Multi (ES)", lang = "es")
        val srcOther = fakeHttpSource(601L, "Other Ext", lang = "en")
        val exts = listOf(
            installedExt("ext.multi", "Multi Ext", listOf(srcEn, srcEnBackup, srcEs)),
            installedExt("ext.other", "Other Ext", listOf(srcOther)),
        )
        val stats = listOf(
            SourceUsageStat(srcEn.id, sessionCount = 12L, lastLoadedUtcMs = 500L),
            SourceUsageStat(srcOther.id, sessionCount = 4L, lastLoadedUtcMs = 600L),
        )

        val ranked = AdaptiveSourceSelector.rankCandidates(
            installedExtensions = exts,
            usageStats = stats,
            disabledSources = setOf(srcEn.id.toString()),
            enabledLanguages = setOf("all"),
        )
        assertEquals(listOf(srcEnBackup.id, srcOther.id), ranked.map { it.source.id })
        assertFalse(ranked.any { it.source.id == srcEs.id })
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `most-used eligible source is auto-selected without persisting manual override or false YTIE event and Phase 5 status stays Idle`() = runTest(
        testDispatcher,
    ) {
        val srcA = fakeHttpSource(101L, "Less Used")
        val srcB = fakeHttpSource(-202L, "Most Used")
        installedExtensionsFlow.value = listOf(
            installedExt("ext.a", "Less Used", listOf(srcA)),
            installedExt("ext.b", "Most Used", listOf(srcB)),
        )
        coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(
            SourceUsageStat(srcB.id, sessionCount = 9L, lastLoadedUtcMs = 900L),
            SourceUsageStat(srcA.id, sessionCount = 2L, lastLoadedUtcMs = 800L),
        )
        val loadedEp = sampleEpisode(1L, seen = false)
        coEvery { mockGetAnime.awaitEpisodes(42L) } returnsMany listOf(emptyList(), listOf(loadedEp))

        val model = createModel()
        advanceUntilIdle()

        val state = model.state.value as AnimeScreenModel.State.Success
        assertEquals(srcB.id, state.selectedSourceId)
        assertTrue(state.isAutoSelectedSource)
        assertEquals(AnimeScreenModel.MatchingStatus.Idle, state.matchingStatus)
        assertEquals(1, state.episodes.size)
        // Only provider URL is cached; explicit manual key must NOT be written
        assertNull(storedAnime.memo["yakusoku.selected_source_id"])
        assertEquals("/anime/${srcB.id}", storedAnime.memo["yakusoku.provider_url_${srcB.id}"]?.jsonPrimitive?.content)
        // Must NOT emit false YTIE user source-change interaction event
        verify(exactly = 0) { mockYtieEngine.markDetailsSourceChanged(any(), any(), any(), any()) }
    }

    @Test
    fun `missing or ambiguous preferred source skips safely and selects next ranked source`() =
        runTest(testDispatcher) {
            val srcMissing = fakeHttpSource(101L, "Missing Source", urlMatchTitle = null)
            val srcAmbiguous = mockk<AnimeHttpSource>(relaxed = true) {
                every { id } returns 102L
                every { name } returns "Ambiguous"
                every { lang } returns "en"
                coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(
                    listOf(
                        SAnime.create().apply {
                            title = "Different Anime 1"
                            url = "/d1"
                        },
                        SAnime.create().apply {
                            title = "Different Anime 2"
                            url = "/d2"
                        },
                    ),
                    false,
                )
            }.also { every { mockSourceManager.get(102L) } returns it }
            val srcNext = fakeHttpSource(103L, "Next Ranked")

            installedExtensionsFlow.value = listOf(
                installedExt("ext.1", "Ext 1", listOf(srcMissing)),
                installedExt("ext.2", "Ext 2", listOf(srcAmbiguous)),
                installedExt("ext.3", "Ext 3", listOf(srcNext)),
            )
            coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(
                SourceUsageStat(101L, 20L, 300L),
                SourceUsageStat(102L, 10L, 200L),
                SourceUsageStat(103L, 3L, 100L),
            )
            coEvery { mockGetAnime.awaitEpisodes(42L) } returnsMany listOf(emptyList(), listOf(sampleEpisode(1L)))

            val model = createModel()
            advanceUntilIdle()

            val state = model.state.value as AnimeScreenModel.State.Success
            assertEquals(srcNext.id, state.selectedSourceId)
            assertNull(storedAnime.memo["yakusoku.provider_url_102"])
        }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `explicit manual override beats most-used source and manual selection during matching wins and emits YTIE event`() = runTest(
        testDispatcher,
    ) {
        val gate = CompletableDeferred<AnimesPage>()
        val srcPreferred = mockk<AnimeHttpSource>(relaxed = true) {
            every { id } returns 201L
            every { name } returns "Preferred"
            every { lang } returns "en"
            coEvery { getSearchAnime(any(), any(), any()) } coAnswers { gate.await() }
        }.also { every { mockSourceManager.get(201L) } returns it }
        val srcManual = fakeHttpSource(202L, "Manual")

        installedExtensionsFlow.value = listOf(
            installedExt("ext.p", "Preferred", listOf(srcPreferred)),
            installedExt("ext.m", "Manual", listOf(srcManual)),
        )
        coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(
            SourceUsageStat(201L, 15L, 500L),
            SourceUsageStat(202L, 1L, 100L),
        )
        val preservedEpisode = sampleEpisode(
            7L,
            seen = true,
            lastSecondSeen = 420_000L,
            streamUrl = "https://cdn.example/1080p.m3u8",
        )
        coEvery { mockGetAnime.awaitEpisodes(42L) } returns listOf(preservedEpisode)

        val model = createModel()
        // Advance until in-flight adaptive search pauses on gate, then pick Manual
        testDispatcher.scheduler.runCurrent()
        model.selectSource(202L)
        gate.complete(
            AnimesPage(
                listOf(
                    SAnime.create().apply {
                        title = "Frieren"
                        url = "/stale"
                    },
                ),
                false,
            ),
        )
        advanceUntilIdle()

        val state = model.state.value as AnimeScreenModel.State.Success
        assertEquals(202L, state.selectedSourceId)
        assertFalse(state.isAutoSelectedSource)
        assertEquals("202", storedAnime.memo["yakusoku.selected_source_id"]?.jsonPrimitive?.content)
        // Preserves episode progress & remembered stream
        assertEquals(1, state.episodes.size)
        assertTrue(state.episodes.single().episode.seen)
        assertEquals(420_000L, state.episodes.single().episode.lastSecondSeen)
        assertEquals(
            "https://cdn.example/1080p.m3u8",
            state.episodes.single().episode.memo["yakusoku.remembered_stream_url"]?.jsonPrimitive?.content,
        )
        verify(exactly = 1) { mockYtieEngine.markDetailsSourceChanged(any(), any(), any(), 202L) }

        // Reopening preserves the explicit manual override over preferred source
        val reopened = createModel()
        advanceUntilIdle()
        assertEquals(202L, (reopened.state.value as AnimeScreenModel.State.Success).selectedSourceId)
    }

    @Test
    fun `disabled auto-selection, disabled YTIE recording, and empty history preserve fallback behavior`() =
        runTest(testDispatcher) {
            val srcPreferred = fakeHttpSource(301L, "Preferred")
            val srcOrig = fakeHttpSource(302L, "Original")
            storedAnime = storedAnime.copy(source = 302L)
            installedExtensionsFlow.value = listOf(
                installedExt("ext.1", "Preferred", listOf(srcPreferred)),
                installedExt("ext.2", "Original", listOf(srcOrig)),
            )
            coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(SourceUsageStat(301L, 10L, 500L))
            coEvery { mockGetAnime.awaitEpisodes(42L) } returns listOf(sampleEpisode(1L))

            sourcePreferences.autoSelectPreferredAnimeSource().set(false)
            val disabledAutoModel = createModel()
            advanceUntilIdle()
            assertEquals(302L, (disabledAutoModel.state.value as AnimeScreenModel.State.Success).selectedSourceId)

            sourcePreferences.autoSelectPreferredAnimeSource().set(true)
            ytiePreferences.enabled().set(false)
            val disabledYtieModel = createModel()
            advanceUntilIdle()
            assertEquals(302L, (disabledYtieModel.state.value as AnimeScreenModel.State.Success).selectedSourceId)

            ytiePreferences.enabled().set(true)
            coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns emptyList()
            val emptyHistoryModel = createModel()
            advanceUntilIdle()
            assertEquals(302L, (emptyHistoryModel.state.value as AnimeScreenModel.State.Success).selectedSourceId)
        }

    @Test
    fun `offline fallback and rapid dispose cancel stale matching and preserve cached episodes`() =
        runTest(testDispatcher) {
            val slowGate = CompletableDeferred<AnimesPage>()
            val srcOffline = mockk<AnimeHttpSource>(relaxed = true) {
                every { id } returns 401L
                every { name } returns "Offline Src"
                every { lang } returns "en"
                coEvery { getSearchAnime(any(), any(), any()) } throws IOException("Offline")
            }.also { every { mockSourceManager.get(401L) } returns it }
            val srcSlow = mockk<AnimeHttpSource>(relaxed = true) {
                every { id } returns 402L
                every { name } returns "Slow Src"
                every { lang } returns "en"
                coEvery { getSearchAnime(any(), any(), any()) } coAnswers { slowGate.await() }
            }.also { every { mockSourceManager.get(402L) } returns it }
            val srcCached = fakeHttpSource(403L, "Cached Fallback")
            val cachedEp = sampleEpisode(1L, seen = true, lastSecondSeen = 100L)
            storedAnime = storedAnime.copy(source = 403L)
            coEvery { mockGetAnime.awaitEpisodes(42L) } returns listOf(cachedEp)

            installedExtensionsFlow.value = listOf(
                installedExt("ext.off", "Offline", listOf(srcOffline)),
                installedExt("ext.cached", "Cached", listOf(srcCached)),
            )
            coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(SourceUsageStat(401L, 8L, 200L))

            val offlineModel = createModel()
            advanceUntilIdle()
            val offlineState = offlineModel.state.value as AnimeScreenModel.State.Success
            assertEquals(403L, offlineState.selectedSourceId)
            assertEquals(1, offlineState.episodes.size)
            assertEquals(AnimeScreenModel.MatchingStatus.Idle, offlineState.matchingStatus)

            // Rapid dispose cancels slow search so stale results never write memo
            offlineModel.onDispose()
            installedExtensionsFlow.value = listOf(installedExt("ext.slow", "Slow", listOf(srcSlow)))
            coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(SourceUsageStat(402L, 8L, 200L))
            val rapidModel = createModel()
            testDispatcher.scheduler.runCurrent()
            rapidModel.onDispose()
            slowGate.complete(
                AnimesPage(
                    listOf(
                        SAnime.create().apply {
                            title = "Frieren"
                            url = "/late"
                        },
                    ),
                    false,
                ),
            )
            advanceUntilIdle()
            assertFalse(savedMemos.any { it.memo?.containsKey("yakusoku.provider_url_402") == true })
        }

    @Config(qualifiers = "w400dp-h1000dp")
    @Test
    fun `setting switch defaults enabled, renders preferred source label, and persists toggle`() {
        val src = fakeHttpSource(901L, "HiAnime")
        installedExtensionsFlow.value = listOf(installedExt("ext.hi", "HiAnime Ext", listOf(src)))
        coEvery { mockYtieRepo.getSuccessfulSourceUsageStats() } returns listOf(SourceUsageStat(901L, 14L, 1000L))

        val resolvedLabel = kotlinx.coroutines.runBlocking {
            eu.kanade.presentation.more.resolvePreferredSourceLabel(
                extensionManager = mockExtensionManager,
                ytieRepository = mockYtieRepo,
                ytiePreferences = ytiePreferences,
                sourcePreferences = sourcePreferences,
            )
        }
        assertEquals("HiAnime Ext (HiAnime)", resolvedLabel)
        assertTrue(sourcePreferences.autoSelectPreferredAnimeSource().get())
        val pipeline = mockk<TasteFusionPipeline>(relaxed = true) {
            every { subscribeProfile() } returns emptyFlow()
        }
        compose.setContent {
            MaterialTheme {
                Navigator(PersonalizationSettingsScreen) {
                    ExplicitPreferencesTab(
                        page = "playback",
                        onNavigate = {},
                        pipeline = pipeline,
                        playerPreferences = PlayerPreferences(prefStore),
                        audioPreferences = AudioPreferences(prefStore),
                        subtitlePreferences = SubtitlePreferences(prefStore),
                        recommendationPreferences = RecommendationPreferences(prefStore),
                        sourcePreferences = sourcePreferences,
                        extensionManager = mockExtensionManager,
                        ytieRepository = mockYtieRepo,
                        ytiePreferences = ytiePreferences,
                    )
                }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Automatically select preferred source"))
        compose.waitForIdle()
        compose.onNodeWithText("Automatically select preferred source").assertIsOn()
        compose.onNodeWithText("Automatically select preferred source").performClick()
        compose.waitForIdle()
        assertFalse(sourcePreferences.autoSelectPreferredAnimeSource().get())
        compose.onNodeWithText("Automatically select preferred source").assertIsOff()
    }

    @Test
    fun `mergeUsageStats weights sessions 2x over manual selections and takes max timestamp`() {
        val merged = eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker.mergeUsageStats(
            sessionStats = listOf(
                SourceUsageStat(sourceId = 10L, sessionCount = 2L, lastLoadedUtcMs = 500L),
                SourceUsageStat(sourceId = 0L, sessionCount = 9L, lastLoadedUtcMs = 999L),
                SourceUsageStat(sourceId = -1L, sessionCount = 9L, lastLoadedUtcMs = 999L),
            ),
            manualStats = mapOf(
                10L to (3L to 700L),
                20L to (6L to 400L),
                -1L to (5L to 999L),
            ),
        ).associateBy { it.sourceId }

        assertEquals(setOf(10L, 20L), merged.keys)
        assertEquals(7L, merged[10L]?.sessionCount)
        assertEquals(700L, merged[10L]?.lastLoadedUtcMs)
        assertEquals(6L, merged[20L]?.sessionCount)
        assertEquals(400L, merged[20L]?.lastLoadedUtcMs)
    }

    @Test
    fun `cold start fallbackLastUsedSourceId seeds direct source then language-compatible siblings`() {
        val srcEn = fakeHttpSource(701L, "Multi (EN)", lang = "en")
        val srcEnSibling = fakeHttpSource(702L, "Multi Mirror (EN)", lang = "en")
        val srcEs = fakeHttpSource(703L, "Multi (ES)", lang = "es")
        val srcOther = fakeHttpSource(704L, "Other", lang = "en")
        val exts = listOf(
            installedExt("ext.multi", "Multi Ext", listOf(srcEn, srcEnSibling, srcEs)),
            installedExt("ext.other", "Other Ext", listOf(srcOther)),
        )

        val direct = AdaptiveSourceSelector.rankCandidates(
            installedExtensions = exts,
            usageStats = emptyList(),
            disabledSources = emptySet(),
            enabledLanguages = setOf("en"),
            fallbackLastUsedSourceId = srcEn.id,
        )
        assertEquals(listOf(srcEn.id, srcEnSibling.id), direct.map { it.source.id })

        val siblingFallback = AdaptiveSourceSelector.rankCandidates(
            installedExtensions = exts,
            usageStats = emptyList(),
            disabledSources = setOf(srcEn.id.toString()),
            enabledLanguages = setOf("all"),
            fallbackLastUsedSourceId = srcEn.id,
        )
        assertEquals(listOf(srcEnSibling.id), siblingFallback.map { it.source.id })
    }

    @Test
    fun `manual selection records local stats when not incognito and auto-selects when YTIE disabled`() =
        runTest(testDispatcher) {
            val srcA = fakeHttpSource(501L, "Source A")
            val srcB = fakeHttpSource(502L, "Source B")
            installedExtensionsFlow.value = listOf(
                installedExt("ext.a", "Ext A", listOf(srcA)),
                installedExt("ext.b", "Ext B", listOf(srcB)),
            )
            coEvery { mockGetAnime.awaitEpisodes(42L) } returns listOf(sampleEpisode(1L))
            ytiePreferences.enabled().set(false)

            // Incognito must NOT record selection stats or lastUsedAnimeSource
            basePreferences.incognitoMode().set(true)
            val incogModel = createModel()
            advanceUntilIdle()
            incogModel.selectSource(501L)
            advanceUntilIdle()
            assertEquals(-1L, sourcePreferences.lastUsedAnimeSource().get())
            assertTrue(sourcePreferences.getAnimeSourceSelectionStats().isEmpty())
            incogModel.onDispose()

            // Normal manual selection records stats and teaches cold-start auto-select even with YTIE disabled
            basePreferences.incognitoMode().set(false)
            storedAnime = storedAnime.copy(memo = JsonObject(emptyMap()))
            val manualModel = createModel()
            advanceUntilIdle()
            manualModel.selectSource(502L)
            advanceUntilIdle()
            assertEquals(502L, sourcePreferences.lastUsedAnimeSource().get())
            assertEquals(1L, sourcePreferences.getAnimeSourceSelectionStats()[502L]?.first)
            assertFalse((manualModel.state.value as AnimeScreenModel.State.Success).isAutoSelectedSource)
            manualModel.onDispose()

            // Opening a fresh unpinned title auto-selects 502L with isAutoSelectedSource = true
            storedAnime = storedAnime.copy(source = LocalAnimeSource.ID, memo = JsonObject(emptyMap()))
            coEvery { mockGetAnime.awaitEpisodes(42L) } returnsMany listOf(emptyList(), listOf(sampleEpisode(1L)))
            val autoModel = createModel()
            advanceUntilIdle()
            val autoState = autoModel.state.value as AnimeScreenModel.State.Success
            assertEquals(502L, autoState.selectedSourceId)
            assertTrue(autoState.isAutoSelectedSource)
            autoModel.onDispose()

            // Clear removes local stats
            sourcePreferences.clearSourceSelectionStats()
            assertTrue(sourcePreferences.getAnimeSourceSelectionStats().isEmpty())
        }
}
