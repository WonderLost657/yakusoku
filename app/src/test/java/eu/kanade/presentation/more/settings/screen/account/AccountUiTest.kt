package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.more.settings.screen.SettingsMenu
import io.mockk.mockk
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class AccountUiTest {
    @get:Rule val compose = createComposeRule()
    private val user = AuthUser("account", "alice", "alice@example.com", displayName = "Alice")
    @Test fun settingsShowsProfileAndSupportedDestinations() {
        var opened = 0
        compose.setContent { MaterialTheme { SettingsMenu(AuthState.Authenticated(user, AuthTokens("t")), { opened++ }, {}, {}, {}) } }
        compose.onNodeWithText("Alice").performClick()
        assertEquals(1, opened)
        listOf("Account", "Player", "Library", "Tracking", "Data and storage", "Advanced").forEach {
            compose.onNodeWithText(it, ignoreCase = true).assertDoesNotExist()
        }
        listOf("Anime tracking", "Extensions", "Statistics", "Backup and restore", "Appearance", "Security and privacy", "About").forEach {
            compose.onNodeWithText(it).assertExists()
        }
    }
    @Test fun remainingSettingsDestinationsAreClickable() {
        var extensions = 0; var appearance = 0; var security = 0; var about = 0
        compose.setContent { MaterialTheme { SettingsMenu(AuthState.Guest, {}, { appearance++ }, { security++ }, { about++ }, {}, { extensions++ }) } }
        compose.onNodeWithText("Extensions").performScrollTo().performClick()
        compose.onNodeWithText("Appearance").performScrollTo().performClick()
        compose.onNodeWithText("Security and privacy", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithText("About").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("Extensions", 1, extensions)
            assertEquals("Appearance", 1, appearance)
            assertEquals("Security and privacy", 1, security)
            assertEquals("About", 1, about)
        }
    }
    @Test fun guestHasSignInOptionsAndNoNonfunctionalEditorsOrHealthButton() {
        var signIn = 0; var register = 0
        compose.setContent { MaterialTheme { GuestAccountPanel({ signIn++ }, { register++ }) } }
        compose.onNodeWithText("Sign in with email").performClick()
        compose.onNodeWithText("Create account").performClick()
        assertEquals(1, signIn); assertEquals(1, register)
        listOf("Change password", "Edit profile", "Test Health", "Add profile picture").forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }
    @Test fun profileHeadingShowsNameEmailAndAccessiblePlaceholder() {
        compose.setContent { MaterialTheme { ProfileHeading(user, null) } }
        compose.onNodeWithText("Alice").assertIsDisplayed()
        compose.onNodeWithText("alice@example.com").assertIsDisplayed()
        compose.onNodeWithContentDescription("Profile picture placeholder").assertExists()
    }
    @Test fun invalidUsernameDoesNotSave() {
        var saved = false
        compose.setContent { MaterialTheme { ProfileEditDialog(user, false, null, {}, { _, _ -> saved = true }) } }
        val field = compose.onNode(hasSetTextAction() and hasText("Username"))
        field.performTextClearance(); field.performTextInput("bad name")
        compose.onNodeWithText("Save").performClick()
        assertFalse(saved)
        compose.onNodeWithText("Username must be", substring = true).assertIsDisplayed()
    }
    @Test fun validEditedNamesReachExistingSaveCallback() {
        var saved: Pair<String, String>? = null
        compose.setContent { MaterialTheme { ProfileEditDialog(user, false, null, {}, { username, name -> saved = username to name }) } }
        val field = compose.onNode(hasSetTextAction() and hasText("Username"))
        field.performTextClearance(); field.performTextInput("new_name")
        compose.onNodeWithText("Save").performClick()
        assertEquals("new_name" to "Alice", saved)
    }
    @Test fun passwordFieldsAreMaskedWithVisibilityControls() {
        compose.setContent { MaterialTheme { PasswordEditDialog(false, null, {}, { _, _ -> }) } }
        compose.onAllNodesWithContentDescription("Show password").assertCountEquals(3)
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(3)
        compose.onAllNodesWithContentDescription("Show password")[0].performClick()
        compose.onNodeWithContentDescription("Hide password").assertExists()
    }
    @Test fun busyEditorPreventsRepeatedSaves() {
        compose.setContent { MaterialTheme { ProfileEditDialog(user, true, null, {}, { _, _ -> error("must not save") }) } }
        compose.onNodeWithText("Saving…").assertIsNotEnabled()
    }
    @Config(qualifiers = "w360dp-h1000dp")
    @Test fun OAuthOnlyAccountDoesNotExposePasswordEditor() {
        compose.setContent { MaterialTheme { AccountEditor(user.copy(passwordAuth = false), mockk<AuthManager>(relaxed = true), PaddingValues(), null, logout = {}) } }
        compose.onNodeWithText("Password managed by your sign-in provider.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Change password").assertDoesNotExist()
        compose.onNodeWithText("Test Health").assertDoesNotExist()
    }
    @Test fun replacingProfileIdentityDoesNotLeaveOldAccountHeading() {
        var active by mutableStateOf(user)
        compose.setContent { MaterialTheme { key(active.id) { ProfileHeading(active, null) } } }
        compose.runOnIdle { active = user.copy(id = "other", username = "bob", displayName = "Bob", email = "bob@example.com") }
        compose.onNodeWithText("Alice").assertDoesNotExist()
        compose.onNodeWithText("Bob").assertIsDisplayed()
        compose.onNodeWithText("alice@example.com").assertDoesNotExist()
    }
    @Config(qualifiers = "w360dp-h1000dp")
    @Test fun firebaseAccountEditorShowsReadOnlyEmailAndPasswordChangeWithoutAvatarOrEmailEdit() {
        val fbUser = user.copy(avatarUrl = "https://example.com/avatar.png", passwordAuth = true)
        compose.setContent {
            MaterialTheme {
                AccountEditor(fbUser, mockk<AuthManager>(relaxed = true), PaddingValues(), null, isFirebaseAccount = true, logout = {})
            }
        }
        compose.onNodeWithText("Edit profile").assertExists()
        compose.onAllNodesWithText("Display name").assertCountEquals(2)
        compose.onNodeWithText("Username").assertDoesNotExist()
        compose.onNodeWithText("Change email").assertDoesNotExist()
        compose.onNodeWithText("Remove profile picture").assertDoesNotExist()
        compose.onNodeWithText("Change password").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("alice@example.com").assertCountEquals(2)
    }
    @Test fun firebaseProfileEditDialogEditsDisplayNameOnly() {
        var saved: Pair<String, String>? = null
        compose.setContent {
            MaterialTheme {
                ProfileEditDialog(user, false, null, {}, { u, n -> saved = u to n }, isFirebaseAccount = true)
            }
        }
        compose.onNodeWithText("Username").assertDoesNotExist()
        val field = compose.onNode(hasSetTextAction() and hasText("Display name"))
        field.performTextClearance(); field.performTextInput("Alice New")
        compose.onNodeWithText("Save").performClick()
        assertEquals("alice" to "Alice New", saved)
    }
}
