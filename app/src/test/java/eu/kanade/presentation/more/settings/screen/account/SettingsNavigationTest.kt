package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.more.settings.screen.*
import eu.kanade.presentation.more.settings.screen.about.AboutScreen
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class SettingsNavigationTest {
    @get:Rule val compose = createComposeRule()
    private object Root : Screen { @Composable override fun Content() {} }
    private fun check(label: String, expected: Class<*>) {
        val manager = mockk<AuthManager>()
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(manager)
        lateinit var navigator: Navigator
        compose.setContent { MaterialTheme {
            Navigator(Root) { nav ->
                navigator = nav
                // Exercise production route callbacks without initializing every destination's services.
                if (nav.lastItem == Root) SettingsMainScreen.Content(false) else Text("Destination")
            }
        } }
        compose.onNodeWithText(label).performScrollTo().performClick()
        compose.runOnIdle { assertTrue(expected.isInstance(navigator.lastItem)); assertEquals(2, navigator.items.size) }
    }

    @Test fun animeTrackingOpensSettingsTrackingScreenRoute() = check("Anime Tracking", SettingsTrackingScreen::class.java)
    @Test fun accountCardOpensProductionProfileRoute() = check("Guest", SettingsAccountScreen::class.java)
    @Test fun extensionsOpensExtensionHubRoute() = check("Extensions", eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen::class.java)
    @Test fun appearanceOpensExistingRoute() = check("Appearance", SettingsAppearanceScreen::class.java)
    @Test fun securityOpensExistingRoute() = check("Security and privacy", SettingsSecurityScreen::class.java)
    @Test fun aboutOpensExistingRoute() = check("About", AboutScreen::class.java)
    @Test fun searchIsAnExistingFunctionalRoute() {
        val manager = mockk<AuthManager>()
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(manager)
        lateinit var navigator: Navigator
        compose.setContent { MaterialTheme { Navigator(Root) { nav ->
            navigator = nav
            if (nav.lastItem == Root) SettingsMainScreen.Content(false) else Text("Destination")
        } } }
        compose.onNodeWithContentDescription("Search").performClick()
        compose.runOnIdle { assertTrue(navigator.lastItem is SettingsSearchScreen) }
    }
    @Test fun settingsScreenRendersCorrectSectionsAndNoLegacyMenus() {
        val manager = mockk<AuthManager>()
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(manager)
        compose.setContent { MaterialTheme { Navigator(Root) { SettingsMainScreen.Content(false) } } }
        compose.onNodeWithText("Anime Tracking").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Connect accounts and choose your active tracker").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Extensions").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Installed providers, repositories and sources").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Appearance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Theme, colors and display").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Security and privacy").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("App lock and privacy controls").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("About").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Version, licenses and project").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("Setup & Onboarding").assertDoesNotExist()

        listOf("Player", "Data and storage", "Advanced").forEach { legacy ->
            compose.onNodeWithText(legacy, substring = true, ignoreCase = true).assertDoesNotExist()
        }
    }
    @Test fun guestAccountStateRendersFallbackAndPrompt() {
        val manager = mockk<AuthManager>()
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(manager)
        compose.setContent { MaterialTheme { Navigator(Root) { SettingsMainScreen.Content(false) } } }
        compose.onNodeWithText("Guest").assertIsDisplayed()
        compose.onNodeWithText("Sign in or create an account").assertIsDisplayed()
    }
}
