package eu.kanade.presentation.theme

import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubInstall
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubRow
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubSearch
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubTrust
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class CinematicSharedComponentsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun searchClearAndSelectionStateExposeAccessibleTargets() {
        var query by mutableStateOf("Mushishi")
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                Column {
                    CinematicSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        label = "Search anime",
                        clearLabel = "Clear search",
                    )
                    CinematicFilterChip(selected = true, onClick = {
                    }, label = "Selected", modifier = Modifier.testTag("selected-chip"))
                    CinematicSettingsRow(title = "Enabled setting", selected = true, onClick = {
                    }, modifier = Modifier.testTag("selected-setting"))
                    CinematicSettingsRow(
                        title = "Disabled setting",
                        enabled = false,
                        modifier = Modifier.testTag("disabled-setting"),
                    )
                }
            }
        }

        compose.onNodeWithContentDescription("Clear search").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Mushishi").assertDoesNotExist()
        compose.onNodeWithTag("selected-chip").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithTag("selected-setting").assertIsSelected()
        compose.onNodeWithTag("disabled-setting").assertIsNotEnabled()
        compose.onNodeWithText("Search anime").assertExists()
    }

    @Test
    fun artworkTransitionRendersAccessibleFallbackWhenModelMissing() {
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                CinematicAsyncArtwork(
                    transitionKey = canonicalAnimeTransitionKey(localAnimeId = 42L),
                    model = null,
                    title = "Mushishi",
                    contentDescription = "Mushishi",
                )
            }
        }
        compose.onNodeWithContentDescription("Mushishi artwork unavailable").assertExists()
        compose.onNodeWithText("M").assertExists()
    }

    @Test fun sharedHubControlsSearchInstallAndTrust() {
        var query by mutableStateOf("Fixture")
        var review by mutableStateOf(false)
        var trusted by mutableStateOf(false)
        compose.setContent {
            TachiyomiPreviewTheme(isDark = true) {
                Column {
                    HubSearch(true, query) { query = it }
                    HubRow("Catalogue", "v1.6.1, EN") {
                        HubInstall("Install", false, true) { review = true }
                    }
                    if (review) {
                        HubTrust("Catalogue", "test.fixture", "1.6.1", "abc", { review = false }) {
                            trusted = true
                            review = false
                        }
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("Clear search").performClick()
        compose.onNodeWithText("Fixture").assertDoesNotExist()
        compose.onNodeWithText("Install").performClick()
        compose.onNodeWithText("Trust and enable", ignoreCase = true).performClick()
        compose.runOnIdle { org.junit.Assert.assertTrue(trusted) }
    }
}
