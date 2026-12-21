package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import com.google.firebase.firestore.FirebaseFirestoreException
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackSyncResponse
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.TasteSnapshot
import eu.kanade.tachiyomi.data.feedback.FeedbackSession
import eu.kanade.tachiyomi.data.feedback.FeedbackSyncEngine
import eu.kanade.tachiyomi.data.feedback.FeedbackTransport
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import tachiyomi.core.common.preference.InMemoryPreferenceStore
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
    fun firebaseAuthenticatedStateResolvesToIsolatedFirebaseUidForFeedback() {
        val userA = AuthUser("fb_uid_123", "fb_user_a", "a@test.com")
        val userB = AuthUser("fb_uid_456", "fb_user_b", "b@test.com")
        val stateA: AuthState = AuthState.FirebaseAuthenticated(userA)
        val stateB: AuthState = AuthState.FirebaseAuthenticated(userB)

        val mappedA = FeedbackSyncEngine.account(stateA)
        val mappedB = FeedbackSyncEngine.account(stateB)

        assertEquals("fb_uid_123", mappedA)
        assertEquals("fb_uid_456", mappedB)
        assertEquals(false, mappedA == "guest")
        assertEquals(false, mappedA == mappedB)
    }

    @Test
    fun legacyAuthenticatedStateResolvesToSupabaseUuidForFeedback() {
        val user = AuthUser("550e8400-e29b-41d4-a716-446655440000", "supabase_user", "test@test.com")
        val tokens = AuthTokens("token")
        val state: AuthState = AuthState.Authenticated(user, tokens)

        val mappedId = FeedbackSyncEngine.account(state)

        assertEquals("550e8400-e29b-41d4-a716-446655440000", mappedId)
    }

    @Test
    fun firestoreExceptionSurfacesInFeedbackStateLastError() = runBlocking {
        val uid = "fb_uid_err"
        val repo = FeedbackRepository(InMemoryPreferenceStore(), now = { 10L })
        repo.selectAccount(uid)
        repo.toggle(FeedbackTarget("anilist:202", anilistId = 202), Reaction.LIKE)
        val failing = object : FeedbackTransport {
            override suspend fun exchange(
                token: String,
                deviceId: String,
                records: List<FeedbackRecord>,
                snapshot: TasteSnapshot?,
            ): FeedbackSyncResponse {
                throw FirebaseFirestoreException(
                    "Missing or insufficient permissions.",
                    FirebaseFirestoreException.Code.PERMISSION_DENIED,
                )
            }
        }
        val engine = FeedbackSyncEngine(
            repository = repo,
            transport = failing,
            firebaseTransport = failing,
            session = { FeedbackSession(uid, "id-token", provider = "firebase") },
        )
        assertFalse(engine.sync())
        assertTrue(repo.state.value.syncError)
        assertTrue(repo.state.value.lastError!!.contains("PERMISSION_DENIED"))
        assertTrue(repo.state.value.lastError!!.contains("Missing or insufficient permissions."))
    }
}
