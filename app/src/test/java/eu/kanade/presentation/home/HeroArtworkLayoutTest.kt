package eu.kanade.presentation.home

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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

    @Test fun wideBannerStillCoversPhonePanel() = check(
        320,
        420,
        Bitmap.createBitmap(1900, 400, Bitmap.Config.ARGB_8888),
        null,
    )

    @Test fun posterOnlyStillCoversPanel() = check(
        320,
        420,
        null,
        Bitmap.createBitmap(230, 345, Bitmap.Config.ARGB_8888),
    )

    @Test fun tabletPanelIsCovered() = check(800, 420, Bitmap.createBitmap(1600, 900, Bitmap.Config.ARGB_8888), null)

    @Test fun landscapePanelIsCovered() = check(640, 280, Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888), null)
    private fun imageFile(width: Int, height: Int): java.io.File =
        java.io.File.createTempFile("home-artwork-", ".png").apply {
            outputStream().use { stream ->
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.BLUE)
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                bitmap.recycle()
            }
        }

    @Test fun realDecodeChoosesSufficientPosterOverTinyPrimary() {
        val banner = imageFile(40, 20)
        val poster = imageFile(800, 1000)
        try {
            check(320, 420, banner.toURI().toString(), poster.toURI().toString())
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("hero_selected_1").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("hero_selected_1").assertIsDisplayed()
        } finally {
            banner.delete()
            poster.delete()
        }
    }

    @Test fun realDecodeKeepsBetterBannerWhenFallbackIsTiny() {
        val banner = imageFile(1900, 400)
        val poster = imageFile(40, 60)
        try {
            check(320, 420, banner.toURI().toString(), poster.toURI().toString())
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("hero_selected_0").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("hero_candidate_1").assertDoesNotExist()
            compose.onNodeWithTag("hero_selected_0").assertIsDisplayed()
        } finally {
            banner.delete()
            poster.delete()
        }
    }

    @Test fun decodedArtworkSurvivesUnrelatedRecomposition() {
        val poster = imageFile(800, 1000)
        var revision by mutableStateOf(0)
        try {
            compose.setContent {
                MaterialTheme {
                    Box(Modifier.requiredSize(320.dp, 420.dp).testTag("revision_$revision")) {
                        HeroArtworkLayers(null, poster.toURI().toString(), Modifier.fillMaxSize())
                    }
                }
            }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("hero_selected_0").fetchSemanticsNodes().isNotEmpty()
            }
            compose.runOnIdle { revision++ }
            compose.onNodeWithTag("revision_1").assertExists()
            compose.onNodeWithTag("hero_selected_0").assertIsDisplayed()
        } finally {
            poster.delete()
        }
    }

    @Test fun failedPrimaryFallsBackToDecodedPoster() {
        val poster = imageFile(800, 1000)
        try {
            check(320, 420, "file:///missing-yakusoku-hero.png", poster.toURI().toString())
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("hero_selected_1").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("hero_selected_1").assertIsDisplayed()
        } finally {
            poster.delete()
        }
    }
}
