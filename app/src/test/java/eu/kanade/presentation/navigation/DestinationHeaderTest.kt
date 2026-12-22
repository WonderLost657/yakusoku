package eu.kanade.presentation.navigation

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.presentation.home.HomeHeader
import eu.kanade.presentation.home.openHomeSettings
import eu.kanade.presentation.library.anime.AnimeLibraryEmptyState
import eu.kanade.presentation.library.anime.openLibraryDiscovery
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.LibraryToolbarTitle
import eu.kanade.presentation.search.SearchInputField
import eu.kanade.presentation.theme.ContextualTopBar
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab
import eu.kanade.tachiyomi.ui.schedule.ScheduleHeader
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@OptIn(ExperimentalMaterial3Api::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w400dp-h800dp")
class DestinationHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Composable private fun library(
        filter: () -> Unit = {},
        update: () -> Unit = {},
        category: () -> Unit = {},
        random: () -> Unit = {},
    ) {
        var query by remember { mutableStateOf<String?>(null) }
        LibraryToolbar(
            false, 0, LibraryToolbarTitle("Library"), {}, {}, {}, filter, category, update, random,
            query, { query = it }, null,
        )
    }
    private fun noSettings() {
        compose.onAllNodes(hasContentDescription("Settings", substring = true)).assertCountEquals(0)
        compose.onNodeWithText("YAKUSOKU").assertDoesNotExist()
    }

    @Test fun libraryHasOneContextualHeaderAndNoSettingsOrJapaneseSubtitle() {
        compose.setContent { MaterialTheme { library() } }
        compose.onAllNodesWithText("Library").assertCountEquals(1)
        compose.onNodeWithText("私のライブラリ").assertDoesNotExist()
        noSettings()
    }

    @Test fun librarySearchEditsTheLocalQuery() {
        compose.setContent { MaterialTheme { library() } }
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Solo")
        compose.onNode(hasSetTextAction()).assertTextContains("Solo")
    }

    @Test fun libraryFilterRemainsAnAction() {
        var opened = false
        compose.setContent { MaterialTheme { library(filter = { opened = true }) } }
        compose.onNodeWithContentDescription("Filter").performClick()
        assertTrue(opened)
    }
    private fun overflow(label: String, choice: Int) {
        val calls = IntArray(3)
        compose.setContent {
            MaterialTheme { library(update = { calls[0]++ }, category = { calls[1]++ }, random = { calls[2]++ }) }
        }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText(label).performClick()
        assertEquals(1, calls[choice])
    }

    @Test fun libraryUpdateRemainsAccessible() = overflow("Update library", 0)

    @Test fun categoryUpdateRemainsAccessible() = overflow("Update category", 1)

    @Test fun randomEntryRemainsAccessible() = overflow("Open random entry", 2)

    @Test fun browseHeaderHasContextAndNoSettings() {
        compose.setContent { MaterialTheme { ContextualTopBar("Discover") } }
        compose.onNodeWithText("Discover").assertIsDisplayed()
        noSettings()
    }

    @Test fun searchHeaderHasOnlySearchAndFilter() {
        compose.setContent { MaterialTheme { SearchInputField("", {}, {}, {}, false) } }
        compose.onNode(hasSetTextAction()).assertExists()
        noSettings()
    }

    @Test fun scheduleHeaderRetainsControlsWithoutSettings() {
        var inLibraryOnly = false
        compose.setContent {
            MaterialTheme {
                ScheduleHeader(inLibraryOnly = inLibraryOnly, onSelectInLibraryOnly = {
                    inLibraryOnly =
                        it
                })
            }
        }
        compose.onNodeWithText("Schedule").assertIsDisplayed()
        noSettings()
        compose.onNodeWithText("In library").performClick()
        assertTrue(inLibraryOnly)
        compose.onNodeWithText("All airing").performClick()
        assertFalse(inLibraryOnly)
    }
    private object Root : Screen {
        @Composable override fun Content() {}
    }

    @Test fun homeSearchPushesSearchRouteAndBackReturnsHome() {
        lateinit var navigator: Navigator
        compose.setContent {
            MaterialTheme {
                Navigator(Root) { nav ->
                    navigator = nav
                    if (nav.lastItem is SettingsScreen) {
                        TextButton(onClick = { nav.pop() }) { Text("Back") }
                    } else {
                        HomeHeader(onSearch = { nav.openHomeSettings() })
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Search").performClick()
        compose.runOnIdle {
            assertTrue(navigator.lastItem is SettingsScreen)
            assertEquals(2, navigator.items.size)
        }
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithContentDescription("Search").assertIsDisplayed()
        compose.runOnIdle { assertSame(Root, navigator.lastItem) }
    }

    @Test fun emptyLibraryExploresBrowseWithoutAddingNestedNavigation() {
        lateinit var parent: Navigator
        compose.setContent {
            MaterialTheme {
                Navigator(Root) { nav ->
                    parent = nav
                    TabNavigator(AnimeLibraryTab) { tabs ->
                        if (tabs.current == DiscoveryTab) {
                            ContextualTopBar("Discover")
                        } else {
                            AnimeLibraryEmptyState(onExplore = { openLibraryDiscovery(tabs) })
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Your library is empty").assertIsDisplayed()
        compose.onNodeWithText("Save anime to find them here.").assertIsDisplayed()
        compose.onNodeWithText("Explore anime").performClick()
        compose.onNodeWithText("Discover").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, parent.items.size) }
    }

    @Test fun libraryHasOneToolbarHeightAndOneTopInset() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.windowInsetsPadding(WindowInsets(top = 24.dp))) {
                    tachiyomi.presentation.core.components.material.Scaffold(topBar = { library() }) { padding ->
                        Box(Modifier.padding(padding).testTag("content")) { Text("Saved anime") }
                    }
                }
            }
        }
        val body = compose.onNodeWithTag("content").fetchSemanticsNode().boundsInRoot
        with(compose.density) { assertEquals(88.dp.toPx(), body.top, 1.dp.toPx()) }
    }

    @Test fun libraryHeaderKeepsActionsVisibleWithLargeFonts() {
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) { library() }
            }
        }
        compose.onNodeWithText("Library").assertIsDisplayed()
        compose.onNodeWithContentDescription("Search").assertIsDisplayed()
        compose.onNodeWithContentDescription("Filter").assertIsDisplayed()
    }
}
