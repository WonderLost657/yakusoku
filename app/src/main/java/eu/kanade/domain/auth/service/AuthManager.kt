package eu.kanade.domain.auth.service

import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import eu.kanade.tachiyomi.data.auth.AuthClient
import eu.kanade.tachiyomi.data.auth.AuthException
import eu.kanade.tachiyomi.data.auth.storage.TokenStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.google.firebase.auth.FirebaseAuth
import logcat.LogPriority
import logcat.logcat

class AuthManager(
    private val authClient: AuthClient,
    private val tokenStorage: TokenStorage,
    private val authPreferences: AuthPreferences,
    private val syncPreferences: eu.kanade.domain.sync.SyncPreferences? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val beforeStateChange: (AuthState) -> Unit = {},
) {
    private val mutex = Mutex()
    @Volatile private var sessionGeneration = 0L
    @Volatile private var loggingOut = false
    @Volatile private var firebaseAuthOpInFlight = false
    @Volatile private var sawLiveFirebaseUser = false
    private val _state = MutableStateFlow<AuthState>(AuthState.Guest)
    val state: StateFlow<AuthState> = _state.asStateFlow()
    private var currentState: AuthState
        get() = _state.value
        set(value) {
            beforeStateChange(value)
            _state.value = value
        }

    init {
        restoreSession()
        FirebaseAuthService.addAuthStateListener(com.google.firebase.auth.FirebaseAuth.AuthStateListener { firebaseAuth ->
            if (firebaseAuthOpInFlight || loggingOut) return@AuthStateListener
            val firebaseUser = firebaseAuth.currentUser
            if (firebaseUser != null) {
                sawLiveFirebaseUser = true
                val user = firebaseUser.toAuthUser()
                authPreferences.saveUser(user)
                authPreferences.isGuestMode().set(false)
                currentState = AuthState.FirebaseAuthenticated(user)
                logcat(LogPriority.INFO) { "YK_AUTH: AuthStateListener received authenticated state" }
            } else {
                if (!loggingOut && sawLiveFirebaseUser && _state.value is AuthState.FirebaseAuthenticated) {
                    sawLiveFirebaseUser = false
                    tokenStorage.clearTokens()
                    authPreferences.clearUser()
                    currentState = AuthState.Guest
                }
            }
        })
    }

    fun isGuest(): Boolean = _state.value is AuthState.Guest

    fun restoreSession(): AuthState {
        return try {
            val firebaseUser = FirebaseAuthService.getCurrentFirebaseUser()
            if (firebaseUser != null) {
                sawLiveFirebaseUser = true
                val user = firebaseUser.toAuthUser()
                authPreferences.saveUser(user)
                val state = AuthState.FirebaseAuthenticated(user)
                currentState = state
                logcat(LogPriority.INFO) { "YK_AUTH: Session restored from active FirebaseUser" }
                return state
            }

            val user = authPreferences.currentUser()
            val tokens = tokenStorage.getTokens()

            if (user != null) {
                if (tokens == null || tokens.accessToken.startsWith("firebase_")) {
                    val state = AuthState.FirebaseAuthenticated(user)
                    currentState = state
                    logcat(LogPriority.INFO) { "YK_AUTH: Session restored from preferences for Firebase user" }
                    return state
                }

                if (tokens.isExpired()) {
                    if (!tokens.refreshToken.isNullOrBlank()) {
                        currentState = AuthState.RestoringSession
                        scope.launch {
                            refreshToken()
                        }
                    } else {
                        tokenStorage.clearTokens()
                        authPreferences.clearUser()
                        currentState = AuthState.Guest
                    }
                } else {
                    currentState = AuthState.Authenticated(user, tokens)
                    scope.launch {
                        runCatching { getCurrentUser() }
                    }
                }
                return _state.value
            }

            currentState = AuthState.Guest
            AuthState.Guest
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Error restoring session: ${e.javaClass.simpleName}" }
            currentState = AuthState.Guest
            AuthState.Guest
        }
    }

    suspend fun signInWithGoogle(context: android.content.Context): Result<AuthUser> = mutex.withLock {
        val generation = ++sessionGeneration
        val previous = _state.value
        firebaseAuthOpInFlight = true
        try {
            val result = FirebaseAuthService.signInWithGoogle(context)
            result.onSuccess { user ->
                check(generation == sessionGeneration)
                sawLiveFirebaseUser = true
                authPreferences.saveUser(user)
                authPreferences.isGuestMode().set(false)
                currentState = AuthState.FirebaseAuthenticated(user)
            }.onFailure { e ->
                if (generation == sessionGeneration) {
                    if (e is AuthException && e.errorType == AuthErrorType.CANCELLED) {
                        currentState = previous
                    } else {
                        val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.UNKNOWN
                        val msg = e.message ?: "Google sign-in failed."
                        currentState = AuthState.Error(msg, errorType, previousState = previous)
                    }
                }
            }
            result
        } finally {
            firebaseAuthOpInFlight = false
        }
    }

    suspend fun signInWithFirebaseEmail(email: String, password: String): Result<AuthUser> = mutex.withLock {
        if (email.isBlank() || password.isEmpty()) {
            val error = AuthState.Error("Email and password cannot be empty.", AuthErrorType.VALIDATION_ERROR, _state.value)
            currentState = error
            return Result.failure(AuthException(error.errorType, error.message))
        }
        val generation = ++sessionGeneration
        val previous = _state.value
        currentState = AuthState.Loading
        firebaseAuthOpInFlight = true
        try {
            val result = FirebaseAuthService.signInWithEmail(email, password)
            result.onSuccess { user ->
                check(generation == sessionGeneration)
                sawLiveFirebaseUser = true
                authPreferences.saveUser(user)
                authPreferences.isGuestMode().set(false)
                currentState = AuthState.FirebaseAuthenticated(user)
            }.onFailure { e ->
                if (generation == sessionGeneration) {
                    val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.INVALID_CREDENTIALS
                    val msg = e.message ?: "Sign-in failed."
                    currentState = AuthState.Error(msg, errorType, previousState = previous)
                }
            }
            result
        } finally {
            firebaseAuthOpInFlight = false
        }
    }

    suspend fun registerWithFirebaseEmail(email: String, password: String, displayName: String?): Result<AuthUser> = mutex.withLock {
        if (email.isBlank() || password.isEmpty()) {
            val error = AuthState.Error("Email and password cannot be empty.", AuthErrorType.VALIDATION_ERROR, _state.value)
            currentState = error
            return Result.failure(AuthException(error.errorType, error.message))
        }
        val generation = ++sessionGeneration
        val previous = _state.value
        currentState = AuthState.Loading
        firebaseAuthOpInFlight = true
        try {
            val result = FirebaseAuthService.registerWithEmail(email, password, displayName)
            result.onSuccess { user ->
                check(generation == sessionGeneration)
                sawLiveFirebaseUser = true
                authPreferences.saveUser(user)
                authPreferences.isGuestMode().set(false)
                currentState = AuthState.FirebaseAuthenticated(user)
            }.onFailure { e ->
                if (generation == sessionGeneration) {
                    val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.USER_ALREADY_EXISTS
                    val msg = e.message ?: "Registration failed."
                    currentState = AuthState.Error(msg, errorType, previousState = previous)
                }
            }
            result
        } finally {
            firebaseAuthOpInFlight = false
        }
    }

    suspend fun sendFirebasePasswordReset(email: String): Result<Unit> {
        if (email.isBlank()) {
            return Result.failure(IllegalArgumentException("Email cannot be empty."))
        }
        return FirebaseAuthService.sendPasswordReset(email)
    }

    suspend fun login(credentials: LoginCredentials): Result<AuthUser> = mutex.withLock {
        if (credentials.emailOrUsername.isBlank() || credentials.password.isEmpty()) {
            val error = AuthState.Error(
                message = "Username/email and password cannot be empty.",
                errorType = AuthErrorType.VALIDATION_ERROR,
                previousState = _state.value,
            )
            currentState = error
            return Result.failure(AuthException(error.errorType, error.message))
        }

        val generation = ++sessionGeneration
        val previous = _state.value
        currentState = AuthState.Loading

        return try {
            val response = authClient.login(credentials).getOrThrow()
            check(generation == sessionGeneration) { "Account request changed." }
            tokenStorage.saveTokens(response.tokens)
            authPreferences.saveUser(response.user)
            authPreferences.isGuestMode().set(false)
            currentState = AuthState.Authenticated(response.user, response.tokens)
            Result.success(response.user)
        } catch (e: Throwable) {
            val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.UNKNOWN
            val message = e.message ?: "Authentication failed."
            if (generation == sessionGeneration) currentState = AuthState.Error(message = message, errorType = errorType, previousState = previous)
            Result.failure(e)
        }
    }

    suspend fun register(credentials: RegisterCredentials): Result<AuthUser> = mutex.withLock {
        if (credentials.username.isBlank() || credentials.email.isBlank() || credentials.password.isEmpty()) {
            val error = AuthState.Error(
                message = "All registration fields are required.",
                errorType = AuthErrorType.VALIDATION_ERROR,
                previousState = _state.value,
            )
            currentState = error
            return Result.failure(AuthException(error.errorType, error.message))
        }

        val generation = ++sessionGeneration
        val previous = _state.value
        currentState = AuthState.Loading

        return try {
            val response = authClient.register(credentials).getOrThrow()
            check(generation == sessionGeneration) { "Account request changed." }
            if (response.tokens.accessToken.isNotBlank()) {
                tokenStorage.saveTokens(response.tokens)
                authPreferences.saveUser(response.user)
                authPreferences.isGuestMode().set(false)
                currentState = AuthState.Authenticated(response.user, response.tokens)
            } else {
                currentState = AuthState.EmailVerificationPending(credentials.email)
            }
            Result.success(response.user)
        } catch (e: Throwable) {
            val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.UNKNOWN
            val message = e.message ?: "Registration failed."
            if (generation == sessionGeneration) currentState = AuthState.Error(message = message, errorType = errorType, previousState = previous)
            Result.failure(e)
        }
    }

    suspend fun recoverPassword(email: String): Result<Unit> {
        return authClient.recoverPassword(email)
    }

    suspend fun refreshToken(): Result<AuthTokens> = mutex.withLock {
        refreshTokenInternal()
    }

    private suspend fun refreshTokenInternal(force: Boolean = false): Result<AuthTokens> {
        val generation = sessionGeneration
        val currentTokens = tokenStorage.getTokens()
            ?: return Result.failure(IllegalStateException("No existing session tokens to refresh."))

        // Concurrency guard: if another task rotated tokens while waiting for lock
        if (!force && !currentTokens.isExpired()) {
            val user = authPreferences.currentUser()
            if (user != null) {
                currentState = AuthState.Authenticated(user, currentTokens)
            }
            return Result.success(currentTokens)
        }

        val refreshToken = currentTokens.refreshToken
            ?: run {
                tokenStorage.clearTokens()
                authPreferences.clearUser()
                currentState = AuthState.Guest
                return Result.failure(IllegalStateException("No refresh token available."))
            }

        return try {
            val response = authClient.refresh(refreshToken).getOrThrow()
            check(generation == sessionGeneration) { "Account request changed." }
            val currentUser = authPreferences.currentUser() ?: response.user
            check(response.user.id == currentUser.id) { "Refresh account identity mismatch." }
            tokenStorage.saveTokens(response.tokens)
            currentState = AuthState.Authenticated(currentUser, response.tokens)
            Result.success(response.tokens)
        } catch (e: Throwable) {
            val authEx = e as? AuthException
            when (authEx?.errorType) {
                AuthErrorType.CONCURRENT_REFRESH -> {
                    // Another request rotated the token within the grace period
                    val updatedTokens = tokenStorage.getTokens()
                    val user = authPreferences.currentUser()
                    if (updatedTokens != null && !updatedTokens.isExpired() && user != null) {
                        currentState = AuthState.Authenticated(user, updatedTokens)
                        Result.success(updatedTokens)
                    } else {
                        if (user != null) {
                            currentState = AuthState.BackendUnavailable(user, "Session refresh in progress or conflict")
                        }
                        Result.failure(e)
                    }
                }
                AuthErrorType.INVALID_CREDENTIALS, AuthErrorType.SESSION_EXPIRED -> {
                    tokenStorage.clearTokens()
                    authPreferences.clearUser()
                    currentState = AuthState.Guest
                    Result.failure(e)
                }
                AuthErrorType.NETWORK_ERROR -> {
                    val user = authPreferences.currentUser()
                    if (user != null) {
                        currentState = AuthState.BackendUnavailable(user, e.message ?: "Authentication service unreachable")
                    }
                    Result.failure(e)
                }
                else -> {
                    Result.failure(e)
                }
            }
        }
    }

    suspend fun getCurrentUser(): Result<AuthUser> = mutex.withLock {
        val firebaseUser = FirebaseAuthService.getCurrentFirebaseUser()
        if (firebaseUser != null) {
            val user = firebaseUser.toAuthUser()
            authPreferences.saveUser(user)
            currentState = AuthState.FirebaseAuthenticated(user)
            return Result.success(user)
        }

        val generation = sessionGeneration
        val currentTokens = tokenStorage.getTokens()
            ?: return Result.failure(IllegalStateException("Not authenticated"))

        val activeTokens = if (currentTokens.isExpired()) {
            val refreshResult = refreshTokenInternal()
            refreshResult.getOrNull() ?: return Result.failure(
                refreshResult.exceptionOrNull() ?: IllegalStateException("Failed to refresh token"),
            )
        } else {
            currentTokens
        }

        return try {
            val user = authClient.loadProfile(activeTokens.accessToken).getOrThrow()
            check(generation == sessionGeneration) { "Account request changed." }
            authPreferences.saveUser(user)
            currentState = AuthState.Authenticated(user, activeTokens)
            Result.success(user)
        } catch (e: Throwable) {
            val authEx = e as? AuthException
            if (authEx?.errorType == AuthErrorType.SESSION_EXPIRED || authEx?.errorType == AuthErrorType.INVALID_CREDENTIALS) {
                // Token rejected by server; force token rotation regardless of client-side expiry timestamp
                val refreshResult = refreshTokenInternal(force = true)
                val refreshedTokens = refreshResult.getOrNull()
                if (refreshedTokens != null) {
                    try {
                        val user = authClient.loadProfile(refreshedTokens.accessToken).getOrThrow()
                        check(generation == sessionGeneration) { "Account request changed." }
                        authPreferences.saveUser(user)
                        currentState = AuthState.Authenticated(user, refreshedTokens)
                        return Result.success(user)
                    } catch (retryEx: Throwable) {
                        return Result.failure(retryEx)
                    }
                } else {
                    return Result.failure(e)
                }
            }
            Result.failure(e)
        }
    }

    fun selectGuestMode() {
        ++sessionGeneration
        authPreferences.isGuestMode().set(true)
        currentState = AuthState.Guest
    }

    suspend fun logout(): Result<Unit> {
        ++sessionGeneration
        val token = tokenStorage.getTokens()?.accessToken
        loggingOut = true
        sawLiveFirebaseUser = false
        currentState = AuthState.Loading
        try {
            tokenStorage.clearTokens()
            authPreferences.clearUser()
            FirebaseAuthService.signOut()
            authPreferences.isGuestMode().set(false)
            return mutex.withLock {
                if (token != null) runCatching { authClient.logout(token) }
                Result.success(Unit)
            }
        } finally {
            loggingOut = false
            currentState = AuthState.Guest
        }
    }

    private suspend fun <T> withAccount(id: String, commit: (T, AuthState.Authenticated) -> Unit = { _, _ -> }, block: suspend (AuthState.Authenticated) -> T): Result<T> = mutex.withLock {
        eu.kanade.tachiyomi.data.auth.accountResult {
            val before = _state.value as? AuthState.Authenticated ?: error("Sign in to edit your account.")
            require(before.user.id == id) { "Account changed. Reopen the editor." }
            val generation = sessionGeneration
            if (before.tokens.isExpired()) refreshTokenInternal().getOrThrow()
            val active = _state.value as? AuthState.Authenticated ?: error("Sign in again.")
            val result = block(active)
            check(generation == sessionGeneration && (_state.value as? AuthState.Authenticated)?.user?.id == id) { "Account request changed." }
            commit(result, active)
            result
        }
    }
    private fun publishAccount(user: AuthUser, tokens: AuthTokens) {
        authPreferences.saveUser(user)
        currentState = AuthState.Authenticated(user, tokens)
    }
    private fun commitProfile(user: AuthUser, active: AuthState.Authenticated) {
        require(user.id == active.user.id) { "Profile identity mismatch." }
        publishAccount(user, active.tokens)
    }
    suspend fun updateProfile(id: String, username: String, displayName: String): Result<AuthUser> {
        if (_state.value is AuthState.FirebaseAuthenticated) {
            return mutex.withLock {
                eu.kanade.tachiyomi.data.auth.accountResult {
                    val before = _state.value as? AuthState.FirebaseAuthenticated ?: error("Sign in to edit your account.")
                    require(before.user.id == id) { "Account changed. Reopen the editor." }
                    val generation = sessionGeneration
                    val trimmedName = displayName.trim()
                    eu.kanade.tachiyomi.data.auth.ProfileValidation.displayName(trimmedName)
                    val updated = FirebaseAuthService.updateDisplayName(trimmedName).getOrThrow()
                    check(generation == sessionGeneration && (_state.value as? AuthState.FirebaseAuthenticated)?.user?.id == id) {
                        "Account request changed."
                    }
                    require(updated.id == id) { "Profile identity mismatch." }
                    authPreferences.saveUser(updated)
                    currentState = AuthState.FirebaseAuthenticated(updated)
                    updated
                }
            }
        }
        return withAccount(id, ::commitProfile) { active ->
            eu.kanade.tachiyomi.data.auth.ProfileValidation.names(username.trim(), displayName.trim())
            authClient.updateProfile(active.tokens.accessToken, active.user, username.trim(), displayName.trim()).getOrThrow()
        }
    }
    suspend fun saveAvatar(id: String, jpeg: ByteArray?): Result<AuthUser> =
        withAccount(id, ::commitProfile) { active -> authClient.saveAvatar(active.tokens.accessToken, active.user, jpeg).getOrThrow() }
    suspend fun loadAvatar(id: String): Result<ByteArray> =
        withAccount(id) { authClient.loadAvatar(it.tokens.accessToken, it.user).getOrThrow() }
    suspend fun changeEmail(id: String, email: String): Result<AuthUser> =
        withAccount(id, ::commitProfile) { active ->
            val returned = authClient.changeEmail(active.tokens.accessToken, email.trim()).getOrThrow()
            require(returned.id == id) { "Account identity mismatch." }
            active.user.copy(email = returned.email)
        }
    suspend fun changePassword(id: String, current: String, password: String): Result<Unit> {
        if (_state.value is AuthState.FirebaseAuthenticated) {
            return mutex.withLock {
                eu.kanade.tachiyomi.data.auth.accountResult {
                    val before = _state.value as? AuthState.FirebaseAuthenticated ?: error("Sign in to edit your account.")
                    require(before.user.id == id) { "Account changed. Reopen the editor." }
                    require(before.user.passwordAuth) { "Manage your password with your sign-in provider." }
                    require(current.isNotEmpty()) { "Enter your current password." }
                    eu.kanade.tachiyomi.data.auth.ProfileValidation.password(password)
                    FirebaseAuthService.changePassword(before.user.email, current, password).getOrThrow()
                }
            }
        }
        return withAccount(id, commit = { response: eu.kanade.tachiyomi.data.auth.AuthResponse, active ->
            require(response.user.id == id)
            tokenStorage.saveTokens(response.tokens)
            publishAccount(active.user, response.tokens)
        }) { active ->
            require(active.user.passwordAuth) { "Manage your password with your sign-in provider." }
            eu.kanade.tachiyomi.data.auth.ProfileValidation.password(password)
            authClient.changePassword(active.tokens.accessToken, active.user.email, current, password).getOrThrow()
        }.map { Unit }
    }

    fun dismissError() {
        val current = _state.value
        if (current is AuthState.Error) {
            currentState = current.previousState
        }
    }
}
