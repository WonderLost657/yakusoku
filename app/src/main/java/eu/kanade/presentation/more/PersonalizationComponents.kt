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

package eu.kanade.presentation.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.ui.player.PreferredAudioLanguage
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val TasteCardGoldBorder = CinematicTokens.AccentGold.copy(alpha = 0.28f)
private val StatusPillShape = RoundedCornerShape(999.dp)
private val GoldTintBorder = CinematicTokens.AccentGold.copy(alpha = 0.35f)
private val DangerBorder = CinematicTokens.Error.copy(alpha = 0.25f)

@Immutable
internal data class TasteOverviewState(
    val title: String,
    val isActive: Boolean,
    val likedCount: Int = 0,
    val dislikedCount: Int = 0,
    val topGenres: ImmutableList<String> = persistentListOf(),
)

/**
 * Cinematic Noir "Your Taste" overview card matching the Statistics Hero surface treatment.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TasteOverviewCard(
    state: TasteOverviewState,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, if (state.isActive) TasteCardGoldBorder else CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "YOUR TASTE",
                        style = CinematicTokens.OverlineStyle,
                        color = CinematicTokens.AccentGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.title,
                        style = CinematicTokens.SectionHeadingStyle,
                        color = CinematicTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TasteStatusBadge(isActive = state.isActive)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TasteCountMetric(
                    label = "Liked",
                    count = state.likedCount,
                    modifier = Modifier.weight(1f),
                )
                TasteCountMetric(
                    label = "Disliked",
                    count = state.dislikedCount,
                    modifier = Modifier.weight(1f),
                )
            }

            HorizontalDivider(color = CinematicTokens.Divider)

            if (state.topGenres.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.topGenres.take(5).forEach { tag ->
                        TasteTagChip(label = tag)
                    }
                }
            } else {
                Text(
                    text = "Like or dislike titles as you browse to shape your recommendations.",
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun TasteStatusBadge(isActive: Boolean) {
    Surface(
        color = if (isActive) CinematicTokens.CoralContainer else CinematicTokens.ElevatedGraphite,
        shape = StatusPillShape,
        border = BorderStroke(1.dp, if (isActive) GoldTintBorder else CinematicTokens.Divider),
    ) {
        Text(
            text = if (isActive) "Active" else "Off",
            style = CinematicTokens.LabelMediumStyle.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (isActive) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun TasteCountMetric(
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = CinematicTokens.ElevatedGraphite,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = count.toString(),
                style = CinematicTokens.NumericStyle.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontFeatureSettings = "tnum",
                ),
                color = CinematicTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = CinematicTokens.MetadataStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TasteTagChip(label: String) {
    Surface(
        color = CinematicTokens.CoralContainer,
        shape = StatusPillShape,
        border = BorderStroke(1.dp, GoldTintBorder),
    ) {
        Text(
            text = label,
            style = CinematicTokens.LabelMediumStyle.copy(fontWeight = FontWeight.Medium),
            color = CinematicTokens.AccentGoldText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * Rounded Noir card grouping plain-English toggles and a quiet privacy/sync note.
 */
@Composable
internal fun ControlsGroupCard(
    privacyNote: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
            HorizontalDivider(
                color = CinematicTokens.Divider,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = CinematicTokens.TextSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = privacyNote,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun CardSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = CinematicTokens.AnimeTitleSmallStyle.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
                color = if (enabled) CinematicTokens.TextPrimary else CinematicTokens.TextSecondary,
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle,
                color = if (enabled) {
                    CinematicTokens.TextSecondary
                } else {
                    CinematicTokens.TextSecondary.copy(
                        alpha = 0.65f,
                    )
                },
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CinematicTokens.OnAccent,
                checkedTrackColor = CinematicTokens.AccentGold,
                uncheckedThumbColor = CinematicTokens.TextSecondary,
                uncheckedTrackColor = CinematicTokens.ElevatedGraphite,
                uncheckedBorderColor = CinematicTokens.Divider,
                disabledCheckedThumbColor = CinematicTokens.TextSecondary,
                disabledCheckedTrackColor = CinematicTokens.ElevatedGraphite,
                disabledUncheckedThumbColor = CinematicTokens.TextSecondary.copy(alpha = 0.5f),
                disabledUncheckedTrackColor = CinematicTokens.Canvas,
                disabledUncheckedBorderColor = CinematicTokens.Divider,
            ),
        )
    }
}

