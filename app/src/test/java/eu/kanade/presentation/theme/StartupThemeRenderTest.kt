package eu.kanade.presentation.theme

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w362dp-h802dp")
class StartupThemeRenderTest {
    @get:Rule val compose = createComposeRule()

    @After
    fun resetCinematicTokens() {
        CinematicTokens.updateActivePalette(DarkTokenPalette)
    }

    @Test fun firstRootCompositionUsesProductionTypography() {
        Class.forName("eu.kanade.presentation.theme.TachiyomiThemeKt")
        compose.setContent { TachiyomiPreviewTheme { Text("Startup content") } }
        compose.onNodeWithText("Startup content").assertIsDisplayed()
    }

    @Test fun initialHomeLoadingStateRendersWithAppTheme() {
        compose.setContent {
            TachiyomiPreviewTheme {
                eu.kanade.presentation.home.HomeLoadingSkeleton()
            }
        }
        compose.onRoot().assertExists()
    }

    @Test fun offlineHomeErrorStateRemainsUsable() {
        var retries = 0
        compose.setContent {
            TachiyomiPreviewTheme {
                eu.kanade.presentation.home.HomeErrorState("Unable to connect", { retries++ })
            }
        }
        compose.onNodeWithText("Retry", ignoreCase = true).performClick()
        assertEquals(1, retries)
    }
}
