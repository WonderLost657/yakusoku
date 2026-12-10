package eu.kanade.tachiyomi.data.accountsync

import eu.kanade.tachiyomi.network.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

internal interface AccountSyncTransport {
    suspend fun push(token: String, request: AccountSyncPush): AccountSyncPushResult
    suspend fun pull(token: String, category: SyncCategory, revision: Long): AccountSyncPage
    suspend fun state(token: String): AccountSyncRemoteState
    suspend fun erase(token: String, request: AccountSyncErase): SyncAcknowledgement
}

internal class AccountSyncHttpException(val status: Int) : IOException("Account sync HTTP $status")

internal class AccountSyncHttpClient(
    client: OkHttpClient,
    private val origin: HttpUrl,
) : AccountSyncTransport {
    init {
        require(origin.isHttps && origin.username.isEmpty() && origin.password.isEmpty())
    }

    private val privateClient = client.newBuilder().apply {
        interceptors().clear()
        networkInterceptors().clear()
        cache(null)
        cookieJar(okhttp3.CookieJar.NO_COOKIES)
        authenticator(okhttp3.Authenticator.NONE)
        followRedirects(false)
        followSslRedirects(false)
        callTimeout(30, TimeUnit.SECONDS)
    }.build()
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    override suspend fun push(token: String, request: AccountSyncPush): AccountSyncPushResult {
        val payload = json.encodeToString(request).encodeToByteArray()
        if (payload.size > MAX_PUSH_BYTES) throw AccountSyncProtocolException("Upload batch exceeds the protocol limit")
        val body = payload.toRequestBody("application/json".toMediaType())
        return exchange(Request.Builder().url(url("push")).post(body), token)
    }

    override suspend fun pull(token: String, category: SyncCategory, revision: Long): AccountSyncPage {
        val url = url("pull").newBuilder()
            .addQueryParameter("afterRevision", revision.toString())
            .addQueryParameter("limit", ACCOUNT_SYNC_PAGE_SIZE.toString())
            .addQueryParameter("categories", category.wire)
            .build()
        return exchange(Request.Builder().url(url), token)
    }

    override suspend fun state(token: String): AccountSyncRemoteState =
        exchange(Request.Builder().url(url("state")), token)

    override suspend fun erase(token: String, request: AccountSyncErase): SyncAcknowledgement {
        val body = json.encodeToString(request).toRequestBody("application/json".toMediaType())
        return exchange(Request.Builder().url(url("erase")).post(body), token)
    }

    private fun url(action: String): HttpUrl = origin.newBuilder()
        .encodedPath("/api/v1/account-sync/$action")
        .query(null)
        .fragment(null)
        .build()

    private suspend inline fun <reified T> exchange(builder: Request.Builder, token: String): T {
        val request = builder.header("Authorization", "Bearer $token").build()
        return privateClient.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw AccountSyncHttpException(response.code)
            val source = response.body.source()
            if (source.request(MAX_RESPONSE_BYTES + 1)) throw AccountSyncProtocolException("Download page exceeds the protocol limit")
            json.decodeFromString<T>(source.readUtf8())
        }
    }

    companion object {
        const val MAX_PUSH_BYTES = 1_048_576
        private const val MAX_RESPONSE_BYTES = 20L * 1_048_576
    }
}
