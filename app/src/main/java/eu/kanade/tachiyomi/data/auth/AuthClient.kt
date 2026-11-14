package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

@Serializable
data class AuthResponse(
    val user: AuthUser,
    val tokens: AuthTokens,
)

class AuthException(
    val errorType: AuthErrorType,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

interface AuthClient {
    suspend fun login(credentials: LoginCredentials): Result<AuthResponse>
    suspend fun register(credentials: RegisterCredentials): Result<AuthResponse>
    suspend fun refresh(refreshToken: String): Result<AuthResponse>
    suspend fun logout(accessToken: String): Result<Unit>
    suspend fun getCurrentUser(accessToken: String): Result<AuthUser>
    suspend fun checkHealth(): Result<Boolean>
    suspend fun recoverPassword(email: String): Result<Unit> = unsupportedAccountOperation()
    suspend fun loadProfile(token: String): Result<AuthUser> = getCurrentUser(token)
    suspend fun updateProfile(token: String, user: AuthUser, username: String, displayName: String): Result<AuthUser> = unsupportedAccountOperation()
    suspend fun saveAvatar(token: String, user: AuthUser, jpeg: ByteArray?): Result<AuthUser> = unsupportedAccountOperation()
    suspend fun loadAvatar(token: String, user: AuthUser): Result<ByteArray> = unsupportedAccountOperation()
    suspend fun changeEmail(token: String, email: String): Result<AuthUser> = unsupportedAccountOperation()
    suspend fun changePassword(token: String, email: String, current: String, password: String): Result<AuthResponse> = unsupportedAccountOperation()
}

class NetworkAuthClient(
    private val okHttpClient: OkHttpClient,
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val authHostProvider: () -> String,
) : AuthClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun login(credentials: LoginCredentials): Result<AuthResponse> {
        return runCatching {
            val host = authHostProvider().trimEnd('/')
            val payload = buildMap {
                put("emailOrUsername", credentials.emailOrUsername)
                put("password", credentials.password.toString())
            }
            val body = json.encodeToString(payload).toRequestBody(jsonMediaType)
            val request = POST("$host/api/v1/auth/login", body = body)

            executeAuthRequest(request)
        }
    }

    override suspend fun register(credentials: RegisterCredentials): Result<AuthResponse> {
        return runCatching {
            val host = authHostProvider().trimEnd('/')
            val payload = buildMap {
                put("username", credentials.username)
                put("email", credentials.email)
                put("password", credentials.password.toString())
            }
            val body = json.encodeToString(payload).toRequestBody(jsonMediaType)
            val request = POST("$host/api/v1/auth/register", body = body)

            executeAuthRequest(request)
        }
    }

    override suspend fun refresh(refreshToken: String): Result<AuthResponse> {
        return runCatching {
            val host = authHostProvider().trimEnd('/')
            val payload = mapOf("refreshToken" to refreshToken)
            val body = json.encodeToString(payload).toRequestBody(jsonMediaType)
            val request = POST("$host/api/v1/auth/refresh", body = body)

            executeAuthRequest(request, isRefresh = true)
        }
    }

    override suspend fun logout(accessToken: String): Result<Unit> {
        return runCatching {
            val host = authHostProvider().trimEnd('/')
            val request = POST("$host/api/v1/auth/logout")
                .newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()

            try {
                okHttpClient.newCall(request).await().close()
            } catch (e: IOException) {
                // Logout network error should not block client-side session destruction
            }
            Unit
        }
    }

    override suspend fun getCurrentUser(accessToken: String): Result<AuthUser> {
        return runCatching {
            val host = authHostProvider().trimEnd('/')
            val request = GET("$host/api/v1/auth/me")
                .newBuilder()
                .header("Authorization", "Bearer $accessToken")
                .build()

            val response = try {
                okHttpClient.newCall(request).await()
            } catch (e: IOException) {
                throw AuthException(
                    errorType = AuthErrorType.NETWORK_ERROR,
                    message = "Unable to reach authentication service. Please check your connection.",
                    cause = e,
                )
            }

            response.use { res ->
                val body = res.body?.string().orEmpty()
                when (res.code) {
                    200 -> {
                        try {
                            json.decodeFromString<AuthUser>(body)
                        } catch (e: Exception) {
                            throw AuthException(
                                errorType = AuthErrorType.UNKNOWN,
                                message = "Malformed user data received from authentication service",
                                cause = e,
                            )
                        }
                    }
                    401, 403 -> {
                        throw AuthException(
                            errorType = AuthErrorType.SESSION_EXPIRED,
                            message = "Session expired. Please log in again.",
                        )
                    }
                    else -> {
                        throw AuthException(
                            errorType = AuthErrorType.UNKNOWN,
                            message = extractDetail(body) ?: "Server returned HTTP ${res.code}",
                        )
                    }
                }
            }
        }
    }

    override suspend fun checkHealth(): Result<Boolean> {
        return runCatching {
            val host = authHostProvider().trimEnd('/')
            val request = GET("$host/health")
            val response = try {
                okHttpClient.newCall(request).await()
            } catch (e: IOException) {
                return@runCatching false
            }
            response.use { it.isSuccessful }
        }
    }

    private fun extractDetail(body: String): String? {
        if (body.isBlank()) return null
        return runCatching {
            json.parseToJsonElement(body).jsonObject["detail"]?.jsonPrimitive?.content
        }.getOrNull()
    }

    private suspend fun executeAuthRequest(request: okhttp3.Request, isRefresh: Boolean = false): AuthResponse {
        val response = try {
            okHttpClient.newCall(request).await()
        } catch (e: IOException) {
            throw AuthException(
                errorType = AuthErrorType.NETWORK_ERROR,
                message = "Unable to reach authentication service. Please check your connection.",
                cause = e,
            )
        }

        return response.use { res ->
            val responseBody = res.body?.string().orEmpty()
            when (res.code) {
                200, 201 -> {
                    try {
                        json.decodeFromString<AuthResponse>(responseBody)
                    } catch (e: Exception) {
                        throw AuthException(
                            errorType = AuthErrorType.UNKNOWN,
                            message = "Malformed response received from authentication service",
                            cause = e,
                        )
                    }
                }
                400 -> {
                    val detail = extractDetail(responseBody) ?: "Invalid registration or login details provided."
                    throw AuthException(
                        errorType = AuthErrorType.VALIDATION_ERROR,
                        message = detail,
                    )
                }
                401, 403 -> {
                    val detail = extractDetail(responseBody) ?: "Incorrect email, username, or password."
                    throw AuthException(
                        errorType = AuthErrorType.INVALID_CREDENTIALS,
                        message = detail,
                    )
                }
                409 -> {
                    if (isRefresh) {
                        val detail = extractDetail(responseBody) ?: "Token recently rotated by concurrent request."
                        throw AuthException(
                            errorType = AuthErrorType.CONCURRENT_REFRESH,
                            message = detail,
                        )
                    } else {
                        val detail = extractDetail(responseBody) ?: "An account with this email or username already exists."
                        throw AuthException(
                            errorType = AuthErrorType.USER_ALREADY_EXISTS,
                            message = detail,
                        )
                    }
                }
                429 -> {
                    val detail = extractDetail(responseBody) ?: "Too many requests. Please wait a moment and try again."
                    throw AuthException(
                        errorType = AuthErrorType.UNKNOWN,
                        message = detail,
                    )
                }
                else -> {
                    val detail = extractDetail(responseBody) ?: "Authentication server returned HTTP ${res.code}"
                    throw AuthException(
                        errorType = AuthErrorType.UNKNOWN,
                        message = detail,
                    )
                }
            }
        }
    }
}

private fun <T> unsupportedAccountOperation(): Result<T> = Result.failure(AuthException(AuthErrorType.UNCONFIGURED, "This account service does not support that operation."))
