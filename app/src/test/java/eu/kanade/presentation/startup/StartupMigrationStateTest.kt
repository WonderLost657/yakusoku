package eu.kanade.presentation.startup

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertExists
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StartupMigrationStateTest {
    @get:Rule val compose = createComposeRule()

    @Test fun delayedMigrationGatesContentAcrossWaiterRecreation() {
        val migration = CompletableDeferred<Boolean>()
        val shown = mutableStateOf(true)
        compose.setContent {
            if (shown.value) {
                val result = rememberStartupMigration { migration.await() }
                Text(if (result == null) "waiting" else "database ready")
            }
        }
        compose.onNodeWithText("waiting").assertExists()
        compose.runOnIdle { shown.value = false }
        compose.waitForIdle()
        assertFalse(migration.isCancelled)
        compose.runOnIdle { shown.value = true }
        compose.onNodeWithText("waiting").assertExists()
        compose.runOnIdle { migration.complete(true) }
        compose.onNodeWithText("database ready").assertExists()
    }
}
