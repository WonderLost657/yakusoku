package eu.kanade.tachiyomi.data.contentsense

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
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
 * Background worker for incremental, cache-aware ContentSense enrichment.
 *
 * Defers when MPV playback is active so viewing responsiveness is never degraded.
 */
class ContentEnrichmentWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withIOContext {
        val ytieEngine = runCatching { Injekt.get<YtieBehaviouralEngine>() }.getOrNull()
        if (ytieEngine?.hasActivePlayback() == true) {
            return@withIOContext Result.retry()
        }

        val pipeline = runCatching { Injekt.get<ContentEnrichmentPipeline>() }.getOrNull()
            ?: return@withIOContext Result.failure()

        try {
            val report = pipeline.runPrioritizedEnrichment(maxItems = 25, allowNetwork = true)
            if (report.enrichedCount > 0) {
                runCatching {
                    eu.kanade.tachiyomi.data.behavioursense.BehaviourSenseWorker.enqueue(
                        context = applicationContext,
                        delaySeconds = 0L,
                        replace = true,
                    )
                }
            }
            if (report.rateLimitHits > 0 && report.enrichedCount == 0) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "ContentEnrichmentWorker failed" }
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "ytie_contentsense_enrichment"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = OneTimeWorkRequestBuilder<ContentEnrichmentWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .setInitialDelay(15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}
