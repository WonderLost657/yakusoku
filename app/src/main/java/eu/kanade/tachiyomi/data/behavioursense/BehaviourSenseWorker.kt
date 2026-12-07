package eu.kanade.tachiyomi.data.behavioursense

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

/**
 * Local-first background worker for incremental BehaviourSense inference & backfill.
 *
 * Strictly defers when MPV playback is active so player responsiveness is never affected.
 */
class BehaviourSenseWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withIOContext {
        val ytieEngine = runCatching { Injekt.get<YtieBehaviouralEngine>() }.getOrNull()
        if (ytieEngine?.hasActivePlayback() == true) {
            return@withIOContext Result.retry()
        }

        val pipeline = runCatching { Injekt.get<BehaviourSensePipeline>() }.getOrNull()
            ?: return@withIOContext Result.failure()

        try {
            pipeline.runIncrementalUpdate(forceRebuild = false)
            eu.kanade.tachiyomi.data.tastefusion.TasteFusionWorker.enqueue(
                context = applicationContext,
                delaySeconds = 0L,
                replace = true,
            )
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "BehaviourSenseWorker failed" }
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "ytie_behavioursense_incremental"

        fun enqueue(
            context: Context,
            delaySeconds: Long = 25L,
            replace: Boolean = false,
        ) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = OneTimeWorkRequestBuilder<BehaviourSenseWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .apply {
                    if (delaySeconds > 0L) {
                        setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                    }
                }
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
