package eu.kanade.presentation.more.settings.screen.account

import android.app.Application
import com.google.firebase.auth.FirebaseUser
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.auth.service.FirebaseAuthService
import eu.kanade.domain.auth.service.toAuthUser
import eu.kanade.tachiyomi.data.auth.storage.InMemoryTokenStorage
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import tachiyomi.core.common.preference.InMemoryPreferenceStore

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class Milestone35A2Test {

    private lateinit var preferenceStore: InMemoryPreferenceStore
    private lateinit var authPreferences: AuthPreferences
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var authManager: AuthManager

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @Before
    fun setup() {
        preferenceStore = InMemoryPreferenceStore()
        authPreferences = AuthPreferences(preferenceStore)
        tokenStorage = InMemoryTokenStorage()
        authManager = AuthManager(
            authClient = mockk(relaxed = true),
            tokenStorage = tokenStorage,
            authPreferences = authPreferences,
            scope = testScope,
        )
    }

    @Test
    fun nonUuidFirebaseUidDoesNotCrashSupabaseAccountApi() {
        val nonUuidUser = AuthUser(
            id = "8O4g7yN2x1R9aK3mL5P0qW8vT4zY",
            username = "firebase_user",
            email = "firebase@example.com",
            displayName = "Firebase User",
        )
        val apiClass = Class.forName("eu.kanade.tachiyomi.data.auth.SupabaseAccountApi")
        val userIdMethod = apiClass.getDeclaredMethod("userId", AuthUser::class.java).apply { isAccessible = true }
        val dummyApi = apiClass.constructors.first().newInstance(
            mockk<OkHttpClient>(relaxed = true),
            { "http://localhost" } as Function0<*>,
            { "anon" } as Function0<*>
        )

        val resultId = userIdMethod.invoke(dummyApi, nonUuidUser) as String
        assertEquals("8O4g7yN2x1R9aK3mL5P0qW8vT4zY", resultId)
    }

    @Test
    fun firebaseUserWithoutOptionalFieldsMapsSafelyToAuthUser() {
        val mockFirebaseUser = mockk<FirebaseUser>(relaxed = true)
        every { mockFirebaseUser.uid } returns "firebase_uid_12345"
        every { mockFirebaseUser.email } returns "test@domain.com"
        every { mockFirebaseUser.displayName } returns null
        every { mockFirebaseUser.photoUrl } returns null
        every { mockFirebaseUser.providerData } returns emptyList()

        val authUser = mockFirebaseUser.toAuthUser()
        assertNotNull(authUser)
        assertEquals("firebase_uid_12345", authUser.id)
        assertEquals("test", authUser.username)
        assertEquals("test@domain.com", authUser.email)
        assertEquals("test", authUser.displayName)
        assertFalse(authUser.passwordAuth)
    }

    @Test
    fun restoreSessionWithFirebaseUserRestoresAuthenticatedStateWithoutCallingSupabase() = runTest(testDispatcher) {
        mockkObject(FirebaseAuthService)
        val mockFirebaseUser = mockk<FirebaseUser>(relaxed = true)
        every { mockFirebaseUser.uid } returns "firebase_uid_999"
        every { mockFirebaseUser.email } returns "user999@test.org"
        every { mockFirebaseUser.displayName } returns "User 999"
        every { FirebaseAuthService.getCurrentFirebaseUser() } returns mockFirebaseUser

        val restoredState = authManager.restoreSession()

        assertTrue(restoredState is AuthState.FirebaseAuthenticated)
        val authState = restoredState as AuthState.FirebaseAuthenticated
        assertEquals("firebase_uid_999", authState.user.id)
        assertEquals("user999@test.org", authState.user.email)

        val currentUserResult = authManager.getCurrentUser()
        assertTrue(currentUserResult.isSuccess)
        assertEquals("firebase_uid_999", currentUserResult.getOrNull()?.id)
    }

    @Test
    fun restoreSessionPreservesUserInAuthPreferencesWhenTokensNull() {
        every { FirebaseAuthService.getCurrentFirebaseUser() } returns null
        val fbUser = AuthUser(id = "fb_123", username = "firebase_user", email = "fb@domain.com")
        authPreferences.saveUser(fbUser)

        val restoredState = authManager.restoreSession()

        assertTrue(restoredState is AuthState.FirebaseAuthenticated)
        assertEquals("fb_123", (restoredState as AuthState.FirebaseAuthenticated).user.id)
    }
}
