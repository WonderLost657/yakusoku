package eu.kanade.tachiyomi.data.feedback

import android.content.Context
import androidx.work.*
import eu.kanade.tachiyomi.util.system.workManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.concurrent.TimeUnit

class FeedbackSyncJob(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = if (Injekt.get<FeedbackSyncEngine>().sync()) Result.success() else Result.retry()
    companion object {
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<FeedbackSyncJob>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
            context.workManager.enqueueUniqueWork("feedback_sync",ExistingWorkPolicy.REPLACE,request)
        }
        fun setup(context: Context) {
            val request = PeriodicWorkRequestBuilder<FeedbackSyncJob>(15,TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            context.workManager.enqueueUniquePeriodicWork("feedback_periodic",ExistingPeriodicWorkPolicy.KEEP,request)
        }
    }
}
