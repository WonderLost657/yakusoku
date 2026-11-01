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

class AuthManager(
    private val authClient: AuthClient,
    private val tokenStorage: TokenStorage,
    private val authPreferences: AuthPreferences,
    private val syncPreferences: eu.kanade.domain.sync.SyncPreferences? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<AuthState>(AuthState.Guest)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    init {
        restoreSession()
    }

    fun isGuest(): Boolean = _state.value is AuthState.Guest

    fun restoreSession(): AuthState {
        val user = authPreferences.currentUser()
        val tokens = tokenStorage.getTokens()

        if (user != null && tokens != null) {
            if (tokens.isExpired()) {
                if (!tokens.refreshToken.isNullOrBlank()) {
                    _state.value = AuthState.RestoringSession
                    scope.launch {
                        refreshToken()
                    }
                } else {
                    tokenStorage.clearTokens()
                    authPreferences.clearUser()
                    _state.value = AuthState.Guest
                }
            } else {
                _state.value = AuthState.Authenticated(user, tokens)
                scope.launch {
                    runCatching { getCurrentUser() }
                }
            }
        } else {
            _state.value = AuthState.Guest
        }

        return _state.value
    }

    suspend fun login(credentials: LoginCredentials): Result<AuthUser> = mutex.withLock {
        if (credentials.emailOrUsername.isBlank() || credentials.password.isEmpty()) {
            val error = AuthState.Error(
                message = "Username/email and password cannot be empty.",
                errorType = AuthErrorType.VALIDATION_ERROR,
                previousState = _state.value,
            )
            _state.value = error
            return Result.failure(AuthException(error.errorType, error.message))
        }

        val previous = _state.value
        _state.value = AuthState.Loading

        return try {
            val response = authClient.login(credentials).getOrThrow()
            tokenStorage.saveTokens(response.tokens)
            authPreferences.saveUser(response.user)
            authPreferences.isGuestMode().set(false)
            _state.value = AuthState.Authenticated(response.user, response.tokens)
            Result.success(response.user)
        } catch (e: Throwable) {
            val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.UNKNOWN
            val message = e.message ?: "Authentication failed."
            _state.value = AuthState.Error(message = message, errorType = errorType, previousState = previous)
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
            _state.value = error
            return Result.failure(AuthException(error.errorType, error.message))
        }

        val previous = _state.value
        _state.value = AuthState.Loading

        return try {
            val response = authClient.register(credentials).getOrThrow()
            if (response.tokens.accessToken.isNotBlank()) {
                tokenStorage.saveTokens(response.tokens)
                authPreferences.saveUser(response.user)
                authPreferences.isGuestMode().set(false)
                _state.value = AuthState.Authenticated(response.user, response.tokens)
            } else {
                _state.value = AuthState.EmailVerificationPending(credentials.email)
            }
            Result.success(response.user)
        } catch (e: Throwable) {
            val errorType = (e as? AuthException)?.errorType ?: AuthErrorType.UNKNOWN
            val message = e.message ?: "Registration failed."
            _state.value = AuthState.Error(message = message, errorType = errorType, previousState = previous)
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
        val currentTokens = tokenStorage.getTokens()
            ?: return Result.failure(IllegalStateException("No existing session tokens to refresh."))

        // Concurrency guard: if another task rotated tokens while waiting for lock
        if (!force && !currentTokens.isExpired()) {
            val user = authPreferences.currentUser()
            if (user != null) {
                _state.value = AuthState.Authenticated(user, currentTokens)
            }
            return Result.success(currentTokens)
        }

        val refreshToken = currentTokens.refreshToken
            ?: run {
                tokenStorage.clearTokens()
                authPreferences.clearUser()
                _state.value = AuthState.Guest
                return Result.failure(IllegalStateException("No refresh token available."))
            }

        return try {
            val response = authClient.refresh(refreshToken).getOrThrow()
            tokenStorage.saveTokens(response.tokens)
            val currentUser = authPreferences.currentUser() ?: response.user
            _state.value = AuthState.Authenticated(currentUser, response.tokens)
            Result.success(response.tokens)
        } catch (e: Throwable) {
            val authEx = e as? AuthException
            when (authEx?.errorType) {
                AuthErrorType.CONCURRENT_REFRESH -> {
                    // Another request rotated the token within the grace period
                    val updatedTokens = tokenStorage.getTokens()
                    val user = authPreferences.currentUser()
                    if (updatedTokens != null && !updatedTokens.isExpired() && user != null) {
                        _state.value = AuthState.Authenticated(user, updatedTokens)
                        Result.success(updatedTokens)
                    } else {
                        if (user != null) {
                            _state.value = AuthState.BackendUnavailable(user, "Session refresh in progress or conflict")
                        }
                        Result.failure(e)
                    }
                }
                AuthErrorType.INVALID_CREDENTIALS, AuthErrorType.SESSION_EXPIRED -> {
                    tokenStorage.clearTokens()
                    authPreferences.clearUser()
                    _state.value = AuthState.Guest
                    Result.failure(e)
                }
                AuthErrorType.NETWORK_ERROR -> {
                    val user = authPreferences.currentUser()
                    if (user != null) {
                        _state.value = AuthState.BackendUnavailable(user, e.message ?: "Authentication service unreachable")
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
            val user = authClient.getCurrentUser(activeTokens.accessToken).getOrThrow()
            authPreferences.saveUser(user)
            _state.value = AuthState.Authenticated(user, activeTokens)
            Result.success(user)
        } catch (e: Throwable) {
            val authEx = e as? AuthException
            if (authEx?.errorType == AuthErrorType.SESSION_EXPIRED || authEx?.errorType == AuthErrorType.INVALID_CREDENTIALS) {
                // Token rejected by server; force token rotation regardless of client-side expiry timestamp
                val refreshResult = refreshTokenInternal(force = true)
                val refreshedTokens = refreshResult.getOrNull()
                if (refreshedTokens != null) {
                    try {
                        val user = authClient.getCurrentUser(refreshedTokens.accessToken).getOrThrow()
                        authPreferences.saveUser(user)
                        _state.value = AuthState.Authenticated(user, refreshedTokens)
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
        authPreferences.isGuestMode().set(true)
        _state.value = AuthState.Guest
    }

    suspend fun logout(): Result<Unit> = mutex.withLock {
        val currentTokens = tokenStorage.getTokens()
        if (currentTokens != null) {
            runCatching {
                authClient.logout(currentTokens.accessToken)
            }
        }

        tokenStorage.clearTokens()
        authPreferences.clearUser()
        authPreferences.isGuestMode().set(false)
        syncPreferences?.clear()
        _state.value = AuthState.Guest
        return Result.success(Unit)
    }

    fun dismissError() {
        val current = _state.value
        if (current is AuthState.Error) {
            _state.value = current.previousState
        }
    }
}
