package eu.kanade.tachiyomi.data.updater

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.util.system.updaterEnabled
import eu.kanade.tachiyomi.util.system.workManager
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

class AppUpdateJob(
    private val context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        if (!updaterEnabled) {
            return Result.success()
        }

        val autoCheckEnabled = runCatching {
            Injekt.get<BasePreferences>().autoCheckAppUpdates().get()
        }.getOrDefault(true)
        if (!autoCheckEnabled) {
            return Result.success()
        }

        return try {
            AppUpdateChecker().checkForUpdate(context, forceCheck = false, notify = true)
            Result.success()
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Periodic app update check failed" }
            Result.retry()
        }
    }

    companion object {
        const val TAG = "AppUpdateJob"
        const val WORK_NAME = "AppUpdateJob"
        const val CHECK_INTERVAL_HOURS = 24L

        fun setupTask(
            context: Context,
            enabled: Boolean? = null,
            workManager: WorkManager? = null,
            preferences: BasePreferences? = null,
        ) {
            if (!updaterEnabled) return

            val prefs = preferences ?: try {
                Injekt.get<BasePreferences>()
            } catch (e: Exception) {
                null
            }
            val isEnabled = enabled ?: prefs?.autoCheckAppUpdates()?.get() ?: true
            val wm = workManager ?: try {
                context.workManager
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "WorkManager unavailable during AppUpdateJob setupTask" }
                return
            }

            if (isEnabled) {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()

                val request = PeriodicWorkRequestBuilder<AppUpdateJob>(
                    CHECK_INTERVAL_HOURS,
                    TimeUnit.HOURS,
                )
                    .addTag(TAG)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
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
    }
}
