package eu.kanade.presentation.more

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import eu.kanade.presentation.more.updater.YakusokuUpdateScreen
import eu.kanade.presentation.theme.TachiyomiPreviewTheme

@Composable
fun NewUpdateScreen(
    versionName: String,
    changelogInfo: String,
    onOpenInBrowser: () -> Unit,
    onRejectUpdate: () -> Unit,
    onAcceptUpdate: () -> Unit,
    currentVersion: String = "",
    publishedAt: String? = null,
    hasApk: Boolean = true,
    onSkipVersion: () -> Unit = onRejectUpdate,
) {
    YakusokuUpdateScreen(
        currentVersion = currentVersion,
        targetVersion = versionName,
        changelogInfo = changelogInfo,
        publishedAt = publishedAt,
        hasApk = hasApk,
        onPrimaryAction = onAcceptUpdate,
        onOpenInBrowser = onOpenInBrowser,
        onLater = onRejectUpdate,
        onSkipVersion = onSkipVersion,
    )
}

@PreviewLightDark
@Composable
private fun NewUpdateScreenPreview() {
    TachiyomiPreviewTheme {
        NewUpdateScreen(
            currentVersion = "0.18.2.1",
            versionName = "v1.0.0",
            publishedAt = "2026-12-22T10:00:00Z",
            changelogInfo = """
                ## Highlights
                - Rewired in-app updater to Yakusoku releases

                ### Fixes
                - Better ABI selection and graceful 404 handling
            """.trimIndent(),
            onOpenInBrowser = {},
            onRejectUpdate = {},
            onAcceptUpdate = {},
        )
    }
}
