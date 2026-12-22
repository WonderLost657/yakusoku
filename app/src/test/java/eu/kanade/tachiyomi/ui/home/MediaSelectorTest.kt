package eu.kanade.tachiyomi.ui.home

import android.app.Application
import androidx.compose.animation.core.createChildTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import eu.kanade.presentation.theme.MediaDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MediaSelectorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun phoneRetargetsBeforeSettling() = switch(vertical = false, reduced = false)

    @Test fun railRespectsReducedMotion() = switch(vertical = true, reduced = true)

    @Test fun phoneRespectsReducedMotion() = switch(vertical = false, reduced = true)

    @Test
    @Config(qualifiers = "w840dp-h900dp")
    fun capsuleCentersAcrossResizeAndFontScale() {
        var width by mutableStateOf(800.dp)
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                Box(Modifier.width(width).testTag("region"), contentAlignment = Alignment.Center) {
                    HomeScreen.MediaSelector(MediaMode.MANGA, {})
                }
            }
        }
        for ((region, font) in listOf(800.dp to 1f, 320.dp to 1f, 280.dp to 2f)) {
            compose.runOnIdle {
                width = region
                scale = font
            }
            val left = compose.onNodeWithText("Anime").assertIsNotSelected().assertHeightIsAtLeast(48.dp)
                .getUnclippedBoundsInRoot()
            val right = compose.onNodeWithText("Manga").assertIsSelected().assertHeightIsAtLeast(48.dp)
                .getUnclippedBoundsInRoot()
            val bounds = compose.onNodeWithTag("region").getUnclippedBoundsInRoot()
            assertEquals((left.right - left.left).value, (right.right - right.left).value, 1f)
            assertEquals((left.left - bounds.left).value, (bounds.right - right.right).value, 1f)
            assertTrue(left.left > bounds.left && right.right < bounds.right)
            if (font == 1f) assertTrue((right.right - left.left).value in 215f..241f)
        }
    }

    @Test
    fun horizontalPillWrapsContentAndLetsSideTouchesPassThrough() {
        var behindClicks = 0
        compose.setContent {
            Box(Modifier.width(400.dp)) {
                Box(
                    Modifier
                        .matchParentSize()
                        .testTag("behind")
                        .clickable { behindClicks++ },
                )
                Box(Modifier.align(Alignment.BottomCenter)) {
                    HomeScreen.MediaSelector(MediaMode.ANIME, {})
                }
            }
        }
        val behind = compose.onNodeWithTag("behind")
        val behindBounds = behind.getUnclippedBoundsInRoot()
        val animeBounds = compose.onNodeWithText("Anime").getUnclippedBoundsInRoot()
        val mangaBounds = compose.onNodeWithText("Manga").getUnclippedBoundsInRoot()
        assertTrue(animeBounds.left > behindBounds.left + 32.dp)
        assertTrue(mangaBounds.right < behindBounds.right - 32.dp)
        // Click left and right of the floating pill; both must reach the behind layer.
        behind.performTouchInput {
            click(androidx.compose.ui.geometry.Offset(8f, centerY))
            click(androidx.compose.ui.geometry.Offset(width - 8f, centerY))
        }
        assertEquals(2, behindClicks)
    }

    @OptIn(androidx.compose.animation.core.ExperimentalTransitionApi::class)
    private fun switch(vertical: Boolean, reduced: Boolean) {
        val choices = mutableListOf<MediaMode>()
        val preferences = UiPreferences(InMemoryPreferenceStore())
        compose.setContent {
            CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                HomeScreen.MediaNavigator(preferences) { tabs, mode, _, select ->
                    val destination = updateTransition(MediaDestination(mode, tabs.current))
                    val media = destination.createChildTransition { it.mode }
                    HomeScreen.MediaSelector(mode, {
                        select(it)
                        choices.add(it)
                    }, vertical, media)
                }
            }
        }
        val anime = compose.onNodeWithText("Anime")
        val manga = compose.onNodeWithText("Manga")
        anime.assertIsSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).performClick()
        manga.assertIsNotSelected().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        compose.mainClock.autoAdvance = false
        manga.performClick()
        assertEquals(MediaMode.MANGA, choices.last())
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        manga.assertIsSelected()
        anime.performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(48)
        anime.assertIsSelected()
        manga.performClick()
        assertEquals(MediaMode.MANGA, choices.last())
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(if (reduced) 32 else 360)
        manga.assertIsSelected()
        anime.assertIsNotSelected()
        compose.mainClock.autoAdvance = true
        assertEquals(listOf(MediaMode.MANGA, MediaMode.ANIME, MediaMode.MANGA), choices)
    }
}
