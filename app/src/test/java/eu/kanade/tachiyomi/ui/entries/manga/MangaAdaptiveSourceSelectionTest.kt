package eu.kanade.tachiyomi.ui.entries.manga

import android.app.Application
import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import cafe.adriel.voyager.navigator.Navigator
import data.History
import data.Mangas
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.interactor.GetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.SetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.items.chapter.interactor.GetAvailableScanlators
import eu.kanade.domain.items.chapter.interactor.SetReadStatus
import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.manga.interactor.AddMangaTracks
import eu.kanade.domain.track.manga.interactor.TrackChapter
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.more.PersonalizationSettingsScreen
import eu.kanade.presentation.more.ReadingPreferences
import eu.kanade.presentation.more.resolvePreferredMangaSourceLabel
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.data.profile.LocalPrincipal
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline
import eu.kanade.tachiyomi.data.tasterank.TasteRankRecommendationCache
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import mihon.domain.items.chapter.interactor.FilterChaptersForDownload
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import rx.Observable
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.data.AnimeUpdateStrategyColumnAdapter
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.FetchTypeColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.MemoColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.category.manga.MangaCategoryRepositoryImpl
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.anime.AndroidAnimeDatabaseHandler
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.data.tastefusion.TasteFusionRepositoryImpl
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.entries.manga.interactor.GetDuplicateLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.entries.manga.interactor.GetMangaWithChapters
import tachiyomi.domain.entries.manga.interactor.MangaFetchInterval
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.interactor.SetMangaChapterFlags
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.interactor.SetMangaDefaultChapterFlags
import tachiyomi.domain.items.chapter.interactor.ShouldUpdateDbChapter
import tachiyomi.domain.items.chapter.interactor.UpdateChapter
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.domain.ytie.model.SourceUsageStat
import tachiyomi.mi.data.AnimeDatabase
import tachiyomi.source.local.entries.manga.LocalMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.io.File
import java.io.IOException

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class MangaAdaptiveSourceSelectionTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val previousScope = Injekt
    private val testDispatcher = StandardTestDispatcher()
    private val baseTime = System.currentTimeMillis() - 60_000L

    private lateinit var context: Context
    private lateinit var prefStore: InMemoryPreferenceStore
    private lateinit var sourcePreferences: SourcePreferences
    private lateinit var libraryPreferences: LibraryPreferences
    private lateinit var trackPreferences: TrackPreferences
    private lateinit var readerPreferences: ReaderPreferences
    private lateinit var basePreferences: BasePreferences
    private lateinit var ytiePreferences: YtiePreferences
    private lateinit var profileStore: LocalProfileStore
    private lateinit var rankCache: TasteRankRecommendationCache
    private lateinit var animeDriver: AndroidSqliteDriver
    private lateinit var animeDb: AndroidAnimeDatabaseHandler
    private lateinit var mangaDriver: AndroidSqliteDriver
    private lateinit var mangaDb: AndroidMangaDatabaseHandler
    private lateinit var mangaRepo: MangaRepositoryImpl
    private lateinit var chapterRepo: ChapterRepositoryImpl
    private lateinit var readingStore: ReadingStore
    private lateinit var incognitoState: GetMangaIncognitoState
    private lateinit var installedExtensionsFlow: MutableStateFlow<List<MangaExtension.Installed>>
    private lateinit var mockExtensionManager: MangaExtensionManager
    private lateinit var mockSourceManager: MangaSourceManager
    private lateinit var lifecycleOwner: LifecycleOwner
    private lateinit var lifecycleRegistry: LifecycleRegistry

    @Before
    fun setUp() {
        dev.mihon.injekt.patchInjekt()
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        prefStore = InMemoryPreferenceStore()
        sourcePreferences = SourcePreferences(prefStore)
        libraryPreferences = LibraryPreferences(prefStore)
        trackPreferences = TrackPreferences(prefStore)
        readerPreferences = ReaderPreferences(prefStore)
        basePreferences = BasePreferences(context, prefStore)
        ytiePreferences = YtiePreferences(prefStore)

        val profilePrefs = context.getSharedPreferences("local_profiles", Context.MODE_PRIVATE)
        profilePrefs.edit().clear().commit()
        profileStore = LocalProfileStore(context)
        rankCache = TasteRankRecommendationCache()

        animeDriver = AndroidSqliteDriver(
            AnimeDatabase.Schema,
            context,
            File(folder.root, "anime_${System.nanoTime()}.db").absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        animeDb = AndroidAnimeDatabaseHandler(
            AnimeDatabase(
                animeDriver,
                animehistoryAdapter = dataanime.Animehistory.Adapter(last_seenAdapter = DateColumnAdapter),
                animesAdapter = dataanime.Animes.Adapter(
                    genreAdapter = StringListColumnAdapter,
                    update_strategyAdapter = AnimeUpdateStrategyColumnAdapter,
                    fetch_typeAdapter = FetchTypeColumnAdapter,
                    memoAdapter = MemoColumnAdapter,
                ),
                episodesAdapter = dataanime.Episodes.Adapter(memoAdapter = MemoColumnAdapter),
            ),
            animeDriver,
        )

        mangaDriver = AndroidSqliteDriver(
            Database.Schema,
            context,
            File(folder.root, "manga_${System.nanoTime()}.db").absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        mangaDb = AndroidMangaDatabaseHandler(
            Database(
                mangaDriver,
                historyAdapter = History.Adapter(DateColumnAdapter),
                mangasAdapter = Mangas.Adapter(
                    StringListColumnAdapter,
                    MangaUpdateStrategyColumnAdapter,
                    tachiyomi.data.MemoColumnAdapter,
                ),
                chaptersAdapter = data.Chapters.Adapter(tachiyomi.data.MemoColumnAdapter),
            ),
            mangaDriver,
        )
        mangaRepo = MangaRepositoryImpl(mangaDb)
        chapterRepo = ChapterRepositoryImpl(mangaDb)

        incognitoState = mockk(relaxed = true)
        every { incognitoState.await(any()) } returns false

        readingStore = ReadingStore(
            db = animeDb,
            owner = profileStore,
            prefs = ytiePreferences,
            base = basePreferences,
            cache = rankCache,
            anime = TasteFusionRepositoryImpl(animeDb),
            incognito = incognitoState,
            ioDispatcher = testDispatcher,
        )

        installedExtensionsFlow = MutableStateFlow(emptyList())
        mockExtensionManager = mockk(relaxed = true) {
            every { installedExtensionsFlow } returns this@MangaAdaptiveSourceSelectionTest.installedExtensionsFlow
        }
        mockSourceManager = mockk(relaxed = true)
        lifecycleOwner = mockk(relaxed = true)
        lifecycleRegistry = LifecycleRegistry(lifecycleOwner).apply {
            currentState = Lifecycle.State.RESUMED
        }

        val downloadCache = mockk<MangaDownloadCache>(relaxed = true) {
            every { changes } returns MutableStateFlow(Unit)
        }
        val downloadManager = mockk<MangaDownloadManager>(relaxed = true) {
            every { queueState } returns MutableStateFlow(emptyList())
            every { statusFlow() } returns emptyFlow()
            every { progressFlow() } returns emptyFlow()
        }

        Injekt.addSingleton(sourcePreferences)
        Injekt.addSingleton(libraryPreferences)
        Injekt.addSingleton(trackPreferences)
        Injekt.addSingleton(readerPreferences)
        Injekt.addSingleton(basePreferences)
        Injekt.addSingleton(ytiePreferences)
        Injekt.addSingleton(readingStore)
        Injekt.addSingleton(mockExtensionManager)
        Injekt.addSingleton(mockSourceManager)
        Injekt.addSingleton(downloadCache)
        Injekt.addSingleton(downloadManager)
        Injekt.addSingleton(mockk<MangaDownloadProvider>(relaxed = true))
        Injekt.addSingleton(
            mockk<TrackerManager>(relaxed = true) {
                every { loggedInTrackersFlow() } returns MutableStateFlow(emptyList())
            },
        )
        Injekt.addSingleton(RecommendationPreferences(prefStore))
        Injekt.addSingleton(AudioPreferences(prefStore))
        Injekt.addSingleton(PlayerPreferences(prefStore))
        Injekt.addSingleton(SubtitlePreferences(prefStore))
    }

    @After
    fun tearDown() {
        mangaDriver.close()
        animeDriver.close()
        Dispatchers.resetMain()
        Injekt = previousScope
    }

    private fun fakeMangaHttpSource(
        id: Long,
        name: String,
        lang: String = "en",
        searchCandidates: List<SManga>? = null,
        chapters: List<SChapter>? = null,
        searchGate: CompletableDeferred<MangasPage>? = null,
        throwOnSearch: Throwable? = null,
    ): HttpSource {
        val defaultManga = SManga.create().apply {
            title = "Berserk"
            url = "/manga/$id/berserk"
            author = "Kentaro Miura"
        }
        val defaultChapters = chapters ?: listOf(
            SChapter.create().apply {
                url = "/ch/$id/1"
                this.name = "Ch. 1"
                chapter_number = 1f
            },
        )
        return mockk<HttpSource>(relaxed = true) {
            every { this@mockk.id } returns id
            every { this@mockk.name } returns name
            every { this@mockk.lang } returns lang
            every { this@mockk.getFilterList() } returns eu.kanade.tachiyomi.source.model.FilterList()
            if (throwOnSearch != null) {
                coEvery { getSearchManga(any(), any(), any()) } throws throwOnSearch
            } else if (searchGate != null) {
                coEvery { getSearchManga(any(), any(), any()) } coAnswers { searchGate.await() }
            } else {
                val results = searchCandidates ?: listOf(defaultManga)
                coEvery { getSearchManga(any(), any(), any()) } returns MangasPage(results, false)
            }
            coEvery { getChapterList(any()) } returns defaultChapters
            coEvery { getMangaDetails(any()) } answers { firstArg<SManga>() }
            coEvery { getMangaUpdate(any(), any(), any(), any()) } coAnswers { callOriginal() }
        }.also { src ->
            every { mockSourceManager.get(id) } returns src
            every { mockSourceManager.getOrStub(id) } returns src
        }
    }

    private fun installedExt(
        pkg: String,
        name: String,
        sources: List<MangaSource>,
        lang: String = "en",
        libVersion: Double = 1.5,
        isNsfw: Boolean = false,
    ) = MangaExtension.Installed(
        name = name,
        pkgName = pkg,
        versionName = "$libVersion.0",
        versionCode = 1L,
        libVersion = libVersion,
        lang = lang,
        isNsfw = isNsfw,
        pkgFactory = null,
        sources = sources,
        icon = null,
        hasUpdate = false,
        isObsolete = false,
        isShared = true,
    )

    private fun createModel(mangaId: Long, isFromSource: Boolean = false): MangaScreenModel {
        val getMangaWithChapters = GetMangaWithChapters(mangaRepo, chapterRepo)
        val updateManga = UpdateManga(mangaRepo, MangaFetchInterval(mockk(relaxed = true)))
        val updateChapter = UpdateChapter(chapterRepo)
        val getChaptersByMangaId = GetChaptersByMangaId(chapterRepo)
        val getAvailableScanlators = GetAvailableScanlators(chapterRepo)
        val getExcludedScanlators = GetExcludedScanlators(mangaDb)
        val downloadManager = mockk<MangaDownloadManager>(relaxed = true) {
            every { queueState } returns MutableStateFlow(emptyList())
            every { statusFlow() } returns emptyFlow()
            every { progressFlow() } returns emptyFlow()
        }
        val downloadProvider = mockk<MangaDownloadProvider>(relaxed = true)
        val syncChaptersWithSource = SyncChaptersWithSource(
            downloadManager = downloadManager,
            downloadProvider = downloadProvider,
            chapterRepository = chapterRepo,
            shouldUpdateDbChapter = ShouldUpdateDbChapter(),
            updateManga = updateManga,
            updateChapter = updateChapter,
            getChaptersByMangaId = getChaptersByMangaId,
            getExcludedScanlators = getExcludedScanlators,
            libraryPreferences = libraryPreferences,
        )
        return MangaScreenModel(
            context = context,
            lifecycle = lifecycleRegistry,
            mangaId = mangaId,
            isFromSource = isFromSource,
            libraryPreferences = libraryPreferences,
            trackPreferences = trackPreferences,
            readerPreferences = readerPreferences,
            trackerManager = mockk(relaxed = true) {
                every { loggedInTrackersFlow() } returns MutableStateFlow(emptyList())
            },
            trackChapter = mockk(relaxed = true),
            downloadManager = downloadManager,
            downloadCache = mockk(relaxed = true) { every { changes } returns MutableStateFlow(Unit) },
            getMangaAndChapters = getMangaWithChapters,
            getDuplicateLibraryManga = GetDuplicateLibraryManga(mangaRepo),
            getAvailableScanlators = getAvailableScanlators,
            getExcludedScanlators = getExcludedScanlators,
            setExcludedScanlators = SetExcludedScanlators(mangaDb),
            setMangaChapterFlags = SetMangaChapterFlags(mangaRepo),
            setMangaDefaultChapterFlags = mockk(relaxed = true),
            setReadStatus = mockk(relaxed = true),
            updateChapter = updateChapter,
            updateManga = updateManga,
            syncChaptersWithSource = syncChaptersWithSource,
            getCategories = GetMangaCategories(MangaCategoryRepositoryImpl(mangaDb)),
            getTracks = GetMangaTracks(
                mockk(relaxed = true) {
                    coEvery { getTracksByMangaId(any()) } returns emptyList()
                    every { getTracksByMangaIdAsFlow(any()) } returns MutableStateFlow(emptyList())
                },
            ),
            addTracks = AddMangaTracks(
                mockk(relaxed = true),
                mockk(relaxed = true),
                mockk(relaxed = true),
                mockk(relaxed = true),
            ),
            setMangaCategories = mockk(relaxed = true),
            mangaRepository = mangaRepo,
            filterChaptersForDownload = mockk(relaxed = true),
            sourceManager = mockSourceManager,
            extensionManager = mockExtensionManager,
            sourcePreferences = sourcePreferences,
            basePreferences = basePreferences,
            readingStore = readingStore,
            networkToLocalManga = NetworkToLocalManga(mangaRepo),
            getMangaByUrlAndSourceId = GetMangaByUrlAndSourceId(mangaRepo),
            ioDispatcher = testDispatcher,
        )
    }

    private suspend fun seedPrimaryManga(
        sourceId: Long = 101L,
        title: String = "Berserk",
        author: String? = "Kentaro Miura",
        favorite: Boolean = true,
        withReadChapter: Boolean = true,
    ): Long {
        val insertedId = mangaRepo.insertManga(
            Manga.create().copy(
                source = sourceId,
                url = "/orig/$sourceId/$title",
                title = title,
                author = author,
                favorite = favorite,
                initialized = true,
                viewerFlags = 4L,
            ),
        )!!
        if (withReadChapter) {
            mangaDb.await {
                chaptersQueries.insert(
                    mangaId = insertedId,
                    url = "/orig/ch1",
                    name = "Ch. 1",
                    scanlator = "OrigScan",
                    read = true,
                    bookmark = true,
                    lastPageRead = 12L,
                    chapterNumber = 1.0,
                    sourceOrder = 0L,
                    dateFetch = 1000L,
                    dateUpload = 1000L,
                    version = 1L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
                )
            }
        }
        return insertedId
    }

    private suspend fun awaitState(
        model: MangaScreenModel,
        predicate: (MangaScreenModel.State.Success) -> Boolean,
    ): MangaScreenModel.State.Success {
        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline) {
            testDispatcher.scheduler.runCurrent()
            val s = model.state.value as? MangaScreenModel.State.Success
            if (s != null && predicate(s)) return s
            kotlinx.coroutines.withContext(Dispatchers.Default) {
                kotlinx.coroutines.delay(10)
            }
        }
        testDispatcher.scheduler.advanceUntilIdle()
        return model.state.value as MangaScreenModel.State.Success
    }

    private suspend fun awaitSuccess(
        model: MangaScreenModel,
        expectedSourceId: Long? = null,
    ): MangaScreenModel.State.Success {
        return awaitState(model) { s ->
            !s.isRefreshingData &&
                !s.isSourceChaptersLoading &&
                (expectedSourceId == null || s.selectedSourceId == expectedSourceId)
        }
    }

    private suspend fun insertReadingObservation(
        sourceId: Long,
        session: String,
        kind: ReadingKind,
        timeMs: Long,
        chapterId: Long? = 1L,
        work: String = "manga:$sourceId:1:hash",
        contextTag: String = "",
    ) {
        val obs = ReadingObservation(
            work = work,
            source = sourceId,
            session = session,
            kind = kind,
            time = timeMs,
            chapter = chapterId,
            context = contextTag,
        )
        animeDb.await {
            ytie_readingQueries.recordReading(
                obs.key,
                obs.time,
                obs.work,
                kotlinx.serialization.json.Json.encodeToString(ReadingObservation.serializer(), obs),
            )
        }
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `successful reading session counting deduplicates sessions and excludes visible, local, missing chapter, and imported`() = runTest(
        testDispatcher,
    ) {
        // 2 distinct ENGAGED sessions + duplicate ENGAGED in s1 on source 201
        insertReadingObservation(201L, "s1", ReadingKind.ENGAGED, baseTime + 100L)
        insertReadingObservation(201L, "s1", ReadingKind.ENGAGED, baseTime + 150L, chapterId = 2L)
        insertReadingObservation(201L, "s2", ReadingKind.ENGAGED, baseTime + 200L)
        // Only VISIBLE on 202 (must not count)
        insertReadingObservation(202L, "s3", ReadingKind.VISIBLE, baseTime + 300L)
        // IMPRESSION / DETAILS / LIBRARY_ADD on 203 (must not count)
        insertReadingObservation(203L, "s4", ReadingKind.IMPRESSION, baseTime + 400L)
        insertReadingObservation(203L, "s5", ReadingKind.DETAILS, baseTime + 410L)
        insertReadingObservation(203L, "s6", ReadingKind.LIBRARY_ADD, baseTime + 420L)
        // Local source 0 and -1 excluded
        insertReadingObservation(0L, "s7", ReadingKind.ENGAGED, baseTime + 500L)
        insertReadingObservation(-1L, "s8", ReadingKind.ENGAGED, baseTime + 510L)
        // Imported / null chapter excluded
        insertReadingObservation(204L, "s9", ReadingKind.ENGAGED, baseTime + 600L, chapterId = null)
        insertReadingObservation(205L, "s10", ReadingKind.ENGAGED, baseTime + 700L, contextTag = "imported")
        // 2 distinct ENGAGED sessions on 206 with newer recency than 201 -> wins tie-break
        insertReadingObservation(206L, "s11", ReadingKind.ENGAGED, baseTime + 800L)
        insertReadingObservation(206L, "s12", ReadingKind.ENGAGED, baseTime + 900L)

        val stats = readingStore.successfulSourceUsageStats()
        assertEquals(listOf(206L, 201L), stats.map { it.sourceId })
        assertEquals(2L, stats[0].sessionCount)
        assertEquals(baseTime + 900L, stats[0].lastLoadedUtcMs)
        assertEquals(2L, stats[1].sessionCount)
        assertEquals(baseTime + 200L, stats[1].lastLoadedUtcMs)
    }

    @Test
    fun `rankCandidates enforces API 1_4_to_1_5, disabled, NSFW, language, and multi-source extension fallback`() {
        val srcEn = fakeMangaHttpSource(-501L, "Multi (EN)", lang = "en")
        val srcEnMirror = fakeMangaHttpSource(-502L, "Multi Mirror (EN)", lang = "en")
        val srcEs = fakeMangaHttpSource(-503L, "Multi (ES)", lang = "es")
        val srcIncompatibleApi = fakeMangaHttpSource(601L, "Old API", lang = "en")
        val srcNsfw = fakeMangaHttpSource(602L, "Restricted Ext", lang = "en")
        val exts = listOf(
            installedExt("ext.multi", "Multi Ext", listOf(srcEn, srcEnMirror, srcEs), libVersion = 1.5),
            installedExt("ext.old", "Old Ext", listOf(srcIncompatibleApi), libVersion = 1.3),
            installedExt("ext.nsfw", "NSFW Ext", listOf(srcNsfw), libVersion = 1.4, isNsfw = true),
        )
        val stats = listOf(
            SourceUsageStat(srcEn.id, sessionCount = 8L, lastLoadedUtcMs = 500L),
            SourceUsageStat(srcIncompatibleApi.id, sessionCount = 20L, lastLoadedUtcMs = 900L),
            SourceUsageStat(srcNsfw.id, sessionCount = 15L, lastLoadedUtcMs = 800L),
        )

        val ranked = MangaAdaptiveSourceSelector.rankCandidates(
            installedExtensions = exts,
            usageStats = stats,
            disabledSources = setOf(srcEn.id.toString()),
            enabledLanguages = setOf("all"),
            showNsfwSource = false,
        )
        assertEquals(listOf(srcEnMirror.id), ranked.map { it.source.id })
    }

    @Test
    fun `CanonicalMangaMatcher rejects author mismatch, format mismatch, substring similarity, and ambiguous ties`() {
        val target = Manga.create().copy(title = "Monster", author = "Naoki Urasawa")

        // Contradictory author rejected
        val wrongAuthor = SManga.create().apply {
            url = "/m/1"
            title = "Monster"
            author = "Different Author"
        }
        assertNull(CanonicalMangaMatcher.matchProvider(target, listOf(wrongAuthor)))

        // Edition/format mismatch rejected
        val novelEdition = SManga.create().apply {
            url = "/m/2"
            title = "Monster (Novel)"
            author = "Naoki Urasawa"
        }
        assertNull(CanonicalMangaMatcher.matchProvider(target, listOf(novelEdition)))

        // Mere substring / similar title rejected
        val similarTitle = SManga.create().apply {
            url = "/m/3"
            title = "Monster Hunter"
            author = "Naoki Urasawa"
        }
        assertNull(CanonicalMangaMatcher.matchProvider(target, listOf(similarTitle)))

        // Ambiguous tie between two matching candidates rejected
        val candA = SManga.create().apply {
            url = "/m/a"
            title = "Monster"
        }
        val candB = SManga.create().apply {
            url = "/m/b"
            title = "Monster"
        }
        assertNull(CanonicalMangaMatcher.matchProvider(target, listOf(candA, candB)))

        // Unambiguous exact match with creator corroboration succeeds
        val exact = SManga.create().apply {
            url = "/m/exact"
            title = "Monster"
            author = "Urasawa Naoki"
        }
        assertEquals(
            "/m/exact",
            CanonicalMangaMatcher.matchProvider(target, listOf(wrongAuthor, novelEdition, exact))?.url,
        )
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `most-used eligible source auto-selects without migrating library entry or overwriting chapters and progress`() = runTest(
        testDispatcher,
    ) {
        val srcOrig = fakeMangaHttpSource(101L, "Original Source")
        val srcPreferred = fakeMangaHttpSource(
            202L,
            "Preferred Source",
            chapters = listOf(
                SChapter.create().apply {
                    url = "/pref/ch1"
                    name = "Ch. 1"
                    chapter_number = 1f
                },
                SChapter.create().apply {
                    url = "/pref/ch2"
                    name = "Ch. 2"
                    chapter_number = 2f
                },
            ),
        )
        installedExtensionsFlow.value = listOf(
            installedExt("ext.orig", "Original Ext", listOf(srcOrig)),
            installedExt("ext.pref", "Preferred Ext", listOf(srcPreferred)),
        )
        insertReadingObservation(202L, "sess-pref-1", ReadingKind.ENGAGED, baseTime + 1000L)

        val primaryId = seedPrimaryManga(sourceId = 101L, favorite = true, withReadChapter = true)
        val model = createModel(primaryId)
        val state = awaitSuccess(model, expectedSourceId = 202L)
        assertEquals(202L, state.selectedSourceId)
        assertTrue(state.isAutoSelectedSource)
        assertEquals(202L, state.source.id)
        assertEquals(2, state.chapters.size)
        // Manual override key was NOT written by adaptive selection
        assertEquals(-1L, sourcePreferences.mangaSelectedSourceId(primaryId).get())
        // Provider URL cached
        assertEquals("/manga/202/berserk", sourcePreferences.mangaProviderUrl(primaryId, 202L).get())

        // Original library manga and its read/bookmarked/page progress are 100% preserved
        val storedPrimary = mangaRepo.getMangaById(primaryId)
        assertEquals(101L, storedPrimary.source)
        assertTrue(storedPrimary.favorite)
        val origChapters = chapterRepo.getChapterByMangaId(primaryId)
        assertEquals(1, origChapters.size)
        assertTrue(origChapters.single().read)
        assertTrue(origChapters.single().bookmark)
        assertEquals(12L, origChapters.single().lastPageRead)
        assertEquals("OrigScan", origChapters.single().scanlator)

        // Switching back to original source restores original chapters and progress
        model.selectSource(101L)
        val restored = awaitSuccess(model, expectedSourceId = 101L)
        assertEquals(101L, restored.selectedSourceId)
        assertFalse(restored.isAutoSelectedSource)
        assertEquals(1, restored.chapters.size)
        assertTrue(restored.chapters.single().chapter.read)
        assertEquals(12L, restored.chapters.single().chapter.lastPageRead)
    }

    @Test
    fun `missing match falls back to next-ranked source and manual selection beats async adaptive matching`() =
        runTest(testDispatcher) {
            val gate = CompletableDeferred<MangasPage>()
            val srcMissing = fakeMangaHttpSource(101L, "Missing", searchCandidates = emptyList())
            val srcSlow = fakeMangaHttpSource(201L, "Slow Preferred", searchGate = gate)
            val srcNext = fakeMangaHttpSource(301L, "Next Ranked")
            val srcManual = fakeMangaHttpSource(401L, "Manual Choice")
            installedExtensionsFlow.value = listOf(
                installedExt("ext.1", "Missing", listOf(srcMissing)),
                installedExt("ext.2", "Slow", listOf(srcSlow)),
                installedExt("ext.3", "Next", listOf(srcNext)),
                installedExt("ext.4", "Manual", listOf(srcManual)),
            )
            insertReadingObservation(101L, "s1", ReadingKind.ENGAGED, baseTime + 300L)
            insertReadingObservation(101L, "s2", ReadingKind.ENGAGED, baseTime + 301L)
            insertReadingObservation(101L, "s3", ReadingKind.ENGAGED, baseTime + 302L)
            insertReadingObservation(301L, "s4", ReadingKind.ENGAGED, baseTime + 100L)

            val primaryId = seedPrimaryManga(sourceId = 401L, favorite = true)
            val modelNext = createModel(primaryId)
            assertEquals(301L, awaitSuccess(modelNext, expectedSourceId = 301L).selectedSourceId)
            modelNext.onDispose()

            // Now test manual override beating an in-flight slow preferred source
            insertReadingObservation(201L, "s5", ReadingKind.ENGAGED, baseTime + 500L)
            insertReadingObservation(201L, "s6", ReadingKind.ENGAGED, baseTime + 501L)
            insertReadingObservation(201L, "s7", ReadingKind.ENGAGED, baseTime + 502L)
            insertReadingObservation(201L, "s8", ReadingKind.ENGAGED, baseTime + 503L)

            val modelManual = createModel(primaryId)
            awaitSuccess(modelManual)
            modelManual.selectSource(401L)
            gate.complete(
                MangasPage(
                    listOf(
                        SManga.create().apply {
                            title = "Berserk"
                            url = "/manga/201/late"
                        },
                    ),
                    false,
                ),
            )
            assertEquals(401L, awaitSuccess(modelManual, expectedSourceId = 401L).selectedSourceId)
            assertEquals(401L, sourcePreferences.mangaSelectedSourceId(primaryId).get())
            modelManual.onDispose()

            // Reopening preserves manual selection over 201L
            val reopened = createModel(primaryId)
            assertEquals(401L, awaitSuccess(reopened, expectedSourceId = 401L).selectedSourceId)
            reopened.onDispose()
        }

    @Test
    fun `offline fallback, rapid dispose, incognito suppression, local source preservation, and evidence deletion`() =
        runTest(testDispatcher) {
            val slowGate = CompletableDeferred<MangasPage>()
            val srcOffline = fakeMangaHttpSource(501L, "Offline", throwOnSearch = IOException("Offline"))
            val srcSlow = fakeMangaHttpSource(502L, "Slow", searchGate = slowGate)
            val srcOrig = fakeMangaHttpSource(503L, "Original")
            installedExtensionsFlow.value = listOf(
                installedExt("ext.off", "Offline", listOf(srcOffline)),
                installedExt("ext.orig", "Original", listOf(srcOrig)),
            )
            insertReadingObservation(501L, "so1", ReadingKind.ENGAGED, baseTime + 200L)
            val primaryId = seedPrimaryManga(sourceId = 503L, favorite = true, withReadChapter = true)

            // Offline fallback preserves original source and cached chapter
            val offlineModel = createModel(primaryId)
            val offlineState = awaitSuccess(offlineModel, expectedSourceId = 503L)
            assertEquals(503L, offlineState.selectedSourceId)
            assertEquals(1, offlineState.chapters.size)
            offlineModel.onDispose()

            // Rapid dispose cancels in-flight search so stale result never writes cache
            installedExtensionsFlow.value = listOf(installedExt("ext.slow", "Slow", listOf(srcSlow)))
            insertReadingObservation(502L, "ss1", ReadingKind.ENGAGED, baseTime + 300L)
            insertReadingObservation(502L, "ss2", ReadingKind.ENGAGED, baseTime + 301L)
            val rapidModel = createModel(primaryId)
            awaitSuccess(rapidModel)
            rapidModel.onDispose()
            slowGate.complete(
                MangasPage(
                    listOf(
                        SManga.create().apply {
                            title = "Berserk"
                            url = "/late"
                        },
                    ),
                    false,
                ),
            )
            advanceUntilIdle()
            assertEquals("", sourcePreferences.mangaProviderUrl(primaryId, 502L).get())
            rapidModel.selectSource(502L)
            assertEquals(-1L, sourcePreferences.mangaSelectedSourceId(primaryId).get())

            // Incognito suppresses adaptive selection
            installedExtensionsFlow.value = listOf(
                installedExt("ext.orig", "Original", listOf(srcOrig)),
                installedExt("ext.slow", "Slow", listOf(srcSlow)),
            )
            basePreferences.incognitoMode().set(true)
            val incognitoModel = createModel(primaryId)
            assertEquals(503L, awaitSuccess(incognitoModel, expectedSourceId = 503L).selectedSourceId)
            incognitoModel.onDispose()
            basePreferences.incognitoMode().set(false)

            // LocalMangaSource is never overridden
            val localMangaId = seedPrimaryManga(sourceId = LocalMangaSource.ID, title = "Local Comic", favorite = true)
            val localSource = mockk<LocalMangaSource>(relaxed = true) {
                every { id } returns LocalMangaSource.ID
                every { name } returns "Local manga"
            }
            every { mockSourceManager.getOrStub(LocalMangaSource.ID) } returns localSource
            val localModel = createModel(localMangaId)
            assertEquals(LocalMangaSource.ID, awaitSuccess(localModel).source.id)
            localModel.onDispose()

            // Deleting reading evidence removes its ranking influence immediately
            assertTrue(readingStore.successfulSourceUsageStats().isNotEmpty())
            readingStore.delete()
            assertTrue(readingStore.successfulSourceUsageStats().isEmpty())
        }

    @Test
    fun `profile switch isolates reading store stats`() = runTest(testDispatcher) {
        insertReadingObservation(701L, "p1", ReadingKind.ENGAGED, baseTime + 500L)
        assertEquals(1, readingStore.successfulSourceUsageStats().size)

        // Switching active profile in LocalProfileStore makes prior frozen profile non-current
        assertTrue(profileStore.activate(LocalPrincipal("firebase", "https://example", "other-user")))
        assertFalse(readingStore.hasCurrentOwner())
        assertTrue(readingStore.successfulSourceUsageStats().isEmpty())
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Config(qualifiers = "w400dp-h1000dp")
    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `manga adaptive source setting defaults enabled without activating reading consent and shows preferred source`() {
        Dispatchers.resetMain()
        val liveReadingStore = ReadingStore(
            db = animeDb,
            owner = profileStore,
            prefs = ytiePreferences,
            base = basePreferences,
            cache = rankCache,
            anime = TasteFusionRepositoryImpl(animeDb),
            incognito = incognitoState,
            ioDispatcher = kotlinx.coroutines.test.UnconfinedTestDispatcher(),
        )
        Injekt.addSingleton(liveReadingStore)
        val src = fakeMangaHttpSource(901L, "MangaDex")
        installedExtensionsFlow.value = listOf(installedExt("ext.md", "MangaDex Ext", listOf(src)))
        runBlocking {
            insertReadingObservation(901L, "s-md", ReadingKind.ENGAGED, baseTime + 1000L)
        }

        // Reading consent and autoSelectPreferredMangaSource are both ON by default for local-only storage
        assertTrue(sourcePreferences.autoSelectPreferredMangaSource().get())
        assertTrue(ytiePreferences.reading().get())

        val label = runBlocking {
            resolvePreferredMangaSourceLabel(mockExtensionManager, liveReadingStore, sourcePreferences)
        }
        assertEquals("MangaDex Ext (MangaDex)", label)

        compose.setContent {
            MaterialTheme {
                Navigator(PersonalizationSettingsScreen) {
                    ReadingPreferences(
                        sourcePreferences = sourcePreferences,
                        mangaExtensionManager = mockExtensionManager,
                        store = liveReadingStore,
                    )
                }
            }
        }
        compose.onNodeWithText("Details & Diagnostics").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Automatically select preferred manga source"))
        val expectedSubtitle =
            "Prefer compatible sources based on your successful reading history. Current preferred: MangaDex Ext " +
                "(MangaDex)"
        compose.waitUntil(timeoutMillis = 3_000L) {
            compose.onAllNodesWithText(expectedSubtitle).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(expectedSubtitle).assertIsDisplayed()
        compose.onNodeWithText("Automatically select preferred manga source").assertIsOn()
        compose.onNodeWithText("Automatically select preferred manga source").performClick()
        compose.waitForIdle()
        assertFalse(sourcePreferences.autoSelectPreferredMangaSource().get())
        assertTrue(ytiePreferences.reading().get())
        compose.onNodeWithText("Automatically select preferred manga source").assertIsOff()
    }

    @Test
    fun `manual candidate selection bypasses ambiguous matcher and persists binding across reopen`() =
        runTest(testDispatcher) {
            val srcOrig = fakeMangaHttpSource(801L, "Original Source")
            val manualCandidate = SManga.create().apply {
                url = "/series/custom-scanlation-alias"
                title = "Completely Renamed Scanlation Title"
                author = "Eunmilhi"
            }
            val altChapters = listOf(
                SChapter.create().apply {
                    url = "/custom/ch1"
                    name = "Ch. 1"
                    chapter_number = 1f
                },
            )
            val srcAlt = fakeMangaHttpSource(
                802L,
                "Asura Scans",
                searchCandidates = emptyList(),
                chapters = altChapters,
            )
            coEvery { srcAlt.getSearchManga(1, "Renamed", any()) } returns MangasPage(
                listOf(manualCandidate, manualCandidate),
                false,
            )
            installedExtensionsFlow.value = listOf(
                installedExt("ext.orig", "Original Ext", listOf(srcOrig)),
                installedExt("ext.alt", "Asura Ext", listOf(srcAlt)),
            )

            val primaryId = seedPrimaryManga(
                sourceId = 801L,
                title = "Blink Master of the Magic Academy",
                favorite = true,
            )
            val model = createModel(primaryId)
            awaitSuccess(model, expectedSourceId = 801L)

            // Auto-match fails with NotFound and surfaces manualSourceId without dead-ending
            model.selectSource(802L)
            val unmatchedState = awaitState(model) {
                !it.isSourceChaptersLoading && it.manualMatchSourceId == 802L
            }
            assertEquals(802L, unmatchedState.manualMatchSourceId)
            assertNotNull(unmatchedState.sourceSelectionError)

            // User searches manually inside the Source Switcher and gets deduplicated candidates
            model.searchManualCandidates(802L, "Renamed")
            val searchedState = awaitState(model) {
                !it.isManualSearching && it.manualMatchCandidates.isNotEmpty()
            }
            assertEquals(
                listOf(manualCandidate.url),
                searchedState.manualMatchCandidates.map { it.url },
            )

            // Selecting the candidate binds directly, bypasses CanonicalMangaMatcher, and persists
            model.selectManualCandidate(802L, manualCandidate)
            val boundState = awaitSuccess(model, expectedSourceId = 802L)
            assertEquals(802L, boundState.selectedSourceId)
            assertEquals(1, boundState.chapters.size)
            assertEquals(802L, sourcePreferences.mangaSelectedSourceId(primaryId).get())
            assertEquals(
                manualCandidate.url,
                sourcePreferences.mangaProviderUrl(primaryId, 802L).get(),
            )
            assertNull(boundState.manualMatchSourceId)
            assertNull(boundState.sourceSelectionError)
            model.onDispose()

            // Reopening restores the persisted binding directly without failing CanonicalMangaMatcher
            val reopened = createModel(primaryId)
            val reopenedState = awaitSuccess(reopened, expectedSourceId = 802L)
            assertEquals(802L, reopenedState.selectedSourceId)
            assertEquals(manualCandidate.url, reopenedState.activeSourceManga.url)
            assertEquals(1, reopenedState.chapters.size)
            reopened.onDispose()
        }

    @Test
    fun `single unmatched search candidate auto-selects after bounded details hydration`() =
        runTest(testDispatcher) {
            val srcOrig = fakeMangaHttpSource(811L, "Original Source")
            val searchCard = SManga.create().apply {
                url = "/series/elf-mage"
                title = "Elf Mage Tale"
            }
            val hydratedDetails = SManga.create().apply {
                url = "/series/elf-mage"
                title = "Elf Mage Tale"
                author = "Yamada, Kanehito (Story)"
                description = "Alternative: Frieren: Beyond Journey's End\nReleased: 2020"
            }
            val srcAlt = fakeMangaHttpSource(
                812L,
                "ScanSrc",
                searchCandidates = listOf(searchCard),
                chapters = listOf(
                    SChapter.create().apply {
                        url = "/elf/ch1"
                        name = "Ch. 1"
                        chapter_number = 1f
                    },
                ),
            )
            coEvery { srcAlt.getMangaDetails(searchCard) } returns hydratedDetails
            coEvery { srcAlt.getMangaUpdate(searchCard, emptyList(), true, false) } returns
                eu.kanade.tachiyomi.source.model.SMangaUpdate(hydratedDetails, emptyList())
            installedExtensionsFlow.value = listOf(
                installedExt("ext.orig", "Original Ext", listOf(srcOrig)),
                installedExt("ext.alt", "Scan Ext", listOf(srcAlt)),
            )

            val primaryId = seedPrimaryManga(
                sourceId = 811L,
                title = "Frieren: Beyond Journey's End",
                author = "Kanehito Yamada",
                favorite = true,
            )
            val model = createModel(primaryId)
            awaitSuccess(model, expectedSourceId = 811L)

            model.selectSource(812L)
            val resolved = awaitSuccess(model, expectedSourceId = 812L)
            assertEquals(812L, resolved.selectedSourceId)
            assertEquals("/series/elf-mage", resolved.activeSourceManga.url)
            assertEquals(1, resolved.chapters.size)
            assertNull(resolved.manualMatchSourceId)
            assertNull(resolved.sourceSelectionError)
            model.onDispose()
        }

    @Test
    fun `hydrated details with last first author is not rejected by verifyDetailsCompatible`() =
        runTest(testDispatcher) {
            val srcOrig = fakeMangaHttpSource(821L, "Original Source")
            val searchCard = SManga.create().apply {
                url = "/series/berserk-comma"
                title = "Berserk"
            }
            val hydratedDetails = SManga.create().apply {
                url = "/series/berserk-comma"
                title = "Berserk"
                author = "Miura, Kentaro"
            }
            val srcAlt = fakeMangaHttpSource(
                822L,
                "Comma Author Src",
                searchCandidates = listOf(searchCard),
            )
            coEvery { srcAlt.getMangaUpdate(searchCard, emptyList(), true, false) } returns
                eu.kanade.tachiyomi.source.model.SMangaUpdate(hydratedDetails, emptyList())
            installedExtensionsFlow.value = listOf(
                installedExt("ext.orig", "Original Ext", listOf(srcOrig)),
                installedExt("ext.alt", "Comma Ext", listOf(srcAlt)),
            )

            val primaryId = seedPrimaryManga(
                sourceId = 821L,
                title = "Berserk",
                author = "Kentaro Miura",
                favorite = true,
            )
            val model = createModel(primaryId)
            awaitSuccess(model, expectedSourceId = 821L)

            model.selectSource(822L)
            val resolved = awaitSuccess(model, expectedSourceId = 822L)
            assertEquals(822L, resolved.selectedSourceId)
            assertEquals("/series/berserk-comma", resolved.activeSourceManga.url)
            assertNull(resolved.sourceSelectionError)
            model.onDispose()
        }

    @Test
    fun `cold start fallbackLastUsedSourceId and local selection stats work with incognito suppression`() =
        runTest(testDispatcher) {
            val srcA = fakeMangaHttpSource(911L, "Source A", lang = "en")
            val srcASibling = fakeMangaHttpSource(912L, "Source A Mirror", lang = "en")
            val srcB = fakeMangaHttpSource(913L, "Source B", lang = "en")
            val exts = listOf(
                installedExt("ext.a", "Ext A", listOf(srcA, srcASibling)),
                installedExt("ext.b", "Ext B", listOf(srcB)),
            )
            installedExtensionsFlow.value = exts

            // Cold-start fallback seeds direct source followed by sibling
            val coldRanked = MangaAdaptiveSourceSelector.rankCandidates(
                installedExtensions = exts,
                usageStats = emptyList(),
                disabledSources = emptySet(),
                enabledLanguages = setOf("en"),
                fallbackLastUsedSourceId = srcA.id,
            )
            assertEquals(listOf(srcA.id, srcASibling.id), coldRanked.map { it.source.id })

            val primaryId = seedPrimaryManga(sourceId = 911L, favorite = true, withReadChapter = true)

            // Incognito suppresses recording manual selection stats
            basePreferences.incognitoMode().set(true)
            val incogModel = createModel(primaryId)
            awaitSuccess(incogModel, expectedSourceId = 911L)
            incogModel.selectSource(913L)
            awaitSuccess(incogModel, expectedSourceId = 913L)
            assertEquals(-1L, sourcePreferences.lastUsedMangaSource().get())
            assertTrue(sourcePreferences.getMangaSourceSelectionStats().isEmpty())
            incogModel.onDispose()

            // Non-incognito manual selection records stats and teaches auto-select for a new unpinned manga
            basePreferences.incognitoMode().set(false)
            val manualId = seedPrimaryManga(sourceId = 911L, title = "Berserk", favorite = true, withReadChapter = true)
            val manualModel = createModel(manualId)
            awaitSuccess(manualModel, expectedSourceId = 911L)
            manualModel.selectSource(913L)
            val manualState = awaitSuccess(manualModel, expectedSourceId = 913L)
            assertFalse(manualState.isAutoSelectedSource)
            assertEquals(913L, sourcePreferences.lastUsedMangaSource().get())
            assertEquals(1L, sourcePreferences.getMangaSourceSelectionStats()[913L]?.first)
            manualModel.onDispose()

            val secondId = seedPrimaryManga(sourceId = 911L, title = "Berserk", favorite = true, withReadChapter = true)
            val autoModel = createModel(secondId)
            val autoState = awaitSuccess(autoModel, expectedSourceId = 913L)
            assertEquals(913L, autoState.selectedSourceId)
            assertTrue(autoState.isAutoSelectedSource)
            autoModel.onDispose()

            sourcePreferences.clearSourceSelectionStats()
            assertTrue(sourcePreferences.getMangaSourceSelectionStats().isEmpty())
        }
}
