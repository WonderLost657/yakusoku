package eu.kanade.presentation.home

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.home.ContinueWatchingItem
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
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
class ContinueWatchingCardTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun composedRecommendationCountsOnlyAfterScrollingIntoView() {
        val item = HomeMediaItem("1", "Recommendation", null, null, null, null, null, null, null)
        val displayed = mutableListOf<String>()
        compose.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(2000.dp))
                    PickedForYourTasteSection("Picks", listOf(item), {}, onItemDisplayed = { media, _ ->
                        displayed.add(media.id)
                    })
                }
            }
        }
        compose.runOnIdle { assertEquals(emptyList<String>(), displayed) }
        compose.onNodeWithText(item.title).performScrollTo()
        compose.runOnIdle { assertEquals(listOf(item.id), displayed) }
    }

    @Test
    fun cardOpensDetailsAndResumeButtonStartsPlayback() {
        var detailsOpens = 0
        var resumes = 0
        compose.setContent {
            MaterialTheme {
                ContinueWatchingCard(
                    item = ContinueWatchingItem(
                        animeId = 7,
                        episodeId = 3,
                        animeTitle = "Example anime",
                        episodeNumber = 3.0,
                        coverData = null,
                        progressPercent = 0.45f,
                        lastSecond = 540,
                        totalSeconds = 1200,
                    ),
                    onClick = { detailsOpens++ },
                    onResumeClick = { resumes++ },
                )
            }
        }

        compose.onNodeWithText("Example anime").assertHasClickAction().performClick()
        compose.onNodeWithText("Resume episode").assertHasClickAction().performClick()

        assertEquals(1, detailsOpens)
        assertEquals(1, resumes)
    }
}
