package eu.kanade.tachiyomi.data.auth

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.auth.service.FirebaseAuthService
import eu.kanade.tachiyomi.data.auth.storage.InMemoryTokenStorage
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore

class AuthManagerTest {

    private lateinit var preferenceStore: InMemoryPreferenceStore
    private lateinit var authPreferences: AuthPreferences
    private lateinit var tokenStorage: InMemoryTokenStorage
    private lateinit var fakeAuthClient: FakeAuthClient
    private lateinit var authManager: AuthManager

    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)

    @BeforeEach
    fun setup() {
        preferenceStore = InMemoryPreferenceStore()
        authPreferences = AuthPreferences(preferenceStore)
        tokenStorage = InMemoryTokenStorage()
        fakeAuthClient = FakeAuthClient()
        authManager = AuthManager(
            authClient = fakeAuthClient,
            tokenStorage = tokenStorage,
            authPreferences = authPreferences,
            scope = testScope,
        )
    }

    @Test
    fun `initial state is Guest when no stored session exists`() {
        assertTrue(authManager.isGuest())
        assertEquals(AuthState.Guest, authManager.state.value)
    }

    @Test
    fun `login success updates state to Authenticated and persists tokens and user`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val tokens = AuthTokens(accessToken = "access_token_123", refreshToken = "refresh_token_456", expiresAt = System.currentTimeMillis() + 3600000)
        fakeAuthClient.loginResult = Result.success(AuthResponse(user, tokens))

        val result = authManager.login(LoginCredentials("kirito@sao.jp", "beater123"))

        assertTrue(result.isSuccess)
        assertEquals(user, result.getOrNull())
        assertFalse(authManager.isGuest())

        val state = authManager.state.value as AuthState.Authenticated
        assertEquals(user, state.user)
        assertEquals(tokens, state.tokens)

        // Verify storage persistence
        assertEquals(tokens, tokenStorage.getTokens())
        assertEquals(user, authPreferences.currentUser())
    }

    @Test
    fun `login failure with invalid credentials transitions to Error and preserves Guest status`() = runTest(testDispatcher) {
        fakeAuthClient.loginResult = Result.failure(AuthException(AuthErrorType.INVALID_CREDENTIALS, "Invalid credentials"))

        val result = authManager.login(LoginCredentials("kirito@sao.jp", "wrongpass"))

        assertTrue(result.isFailure)
        val state = authManager.state.value as AuthState.Error
        assertEquals(AuthErrorType.INVALID_CREDENTIALS, state.errorType)
        assertNull(tokenStorage.getTokens())
        assertNull(authPreferences.currentUser())
    }

    @Test
    fun `login failure with network error transitions to Error with NETWORK_ERROR type`() = runTest(testDispatcher) {
        fakeAuthClient.loginResult = Result.failure(AuthException(AuthErrorType.NETWORK_ERROR, "No route to host"))

        val result = authManager.login(LoginCredentials("kirito@sao.jp", "password123"))

        assertTrue(result.isFailure)
        val state = authManager.state.value as AuthState.Error
        assertEquals(AuthErrorType.NETWORK_ERROR, state.errorType)
    }

    @Test
    fun `login with blank credentials fails validation without calling client`() = runTest(testDispatcher) {
        val result = authManager.login(LoginCredentials("", ""))

        assertTrue(result.isFailure)
        val state = authManager.state.value as AuthState.Error
        assertEquals(AuthErrorType.VALIDATION_ERROR, state.errorType)
        assertEquals(0, fakeAuthClient.loginCallCount)
    }

    @Test
    fun `register success transitions to Authenticated and persists user`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_2", username = "asuna", email = "asuna@sao.jp")
        val tokens = AuthTokens(accessToken = "asuna_access", refreshToken = "asuna_refresh", expiresAt = System.currentTimeMillis() + 3600000)
        fakeAuthClient.registerResult = Result.success(AuthResponse(user, tokens))

        val result = authManager.register(RegisterCredentials("asuna", "asuna@sao.jp", "flash123"))

        assertTrue(result.isSuccess)
        val state = authManager.state.value as AuthState.Authenticated
        assertEquals(user, state.user)
        assertEquals(tokens, state.tokens)
        assertEquals(tokens, tokenStorage.getTokens())
    }

    @Test
    fun `register failure with existing user transitions to Error with USER_ALREADY_EXISTS`() = runTest(testDispatcher) {
        fakeAuthClient.registerResult = Result.failure(AuthException(AuthErrorType.USER_ALREADY_EXISTS, "Account already exists"))

        val result = authManager.register(RegisterCredentials("asuna", "asuna@sao.jp", "flash123"))

        assertTrue(result.isFailure)
        val state = authManager.state.value as AuthState.Error
        assertEquals(AuthErrorType.USER_ALREADY_EXISTS, state.errorType)
    }

    @Test
    fun `session restoration restores Authenticated state when unexpired tokens exist`() {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val tokens = AuthTokens(accessToken = "valid_token", refreshToken = "refresh_token", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(tokens)

        val restoredState = authManager.restoreSession()

        assertTrue(restoredState is AuthState.Authenticated)
        assertEquals(user, (restoredState as AuthState.Authenticated).user)
        assertEquals(tokens, restoredState.tokens)
        assertFalse(authManager.isGuest())
    }

    @Test
    fun `session restoration clears tokens and reverts to Guest when expired and no refresh token exists`() {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val expiredTokens = AuthTokens(accessToken = "old_token", refreshToken = null, expiresAt = System.currentTimeMillis() - 10000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(expiredTokens)

        val restoredState = authManager.restoreSession()

        assertEquals(AuthState.Guest, restoredState)
        assertTrue(authManager.isGuest())
        assertNull(tokenStorage.getTokens())
        assertNull(authPreferences.currentUser())
    }

    @Test
    fun `session restoration with expired token and failed refresh logs out to Guest`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val expiredTokens = AuthTokens(accessToken = "old_token", refreshToken = "revoked_refresh", expiresAt = System.currentTimeMillis() - 10000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(expiredTokens)
        fakeAuthClient.refreshResult = Result.failure(AuthException(AuthErrorType.INVALID_CREDENTIALS, "Refresh token expired"))

        authManager.restoreSession()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(AuthState.Guest, authManager.state.value)
        assertTrue(authManager.isGuest())
        assertNull(tokenStorage.getTokens())
    }

    @Test
    fun `logout clears tokens, user preferences, and transitions to Guest`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val tokens = AuthTokens(accessToken = "token_abc", refreshToken = "refresh_xyz", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(tokens)
        authManager.restoreSession()
        assertFalse(authManager.isGuest())

        val logoutResult = authManager.logout()

        assertTrue(logoutResult.isSuccess)
        assertEquals(AuthState.Guest, authManager.state.value)
        assertTrue(authManager.isGuest())
        assertNull(tokenStorage.getTokens())
        assertNull(authPreferences.currentUser())
        assertEquals(1, fakeAuthClient.logoutCallCount)
    }

    @Test
    fun `session restoration with expired token transitions to RestoringSession and completes refresh to Authenticated`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val expiredTokens = AuthTokens(accessToken = "old_token", refreshToken = "valid_refresh", expiresAt = System.currentTimeMillis() - 10000)
        val freshTokens = AuthTokens(accessToken = "new_token", refreshToken = "new_refresh", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(expiredTokens)
        fakeAuthClient.refreshResult = Result.success(AuthResponse(user, freshTokens))

        val immediateState = authManager.restoreSession()
        assertEquals(AuthState.RestoringSession, immediateState)

        testDispatcher.scheduler.advanceUntilIdle()

        val finalState = authManager.state.value as AuthState.Authenticated
        assertEquals(user, finalState.user)
        assertEquals(freshTokens, finalState.tokens)
    }

    @Test
    fun `session restoration with expired token and network error transitions to BackendUnavailable preserving user`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val expiredTokens = AuthTokens(accessToken = "old_token", refreshToken = "valid_refresh", expiresAt = System.currentTimeMillis() - 10000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(expiredTokens)
        fakeAuthClient.refreshResult = Result.failure(AuthException(AuthErrorType.NETWORK_ERROR, "Connection timed out"))

        authManager.restoreSession()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = authManager.state.value as AuthState.BackendUnavailable
        assertEquals(user, state.user)
        assertEquals(user, authPreferences.currentUser())
        assertFalse(authManager.isGuest())
    }

    @Test
    fun `concurrent refresh with 409 conflict recovers when newer tokens exist in storage`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val expiredTokens = AuthTokens(accessToken = "old_token", refreshToken = "refresh_1", expiresAt = System.currentTimeMillis() - 10000)
        val winnerTokens = AuthTokens(accessToken = "winner_token", refreshToken = "winner_refresh", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(expiredTokens)

        // When refresh is called, simulate another thread having saved winnerTokens
        fakeAuthClient.onRefresh = {
            tokenStorage.saveTokens(winnerTokens)
        }
        fakeAuthClient.refreshResult = Result.failure(AuthException(AuthErrorType.CONCURRENT_REFRESH, "Token recently rotated"))

        val result = authManager.refreshToken()
        assertTrue(result.isSuccess)
        assertEquals(winnerTokens, result.getOrNull())

        val state = authManager.state.value as AuthState.Authenticated
        assertEquals(winnerTokens, state.tokens)
    }

    @Test
    fun `getCurrentUser refreshes stale tokens and fetches updated profile`() = runTest(testDispatcher) {
        val oldUser = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val updatedUser = AuthUser(id = "usr_1", username = "kirito_updated", email = "kirito@sao.jp", avatarUrl = "https://img.com/avatar.png")
        val expiredTokens = AuthTokens(accessToken = "stale_token", refreshToken = "valid_refresh", expiresAt = System.currentTimeMillis() - 10000)
        val freshTokens = AuthTokens(accessToken = "fresh_token", refreshToken = "fresh_refresh", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(oldUser)
        tokenStorage.saveTokens(expiredTokens)

        fakeAuthClient.refreshResult = Result.success(AuthResponse(oldUser, freshTokens))
        fakeAuthClient.currentUserResult = Result.success(updatedUser)

        val result = authManager.getCurrentUser()
        assertTrue(result.isSuccess)
        assertEquals(updatedUser, result.getOrNull())
        assertEquals(updatedUser, authPreferences.currentUser())

        val state = authManager.state.value as AuthState.Authenticated
        assertEquals(updatedUser, state.user)
        assertEquals(freshTokens, state.tokens)
    }

    @Test
    fun `getCurrentUser when access token rejected by server rotates refresh token and succeeds`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val validLocalTokens = AuthTokens(accessToken = "revoked_access_token", refreshToken = "valid_refresh", expiresAt = System.currentTimeMillis() + 3600000)
        val rotatedTokens = AuthTokens(accessToken = "new_access_token", refreshToken = "new_refresh", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(validLocalTokens)

        var callCount = 0
        fakeAuthClient.currentUserHandler = { token ->
            callCount++
            if (token == "revoked_access_token") {
                Result.failure(AuthException(AuthErrorType.SESSION_EXPIRED, "Access token revoked"))
            } else {
                Result.success(user)
            }
        }
        fakeAuthClient.refreshResult = Result.success(AuthResponse(user, rotatedTokens))

        val result = authManager.getCurrentUser()
        assertTrue(result.isSuccess)
        assertEquals(2, callCount)
        assertEquals(rotatedTokens, tokenStorage.getTokens())
        val state = authManager.state.value as AuthState.Authenticated
        assertEquals(rotatedTokens, state.tokens)
    }

    @Test
    fun `getCurrentUser when access token rejected and refresh also fails resets to Guest`() = runTest(testDispatcher) {
        val user = AuthUser(id = "usr_1", username = "kirito", email = "kirito@sao.jp")
        val validLocalTokens = AuthTokens(accessToken = "revoked_access_token", refreshToken = "dead_refresh", expiresAt = System.currentTimeMillis() + 3600000)

        authPreferences.saveUser(user)
        tokenStorage.saveTokens(validLocalTokens)

        fakeAuthClient.currentUserResult = Result.failure(AuthException(AuthErrorType.SESSION_EXPIRED, "Session revoked"))
        fakeAuthClient.refreshResult = Result.failure(AuthException(AuthErrorType.INVALID_CREDENTIALS, "Refresh token revoked"))

        val result = authManager.getCurrentUser()
        assertTrue(result.isFailure)
        assertEquals(AuthState.Guest, authManager.state.value)
        assertTrue(authManager.isGuest())
        assertNull(tokenStorage.getTokens())
        assertNull(authPreferences.currentUser())
    }

    @Test
    fun `dismissError restores previous state`() {
        val errorState = AuthState.Error(
            message = "Some error",
            errorType = AuthErrorType.UNKNOWN,
            previousState = AuthState.Guest,
        )
        // Force state to Error
        val field = AuthManager::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (field.get(authManager) as kotlinx.coroutines.flow.MutableStateFlow<AuthState>).value = errorState

        authManager.dismissError()

        assertEquals(AuthState.Guest, authManager.state.value)
    }

    @Test
    fun `sendFirebasePasswordReset with empty email fails validation`() = runTest(testDispatcher) {
        val result = authManager.sendFirebasePasswordReset("")
        assertTrue(result.isFailure)
    }

    @Test
    fun `firebase auth logout preserves local preferences and guest mode`() = runTest(testDispatcher) {
        val user = AuthUser(id = "fb_usr_1", username = "firebase_user", email = "fb@yakusoku.app")
        authPreferences.saveUser(user)

        val logoutResult = authManager.logout()
        assertTrue(logoutResult.isSuccess)
        assertEquals(AuthState.Guest, authManager.state.value)
        assertTrue(authManager.isGuest())
    }

    @Test
    fun `restoreSession preserves cached Firebase user when FirebaseAuth currentUser is not yet hydrated`() = runTest(testDispatcher) {
        val fbUser = AuthUser(id = "fb_uid_1", username = "asuna", email = "asuna@aincrad.jp", displayName = "Asuna", passwordAuth = true)
        val listenerSlot = slot<FirebaseAuth.AuthStateListener>()
        mockkObject(FirebaseAuthService)
        try {
            every { FirebaseAuthService.getCurrentFirebaseUser() } returns null
            every { FirebaseAuthService.addAuthStateListener(capture(listenerSlot)) } returns Unit
            authPreferences.saveUser(fbUser)

            val manager = AuthManager(
                authClient = fakeAuthClient,
                tokenStorage = tokenStorage,
                authPreferences = authPreferences,
                scope = testScope,
            )

            assertEquals(AuthState.FirebaseAuthenticated(fbUser), manager.state.value)

            // Cold null emission before any live Firebase user was observed must NOT wipe the restored session
            val coldAuth = mockk<FirebaseAuth> { every { currentUser } returns null }
            listenerSlot.captured.onAuthStateChanged(coldAuth)
            assertEquals(AuthState.FirebaseAuthenticated(fbUser), manager.state.value)
            assertEquals(fbUser, authPreferences.currentUser())

            // Once a live user has been observed and then signed out externally, null clears the session
            val liveUser = mockk<FirebaseUser>(relaxed = true) {
                every { uid } returns fbUser.id
                every { email } returns fbUser.email
                every { displayName } returns fbUser.displayName
            }
            val liveAuth = mockk<FirebaseAuth> { every { currentUser } returns liveUser }
            listenerSlot.captured.onAuthStateChanged(liveAuth)
            listenerSlot.captured.onAuthStateChanged(coldAuth)
            assertEquals(AuthState.Guest, manager.state.value)
            assertNull(authPreferences.currentUser())
        } finally {
            unmockkObject(FirebaseAuthService)
        }
    }

    @Test
    fun `signInWithFirebaseEmail preserves specific AuthErrorType on failure`() = runTest(testDispatcher) {
        mockkObject(FirebaseAuthService)
        try {
            every { FirebaseAuthService.getCurrentFirebaseUser() } returns null
            every { FirebaseAuthService.addAuthStateListener(any()) } returns Unit
            coEvery { FirebaseAuthService.signInWithEmail("asuna@aincrad.jp", "wrong") } returns Result.failure(
                AuthException(AuthErrorType.INVALID_CREDENTIALS, "Incorrect email or password"),
            )
            val manager = AuthManager(
                authClient = fakeAuthClient,
                tokenStorage = tokenStorage,
                authPreferences = authPreferences,
                scope = testScope,
            )

            val result = manager.signInWithFirebaseEmail("asuna@aincrad.jp", "wrong")
            assertTrue(result.isFailure)
            val errorState = manager.state.value as AuthState.Error
            assertEquals(AuthErrorType.INVALID_CREDENTIALS, errorState.errorType)
        } finally {
            unmockkObject(FirebaseAuthService)
        }
    }

    @Test
    fun `updateProfile and changePassword succeed for FirebaseAuthenticated user`() = runTest(testDispatcher) {
        val fbUser = AuthUser(id = "fb_uid_1", username = "asuna", email = "asuna@aincrad.jp", displayName = "Asuna", passwordAuth = true)
        val updatedUser = fbUser.copy(displayName = "Asuna Yuuki")
        mockkObject(FirebaseAuthService)
        try {
            every { FirebaseAuthService.getCurrentFirebaseUser() } returns null
            every { FirebaseAuthService.addAuthStateListener(any()) } returns Unit
            coEvery { FirebaseAuthService.updateDisplayName("Asuna Yuuki") } returns Result.success(updatedUser)
            coEvery { FirebaseAuthService.changePassword(fbUser.email, "currentpass12", "newpassword12") } returns Result.success(Unit)
            authPreferences.saveUser(fbUser)

            val manager = AuthManager(
                authClient = fakeAuthClient,
                tokenStorage = tokenStorage,
                authPreferences = authPreferences,
                scope = testScope,
            )

            val profileResult = manager.updateProfile(fbUser.id, fbUser.username, "Asuna Yuuki")
            assertTrue(profileResult.isSuccess) { "updateProfile failed: ${profileResult.exceptionOrNull()}" }
            assertEquals("Asuna Yuuki", (manager.state.value as AuthState.FirebaseAuthenticated).user.displayName)
            assertEquals("Asuna Yuuki", authPreferences.currentUser()?.displayName)

            val passwordResult = manager.changePassword(fbUser.id, "currentpass12", "newpassword12")
            assertTrue(passwordResult.isSuccess) { "changePassword failed: ${passwordResult.exceptionOrNull()}" }
            coVerify(exactly = 1) { FirebaseAuthService.changePassword(fbUser.email, "currentpass12", "newpassword12") }
        } finally {
            unmockkObject(FirebaseAuthService)
        }
    }

    private class FakeAuthClient : AuthClient {
        var loginResult: Result<AuthResponse> = Result.failure(UnsupportedOperationException())
        var registerResult: Result<AuthResponse> = Result.failure(UnsupportedOperationException())
        var refreshResult: Result<AuthResponse> = Result.failure(UnsupportedOperationException())
        var logoutResult: Result<Unit> = Result.success(Unit)
        var currentUserResult: Result<AuthUser> = Result.failure(UnsupportedOperationException())
        var currentUserHandler: ((String) -> Result<AuthUser>)? = null
        var checkHealthResult: Result<Boolean> = Result.success(true)

        var loginCallCount = 0
        var logoutCallCount = 0
        var onRefresh: (() -> Unit)? = null

        override suspend fun login(credentials: LoginCredentials): Result<AuthResponse> {
            loginCallCount++
            return loginResult
        }

        override suspend fun register(credentials: RegisterCredentials): Result<AuthResponse> {
            return registerResult
        }

        override suspend fun refresh(refreshToken: String): Result<AuthResponse> {
            onRefresh?.invoke()
            return refreshResult
        }

        override suspend fun logout(accessToken: String): Result<Unit> {
            logoutCallCount++
            return logoutResult
        }

        override suspend fun getCurrentUser(accessToken: String): Result<AuthUser> {
            return currentUserHandler?.invoke(accessToken) ?: currentUserResult
        }

        override suspend fun checkHealth(): Result<Boolean> {
            return checkHealthResult
        }
    }
}
