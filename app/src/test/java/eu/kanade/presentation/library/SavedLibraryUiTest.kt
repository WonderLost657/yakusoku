package eu.kanade.presentation.library

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import eu.kanade.presentation.home.ContinueWatchingRail
import eu.kanade.presentation.library.components.LibraryToolbar
import eu.kanade.presentation.library.components.LibraryToolbarTitle
import eu.kanade.tachiyomi.ui.home.ContinueWatchingItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class SavedLibraryUiTest {
    @get:Rule val compose = createComposeRule()
    private fun toolbar(
        selected: Int = 0,
        filter: () -> Unit = {},
        selectAll: () -> Unit = {},
        invert: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                var query by remember { mutableStateOf<String?>(null) }
                LibraryToolbar(
                    false, selected, LibraryToolbarTitle("Library", 2), {}, selectAll, invert, filter,
                    {}, {}, {}, query, { query = it }, null,
                )
            }
        }
    }

    @Test fun savedToolbarHasNoHistorySwitcherHeadingOrClearAction() {
        toolbar()
        compose.onNodeWithText("Library").assertIsDisplayed()
        compose.onNodeWithText("Saved", substring = false).assertDoesNotExist()
        compose.onNodeWithText("History", substring = true, ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Clear history", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    @Test fun librarySearchRemainsEditable() {
        toolbar()
        compose.onNodeWithContentDescription("Search").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Cowboy Bebop")
        compose.onNode(hasSetTextAction()).assertTextContains("Cowboy Bebop")
    }

    @Test fun libraryFilterControlStillInvokesSettings() {
        var filters = 0
        toolbar(filter = { filters++ })
        compose.onNodeWithContentDescription("Filter").performClick()
        assertEquals(1, filters)
    }

    @Test fun selectionManagementActionsRemainReachable() {
        var all = 0
        var inverted = 0
        toolbar(selected = 1, selectAll = { all++ }, invert = { inverted++ })
        compose.onNodeWithContentDescription("Select all").performClick()
        compose.onNodeWithContentDescription("Select inverse").performClick()
        assertEquals(1, all)
        assertEquals(1, inverted)
    }

    @Test fun continueWatchingKeepsResumeActionAndProgressWithoutHistoryLink() {
        val item = ContinueWatchingItem(7, 42, "Cowboy Bebop", 3.0, null, 0.25f, 360, 1440)
        var opened: ContinueWatchingItem? = null
        var resumed: ContinueWatchingItem? = null
        compose.setContent { MaterialTheme { ContinueWatchingRail(listOf(item), { opened = it }, { resumed = it }) } }
        compose.onNodeWithText("History", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText(item.animeTitle).performClick()
        assertEquals(item, opened)
        assertEquals(null, resumed)
        compose.onNodeWithText("Resume episode").performClick()
        assertEquals(item, resumed)
        assertEquals(360L, resumed?.lastSecond)
        assertEquals(0.25f, resumed?.progressPercent)
    }
}
