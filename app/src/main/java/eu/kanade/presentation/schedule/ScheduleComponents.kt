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

package eu.kanade.presentation.schedule

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowForwardIos
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationManagerCompat
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicBadge
import eu.kanade.presentation.theme.CinematicBadgeVariant
import eu.kanade.presentation.theme.CinematicDialogContainer
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicLinearProgressIndicator
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSectionHeader
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicSurface
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.RatingBadge
import eu.kanade.tachiyomi.ui.schedule.ScheduleDay
import eu.kanade.tachiyomi.ui.schedule.ScheduleEpisodeItem
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.AlertDialogContent
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// =============================================================================
// 1. Day of Week Horizontal Selector
// =============================================================================

@Composable
fun ScheduleDayTabs(
    days: List<ScheduleDay>,
    selectedDate: LocalDate,
    knownDatesWithEpisodes: Set<LocalDate>,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val displayedDays = remember(days, selectedDate) {
        if (days.isEmpty() || days.any { it.date == selectedDate }) {
            days
        } else {
            val customDay = ScheduleDay(
                date = selectedDate,
                label = selectedDate.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())),
                sublabel = selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())),
                startEpoch = 0,
                endEpoch = 0,
            )
            if (selectedDate.isBefore(days.first().date)) {
                listOf(customDay) + days
            } else {
                days + customDay
            }
        }
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(displayedDays, key = { it.date.toString() }) { day ->
            val isSelected = (day.date == selectedDate)
            val isToday = (day.date == LocalDate.now(ZoneId.systemDefault()))
            val hasEpisodes = (day.date in knownDatesWithEpisodes)

            val containerColor = if (isSelected) {
                CinematicTokens.PrimaryCoral.copy(alpha = 0.18f)
            } else {
                CinematicTokens.SurfaceContainer
            }
            val contentColor = if (isSelected) {
                CinematicTokens.PrimaryCoral
            } else {
                CinematicTokens.TextPrimary
            }
            val borderStroke = if (isSelected) {
                BorderStroke(1.5.dp, CinematicTokens.PrimaryCoral)
            } else {
                BorderStroke(1.dp, CinematicTokens.SubtleBorder)
            }
            val minWidth = if (isSelected) 84.dp else 62.dp
            val shape16 = RoundedCornerShape(16.dp)

            Surface(
                modifier = Modifier
                    .defaultMinSize(minWidth = minWidth, minHeight = 48.dp)
                    .clip(shape16)
                    .clickable(
                        role = Role.Tab,
                        onClick = { onSelectDate(day.date) },
                    )
                    .semantics {
                        this.selected = isSelected
                    }
                    .then(
                        if (isSelected) {
                            Modifier.shadow(
                                elevation = 6.dp,
                                shape = shape16,
                                ambientColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.35f),
                                spotColor = CinematicTokens.PrimaryCoral.copy(alpha = 0.35f),
                            )
                        } else {
                            Modifier
                        },
                    ),
                shape = shape16,
                color = containerColor,
                border = borderStroke,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(
                        horizontal = if (isSelected) 14.dp else 10.dp,
                        vertical = 8.dp,
                    ),
                ) {
                    val labelText = if (isToday) "Today" else day.label.uppercase()
                    Text(
                        text = labelText,
                        style = CinematicTokens.LabelTagStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 1.sp,
                            color = if (isSelected) contentColor else CinematicTokens.TextSecondary,
                        ),
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    val dayText = if (isSelected && isToday) "${day.date.dayOfMonth} ${day.date.month.name.take(3)}" else day.date.dayOfMonth.toString()
                    Text(
                        text = dayText,
                        style = CinematicTokens.AnimeTitleMediumStyle.copy(
                            fontSize = if (isSelected && isToday) 14.sp else 15.sp,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                            color = contentColor,
                        ),
                    )

                    if (hasEpisodes) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) CinematicTokens.PrimaryCoral else CinematicTokens.AccentGold),
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. Timezone & Preference Status Pill Bar
// =============================================================================

@Composable
fun ScheduleTimezoneBar(
    zoneId: ZoneId,
    is24Hour: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val localTime = remember {
        val formatter = DateTimeFormatter.ofPattern(
            if (is24Hour) "HH:mm" else "hh:mm a",
            Locale.getDefault(),
        )
        LocalTime.now(zoneId).format(formatter)
    }
    val zoneName = remember {
        zoneId.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Local Time Pill
        Surface(
            shape = CinematicTokens.ShapePill,
            color = CinematicTokens.ElevatedSurface,
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = CinematicTokens.AccentGold,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "Local Time: $localTime $zoneName",
                    style = CinematicTokens.LabelTagStyle.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = CinematicTokens.TextPrimary,
                    ),
                )
            }
        }

        // Sub & Dub / Broadcast source pill
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "SUB & DUB",
                style = CinematicTokens.LabelTagStyle.copy(
                    fontSize = 10.sp,
                    color = CinematicTokens.TextSecondary,
                ),
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(CinematicTokens.AccentGold),
            )
        }
    }
}

