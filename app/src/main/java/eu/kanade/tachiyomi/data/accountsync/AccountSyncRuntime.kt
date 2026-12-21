package eu.kanade.tachiyomi.data.accountsync

import android.content.Context
import android.net.ConnectivityManager
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkerParameters
import eu.kanade.domain.auth.model.AuthState
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.auth.service.AuthPreferences
import eu.kanade.domain.auth.service.FirebaseAuthService
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.data.profile.LocalProfileStore
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.profile.localPrincipal
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import logcat.LogPriority
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.util.system.logcat
import tachiyomi.mi.data.AnimeDatabase
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

internal class AccountSyncPreferences(private val store: PreferenceStore) {
    val enabled = store.getBoolean("account_sync_enabled", false)
    val unmetered = store.getBoolean("account_sync_unmetered", false)
    val history = store.getBoolean("account_sync_history", false)
    val timeline = store.getBoolean("account_sync_timeline", false)
    val lastUpload = store.getLong("account_sync_last_upload", 0)
    val lastDownload = store.getLong("account_sync_last_download", 0)
    val lastError = store.getString("account_sync_last_error", "")
}

internal class FirebaseAccountSyncPolicy(
    context: Context,
    private val profile: LocalProfileStore,
    private val auth: AuthManager,
    private val authPreferences: AuthPreferences,
    private val preferences: AccountSyncPreferences,
    private val syncPreferences: SyncPreferences,
) : AccountSyncPolicy {
    private val network = context.getSystemService(ConnectivityManager::class.java)

    override val deviceId get() = syncPreferences.getOrCreateDeviceId()

    fun available(): Boolean {
        val principal = localPrincipal(auth.state.value, authPreferences) ?: return false
        return principal.provider == "firebase" && profile.matches(principal)
    }

    override fun allowed(category: SyncCategory): Boolean {
        if (!preferences.enabled.get() || !available()) return false
        if (preferences.unmetered.get() && network?.isActiveNetworkMetered != false) return false
        return when (category) {
            SyncCategory.LIBRARY, SyncCategory.SETTINGS, SyncCategory.PROGRESS -> true
            SyncCategory.HISTORY -> preferences.history.get()
            SyncCategory.TIMELINE -> preferences.history.get() && preferences.timeline.get()
            else -> false
        }
    }

    override fun mayErase(): Boolean = available()

    override suspend fun token(): String? {
        if (!available()) return null
        val before = auth.state.value as? AuthState.FirebaseAuthenticated ?: return null
        val user = FirebaseAuthService.getCurrentFirebaseUser()?.takeIf { it.uid == before.user.id } ?: return null
        val token = try {
            user.getIdToken(false).await().token
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Account sync Firebase ID token fetch failed: ${e.javaClass.simpleName}" }
            throw e
        }
        return token.takeIf { auth.state.value == before && available() }
    }

    override fun lastUpload(epochMillis: Long) = preferences.lastUpload.set(epochMillis)

    override fun lastDownload(epochMillis: Long) = preferences.lastDownload.set(epochMillis)

    override fun lastError(message: String) = preferences.lastError.set(message)
}

internal class AndroidAccountSyncProjection(
    private val library: LibrarySyncProjection,
    private val settings: SettingsSyncProjection,
    private val playback: YtieSessionSyncProjection,
) : AccountSyncProjection {
    override fun capture(db: AnimeDatabase, category: SyncCategory, stage: (SyncRecord) -> Unit) {
        if (category == SyncCategory.SETTINGS) settings.capture(db, stage) else library.capture(db, category, stage)
        playback.capture(db, category, stage)
    }

    override fun apply(db: AnimeDatabase, category: SyncCategory, change: SyncChange): Boolean {
        val batch = AccountSyncBatch()
        return apply(db, category, change, batch).also { batch.finish() }
    }

    override fun apply(db: AnimeDatabase, category: SyncCategory, change: SyncChange, batch: AccountSyncBatch): Boolean =
        when {
            category == SyncCategory.SETTINGS -> settings.apply(change)
            change.entity == SyncEntity.SESSION.wire || change.entity == SyncEntity.TIMELINE.wire ->
                playback.apply(db, change, batch)
            else -> library.apply(db, change)
        }

    override fun erase(db: AnimeDatabase, category: SyncCategory, scope: String) {
        val batch = AccountSyncBatch()
        erase(db, category, scope, batch)
        batch.finish()
    }

    override fun erase(db: AnimeDatabase, category: SyncCategory, scope: String, batch: AccountSyncBatch) {
        if (category == SyncCategory.SETTINGS) settings.erase(db) else library.erase(db, category, scope)
        playback.erase(db, category, scope, batch)
    }
}

internal class AccountSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        if (!Injekt.get<FirebaseAccountSyncPolicy>().available()) {
            logcat(LogPriority.WARN) { "AccountSyncWorker skipped: account sync unavailable for current profile/auth state" }
            return Result.success()
        }
        if (Injekt.get<YtieBehaviouralEngine>().hasActivePlayback()) {
            logcat(LogPriority.INFO) { "AccountSyncWorker deferred: active playback in progress" }
            return Result.retry()
        }
        val sync = Injekt.get<AccountSyncCoordinator>()
        val shouldRetry = sync.synchronize()
        if (shouldRetry) {
            logcat(LogPriority.WARN) { "AccountSyncWorker scheduling retry (failure=${sync.status.value.failure}, error=${sync.status.value.lastError})" }
        }
        return if (shouldRetry) Result.retry() else Result.success()
    }

    companion object {
        private const val PERIODIC = "AccountJournalPeriodic"
        private const val IMMEDIATE = "AccountJournalImmediate"
        private const val ERASE = "AccountJournalErase"

        fun configure(context: Context) {
            val options = Injekt.get<AccountSyncPreferences>()
            val workManager = context.workManager
            val available = Injekt.get<FirebaseAccountSyncPolicy>().available()
            if (available) enqueueErase(context) else workManager.cancelUniqueWork(ERASE)
            if (!options.enabled.get() || !available) {
                workManager.cancelUniqueWork(PERIODIC)
                workManager.cancelUniqueWork(IMMEDIATE)
                return
            }
            val work = PeriodicWorkRequestBuilder<AccountSyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints(options))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, work)
        }

        fun enqueue(context: Context, replace: Boolean = false) {
            val options = Injekt.get<AccountSyncPreferences>()
            if (!options.enabled.get() || !Injekt.get<FirebaseAccountSyncPolicy>().available()) return
            val work = OneTimeWorkRequestBuilder<AccountSyncWorker>()
                .setConstraints(constraints(options))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            context.workManager.enqueueUniqueWork(
                IMMEDIATE,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                work,
            )
        }

        fun enqueueErase(context: Context) {
            if (!Injekt.get<FirebaseAccountSyncPolicy>().available()) return
            val options = Injekt.get<AccountSyncPreferences>()
            val work = OneTimeWorkRequestBuilder<AccountSyncWorker>()
                .setConstraints(constraints(options))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            context.workManager.enqueueUniqueWork(ERASE, ExistingWorkPolicy.KEEP, work)
        }

        private fun constraints(options: AccountSyncPreferences): Constraints = Constraints.Builder()
            .setRequiredNetworkType(if (options.unmetered.get()) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
    }
}
