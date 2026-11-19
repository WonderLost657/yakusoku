package eu.kanade.domain.auth.model

import kotlinx.serialization.Serializable

@Serializable
data class AuthUser(
    val id: String,
    val username: String,
    val email: String,
    val avatarUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val displayName: String? = null,
    val passwordAuth: Boolean = true,
)

@Serializable
data class AuthTokens(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAt: Long = 0L,
) {
    fun isExpired(currentTimeMillis: Long = System.currentTimeMillis()): Boolean {
        return accessToken.isBlank() || (expiresAt > 0L && currentTimeMillis >= expiresAt)
    }
}

sealed interface AuthState {
    data object Guest : AuthState
    data object Loading : AuthState
    data object RestoringSession : AuthState
    data class FirebaseAuthenticated(
        val user: AuthUser,
    ) : AuthState
    data class Authenticated(
        val user: AuthUser,
        val tokens: AuthTokens,
    ) : AuthState
    data class EmailVerificationPending(
        val email: String,
        val message: String = "Verification email sent. Please confirm your email address.",
    ) : AuthState
    data class BackendUnavailable(
        val user: AuthUser? = null,
        val message: String = "",
    ) : AuthState
    data class Error(
        val message: String,
        val errorType: AuthErrorType,
        val previousState: AuthState = Guest,
    ) : AuthState
}

enum class AuthErrorType {
    INVALID_CREDENTIALS,
    NETWORK_ERROR,
    USER_ALREADY_EXISTS,
    SESSION_EXPIRED,
    CONCURRENT_REFRESH,
    VALIDATION_ERROR,
    EMAIL_NOT_CONFIRMED,
    UNCONFIGURED,
    CANCELLED,
    UNKNOWN,
}

data class LoginCredentials(
    val emailOrUsername: String,
    val password: CharSequence,
)

data class RegisterCredentials(
    val username: String,
    val email: String,
    val password: CharSequence,
    val displayName: String? = null,
)
