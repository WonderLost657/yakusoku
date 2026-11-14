package eu.kanade.tachiyomi.startup

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.App
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.ui.main.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Runs against the actual installed dev Application. Never clears app data or account tokens. */
@RunWith(AndroidJUnit4::class)
class StartupSmokeTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun launch() = ActivityScenario.launch<MainActivity>(
        requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)),
    )

    private fun awaitText(text: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText(text, ignoreCase = true))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text, ignoreCase = true).assertIsDisplayed()
    }

    private fun asGuest(block: () -> Unit) {
        val preferences = Injekt.get<AuthPreferences>()
        // Do not modify an existing authenticated test-device account.
        assumeFalse(preferences.isLoggedIn().get())
        val guest = preferences.isGuestMode()
        val wasSet = guest.isSet()
        val previous = guest.get()
        try {
            guest.set(true)
            block()
        } finally {
            if (wasSet) guest.set(previous) else guest.delete()
        }
    }

    @Test fun installedDevLauncherAndCoreDependenciesAreValid() {
        assertTrue(BuildConfig.DEBUG)
        assertEquals(BuildConfig.APPLICATION_ID, context.packageName)
        assertTrue(context.packageName.endsWith(".dev"))
        assertNotEquals(context.packageName.removeSuffix(".dev"), context.packageName)
        val launcher = requireNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
        assertEquals(MainActivity::class.java.name, launcher.component?.className)
        val provider = context.packageManager.resolveContentProvider("${context.packageName}.provider", 0)
        assertEquals(context.packageName, requireNotNull(provider).packageName)
        assertTrue(context.applicationContext is App)
        assertNotNull(Injekt.get<AuthManager>())
        assertNotNull(Injekt.get<NetworkHelper>())
        assertNotNull(Injekt.get<AnimeSourceManager>())
    }

    @Test fun freshSignedOutInstallShowsGuestEntry() {
        val preferences = Injekt.get<AuthPreferences>()
        assumeFalse(preferences.isLoggedIn().get() || preferences.isGuestMode().get())
        launch().use {
            awaitText("Sign In")
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("Continue as Guest"))
            awaitText("Continue as Guest")
        }
    }

    @Test fun guestHomeAndRootNavigationRender() = asGuest {
        launch().use { scenario ->
            awaitText("Home")
            listOf("Search", "Discover", "Library", "History").forEach {
                compose.onNodeWithText(it).performClick()
                awaitText(it)
            }
            compose.onNodeWithText("Schedule").performClick()
            awaitText("Today")
            compose.onNodeWithText("Settings").performClick()
            awaitText("Account & Profile")
            scenario.onActivity { assertFalseFinishing(it) }
        }
    }

    @Test fun guestRootSurvivesRecreationAndBackgroundReopen() = asGuest {
        launch().use { scenario ->
            awaitText("Home")
            scenario.recreate()
            awaitText("Home")
            scenario.moveToState(Lifecycle.State.CREATED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitText("Home")
        }
    }

    @Test fun offlineSignedOutGuestCanReachSearch() = asGuest {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        assumeTrue("Run with airplane mode enabled", connectivity.activeNetwork == null)
        launch().use {
            awaitText("Home")
            compose.onNodeWithText("Search").performClick()
            awaitText("Search")
        }
    }

    private fun assertFalseFinishing(activity: MainActivity) {
        assertTrue(!activity.isFinishing && !activity.isDestroyed)
    }
}
