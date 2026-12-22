package eu.kanade.tachiyomi.ui.personal

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import data.History
import data.Mangas
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.download.manga.interactor.DeleteChapterDownload
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackState
import eu.kanade.domain.items.chapter.interactor.SetReadStatus
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.entries.components.LibraryBottomActionMenu
import eu.kanade.presentation.history.HistoryDeleteAllDialog
import eu.kanade.presentation.history.HistoryDeleteDialog
import eu.kanade.presentation.history.manga.MangaHistoryScreen
import eu.kanade.presentation.history.manga.components.formatHistoryChapterIdentity
import eu.kanade.presentation.library.components.computeLibraryProgressFraction
import eu.kanade.presentation.library.manga.MangaLibraryContent
import eu.kanade.presentation.library.manga.MangaLibraryQuickActionMenu
import eu.kanade.presentation.library.manga.formatMangaLibrarySubtitle
import eu.kanade.presentation.more.MoreScreen
import eu.kanade.presentation.more.WatchHistoryScreen
import eu.kanade.presentation.more.settings.screen.SettingsMainScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import eu.kanade.presentation.updates.manga.MangaUpdateScreen
import eu.kanade.presentation.updates.manga.MangaUpdatesUiModel
import eu.kanade.presentation.updates.manga.formatUpdateTimestampLabel
import eu.kanade.tachiyomi.core.common.Constants
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.data.cache.MangaCoverCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateNotifier
import eu.kanade.tachiyomi.data.profile.LocalProfile
import eu.kanade.tachiyomi.data.profile.LocalProfilePreferences
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import eu.kanade.tachiyomi.ui.history.manga.MangaHistoryScreenModel
import eu.kanade.tachiyomi.ui.history.manga.MangaReadingHistoryScreen
import eu.kanade.tachiyomi.ui.home.MangaHomeScreenModel
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryItem
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryScreenModel
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.stats.StatsTab
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesFilter
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesItem
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesScreenModel
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
import org.robolectric.shadows.ShadowLooper
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.TriState
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.category.manga.MangaCategoryRepositoryImpl
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.history.manga.MangaHistoryRepositoryImpl
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.data.updates.manga.MangaUpdatesRepositoryImpl
import tachiyomi.domain.category.manga.interactor.GetVisibleMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.MangaFetchInterval
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.interactor.RemoveMangaHistory
import tachiyomi.domain.history.manga.model.MangaHistoryUpdate
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.domain.library.manga.model.MangaLibrarySort
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.manga.model.SourceNotInstalledException
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.track.manga.interactor.GetTracksPerManga
import tachiyomi.domain.track.manga.repository.MangaTrackRepository
import tachiyomi.domain.updates.manga.model.MangaUpdatesWithRelations
import tachiyomi.source.local.entries.manga.LocalMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.get
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MangaPersonalStageM4Test {

    private val previousScope = Injekt

    @Before
    fun isolateScope() {
        dev.mihon.injekt.patchInjekt()
        Injekt.addSingleton(UiPreferences(InMemoryPreferenceStore()))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @After
    fun restoreScope() {
        Injekt = previousScope
        Dispatchers.resetMain()
    }

    @get:Rule val compose = createComposeRule()

    @get:Rule val folder = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private suspend fun awaitUntil(
        timeoutMs: Long = 5_000L,
        onTick: () -> Unit = {},
        condition: suspend () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            onTick()
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(25)
        }
        onTick()
        ShadowLooper.idleMainLooper()
    }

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

    private fun seedManga(
        db: AndroidMangaDatabaseHandler,
        source: Long = 100L,
        url: String,
        title: String,
        status: Long = SManga.ONGOING.toLong(),
        favorite: Boolean = true,
        dateAdded: Long = 1000L,
    ) {
        db.awaitSync {
            mangasQueries.insert(
                source = source,
                url = url,
                title = title,
                artist = "Artist",
                author = "Author",
                description = "Description",
                genre = listOf("Drama", "Mystery"),
                status = status,
                thumbnailUrl = null,
                favorite = favorite,
                lastUpdate = 0L,
                nextUpdate = 0L,
                initialized = true,
                viewerFlags = 0L,
                chapterFlags = 0L,
                coverLastModified = 0L,
                dateAdded = dateAdded,
                updateStrategy = UpdateStrategy.ALWAYS_UPDATE,
                calculateInterval = 0L,
                version = 0L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
            )
        }
    }

    private fun seedChapter(
        db: AndroidMangaDatabaseHandler,
        mangaId: Long,
        url: String,
        name: String,
        chapterNumber: Double,
        scanlator: String? = null,
        read: Boolean = false,
        bookmark: Boolean = false,
        lastPageRead: Long = 0L,
        sourceOrder: Long = 1L,
        dateFetch: Long = 2000L,
        dateUpload: Long = 2000L,
    ) {
        db.awaitSync {
            chaptersQueries.insert(
                mangaId = mangaId,
                url = url,
                name = name,
                scanlator = scanlator,
                read = read,
                bookmark = bookmark,
                lastPageRead = lastPageRead,
                chapterNumber = chapterNumber,
                sourceOrder = sourceOrder,
                dateFetch = dateFetch,
                dateUpload = dateUpload,
                version = 0L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
            )
        }
    }

    private fun AndroidMangaDatabaseHandler.awaitSync(block: Database.() -> Unit) = runBlocking {
        await(inTransaction = true, block = block)
    }

    @Test
    fun libraryPreservesCustomCategoriesFilteringSortingDisplayModesAndBulkActions() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val tick: () -> Unit = {}
        try {
            runBlocking {
                val db = openDb("library_m4.db")
                val mangaRepo = MangaRepositoryImpl(db)
                val chapterRepo = ChapterRepositoryImpl(db)
                val catRepo = MangaCategoryRepositoryImpl(db)
                val store = AndroidPreferenceStore(
                    context,
                    context.getSharedPreferences("library_m4", Context.MODE_PRIVATE),
                )
                val libraryPrefs = LibraryPreferences(store)
                val basePrefs = BasePreferences(context, store)
                val downloadPrefs = DownloadPreferences(store)
                runCatching { Injekt.addSingleton(SourcePreferences(store)) }
                val sourceManager = mockk<MangaSourceManager>(relaxed = true) {
                    every { getOrStub(any()) } returns StubMangaSource(100L, "en", "Controlled Source")
                }

                // Seed 2 custom categories (must NOT create Reading/Planned/Completed)
                db.awaitSync {
                    categoriesQueries.insert(name = "Sci-Fi Picks", order = 1L, flags = 0L)
                    categoriesQueries.insert(name = "Short Reads", order = 2L, flags = 0L)
                }
                val categories = catRepo.getAllVisibleMangaCategories()
                assertTrue(categories.first().isSystemCategory)
                assertEquals(listOf("", "Sci-Fi Picks", "Short Reads"), categories.map { it.name })
                val scifiCat = categories.first { it.name == "Sci-Fi Picks" }
                val shortCat = categories.first { it.name == "Short Reads" }

                seedManga(db, url = "/m1", title = "Blame!", status = SManga.COMPLETED.toLong(), dateAdded = 100L)
                seedManga(db, url = "/m2", title = "Akira", status = SManga.ONGOING.toLong(), dateAdded = 200L)
                val m1 = mangaRepo.getMangaByUrlAndSourceId("/m1", 100L)!!
                val m2 = mangaRepo.getMangaByUrlAndSourceId("/m2", 100L)!!
                mangaRepo.setMangaCategories(m1.id, listOf(scifiCat.id))
                mangaRepo.setMangaCategories(m2.id, listOf(shortCat.id))

                seedChapter(db, m1.id, "/m1/1", "Log 1", 1.0, read = true, bookmark = true, lastPageRead = 15L)
                seedChapter(db, m2.id, "/m2/1", "Ch 1", 1.0, read = false, bookmark = false, lastPageRead = 4L)
                seedChapter(db, m2.id, "/m2/2", "Ch 2", 2.0, read = false, bookmark = false, lastPageRead = 0L)

                val trackRepo = mockk<MangaTrackRepository>(relaxed = true) {
                    every { getMangaTracksAsFlow() } returns flowOf(emptyList())
                }
                val trackerManager = mockk<TrackerManager>(relaxed = true) {
                    every { loggedInTrackersFlow() } returns flowOf(emptyList())
                    every { loggedInTrackers() } returns emptyList()
                }
                val downloadCache = mockk<MangaDownloadCache>(relaxed = true) {
                    every { changes } returns MutableSharedFlow<Unit>(replay = 1).apply { tryEmit(Unit) }
                }
                val downloadManager = mockk<MangaDownloadManager>(relaxed = true) {
                    every { getDownloadCount(any()) } returns 0
                }
                val setReadStatus = SetReadStatus(
                    downloadPreferences = downloadPrefs,
                    deleteDownload = mockk<DeleteChapterDownload>(relaxed = true),
                    mangaRepository = mangaRepo,
                    chapterRepository = chapterRepo,
                )

                val model = MangaLibraryScreenModel(
                    getLibraryManga = GetLibraryManga(mangaRepo),
                    getCategories = GetVisibleMangaCategories(catRepo),
                    getTracksPerManga = GetTracksPerManga(trackRepo),
                    getNextChapters = GetNextChapters(
                        GetChaptersByMangaId(chapterRepo),
                        GetManga(mangaRepo),
                        MangaHistoryRepositoryImpl(db),
                    ),
                    getChaptersByMangaId = GetChaptersByMangaId(chapterRepo),
                    setReadStatus = setReadStatus,
                    updateManga = UpdateManga(mangaRepo, MangaFetchInterval(GetChaptersByMangaId(chapterRepo))),
                    setMangaCategories = SetMangaCategories(mangaRepo),
                    preferences = basePrefs,
                    libraryPreferences = libraryPrefs,
                    coverCache = mockk<MangaCoverCache>(relaxed = true),
                    sourceManager = sourceManager,
                    downloadManager = downloadManager,
                    downloadCache = downloadCache,
                    trackerManager = trackerManager,
                )

                awaitUntil(onTick = tick) { !model.state.value.isLoading }
                val state = model.state.value
                assertFalse(state.isLoading)
                assertEquals(listOf(scifiCat.id, shortCat.id), state.categories.map { it.id })
                assertEquals(1, state.getLibraryItemsByCategoryId(scifiCat.id)?.size)
                assertEquals(1, state.getLibraryItemsByCategoryId(shortCat.id)?.size)

                // Display mode persistence stays independent from anime
                model.getDisplayMode().value = LibraryDisplayMode.List
                assertEquals(LibraryDisplayMode.List, libraryPrefs.mangaDisplayMode().get())
                assertEquals(LibraryDisplayMode.default, libraryPrefs.displayMode().get())

                // Category count reporting
                libraryPrefs.mangaCategoryNumberOfItems().set(true)
                awaitUntil(timeoutMs = 10_000L, onTick = tick) { model.state.value.showMangaCount }
                assertTrue(model.state.value.showMangaCount)
                assertEquals(1, model.state.value.getMangaCountForCategory(scifiCat))

                // Selection & bulk read/category actions
                val akiraLib = model.state.value.getLibraryItemsByCategoryId(shortCat.id)!!.single().libraryManga
                model.toggleSelection(akiraLib)
                assertEquals(1, model.state.value.selection.size)
                model.markReadSelection(true)
                awaitUntil(onTick = tick) {
                    chapterRepo.getChapterByMangaId(m2.id).all { it.read } &&
                        model.state.value.selection.isEmpty()
                }
                assertTrue(chapterRepo.getChapterByMangaId(m2.id).all { it.read })
                assertTrue(model.state.value.selection.isEmpty())

                // Filter unread -> both Blame! & Akira are read, then clearFilters restores
                libraryPrefs.filterUnread().set(TriState.ENABLED_IS)
                awaitUntil(onTick = tick) {
                    model.state.value.hasActiveFilters &&
                        model.state.value.getLibraryItemsByCategoryId(scifiCat.id)?.size == 0
                }
                assertTrue(model.state.value.hasActiveFilters)
                assertEquals(0, model.state.value.getLibraryItemsByCategoryId(scifiCat.id)?.size)
                model.clearFilters()
                awaitUntil(onTick = tick) {
                    !model.state.value.hasActiveFilters &&
                        model.state.value.getLibraryItemsByCategoryId(scifiCat.id)?.size == 1
                }
                assertFalse(model.state.value.hasActiveFilters)
                assertEquals(1, model.state.value.getLibraryItemsByCategoryId(scifiCat.id)?.size)

                // Search matching
                val blameItem = model.state.value.getLibraryItemsByCategoryId(scifiCat.id)!!.single()
                assertTrue(blameItem.matches("Blame"))
                assertTrue(blameItem.matches("-Romance"))
                assertFalse(blameItem.matches("-Drama"))

                // Removing from library preserves history
                val historyRepo = MangaHistoryRepositoryImpl(db)
                val blameCh = chapterRepo.getChapterByMangaId(m1.id).single()
                historyRepo.upsertMangaHistory(MangaHistoryUpdate(blameCh.id, Date(5000L), 100L))
                model.removeMangas(listOf(m1), deleteFromLibrary = true, deleteChapters = false)
                awaitUntil(onTick = tick) { !mangaRepo.getMangaById(m1.id).favorite }
                assertFalse(mangaRepo.getMangaById(m1.id).favorite)
                assertEquals(1, historyRepo.getHistoryByMangaId(m1.id).size)
                model.onDispose()
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun readingProgressFormattingDistinguishesUnreadCaughtUpCompletedWithoutPercentages() {
        val sourceManager = mockk<MangaSourceManager>(relaxed = true)
        val ongoingUnread = MangaLibraryItem(
            libraryManga = LibraryManga(
                manga = Manga.create().copy(id = 1L, status = SManga.ONGOING.toLong()),
                category = 0L,
                totalChapters = 10L,
                readCount = 4L,
                bookmarkCount = 1L,
                latestUpload = 0L,
                chapterFetchedAt = 0L,
                lastRead = 0L,
            ),
            unreadCount = 6L,
            isLocal = false,
            sourceLanguage = "en",
            showUnreadBadge = true,
            sourceManager = sourceManager,
        )
        val ongoingCaughtUp = MangaLibraryItem(
            libraryManga = ongoingUnread.libraryManga.copy(readCount = 10L),
            unreadCount = 0L,
            isLocal = false,
            sourceLanguage = "en",
            showUnreadBadge = true,
            sourceManager = sourceManager,
        )
        val completedSeries = MangaLibraryItem(
            libraryManga = ongoingUnread.libraryManga.copy(
                manga = Manga.create().copy(id = 2L, status = SManga.COMPLETED.toLong()),
                readCount = 10L,
            ),
            unreadCount = 0L,
            isLocal = true,
            sourceLanguage = "",
            showUnreadBadge = true,
            sourceManager = sourceManager,
        )

        val unreadText = formatMangaLibrarySubtitle(ongoingUnread, includeBookmarks = true, compactProgress = true)!!
        assertEquals("4/10 · 1 bookmarked · en", unreadText)
        assertFalse(unreadText.contains("%"))
        assertFalse(unreadText.contains("unread"))

        assertEquals("4 / 10, en", formatMangaLibrarySubtitle(ongoingUnread))
        assertEquals("10 / 10, en", formatMangaLibrarySubtitle(ongoingCaughtUp))
        assertEquals("10 / 10", formatMangaLibrarySubtitle(completedSeries))

        val unstartedSeries = MangaLibraryItem(
            libraryManga = ongoingUnread.libraryManga.copy(totalChapters = 138L, readCount = 0L),
            unreadCount = 138L,
            isLocal = false,
            sourceLanguage = "",
            showUnreadBadge = true,
            sourceManager = sourceManager,
        )
        assertEquals("0 / 138", formatMangaLibrarySubtitle(unstartedSeries))

        val emptyChapters = MangaLibraryItem(
            libraryManga = ongoingUnread.libraryManga.copy(totalChapters = 0L, readCount = 0L),
            unreadCount = 0L,
            isLocal = false,
            sourceLanguage = "",
            showUnreadBadge = true,
            sourceManager = sourceManager,
        )
        assertNull(formatMangaLibrarySubtitle(emptyChapters))

        assertEquals(0f, computeLibraryProgressFraction(0L, 0L), 0.0001f)
        assertEquals(0f, computeLibraryProgressFraction(0L, 138L), 0.0001f)
        assertEquals(0.24f, computeLibraryProgressFraction(12L, 50L), 0.0001f)
        assertEquals(1f, computeLibraryProgressFraction(60L, 50L), 0.0001f)
        assertEquals(0f, computeLibraryProgressFraction(-2L, 50L), 0.0001f)

        val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
        val mangaTabSrc = src.resolve("eu/kanade/tachiyomi/ui/library/manga/MangaLibraryTab.kt").readText()
        assertFalse(mangaTabSrc.contains("SavedCatalogueLink"))
        assertFalse(mangaTabSrc.contains("Saved catalogue titles"))

        var resumed = false
        var markedRead = false
        var categoryOpened = false
        var removed = false
        compose.setContent {
            MaterialTheme {
                MangaLibraryQuickActionMenu(
                    libraryManga = ongoingUnread.libraryManga,
                    onResumeReading = { resumed = true },
                    onMarkMangaRead = { _, read -> markedRead = read },
                    onChangeCategory = { categoryOpened = true },
                    onRemoveFromLibrary = { removed = true },
                )
            }
        }
        compose.onNodeWithContentDescription("Manga actions").performClick()
        compose.onNodeWithText("Resume reading").assertIsDisplayed().performClick()
        assertTrue(resumed)
        compose.onNodeWithContentDescription("Manga actions").performClick()
        compose.onNodeWithText("Mark as read").assertIsDisplayed().performClick()
        assertTrue(markedRead)
        compose.onNodeWithContentDescription("Manga actions").performClick()
        compose.onNodeWithText("Categories").assertIsDisplayed().performClick()
        assertTrue(categoryOpened)
        compose.onNodeWithContentDescription("Manga actions").performClick()
        compose.onNodeWithText("Remove from library").assertIsDisplayed().performClick()
        assertTrue(removed)
    }

    @Test
    fun selectionModeLongPressDoesNotLaunchReaderAndBottomMenuExposesNoDownloads() {
        val cat = Category(id = 1L, name = "Favorites", order = 0L, flags = 0L, hidden = false)
        val manga = Manga.create().copy(id = 77L, title = "Dorohedoro", favorite = true)
        val libItem = MangaLibraryItem(
            libraryManga = LibraryManga(
                manga = manga,
                category = 1L,
                totalChapters = 5L,
                readCount = 1L,
                bookmarkCount = 0L,
                latestUpload = 0L,
                chapterFetchedAt = 0L,
                lastRead = 0L,
            ),
            unreadCount = 4L,
            showUnreadBadge = true,
            sourceManager = mockk(relaxed = true),
        )
        var openedDetails = false
        var continuedReading = false
        var selectedCount = 0
        val selectionState = androidx.compose.runtime.mutableStateOf<List<LibraryManga>>(emptyList())
        val store = InMemoryPreferenceStore()
        val displayPref = LibraryPreferences(store).mangaDisplayMode()
        val colPref = LibraryPreferences(store).mangaPortraitColumns()

        compose.setContent {
            MaterialTheme {
                MangaLibraryContent(
                    categories = listOf(cat),
                    searchQuery = null,
                    selection = selectionState.value,
                    contentPadding = PaddingValues(),
                    currentPage = { 0 },
                    hasActiveFilters = false,
                    showPageTabs = false,
                    onChangeCurrentPage = {},
                    onMangaClicked = { openedDetails = true },
                    onContinueReadingClicked = { continuedReading = true },
                    onToggleSelection = {
                        selectionState.value = if (it in selectionState.value) emptyList() else listOf(it)
                        selectedCount = selectionState.value.size
                    },
                    onToggleRangeSelection = {
                        selectionState.value = listOf(it)
                        selectedCount = 1
                    },
                    onRefresh = { false },
                    onGlobalSearchClicked = {},
                    getNumberOfMangaForCategory = { 1 },
                    getDisplayMode = {
                        eu.kanade.core.preference.PreferenceMutableState(
                            displayPref,
                            kotlinx.coroutines.MainScope(),
                        )
                    },
                    getColumnsForOrientation = {
                        eu.kanade.core.preference.PreferenceMutableState(
                            colPref,
                            kotlinx.coroutines.MainScope(),
                        )
                    },
                    getLibraryForPage = { listOf(libItem) },
                )
                LibraryBottomActionMenu(
                    visible = selectionState.value.isNotEmpty(),
                    onChangeCategoryClicked = {},
                    onMarkAsViewedClicked = {},
                    onMarkAsUnviewedClicked = {},
                    onDeleteClicked = {},
                    isManga = true,
                )
            }
        }

        compose.onNodeWithText("Dorohedoro").performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(1, selectedCount)
        assertFalse(openedDetails)
        assertFalse(continuedReading)
        // Tapping again in selection mode toggles selection instead of opening Details/Reader
        compose.onNodeWithText("Dorohedoro").performClick()
        compose.waitForIdle()
        assertEquals(0, selectedCount)
        assertFalse(openedDetails)
        assertFalse(continuedReading)
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test
    fun continueReadingHandlesDecimalChaptersSpecialsScanlatorsAndHistoryRemoval() {
        runBlocking {
            val db = openDb("continue_m4.db")
            val mangaRepo = MangaRepositoryImpl(db)
            val chapterRepo = ChapterRepositoryImpl(db)
            val historyRepo = MangaHistoryRepositoryImpl(db)
            seedManga(db, url = "/m1", title = "Dungeon Meshi")
            val manga = mangaRepo.getMangaByUrlAndSourceId("/m1", 100L)!!
            seedChapter(
                db, manga.id, "/c1", "Special Prologue", -1.0, scanlator = "ScanA", read = true, lastPageRead = 5L,
                sourceOrder = 1L,
            )
            seedChapter(
                db, manga.id, "/c2a", "Chapter 10.5", 10.5, scanlator = "ScanA", read = false, lastPageRead = 3L,
                sourceOrder = 2L,
            )
            seedChapter(
                db, manga.id, "/c2b", "Chapter 10.5", 10.5, scanlator = "ScanB", read = false, lastPageRead = 0L,
                sourceOrder = 3L,
            )

            val chapters = chapterRepo.getChapterByMangaId(manga.id)
            assertEquals(3, chapters.size)
            val c2a = chapters.first { it.url == "/c2a" }
            val c2b = chapters.first { it.url == "/c2b" }
            assertNotEquals(c2a.id, c2b.id)
            assertEquals("ScanA", c2a.scanlator)
            assertEquals("ScanB", c2b.scanlator)

            historyRepo.upsertMangaHistory(MangaHistoryUpdate(c2a.id, Date(5000L), 120L))

            val store = InMemoryPreferenceStore()
            val sourcePrefs = SourcePreferences(store)
            runCatching { Injekt.addSingleton(sourcePrefs) }
            val sourceManager = mockk<MangaSourceManager>(relaxed = true) {
                every { isInitialized } returns MutableStateFlow(true)
                every { getOrStub(any()) } returns StubMangaSource(100L, "en", "Controlled Source")
                every { get(LocalMangaSource.ID) } returns null
            }
            val homeModel = MangaHomeScreenModel(
                getMangaHistory = GetMangaHistory(historyRepo),
                getNextChapters = GetNextChapters(GetChaptersByMangaId(chapterRepo), GetManga(mangaRepo), historyRepo),
                getChapter = GetChapter(chapterRepo),
                getManga = GetManga(mangaRepo),
                sourceManager = sourceManager,
                basePreferences = BasePreferences(context, store),
            )

            val rows = listOf(
                tachiyomi.domain.history.manga.model.MangaHistoryWithRelations(
                    id = 1L,
                    chapterId = c2a.id,
                    mangaId = manga.id,
                    title = manga.title,
                    chapterNumber = c2a.chapterNumber,
                    readAt = Date(5000L),
                    readDuration = 120L,
                    coverData = manga.asMangaCover(),
                ),
            )
            val continueItems = homeModel.buildContinueReading(rows)
            assertEquals(1, continueItems.size)
            assertEquals(c2a.id, continueItems[0].chapterId)
            assertEquals("ScanA", continueItems[0].scanlator)
            assertEquals(3L, continueItems[0].lastPageRead)
            assertTrue(continueItems[0].isChapterInProgress)

            // Marking c2a read advances Continue Reading to c2b (not merged!)
            chapterRepo.updateChapter(ChapterUpdate(id = c2a.id, read = true))
            val afterComplete = homeModel.buildContinueReading(rows)
            assertEquals(1, afterComplete.size)
            assertEquals(c2b.id, afterComplete[0].chapterId)
            assertEquals("ScanB", afterComplete[0].scanlator)
            assertFalse(afterComplete[0].isChapterInProgress)

            // Removing history clears Continue Reading without resetting chapter read state
            historyRepo.resetMangaHistory(historyRepo.getHistoryByMangaId(manga.id).single().id)
            assertNull(historyRepo.getLastMangaHistory())
            assertTrue(chapterRepo.getChapterById(c2a.id)!!.read)
        }
    }

    @Test
    fun updatesGroupsByDiscoveryDateAndMangaAndDistinguishesPublicationVsDiscoveryTime() {
        runBlocking {
            val db = openDb("updates_m4.db")
            val now = System.currentTimeMillis()
            val twoDaysAgo = now - 2L * 86_400_000L
            seedManga(db, url = "/m1", title = "Witch Hat Atelier", dateAdded = 100L)
            val manga = MangaRepositoryImpl(db).getMangaByUrlAndSourceId("/m1", 100L)!!
            seedChapter(
                db, manga.id, "/c1", "Ch. 1", 1.0, scanlator = "ScanX", dateFetch = now, dateUpload = twoDaysAgo,
                sourceOrder = 1L,
            )
            seedChapter(
                db, manga.id, "/c2", "Ch. 2", 2.0, scanlator = "ScanX", read = true, bookmark = true,
                dateFetch = now, dateUpload = now, sourceOrder = 2L,
            )

            val updatesRepo = MangaUpdatesRepositoryImpl(db)
            val rows = updatesRepo.awaitWithRead(read = false, after = now - 7L * 86_400_000L, limit = 50)
            assertEquals(1, rows.size)
            assertEquals(twoDaysAgo, rows.single().dateUpload)

            // State grouping: 2 chapters for same manga on same discovery date -> 1 Header + 1 MangaGroup
            val item1 = MangaUpdatesItem(
                update = rows.single(),
                downloadStateProvider = { MangaDownload.State.NOT_DOWNLOADED },
                downloadProgressProvider = { 0 },
                sourceName = "Controlled Source",
            )
            val item2 = MangaUpdatesItem(
                update = updatesRepo.awaitWithRead(read = true, after = now - 7L * 86_400_000L, limit = 50).single(),
                downloadStateProvider = { MangaDownload.State.NOT_DOWNLOADED },
                downloadProgressProvider = { 0 },
                sourceName = "Controlled Source",
            )
            val state = MangaUpdatesScreenModel.State(
                isLoading = false,
                items = persistentListOf(item1, item2),
                filter = MangaUpdatesFilter.ALL,
            )
            val uiModels = state.getUiModel()
            assertEquals(2, uiModels.size)
            assertTrue(uiModels[0] is MangaUpdatesUiModel.Header)
            val group = uiModels[1] as MangaUpdatesUiModel.MangaGroup
            assertEquals(2, group.items.size)

            // Filter UNREAD keeps only unread chapter
            val unreadUi = state.copy(filter = MangaUpdatesFilter.UNREAD).getUiModel()
            assertEquals(1, (unreadUi[1] as MangaUpdatesUiModel.MangaGroup).items.size)

            // Timestamp distinction
            compose.setContent {
                val publishedLabel = formatUpdateTimestampLabel(dateUpload = twoDaysAgo, dateFetch = now)!!
                val discoveryFallbackLabel = formatUpdateTimestampLabel(dateUpload = now, dateFetch = now)!!
                assertTrue(publishedLabel.startsWith("Published "))
                assertTrue(discoveryFallbackLabel.startsWith("Discovered "))
            }
        }
    }

    @Test
    fun updatesUiExposesFiltersGroupedChaptersAndZeroDownloadControls() {
        val now = System.currentTimeMillis()
        val update = MangaUpdatesWithRelations(
            mangaId = 5L,
            mangaTitle = "Frieren",
            chapterId = 51L,
            chapterName = "Ch. 120",
            scanlator = "Kirei",
            read = false,
            bookmark = true,
            lastPageRead = 3L,
            sourceId = 100L,
            dateFetch = now,
            coverData = MangaCover(5L, 100L, true, null, 0L),
            dateUpload = now - 3L * 86_400_000L,
        )
        var openedChapterId = -1L
        var openedMangaId = -1L
        var activeFilter = MangaUpdatesFilter.ALL

        compose.setContent {
            MaterialTheme {
                MangaUpdateScreen(
                    state = MangaUpdatesScreenModel.State(
                        isLoading = false,
                        items = persistentListOf(
                            MangaUpdatesItem(
                                update = update,
                                downloadStateProvider = { MangaDownload.State.NOT_DOWNLOADED },
                                downloadProgressProvider = { 0 },
                                sourceName = "Controlled Source",
                            ),
                        ),
                        filter = activeFilter,
                    ),
                    snackbarHostState = SnackbarHostState(),
                    lastUpdated = now,
                    onClickCover = { openedMangaId = it.update.mangaId },
                    onSelectAll = {},
                    onInvertSelection = {},
                    onUpdateLibrary = { true },
                    onMultiBookmarkClicked = { _, _ -> },
                    onMultiMarkAsReadClicked = { _, _ -> },
                    onMultiDeleteClicked = {},
                    onUpdateSelected = { _, _, _, _ -> },
                    onOpenChapter = { openedChapterId = it.update.chapterId },
                    onFilterChange = { activeFilter = it },
                )
            }
        }

        compose.onNodeWithText("Frieren").assertIsDisplayed().performClick()
        assertEquals(5L, openedMangaId)
        compose.onNodeWithText("Ch. 120").assertIsDisplayed().performClick()
        assertEquals(51L, openedChapterId)
        compose.onNodeWithText("Unread (1)").performClick()
        assertEquals(MangaUpdatesFilter.UNREAD, activeFilter)
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test
    fun missingSourceStubThrowsWithoutDeletingRecordsAndUpdateNotificationUsesMangaRoute() {
        runBlocking {
            val db = openDb("stub_source_m4.db")
            val mangaRepo = MangaRepositoryImpl(db)
            val chapterRepo = ChapterRepositoryImpl(db)
            seedManga(db, source = 999L, url = "/m99", title = "Missing Source Title")
            val manga = mangaRepo.getMangaByUrlAndSourceId("/m99", 999L)!!
            seedChapter(db, manga.id, "/c99", "Ch 1", 1.0)

            val stub = StubMangaSource(999L, "en", "Retired Source")
            val threw = runCatching { stub.getChapterList(SManga.create()) }.exceptionOrNull()
            assertTrue(threw is SourceNotInstalledException)
            assertTrue(mangaRepo.getMangaById(manga.id).favorite)
            assertEquals(1, chapterRepo.getChapterByMangaId(manga.id).size)

            // Separate notification route from anime Schedule
            assertNotEquals(Constants.SHORTCUT_UPDATES, Constants.SHORTCUT_MANGA_UPDATES)
            val store = InMemoryPreferenceStore()
            val notifier = MangaLibraryUpdateNotifier(
                context = context,
                securityPreferences = SecurityPreferences(store),
                sourceManager = mockk(relaxed = true),
            )
            assertNotNull(notifier)
            val otherProfile = LocalProfile("profile_b", "Profile B", 2)
            assertNotEquals("tachiyomi.db", otherProfile.mangaDatabase)
        }
    }

    @Test
    fun historyDisplaysChapterIdentityLastPageAndAccurateDeletionCopyWithoutSessionAnalytics() {
        runBlocking {
            val db = openDb("history_m4.db")
            val mangaRepo = MangaRepositoryImpl(db)
            val chapterRepo = ChapterRepositoryImpl(db)
            val historyRepo = MangaHistoryRepositoryImpl(db)
            seedManga(db, url = "/m1", title = "Vagabond")
            val manga = mangaRepo.getMangaByUrlAndSourceId("/m1", 100L)!!
            seedChapter(
                db,
                manga.id,
                "/c1",
                "Special Interlude",
                -1.0,
                scanlator = "Vagabond Scans",
                read = false,
                lastPageRead = 8L,
            )
            val ch = chapterRepo.getChapterByMangaId(manga.id).single()
            historyRepo.upsertMangaHistory(MangaHistoryUpdate(ch.id, Date(), 987_654L))

            val store = InMemoryPreferenceStore()
            runCatching { Injekt.addSingleton(SourcePreferences(store)) }
            runCatching { Injekt.addSingleton(UiPreferences(store)) }
            val sourceManager = mockk<MangaSourceManager>(relaxed = true) {
                every { getOrStub(any()) } returns StubMangaSource(100L, "en", "Controlled Source")
            }
            val historyModel = MangaHistoryScreenModel(
                addTracks = mockk(relaxed = true),
                getCategories = mockk(relaxed = true),
                getDuplicateLibraryManga = mockk(relaxed = true),
                getHistory = GetMangaHistory(historyRepo),
                getManga = GetManga(mangaRepo),
                getNextChapters = GetNextChapters(GetChaptersByMangaId(chapterRepo), GetManga(mangaRepo), historyRepo),
                libraryPreferences = LibraryPreferences(store),
                removeHistory = RemoveMangaHistory(historyRepo),
                setMangaCategories = SetMangaCategories(mangaRepo),
                updateManga = UpdateManga(mangaRepo, MangaFetchInterval(GetChaptersByMangaId(chapterRepo))),
                sourceManager = sourceManager,
                getChapter = GetChapter(chapterRepo),
            )

            awaitUntil { historyModel.state.value.list != null }
            val state = historyModel.state.value
            assertNotNull(state.list)

            compose.setContent {
                MaterialTheme {
                    MangaHistoryScreen(
                        state = state,
                        snackbarHostState = SnackbarHostState(),
                        onClickCover = {},
                        onClickResume = { _, _ -> },
                        onClickFavorite = {},
                        onDialogChange = {},
                    )
                    HistoryDeleteDialog(
                        onDismissRequest = {},
                        onDelete = {},
                        isManga = true,
                    )
                }
            }

            assertEquals("Special Interlude", formatHistoryChapterIdentity(-1.0, "Special Interlude"))
            assertEquals("Ch. 10.5 · Bonus", formatHistoryChapterIdentity(10.5, "Bonus"))
            compose.onNodeWithText("Vagabond").assertIsDisplayed()
            compose.onNodeWithText("Special Interlude").assertIsDisplayed()
            compose.onNodeWithText("Page 9", substring = true).assertIsDisplayed()
            // Must clarify history removal does NOT remove library membership or reset chapter progress
            compose.onNodeWithText("Remove all reading history entries for this manga").assertIsDisplayed()
        }
    }

    @Test
    fun readerPreferencesSeparateGlobalDefaultsFromPerSeriesAndMoreHubStaysMediaAwareWithoutMisrepresentation() {
        val store = InMemoryPreferenceStore()
        val readerPrefs = ReaderPreferences(store)
        val uiPrefs = UiPreferences(store)
        uiPrefs.mediaMode().set(MediaMode.MANGA)

        val profilePrefs = LocalProfilePreferences(store)
        val getLibraryAnime = mockk<GetLibraryAnime> {
            every { subscribe() } returns flowOf(emptyList())
        }
        val getAnimeHistory = mockk<GetAnimeHistory> {
            every { subscribe(any()) } returns flowOf(emptyList())
        }
        val getLibraryManga = mockk<GetLibraryManga> {
            every { subscribe() } returns flowOf(
                listOf(
                    LibraryManga(
                        manga = Manga.create().copy(id = 1L, title = "Monster"),
                        category = 0L,
                        totalChapters = 10L,
                        readCount = 7L,
                        bookmarkCount = 0L,
                        latestUpload = 0L,
                        chapterFetchedAt = 0L,
                        lastRead = 0L,
                    ),
                ),
            )
        }

        runCatching { Injekt.addSingleton(profilePrefs) }
        runCatching { Injekt.addSingleton(uiPrefs) }
        runCatching { Injekt.addSingleton(getLibraryAnime) }
        runCatching { Injekt.addSingleton(getAnimeHistory) }
        runCatching { Injekt.addSingleton(getLibraryManga) }
        runCatching { Injekt.addSingleton(readerPrefs) }
        Injekt.get<UiPreferences>().mediaMode().set(MediaMode.MANGA)

        lateinit var navigator: Navigator
        compose.setContent {
            MaterialTheme {
                Navigator(MoreHubRoot) { nav ->
                    navigator = nav
                    nav.lastItem.Content()
                }
            }
        }

        compose.waitForIdle()
        // Unified You hub exposes combined Statistics, single History, zero redundant Settings row
        compose.onNodeWithText("You").assertIsDisplayed()
        compose.onNodeWithText("Yakusoku Profile").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertDoesNotExist()
        compose.onNodeWithText("Anime statistics").assertDoesNotExist()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("History"))
        compose.onNodeWithText("History").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Statistics"))
        compose.onNodeWithText("Statistics").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Personalization"))
        compose.onNodeWithText("Personalization").assertIsDisplayed()

        // Navigate to Reading and verify global defaults separation + working back arrow
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Reading"))
        compose.onNodeWithText("Reading").performClick()
        compose.waitForIdle()
        assertTrue(navigator.lastItem is SettingsReaderScreen)
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Global defaults", substring = true))
        compose.onNodeWithText("Global defaults", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Navigate up").performClick()
        compose.waitForIdle()
        assertEquals(1, navigator.items.size)
    }

    @Test
    fun settingsMainScreenDoesNotMisrepresentStatisticsAsCombinedReadingActivity() {
        Injekt.addSingleton(LocalProfilePreferences(InMemoryPreferenceStore()))
        compose.setContent {
            MaterialTheme {
                Navigator(SettingsMainRoot)
            }
        }
        compose.onNodeWithText("Anime viewing patterns and playback activity").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Viewing and reading activity").assertDoesNotExist()
    }

    private object MoreHubRoot : Screen {
        override val key: String = "m4_more_hub_root"

        @androidx.compose.runtime.Composable
        override fun Content() = MoreScreen()
    }

    private object SettingsMainRoot : Screen {
        override val key: String = "m4_settings_main_root"

        @androidx.compose.runtime.Composable
        override fun Content() = SettingsMainScreen.Content(false)
    }
}
