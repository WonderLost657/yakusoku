package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import eu.kanade.domain.auth.model.*
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.presentation.more.settings.screen.SettingsMenu
import eu.kanade.presentation.theme.LocalCinematicReducedMotion
import io.mockk.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.io.ByteArrayOutputStream
import java.io.IOException

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class PremiumAccountUiTest {
    @get:Rule val compose = createComposeRule()
    private val user = AuthUser("account", "alice", "alice@example.com", displayName = "Alice")
    private fun editor(manager: AuthManager, logout: () -> Unit = {}) {
        compose.setContent { MaterialTheme { AccountEditor(user, manager, PaddingValues(), null, logout = logout) } }
    }
    private fun editName(value: String) {
        compose.onNodeWithText("Edit profile", useUnmergedTree = false).performClick()
        compose.onNode(hasSetTextAction() and hasText("Display name")).performTextReplacement(value)
        compose.onNodeWithText("Save").performClick()
    }
    @Test fun profileSaveSuccessUsesExistingManagerAndAnnouncesResult() {
        val manager = mockk<AuthManager>()
        coEvery { manager.updateProfile(user.id, "alice", "Alicia") } returns Result.success(user.copy(displayName = "Alicia"))
        editor(manager); editName("Alicia")
        compose.onNodeWithText("Profile saved.").assertIsDisplayed()
        coVerify(exactly = 1) { manager.updateProfile(user.id, "alice", "Alicia") }
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
    }
    @Test fun profileSaveFailureKeepsDraftAndAllowsRetry() {
        val manager = mockk<AuthManager>()
        coEvery { manager.updateProfile(any(), any(), any()) } returns Result.failure(IOException("offline"))
        editor(manager); editName("Alicia")
        compose.onNode(hasSetTextAction() and hasText("Display name")).assertTextContains("Alicia")
        compose.onAllNodesWithText("Account service unavailable. Please try again.").assertCountEquals(2)
        coVerify(exactly = 1) { manager.updateProfile(user.id, "alice", "Alicia") }
    }
    @Test fun displayNameValidationBlocksOverlongValue() {
        val manager = mockk<AuthManager>()
        editor(manager); editName("a".repeat(61))
        compose.onNodeWithText("Display name must be at most 60 characters.").assertIsDisplayed()
        coVerify(exactly = 0) { manager.updateProfile(any(), any(), any()) }
    }
    @Test fun unsavedNameRequiresExplicitDiscardAndKeepEditingRetainsDraft() {
        var closed = false
        compose.setContent { MaterialTheme { ProfileEditDialog(user, false, null, { closed = true }, { _, _ -> }) } }
        compose.onNode(hasSetTextAction() and hasText("Display name")).performTextReplacement("Draft")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Discard changes?").assertIsDisplayed()
        assertFalse(closed)
        compose.onNodeWithText("Keep editing").performClick()
        compose.onNode(hasSetTextAction() and hasText("Display name")).assertTextContains("Draft")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Discard", substring = false).performClick()
        assertTrue(closed)
    }
    @Test fun avatarEditHasOneAccessibleLargeTouchTarget() {
        var edits = 0
        compose.setContent { MaterialTheme { ProfileHeading(user, null, onEditAvatar = { edits++ }) } }
        compose.onNodeWithContentDescription("Edit profile picture").assertWidthIsAtLeast(androidx.compose.ui.unit.Dp(48f))
            .assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f)).performClick()
        assertEquals(1, edits)
    }
    @Test fun signOutRequiresConfirmationAndInvokesExistingAction() {
        var signedOut = 0
        editor(mockk(), logout = { signedOut++ })
        compose.onNodeWithText("Sign out").performScrollTo().performClick()
        assertEquals(0, signedOut)
        compose.onNodeWithText("Sign out?").assertIsDisplayed()
        compose.onAllNodesWithText("Sign out").onLast().performClick()
        assertEquals(1, signedOut)
    }
    private fun avatarBytes(): ByteArray = ByteArrayOutputStream().use {
        Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        it.toByteArray()
    }
    @Test fun uploadedAvatarLoadsOnceAndDoesNotRefetchWhenNameChanges() {
        val manager = mockk<AuthManager>()
        coEvery { manager.loadAvatar(user.id) } returns Result.success(avatarBytes())
        var active by mutableStateOf(user.copy(avatarUrl = "owned/path"))
        compose.setContent { MaterialTheme {
            SettingsMenu(AuthState.Authenticated(active, AuthTokens("test")), {}, {}, {}, {}, manager = manager)
        } }
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Profile picture", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { active = active.copy(displayName = "Alicia") }
        compose.onNodeWithText("Alicia").assertIsDisplayed()
        coVerify(exactly = 1) { manager.loadAvatar(user.id) }
    }
    @Test fun avatarFromAnotherAccountNeverRemainsAfterIdentityChange() {
        val manager = mockk<AuthManager>()
        coEvery { manager.loadAvatar(user.id) } returns Result.success(avatarBytes())
        coEvery { manager.loadAvatar("other") } returns Result.failure(IOException())
        var active by mutableStateOf(user.copy(avatarUrl = "owned/path"))
        compose.setContent { MaterialTheme { SettingsMenu(AuthState.Authenticated(active, AuthTokens("test")), {}, {}, {}, {}, manager = manager) } }
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Profile picture", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { active = user.copy(id = "other", displayName = "Bob", avatarUrl = "other/path") }
        compose.onNodeWithContentDescription("Profile picture", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Profile picture placeholder", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Alice").assertDoesNotExist()
    }
    @Test fun reducedMotionKeepsProfileActionsAndSectionSemanticsLive() {
        var opens = 0
        compose.setContent { MaterialTheme { CompositionLocalProvider(LocalCinematicReducedMotion provides true) {
            SettingsMenu(AuthState.Authenticated(user, AuthTokens("test")), { opens++ }, {}, {}, {})
        } } }
        compose.onNodeWithContentDescription("Edit profile").performClick()
        assertEquals(1, opens)
        listOf("Appearance", "Security and privacy", "About").forEach {
            compose.onNodeWithContentDescription(it, ignoreCase = true).assertHasClickAction().assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f))
        }
    }
}
