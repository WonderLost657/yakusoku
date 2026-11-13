package eu.kanade.presentation.entries.anime

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.presentation.entries.anime.components.AnimeActionRow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@RunWith(RobolectricTestRunner::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [28], application = Application::class)
class AnimeActionDisclosureTest {
    @get:Rule val compose = createComposeRule()
    @Test fun secondaryActionsRemainReachableInMenu() {
        var update = 0
        var browser = 0
        compose.setContent {
            MaterialTheme {
                AnimeActionRow(false, 0, null, false, {}, {}, { browser++ }, {}, { update++ }, null)
            }
        }
        compose.onNodeWithText("Update schedule").assertDoesNotExist()
        compose.onNodeWithContentDescription("More anime actions").performClick()
        compose.onNodeWithText("Update schedule").performClick()
        compose.runOnIdle { assertEquals(1, update) }
        compose.onNodeWithContentDescription("More anime actions").performClick()
        compose.onNodeWithText("Open in browser").performClick()
        compose.runOnIdle { assertEquals(1, browser) }
    }
}