// =============================================================================
// 3. Section Header
// =============================================================================

@Composable
fun ScheduleSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    subtitle: String? = null,
) {
    CinematicSectionHeader(
        title = title,
        badgeText = badgeText,
        subtitle = subtitle,
        modifier = modifier,
    )
}

// =============================================================================
// 4. Airing Timeline Card
// =============================================================================

@Composable
fun ScheduleEpisodeCard(
    item: ScheduleEpisodeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nowEpoch = remember { System.currentTimeMillis() / 1000L }
    val isAired = remember(item.airingAtEpoch, nowEpoch) {
        item.airingAtEpoch <= nowEpoch
    }
    val isImminent = remember(item.airingAtEpoch, nowEpoch) {
        // Highlight episodes airing within next 2 hours or within last 30 minutes
        !isAired && (item.airingAtEpoch <= nowEpoch + 7200L)
    }

    val cardBorderColor = when {
        isImminent -> CinematicTokens.PrimaryCoral.copy(alpha = 0.6f)
        isAired -> CinematicTokens.SubtleBorder
        else -> CinematicTokens.SubtleBorder
    }

    val cardContainerColor = when {
        isImminent -> CinematicTokens.ElevatedSurface
        isAired -> CinematicTokens.Surface.copy(alpha = 0.85f)
        else -> CinematicTokens.SurfaceContainer
    }

    CinematicSurface(
        shape = RoundedCornerShape(16.dp),
        backgroundColor = cardContainerColor,
        borderColor = cardBorderColor,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clickable(
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Live Accent left bar for imminent/airing episodes or success bar for aired
            if (isImminent) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .background(
                            CinematicTokens.PrimaryCoral,
                            RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp),
                        ),
                )
            } else if (isAired) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp)
                        .background(
                            CinematicTokens.Success.copy(alpha = 0.5f),
                            RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp),
                        ),
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 80x112 Thumbnail
                Box(
                    modifier = Modifier
                        .size(width = 80.dp, height = 112.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), RoundedCornerShape(12.dp))
                        .background(CinematicTokens.SurfaceContainerHighest),
                ) {
                    AsyncImage(
                        model = item.coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize(),
                    )

                    eu.kanade.presentation.feedback.FeedbackMenu(
                        eu.kanade.domain.feedback.FeedbackTarget("anilist:${item.mediaId}", anilistId = item.mediaId, features = mapOf("genres" to item.genres.map { it.lowercase() })),
                        Modifier.align(Alignment.TopEnd),
                    )
                    // 24m Duration tag in bottom-right
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                    ) {
                        CinematicTag(
                            text = "24m",
                            backgroundColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.85f),
                            textColor = CinematicTokens.TextPrimary,
                        )
                    }

                    if (item.score != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp),
                        ) {
                            RatingBadge(score = item.score)
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Info Column with Airing Status, Title, Subtitle, and Progress Bar
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        // Top Airing Status Row + Notification Bell
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when {
                                isAired -> {
                                    CinematicBadge(
                                        text = "AIRED • ${item.formattedTime}",
                                        variant = CinematicBadgeVariant.Success,
                                    )
                                }
                                isImminent -> {
                                    CinematicBadge(
                                        text = "AIRING SOON • ${item.countdownText}",
                                        variant = CinematicBadgeVariant.Primary,
                                    )
                                }
                                else -> {
                                    CinematicBadge(
                                        text = "${item.formattedTime} • ${item.countdownText}",
                                        variant = CinematicBadgeVariant.Secondary,
                                    )
                                }
                            }

                            CinematicIconButton(
                                icon = Icons.Outlined.Notifications,
                                contentDescription = null,
                                onClick = onClick,
                                size = 28.dp,
                                iconSize = 15.dp,
                                containerColor = CinematicTokens.SurfaceContainerHighest.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                                tint = CinematicTokens.TextSecondary,
                            )
                        }

                        // Title
                        Text(
                            text = item.title,
                            style = CinematicTokens.AnimeTitleMediumStyle.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        // Episode / Subtitle Row with Premiere Badge
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Episode ${item.episode}",
                                style = CinematicTokens.BodySmallStyle.copy(
                                    fontSize = 12.sp,
                                    color = CinematicTokens.TextSecondary,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (item.isPremiere) {
                                CinematicBadge(
                                    text = "PREMIERE",
                                    variant = CinematicBadgeVariant.Gold,
                                )
                            }
                            if (item.genres.isNotEmpty()) {
                                Text(
                                    text = "• ${item.genres.first()}",
                                    style = CinematicTokens.BodySmallStyle.copy(
                                        fontSize = 11.sp,
                                        color = CinematicTokens.TextMuted,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Countdown progress micro bar
                    val progressFraction = when {
                        isAired -> 1f
                        isImminent -> 0.85f
                        else -> 0.3f
                    }
                    val barColor = when {
                        isAired -> CinematicTokens.Success.copy(alpha = 0.7f)
                        isImminent -> CinematicTokens.PrimaryCoral
                        else -> CinematicTokens.AccentGold.copy(alpha = 0.8f)
                    }

                    CinematicLinearProgressIndicator(
                        progress = progressFraction,
                        color = barColor,
                        trackColor = CinematicTokens.SurfaceContainerHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp),
                    )
                }
            }
        }
    }
}