@Composable
internal fun CardHairlineDivider() {
    HorizontalDivider(
        color = CinematicTokens.Divider,
        modifier = Modifier.padding(horizontal = 18.dp),
    )
}

@Composable
internal fun CardLinkRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.Medium),
                color = CinematicTokens.TextPrimary,
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
            )
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Collapsible "Details & Diagnostics" card, collapsed by default with smooth reduced-motion toggle.
 */
@Composable
internal fun DiagnosticsExpandableCard(
    expanded: Boolean,
    onToggle: () -> Unit,
    subtitle: String = "Activity stats, diagnostics, and advanced options",
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val motionEnabled = cinematicMotionEnabled()
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (motionEnabled) {
            tween(durationMillis = CinematicTokens.DurationExpandCollapseMs, easing = CinematicTokens.EasingDecelerate)
        } else {
            snap()
        },
        label = "diagnosticsChevronRotation",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = CinematicTokens.ControlTouchTarget)
                    .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Details & Diagnostics",
                        style = CinematicTokens.AnimeTitleMediumStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = CinematicTokens.TextPrimary,
                    )
                    Text(
                        text = subtitle,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = CinematicTokens.TextSecondary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation),
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = if (motionEnabled) {
                    fadeIn(tween(CinematicTokens.DurationExpandCollapseMs, easing = CinematicTokens.EasingDecelerate)) +
                        expandVertically(
                            tween(CinematicTokens.DurationExpandCollapseMs, easing = CinematicTokens.EasingDecelerate),
                        )
                } else {
                    EnterTransition.None
                },
                exit = if (motionEnabled) {
                    fadeOut(tween(CinematicTokens.DurationFastMs, easing = CinematicTokens.EasingAccelerate)) +
                        shrinkVertically(
                            tween(CinematicTokens.DurationExpandCollapseMs, easing = CinematicTokens.EasingAccelerate),
                        )
                } else {
                    ExitTransition.None
                },
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = CinematicTokens.Divider)
                    content()
                }
            }
        }
    }
}

/**
 * Separated Danger Zone footer card holding a single medium-scoped destructive reset action.
 */
@Composable
internal fun TasteDangerZoneCard(
    actionLabel: String,
    helperText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, DangerBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CinematicTokens.ControlTouchTarget)
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = null,
                tint = CinematicTokens.Error,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = CinematicTokens.Error,
                )
                Text(
                    text = helperText,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                )
            }
        }
    }
}

@Composable
internal fun DiagnosticsMetricRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = CinematicTokens.BodySmallStyle,
            color = CinematicTokens.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = CinematicTokens.BodySmallStyle.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = CinematicTokens.TextPrimary,
        )
    }
}

/**
 * 3-option Cinematic Noir segmented selector for preferred anime audio language.
 */
@Composable
internal fun PreferredAudioLanguageSelector(
    selected: PreferredAudioLanguage,
    onSelect: (PreferredAudioLanguage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    val motionEnabled = cinematicMotionEnabled()
    val options = listOf(
        PreferredAudioLanguage.SUB to "Sub",
        PreferredAudioLanguage.DUB to "Dub",
        PreferredAudioLanguage.NO_PREFERENCE to "No preference",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Preferred audio language",
                style = CinematicTokens.AnimeTitleSmallStyle.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                ),
                color = CinematicTokens.TextPrimary,
            )
            Text(
                text = "Prioritizes matching streams when opening an anime episode",
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.elevatedGraphite,
            shape = StatusPillShape,
            border = BorderStroke(1.dp, colors.divider),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEach { (option, label) ->
                    val isSelected = selected == option
                    val bg by animateColorAsState(
                        targetValue = if (isSelected) colors.accent else Color.Transparent,
                        animationSpec = if (motionEnabled) {
                            tween(CinematicTokens.DurationTabMs, easing = CinematicTokens.EasingDecelerate)
                        } else {
                            snap()
                        },
                        label = "audioPrefBg",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (isSelected) colors.onAccent else CinematicTokens.TextSecondary,
                        animationSpec = if (motionEnabled) {
                            tween(CinematicTokens.DurationSelectionMs, easing = CinematicTokens.EasingDecelerate)
                        } else {
                            snap()
                        },
                        label = "audioPrefFg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = CinematicTokens.ControlTouchTarget)
                            .clip(StatusPillShape)
                            .background(bg)
                            .selectable(
                                selected = isSelected,
                                role = Role.Tab,
                                onClick = { onSelect(option) },
                            )
                            .semantics { this.selected = isSelected }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = CinematicTokens.LabelMediumStyle.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
