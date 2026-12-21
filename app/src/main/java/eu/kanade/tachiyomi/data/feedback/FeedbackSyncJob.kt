package eu.kanade.tachiyomi.data.feedback

import android.content.Context
import androidx.work.*
import eu.kanade.tachiyomi.util.system.workManager
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

class FeedbackSyncJob(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        val profile = Injekt.get<eu.kanade.tachiyomi.data.profile.LocalProfileStore>()
        if (!profile.isCurrent() || inputData.getLong(PROFILE_GENERATION, -1) != profile.active.generation) {
            logcat(LogPriority.WARN) { "FeedbackSyncJob skipped: stale profile generation" }
            return Result.success()
        }
        val ok = Injekt.get<FeedbackSyncEngine>().sync()
        if (!ok) {
            logcat(LogPriority.WARN) { "FeedbackSyncJob scheduling retry" }
        }
        return if (ok) Result.success() else Result.retry()
    }
    companion object {
        private const val PROFILE_GENERATION = "profile_generation"
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<FeedbackSyncJob>()
                .setInputData(workDataOf(PROFILE_GENERATION to Injekt.get<eu.kanade.tachiyomi.data.profile.LocalProfileStore>().active.generation))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
            context.workManager.enqueueUniqueWork("feedback_sync",ExistingWorkPolicy.REPLACE,request)
        }
        fun setup(context: Context) {
            val request = PeriodicWorkRequestBuilder<FeedbackSyncJob>(15,TimeUnit.MINUTES)
                .setInputData(workDataOf(PROFILE_GENERATION to Injekt.get<eu.kanade.tachiyomi.data.profile.LocalProfileStore>().active.generation))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            context.workManager.enqueueUniquePeriodicWork("feedback_periodic",ExistingPeriodicWorkPolicy.UPDATE,request)
        }
    }
}
