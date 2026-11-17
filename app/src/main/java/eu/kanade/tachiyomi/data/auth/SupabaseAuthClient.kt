package eu.kanade.tachiyomi.data.auth

import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.model.AuthUser
import eu.kanade.domain.auth.model.LoginCredentials
import eu.kanade.domain.auth.model.RegisterCredentials
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class SupabaseAuthClient(
    private val okHttpClient: OkHttpClient,
    private val authPreferences: AuthPreferences? = null,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : AuthClient {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(): String = SupabaseConfig.getUrl(authPreferences)
    private fun anonKey(): String = SupabaseConfig.getAnonKey()

    private fun checkConfigured() {
        if (!SupabaseConfig.isConfigured(authPreferences)) {
            val targetHost = YakusokuAuthLogger.sanitizeEndpoint(baseUrl())
            YakusokuAuthLogger.logFailure(
                provider = "Supabase",
                targetHost = targetHost,
                category = YakusokuAuthLogger.FailureCategory.CONFIGURATION_ERROR,
                exceptionClass = null,
                statusCode = null,
                elapsedMs = 0L,
            )
            throw AuthException(
                AuthErrorType.UNCONFIGURED,
                "Supabase is not configured. Running in local/guest mode.",
            )
        }
    }

    private fun buildRequest(url: String, method: String = "GET", body: okhttp3.RequestBody? = null, token: String? = null): Request {
        val authHeader = if (!token.isNullOrBlank()) "Bearer $token" else "Bearer ${anonKey()}"
        val builder = Request.Builder()
            .url(url)
            .header("apikey", anonKey())
            .header("Authorization", authHeader)

        return when (method.uppercase()) {
            "POST" -> builder.post(body ?: "".toRequestBody(jsonMediaType)).build()
            "GET" -> builder.get().build()
            else -> builder.method(method, body).build()
        }
    }

    override suspend fun login(credentials: LoginCredentials): Result<AuthResponse> {
        val startTime = System.currentTimeMillis()
        val targetHost = YakusokuAuthLogger.sanitizeEndpoint(baseUrl())
        YakusokuAuthLogger.logLoginStart("Supabase", targetHost)

        return runCatching {
            checkConfigured()
            val payload = buildJsonObject {
                put("email", credentials.emailOrUsername)
                put("password", credentials.password.toString())
            }
            val request = buildRequest(
                url = "${baseUrl()}/auth/v1/token?grant_type=password",
                method = "POST",
                body = payload.toString().toRequestBody(jsonMediaType),
            )
            val authResponse = executeAuthTokenRequest(request)
            val elapsedMs = System.currentTimeMillis() - startTime
            YakusokuAuthLogger.logSuccess("Supabase", targetHost, elapsedMs)
            authResponse
        }.onFailure { e ->
            val elapsedMs = System.currentTimeMillis() - startTime
            if (e is AuthException && e.errorType == AuthErrorType.UNCONFIGURED) {
                // Logged in checkConfigured
            } else if (e !is AuthException || e.cause !is IOException) {
                val (category, _) = YakusokuAuthLogger.classifyException(e)
                YakusokuAuthLogger.logFailure(
                    provider = "Supabase",
                    targetHost = targetHost,
                    category = category,
                    exceptionClass = e::class.java.name,
                    statusCode = null,
                    elapsedMs = elapsedMs,
                )
            }
        }
    }

    override suspend fun register(credentials: RegisterCredentials): Result<AuthResponse> {
        return runCatching {
            checkConfigured()
            val payload = buildJsonObject {
                put("email", credentials.email)
                put("password", credentials.password.toString())
                putJsonObject("data") {
                    put("username", credentials.username)
                    put("display_name", credentials.displayName ?: credentials.username)
                }
            }
            val request = buildRequest(
                url = "${baseUrl()}/auth/v1/signup",
                method = "POST",
                body = payload.toString().toRequestBody(jsonMediaType),
            )
            executeSignUpRequest(request, credentials.username, credentials.email)
        }
    }

    override suspend fun refresh(refreshToken: String): Result<AuthResponse> {
        return runCatching {
            checkConfigured()
            val payload = buildJsonObject {
                put("refresh_token", refreshToken)
            }
            val request = buildRequest(
                url = "${baseUrl()}/auth/v1/token?grant_type=refresh_token",
                method = "POST",
                body = payload.toString().toRequestBody(jsonMediaType),
            )
            executeAuthTokenRequest(request)
        }
    }

    override suspend fun logout(accessToken: String): Result<Unit> {
        return runCatching {
            if (!SupabaseConfig.isConfigured(authPreferences)) return@runCatching
            val request = buildRequest(
                url = "${baseUrl()}/auth/v1/logout",
                method = "POST",
                token = accessToken,
            )
            try {
                okHttpClient.newCall(request).await().close()
            } catch (e: IOException) {
                // Network error during logout should not fail local logout
            }
        }
    }

    override suspend fun recoverPassword(email: String): Result<Unit> {
        return runCatching {
            checkConfigured()
            val payload = buildJsonObject {
                put("email", email)
            }
            val request = buildRequest(
                url = "${baseUrl()}/auth/v1/recover",
                method = "POST",
                body = payload.toString().toRequestBody(jsonMediaType),
            )
            val response = okHttpClient.newCall(request).await()
            if (!response.isSuccessful) {
                val errorMsg = parseErrorMessage(response.body.string())
                throw AuthException(AuthErrorType.NETWORK_ERROR, errorMsg)
            }
        }
    }

    override suspend fun getCurrentUser(accessToken: String): Result<AuthUser> {
        return runCatching {
            checkConfigured()
            val request = buildRequest(
                url = "${baseUrl()}/auth/v1/user",
                method = "GET",
                token = accessToken,
            )
            val response = okHttpClient.newCall(request).await()
            if (!response.isSuccessful) {
                if (response.code == 401) {
                    throw AuthException(AuthErrorType.SESSION_EXPIRED, "Session expired.")
                }
                throw AuthException(AuthErrorType.NETWORK_ERROR, "Failed to fetch user.")
            }
            val jsonTree = json.parseToJsonElement(response.body.string()).jsonObject
            parseAuthUser(jsonTree)
        }
    }

    private val accountApi by lazy { SupabaseAccountApi(okHttpClient, ::baseUrl, ::anonKey) }

    override suspend fun loadProfile(token: String): Result<AuthUser> = accountResult {
        accountApi.load(token, getCurrentUser(token).getOrThrow())
    }
    override suspend fun updateProfile(token: String, user: AuthUser, username: String, displayName: String) =
        accountResult { checkConfigured(); accountApi.names(token, user, username, displayName) }
    override suspend fun saveAvatar(token: String, user: AuthUser, jpeg: ByteArray?) =
        accountResult { checkConfigured(); accountApi.avatar(token, user, jpeg) }
    override suspend fun loadAvatar(token: String, user: AuthUser) =
        accountResult { checkConfigured(); accountApi.download(token, user) }

    private suspend fun updateAuth(token: String, fields: JsonObject): AuthUser {
        checkConfigured()
        val request = buildRequest("${baseUrl()}/auth/v1/user", "PUT", fields.toString().toRequestBody(jsonMediaType), token)
        okHttpClient.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw AuthException(AuthErrorType.VALIDATION_ERROR,
                "Account update rejected. Check your input or sign in again to verify your identity.")
            return parseAuthUser(json.parseToJsonElement(response.body.string()).jsonObject)
        }
    }
    override suspend fun changeEmail(token: String, email: String) = accountResult {
        ProfileValidation.email(email)
        updateAuth(token, buildJsonObject { put("email", email) })
    }
    override suspend fun changePassword(token: String, email: String, current: String, password: String) = accountResult {
        ProfileValidation.password(password)
        require(current.isNotEmpty()) { "Enter your current password to verify your identity." }
        val session = login(LoginCredentials(email, current)).getOrThrow()
        val original = getCurrentUser(token).getOrThrow()
        require(original.id == session.user.id && original.passwordAuth) { "Password sign-in is not available for this account." }
        val updated = updateAuth(session.tokens.accessToken, buildJsonObject { put("password", password) })
        require(updated.id == original.id)
        AuthResponse(updated, session.tokens)
    }

    override suspend fun checkHealth(): Result<Boolean> {
        return runCatching {
            if (!SupabaseConfig.isConfigured(authPreferences)) return@runCatching false
            val request = buildRequest(url = "${baseUrl()}/auth/v1/health")
            val response = okHttpClient.newCall(request).await()
            response.isSuccessful
        }
    }

    private suspend fun executeAuthTokenRequest(request: Request): AuthResponse {
        val reqStart = System.currentTimeMillis()
        val targetHost = YakusokuAuthLogger.sanitizeEndpoint(request.url.toString())
        val path = YakusokuAuthLogger.sanitizePath(request.url.toString())
        YakusokuAuthLogger.logRequestStart("Supabase", targetHost, request.method, path)

        val response = try {
            okHttpClient.newCall(request).await()
        } catch (e: IOException) {
            val elapsedMs = System.currentTimeMillis() - reqStart
            val (category, message) = YakusokuAuthLogger.classifyException(e)
            val rootCause = YakusokuAuthLogger.getRootCause(e)
            YakusokuAuthLogger.logFailure(
                provider = "Supabase",
                targetHost = targetHost,
                category = category,
                exceptionClass = rootCause::class.java.name,
                statusCode = null,
                elapsedMs = elapsedMs,
            )
            throw AuthException(AuthErrorType.NETWORK_ERROR, message, e)
        }

        val elapsedMs = System.currentTimeMillis() - reqStart
        YakusokuAuthLogger.logResponse("Supabase", targetHost, response.code, elapsedMs)

        val bodyString = response.body.string()
        if (!response.isSuccessful) {
            val errorMsg = parseErrorMessage(bodyString)
            val (category, errorType, classifiedMsg) = YakusokuAuthLogger.classifyHttpError(response.code, errorMsg)
            YakusokuAuthLogger.logFailure(
                provider = "Supabase",
                targetHost = targetHost,
                category = category,
                exceptionClass = null,
                statusCode = response.code,
                elapsedMs = elapsedMs,
            )
            throw AuthException(errorType, classifiedMsg)
        }

        val jsonTree = json.parseToJsonElement(bodyString).jsonObject
        val accessToken = jsonTree["access_token"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val refreshToken = jsonTree["refresh_token"]?.jsonPrimitive?.contentOrNull
        val expiresIn = jsonTree["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
        val expiresAt = System.currentTimeMillis() + (expiresIn * 1000L)

        val userObj = jsonTree["user"]?.jsonObject
            ?: throw AuthException(AuthErrorType.UNKNOWN, "User object missing in token response.")

        val user = parseAuthUser(userObj)
        val tokens = AuthTokens(accessToken = accessToken, refreshToken = refreshToken, expiresAt = expiresAt)

        return AuthResponse(user = user, tokens = tokens)
    }

    private suspend fun executeSignUpRequest(request: Request, fallbackUsername: String, fallbackEmail: String): AuthResponse {
        val reqStart = System.currentTimeMillis()
        val targetHost = YakusokuAuthLogger.sanitizeEndpoint(request.url.toString())
        val path = YakusokuAuthLogger.sanitizePath(request.url.toString())
        YakusokuAuthLogger.logRequestStart("Supabase", targetHost, request.method, path)

        val response = try {
            okHttpClient.newCall(request).await()
        } catch (e: IOException) {
            val elapsedMs = System.currentTimeMillis() - reqStart
            val (category, message) = YakusokuAuthLogger.classifyException(e)
            val rootCause = YakusokuAuthLogger.getRootCause(e)
            YakusokuAuthLogger.logFailure(
                provider = "Supabase",
                targetHost = targetHost,
                category = category,
                exceptionClass = rootCause::class.java.name,
                statusCode = null,
                elapsedMs = elapsedMs,
            )
            throw AuthException(AuthErrorType.NETWORK_ERROR, message, e)
        }

        val elapsedMs = System.currentTimeMillis() - reqStart
        YakusokuAuthLogger.logResponse("Supabase", targetHost, response.code, elapsedMs)

        val bodyString = response.body.string()
        if (!response.isSuccessful) {
            val errorMsg = parseErrorMessage(bodyString)
            val (category, defaultErrorType, classifiedMsg) = YakusokuAuthLogger.classifyHttpError(response.code, errorMsg)
            val errorType = if (errorMsg.contains("already registered", ignoreCase = true) || response.code == 422) {
                AuthErrorType.USER_ALREADY_EXISTS
            } else {
                defaultErrorType
            }
            YakusokuAuthLogger.logFailure(
                provider = "Supabase",
                targetHost = targetHost,
                category = category,
                exceptionClass = null,
                statusCode = response.code,
                elapsedMs = elapsedMs,
            )
            throw AuthException(errorType, classifiedMsg)
        }

        val jsonTree = json.parseToJsonElement(bodyString).jsonObject
        val accessToken = jsonTree["access_token"]?.jsonPrimitive?.contentOrNull
        val refreshToken = jsonTree["refresh_token"]?.jsonPrimitive?.contentOrNull

        val userObj = if (jsonTree.containsKey("id")) jsonTree else jsonTree["user"]?.jsonObject
        val user = if (userObj != null) {
            parseAuthUser(userObj)
        } else {
            AuthUser(
                id = "",
                username = fallbackUsername,
                email = fallbackEmail,
            )
        }

        val tokens = if (!accessToken.isNullOrBlank()) {
            val expiresIn = jsonTree["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L
            AuthTokens(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAt = System.currentTimeMillis() + (expiresIn * 1000L),
            )
        } else {
            AuthTokens(accessToken = "", refreshToken = null, expiresAt = 0L)
        }

        return AuthResponse(user = user, tokens = tokens)
    }

    private fun parseAuthUser(userObj: JsonObject): AuthUser {
        val id = userObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val email = userObj["email"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val metadata = userObj["user_metadata"]?.jsonObject
        val username = metadata?.get("username")?.jsonPrimitive?.contentOrNull
            ?: email.substringBefore('@').ifEmpty { "AnimeVoyager" }
        val avatarUrl = metadata?.get("avatar_url")?.jsonPrimitive?.contentOrNull

        return AuthUser(
            id = id,
            username = username,
            email = email,
            avatarUrl = avatarUrl,
            displayName = metadata?.get("display_name")?.jsonPrimitive?.contentOrNull,
            passwordAuth = userObj["app_metadata"]?.jsonObject?.let { app ->
                app["provider"]?.jsonPrimitive?.contentOrNull == "email" ||
                    (app["providers"] as? kotlinx.serialization.json.JsonArray)?.any { it.jsonPrimitive.contentOrNull == "email" } == true
            } ?: false,
        )
    }

    private fun parseErrorMessage(body: String): String {
        return try {
            val tree = json.parseToJsonElement(body).jsonObject
            tree["msg"]?.jsonPrimitive?.contentOrNull
                ?: tree["error_description"]?.jsonPrimitive?.contentOrNull
                ?: tree["message"]?.jsonPrimitive?.contentOrNull
                ?: "Authentication request failed."
        } catch (e: Exception) {
            "Authentication request failed."
        }
    }
}
