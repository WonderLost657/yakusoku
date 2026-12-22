package eu.kanade.tachiyomi.data.updater

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.ProgressListener
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.newCachelessCallWithProgress
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.storage.saveTo
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import logcat.LogPriority
import okhttp3.internal.http2.ErrorCode
import okhttp3.internal.http2.StreamResetException
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import uy.kohesive.injekt.injectLazy
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

class AppUpdateDownloadJob(private val context: Context, workerParams: WorkerParameters) :
    CoroutineWorker(context, workerParams) {

    private val notifier = AppUpdateNotifier(context)
    private val network: NetworkHelper by injectLazy()

    override suspend fun doWork(): Result {
        val url = inputData.getString(EXTRA_DOWNLOAD_URL)
        val title = inputData.getString(EXTRA_DOWNLOAD_TITLE) ?: context.stringResource(MR.strings.app_name)

        if (url.isNullOrEmpty()) {
            return Result.failure()
        }

        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            logcat(LogPriority.ERROR, e) { "Not allowed to run on foreground service" }
        }

        withIOContext {
            downloadApk(title, url)
        }

        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            Notifications.ID_APP_UPDATER,
            notifier.onDownloadStarted().build(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )
    }

    /**
     * Called to start downloading apk of new update
     *
     * @param url url location of file
     */
    private suspend fun downloadApk(title: String, url: String) {
        // Show notification download starting.
        notifier.onDownloadStarted(title)
        _downloadState.value = DownloadState(
            isDownloading = true,
            progress = 0,
            isIndeterminate = true,
            url = url,
        )

        val progressListener = object : ProgressListener {
            // Progress of the download
            var savedProgress = -1

            // Keep track of the last notification sent to avoid posting too many.
            var lastTick = 0L

            override fun update(bytesRead: Long, contentLength: Long, done: Boolean) {
                val currentTime = System.currentTimeMillis()
                if (contentLength <= 0L) {
                    if (currentTime - 200 > lastTick) {
                        lastTick = currentTime
                        _downloadState.value = DownloadState(
                            isDownloading = true,
                            progress = 0,
                            isIndeterminate = true,
                            url = url,
                        )
                    }
                    return
                }
                val progress = ((100f * bytesRead) / contentLength).toInt().coerceIn(0, 100)
                if (progress > savedProgress && (currentTime - 200 > lastTick || done)) {
                    savedProgress = progress
                    lastTick = currentTime
                    notifier.onProgressChange(progress)
                    _downloadState.value = DownloadState(
                        isDownloading = true,
                        progress = progress,
                        isIndeterminate = false,
                        url = url,
                    )
                }
            }
        }

        try {
            // Download the new update.
            val response = network.client.newCachelessCallWithProgress(GET(url), progressListener)
                .await()

            // File where the apk will be saved.
            val apkFile = File(context.externalCacheDir, "update.apk")

            if (response.isSuccessful) {
                response.body.source().saveTo(apkFile)
            } else {
                response.close()
                throw Exception("Unsuccessful response")
            }
            val apkUri = apkFile.getUriCompat(context)
            notifier.cancel()
            notifier.promptInstall(apkUri)
            _downloadState.value = DownloadState(
                isDownloading = false,
                progress = 100,
                isIndeterminate = false,
                url = url,
                downloadedApkUri = apkUri,
            )
        } catch (e: Exception) {
            val shouldCancel = e is CancellationException ||
                (e is StreamResetException && e.errorCode == ErrorCode.CANCEL)
            if (shouldCancel) {
                notifier.cancel()
                _downloadState.value = DownloadState()
            } else {
                notifier.onDownloadError(url)
                _downloadState.value = DownloadState(
                    isDownloading = false,
                    progress = 0,
                    url = url,
                    error = true,
                )
            }
        }
    }

    data class DownloadState(
        val isDownloading: Boolean = false,
        val progress: Int = 0,
        val isIndeterminate: Boolean = false,
        val url: String? = null,
        val downloadedApkUri: Uri? = null,
        val error: Boolean = false,
    )

    companion object {
        private const val TAG = "AppUpdateDownload"

        const val EXTRA_DOWNLOAD_URL = "DOWNLOAD_URL"
        const val EXTRA_DOWNLOAD_TITLE = "DOWNLOAD_TITLE"

        private val _downloadState = MutableStateFlow(DownloadState())
        val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

        fun start(context: Context, url: String, title: String? = null) {
            val constraints = Constraints(
                requiredNetworkType = NetworkType.CONNECTED,
            )

            _downloadState.value = DownloadState(
                isDownloading = true,
                progress = 0,
                isIndeterminate = true,
                url = url,
            )

            val request = OneTimeWorkRequestBuilder<AppUpdateDownloadJob>()
                .setConstraints(constraints)
                .addTag(TAG)
                .setInputData(
                    workDataOf(
                        EXTRA_DOWNLOAD_URL to url,
                        EXTRA_DOWNLOAD_TITLE to title,
                    ),
                )
                .build()

            context.workManager.enqueueUniqueWork(TAG, ExistingWorkPolicy.REPLACE, request)
        }

        fun stop(context: Context) {
            context.workManager.cancelUniqueWork(TAG)
            _downloadState.value = DownloadState()
        }

        fun resetState() {
            _downloadState.value = DownloadState()
        }
    }
}
