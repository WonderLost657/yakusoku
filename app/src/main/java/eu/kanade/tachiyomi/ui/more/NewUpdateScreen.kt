package eu.kanade.tachiyomi.ui.more

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.updater.YakusokuUpdateProgress
import eu.kanade.presentation.more.updater.YakusokuUpdateScreen
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloadJob
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NewUpdateScreen(
    private val versionName: String,
    private val changelogInfo: String,
    private val releaseLink: String,
    private val downloadLink: String,
    private val publishedAt: String? = null,
    private val previewMode: Boolean = false,
    private val currentVersionOverride: String? = null,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val motionEnabled = cinematicMotionEnabled()
        val downloadState by AppUpdateDownloadJob.downloadState.collectAsState()
        var previewProgress by remember { mutableStateOf(YakusokuUpdateProgress()) }
        var previewJob by remember { mutableStateOf<Job?>(null) }

        val hasApk = previewMode || downloadLink.isNotBlank()
        val matchingDownload = !previewMode && downloadState.url == downloadLink && downloadLink.isNotBlank()
        val effectiveProgress = when {
            previewMode -> previewProgress
            matchingDownload -> YakusokuUpdateProgress(
                isDownloading = downloadState.isDownloading,
                progress = downloadState.progress,
                isIndeterminate = downloadState.isIndeterminate,
                isReadyToInstall = downloadState.downloadedApkUri != null,
                hasError = downloadState.error,
            )
            else -> YakusokuUpdateProgress()
        }

        YakusokuUpdateScreen(
            currentVersion = currentVersionOverride ?: BuildConfig.VERSION_NAME,
            targetVersion = versionName,
            changelogInfo = changelogInfo,
            publishedAt = publishedAt,
            hasApk = hasApk,
            previewMode = previewMode,
            downloadState = effectiveProgress,
            onPrimaryAction = {
                if (previewMode) {
                    if (previewProgress.isReadyToInstall) {
                        context.toast("Preview mode: installation disabled")
                    } else if (!previewProgress.isDownloading) {
                        previewJob?.cancel()
                        if (!motionEnabled) {
                            previewProgress = YakusokuUpdateProgress(isReadyToInstall = true, progress = 100)
                        } else {
                            previewJob = scope.launch {
                                for (step in listOf(12, 34, 58, 81, 100)) {
                                    previewProgress = YakusokuUpdateProgress(isDownloading = true, progress = step)
                                    delay(220L)
                                }
                                previewProgress = YakusokuUpdateProgress(isReadyToInstall = true, progress = 100)
                            }
                        }
                    }
                    return@YakusokuUpdateScreen
                }
                val readyUri = downloadState.downloadedApkUri?.takeIf { matchingDownload }
                when {
                    readyUri != null -> {
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(readyUri, "application/vnd.android.package-archive")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                        }
                        runCatching { context.startActivity(installIntent) }
                    }
                    hasApk -> {
                        AppUpdateDownloadJob.start(
                            context = context,
                            url = downloadLink,
                            title = "Yakusoku $versionName",
                        )
                    }
                    else -> {
                        context.openInBrowser(releaseLink)
                    }
                }
            },
            onCancelDownload = {
                if (previewMode) {
                    previewJob?.cancel()
                    previewJob = null
                    previewProgress = YakusokuUpdateProgress()
                } else {
                    AppUpdateDownloadJob.stop(context)
                }
            },
            onOpenInBrowser = {
                if (previewMode) {
                    context.toast("Preview mode: GitHub link skipped")
                } else {
                    context.openInBrowser(releaseLink)
                }
            },
            onLater = {
                previewJob?.cancel()
                navigator.pop()
            },
            onSkipVersion = {
                previewJob?.cancel()
                if (!previewMode) {
                    AppUpdateChecker().skipVersion(versionName)
                }
                navigator.pop()
            },
        )
    }
}
