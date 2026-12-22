package eu.kanade.presentation.home

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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
@Config(sdk = [28], application = Application::class, qualifiers = "w360dp-h800dp")
class StitchHeroInteractionTest {
    @get:Rule val compose = createComposeRule()

    private fun anime(id: String, title: String) = HomeMediaItem(
        id = id, title = title, coverUrl = null, bannerUrl = null, description = null,
        score = null, format = "TV", year = "2023", status = null,
    )

    @Test fun spotlightDoesNotRotateWhileTheUserIsReading() {
        val first = anime("first", "First featured anime")
        compose.setContent {
            MaterialTheme {
                Box(Modifier.requiredSize(360.dp, 760.dp)) {
                    AnimeSpotlightCarousel(listOf(first, anime("second", "Second featured anime")), {}, {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(30_000)
        compose.onNodeWithText(first.title).assertIsDisplayed()
        compose.onNodeWithContentDescription("Pause spotlight rotation").assertDoesNotExist()
    }

    @Test fun detailsActionKeepsTheCurrentAnimeIdentity() {
        val first = anime("first", "First featured anime")
        var opened: String? = null
        compose.setContent {
            MaterialTheme {
                Box(Modifier.requiredSize(360.dp, 760.dp)) {
                    AnimeSpotlightCarousel(listOf(first, anime("second", "Second featured anime")), {
                    }, { opened = it.id })
                }
            }
        }
        compose.onNodeWithText("First featured anime").performClick()
        assertEquals("first", opened)
    }

    @Test fun longTitleAndWatchActionRemainReachableWithLargeTextOnSmallPhone() {
        val title = "An unusually long anime title that must remain readable without hiding the viewing actions"
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                    LazyColumn(Modifier.requiredSize(320.dp, 640.dp)) {
                        item { AnimeHeroBanner(anime("long", title), {}, {}) }
                    }
                }
            }
        }
        compose.onNodeWithText(title).assertExists()
        compose.onNodeWithText("Watch").performScrollTo().assertIsDisplayed()
    }
}
