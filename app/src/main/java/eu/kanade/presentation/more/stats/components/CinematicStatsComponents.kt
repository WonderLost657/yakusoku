package eu.kanade.presentation.more.stats.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.more.stats.data.StatsData
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicAction
import eu.kanade.presentation.theme.cinematicMotionEnabled
import kotlinx.collections.immutable.ImmutableList

private val PillShape = RoundedCornerShape(999.dp)
private val HeroBorderColor = CinematicTokens.AccentGold.copy(alpha = 0.28f)
private val BreakdownCompletedColor = CinematicTokens.AccentGold
private val BreakdownInProgressColor = CinematicTokens.Info
private val BreakdownNotStartedColor = CinematicTokens.SurfaceContainerHighest

@Immutable
data class StatsSubMetric(
    val value: String,
    val label: String,
)

@Immutable
data class StatsKpiItem(
    val icon: ImageVector,
    val value: String,
    val label: String,
)

/**
 * Pill-style Anime | Manga segmented switcher adhering to Cinematic Noir styling,
 * 48.dp minimum touch target, and reduced-motion settings.
 */
@Composable
fun StatsMediaSwitcher(
    selectedIsManga: Boolean,
    onSelect: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = cinematicMotionEnabled()
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = PillShape,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SwitcherPill(
                label = "Anime",
                isSelected = !selectedIsManga,
                motionEnabled = motionEnabled,
                onClick = { onSelect(false) },
                modifier = Modifier.weight(1f),
            )
            SwitcherPill(
                label = "Manga",
                isSelected = selectedIsManga,
                motionEnabled = motionEnabled,
                onClick = { onSelect(true) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SwitcherPill(
    label: String,
    isSelected: Boolean,
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backgroundColor by animateColorAsState(
        targetValue = if (isSelected) CinematicTokens.AccentGold else Color.Transparent,
        animationSpec = if (motionEnabled) {
            tween(durationMillis = CinematicTokens.DurationTabMs, easing = CinematicTokens.EasingDecelerate)
        } else {
            snap()
        },
        label = "statsSwitcherBg",
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) CinematicTokens.OnAccent else CinematicTokens.TextSecondary,
        animationSpec = if (motionEnabled) {
            tween(durationMillis = CinematicTokens.DurationSelectionMs, easing = CinematicTokens.EasingDecelerate)
        } else {
            snap()
        },
        label = "statsSwitcherText",
    )

    Box(
        modifier = modifier
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .clip(PillShape)
            .background(backgroundColor)
            .selectable(
                selected = isSelected,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { selected = isSelected }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = CinematicTokens.LabelLargeStyle.copy(
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Primary Cinematic Noir hero summary card with subtle champagne-gold hairline border.
 */
@Composable
fun StatsHeroCard(
    eyebrow: String,
    headlineValue: String,
    headlineCaption: String,
    subMetrics: List<StatsSubMetric>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, HeroBorderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = eyebrow.uppercase(),
                    style = CinematicTokens.OverlineStyle,
                    color = CinematicTokens.AccentGold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = headlineValue,
                    style = CinematicTokens.DisplayHeroStyle.copy(
                        fontSize = 38.sp,
                        lineHeight = 44.sp,
                        fontFeatureSettings = "tnum",
                    ),
                    color = CinematicTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = headlineCaption,
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (subMetrics.isNotEmpty()) {
                HorizontalDivider(color = CinematicTokens.Divider)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    subMetrics.forEach { metric ->
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = metric.value,
                                style = CinematicTokens.AnimeTitleMediumStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = CinematicTokens.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.label,
                                style = CinematicTokens.MetadataStyle,
                                color = CinematicTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Symmetric 2x2 Bento KPI grid displaying core library metrics with tabular numerals.
 */
@Composable
fun StatsBentoGrid(
    items: List<StatsKpiItem>,
    modifier: Modifier = Modifier,
) {
    val rows = items.chunked(2)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CinematicTokens.GridGutterCompact),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CinematicTokens.GridGutterCompact),
            ) {
                rowItems.forEach { item ->
                    StatsBentoCard(
                        item = item,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatsBentoCard(
    item: StatsKpiItem,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(CinematicTokens.CompactIconSurface)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CinematicTokens.CoralContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = CinematicTokens.AccentGold,
                    modifier = Modifier.size(CinematicTokens.CompactIcon),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.value,
                    style = CinematicTokens.NumericStyle.copy(
                        fontSize = 26.sp,
                        lineHeight = 32.sp,
                    ),
                    color = CinematicTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.label,
                    style = CinematicTokens.MetadataStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Completion progress bar + segmented library breakdown bar with compact 2-column legend.
 */
@Composable
fun StatsBreakdownCard(
    title: String,
    progressLabel: String,
    progressCounts: String,
    progressFraction: Float,
    progressPercent: Int,
    buckets: ImmutableList<StatsData.BreakdownBucket>,
    downloadedCountText: String?,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = cinematicMotionEnabled()
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = if (motionEnabled) {
            tween(durationMillis = CinematicTokens.DurationChartAppearanceMs + 140, easing = CinematicTokens.EasingDecelerate)
        } else {
            snap()
        },
        label = "statsCompletionProgress",
    )

    StatsSurfaceCard(title = title, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = progressLabel,
                        style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = CinematicTokens.TextPrimary,
                    )
                    Text(
                        text = "$progressPercent%",
                        style = CinematicTokens.AnimeTitleMediumStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = CinematicTokens.AccentGoldText,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(PillShape)
                        .background(CinematicTokens.Divider),
                ) {
                    if (animatedProgress > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(animatedProgress)
                                .clip(PillShape)
                                .background(CinematicTokens.AccentGold),
                        )
                    }
                }

                Text(
                    text = progressCounts,
                    style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
                    color = CinematicTokens.TextSecondary,
                )
            }

            if (buckets.isNotEmpty()) {
                HorizontalDivider(color = CinematicTokens.Divider)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Library status",
                        style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = CinematicTokens.TextPrimary,
                    )

                    // Segmented horizontal distribution bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(PillShape)
                            .background(CinematicTokens.Divider),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        buckets.forEach { bucket ->
                            if (bucket.fraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(bucket.fraction)
                                        .fillMaxHeight()
                                        .background(bucketColor(bucket.kind)),
                                )
                            }
                        }
                    }

                    // Compact 2-column legend (including Downloaded when available)
                    val legendItems = buildList {
                        buckets.forEach { bucket ->
                            add(Triple(bucketColor(bucket.kind), bucket.label, bucket.count.toString()))
                        }
                        if (downloadedCountText != null) {
                            add(Triple(CinematicTokens.Success, "Downloaded", downloadedCountText))
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        legendItems.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                pair.forEach { (dotColor, label, count) ->
                                    LegendRow(
                                        dotColor = dotColor,
                                        label = label,
                                        count = count,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun bucketColor(kind: StatsData.BreakdownKind): Color = when (kind) {
    StatsData.BreakdownKind.COMPLETED -> BreakdownCompletedColor
    StatsData.BreakdownKind.IN_PROGRESS -> BreakdownInProgressColor
    StatsData.BreakdownKind.NOT_STARTED -> BreakdownNotStartedColor
}

@Composable
private fun LegendRow(
    dotColor: Color,
    label: String,
    count: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            style = CinematicTokens.MetadataStyle,
            color = CinematicTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count,
            style = CinematicTokens.MetadataStyle.copy(
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = CinematicTokens.TextPrimary,
            maxLines = 1,
        )
    }
}

/**
 * Top genres ranked bar chart card (top 5–6). Caller should omit when [genres] is empty.
 */
@Composable
fun StatsTopGenresCard(
    genres: ImmutableList<StatsData.GenreStat>,
    modifier: Modifier = Modifier,
) {
    if (genres.isEmpty()) return
    val motionEnabled = cinematicMotionEnabled()

    StatsSurfaceCard(title = "Top Genres", modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            genres.forEachIndexed { index, genre ->
                val barFraction by animateFloatAsState(
                    targetValue = genre.fraction.coerceIn(0f, 1f),
                    animationSpec = if (motionEnabled) {
                        tween(
                            durationMillis = CinematicTokens.DurationChartAppearanceMs + (index * 30),
                            easing = CinematicTokens.EasingDecelerate,
                        )
                    } else {
                        snap()
                    },
                    label = "genreBar_$index",
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = genre.name,
                            style = CinematicTokens.BodyMediumStyle.copy(
                                fontWeight = if (index == 0) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = CinematicTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = genre.count.toString(),
                            style = CinematicTokens.MetadataStyle.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (index == 0) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(PillShape)
                            .background(CinematicTokens.Divider),
                    ) {
                        if (barFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barFraction)
                                    .clip(PillShape)
                                    .background(
                                        if (index == 0) {
                                            CinematicTokens.AccentGold
                                        } else {
                                            CinematicTokens.AccentGold.copy(alpha = (0.78f - index * 0.1f).coerceAtLeast(0.32f))
                                        },
                                    ),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact tracking overview card shown only when user has tracked titles.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsTrackingCard(
    trackers: StatsData.Trackers,
    modifier: Modifier = Modifier,
) {
    if (trackers.trackedTitleCount <= 0) return

    StatsSurfaceCard(title = "Tracking Overview", modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = trackers.trackedTitleCount.toString(),
                        style = CinematicTokens.NumericStyle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                        color = CinematicTokens.TextPrimary,
                    )
                    Text(
                        text = "Tracked Titles",
                        style = CinematicTokens.MetadataStyle,
                        color = CinematicTokens.TextSecondary,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (trackers.formattedMeanScore == "—") "—" else "${trackers.formattedMeanScore} / 10",
                        style = CinematicTokens.NumericStyle.copy(fontSize = 24.sp, lineHeight = 30.sp),
                        color = CinematicTokens.AccentGoldText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Global Mean Score",
                        style = CinematicTokens.MetadataStyle,
                        color = CinematicTokens.TextSecondary,
                    )
                }
            }

            if (trackers.trackerNames.isNotEmpty()) {
                HorizontalDivider(color = CinematicTokens.Divider)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    trackers.trackerNames.forEach { trackerName ->
                        Surface(
                            color = CinematicTokens.ElevatedGraphite,
                            shape = PillShape,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Sync,
                                    contentDescription = null,
                                    tint = CinematicTokens.AccentGold,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = trackerName,
                                    style = CinematicTokens.LabelMediumStyle,
                                    color = CinematicTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Refined action link row (e.g., to open detailed Viewing Intelligence analytics).
 */
@Composable
fun StatsActionRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = CinematicTokens.SettingsRowMinHeight)
            .clip(CinematicTokens.ShapeGroupedSurface)
            .cinematicAction(onClick = onClick),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(CinematicTokens.CompactIconSurface)
                    .clip(RoundedCornerShape(10.dp))
                    .background(CinematicTokens.ElevatedGraphite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoGraph,
                    contentDescription = null,
                    tint = CinematicTokens.AccentGold,
                    modifier = Modifier.size(CinematicTokens.CompactIcon),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = CinematicTokens.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = CinematicTokens.MetadataStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = CinematicTokens.TextSecondary,
            )
        }
    }
}

/**
 * Refined Cinematic Noir empty-state card shown when library has 0 titles.
 */
@Composable
fun StatsEmptyStateCard(
    title: String,
    message: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, HeroBorderColor),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(CinematicTokens.CoralContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = CinematicTokens.AccentGold,
                    modifier = Modifier.size(26.dp),
                )
            }
            Text(
                text = title,
                style = CinematicTokens.HeadlineMediumStyle,
                color = CinematicTokens.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = message,
                style = CinematicTokens.BodyMediumStyle,
                color = CinematicTokens.TextSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Clean Noir skeleton matching the hero card, 2x2 KPI grid, and breakdown card.
 */
@Composable
fun StatsLoadingSkeleton(
    paddingValues: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val blockColor = CinematicTokens.ElevatedSurface
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = paddingValues,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        userScrollEnabled = false,
    ) {
        item(key = "skeleton_hero", contentType = "skeleton") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CinematicTokens.Surface,
                shape = CinematicTokens.ShapeGroupedSurface,
                border = BorderStroke(1.dp, CinematicTokens.Divider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SkeletonBar(widthFraction = 0.28f, heightDp = 12, color = blockColor)
                    SkeletonBar(widthFraction = 0.54f, heightDp = 36, color = blockColor)
                    SkeletonBar(widthFraction = 0.42f, heightDp = 14, color = blockColor)
                    HorizontalDivider(color = CinematicTokens.Divider)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(3) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                SkeletonBar(widthFraction = 0.6f, heightDp = 18, color = blockColor)
                                SkeletonBar(widthFraction = 0.8f, heightDp = 12, color = blockColor)
                            }
                        }
                    }
                }
            }
        }
        item(key = "skeleton_grid", contentType = "skeleton") {
            Column(verticalArrangement = Arrangement.spacedBy(CinematicTokens.GridGutterCompact)) {
                repeat(2) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CinematicTokens.GridGutterCompact),
                    ) {
                        repeat(2) {
                            Surface(
                                modifier = Modifier.weight(1f),
                                color = CinematicTokens.Surface,
                                shape = CinematicTokens.ShapeGroupedSurface,
                                border = BorderStroke(1.dp, CinematicTokens.Divider),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(CinematicTokens.CompactIconSurface)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(blockColor),
                                    )
                                    SkeletonBar(widthFraction = 0.45f, heightDp = 24, color = blockColor)
                                    SkeletonBar(widthFraction = 0.65f, heightDp = 12, color = blockColor)
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "skeleton_breakdown", contentType = "skeleton") {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = CinematicTokens.Surface,
                shape = CinematicTokens.ShapeGroupedSurface,
                border = BorderStroke(1.dp, CinematicTokens.Divider),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SkeletonBar(widthFraction = 0.35f, heightDp = 14, color = blockColor)
                    SkeletonBar(widthFraction = 1f, heightDp = 8, color = blockColor)
                    SkeletonBar(widthFraction = 0.55f, heightDp = 12, color = blockColor)
                }
            }
        }
    }
}

@Composable
private fun SkeletonBar(
    widthFraction: Float,
    heightDp: Int,
    color: Color,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .height(heightDp.dp)
            .clip(PillShape)
            .background(color),
    )
}

@Composable
private fun StatsSurfaceCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = CinematicTokens.OverlineStyle,
            color = CinematicTokens.TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = CinematicTokens.Surface,
            shape = CinematicTokens.ShapeGroupedSurface,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                content()
            }
        }
    }
}
