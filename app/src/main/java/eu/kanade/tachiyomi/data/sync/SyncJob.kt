package eu.kanade.tachiyomi.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.tachiyomi.util.system.workManager
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

class SyncJob(
    context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val syncManager = Injekt.get<SyncManager>()
            val result = syncManager.sync().getOrThrow()
            logcat(LogPriority.INFO) { "Sync completed with result: $result" }
            Result.success()
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Sync failed during background execution" }
            Result.retry()
        }
    }

    companion object {
        const val TAG = "SyncJob"
        const val WORK_NAME = "SyncJobPeriodic"
        const val WORK_NAME_ONCE = "SyncJobImmediate"

        fun setupTask(
            context: Context,
            workManager: WorkManager? = null,
            preferences: SyncPreferences? = null,
        ) {
            val prefs = preferences ?: try {
                Injekt.get<SyncPreferences>()
            } catch (e: Exception) {
                null
            }

            val isEnabled = prefs?.isSyncEnabled()?.get() ?: true
            val wm = workManager ?: try {
                context.workManager
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "WorkManager unavailable during SyncJob.setupTask" }
                return
            }

            if (isEnabled) {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val request = PeriodicWorkRequestBuilder<SyncJob>(
                    12, TimeUnit.HOURS,
                    30, TimeUnit.MINUTES,
                )
                    .addTag(TAG)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                    .build()

                wm.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            } else {
                wm.cancelUniqueWork(WORK_NAME)
            }
        }

        fun startNow(context: Context): Boolean {
            val wm = try {
                context.workManager
            } catch (e: Exception) {
                return false
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncJob>()
                .addTag(TAG)
                .setConstraints(constraints)
                .build()

            wm.enqueueUniqueWork(WORK_NAME_ONCE, ExistingWorkPolicy.REPLACE, request)
            return true
        }
    }
}
