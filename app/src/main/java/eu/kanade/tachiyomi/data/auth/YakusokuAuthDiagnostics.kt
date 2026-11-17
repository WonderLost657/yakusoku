package eu.kanade.tachiyomi.data.auth

import android.util.Log
import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.tachiyomi.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * DEBUG-only diagnostic logging and error classification for authentication.
 *
 * Strict Security Rules:
 * - Logs ONLY: stage, provider, sanitized target host/endpoint, HTTP status code,
 *   exception class, failure category, elapsed duration.
 * - NEVER logs passwords, emails, tokens, cookies, auth headers, request bodies, or session secrets.
 */
object YakusokuAuthLogger {
    const val TAG = "YakusokuAuth"

    enum class Stage {
        LOGIN_START,
        REQUEST_START,
        RESPONSE,
        FAILURE,
        SUCCESS,
    }

    enum class FailureCategory {
        DNS_FAILURE,
        CONNECTION_REFUSED,
        TIMEOUT,
        TLS_ERROR,
        CLEARTEXT_PROHIBITED,
        HTTP_AUTH_FAILURE,
        SERVER_FAILURE,
        RATE_LIMITED,
        CONFIGURATION_ERROR,
        NETWORK_ERROR,
        UNKNOWN,
    }

    fun sanitizeEndpoint(url: String): String {
        val httpUrl = runCatching { url.toHttpUrlOrNull() }.getOrNull()
        return httpUrl?.host ?: "unknown_host"
    }

    fun sanitizePath(url: String): String {
        val httpUrl = runCatching { url.toHttpUrlOrNull() }.getOrNull()
        return httpUrl?.encodedPath ?: "/unknown"
    }

    fun logLoginStart(provider: String, targetHost: String) {
        logDebug(Stage.LOGIN_START, "provider=$provider target=$targetHost stage=LOGIN_START")
    }

    fun logRequestStart(provider: String, targetHost: String, method: String, path: String) {
        logDebug(Stage.REQUEST_START, "provider=$provider target=$targetHost method=$method path=$path stage=REQUEST_START")
    }

    fun logResponse(provider: String, targetHost: String, statusCode: Int, elapsedMs: Long) {
        logDebug(Stage.RESPONSE, "provider=$provider target=$targetHost statusCode=$statusCode elapsedMs=${elapsedMs}ms stage=RESPONSE")
    }

    fun logSuccess(provider: String, targetHost: String, elapsedMs: Long) {
        logDebug(Stage.SUCCESS, "provider=$provider target=$targetHost elapsedMs=${elapsedMs}ms stage=SUCCESS")
    }

    fun logFailure(
        provider: String,
        targetHost: String,
        category: FailureCategory,
        exceptionClass: String?,
        statusCode: Int?,
        elapsedMs: Long,
    ) {
        val codeStr = statusCode?.toString() ?: "none"
        val exStr = exceptionClass ?: "none"
        logWarn(
            Stage.FAILURE,
            "provider=$provider target=$targetHost category=$category exception=$exStr statusCode=$codeStr elapsedMs=${elapsedMs}ms stage=FAILURE",
        )
    }

    private fun logDebug(stage: Stage, message: String) {
        if (!BuildConfig.DEBUG) return
        try {
            Log.d(TAG, "[$stage] $message")
        } catch (_: Throwable) {
            println("[$TAG][$stage] $message")
        }
    }

    private fun logWarn(stage: Stage, message: String) {
        if (!BuildConfig.DEBUG) return
        try {
            Log.w(TAG, "[$stage] $message")
        } catch (_: Throwable) {
            println("[$TAG][$stage] $message")
        }
    }

    /**
     * Traverses the exception cause chain to find the innermost root cause.
     */
    fun getRootCause(e: Throwable): Throwable {
        var current = e
        while (current.cause != null && current.cause !== current) {
            current = current.cause!!
        }
        return current
    }

