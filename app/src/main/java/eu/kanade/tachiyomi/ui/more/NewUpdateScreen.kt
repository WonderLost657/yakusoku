package eu.kanade.tachiyomi.ui.more

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.more.updater.YakusokuUpdateProgress
import eu.kanade.presentation.more.updater.YakusokuUpdateScreen
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.data.updater.AppUpdateDownloadJob
import eu.kanade.tachiyomi.util.system.openInBrowser

class NewUpdateScreen(
    private val versionName: String,
    private val changelogInfo: String,
    private val releaseLink: String,
    private val downloadLink: String,
    private val publishedAt: String? = null,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val downloadState by AppUpdateDownloadJob.downloadState.collectAsState()
        val hasApk = downloadLink.isNotBlank()
        val matchingDownload = downloadState.url == downloadLink && downloadLink.isNotBlank()

        YakusokuUpdateScreen(
            currentVersion = BuildConfig.VERSION_NAME,
            targetVersion = versionName,
            changelogInfo = changelogInfo,
            publishedAt = publishedAt,
            hasApk = hasApk,
            downloadState = if (matchingDownload) {
                YakusokuUpdateProgress(
                    isDownloading = downloadState.isDownloading,
                    progress = downloadState.progress,
                    isIndeterminate = downloadState.isIndeterminate,
                    isReadyToInstall = downloadState.downloadedApkUri != null,
                    hasError = downloadState.error,
                )
            } else {
                YakusokuUpdateProgress()
            },
            onPrimaryAction = {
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
                AppUpdateDownloadJob.stop(context)
            },
            onOpenInBrowser = { context.openInBrowser(releaseLink) },
            onLater = navigator::pop,
            onSkipVersion = {
                AppUpdateChecker().skipVersion(versionName)
                navigator.pop()
            },
        )
    }
}
