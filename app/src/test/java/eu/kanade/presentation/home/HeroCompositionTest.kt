package eu.kanade.presentation.home

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w1000dp-h1000dp")
class HeroCompositionTest {
    @get:Rule val compose = createComposeRule()
    private fun show(width: Int, height: Int, imageWidth: Int, imageHeight: Int, density: Float = 1f) {
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(density)) {
                    Box(Modifier.requiredSize(width.dp, height.dp)) {
                        HeroArtworkComposition(
                            ColorPainter(Color.Blue),
                            imageWidth,
                            imageHeight,
                            Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    @Test fun landscapePaintsTheFullHeroRatherThanAnIntrinsicStrip() {
        show(320, 420, 1900, 400)
        compose.onNodeWithTag("hero_landscape").assertWidthIsEqualTo(320.dp).assertHeightIsEqualTo(420.dp)
        compose.onNodeWithTag("hero_portrait_foreground").assertDoesNotExist()
    }

    @Test fun portraitUsesFullBackdropAndDeliberatelySizedForeground() {
        show(320, 420, 800, 1200)
        compose.onNodeWithTag("hero_portrait_backdrop").assertWidthIsEqualTo(320.dp).assertHeightIsEqualTo(420.dp)
        compose.onNodeWithTag("hero_portrait_foreground").assertWidthIsAtLeast(102.dp).assertIsDisplayed()
        val foreground = compose.onNodeWithTag("hero_portrait_foreground").fetchSemanticsNode().boundsInRoot
        val backdrop = compose.onNodeWithTag("hero_portrait_backdrop").fetchSemanticsNode().boundsInRoot
        assertTrue(foreground.top >= backdrop.top + 64f)
        assertTrue(foreground.bottom <= backdrop.bottom)
    }

    @Test fun tinySourceOnDensePhoneDoesNotBecomeAFloatingPoster() {
        show(320, 420, 120, 180, density = 2f)
        compose.onNodeWithTag("hero_portrait_backdrop").assertWidthIsEqualTo(320.dp)
        compose.onNodeWithTag("hero_portrait_foreground").assertDoesNotExist()
    }

    @Test fun portraitCompositionAdaptsToWideScreens() {
        show(800, 420, 1200, 1600)
        compose.onNodeWithTag("hero_portrait_backdrop").assertWidthIsEqualTo(800.dp)
        compose.onNodeWithTag("hero_portrait_foreground").assertWidthIsAtLeast(160.dp).assertIsDisplayed()
    }

    @Test fun landscapeWithInsufficientResolutionUsesTextureInsteadOfASharpnessClaim() {
        show(320, 420, 40, 20)
        compose.onNodeWithTag("hero_portrait_backdrop").assertWidthIsEqualTo(320.dp).assertHeightIsEqualTo(420.dp)
        compose.onNodeWithTag("hero_portrait_foreground").assertDoesNotExist()
    }

    @Test fun sharedPainterRequestSurvivesRecompositionAndReducedMotionChange() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val file = java.io.File.createTempFile("hero-request-", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(800, 1200, android.graphics.Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val starts = java.util.concurrent.atomic.AtomicInteger()
        val request = coil3.request.ImageRequest.Builder(context).data(file)
            .listener(onStart = { starts.incrementAndGet() }).build()
        var revision by mutableIntStateOf(0)
        var reduced by mutableStateOf(false)
        try {
            compose.setContent {
                MaterialTheme {
                    CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                        Column(Modifier.requiredWidth(320.dp)) {
                            androidx.compose.material3.Text("Revision $revision")
                            HeroArtworkLayers(null, request, Modifier.size(320.dp, 420.dp))
                        }
                    }
                }
            }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("hero_selected_0").fetchSemanticsNodes()
                    .isNotEmpty()
            }
            compose.runOnIdle {
                revision++
                reduced = true
            }
            compose.onNodeWithText("Revision 1").assertExists()
            compose.onNodeWithTag("hero_selected_0").assertIsDisplayed()
            compose.onNodeWithTag("hero_portrait_backdrop").assertIsDisplayed()
            compose.onNodeWithTag("hero_portrait_foreground").assertIsDisplayed()
            assertEquals(1, starts.get())
        } finally {
            file.delete()
        }
    }

    @Test fun pagerSwipeKeepsActionsBoundToTheVisibleAnimeAndIndicatorsBelowThem() {
        var opened: String? = null
        fun anime(id: String, title: String) = eu.kanade.tachiyomi.ui.home.HomeMediaItem(
            id, title, null, null, null, null, "TV", "2025", null,
        )
        compose.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalCinematicReducedMotion provides true) {
                    Box(Modifier.requiredSize(360.dp, 700.dp)) {
                        AnimeSpotlightCarousel(
                            listOf(anime("first", "First featured"), anime("second", "Second featured")),
                            {},
                            { opened = it.id },
                        )
                    }
                }
            }
        }
        compose.onNodeWithTag("hero_pager").performTouchInput { swipeLeft() }
        compose.onNodeWithText("Second featured").assertIsDisplayed()
        compose.onAllNodesWithText("Second featured").onLast().performClick()
        assertEquals("second", opened)
        val action = compose.onAllNodesWithText("Watch").onLast().fetchSemanticsNode().boundsInRoot
        val indicators = compose.onNodeWithTag("hero_page_indicators").fetchSemanticsNode().boundsInRoot
        assertTrue(action.bottom <= indicators.top)
    }

    @Test fun returningToCachedArtworkUsesTheSameVariantWithoutARepeatedFadeRequest() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val file = java.io.File.createTempFile("hero-cache-", ".png")
        val bitmap = android.graphics.Bitmap.createBitmap(800, 1200, android.graphics.Bitmap.Config.ARGB_8888)
        file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val sources = java.util.concurrent.CopyOnWriteArrayList<coil3.decode.DataSource>()
        val request = coil3.request.ImageRequest.Builder(context).data(file)
            .listener(onSuccess = { _, result -> sources.add(result.dataSource) }).build()
        var shown by mutableStateOf(true)
        try {
            compose.setContent {
                MaterialTheme {
                    if (shown) {
                        HeroArtworkLayers(null, request, Modifier.size(320.dp, 420.dp))
                    } else {
                        androidx.compose.material3.Text("Away")
                    }
                }
            }
            compose.waitUntil(10_000) { sources.isNotEmpty() }
            compose.runOnIdle { shown = false }
            compose.onNodeWithText("Away").assertIsDisplayed()
            compose.runOnIdle { shown = true }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("hero_selected_0").fetchSemanticsNodes()
                    .isNotEmpty()
            }
            // Coil's synchronous painter-cache path may skip a second pipeline listener entirely.
            assertTrue(sources.size <= 2)
            if (sources.size == 2) assertEquals(coil3.decode.DataSource.MEMORY_CACHE, sources.last())
            compose.onNodeWithTag("hero_selected_0").assertIsDisplayed()
        } finally {
            file.delete()
        }
    }
}