    /**
     * Classifies a network exception into a FailureCategory and a descriptive, user-friendly error message.
     */
    fun classifyException(e: Throwable): Pair<FailureCategory, String> {
        var current: Throwable? = e
        while (current != null) {
            when (current) {
                is UnknownHostException -> {
                    return FailureCategory.DNS_FAILURE to "Unable to resolve authentication server host. Please check your internet or DNS connection."
                }
                is ConnectException -> {
                    return FailureCategory.CONNECTION_REFUSED to "Authentication server refused connection. The server is offline or unreachable."
                }
                is SocketTimeoutException, is InterruptedIOException -> {
                    return FailureCategory.TIMEOUT to "Connection to authentication server timed out. Please check your network and try again."
                }
                is SSLHandshakeException, is SSLPeerUnverifiedException, is SSLException, is CertificateException -> {
                    return FailureCategory.TLS_ERROR to "Secure TLS connection to authentication server failed. Please verify device date, time, and certificates."
                }
                else -> {
                    val msg = current.message.orEmpty()
                    if (msg.contains("Cleartext", ignoreCase = true)) {
                        return FailureCategory.CLEARTEXT_PROHIBITED to "Insecure cleartext HTTP connection is prohibited by security policy."
                    }
                }
            }
            if (current.cause === current) break
            current = current.cause
        }

        return when (e) {
            is IOException -> {
                FailureCategory.NETWORK_ERROR to "Network error: ${e.message ?: "Connection failed."}"
            }
            is AuthException -> {
                when (e.errorType) {
                    AuthErrorType.UNCONFIGURED -> FailureCategory.CONFIGURATION_ERROR to e.message.orEmpty()
                    AuthErrorType.INVALID_CREDENTIALS,
                    AuthErrorType.EMAIL_NOT_CONFIRMED,
                    AuthErrorType.VALIDATION_ERROR -> FailureCategory.HTTP_AUTH_FAILURE to e.message.orEmpty()
                    else -> FailureCategory.UNKNOWN to e.message.orEmpty()
                }
            }
            else -> {
                FailureCategory.UNKNOWN to (e.message ?: "Authentication failed.")
            }
        }
    }

    /**
     * Classifies HTTP error responses into category, AuthErrorType, and user-facing message.
     */
    fun classifyHttpError(code: Int, parsedErrorMsg: String): Triple<FailureCategory, AuthErrorType, String> {
        return when (code) {
            400 -> {
                val lower = parsedErrorMsg.lowercase()
                if (lower.contains("invalid") || lower.contains("grant") || lower.contains("credential")) {
                    Triple(FailureCategory.HTTP_AUTH_FAILURE, AuthErrorType.INVALID_CREDENTIALS, parsedErrorMsg.ifBlank { "Invalid email/username or password." })
                } else if (lower.contains("confirm")) {
                    Triple(FailureCategory.HTTP_AUTH_FAILURE, AuthErrorType.EMAIL_NOT_CONFIRMED, parsedErrorMsg.ifBlank { "Email address is not confirmed." })
                } else {
                    Triple(FailureCategory.HTTP_AUTH_FAILURE, AuthErrorType.VALIDATION_ERROR, parsedErrorMsg.ifBlank { "Validation error." })
                }
            }
            401 -> {
                Triple(FailureCategory.HTTP_AUTH_FAILURE, AuthErrorType.INVALID_CREDENTIALS, parsedErrorMsg.ifBlank { "Invalid credentials." })
            }
            422 -> {
                Triple(FailureCategory.HTTP_AUTH_FAILURE, AuthErrorType.VALIDATION_ERROR, parsedErrorMsg.ifBlank { "Unprocessable entity." })
            }
            429 -> {
                Triple(FailureCategory.RATE_LIMITED, AuthErrorType.NETWORK_ERROR, "Too many authentication attempts. Please wait before trying again.")
            }
            500 -> {
                Triple(FailureCategory.SERVER_FAILURE, AuthErrorType.NETWORK_ERROR, "Authentication server error (HTTP 500). Please try again later.")
            }
            502 -> {
                Triple(FailureCategory.SERVER_FAILURE, AuthErrorType.NETWORK_ERROR, "Authentication server bad gateway (HTTP 502). The service may be starting up.")
            }
            503 -> {
                Triple(FailureCategory.SERVER_FAILURE, AuthErrorType.NETWORK_ERROR, "Authentication service is temporarily unavailable (HTTP 503). The backend service may be paused or starting.")
            }
            504 -> {
                Triple(FailureCategory.SERVER_FAILURE, AuthErrorType.NETWORK_ERROR, "Authentication gateway timed out (HTTP 504). Please try again later.")
            }
            in 500..599 -> {
                Triple(FailureCategory.SERVER_FAILURE, AuthErrorType.NETWORK_ERROR, "Authentication server returned error (HTTP $code). Please try again later.")
            }
            else -> {
                Triple(FailureCategory.UNKNOWN, AuthErrorType.UNKNOWN, parsedErrorMsg.ifBlank { "Authentication request failed (HTTP $code)." })
            }
        }
    }
}
