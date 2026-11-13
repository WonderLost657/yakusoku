package eu.kanade.presentation.home

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1000dp-h1000dp")
class HeroArtworkLayoutTest {
    @get:Rule val compose = createComposeRule()
    private fun check(width: Int, height: Int, banner: Any?, poster: Any?) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.requiredSize(width.dp, height.dp)) {
                    HeroArtworkLayers(banner, poster, Modifier.fillMaxSize())
                }
            }
        }
        compose.onNodeWithTag("hero_artwork").assertWidthIsEqualTo(width.dp).assertHeightIsEqualTo(height.dp)
        compose.onNodeWithTag("hero_background").assertWidthIsEqualTo(width.dp).assertHeightIsEqualTo(height.dp)
        compose.onNodeWithTag("hero_covering_image").assertExists()
    }
    @Test fun missingArtworkStillCoversPhonePanel() = check(320, 420, null, null)
    @Test fun wideBannerStillCoversPhonePanel() = check(320, 420, Bitmap.createBitmap(1900, 400, Bitmap.Config.ARGB_8888), null)
    @Test fun posterOnlyStillCoversPanel() = check(320, 420, null, Bitmap.createBitmap(230, 345, Bitmap.Config.ARGB_8888))
    @Test fun tabletPanelIsCovered() = check(800, 420, Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888), null)
    @Test fun landscapePanelIsCovered() = check(640, 280, Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888), null)
}
