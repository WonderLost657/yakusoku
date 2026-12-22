package eu.kanade.tachiyomi.ui.setting

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.entries.anime.model.downloadedFilter
import eu.kanade.domain.entries.anime.model.episodesFiltered
import eu.kanade.domain.entries.anime.model.seasonDownloadedFilter
import eu.kanade.domain.entries.anime.model.seasonsFiltered
import eu.kanade.domain.entries.manga.model.chaptersFiltered
import eu.kanade.domain.entries.manga.model.downloadedFilter
import eu.kanade.presentation.entries.components.EntryBottomActionMenu
import eu.kanade.presentation.entries.components.EntryToolbar
import eu.kanade.presentation.entries.components.LibraryBottomActionMenu
import eu.kanade.presentation.more.settings.screen.SettingsMenu
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.TriState
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.anime.model.AnimeLibrarySort
import tachiyomi.domain.library.manga.model.MangaLibrarySort
import tachiyomi.domain.library.service.LibraryPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = android.app.Application::class, qualifiers = "w360dp-h800dp")
class NoDownloadsRegressionTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun settingsMenuExposesNoDownloadCategory() {
        compose.setContent {
            TachiyomiPreviewTheme {
                SettingsMenu(
                    state = AuthState.Guest,
                    account = {},
                    appearance = {},
                    security = {},
                    about = {},
                    tracking = {},
                    extensions = {},
                    data = {},
                    statistics = {},
                    library = {},
                    browse = {},
                    reader = {},
                )
            }
        }
        compose.onAllNodesWithText("Download", substring = true, ignoreCase = true)
            .fetchSemanticsNodes().let { assertTrue("Expected no download items in SettingsMenu", it.isEmpty()) }
    }

    @Test
    fun entryToolbarAndActionMenusExposeNoDownloadActions() {
        Injekt.addSingleton(mockk<eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences>(relaxed = true))
        compose.setContent {
            TachiyomiPreviewTheme {
                EntryToolbar(
                    title = "Title",
                    hasFilters = false,
                    navigateUp = {},
                    onClickFilter = {},
                    onClickShare = {},
                    onClickEditCategory = {},
                    onClickRefresh = {},
                    onClickMigrate = {},
                    onClickSettings = {},
                    changeAnimeSkipIntro = null,
                    actionModeCounter = 0,
                    onCancelActionMode = {},
                    onSelectAll = {},
                    onInvertSelection = {},
                    titleAlphaProvider = { 1f },
                    backgroundAlphaProvider = { 1f },
                    isManga = true,
                )
                EntryBottomActionMenu(
                    visible = true,
                    isManga = true,
                    onBookmarkClicked = {},
                    onMarkAsViewedClicked = {},
                )
                LibraryBottomActionMenu(
                    visible = true,
                    isManga = true,
                    onChangeCategoryClicked = {},
                    onMarkAsViewedClicked = {},
                    onMarkAsUnviewedClicked = {},
                    onDeleteClicked = {},
                )
            }
        }
        compose.onAllNodesWithText("Download", substring = true, ignoreCase = true)
            .fetchSemanticsNodes().let { assertTrue("Expected no download labels in action menus", it.isEmpty()) }
        compose.onAllNodesWithContentDescription("Download", substring = true, ignoreCase = true)
            .fetchSemanticsNodes().let { assertTrue("Expected no download icons in toolbar/action menus", it.isEmpty()) }
    }

    @Test
    fun legacyDownloadFiltersAndSortModesFallbackCleanly() {
        val manga = Manga.create().copy(chapterFlags = Manga.CHAPTER_SHOW_DOWNLOADED)
        assertEquals(TriState.DISABLED, manga.downloadedFilter)
        assertFalse(manga.chaptersFiltered())

        val anime = Anime.create().copy(
            episodeFlags = Anime.EPISODE_SHOW_DOWNLOADED,
            seasonFlags = Anime.SEASON_SHOW_DOWNLOADED,
        )
        assertEquals(TriState.DISABLED, anime.downloadedFilter)
        assertEquals(TriState.DISABLED, anime.seasonDownloadedFilter)
        assertFalse(anime.episodesFiltered())
        assertFalse(anime.seasonsFiltered())

        assertEquals(
            MangaLibrarySort.Type.Alphabetical,
            MangaLibrarySort.deserialize("DOWNLOADED,ASCENDING").type,
        )
        assertEquals(
            AnimeLibrarySort.Type.Alphabetical,
            AnimeLibrarySort.deserialize("DOWNLOADED,ASCENDING").type,
        )
    }

    @Test
    fun mangaDownloadManagerNoOpStubNeverQueuesOrReportsDownloads() {
        val manager = MangaDownloadManager(
            context = mockk(relaxed = true),
            storageManager = mockk(relaxed = true),
            provider = mockk(relaxed = true),
            cache = mockk(relaxed = true),
            getCategories = mockk(relaxed = true),
            sourceManager = mockk(relaxed = true),
            downloadPreferences = mockk(relaxed = true),
        )
        assertFalse(manager.isRunning)
        assertFalse(manager.isChapterDownloaded("Ch 1", null, "Title", 1L))
        assertEquals(0, manager.getDownloadCount())
        assertEquals(0L, manager.getDownloadSize())
        assertTrue(manager.queueState.value.isEmpty())
    }
}
