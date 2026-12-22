package eu.kanade.presentation.more

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.more.settings.screen.SettingsAdvancedScreen
import eu.kanade.presentation.more.settings.screen.SettingsAppearanceScreen
import eu.kanade.presentation.more.settings.screen.SettingsBrowseScreen
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.SettingsLibraryScreen
import eu.kanade.presentation.more.settings.screen.SettingsReaderScreen
import eu.kanade.presentation.more.settings.screen.SettingsSearchScreen
import eu.kanade.presentation.more.settings.screen.SettingsSecurityScreen
import eu.kanade.presentation.more.settings.screen.SettingsTrackingScreen
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsAccountScreen
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.home.HomeTab
import eu.kanade.tachiyomi.ui.home.MangaExploreTab
import eu.kanade.tachiyomi.ui.home.MangaHomeTab
import eu.kanade.tachiyomi.ui.home.MangaUpdatesTab
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.schedule.ScheduleTab
import eu.kanade.tachiyomi.ui.setting.PlayerSettingsScreen
import eu.kanade.tachiyomi.ui.stats.StatsTab
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class YouHubAndHistoryTest {

    @get:Rule
    val compose = createComposeRule()

    private object MoreRoot : Screen {
        @androidx.compose.runtime.Composable
        override fun Content() = MoreScreen()
    }

    private fun registerMoreDependencies(mode: MediaMode = MediaMode.ANIME) {
        val store = InMemoryPreferenceStore()
        val uiPrefs = UiPreferences(store).also { it.mediaMode().set(mode) }
        val feedbackRepo = FeedbackRepository(store)
        val authManager = mockk<AuthManager> {
            every { state } returns MutableStateFlow(AuthState.Guest)
        }
        Injekt.addSingleton(authManager)
        Injekt.addSingleton(feedbackRepo)
        Injekt.addSingleton(uiPrefs)
    }

    @Test
    fun mediaSelectorHiddenOnlyOnMoreTabAndPaddingDropsPillGap() {
        assertFalse(HomeScreen.showMediaSelectorFor(MoreTab))
        listOf(
            HomeTab,
            MangaHomeTab,
            DiscoveryTab,
            MangaExploreTab,
            AnimeLibraryTab,
            MangaLibraryTab,
            ScheduleTab,
            MangaUpdatesTab,
        ).forEach { tab ->
            assertTrue("Expected MediaSelector visible on $tab", HomeScreen.showMediaSelectorFor(tab))
        }

        val withPill = HomeScreen.floatingPillPaddingFor(
            useNavigationRail = false,
            bottomNavVisible = true,
            showMediaSelector = true,
            navBarBottom = 16.dp,
        )
        val withoutPill = HomeScreen.floatingPillPaddingFor(
            useNavigationRail = false,
            bottomNavVisible = true,
            showMediaSelector = false,
            navBarBottom = 16.dp,
        )
        assertEquals(HomeScreen.FloatingBottomChromePadding + 16.dp, withPill)
        assertEquals(HomeScreen.FloatingNavOnlyBottomChromePadding + 16.dp, withoutPill)
        assertEquals(HomeScreen.FloatingMediaPillGap + HomeScreen.FloatingMediaPillHeight, withPill - withoutPill)
        assertEquals(0.dp, HomeScreen.floatingPillPaddingFor(true, true, false, 16.dp))
        assertEquals(0.dp, HomeScreen.floatingPillPaddingFor(false, false, true, 16.dp))
    }

    @Test
    fun moreScreenUnifiesHubWithZeroSettingsRowAndAllDestinations() {
        registerMoreDependencies()
        lateinit var navigator: Navigator
        compose.setContent {
            MaterialTheme {
                Navigator(MoreRoot) { nav ->
                    navigator = nav
                    if (nav.lastItem == MoreRoot) MoreScreen() else Text("Destination")
                }
            }
        }

        compose.onNodeWithText("You").assertIsDisplayed()
        compose.onNodeWithText("Settings").assertDoesNotExist()
        compose.onNodeWithText("Anime statistics").assertDoesNotExist()
        compose.onNodeWithText("Watch history").assertDoesNotExist()
        compose.onNodeWithText("Reading history").assertDoesNotExist()

        val expectedRows = listOf(
            "Manage account" to SettingsAccountScreen::class.java,
            "History" to UnifiedHistoryScreen::class.java,
            "Statistics" to StatsTab::class.java,
            "Personalization" to PersonalizationSettingsScreen::class.java,
            "Tracking" to SettingsTrackingScreen::class.java,
            "Extensions" to ExtensionHubScreen::class.java,
            "Library" to SettingsLibraryScreen::class.java,
            "Discovery" to SettingsBrowseScreen::class.java,
            "Player" to PlayerSettingsScreen::class.java,
            "Reading" to SettingsReaderScreen::class.java,
            "Appearance" to SettingsAppearanceScreen::class.java,
            "Backup and restore" to SettingsDataScreen::class.java,
            "Security and privacy" to SettingsSecurityScreen::class.java,
            "Advanced" to SettingsAdvancedScreen::class.java,
            "About" to AboutScreen::class.java,
        )

        expectedRows.forEach { (label, expectedScreen) ->
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(label))
            compose.onNodeWithText(label).performClick()
            compose.runOnIdle {
                assertTrue("Expected $label to open ${expectedScreen.simpleName}, got ${navigator.lastItem}", expectedScreen.isInstance(navigator.lastItem))
                navigator.pop()
            }
        }

        compose.onNodeWithContentDescription("Search").performClick()
        compose.runOnIdle {
            assertTrue(navigator.lastItem is SettingsSearchScreen)
        }
    }

    @Test
    fun unifiedHistoryScaffoldSwitchesCleanlyBetweenAnimeAndManga() {
        var selectedIsManga by mutableStateOf(false)
        compose.setContent {
            MaterialTheme {
                UnifiedHistoryScaffold(
                    selectedIsManga = selectedIsManga,
                    onSelectMedia = { selectedIsManga = it },
                    onBack = {},
                    searchOpen = false,
                    onToggleSearch = {},
                    onReloadAnime = {},
                    onExportAnime = {},
                    onClearAll = {},
                    animeActionsEnabled = true,
                    animeContent = { Text("Anime watch history list") },
                    mangaContent = { Text("Manga reading history list") },
                )
            }
        }

        compose.onNodeWithText("History").assertIsDisplayed()
        compose.onNodeWithText("Anime").assertIsSelected()
        compose.onNodeWithText("Anime watch history list").assertIsDisplayed()
        compose.onNodeWithText("Manga reading history list").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search watch history").assertIsDisplayed()

        compose.onNodeWithText("Manga").performClick()
        compose.onNodeWithText("Manga").assertIsSelected()
        compose.onNodeWithText("Manga reading history list").assertIsDisplayed()
        compose.onNodeWithText("Anime watch history list").assertDoesNotExist()
        compose.onNodeWithContentDescription("Search reading history").assertIsDisplayed()
    }
}
