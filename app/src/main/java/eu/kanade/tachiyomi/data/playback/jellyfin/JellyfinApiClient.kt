package eu.kanade.tachiyomi.data.playback.jellyfin

import eu.kanade.tachiyomi.data.playback.PlaybackAuthException
import eu.kanade.tachiyomi.data.playback.PlaybackConnectionException
import eu.kanade.tachiyomi.data.playback.PlaybackException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class JellyfinApiClient(
    private val client: OkHttpClient,
    private val json: Json,
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun buildAuthHeader(token: String? = null): Headers {
        val builder = Headers.Builder()
            .add(
                "X-Emby-Authorization",
                "MediaBrowser Client=\"Yakusoku\", Device=\"Android\", DeviceId=\"YakusokuApp\", Version=\"1.0.0\"",
            )
        if (!token.isNullOrBlank()) {
            builder.add("X-Emby-Token", token)
        }
        return builder.build()
    }

    private fun normalizeBaseUrl(url: String): String {
        return url.trim().trimEnd('/')
    }

    @Serializable
    private data class LoginPayload(
        val Username: String,
        val Pw: String,
    )

    private inline fun <T> executeRequest(request: Request, serverUrl: String, parse: (String) -> T): Result<T> {
        return runCatching {
            try {
                client.newCall(request).execute().use { response ->
                    if (response.code == 401 || response.code == 403) {
                        throw PlaybackAuthException(
                            "Jellyfin authentication rejected (HTTP ${response.code}). Token expired or credentials invalid.",
                        )
                    }
                    if (!response.isSuccessful) {
                        throw PlaybackException(
                            "Jellyfin request failed with HTTP ${response.code}: ${response.message}",
                        )
                    }
                    val raw = response.body.string()
                    parse(raw)
                }
            } catch (e: Exception) {
                when (e) {
                    is PlaybackException -> throw e
                    is UnknownHostException,
                    is ConnectException,
                    is SocketTimeoutException,
                    -> throw PlaybackConnectionException(
                        "Unable to reach Jellyfin server at $serverUrl: ${e.message}",
                        e,
                    )
                    else -> throw PlaybackException(e.message ?: "Jellyfin request failed", e)
                }
            }
        }
    }

    suspend fun authenticate(
        serverUrl: String,
        username: String,
        password: String,
    ): Result<JellyfinAuthResponse> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(serverUrl)
        val url = "$baseUrl/Users/AuthenticateByName"
        val payload = json.encodeToString(LoginPayload(Username = username, Pw = password))
        val body = payload.toRequestBody(jsonMediaType)

        val request = Request.Builder()
            .url(url)
            .headers(buildAuthHeader())
            .post(body)
            .build()

        executeRequest(request, baseUrl) { raw ->
            json.decodeFromString<JellyfinAuthResponse>(raw)
        }
    }

    suspend fun testConnection(serverUrl: String, token: String? = null): Result<JellyfinSystemInfo> =
        withContext(Dispatchers.IO) {
            val baseUrl = normalizeBaseUrl(serverUrl)
            val url = "$baseUrl/System/Info"
            val request = Request.Builder()
                .url(url)
                .headers(buildAuthHeader(token))
                .get()
                .build()

            executeRequest(request, baseUrl) { raw ->
                json.decodeFromString<JellyfinSystemInfo>(raw)
            }
        }

    suspend fun searchItems(
        serverUrl: String,
        token: String,
        userId: String,
        query: String,
    ): Result<List<JellyfinItemDto>> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(serverUrl)
        val httpUrl = "$baseUrl/Users/$userId/Items".toHttpUrl().newBuilder()
            .addQueryParameter("searchTerm", query)
            .addQueryParameter("includeItemTypes", "Series,Movie")
            .addQueryParameter("recursive", "true")
            .addQueryParameter("fields", "ProviderIds,Overview,PremiereDate,ProductionYear,MediaStreams,MediaSources")
            .build()

        val request = Request.Builder()
            .url(httpUrl)
            .headers(buildAuthHeader(token))
            .get()
            .build()

        executeRequest(request, baseUrl) { raw ->
            json.decodeFromString<JellyfinItemsResponse>(raw).items
        }
    }

    suspend fun getShowEpisodes(
        serverUrl: String,
        token: String,
        userId: String,
        seriesId: String,
    ): Result<List<JellyfinItemDto>> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(serverUrl)
        val httpUrl = "$baseUrl/Shows/$seriesId/Episodes".toHttpUrl().newBuilder()
            .addQueryParameter("userId", userId)
            .addQueryParameter("fields", "Overview,IndexNumber,ParentIndexNumber,MediaStreams,MediaSources")
            .build()

        val request = Request.Builder()
            .url(httpUrl)
            .headers(buildAuthHeader(token))
            .get()
            .build()

        executeRequest(request, baseUrl) { raw ->
            json.decodeFromString<JellyfinItemsResponse>(raw).items
        }
    }

    suspend fun getPlaybackInfo(
        serverUrl: String,
        token: String,
        userId: String,
        itemId: String,
    ): Result<JellyfinPlaybackInfoResponse> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(serverUrl)
        val httpUrl = "$baseUrl/Items/$itemId/PlaybackInfo".toHttpUrl().newBuilder()
            .addQueryParameter("userId", userId)
            .build()

        val emptyBody = "{}".toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url(httpUrl)
            .headers(buildAuthHeader(token))
            .post(emptyBody)
            .build()

        executeRequest(request, baseUrl) { raw ->
            json.decodeFromString<JellyfinPlaybackInfoResponse>(raw)
        }
    }
}
