package eu.kanade.presentation.more.updater

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import mihon.core.designsystem.utils.recommendedContentMaxWidth

@Composable
fun YakusokuUpdateScreen(
    currentVersion: String,
    targetVersion: String,
    changelogInfo: String,
    publishedAt: String? = null,
    hasApk: Boolean = true,
    previewMode: Boolean = false,
    downloadState: YakusokuUpdateProgress = YakusokuUpdateProgress(),
    onPrimaryAction: () -> Unit,
    onCancelDownload: () -> Unit = {},
    onOpenInBrowser: () -> Unit,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val maxWidth = recommendedContentMaxWidth()
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onLater,
                    modifier = Modifier.sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = CinematicTokens.TextPrimary,
                    )
                }
                if (previewMode) {
                    Surface(
                        shape = shapes.pill,
                        color = colors.accent.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                        modifier = Modifier.padding(start = 4.dp),
                    ) {
                        Text(
                            text = "Preview mode",
                            style = CinematicTokens.LabelTagStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.accent,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(
                        horizontal = CinematicTokens.OuterMarginPhone,
                        vertical = 8.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (previewMode) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = shapes.card,
                        color = colors.surface,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                        shadowElevation = 0.dp,
                    ) {
                        Text(
                            text = "Simulated release preview. No network calls or APK downloads will occur.",
                            style = CinematicTokens.BodySmallStyle,
                            color = CinematicTokens.TextSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                YakusokuUpdateHeroCard(
                    currentVersion = currentVersion,
                    targetVersion = targetVersion,
                    publishedAt = publishedAt,
                )

                YakusokuWhatsNewCard(
                    changelogInfo = changelogInfo,
                )
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = colors.divider,
            )

            YakusokuUpdateFooter(
                hasApk = hasApk,
                downloadState = downloadState,
                onPrimaryAction = onPrimaryAction,
                onCancelDownload = onCancelDownload,
                onOpenInBrowser = onOpenInBrowser,
                onLater = onLater,
                onSkipVersion = onSkipVersion,
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
                ),
            )
        }
    }
}
