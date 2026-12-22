package eu.kanade.tachiyomi.data.download.manga

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Legacy no-op worker kept so WorkManager can finish any previously scheduled download work
 * cleanly after download functionality was removed.
 */
class MangaDownloadJob(context: Context, workerParams: WorkerParameters) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        stop(applicationContext)
        return Result.success()
    }

    companion object {
        private const val TAG = "MangaDownloader"

        fun start(context: Context) {
            stop(context)
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context)
                .cancelUniqueWork(TAG)
        }

        fun isRunning(context: Context): Boolean = false

        fun isRunningFlow(context: Context): Flow<Boolean> = flowOf(false)
    }
}
