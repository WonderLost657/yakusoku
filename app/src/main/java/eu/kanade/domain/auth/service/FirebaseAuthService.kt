package eu.kanade.domain.auth.service

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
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
            val result = credentialManager.getCredential(activity, request)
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
                Result.failure(IllegalArgumentException("Unexpected credential type returned"))
            }
        } catch (e: GetCredentialCancellationException) {
            logcat(LogPriority.INFO) { "YK_AUTH: Google sign in cancelled by user" }
            Result.failure(AuthException(AuthErrorType.CANCELLED, "Google sign-in was cancelled."))
        } catch (e: GetCredentialException) {
            logcat(LogPriority.ERROR) { "YK_AUTH: CredentialManager failed: ${e.javaClass.simpleName}" }
            Result.failure(AuthException(AuthErrorType.NETWORK_ERROR, e.message ?: "Google sign-in failed."))
        } catch (e: Throwable) {
            logcat(LogPriority.ERROR) { "YK_AUTH: Firebase sign-in failed: ${e.javaClass.simpleName}" }
            Result.failure(e)
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<AuthUser> {
        return try {
            val result = FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password).await()
            val firebaseUser = result.user ?: throw IllegalStateException("Sign in failed")
            Result.success(firebaseUser.toAuthUser())
        } catch (e: Throwable) {
            Result.failure(e)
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
            Result.failure(e)
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        return try {
            FirebaseAuth.getInstance().sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Throwable) {
            Result.failure(e)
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
