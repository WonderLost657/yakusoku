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

import eu.kanade.presentation.theme.cinematicCardAction
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationManagerCompat
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicDialogContainer
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSectionHeader
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.schedule.ScheduleDay
import eu.kanade.tachiyomi.ui.schedule.ScheduleEpisodeItem
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription

// =============================================================================
// 1. Day of Week Horizontal Selector
// =============================================================================

@Composable
fun ScheduleDayTabs(
    days: List<ScheduleDay>,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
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

    val listState = rememberLazyListState()
    LaunchedEffect(selectedDate, displayedDays) {
        val index = displayedDays.indexOfFirst { it.date == selectedDate }
        if (index >= 0 && listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.scrollToItem(index)
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = CinematicTokens.ScreenPaddingHorizontal),
        horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingTiny),
        modifier = modifier.fillMaxWidth().selectableGroup(),
    ) {
        items(displayedDays, key = { it.date.toString() }) { day ->
            val isSelected = day.date == selectedDate
            val isToday = day.date == today
            val scale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (isSelected) 1.05f else 1.0f,
                animationSpec = eu.kanade.presentation.theme.kineticSpring(),
                label = "day_scale",
            )
            val borderModifier = if (isSelected) {
                Modifier.border(
                    1.dp,
                    CinematicTokens.specularBorderBrush(highlightAlpha = 0.5f, baseAlpha = 0.15f),
                    CinematicTokens.ShapeMedium,
                )
            } else if (isToday) {
                Modifier.border(
                    1.dp,
                    CinematicTokens.specularBorderBrush(highlightAlpha = 0.3f, baseAlpha = 0.08f),
                    CinematicTokens.ShapeMedium,
                )
            } else {
                Modifier
            }

            val backgroundModifier = if (isSelected) {
                Modifier.background(
                    CinematicTokens.luminousGlowBrush(
                        CinematicTokens.PrimaryCoral,
                        CinematicTokens.AccentCoral,
                    ),
                )
            } else if (isToday) {
                Modifier.background(CinematicTokens.GlassSurface)
            } else {
                Modifier.background(Color.Transparent)
            }

            Column(
                modifier = Modifier
                    .width(CinematicTokens.DateCellWidth)
                    .defaultMinSize(minHeight = CinematicTokens.DateCellHeight)
                    .clip(CinematicTokens.ShapeMedium)
                    .then(borderModifier)
                    .then(backgroundModifier)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelectDate(day.date) })
                    .semantics {
                        contentDescription = day.date.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL))
                        if (isToday) stateDescription = "Today"
                    }
                    .padding(vertical = CinematicTokens.SpacingTiny),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    modifier = Modifier.scale(scale),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = day.date.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())).uppercase(Locale.getDefault()),
                        style = CinematicTokens.BodySmallStyle.copy(fontSize = 12.sp),
                        color = if (isSelected) Color.White else CinematicTokens.TextSecondary,
                        maxLines = 1,
                    )
                    Text(
                        text = day.date.dayOfMonth.toString(),
                        style = CinematicTokens.AnimeTitleMediumStyle,
                        color = if (isSelected) Color.White else if (isToday) CinematicTokens.CyanHighlight else CinematicTokens.TextPrimary,
                    )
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
    val localTime = remember(zoneId, is24Hour) {
        val formatter = DateTimeFormatter.ofPattern(
            if (is24Hour) "HH:mm" else "hh:mm a",
            Locale.getDefault(),
        )
        LocalTime.now(zoneId).format(formatter)
    }
    val zoneName = remember(zoneId) {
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
        Box {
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
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CinematicTokens.TextPrimary,
                    ),
                )
            }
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
    val feedbackTarget = remember(item.mediaId, item.genres) {
        eu.kanade.domain.feedback.FeedbackTarget(
            "anilist:${item.mediaId}", anilistId = item.mediaId,
            features = mapOf("genres" to item.genres.map { it.lowercase() }),
        )
    }
    ScheduleEpisodeContent(item, onClick, modifier) {
        eu.kanade.presentation.feedback.FeedbackMenu(feedbackTarget)
    }
}

@Composable
internal fun ScheduleEpisodeContent(
    item: ScheduleEpisodeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    feedback: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .padding(horizontal = CinematicTokens.ScreenPaddingHorizontal, vertical = CinematicTokens.SpacingTiny)
            .clip(RoundedCornerShape(CinematicTokens.CompactCardRadius))
            .border(
                1.dp,
                CinematicTokens.specularBorderBrush(highlightAlpha = 0.25f, baseAlpha = 0.05f),
                RoundedCornerShape(CinematicTokens.CompactCardRadius),
            )
            .background(CinematicTokens.GlassSurface)
            .cinematicCardAction(item.title, onClick)
            .padding(CinematicTokens.CompactCardPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingSmall),
    ) {
        AsyncImage(
            model = item.coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Medium,
            modifier = Modifier.size(CinematicTokens.ScheduleThumbnailWidth, CinematicTokens.ScheduleThumbnailHeight)
                .clip(CinematicTokens.ShapePoster).background(CinematicTokens.SurfaceContainerHighest),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingTiny)) {
            Text(
                text = item.title,
                style = CinematicTokens.AnimeTitleMediumStyle.copy(fontSize = 14.sp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Episode ${item.episode}" + if (item.isPremiere) " • Premiere" else "",
                style = CinematicTokens.BodySmallStyle.copy(fontSize = 12.sp),
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    append("${item.formattedTime} • ")

                    val countdownStart = length
                    append(item.countdownText)

                    addStyle(
                        style = androidx.compose.ui.text.SpanStyle(
                            fontWeight =
                                androidx.compose.ui.text.font.FontWeight.SemiBold,
                        ),
                        start = countdownStart,
                        end = length,
                    )
                },
                style = CinematicTokens.BodySmallStyle.copy(fontSize = 12.sp, color = CinematicTokens.TextSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        feedback()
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
