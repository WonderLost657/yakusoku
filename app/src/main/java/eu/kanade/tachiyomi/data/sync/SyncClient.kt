package eu.kanade.tachiyomi.data.sync

import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.auth.AuthException
import eu.kanade.domain.auth.model.AuthErrorType
import eu.kanade.tachiyomi.data.auth.SupabaseConfig
import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class SyncClient(
    private val okHttpClient: OkHttpClient,
    private val authPreferences: AuthPreferences,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun baseUrl(): String {
        val host = authPreferences.authApiHost().get().trim().removeSuffix("/")
        return if (host.isNotBlank()) host else SupabaseConfig.getUrl(authPreferences).removeSuffix("/")
    }

    private fun buildRequest(url: String, method: String = "GET", body: String? = null, token: String): Request {
        val anonKey = SupabaseConfig.getAnonKey()
        val builder = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
        if (anonKey.isNotBlank()) {
            builder.header("apikey", anonKey)
        }
        if (method == "POST" && body != null) {
            builder.post(body.toRequestBody(jsonMediaType))
        } else {
            builder.get()
        }
        return builder.build()
    }

    suspend fun push(request: SyncPushRequest, accessToken: String): Result<SyncPushResponse> = runCatching {
        val body = json.encodeToString(request)
        val httpRequest = buildRequest("${baseUrl()}/api/v1/sync/push", method = "POST", body = body, token = accessToken)
        val response = okHttpClient.newCall(httpRequest).await()

        if (response.code == 401) {
            throw AuthException(AuthErrorType.INVALID_CREDENTIALS, "Authentication expired during sync push")
        }
        if (!response.isSuccessful) {
            throw SyncException("Sync push failed with HTTP ${response.code}: ${response.message}")
        }
        val responseBody = response.body?.string().orEmpty()
        json.decodeFromString<SyncPushResponse>(responseBody)
    }

    suspend fun pull(deviceId: String, sinceVersion: Long, accessToken: String, limit: Int = 200): Result<SyncPullResponse> = runCatching {
        val url = "${baseUrl()}/api/v1/sync/pull?device_id=$deviceId&since_version=$sinceVersion&limit=$limit"
        val httpRequest = buildRequest(url, method = "GET", token = accessToken)
        val response = okHttpClient.newCall(httpRequest).await()

        if (response.code == 401) {
            throw AuthException(AuthErrorType.INVALID_CREDENTIALS, "Authentication expired during sync pull")
        }
        if (!response.isSuccessful) {
            throw SyncException("Sync pull failed with HTTP ${response.code}: ${response.message}")
        }
        val responseBody = response.body?.string().orEmpty()
        json.decodeFromString<SyncPullResponse>(responseBody)
    }

    suspend fun getState(deviceId: String, accessToken: String): Result<SyncStateResponse> = runCatching {
        val url = "${baseUrl()}/api/v1/sync/state?device_id=$deviceId"
        val httpRequest = buildRequest(url, method = "GET", token = accessToken)
        val response = okHttpClient.newCall(httpRequest).await()

        if (response.code == 401) {
            throw AuthException(AuthErrorType.INVALID_CREDENTIALS, "Authentication expired during sync state query")
        }
        if (!response.isSuccessful) {
            throw SyncException("Sync state query failed with HTTP ${response.code}: ${response.message}")
        }
        val responseBody = response.body?.string().orEmpty()
        json.decodeFromString<SyncStateResponse>(responseBody)
    }
}

class SyncException(message: String) : Exception(message)
