package eu.kanade.tachiyomi.ui.home

import androidx.compose.animation.core.createChildTransition
import androidx.compose.animation.core.updateTransition
import eu.kanade.presentation.theme.MediaDestination
import android.app.Application
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import eu.kanade.domain.ui.MediaMode
import eu.kanade.domain.ui.UiPreferences
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class MediaSelectorTest {
    @get:Rule val compose = createComposeRule()

    @Test fun phoneRetargetsBeforeSettling() = switch(vertical = false, reduced = false)

    @Test fun railRespectsReducedMotion() = switch(vertical = true, reduced = true)

    @OptIn(androidx.compose.animation.core.ExperimentalTransitionApi::class)
    private fun switch(vertical: Boolean, reduced: Boolean) {
        val choices = mutableListOf<MediaMode>()
        val preferences = UiPreferences(InMemoryPreferenceStore())
        compose.setContent {
            CompositionLocalProvider(LocalCinematicReducedMotion provides reduced) {
                HomeScreen.MediaNavigator(preferences) { tabs, mode, _, select ->
                    val destination = updateTransition(MediaDestination(mode, tabs.current))
                    val media = destination.createChildTransition { it.mode }
                    HomeScreen.MediaSelector(mode, { select(it); choices.add(it) }, vertical, media)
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
