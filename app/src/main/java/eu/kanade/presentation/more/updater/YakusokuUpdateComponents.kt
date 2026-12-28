package eu.kanade.presentation.more.updater

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.halilibo.richtext.markdown.Markdown
import com.halilibo.richtext.ui.RichTextStyle
import com.halilibo.richtext.ui.material3.RichText
import com.halilibo.richtext.ui.string.RichTextStringStyle
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicPressScale
import eu.kanade.tachiyomi.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class YakusokuUpdateProgress(
    val isDownloading: Boolean = false,
    val progress: Int = 0,
    val isIndeterminate: Boolean = false,
    val isReadyToInstall: Boolean = false,
    val hasError: Boolean = false,
)

internal fun formatDisplayVersion(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    return when {
        trimmed.startsWith("v", ignoreCase = true) -> "v${trimmed.substring(1)}"
        trimmed.startsWith("r", ignoreCase = true) &&
            trimmed.substring(1).all {
                it.isDigit()
            } -> "r${trimmed.substring(1)}"
        else -> "v$trimmed"
    }
}

internal fun formatVersionTransition(currentVersion: String, targetVersion: String): String {
    val target = formatDisplayVersion(targetVersion)
    val current = formatDisplayVersion(currentVersion)
    return if (current.isNotBlank() && target.isNotBlank()) {
        "$current \u2192 $target"
    } else {
        target.ifBlank { current }
    }
}

@Volatile
private var cachedReleaseDateFormat: Triple<Locale, ZoneId, DateTimeFormatter>? = null

private fun releaseDateFormatter(): DateTimeFormatter {
    val locale = Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val cached = cachedReleaseDateFormat
    if (cached != null && cached.first == locale && cached.second == zone) {
        return cached.third
    }
    return DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
        .withZone(zone)
        .also { cachedReleaseDateFormat = Triple(locale, zone, it) }
}

internal fun formatReleaseDate(isoTimestamp: String?): String? {
    val raw = isoTimestamp?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return runCatching {
        val instant = Instant.parse(raw)
        "Released ${releaseDateFormatter().format(instant)}"
    }.getOrNull()
}

