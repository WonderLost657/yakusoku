package eu.kanade.presentation.startup

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.presentation.core.components.WheelNumberPicker

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class WheelPickerCompositionTest {
    @get:Rule val compose = createComposeRule()

    @Test fun emptyItemsNeverEmitFabricatedSelection() {
        val selected = mutableListOf<Int>()
        compose.setContent {
            MaterialTheme {
                WheelNumberPicker(items = persistentListOf<Number>(), onSelectionChanged = { selected.add(it) })
            }
        }
        compose.waitForIdle()
        assertTrue(selected.isEmpty())
    }
}