// =============================================================================
// 5. Dialogs (Calendar Picker & Airing Notifications)
// =============================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleDatePickerDialog(
    initialDate: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val initialMillis = remember(initialDate) {
        initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
    )

    Dialog(onDismissRequest = onDismissRequest) {
        CinematicDialogContainer(
            modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(AYMR.strings.action_select_date),
                    style = CinematicTokens.ScreenHeadingStyle.copy(fontSize = 20.sp),
                    modifier = Modifier.padding(bottom = 12.dp),
                )

                DatePicker(
                    state = pickerState,
                    title = null,
                    headline = null,
                    showModeToggle = false,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    CinematicSecondaryButton(
                        text = stringResource(MR.strings.action_cancel),
                        onClick = onDismissRequest,
                    )

                    CinematicPrimaryButton(
                        text = stringResource(MR.strings.action_ok),
                        onClick = {
                            pickerState.selectedDateMillis?.let { millis ->
                                val date = Instant.ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                                onDateSelected(date)
                            }
                            onDismissRequest()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ScheduleNotificationDialog(
    notificationsEnabled: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val systemNotificationsEnabled = remember {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    Dialog(onDismissRequest = onDismissRequest) {
        CinematicDialogContainer {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(AYMR.strings.schedule_notifications_dialog_title),
                    style = CinematicTokens.ScreenHeadingStyle.copy(fontSize = 20.sp),
                )

                Text(
                    text = stringResource(AYMR.strings.schedule_notifications_dialog_desc),
                    style = CinematicTokens.BodyMediumStyle,
                )

                // Master toggle switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CinematicTokens.ShapeMedium)
                        .background(CinematicTokens.SurfaceContainerHighest)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(AYMR.strings.pref_airing_notifications),
                        style = CinematicTokens.LabelLargeStyle.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { onToggleNotifications(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = CinematicTokens.PrimaryCoral,
                            uncheckedThumbColor = CinematicTokens.TextSecondary,
                            uncheckedTrackColor = CinematicTokens.SurfaceContainer,
                        ),
                    )
                }

                // System permission warning if disabled
                if (!systemNotificationsEnabled && notificationsEnabled) {
                    Surface(
                        color = CinematicTokens.CoralContainer,
                        shape = CinematicTokens.ShapeMedium,
                        border = BorderStroke(1.dp, CinematicTokens.PrimaryCoral.copy(alpha = 0.5f)),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(AYMR.strings.schedule_notifications_permission_required),
                                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.PrimaryCoral),
                            )
                            CinematicSecondaryButton(
                                text = stringResource(AYMR.strings.schedule_notifications_permission_button),
                                onClick = {
                                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                    context.startActivity(intent)
                                },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    CinematicPrimaryButton(
                        text = stringResource(MR.strings.action_ok),
                        onClick = onDismissRequest,
                    )
                }
            }
        }
    }
}

// =============================================================================
// 6. Loading Skeleton & Empty States
// =============================================================================

@Composable
fun ScheduleLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Day tabs shimmer
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(5) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .size(width = 62.dp, height = 56.dp),
                    shape = CinematicTokens.ShapePill,
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Timezone pill shimmer
        CinematicShimmerBox(
            modifier = Modifier
                .width(200.dp)
                .height(24.dp),
            shape = CinematicTokens.ShapePill,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Episode cards shimmer
        repeat(4) {
            CinematicShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp),
                shape = CinematicTokens.ShapeCard,
            )
        }
    }
}

@Composable
fun ScheduleEmptyState(
    modifier: Modifier = Modifier,
    onReturnToToday: (() -> Unit)? = null,
) {
    CinematicEmptyState(
        title = stringResource(AYMR.strings.schedule_empty_day),
        subtitle = "No television broadcast episodes scheduled for this date in your local timezone.",
        icon = Icons.Outlined.CalendarMonth,
        actionText = if (onReturnToToday != null) stringResource(AYMR.strings.action_return_to_today) else null,
        onActionClick = onReturnToToday,
        modifier = modifier.fillMaxSize(),
    )
}
