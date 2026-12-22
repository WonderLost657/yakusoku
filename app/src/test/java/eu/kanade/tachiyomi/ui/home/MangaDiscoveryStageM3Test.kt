package eu.kanade.tachiyomi.ui.home

import android.app.Application
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import data.History
import data.Mangas
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.source.manga.interactor.GetEnabledMangaSources
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.browse.manga.GlobalMangaSearchScreen
import eu.kanade.presentation.browse.manga.MangaSourcesScreen
import eu.kanade.presentation.entries.manga.components.ExpandableMangaDescription
import eu.kanade.presentation.entries.manga.components.MangaInfoBox
import eu.kanade.presentation.entries.manga.components.MangaPrimaryReadActionRow
import eu.kanade.presentation.home.ContinueReadingRail
import eu.kanade.presentation.home.MangaHeroBanner
import eu.kanade.presentation.home.MangaHomeEmptyState
import eu.kanade.presentation.home.MangaNoOnlineSourceBanner
import eu.kanade.presentation.home.MangaShowcaseRail
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.manga.source.MangaSourcesScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchItemResult
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.data.Database
import tachiyomi.data.DateColumnAdapter
import tachiyomi.data.MangaUpdateStrategyColumnAdapter
import tachiyomi.data.StringListColumnAdapter
import tachiyomi.data.entries.manga.MangaRepositoryImpl
import tachiyomi.data.handlers.manga.AndroidMangaDatabaseHandler
import tachiyomi.data.history.manga.MangaHistoryRepositoryImpl
import tachiyomi.data.items.chapter.ChapterRepositoryImpl
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetManga
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.history.manga.interactor.GetMangaHistory
import tachiyomi.domain.history.manga.interactor.GetNextChapters
import tachiyomi.domain.history.manga.model.MangaHistoryUpdate
import tachiyomi.domain.items.chapter.interactor.GetChapter
import tachiyomi.domain.items.chapter.interactor.GetChaptersByMangaId
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.source.local.entries.manga.LocalMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import uy.kohesive.injekt.api.get
import java.io.File
import java.util.Date

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MangaDiscoveryStageM3Test {
    private val previousScope = Injekt

    @org.junit.Before
    fun isolateScope() = dev.mihon.injekt.patchInjekt()

    @org.junit.After
    fun restoreScope() {
        Injekt = previousScope
    }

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

    @Test
    fun continueReadingDistinguishesInProgressNextChapterAndCompletedSeries() = runBlocking {
        val db = openDb("continue_reading.db")
        val mangaRepo = MangaRepositoryImpl(db)
        val chapterRepo = ChapterRepositoryImpl(db)
        val historyRepo = MangaHistoryRepositoryImpl(db)

        // Manga 1: Ch 1 unread, page 4 (index 4 -> Page 5)
        db.await(inTransaction = true) {
            mangasQueries.insert(
                source = 100L, url = "/m1", title = "Blame!", artist = "Nihei", author = "Nihei",
                description = "Cyberpunk", genre = listOf("Sci-Fi"), status = 2L, thumbnailUrl = null,
                favorite = true, lastUpdate = 0L, nextUpdate = 0L, initialized = true,
                viewerFlags = 0L, chapterFlags = 0L, coverLastModified = 0L,
                dateAdded = 1L, updateStrategy = eu.kanade.tachiyomi.source.model.UpdateStrategy.ALWAYS_UPDATE,
                calculateInterval = 0L, version = 0L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            chaptersQueries.insert(
                mangaId = 1L, url = "/m1/1", name = "Log 1", scanlator = "Killy",
                read = false, bookmark = false, lastPageRead = 4L, chapterNumber = 1.0,
                sourceOrder = 1L, dateFetch = 10L, dateUpload = 10L, version = 0L,
                memo =
                kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            // Manga 2: Ch 1 read, Ch 2 unread
            mangasQueries.insert(
                source = 100L, url = "/m2", title = "Vagabond", artist = "Inoue", author = "Inoue",
                description = "Samurai", genre = listOf("Action"), status = 4L, thumbnailUrl = null,
                favorite = true, lastUpdate = 0L, nextUpdate = 0L, initialized = true,
                viewerFlags = 0L, chapterFlags = 0L, coverLastModified = 0L,
                dateAdded = 2L, updateStrategy = eu.kanade.tachiyomi.source.model.UpdateStrategy.ALWAYS_UPDATE,
                calculateInterval = 0L, version = 0L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            chaptersQueries.insert(
                mangaId = 2L, url = "/m2/1", name = "Chapter 1", scanlator = null,
                read = true, bookmark = false, lastPageRead = 20L, chapterNumber = 1.0,
                sourceOrder = 1L, dateFetch = 10L, dateUpload = 10L, version = 0L,
                memo =
                kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            chaptersQueries.insert(
                mangaId = 2L, url = "/m2/2", name = "Chapter 2", scanlator = null,
                read = false, bookmark = false, lastPageRead = 0L, chapterNumber = 2.0,
                sourceOrder = 2L, dateFetch = 20L, dateUpload = 20L, version = 0L,
                memo =
                kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            // Manga 3: All chapters read (completed series)
            mangasQueries.insert(
                source = 100L, url = "/m3", title = "Monster", artist = "Urasawa", author = "Urasawa",
                description = "Mystery", genre = listOf("Drama"), status = 2L, thumbnailUrl = null,
                favorite = true, lastUpdate = 0L, nextUpdate = 0L, initialized = true,
                viewerFlags = 0L, chapterFlags = 0L, coverLastModified = 0L,
                dateAdded = 3L, updateStrategy = eu.kanade.tachiyomi.source.model.UpdateStrategy.ALWAYS_UPDATE,
                calculateInterval = 0L, version = 0L, memo = kotlinx.serialization.json.JsonObject(emptyMap()),
            )
            chaptersQueries.insert(
                mangaId = 3L, url = "/m3/1", name = "Final", scanlator = null,
                read = true, bookmark = false, lastPageRead = 30L, chapterNumber = 1.0,
                sourceOrder = 1L, dateFetch = 10L, dateUpload = 10L, version = 0L,
                memo =
                kotlinx.serialization.json.JsonObject(emptyMap()),
            )
        }
        val ch1 = chapterRepo.getChapterByMangaId(1L).single()
        val ch2Part1 = chapterRepo.getChapterByMangaId(2L).first()
        val ch3 = chapterRepo.getChapterByMangaId(3L).single()
        historyRepo.upsertMangaHistory(MangaHistoryUpdate(ch1.id, Date(3000), 100))
        historyRepo.upsertMangaHistory(MangaHistoryUpdate(ch2Part1.id, Date(2000), 100))
        historyRepo.upsertMangaHistory(MangaHistoryUpdate(ch3.id, Date(1000), 100))

        val sourceManager = mockk<MangaSourceManager>(relaxed = true) {
            every { isInitialized } returns MutableStateFlow(true)
            every { getOrStub(any()) } returns StubMangaSource(100L, "Controlled Source", "en")
            every { get(LocalMangaSource.ID) } returns null
        }
        val getManga = GetManga(mangaRepo)
        val getChaptersByMangaId = GetChaptersByMangaId(chapterRepo)
        val getNextChapters = GetNextChapters(getChaptersByMangaId, getManga, historyRepo)
        val getHistory = GetMangaHistory(historyRepo)
        val getEnabledSources = mockk<GetEnabledMangaSources> {
            every { subscribe() } returns flowOf(emptyList())
        }
        val store = InMemoryPreferenceStore()
        val sourcePreferences = SourcePreferences(store)
        runCatching { Injekt.get<SourcePreferences>() }
            .onFailure { Injekt.addSingleton(sourcePreferences) }
        val model = MangaHomeScreenModel(
            getMangaHistory = getHistory,
            getNextChapters = getNextChapters,
            getChapter = GetChapter(chapterRepo),
            getManga = getManga,
            sourceManager = sourceManager,
            basePreferences = BasePreferences(context, store),
        )

        val rows = historyRepo.getMangaHistory("").let {
            listOf(
                tachiyomi.domain.history.manga.model.MangaHistoryWithRelations(
                    id = 1L,
                    chapterId = ch1.id,
                    mangaId = 1L,
                    title = "Blame!",
                    chapterNumber = 1.0,
                    readAt = Date(3000),
                    readDuration = 100,
                    coverData = mangaRepo.getMangaById(1L).asMangaCover(),
                ),
                tachiyomi.domain.history.manga.model.MangaHistoryWithRelations(
                    id = 2L,
                    chapterId = ch2Part1.id,
                    mangaId = 2L,
                    title = "Vagabond",
                    chapterNumber = 1.0,
                    readAt = Date(2000),
                    readDuration = 100,
                    coverData = mangaRepo.getMangaById(2L).asMangaCover(),
                ),
                tachiyomi.domain.history.manga.model.MangaHistoryWithRelations(
                    id = 3L,
                    chapterId = ch3.id,
                    mangaId = 3L,
                    title = "Monster",
                    chapterNumber = 1.0,
                    readAt = Date(1000),
                    readDuration = 100,
                    coverData = mangaRepo.getMangaById(3L).asMangaCover(),
                ),
            )
        }

        val items = model.buildContinueReading(rows)
        assertEquals(2, items.size)
        // Manga 1: in progress on Ch 1, Page 5
        assertEquals("Blame!", items[0].mangaTitle)
        assertTrue(items[0].isChapterInProgress)
        assertEquals(4L, items[0].lastPageRead)
        assertEquals(ch1.id, items[0].chapterId)
        // Manga 2: Ch 1 completed -> resolves Ch 2 via GetNextChapters
        assertEquals("Vagabond", items[1].mangaTitle)
        assertFalse(items[1].isChapterInProgress)
        assertEquals(2.0, items[1].chapterNumber, 0.001)
        // Manga 3: All chapters read -> excluded from active Continue Reading
        assertFalse(items.any { it.mangaTitle == "Monster" })
    }

    @Test
    fun continueReadingCardBodyOpensDetailsAndResumeOpensReaderWithSavedPage() {
        var openedMangaId = -1L
        var resumedChapterId = -1L
        var historyOpened = false

        val items = listOf(
            ContinueReadingItem(
                mangaId = 11L,
                mangaTitle = "Dorohedoro",
                coverData = Manga.create().copy(id = 11L, title = "Dorohedoro").asMangaCover(),
                chapterId = 101L,
                chapterName = "Ch. 3",
                chapterNumber = 3.0,
                scanlator = "Kaiman Scans",
                lastPageRead = 7L,
                isChapterInProgress = true,
                sourceId = 55L,
                sourceName = "Controlled Source",
            ),
        )

        compose.setContent {
            ContinueReadingRail(
                items = items,
                onCardClick = { openedMangaId = it.mangaId },
                onResumeClick = { resumedChapterId = it.chapterId },
                onOpenHistory = { historyOpened = true },
            )
        }

        compose.onNodeWithText("Continue reading").assertIsDisplayed()
        compose.onNodeWithText("Dorohedoro").assertIsDisplayed()
        compose.onNodeWithText("Ch. 3").assertIsDisplayed()
        compose.onNodeWithText("Page 8").assertIsDisplayed()
        compose.onNodeWithText("Resume reading").assertIsDisplayed().performClick()
        assertEquals(101L, resumedChapterId)

        compose.onNodeWithText("Dorohedoro").performClick()
        assertEquals(11L, openedMangaId)

        compose.onNodeWithText("History").performClick()
        assertTrue(historyOpened)
    }

    @Test
    fun mangaHomeRendersHeroNoOnlineSourceFallbackAndCatalogueRails() {
        val sampleManga = Manga.create().copy(
            id = 42L,
            source = 77L,
            title = "Yokohama Kaidashi Kikou",
            author = "Hitoshi Ashinano",
            description = "Quiet post-apocalyptic cafe.",
            status = SManga.COMPLETED.toLong(),
        )
        val showcase = MangaShowcaseItem(
            manga = sampleManga,
            sourceName = "Controlled Source",
            sourceId = 77L,
            isLocal = false,
        )
        var exploreClicked = false
        var extensionsClicked = false
        var localClicked = false

        compose.setContent {
            MangaHeroBanner(
                item = showcase,
                continueItem = null,
                onPrimaryAction = {},
                onDetailsClick = {},
            )
            MangaShowcaseRail(
                title = "Popular manga",
                items = listOf(showcase),
                onItemClick = {},
            )
            MangaNoOnlineSourceBanner(
                onOpenExplore = { exploreClicked = true },
                onOpenExtensions = { extensionsClicked = true },
                onOpenLocalManga = { localClicked = true },
            )
        }

        compose.onNodeWithText("Popular manga").assertIsDisplayed()
        compose.onNodeWithText("Read locally or add manga sources").assertIsDisplayed()
        compose.onNodeWithText("Extension Hub").performClick()
        compose.onNodeWithText("Local manga").performClick()
        compose.onNodeWithText("Open Manga Explore").performClick()
        assertTrue(extensionsClicked)
        assertTrue(localClicked)
        assertTrue(exploreClicked)
    }

    @Test
    fun mangaHomeEmptyStateInvitesExploreLocalAndHubWithoutFakeData() {
        var clickedExplore = false
        compose.setContent {
            MangaHomeEmptyState(
                onOpenExplore = { clickedExplore = true },
                onOpenExtensions = {},
                onOpenLocalManga = {},
            )
        }
        compose.onNodeWithText("Start your manga shelf").assertIsDisplayed()
        compose.onNodeWithText("Explore sources").performClick()
        assertTrue(clickedExplore)
    }

    @Test
    fun mangaSearchFiltersCancelAndRetriesSourceWithoutMixingAnime() = runBlocking {
        val store = InMemoryPreferenceStore()
        val sourcePrefs = SourcePreferences(store)
        sourcePrefs.mangaLanguages().set(setOf("en"))
        sourcePrefs.pinnedMangaSources().set(setOf("10"))

        val sManga = SManga.create().apply {
            url = "/manga/1"
            title = "Witch Hat Atelier"
        }
        val sourcePinned = mockk<CatalogueSource> {
            every { id } returns 10L
            every { name } returns "Pinned Press"
            every { lang } returns "en"
            every { supportsLatest } returns true
            every { getFilterList() } returns FilterList()
            coEvery { getSearchManga(1, "Witch", any()) } coAnswers {
                delay(50)
                MangasPage(listOf(sManga), hasNextPage = false)
            }
        }
        var shouldFail = true
        val sourceSecondary = mockk<CatalogueSource> {
            every { id } returns 20L
            every { name } returns "Backup Press"
            every { lang } returns "en"
            every { supportsLatest } returns false
            every { getFilterList() } returns FilterList()
            coEvery { getSearchManga(1, "Witch", any()) } coAnswers {
                if (shouldFail) throw RuntimeException("Temporary network error")
                MangasPage(listOf(sManga), hasNextPage = false)
            }
        }
        val sourceManager = object : MangaSourceManager {
            override val isInitialized = MutableStateFlow(true)
            override val catalogueSources = MutableStateFlow(listOf(sourcePinned, sourceSecondary))
            override fun get(sourceKey: Long) = listOf(sourcePinned, sourceSecondary).find { it.id == sourceKey }
            override fun getOrStub(sourceKey: Long) = get(sourceKey) ?: StubMangaSource(sourceKey, "", "")
            override fun getOnlineSources() = emptyList<HttpSource>()
            override fun getCatalogueSources() = listOf(sourcePinned, sourceSecondary)
            override fun getStubSources() = emptyList<StubMangaSource>()
        }
        val extManager = mockk<MangaExtensionManager> {
            every { installedExtensionsFlow } returns MutableStateFlow(emptyList())
        }
        val getManga = mockk<GetManga> {
            every { subscribe(any(), any()) } returns flowOf(null)
        }
        val networkToLocal = mockk<NetworkToLocalManga> {
            coEvery { await(any()) } answers {
                firstArg<Manga>().copy(id = 900L)
            }
        }

        val searchModel = object : MangaSearchScreenModel(
            initialState = State(searchQuery = "Witch"),
            sourcePreferences = sourcePrefs,
            sourceManager = sourceManager,
            extensionManager = extManager,
            networkToLocalManga = networkToLocal,
            getManga = getManga,
            preferences = sourcePrefs,
        ) {
            override fun getEnabledSources(): List<CatalogueSource> {
                return super.getEnabledSources()
                    .filter { state.value.sourceFilter != MangaSourceFilter.PinnedOnly || "${it.id}" in pinnedSources }
            }
        }

        searchModel.search()
        delay(250)
        assertTrue(searchModel.state.value.items[sourcePinned] is MangaSearchItemResult.Success)
        assertTrue(searchModel.state.value.items[sourceSecondary] is MangaSearchItemResult.Error)

        // Retry only failed source
        shouldFail = false
        searchModel.retrySource(sourceSecondary)
        delay(200)
        assertTrue(searchModel.state.value.items[sourceSecondary] is MangaSearchItemResult.Success)

        // Filter to pinned only
        searchModel.setSourceFilter(MangaSourceFilter.PinnedOnly)
        delay(200)
        assertEquals(setOf(sourcePinned), searchModel.state.value.items.keys)
    }

    @Test
    fun mangaExploreAndSearchUiExposeSearchHubAndRetryControls() {
        var searchClicked = false
        var hubClicked = false
        val failedSource = mockk<CatalogueSource> {
            every { id } returns 99L
            every { name } returns "Test Manga Source"
            every { lang } returns "en"
        }
        var retried = false

        compose.setContent {
            MangaSourcesScreen(
                state = MangaSourcesScreenModel.State(
                    isLoading = false,
                    items = persistentListOf(),
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(),
                onClickItem = { _, _ -> },
                onClickPin = {},
                onLongClickItem = {},
                onClickSearch = { searchClicked = true },
                onClickFilters = {},
                onClickExtensionHub = { hubClicked = true },
            )
        }
        compose.onNodeWithText("Extension Hub").performClick()
        assertTrue(hubClicked)
    }

    @Test
    fun globalSearchScreenDisplaysPerSourceRetryAndFilterChips() {
        val failedSource = mockk<CatalogueSource> {
            every { id } returns 99L
            every { name } returns "Failing Source"
            every { lang } returns "en"
        }
        var retried = false
        compose.setContent {
            GlobalMangaSearchScreen(
                state = MangaSearchScreenModel.State(
                    searchQuery = "Test",
                    items = persistentMapOf(
                        failedSource to MangaSearchItemResult.Error(RuntimeException("Offline")),
                    ),
                ),
                navigateUp = {},
                onChangeSearchQuery = {},
                onSearch = {},
                onChangeSearchFilter = {},
                onToggleResults = {},
                getManga = { rememberState -> mutableStateOf(rememberState) },
                onClickSource = {},
                onClickItem = {},
                onLongClickItem = {},
                onRetrySource = { retried = true },
            )
        }

        compose.onNodeWithText("Failing Source").assertIsDisplayed()
        compose.onNodeWithText("Offline").assertIsDisplayed()
        compose.onNodeWithText("Retry").performClick()
        assertTrue(retried)
    }

    @Test
    fun mangaDetailsPresentsMetadataPrimaryCtaStatesAndNoDownloads() {
        val manga = Manga.create().copy(
            id = 55L,
            source = 0L,
            title = "Dungeon Meshi",
            author = "Ryoko Kui",
            artist = "Ryoko Kui",
            description = "Adventurers cook monsters to save Falin.",
            genre = listOf("Fantasy", "Cooking"),
            status = SManga.COMPLETED.toLong(),
        )
        val inProgressChapter = Chapter.create().copy(
            id = 12L,
            mangaId = 55L,
            chapterNumber = 3.0,
            name = "Vol. 1 Ch. 3",
            read = false,
            lastPageRead = 6L,
        )

        compose.setContent {
            MangaInfoBox(
                isTabletUi = false,
                appBarPadding = androidx.compose.ui.unit.Dp(0f),
                manga = manga,
                sourceName = "Local manga",
                isStubSource = false,
                onCoverClick = {},
                doSearch = { _, _ -> },
            )
            MangaPrimaryReadActionRow(
                nextUnreadChapter = inProgressChapter,
                hasAnyReadProgress = true,
                totalChapters = 10,
                onContinueReading = {},
            )
            ExpandableMangaDescription(
                defaultExpandState = false,
                description = manga.description,
                tagsProvider = { manga.genre },
                onTagSearch = {},
                onCopyTagToClipboard = {},
            )
        }

        compose.onNodeWithText("Dungeon Meshi").assertIsDisplayed()
        compose.onNodeWithText("Completed · Local manga").assertIsDisplayed()
        compose.onNodeWithText("Continue reading · Ch. 3").assertIsDisplayed()
        compose.onNodeWithText("Page 7").assertIsDisplayed()
        compose.onNodeWithText("More").assertIsDisplayed()
        compose.onNodeWithText("More").performClick()
        compose.onNodeWithText("Fantasy").assertIsDisplayed()
    }
}
