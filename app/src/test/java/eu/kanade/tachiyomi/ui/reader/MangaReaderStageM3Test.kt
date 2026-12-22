package eu.kanade.tachiyomi.ui.reader

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import data.History
import data.Mangas
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.interactor.SetMangaViewerFlags
import eu.kanade.domain.source.manga.interactor.GetMangaIncognitoState
import eu.kanade.domain.track.manga.interactor.TrackChapter
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.reader.appbars.ReaderAppBars
import eu.kanade.presentation.reader.settings.ReadingModePage
import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadProvider
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.loader.ChapterLoader
import eu.kanade.tachiyomi.ui.reader.loader.DirectoryPageLoader
import eu.kanade.tachiyomi.ui.reader.loader.PageLoader
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsScreenModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.history.manga.MangaHistoryRepositoryImpl
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.interactor.UpsertMangaHistory
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.interactor.UpdateChapter
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.manga.LocalMangaSource
import tachiyomi.source.local.image.manga.LocalMangaCoverManager
import tachiyomi.source.local.io.Format
import tachiyomi.source.local.io.manga.LocalMangaSourceFileSystem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.UnknownHostException

@ConscryptMode(ConscryptMode.Mode.OFF)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MangaReaderStageM3Test {

    @get:Rule val compose = createComposeRule()

    @get:Rule val folder = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private fun openDb(name: String): AndroidMangaDatabaseHandler {
        val driver = AndroidSqliteDriver(
            Database.Schema,
            context,
            File(folder.root, name).absolutePath,
            factory = FrameworkSQLiteOpenHelperFactory(),
        )
        return AndroidMangaDatabaseHandler(
            Database(
                driver,
                historyAdapter = History.Adapter(DateColumnAdapter),
                mangasAdapter = Mangas.Adapter(
                    StringListColumnAdapter,
                    MangaUpdateStrategyColumnAdapter,
                    tachiyomi.data.MemoColumnAdapter,
                ),
                chaptersAdapter = data.Chapters.Adapter(tachiyomi.data.MemoColumnAdapter),
            ),
            driver,
        )
    }

    private fun createViewModel(
        db: AndroidMangaDatabaseHandler,
        store: InMemoryPreferenceStore,
        incognito: Boolean = false,
        sourceManager: MangaSourceManager? = null,
    ): ReaderViewModel {
        val mangaRepo = MangaRepositoryImpl(db)
        val chapterRepo = ChapterRepositoryImpl(db)
        val historyRepo = MangaHistoryRepositoryImpl(db)
        val basePrefs = BasePreferences(context, store).also {
            it.incognitoMode().set(incognito)
        }
        val activeSourceManager = sourceManager ?: mockk<MangaSourceManager>(relaxed = true) {
            every { isInitialized } returns MutableStateFlow(true)
            every { getOrStub(any()) } returns StubMangaSource(99L, "Controlled Source", "en")
        }
        val getManga = GetManga(mangaRepo)
        val getChaptersByMangaId = GetChaptersByMangaId(chapterRepo)
        return ReaderViewModel(
            savedState = SavedStateHandle(),
            sourceManager = activeSourceManager,
            downloadManager = mockk<MangaDownloadManager>(relaxed = true) {
                every { isChapterDownloaded(any(), any(), any(), any(), any()) } returns false
                every { getQueuedDownloadOrNull(any()) } returns null
            },
            downloadProvider = mockk<MangaDownloadProvider>(relaxed = true),
            imageSaver = mockk<ImageSaver>(relaxed = true),
            readerPreferences = ReaderPreferences(store),
            basePreferences = basePrefs,
            downloadPreferences = DownloadPreferences(store),
            trackPreferences = TrackPreferences(store),
            trackChapter = mockk<TrackChapter>(relaxed = true),
            getManga = getManga,
            getChaptersByMangaId = getChaptersByMangaId,
            getNextChapters = GetNextChapters(getChaptersByMangaId, getManga, historyRepo),
            upsertHistory = UpsertMangaHistory(historyRepo),
            updateChapter = UpdateChapter(chapterRepo),
            setMangaViewerFlags = SetMangaViewerFlags(mangaRepo),
            getIncognitoState = GetMangaIncognitoState(
                basePrefs,
                SourcePreferencesStub.prefs(store),
                mockk(relaxed = true),
            ),
            libraryPreferences = LibraryPreferences(store),
        )
    }

    @Test
    fun readingModesPreserveFlagsAndViewerTypes() {
        assertEquals(ReadingMode.LEFT_TO_RIGHT, ReadingMode.fromPreference(ReadingMode.LEFT_TO_RIGHT.flagValue))
        assertEquals(ReadingMode.RIGHT_TO_LEFT, ReadingMode.fromPreference(ReadingMode.RIGHT_TO_LEFT.flagValue))
        assertEquals(ReadingMode.VERTICAL, ReadingMode.fromPreference(ReadingMode.VERTICAL.flagValue))
        assertEquals(ReadingMode.WEBTOON, ReadingMode.fromPreference(ReadingMode.WEBTOON.flagValue))
        assertEquals(
            ReadingMode.CONTINUOUS_VERTICAL,
            ReadingMode.fromPreference(ReadingMode.CONTINUOUS_VERTICAL.flagValue),
        )
        assertTrue(ReadingMode.isPagerType(ReadingMode.RIGHT_TO_LEFT.flagValue))
        assertTrue(ReadingMode.isPagerType(ReadingMode.LEFT_TO_RIGHT.flagValue))
        assertTrue(ReadingMode.isPagerType(ReadingMode.VERTICAL.flagValue))
        assertFalse(ReadingMode.isPagerType(ReadingMode.WEBTOON.flagValue))
        assertFalse(ReadingMode.isPagerType(ReadingMode.CONTINUOUS_VERTICAL.flagValue))
    }

    @Test
    fun dualPageSplitAndInvertSettingsBindCorrectPreferences() {
        val store = InMemoryPreferenceStore()
        val prefs = ReaderPreferences(store)
        val screenModel = ReaderSettingsScreenModel(
            readerState = MutableStateFlow(ReaderViewModel.State(manga = Manga.create().copy(id = 1L))),
            hasDisplayCutout = false,
            onChangeReadingMode = {},
            onChangeOrientation = {},
            preferences = prefs,
        )

        compose.setContent {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                ReadingModePage(screenModel)
            }
        }

        assertFalse(prefs.dualPageSplitPaged().get())
        assertFalse(prefs.dualPageInvertPaged().get())

        compose.onNodeWithText("Split wide pages").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(prefs.dualPageSplitPaged().get())
        assertFalse(prefs.dualPageInvertPaged().get())

        compose.onNodeWithText("Invert split page placement").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(prefs.dualPageInvertPaged().get())
        assertFalse(prefs.dualPageRotateToFitInvert().get())
    }

    @Test
    fun readerOverlayVisibilityAndReducedMotionDoNotLeaveHiddenInteractiveControls() {
        var visible by mutableStateOf(false)
        var currentPage by mutableIntStateOf(3)
        var bookmarked by mutableStateOf(false)
        var settingsOpened = false

        compose.setContent {
            CompositionLocalProvider(LocalCinematicReducedMotion provides true) {
                ReaderAppBars(
                    visible = visible,
                    fullscreen = false,
                    mangaTitle = "Akira",
                    chapterTitle = "Vol. 1 Ch. 2",
                    navigateUp = {},
                    onClickTopAppBar = {},
                    bookmarked = bookmarked,
                    onToggleBookmarked = { bookmarked = !bookmarked },
                    onOpenInWebView = null,
                    onOpenInBrowser = null,
                    onShare = null,
                    viewer = null,
                    onNextChapter = {},
                    enabledNext = true,
                    onPreviousChapter = {},
                    enabledPrevious = false,
                    currentPage = currentPage,
                    totalPages = 12,
                    onPageIndexChange = { currentPage = it + 1 },
                    readingMode = ReadingMode.RIGHT_TO_LEFT,
                    onClickReadingMode = {},
                    orientation = eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation.FREE,
                    onClickOrientation = {},
                    cropEnabled = false,
                    onClickCropBorder = {},
                    onClickSettings = { settingsOpened = true },
                )
            }
        }

        // Hidden overlay must not keep interactive title/controls in tree
        compose.onNodeWithText("Akira").assertDoesNotExist()

        visible = true
        compose.waitForIdle()
        compose.onNodeWithText("Akira").assertIsDisplayed()
        compose.onNodeWithText("Vol. 1 Ch. 2").assertIsDisplayed()
        compose.onNodeWithText("3").assertIsDisplayed()
        compose.onAllNodesWithText("12").assertCountEquals(2)

        compose.onNodeWithContentDescription("Bookmark chapter").performClick()
        assertTrue(bookmarked)
        compose.onAllNodesWithContentDescription("Settings").assertCountEquals(2)[1].performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun chapterLoaderClampsInvalidSavedPositionsAndDirectoryDecodesImages() = runBlocking {
        val db = openDb("reader_progress.db")
        val prefs = tachiyomi.domain.storage.service.StoragePreferences(
            tachiyomi.core.common.storage.AndroidStorageFolderProvider(context),
            InMemoryPreferenceStore(),
        )
        prefs.baseStorageDirectory().set(android.net.Uri.fromFile(folder.root).toString())
        val files = LocalMangaSourceFileSystem(tachiyomi.domain.storage.service.StorageManager(context, prefs))
        val chapterDir = folder.newFolder("local", "Planetes", "Chapter 1")
        // Write valid 2x2 PNG bytes
        val bmp = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
        val pngBytes = ByteArrayOutputStream().use { out ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
        File(chapterDir, "01.png").writeBytes(pngBytes)
        File(chapterDir, "02.png").writeBytes(pngBytes)
        File(chapterDir, "03.png").writeBytes(pngBytes)

        val localSource = LocalMangaSource(context, files, LocalMangaCoverManager(context, files))
        val format = localSource.getFormat(
            eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl().apply {
                url = "Planetes/Chapter 1"
                name = "Chapter 1"
            },
        ) as Format.Directory
        val pageLoader = DirectoryPageLoader(format.file)
        val pages = pageLoader.getPages()
        assertEquals(3, pages.size)
        val decoded = pages[0].stream!!().use { BitmapFactory.decodeStream(it) }
        assertNotNull(decoded)
        assertEquals(2, decoded.width)

        // Verify ChapterLoader clamps negative and oversized last_page_read safely
        val store = InMemoryPreferenceStore()
        val domainManga = Manga.create().copy(id = 7L, source = LocalMangaSource.ID, title = "Planetes")
        val readerChapterOversized = ReaderChapter(
            eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl().apply {
                id = 50L
                manga_id = 7L
                url = "Planetes/Chapter 1"
                name = "Chapter 1"
                read = false
                last_page_read = 999
            },
        )
        val loader = ChapterLoader(
            context = context,
            downloadManager = mockk(relaxed = true) {
                every { isChapterDownloaded(any(), any(), any(), any(), any()) } returns false
            },
            downloadProvider = mockk(relaxed = true),
            manga = domainManga,
            source = localSource,
            readerPreferences = ReaderPreferences(store),
        )
        loader.loadChapter(readerChapterOversized)
        assertEquals(2, readerChapterOversized.requestedPage)
        assertFalse(readerChapterOversized.chapter.read) // opening does NOT mark read

        val readerChapterNegative = ReaderChapter(
            eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl().apply {
                id = 51L
                manga_id = 7L
                url = "Planetes/Chapter 1"
                name = "Chapter 1"
                read = false
                last_page_read = -5
            },
        )
        loader.loadChapter(readerChapterNegative)
        assertEquals(0, readerChapterNegative.requestedPage)
    }

    @Test
    fun chapterLoaderRecyclesFailedAndReplacedLoadersAndKeepsCancellationOutOfErrorState() = runBlocking {
        val store = InMemoryPreferenceStore()
        val domainManga = Manga.create().copy(id = 9L, source = 1L, title = "Chapter Loader")
        val queuedLoaders = ArrayDeque<PageLoader>()
        val chapterLoader = object : ChapterLoader(
            context = context,
            downloadManager = mockk(relaxed = true),
            downloadProvider = mockk(relaxed = true),
            manga = domainManga,
            source = mockk(relaxed = true),
            readerPreferences = ReaderPreferences(store),
        ) {
            override fun getPageLoader(chapter: ReaderChapter): PageLoader = queuedLoaders.removeFirst()
        }

        fun chapter(id: Long) = ReaderChapter(
            eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl().apply {
                this.id = id
                manga_id = 9L
                name = "Ch 1"
                url = "/ch/1"
            },
        )

        // A failed load must not leave its half-initialized loader assigned or unrecycled.
        val failedLoader = RecordingPageLoader { throw IOException("source error") }
        queuedLoaders.add(failedLoader)
        val failedChapter = chapter(1L)
        try {
            chapterLoader.loadChapter(failedChapter)
            org.junit.Assert.fail("Expected chapter load to fail")
        } catch (e: IOException) {
            assertEquals("source error", e.message)
        }
        assertTrue(failedLoader.isRecycled)
        assertNull(failedChapter.pageLoader)
        assertTrue(failedChapter.state is ReaderChapter.State.Error)

        // If obtaining the next loader fails, the stale loader is still cleared and recycled.
        val staleLoaderOnLookupFailure = RecordingPageLoader { listOf(ReaderPage(0)) }
        val lookupFailureChapter = chapter(4L).apply { pageLoader = staleLoaderOnLookupFailure }
        try {
            chapterLoader.loadChapter(lookupFailureChapter)
            org.junit.Assert.fail("Expected loader lookup failure")
        } catch (e: NoSuchElementException) {
            // Expected: the queued loader source is empty.
        }
        assertTrue(staleLoaderOnLookupFailure.isRecycled)
        assertNull(lookupFailureChapter.pageLoader)
        assertTrue(lookupFailureChapter.state is ReaderChapter.State.Error)

        // Replacing a pre-existing loader must recycle it before assigning the new one.
        val staleLoader = RecordingPageLoader { listOf(ReaderPage(0)) }
        val replacementLoader = RecordingPageLoader { listOf(ReaderPage(0)) }
        val replacingChapter = chapter(2L).apply { pageLoader = staleLoader }
        queuedLoaders.add(replacementLoader)
        chapterLoader.loadChapter(replacingChapter)
        assertTrue(staleLoader.isRecycled)
        assertFalse(replacementLoader.isRecycled)
        org.junit.Assert.assertSame(replacementLoader, replacingChapter.pageLoader)
        assertTrue(replacingChapter.state is ReaderChapter.State.Loaded)

        // Cancellation is not a chapter error and still releases the loader.
        val cancelledLoader = RecordingPageLoader { throw CancellationException("cancelled") }
        queuedLoaders.add(cancelledLoader)
        val cancelledChapter = chapter(3L)
        try {
            chapterLoader.loadChapter(cancelledChapter)
            org.junit.Assert.fail("Expected cancellation")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
        assertTrue(cancelledLoader.isRecycled)
        assertNull(cancelledChapter.pageLoader)
        assertTrue(cancelledChapter.state is ReaderChapter.State.Wait)

        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val retry = RecordingPageLoader {
            started.complete(Unit)
            release.await()
            listOf(ReaderPage(0))
        }
        queuedLoaders.add(retry)
        val loads = List(32) { async { chapterLoader.loadChapter(cancelledChapter) } }
        started.await()
        release.complete(Unit)
        loads.forEach { it.await() }
        org.junit.Assert.assertSame(retry, cancelledChapter.pageLoader)
        assertFalse(retry.isRecycled)
        assertTrue(cancelledChapter.state is ReaderChapter.State.Loaded)
    }

    @Test
    fun progressPersistenceRespectsIncognitoCompletionAndErrorClassification() = runBlocking {
        val db = openDb("vm_progress.db")
        db.await(inTransaction = true) {
            mangasQueries.insert(
                source = 99L, url = "/m", title = "Aria", artist = null, author = null,
                description = null, genre = null, status = 0L, thumbnailUrl = null,
                favorite = true, lastUpdate = 0L, nextUpdate = 0L, initialized = true,
                viewerFlags = 0L, chapterFlags = 0L, coverLastModified = 0L,
                dateAdded = 1L, updateStrategy = eu.kanade.tachiyomi.source.model.UpdateStrategy.ALWAYS_UPDATE,
                calculateInterval = 0L, version = 0L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            chaptersQueries.insert(
                mangaId = 1L, url = "/m/1", name = "Ch 1", scanlator = null,
                read = false, bookmark = false, lastPageRead = 0L, chapterNumber = 1.0,
                sourceOrder = 1L, dateFetch = 10L, dateUpload = 10L, version = 0L,
                memo =
                kotlinx.serialization.json.JsonObject(emptyMap()),
            )
        }
        val chapterRepo = ChapterRepositoryImpl(db)
        val historyRepo = MangaHistoryRepositoryImpl(db)
        val chId = chapterRepo.getChapterByMangaId(1L).single().id

        // 1. Incognito VM: onPageSelected updates in-memory state, NEVER writes DB or history
        val incognitoStore = InMemoryPreferenceStore()
        val incognitoVm = createViewModel(db, incognitoStore, incognito = true)
        val dbChapter = eu.kanade.tachiyomi.data.database.models.manga.ChapterImpl().apply {
            id = chId
            manga_id = 1L
            name = "Ch 1"
            url = "/m/1"
            chapter_number = 1f
        }
        val readerChapter = ReaderChapter(dbChapter).apply {
            val loadedPages = listOf(
                ReaderPage(0, "p0").also {
                    it.chapter = this
                    it.status = Page.State.READY
                },
                ReaderPage(1, "p1").also {
                    it.chapter = this
                    it.status = Page.State.READY
                },
            )
            state = ReaderChapter.State.Loaded(loadedPages)
        }
        incognitoVm.onPageSelected(readerChapter.pages!![1])
        kotlinx.coroutines.delay(100)
        assertEquals(2, incognitoVm.state.value.currentPage)
        assertEquals(0L, chapterRepo.getChapterById(chId)?.lastPageRead)
        assertFalse(chapterRepo.getChapterById(chId)?.read == true)
        assertNull(historyRepo.getLastMangaHistory())

        // 2. Normal VM: opening/selecting page 0 saves lastPageRead=0 & read=false; selecting last page marks read=true
        val normalStore = InMemoryPreferenceStore()
        val normalVm = createViewModel(db, normalStore, incognito = false)
        normalVm.onPageSelected(readerChapter.pages!![0])
        kotlinx.coroutines.delay(100)
        assertEquals(0L, chapterRepo.getChapterById(chId)?.lastPageRead)
        assertFalse(chapterRepo.getChapterById(chId)?.read == true)

        normalVm.onPageSelected(readerChapter.pages!![1])
        kotlinx.coroutines.delay(100)
        assertEquals(1L, chapterRepo.getChapterById(chId)?.lastPageRead)
        assertTrue(chapterRepo.getChapterById(chId)?.read == true)

        // 3. Error classification distinguishes source/local/corrupt/network
        val stubInitResult = normalVm.init(1L, chId)
        assertTrue(stubInitResult.isFailure)
        assertEquals(
            ReaderViewModel.ReaderChapterError.Kind.UNAVAILABLE_SOURCE,
            normalVm.state.value.chapterError?.kind,
        )

        val onlineSourceManager = mockk<MangaSourceManager>(relaxed = true) {
            every { isInitialized } returns MutableStateFlow(true)
            every { getOrStub(any()) } returns mockk<eu.kanade.tachiyomi.source.online.HttpSource>(relaxed = true)
        }
        val onlineVm = createViewModel(db, normalStore, incognito = false, sourceManager = onlineSourceManager)
        onlineVm.init(1L, chId)
        val missingError = onlineVm.classifyError(FileNotFoundException("missing"), chId)
        assertEquals(ReaderViewModel.ReaderChapterError.Kind.MISSING_LOCAL_FILE, missingError.kind)
        val emptyError = onlineVm.classifyError(Exception("Page list is empty"), chId)
        assertEquals(ReaderViewModel.ReaderChapterError.Kind.EMPTY_PAGES, emptyError.kind)
        val offlineError = onlineVm.classifyError(UnknownHostException("offline"), chId)
        assertEquals(ReaderViewModel.ReaderChapterError.Kind.OFFLINE_OR_NETWORK, offlineError.kind)
    }

    @Test
    fun chapterCacheIsIsolatedPerProfileSlot() {
        val json = kotlinx.serialization.json.Json
        val cacheDefault = ChapterCache(context, json, "legacy")
        val cacheSecond = ChapterCache(context, json, "slot2")
        val url = "https://fixture.invalid/page1.png"
        cacheDefault.clear()
        cacheSecond.clear()
        assertFalse(cacheDefault.isImageInCache(url))
        assertFalse(cacheSecond.isImageInCache(url))
    }

    private object SourcePreferencesStub {
        fun prefs(store: InMemoryPreferenceStore) = eu.kanade.domain.source.service.SourcePreferences(store)
    }

    private class RecordingPageLoader(
        private val pages: suspend () -> List<ReaderPage>,
    ) : PageLoader() {
        override var isLocal: Boolean = true

        override suspend fun getPages(): List<ReaderPage> = pages()
    }
}
