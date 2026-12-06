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
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.sync.SyncPreferences
import io.mockk.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class Milestone35A1Test {

    @get:Rule
    val compose = createComposeRule()

    private object Root : Screen {
        @Composable override fun Content() {}
    }

    @Test
    fun guestAccountPanelRendersGoogleAndEmailButtons() {
        var googleClicked = false
        var emailClicked = false

        compose.setContent {
            MaterialTheme {
                GuestAccountPanel(
                    signIn = { emailClicked = true },
                    register = {},
                    googleSignIn = { googleClicked = true },
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Sign in with Google").assertIsDisplayed()
        compose.onNodeWithText("Sign in with email").assertIsDisplayed()

        compose.onNodeWithText("Sign in with Google").performClick()
        assertTrue(googleClicked)

        compose.onNodeWithText("Sign in with email").performClick()
        assertTrue(emailClicked)
    }

    @Test
    fun signInWithEmailOpensFirebaseEmailAuthScreenDirectly() {
        val manager = mockk<AuthManager>()
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(manager)
        Injekt.addSingleton(SyncPreferences(InMemoryPreferenceStore()))

        lateinit var navigator: Navigator

        compose.setContent {
            MaterialTheme {
                Navigator(Root) { nav ->
                    navigator = nav
                    if (nav.lastItem == Root) {
                        SettingsAccountScreen.Content()
                    } else {
                        Text(nav.lastItem.javaClass.simpleName)
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Sign in with email").performClick()
        compose.waitForIdle()

        assertTrue(navigator.lastItem is FirebaseEmailAuthScreen)
        assertEquals(FirebaseEmailAuthMode.SIGN_IN, (navigator.lastItem as FirebaseEmailAuthScreen).initialMode)
    }

    @Test
    fun createAccountOpensFirebaseEmailAuthScreenSignUpMode() {
        val manager = mockk<AuthManager>()
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(manager)
        Injekt.addSingleton(SyncPreferences(InMemoryPreferenceStore()))

        lateinit var navigator: Navigator

        compose.setContent {
            MaterialTheme {
                Navigator(Root) { nav ->
                    navigator = nav
                    if (nav.lastItem == Root) {
                        SettingsAccountScreen.Content()
                    } else {
                        Text(nav.lastItem.javaClass.simpleName)
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Create account").performClick()
        compose.waitForIdle()

        assertTrue(navigator.lastItem is FirebaseEmailAuthScreen)
        assertEquals(FirebaseEmailAuthMode.SIGN_UP, (navigator.lastItem as FirebaseEmailAuthScreen).initialMode)
    }

    @Test
    fun firebaseEmailAuthScreenRendersFormAndAllowsModeSwitching() {
        val store = InMemoryPreferenceStore()
        val authPref = AuthPreferences(store)
        val manager = mockk<AuthManager>(relaxed = true)
        every { manager.state } returns MutableStateFlow(AuthState.Guest)
        Injekt.addSingleton(authPref)
        Injekt.addSingleton(manager)

        compose.setContent {
            MaterialTheme {
                Navigator(FirebaseEmailAuthScreen(initialMode = FirebaseEmailAuthMode.SIGN_IN))
            }
        }
        compose.waitForIdle()

        compose.onNodeWithText("Sign in with Email").assertIsDisplayed()
        compose.onNodeWithText("Email address").assertIsDisplayed()
        compose.onNodeWithText("Password").assertIsDisplayed()
        compose.onNodeWithText("Forgot Password?").assertIsDisplayed()

        // Switch to password reset
        compose.onNodeWithText("Forgot Password?").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Send Reset Link").assertIsDisplayed()
        compose.onNodeWithText("Back to Sign In").performClick()
        compose.waitForIdle()

        // Switch to Sign Up
        compose.onNodeWithText("Create Account").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Display Name (Optional)").assertIsDisplayed()
        compose.onNodeWithText("Confirm Password").assertIsDisplayed()
    }
}
