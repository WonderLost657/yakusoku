package eu.kanade.presentation.home

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class HomeHeaderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun logoAndIconOnlySettingsAreAccessible() {
        var opened = 0
        compose.setContent { MaterialTheme { HomeHeader({ opened++ }) } }
        compose.onNodeWithContentDescription("Yakusoku").assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").assertHasClickAction().performClick()
        assertEquals(1, opened)
        compose.onNodeWithText("Settings").assertDoesNotExist()
        compose.onNodeWithTag("home_settings").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test fun smallPhoneLargeTextAndStatusInsetKeepBrandAndActionSeparate() {
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    Box(Modifier.requiredWidth(320.dp).testTag("host").padding(top = 24.dp)) {
                        HomeHeader({})
                    }
                }
            }
        }
        val brand = compose.onNodeWithContentDescription("Yakusoku").fetchSemanticsNode().boundsInRoot
        val settings = compose.onNodeWithTag("home_settings").fetchSemanticsNode().boundsInRoot
        val host = compose.onNodeWithTag("host").fetchSemanticsNode().boundsInRoot
        assertTrue(brand.right <= settings.left)
        assertTrue(settings.right <= host.right)
        assertTrue(settings.top > host.top)
        compose.onNodeWithText("Yakusoku", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun headerOverlaysArtworkRatherThanReservingAnotherBannerRow() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.requiredSize(320.dp, 420.dp)) {
                    Box(Modifier.fillMaxSize().background(Color.Blue).testTag("artwork"))
                    HomeHeader({})
                }
            }
        }
        val artwork = compose.onNodeWithTag("artwork").fetchSemanticsNode().boundsInRoot
        val header = compose.onNodeWithTag("home_header").fetchSemanticsNode().boundsInRoot
        assertEquals(artwork.top, header.top)
        assertTrue(artwork.contains(header.center))
        // The Home header has no filled Surface: its bottom scrim stop is fully transparent.
        assertEquals(Color.Transparent, homeHeaderScrimStops.last())
        assertTrue(homeHeaderScrimStops.first().alpha < 1f)
    }
}
