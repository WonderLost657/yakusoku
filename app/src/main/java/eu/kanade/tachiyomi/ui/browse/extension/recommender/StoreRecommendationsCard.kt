/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.browse.extension.recommender

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicSurface
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.browse.anime.extension.HubInstall
import eu.kanade.tachiyomi.ui.browse.anime.extension.formatExtensionDisplayName

@Immutable
sealed interface RecommendationActionState {
    data object Idle : RecommendationActionState
    data class Installing(val label: String? = null) : RecommendationActionState
    data object Installed : RecommendationActionState
    data object Incompatible : RecommendationActionState
}

@Composable
fun SuggestBestChip(
    hasRecommendations: Boolean,
    isScanning: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CinematicFilterChip(
        selected = hasRecommendations && !isScanning,
        onClick = onClick,
        label = when {
            isScanning -> "Scanning…"
            hasRecommendations -> "Rescan"
            else -> "Suggest best"
        },
        leadingIcon = Icons.Default.AutoAwesome,
        enabled = !isScanning,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StoreRecommendationsCard(
    title: String,
    scanningMessage: String,
    isScanning: Boolean,
    summary: String?,
    recommendations: List<RecommendedExtension>,
    actionStateFor: (String) -> RecommendationActionState,
    onInstall: (RecommendedExtension) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRescan: (() -> Unit)? = null,
    installEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    if (!isScanning && recommendations.isEmpty() && summary.isNullOrBlank()) return

    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes

    CinematicSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        backgroundColor = colors.surface,
        borderColor = colors.accent.copy(alpha = 0.35f),
        shape = shapes.card,
    ) {
        if (isScanning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicCircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = scanningMessage,
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextPrimary),
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onCancel,
                    color = colors.surface,
                    shape = shapes.small,
                    border = BorderStroke(1.dp, colors.divider),
                    modifier = Modifier.heightIn(min = CinematicTokens.ControlTouchTarget),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Cancel",
                            style = CinematicTokens.LabelMediumStyle.copy(
                                color = CinematicTokens.TextSecondary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = CinematicTokens.TitleMediumStyle.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CinematicTokens.TextPrimary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!summary.isNullOrBlank()) {
                            Text(
                                text = summary,
                                style = CinematicTokens.BodySmallStyle.copy(
                                    color = CinematicTokens.TextSecondary,
                                    fontFeatureSettings = "tnum",
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (onRescan != null) {
                        IconButton(
                            onClick = onRescan,
                            modifier = Modifier.sizeIn(
                                minWidth = CinematicTokens.ControlTouchTarget,
                                minHeight = CinematicTokens.ControlTouchTarget,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Rescan store",
                                tint = CinematicTokens.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.sizeIn(
                            minWidth = CinematicTokens.ControlTouchTarget,
                            minHeight = CinematicTokens.ControlTouchTarget,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss recommendations",
                            tint = CinematicTokens.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (recommendations.isNotEmpty()) {
                    HorizontalDivider(color = colors.divider)
                    recommendations.forEachIndexed { index, rec ->
                        RecommendationRow(
                            recommendation = rec,
                            actionState = actionStateFor(rec.candidate.pkgName),
                            installEnabled = installEnabled,
                            onInstall = { onInstall(rec) },
                        )
                        if (index < recommendations.lastIndex) {
                            HorizontalDivider(
                                color = colors.divider,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecommendationRow(
    recommendation: RecommendedExtension,
    actionState: RecommendationActionState,
    installEnabled: Boolean,
    onInstall: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val candidate = recommendation.candidate
    val displayName = formatExtensionDisplayName(candidate.name, candidate.pkgName)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtensionCandidateIcon(
            name = displayName,
            iconUrl = candidate.iconUrl,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = displayName,
                    style = CinematicTokens.AnimeTitleSmallStyle.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.TextPrimary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = candidate.lang.uppercase(),
                    style = CinematicTokens.LabelTagStyle.copy(
                        color = CinematicTokens.TextSecondary,
                        fontSize = 11.sp,
                    ),
                )
            }
            if (recommendation.reasons.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    recommendation.reasons.forEach { reason ->
                        ReasonPill(
                            text = reason,
                            isLive = reason.startsWith("Live"),
                            isQuality = isQualityReasonPill(reason),
                            isWarning = reason == "Challenge" ||
                                reason == "Unreachable" ||
                                reason == "Parked/error" ||
                                reason == "Redirect" ||
                                reason == "Past errors",
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        when (actionState) {
            RecommendationActionState.Installed -> Text(
                text = "Installed",
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = colors.accent,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            RecommendationActionState.Incompatible -> Text(
                text = "Incompatible",
                style = CinematicTokens.LabelMediumStyle.copy(color = CinematicTokens.Error),
            )
            is RecommendationActionState.Installing -> {
                if (actionState.label != null) {
                    Text(
                        text = actionState.label,
                        style = CinematicTokens.LabelMediumStyle.copy(color = colors.accent),
                    )
                } else {
                    HubInstall("Install", busy = true, enabled = false, install = {})
                }
            }
            RecommendationActionState.Idle -> HubInstall(
                label = "Install",
                busy = false,
                enabled = installEnabled,
                install = onInstall,
            )
        }
    }
}

@Composable
private fun ExtensionCandidateIcon(
    name: String,
    iconUrl: String,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    var loadFailed by remember(iconUrl) { mutableStateOf(iconUrl.isBlank()) }

    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(shapes.small)
            .background(colors.accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        if (loadFailed) {
            Text(
                text = name.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                style = CinematicTokens.TitleMediumStyle.copy(
                    color = colors.accent,
                    fontWeight = FontWeight.Bold,
                ),
            )
        } else {
            AsyncImage(
                model = iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier
                    .size(36.dp)
                    .clip(shapes.small),
            )
        }
    }
}

@Composable
private fun ReasonPill(
    text: String,
    isLive: Boolean,
    isQuality: Boolean,
    isWarning: Boolean,
) {
    val colors = CinematicTheme.colors
    val shapes = CinematicTheme.shapes
    val fgColor = when {
        isLive -> colors.accent
        isWarning -> CinematicTokens.Error
        isQuality -> CinematicTokens.TextPrimary
        else -> CinematicTokens.TextSecondary
    }
    val borderColor = when {
        isLive -> colors.accent.copy(alpha = 0.45f)
        isWarning -> CinematicTokens.Error.copy(alpha = 0.45f)
        isQuality -> colors.accent.copy(alpha = 0.28f)
        else -> colors.divider
    }
    val bgColor = when {
        isLive -> colors.accent.copy(alpha = 0.10f)
        isWarning -> CinematicTokens.Error.copy(alpha = 0.10f)
        isQuality -> colors.accent.copy(alpha = 0.06f)
        else -> colors.canvas
    }

    Surface(
        color = bgColor,
        shape = shapes.xSmall,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
    ) {
        Text(
            text = text,
            style = CinematicTokens.LabelTagStyle.copy(
                color = fgColor,
                fontSize = 11.sp,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun isQualityReasonPill(reason: String): Boolean =
    reason == "Clean HTTPS" ||
        reason == "HTTP/2" ||
        reason == "HTTP/3" ||
        reason == "HD" ||
        reason == "Low buffering" ||
        reason.endsWith("p history")

fun formatRecommendationSummary(results: List<RecommendedExtension>): String {
    if (results.isEmpty()) return "No compatible extensions found to recommend."
    val liveCount = results.count { it.probeStatus == ProbeStatus.LIVE }
    return when {
        results.all { it.probeStatus == ProbeStatus.SKIPPED } ->
            "Top ${results.size} by metadata (offline or Data Saver active)."
        liveCount > 0 ->
            "Top ${results.size} ranked by stability, quality & content ($liveCount live)."
        else ->
            "Top ${results.size} ranked by metadata and probe status."
    }
}
