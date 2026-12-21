package eu.kanade.tachiyomi.data.feedback

import eu.kanade.domain.feedback.*
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.tachiyomi.data.auth.SupabaseConfig
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

interface FeedbackTransport {
    suspend fun exchange(token: String, deviceId: String, records: List<FeedbackRecord>, snapshot: TasteSnapshot?): FeedbackSyncResponse
}

class SupabaseFeedbackClient(client: OkHttpClient, private val authPreferences: AuthPreferences) : FeedbackTransport {
    // Verbose provider logging must never capture account tokens or private reaction records.
    private val client = client.newBuilder().apply {
        interceptors().removeAll { it is okhttp3.logging.HttpLoggingInterceptor }
        networkInterceptors().removeAll { it is okhttp3.logging.HttpLoggingInterceptor }
        cache(null)
    }.build()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    override suspend fun exchange(token: String, deviceId: String, records: List<FeedbackRecord>, snapshot: TasteSnapshot?): FeedbackSyncResponse {
        check(SupabaseConfig.isConfigured(authPreferences)) { "Supabase feedback sync is not configured" }
        val body = buildJsonObject {
            put("p_device_id",deviceId)
            put("p_changes",json.encodeToJsonElement(records))
            put("p_snapshot",snapshot?.let { json.encodeToJsonElement(it) } ?: JsonNull)
        }
        val request = Request.Builder().url("${SupabaseConfig.getUrl(authPreferences)}/rest/v1/rpc/sync_content_feedback")
            .header("apikey",SupabaseConfig.getAnonKey()).header("Authorization","Bearer $token")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        return client.newCall(request).await().use { response ->
            check(response.isSuccessful) { "Feedback sync failed (HTTP ${response.code})" }
            json.decodeFromString<FeedbackSyncResponse>(response.body.string())
        }
    }
}

data class FeedbackSession(val account: String, val token: String)

class FeedbackSyncEngine(
    private val repository: FeedbackRepository,
    private val transport: FeedbackTransport,
    private val isAllowed: (FeedbackSession) -> Boolean = { true },
    private val session: suspend () -> FeedbackSession?,
) {
    private val mutex = Mutex()
    suspend fun sync(): Boolean = mutex.withLock {
        val before = repository.state.value
        if (before.account == "guest") return@withLock true
        try {
            val auth = session() ?: run {
                logcat(LogPriority.WARN) { "Feedback sync skipped: no active Supabase session available" }
                return@withLock false
            }
            if (auth.account != before.account) return@withLock true
            val pending = before.document.records.values.filter { it.pending }.sortedBy { it.version }.take(200)
            val snapshot = before.document.snapshot.takeIf { before.document.snapshotPending }
            if (!isAllowed(auth)) {
                logcat(LogPriority.WARN) { "Feedback sync skipped: session is not allowed for current profile" }
                return@withLock false
            }
            val response = transport.exchange(auth.token,repository.deviceId,pending,snapshot)
            if (!isAllowed(auth)) {
                logcat(LogPriority.WARN) { "Feedback sync response dropped: session changed during upload" }
                return@withLock false
            }
            repository.applySync(auth.account,pending,snapshot,response)
            val after = repository.state.value
            after.account != auth.account || after.document.records.values.none { it.pending } && !after.document.snapshotPending
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Feedback sync failed: ${e.javaClass.simpleName}: ${e.message.orEmpty()}" }
            repository.markSyncError(before.account)
            false
        }
    }
    companion object {
        fun account(state: AuthState): String? = when (state) {
            is AuthState.Authenticated -> state.user.id
            is AuthState.FirebaseAuthenticated -> state.user.id
            is AuthState.BackendUnavailable -> state.user?.id
            is AuthState.Error -> account(state.previousState)
            else -> null
        }
        suspend fun session(manager: AuthManager): FeedbackSession? {
            val before = manager.state.value
            val owner = account(before) ?: return null
            if (before is AuthState.Authenticated && !before.tokens.isExpired()) return FeedbackSession(owner,before.tokens.accessToken)
            if (before is AuthState.FirebaseAuthenticated) return null // Firebase user cannot sync feedback via Supabase JWT
            manager.refreshToken().getOrNull() ?: return null
            val refreshed = manager.state.value as? AuthState.Authenticated ?: return null
            return refreshed.takeIf { it.user.id == owner }?.let { FeedbackSession(it.user.id,it.tokens.accessToken) }
        }
    }
}
