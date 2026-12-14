package eu.kanade.domain.auth.service

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.auth.AuthException
import kotlinx.coroutines.tasks.await
import logcat.LogPriority
import logcat.logcat

object FirebaseAuthService {

    fun isFirebaseConfigured(context: Context): Boolean {
        return try {
            val webClientId = context.getString(R.string.default_web_client_id)
            webClientId.isNotBlank() && FirebaseAuth.getInstance() != null
        } catch (e: Throwable) {
            false
        }
    }

    fun getCurrentFirebaseUser(): FirebaseUser? {
        return try {
            FirebaseAuth.getInstance().currentUser
        } catch (e: Throwable) {
            null
        }
    }

    fun addAuthStateListener(listener: FirebaseAuth.AuthStateListener) {
        try {
            FirebaseAuth.getInstance().addAuthStateListener(listener)
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Error adding auth state listener: ${e.javaClass.simpleName}" }
        }
    }

    fun removeAuthStateListener(listener: FirebaseAuth.AuthStateListener) {
        try {
            FirebaseAuth.getInstance().removeAuthStateListener(listener)
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Error removing auth state listener: ${e.javaClass.simpleName}" }
        }
    }

    suspend fun signInWithGoogle(context: Context): Result<AuthUser> {
        val webClientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Throwable) {
            "13473780593-bp0itfp91cnsg1jg201g3klt52tudv04.apps.googleusercontent.com"
        }

        logcat(LogPriority.INFO) { "YK_AUTH: Google button clicked" }

