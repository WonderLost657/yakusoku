package eu.kanade.presentation.entries.anime.components

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.domain.library.service.LibraryPreferences

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class, qualifiers = "w400dp-h800dp")
class AnimeEpisodeListItemTest {
    @get:Rule val compose = createComposeRule()
    private val title = "A longer episode title with room to breathe"
    private fun card(
        positionMs: Long = 13_000,
        durationMs: Long = 1_420_000,
        seen: Boolean = false,
        click: () -> Unit = {},
    ) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(360.dp)) {
                    AnimeEpisodeListItem(
                        title = title, date = "May 12", watchProgress = "0:13/23:40", scanlator = "Sub",
                        summary = null, previewUrl = null, seen = seen, bookmark = false, fillermark = false,
                        selected = false, isAnyEpisodeSelected = false,
                        episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
                        onLongClick = {}, onClick = click, onEpisodeSwipe = {}, episodeNumber = 1.0,
                        positionMs = positionMs, durationMs = durationMs,
                    )
                }
            }
        }
    }

    @Test fun validProgressShowsCompactRemainingBadge() {
        card()
        compose.onNodeWithText("23m left", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun unwatchedHasNoRemainingBadge() {
        card(positionMs = 0)
        compose.onNodeWithText("23m left", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun unknownDurationHasNoRemainingBadge() {
        card(durationMs = 0)
        compose.onNodeWithText("23m left", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun completedUsesWatchedPresentation() {
        card(seen = true)
        compose.onNodeWithText("Watched", substring = true, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("23m left", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun cardHasOnlyPlaybackClickAndNoOverflow() {
        var opened = 0
        card(click = { opened++ })
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
        compose.onAllNodes(hasContentDescription("episode feedback", substring = true)).assertCountEquals(0)
        compose.onNodeWithText(title).performClick()
        compose.runOnIdle { assertEquals(1, opened) }
    }

    @Test fun titleReclaimsMenuWidthAndMetadataRemains() {
        card()
        val bounds = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val cardBounds = compose.onNode(hasClickAction()).fetchSemanticsNode().boundsInRoot
        with(compose.density) {
            assertTrue(
                "Title should reach the card trailing padding: $bounds within $cardBounds",
                cardBounds.right - bounds.right <= 17.dp.toPx(),
            )
            assertTrue("Title should have more than half the card width", bounds.width > cardBounds.width / 2)
        }
        compose.onNodeWithText("Episode 1 · 23m left · Sub", useUnmergedTree = true).assertIsDisplayed()
    }
}
