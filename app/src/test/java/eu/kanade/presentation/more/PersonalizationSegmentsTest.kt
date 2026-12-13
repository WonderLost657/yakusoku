package eu.kanade.presentation.more

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.contentsense.model.TaxonomyFeature
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.PreferenceStatus

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class PersonalizationSegmentsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun interestLabelsFollowExistingProfileStatuses() {
        assertEquals("Mild interest", statusLabel(PreferenceStatus.WEAK_POSITIVE))
        assertEquals("Strong interest", statusLabel(PreferenceStatus.STRONG_POSITIVE))
        assertEquals("Conflicted", statusLabel(PreferenceStatus.CONFLICTED))
    }

    @Test fun selectedChoiceIsAccessibleAndCanBeChanged() {
        var selected by mutableStateOf("Sub")
        compose.setContent {
            MaterialTheme {
                SegmentedChoice(listOf("Sub" to "Sub", "Dub" to "Dub"), selected) { selected = it }
            }
        }
        compose.onNodeWithText("Sub").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Dub").assertIsNotSelected().performClick().assertIsSelected()
        compose.onNodeWithText("Sub").assertIsNotSelected()
    }

    @Test fun explicitPolarityChipsMeetMinimumTargetsAndCanBeCleared() {
        val feature = TaxonomyFeature(
            id = "fantasy",
            displayName = "Fantasy",
            dimension = TaxonomyDimension.GENRE,
        )
        var polarity by mutableStateOf<ExplicitPreferencePolarity?>(null)
        compose.setContent {
            MaterialTheme {
                FeaturePreferenceRow(
                    feature = feature,
                    polarity = polarity,
                    onPolarity = { polarity = it },
                )
            }
        }
        compose.onNodeWithText("♥ Like").assertIsNotSelected().assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(ExplicitPreferencePolarity.PREFERRED, polarity)
        compose.onNodeWithText("♥ Like ✓").assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Clear explicit preference").assertHeightIsAtLeast(48.dp).performClick()
        assertNull(polarity)
    }

    @Test fun inferredEmptyStateUsesNeutralInsufficientEvidenceMessage() {
        compose.setContent {
            MaterialTheme {
                InferredEmptyState(onReset = {})
            }
        }
        compose.onNodeWithText("Not enough evidence yet").assertIsDisplayed()
        compose.onNodeWithText("There is not enough recorded activity", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Watch a few episodes", substring = true).assertDoesNotExist()
    }
}
