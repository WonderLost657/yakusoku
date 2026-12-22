package eu.kanade.presentation.startup

import android.app.Application
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.presentation.core.components.VerticalFastScroller

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class FastScrollerGestureTest {
    @get:Rule val compose = createComposeRule()

    @Test fun thumbContinuesMovingAfterItsFirstScroll() {
        lateinit var state: LazyListState
        compose.setContent {
            MaterialTheme {
                state = rememberLazyListState()
                VerticalFastScroller(state, Modifier.width(240.dp).height(400.dp).testTag("scroller")) {
                    LazyColumn(state = state) { items(100) { Text("Episode $it", Modifier.height(40.dp)) } }
                }
            }
        }
        compose.runOnIdle { runBlocking { state.scrollToItem(10) } }
        compose.mainClock.advanceTimeBy(150)
        // Touch the trailing thumb, move in stages to force intervening scroll/
        // recomposition, then verify the gesture still changes the list position.
        val node = compose.onNodeWithTag("scroller")
        node.performTouchInput {
            down(Offset(width - 4f, height * .1f))
            moveBy(Offset(0f, height * .1f))
        }
        compose.mainClock.advanceTimeByFrame()
        var first = 0
        compose.runOnIdle { first = state.firstVisibleItemIndex }
        node.performTouchInput {
            moveBy(Offset(0f, height * .2f))
            up()
        }
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(state.firstVisibleItemIndex > first) }
    }
}