@Composable
fun YakusokuUpdateHeroCard(
    currentVersion: String,
    targetVersion: String,
    publishedAt: String?,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val transitionText = remember(currentVersion, targetVersion) {
        formatVersionTransition(currentVersion, targetVersion)
    }
    val dateText = remember(publishedAt) {
        formatReleaseDate(publishedAt)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.groupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .background(
                            color = colors.accent.copy(alpha = 0.14f),
                            shape = shapes.medium,
                        )
                        .clip(shapes.medium),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.matchParentSize(),
                        color = colors.accent.copy(alpha = 0.0f),
                        shape = shapes.medium,
                        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                    ) {}
                    Icon(
                        painter = painterResource(R.drawable.yakusoku_home_mark),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "YAKUSOKU",
                        style = CinematicTokens.OverlineStyle,
                        color = colors.accent,
                        maxLines = 1,
                    )
                    Text(
                        text = "Update Available",
                        style = CinematicTokens.HeadlineMediumStyle.copy(
                            fontSize = 24.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = CinematicTokens.TextPrimary,
                        maxLines = 2,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = shapes.pill,
                    color = colors.accent.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.28f)),
                ) {
                    Text(
                        text = transitionText,
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = colors.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                if (dateText != null) {
                    Text(
                        text = dateText,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun YakusokuWhatsNewCard(
    changelogInfo: String,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val cleanedNotes = remember(changelogInfo) {
        changelogInfo
            .replace("""---(\R|.)*Checksums(\R|.)*""".toRegex(), "")
            .trim()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.groupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "WHAT'S NEW",
                style = CinematicTokens.OverlineStyle,
                color = colors.accent,
                maxLines = 1,
            )

            if (cleanedNotes.isBlank()) {
                Text(
                    text = "No release notes provided for this version.",
                    style = CinematicTokens.BodyLargeStyle.copy(lineHeight = 22.sp),
                    color = CinematicTokens.TextSecondary,
                )
            } else {
                ProvideTextStyle(
                    value = CinematicTokens.BodyMediumStyle.copy(
                        lineHeight = 22.sp,
                        color = CinematicTokens.TextPrimary,
                    ),
                ) {
                    RichText(
                        modifier = Modifier.fillMaxWidth(),
                        style = RichTextStyle(
                            stringStyle = RichTextStringStyle(
                                linkStyle = SpanStyle(color = colors.accent),
                            ),
                        ),
                    ) {
                        Markdown(content = cleanedNotes)
                    }
                }
            }
        }
    }
}

@Composable
fun YakusokuUpdateFooter(
    hasApk: Boolean,
    downloadState: YakusokuUpdateProgress,
    onPrimaryAction: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenInBrowser: () -> Unit,
    onLater: () -> Unit,
    onSkipVersion: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val motionEnabled = cinematicMotionEnabled()
    val primaryInteraction = remember { MutableInteractionSource() }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.canvas,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = CinematicTokens.OuterMarginPhone,
                    vertical = 12.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (downloadState.isDownloading) {
                val targetFraction = (downloadState.progress.coerceIn(0, 100)) / 100f
                val animatedFraction by animateFloatAsState(
                    targetValue = targetFraction,
                    animationSpec = if (motionEnabled) tween(durationMillis = 180) else snap(),
                    label = "update_download_progress",
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = shapes.groupedSurface,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = if (downloadState.isIndeterminate) {
                                    "Downloading update..."
                                } else {
                                    "Downloading... ${downloadState.progress.coerceIn(0, 100)}%"
                                },
                                style = CinematicTokens.LabelLargeStyle.copy(
                                    fontFeatureSettings = "tnum",
                                ),
                                color = CinematicTokens.TextPrimary,
                            )
                            IconButton(
                                onClick = onCancelDownload,
                                modifier = Modifier.size(CinematicTokens.ControlTouchTarget),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Cancel download",
                                    tint = CinematicTokens.TextSecondary,
                                )
                            }
                        }

                        if (downloadState.isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(shapes.pill),
                                color = colors.accent,
                                trackColor = colors.surfaceContainerHighest,
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(shapes.pill)
                                    .background(colors.surfaceContainerHighest),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(animatedFraction)
                                        .fillMaxHeight()
                                        .clip(shapes.pill)
                                        .background(colors.accent),
                                )
                            }
                        }
                    }
                }
            } else {
                if (downloadState.hasError) {
                    Text(
                        text = "Download failed. Tap below to try again.",
                        style = CinematicTokens.BodySmallStyle,
                        color = colors.accent,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                val ctaLabel = when {
                    downloadState.isReadyToInstall -> "Install Update"
                    hasApk -> "Download & Install"
                    else -> "Open on GitHub"
                }
                val ctaIcon = when {
                    downloadState.isReadyToInstall -> Icons.Outlined.InstallMobile
                    hasApk -> Icons.Outlined.Download
                    else -> Icons.AutoMirrored.Outlined.OpenInNew
                }

                Button(
                    onClick = onPrimaryAction,
                    interactionSource = primaryInteraction,
                    shape = shapes.button,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = CinematicTokens.ControlTouchTarget)
                        .cinematicPressScale(primaryInteraction),
                ) {
                    Icon(
                        imageVector = ctaIcon,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = ctaLabel,
                        style = CinematicTokens.ButtonStyle.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecondaryFooterAction(
                    text = "View on GitHub",
                    onClick = onOpenInBrowser,
                )
                SecondaryFooterAction(
                    text = "Later",
                    onClick = onLater,
                )
                SecondaryFooterAction(
                    text = "Skip this version",
                    onClick = onSkipVersion,
                )
            }
        }
    }
}

@Composable
private fun SecondaryFooterAction(
    text: String,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        interactionSource = interactionSource,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        modifier = Modifier
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .widthIn(min = CinematicTokens.ControlTouchTarget)
            .cinematicPressScale(interactionSource),
    ) {
        Text(
            text = text,
            style = CinematicTokens.LabelMediumStyle.copy(fontWeight = FontWeight.Medium),
            color = CinematicTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun YakusokuUpdateBanner(
    versionName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val displayVersion = remember(versionName) { formatDisplayVersion(versionName) }

    Surface(
        shape = shapes.groupedSurface,
        color = colors.accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.30f)),
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .cinematicCardAction(
                label = "Update available $displayVersion",
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(colors.accent.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.yakusoku_home_mark),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Update available",
                    style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = CinematicTokens.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = "$displayVersion is ready to review",
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