        val activity = context.findActivity()
        if (activity == null) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Could not resolve Activity from Context" }
            return Result.failure(IllegalStateException("Foreground Activity required for Google Sign-In"))
        }

        logcat(LogPriority.INFO) { "YK_AUTH: Activity resolved: ${activity.javaClass.simpleName}" }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        logcat(LogPriority.INFO) { "YK_AUTH: Credential request starting" }
        val credentialManager = CredentialManager.create(activity)

        return try {
            val result = try {
                credentialManager.getCredential(activity, request)
            } catch (_: NoCredentialException) {
                logcat(LogPriority.INFO) { "YK_AUTH: Falling back to explicit Google Sign-In picker" }
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                credentialManager.getCredential(activity, fallbackRequest)
            }
            logcat(LogPriority.INFO) { "YK_AUTH: Credential request completed" }
            val credential = result.credential
            logcat(LogPriority.INFO) { "YK_AUTH: Credential response type received: ${credential.type}" }

            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val idToken = googleIdTokenCredential.idToken
                logcat(LogPriority.INFO) { "YK_AUTH: Firebase sign-in starting with ID token" }
                val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = FirebaseAuth.getInstance().signInWithCredential(firebaseCredential).await()
                val firebaseUser = authResult.user ?: throw IllegalStateException("Firebase user is null")
                logcat(LogPriority.INFO) { "YK_AUTH: Firebase sign-in succeeded" }
                Result.success(firebaseUser.toAuthUser())
            } else {
                logcat(LogPriority.ERROR) { "YK_AUTH: Unexpected credential type: ${credential.type}" }
                Result.failure(AuthException(AuthErrorType.UNKNOWN, "Unexpected credential type returned."))
            }
        } catch (e: GetCredentialCancellationException) {
            logcat(LogPriority.INFO) { "YK_AUTH: Google sign in cancelled by user" }
            Result.failure(AuthException(AuthErrorType.CANCELLED, "Google sign-in was cancelled."))
        } catch (e: NoCredentialException) {
            logcat(LogPriority.ERROR) { "YK_AUTH: No Google credentials available" }
            Result.failure(
                AuthException(
                    AuthErrorType.UNCONFIGURED,
                    "No Google account available on this device. Add a Google account or sign in with email.",
                    e,
                ),
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Google Credential provider unavailable" }
            Result.failure(
                AuthException(
                    AuthErrorType.UNCONFIGURED,
                    "Google Sign-In is unavailable on this device. Update Google Play services or sign in with email.",
                    e,
                ),
            )
        } catch (e: GetCredentialException) {
            logcat(LogPriority.ERROR) { "YK_AUTH: CredentialManager failed: ${e.javaClass.simpleName}" }
            Result.failure(AuthException(AuthErrorType.NETWORK_ERROR, "Google sign-in failed. Check your connection and try again.", e))
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase sign-in failed: ${e.javaClass.simpleName}" }
            Result.failure(mapFirebaseAuthException(e, "Google sign-in failed."))
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<AuthUser> {
        return try {
            val result = FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = result.user ?: throw IllegalStateException("Sign in failed")
            Result.success(firebaseUser.toAuthUser())
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase email sign-in failed: ${e.javaClass.simpleName}" }
            Result.failure(mapFirebaseAuthException(e, "Sign-in failed."))
        }
    }

    suspend fun registerWithEmail(email: String, password: String, displayName: String?): Result<AuthUser> {
        return try {
            val result = FirebaseAuth.getInstance().createUserWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = result.user ?: throw IllegalStateException("Account creation failed")
            if (!displayName.isNullOrBlank()) {
                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(displayName.trim())
                    .build()
                firebaseUser.updateProfile(profileUpdates).await()
            }
            Result.success(firebaseUser.toAuthUser())
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase registration failed: ${e.javaClass.simpleName}" }
            Result.failure(mapFirebaseAuthException(e, "Account creation failed."))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        return try {
            FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase password reset failed: ${e.javaClass.simpleName}" }
            Result.failure(mapFirebaseAuthException(e, "Failed to send password reset email."))
        }
    }

    suspend fun updateDisplayName(displayName: String): Result<AuthUser> {
        return try {
            val user = getCurrentFirebaseUser()
                ?: return Result.failure(AuthException(AuthErrorType.SESSION_EXPIRED, "Sign in again to edit your profile."))
            val profileUpdates = UserProfileChangeRequest.Builder()
                .setDisplayName(displayName.trim())
                .build()
            user.updateProfile(profileUpdates).await()
            Result.success(user.toAuthUser())
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase display name update failed: ${e.javaClass.simpleName}" }
            Result.failure(mapFirebaseAuthException(e, "Could not update display name."))
        }
    }

    suspend fun changePassword(email: String, currentPassword: String, newPassword: String): Result<Unit> {
        return try {
            val user = getCurrentFirebaseUser()
                ?: return Result.failure(AuthException(AuthErrorType.SESSION_EXPIRED, "Sign in again to change your password."))
            val targetEmail = user.email?.takeIf { it.isNotBlank() } ?: email.trim()
            if (targetEmail.isBlank()) {
                return Result.failure(AuthException(AuthErrorType.VALIDATION_ERROR, "Account email is unavailable."))
            }
            val credential = EmailAuthProvider.getCredential(targetEmail, currentPassword)
            user.reauthenticate(credential).await()
            user.updatePassword(newPassword).await()
            Result.success(Unit)
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase password update failed: ${e.javaClass.simpleName}" }
            Result.failure(mapFirebaseAuthException(e, "Could not update password."))
        }
    }

    private fun mapFirebaseAuthException(e: Throwable, fallback: String): AuthException {
        if (e is AuthException) return e
        return when (e) {
            is FirebaseNetworkException -> AuthException(
                AuthErrorType.NETWORK_ERROR,
                "Unable to reach authentication service. Check your internet connection.",
                e,
            )
            is FirebaseAuthWeakPasswordException -> AuthException(
                AuthErrorType.VALIDATION_ERROR,
                "Password is too weak. Choose a stronger password.",
                e,
            )
            is FirebaseAuthUserCollisionException -> AuthException(
                AuthErrorType.USER_ALREADY_EXISTS,
                "An account with this email address already exists.",
                e,
            )
            is FirebaseAuthInvalidUserException -> AuthException(
                AuthErrorType.INVALID_CREDENTIALS,
                "No active account found for this email address.",
                e,
            )
            is FirebaseAuthInvalidCredentialsException -> AuthException(
                AuthErrorType.INVALID_CREDENTIALS,
                "Incorrect email or password.",
                e,
            )
            is FirebaseAuthException -> when (e.errorCode) {
                "ERROR_TOO_MANY_REQUESTS" -> AuthException(
                    AuthErrorType.NETWORK_ERROR,
                    "Too many attempts. Please wait a moment and try again.",
                    e,
                )
                "ERROR_REQUIRES_RECENT_LOGIN" -> AuthException(
                    AuthErrorType.SESSION_EXPIRED,
                    "Please sign in again before making this change.",
                    e,
                )
                "ERROR_INVALID_EMAIL" -> AuthException(
                    AuthErrorType.VALIDATION_ERROR,
                    "Enter a valid email address.",
                    e,
                )
                else -> AuthException(AuthErrorType.UNKNOWN, fallback, e)
            }
            else -> AuthException(AuthErrorType.UNKNOWN, e.message ?: fallback, e)
        }
    }

    fun signOut() {
        try {
            FirebaseAuth.getInstance().signOut()
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "Firebase signOut error: ${e.javaClass.simpleName}" }
        }
    }
}

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

fun FirebaseUser.toAuthUser(): AuthUser {
    val display = displayName?.takeIf { it.isNotBlank() } ?: email?.substringBefore("@")
    return AuthUser(
        id = uid,
        username = email?.substringBefore("@") ?: uid.take(8),
        email = email.orEmpty(),
        avatarUrl = photoUrl?.toString(),
        createdAt = metadata?.creationTimestamp ?: System.currentTimeMillis(),
        displayName = display,
        passwordAuth = providerData.any { it.providerId == "password" },
    )
}
