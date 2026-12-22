package eu.kanade.presentation.schedule

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import eu.kanade.domain.feedback.Reaction
import eu.kanade.presentation.feedback.FeedbackMenuControl
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.tachiyomi.ui.schedule.ScheduleDay
import eu.kanade.tachiyomi.ui.schedule.ScheduleEpisodeItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.time.LocalDate

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CompactScheduleTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2026, 11, 14)
    private fun days() = (0L..13L).map {
        val date = today.plusDays(it)
        ScheduleDay(date, "unused", "unused", 0, 0)
    }
    private fun dateNode(date: LocalDate) = compose.onNodeWithContentDescription(
        date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)),
    )
    private val episode = ScheduleEpisodeItem(
        1, 100, "A very long anime title that must truncate before reaching any adjacent feedback action",
        null, 7, 0, "10:30 AM", "Aired", listOf("Adventure"), "88", false,
    )

    @Test fun selectingDateChangesContentAndSurvivesRecomposition() {
        var selected by mutableStateOf(today)
        var unrelated by mutableIntStateOf(0)
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(320.dp)) {
                    ScheduleDayTabs(days(), selected, { selected = it }, today = today)
                    androidx.compose.material3.Text("Schedule $selected / $unrelated")
                }
            }
        }
        dateNode(today.plusDays(1)).performClick().assertIsSelected()
        compose.onNodeWithText("Schedule ${today.plusDays(1)} / 0").assertExists()
        compose.runOnIdle { unrelated++ }
        dateNode(today.plusDays(1)).assertIsSelected()
    }

    @Test fun todayShowsOneLabelAndAccessibleDate() {
        compose.setContent { MaterialTheme { ScheduleDayTabs(days(), today, {}, today = today) } }
        dateNode(today).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Today"))
        compose.onNodeWithText("Today").assertIsDisplayed()
        dateNode(today).assertWidthIsEqualTo(60.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test fun horizontalStripScrollsToOffscreenDate() {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    ScheduleDayTabs(days(), today, {}, today = today, modifier = Modifier.testTag("dates"))
                }
            }
        }
        compose.onNodeWithTag("dates").performScrollToIndex(13)
        dateNode(today.plusDays(13)).assertIsDisplayed().performClick()
    }

    @Test fun calendarSelectionOutsideStripIsReachable() {
        val custom = today.plusMonths(2)
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    ScheduleDayTabs(days(), custom, {}, today = today)
                }
            }
        }
        dateNode(custom).assertIsDisplayed().assertIsSelected()
    }

    @Test fun dateTouchRegionsDoNotOverlapOrChangeWidthWhenSelected() {
        compose.setContent { MaterialTheme { ScheduleDayTabs(days(), today, {}, today = today) } }
        val first = dateNode(today).fetchSemanticsNode().boundsInRoot
        val second = dateNode(today.plusDays(1)).fetchSemanticsNode().boundsInRoot
        assertTrue(first.right <= second.left)
        assertEquals(first.width, second.width, 0.1f)
    }

    @Test fun feedbackRetainsLikeDislikeAndDismissesMenu() {
        var chosen: Reaction? = null
        compose.setContent {
            MaterialTheme {
                FeedbackMenuControl(Reaction.NEUTRAL, false) { chosen = it }
            }
        }
        compose.onNodeWithContentDescription(
            "anime feedback: neutral",
        ).assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp).performClick()
        compose.onNodeWithText("Like anime").performClick()
        assertEquals(Reaction.LIKE, chosen)
        compose.onNodeWithText("Like anime").assertDoesNotExist()
        compose.onNodeWithContentDescription("anime feedback: neutral").performClick()
        compose.onNodeWithText("Dislike anime").performClick()
        assertEquals(Reaction.DISLIKE, chosen)
    }

    @Test fun feedbackDoesNotTriggerParentCardTap() {
        var taps = 0
        compose.setContent {
            MaterialTheme {
                androidx.compose.material3.Surface(onClick = { taps++ }) {
                    Row {
                        androidx.compose.material3.Text("Poster")
                        FeedbackMenuControl(Reaction.LIKE, true) {}
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("episode feedback: like").performClick()
        assertEquals(0, taps)
        compose.onNodeWithText("Like episode").assertIsSelected()
    }

    @Test fun smallScreenCardRetainsTitleEpisodeTimeAndTap() {
        var taps = 0
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    ScheduleEpisodeContent(episode, { taps++ }) {
                        FeedbackMenuControl(Reaction.NEUTRAL, false) {}
                    }
                }
            }
        }
        compose.onNodeWithText(episode.title).assertIsDisplayed().performClick()
        compose.onNodeWithText("Episode 7").assertIsDisplayed()
        compose.onNodeWithText("10:30 AM").assertIsDisplayed()
        compose.onNodeWithText("Aired").assertIsDisplayed()
        assertEquals(1, taps)
        val title = compose.onNodeWithText(episode.title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val menu = compose.onNodeWithContentDescription("anime feedback: neutral").fetchSemanticsNode().boundsInRoot
        assertTrue(title.right <= menu.left)
        compose.onNodeWithContentDescription("anime feedback: neutral").performClick()
        assertEquals(1, taps)
    }

    @Test fun compactIconsAndFiltersAllocateSeparateAccessibleRegions() {
        var clicked = false
        compose.setContent {
            MaterialTheme {
                Row {
                    CinematicIconButton(Icons.Default.MoreVert, "Actions", {}, Modifier.testTag("icon"))
                    CinematicFilterChip(false, { clicked = true }, "Filter", Modifier.testTag("filter"))
                }
            }
        }
        compose.onNodeWithTag("icon").assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        compose.onNodeWithTag("filter").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(clicked)
        val icon = compose.onNodeWithTag("icon").fetchSemanticsNode().boundsInRoot
        val filter = compose.onNodeWithTag("filter").fetchSemanticsNode().boundsInRoot
        assertTrue(icon.right <= filter.left)
    }
}
