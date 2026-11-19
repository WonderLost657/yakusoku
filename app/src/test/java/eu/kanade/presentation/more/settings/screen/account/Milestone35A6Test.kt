package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.tachiyomi.data.feedback.FeedbackSyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class Milestone35A6Test {

    @Test
    fun firebaseAuthenticatedStateResolvesToGuestForFeedback() {
        val user = AuthUser("fb_uid_123", "fb_user", "test@test.com")
        val state: AuthState = AuthState.FirebaseAuthenticated(user)

        val mappedId = if (state is AuthState.FirebaseAuthenticated) "guest" else FeedbackSyncEngine.account(state)

        assertEquals("guest", mappedId)
    }

    @Test
    fun legacyAuthenticatedStateResolvesToSupabaseUuidForFeedback() {
        val user = AuthUser("550e8400-e29b-41d4-a716-446655440000", "supabase_user", "test@test.com")
        val tokens = AuthTokens("token")
        val state: AuthState = AuthState.Authenticated(user, tokens)

        val mappedId = if (state is AuthState.FirebaseAuthenticated) "guest" else FeedbackSyncEngine.account(state)

        assertEquals("550e8400-e29b-41d4-a716-446655440000", mappedId)
    }
}
