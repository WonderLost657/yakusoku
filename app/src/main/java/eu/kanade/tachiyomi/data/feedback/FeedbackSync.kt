package eu.kanade.tachiyomi.data.feedback

import eu.kanade.domain.feedback.*
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import com.google.firebase.firestore.FirebaseFirestoreException
import eu.kanade.domain.auth.service.FirebaseAuthService
import eu.kanade.tachiyomi.data.auth.SupabaseConfig
import eu.kanade.tachiyomi.network.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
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

data class FeedbackSession(val account: String, val token: String, val provider: String = "supabase")

class FeedbackSyncEngine(
    private val repository: FeedbackRepository,
    private val transport: FeedbackTransport,
    private val firebaseTransport: FeedbackTransport? = null,
    private val isAllowed: (FeedbackSession) -> Boolean = { true },
    private val session: suspend () -> FeedbackSession?,
) {
    private val mutex = Mutex()
    suspend fun sync(): Boolean = mutex.withLock {
        val before = repository.state.value
        if (before.account == "guest") return@withLock true
        try {
            val auth = session() ?: run {
                logcat(LogPriority.WARN) { "Feedback sync skipped: no active session available" }
                return@withLock false
            }
            if (auth.account != before.account) return@withLock true
            val pending = before.document.records.values
                .filter { it.pending && !it.target.isManga && !it.targetKey.startsWith("manga:") }
                .sortedBy { it.version }
                .take(200)
            val snapshot = before.document.snapshot.takeIf { before.document.snapshotPending }
            if (!isAllowed(auth)) {
                logcat(LogPriority.WARN) { "Feedback sync skipped: session is not allowed for current profile" }
                return@withLock false
            }
            val activeTransport = if (auth.provider == "firebase") firebaseTransport ?: transport else transport
            val response = activeTransport.exchange(auth.token, repository.deviceId, pending, snapshot)
            if (!isAllowed(auth)) {
                logcat(LogPriority.WARN) { "Feedback sync response dropped: session changed during upload" }
                return@withLock false
            }
            repository.applySync(auth.account, pending, snapshot, response)
            val after = repository.state.value
            val hasPendingAnime = after.document.records.values.any {
                it.pending && !it.target.isManga && !it.targetKey.startsWith("manga:")
            }
            after.account != auth.account || !hasPendingAnime && !after.document.snapshotPending
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val detail = when (e) {
                is FirebaseFirestoreException -> "Firestore ${e.code}: ${e.message?.takeIf { it.isNotBlank() } ?: e.code.name}"
                else -> "${e.javaClass.simpleName}${e.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}"
            }
            logcat(LogPriority.ERROR, e) { "Feedback sync failed: $detail" }
            repository.markSyncError(before.account, detail)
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
        suspend fun session(
            manager: AuthManager,
            firebaseTokenProvider: suspend (String) -> String? = { uid ->
                FirebaseAuthService.getCurrentFirebaseUser()
                    ?.takeIf { it.uid == uid }
                    ?.getIdToken(false)
                    ?.await()
                    ?.token
            },
        ): FeedbackSession? {
            val before = manager.state.value
            val owner = account(before) ?: return null
            if (before is AuthState.FirebaseAuthenticated) {
                val token = firebaseTokenProvider(owner)?.takeIf { it.isNotBlank() } ?: return null
                return FeedbackSession(owner, token, provider = "firebase")
            }
            if (before is AuthState.Authenticated && !before.tokens.isExpired()) return FeedbackSession(owner, before.tokens.accessToken, provider = "supabase")
            manager.refreshToken().getOrNull() ?: return null
            val refreshed = manager.state.value as? AuthState.Authenticated ?: return null
            return refreshed.takeIf { it.user.id == owner }?.let { FeedbackSession(it.user.id, it.tokens.accessToken, provider = "supabase") }
        }
    }
}
