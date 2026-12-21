package eu.kanade.tachiyomi.data.accountsync

import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import java.io.IOException

internal enum class AccountSyncFailure {
    AUTHENTICATION, PERMISSION, RETRYABLE, INCOMPATIBLE,
}

internal data class AccountSyncRun(
    val active: SyncCategory? = null,
    val deleting: Boolean = false,
    val pendingErases: Long = 0,
    val failedErases: Long = 0,
    val isRestoring: Boolean = false,
    val downloaded: Int = 0,
    val pending: Long = 0,
    val conflicts: Int = 0,
    val failure: AccountSyncFailure? = null,
    val lastError: String? = null,
)

internal interface AccountSyncPolicy {
    val deviceId: String
    fun allowed(category: SyncCategory): Boolean
    fun mayErase(): Boolean
    suspend fun token(): String?
    fun lastUpload(epochMillis: Long)
    fun lastDownload(epochMillis: Long)
    fun lastError(message: String) {}
}

internal class AccountSyncCoordinator(
    private val transport: AccountSyncTransport,
    private val store: AccountSyncStore,
    private val policy: AccountSyncPolicy,
    private val onRestored: (Set<SyncCategory>) -> Unit,
) {
    private val mutex = Mutex()
    private val mutableStatus = MutableStateFlow(AccountSyncRun())
    val status = mutableStatus.asStateFlow()

    suspend fun requestCloudDeletion() = mutex.withLock {
        if (!policy.mayErase()) return@withLock
        store.requestErase(SyncCategory.entries.toSet())
        mutableStatus.value = mutableStatus.value.copy(pendingErases = store.pendingErases(), failedErases = 0)
    }

    /** True signals remaining resumable pages or transient failure to WorkManager. */
    suspend fun synchronize(): Boolean = mutex.withLock {
        var more = false
        val changed = mutableSetOf<SyncCategory>()
        mutableStatus.value = AccountSyncRun()
        try {
            while (policy.mayErase()) {
                val request = store.nextErase { transport.state(requireToken()) } ?: break
                if (!policy.mayErase()) break
                mutableStatus.value = mutableStatus.value.copy(deleting = true)
                val token = requireToken()
                if (!policy.mayErase()) break
                val ack = transport.erase(token, request)
                store.acknowledgeErase(request, ack, policy::mayErase)
            }
            for (category in SyncCategory.entries) {
                val allowed = { policy.allowed(category) }
                if (!allowed() || store.pendingErases() != 0L || store.failedErases() != 0L) continue
                val restoring = !store.initialComplete(category)
                mutableStatus.value = mutableStatus.value.copy(active = category, isRestoring = restoring)
                if (restoring && pull(category, allowed, changed)) {
                    more = true
                    continue
                }
                store.capture(category, allowed)
                for (batchIndex in 0 until MAX_BATCHES) {
                    if (!allowed()) break
                    val batch = store.batch(category)
                    if (batch.isEmpty()) break
                    val token = requireToken()
                    if (!allowed()) break
                    val response = transport.push(token, AccountSyncPush(deviceId = policy.deviceId, mutations = batch))
                    if (!allowed()) break
                    val conflicts = store.acknowledge(batch, response, allowed)
                    policy.lastUpload(System.currentTimeMillis())
                    mutableStatus.value = mutableStatus.value.copy(conflicts = mutableStatus.value.conflicts + conflicts)
                }
                more = (allowed() && store.batch(category).isNotEmpty()) || more
                if (allowed()) more = pull(category, allowed, changed) || more
                store.retryProjection(category, allowed)
            }
            policy.lastError("")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = when (e) {
                is AccountSyncAuthException -> AccountSyncFailure.AUTHENTICATION
                is FirebaseFirestoreException -> when (e.code) {
                    FirebaseFirestoreException.Code.UNAUTHENTICATED -> AccountSyncFailure.AUTHENTICATION
                    FirebaseFirestoreException.Code.PERMISSION_DENIED -> AccountSyncFailure.PERMISSION
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                    FirebaseFirestoreException.Code.ABORTED,
                    FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED,
                    FirebaseFirestoreException.Code.INTERNAL,
                    FirebaseFirestoreException.Code.UNKNOWN,
                    -> AccountSyncFailure.RETRYABLE
                    else -> AccountSyncFailure.INCOMPATIBLE
                }
                is AccountSyncHttpException -> when (e.status) {
                    401 -> AccountSyncFailure.AUTHENTICATION
                    403 -> AccountSyncFailure.PERMISSION
                    408, 429, in 500..599 -> AccountSyncFailure.RETRYABLE
                    else -> AccountSyncFailure.INCOMPATIBLE
                }
                is IOException -> AccountSyncFailure.RETRYABLE
                else -> AccountSyncFailure.INCOMPATIBLE
            }
            val detail = when (e) {
                is AccountSyncAuthException -> e.message?.takeIf { it.isNotBlank() } ?: "Not signed in to Firebase"
                is FirebaseFirestoreException -> "Firestore ${e.code}: ${e.message?.takeIf { it.isNotBlank() } ?: e.code.name}"
                is AccountSyncHttpException -> "HTTP ${e.status}"
                is AccountSyncProtocolException -> e.message?.takeIf { it.isNotBlank() } ?: "Protocol error"
                else -> "${e.javaClass.simpleName}${e.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}"
            }
            logcat(LogPriority.ERROR, e) { "Account sync failed ($failure): $detail" }
            policy.lastError(detail)
            mutableStatus.value = mutableStatus.value.copy(failure = failure, lastError = detail)
            more = failure == AccountSyncFailure.RETRYABLE
        } finally {
            mutableStatus.value = mutableStatus.value.copy(active = null, isRestoring = false, deleting = false)
        }
        mutableStatus.value = mutableStatus.value.copy(
            pending = store.pendingCount(), pendingErases = store.pendingErases(), failedErases = store.failedErases(),
        )
        if (changed.isNotEmpty()) onRestored(changed)
        more
    }

    private suspend fun pull(category: SyncCategory, allowed: () -> Boolean, changed: MutableSet<SyncCategory>): Boolean {
        repeat(MAX_BATCHES) {
            if (!allowed()) return false
            val cursor = store.cursor(category)
            val token = requireToken()
            if (!allowed()) return false
            val page = transport.pull(token, category, cursor)
            if (!allowed()) return false
            val count = store.applyPage(category, cursor, page, allowed)
            policy.lastDownload(System.currentTimeMillis())
            if (count > 0) {
                changed += category
                mutableStatus.value = mutableStatus.value.copy(downloaded = mutableStatus.value.downloaded + count)
            }
            if (!page.hasMore) return false
        }
        return true
    }

    private suspend fun requireToken(): String = policy.token() ?: throw AccountSyncHttpException(401)

    companion object {
        private const val MAX_BATCHES = 8
    }
}
