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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationManagerCompat
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSectionHeader
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.canonicalAnimeTransitionKey
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.tachiyomi.ui.schedule.ScheduleDay
import eu.kanade.tachiyomi.ui.schedule.ScheduleEpisodeItem
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.LocalDate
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
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
) {
    val locale = Locale.getDefault()
    val dayOfWeekFormatter = remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) }
    val sublabelFormatter = remember(locale) { DateTimeFormatter.ofPattern("MMM d", locale) }
    val fullDateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(locale)
    }
    val displayedDays = remember(days, selectedDate, today, dayOfWeekFormatter, sublabelFormatter) {
        if (days.isEmpty() || days.any { it.date == selectedDate }) {
            days
        } else {
            val customDay = ScheduleDay(
                date = selectedDate,
                label = when (selectedDate) {
                    today -> "Today"
                    today.plusDays(1) -> "Tmrw"
                    else -> selectedDate.format(dayOfWeekFormatter)
                },
                sublabel = selectedDate.format(sublabelFormatter),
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
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingTiny),
        modifier = modifier.fillMaxWidth().selectableGroup(),
    ) {
        items(displayedDays, key = { it.date.toString() }) { day ->
            val isSelected = day.date == selectedDate
            val isToday = day.date == today
            val labelColor = if (isSelected) CinematicTokens.AccentGold else CinematicTokens.TextSecondary
            val numberColor = if (isSelected) CinematicTokens.AccentGold else CinematicTokens.TextPrimary
            Column(
                modifier = Modifier
                    .width(CinematicTokens.DateCellWidth)
                    .heightIn(min = 56.dp)
                    .clip(CinematicTokens.ShapeMedium)
                    .background(if (isSelected) CinematicTokens.Surface else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, CinematicTokens.AccentGold, CinematicTokens.ShapeMedium)
                        } else {
                            Modifier
                        },
                    )
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelectDate(day.date) })
                    .semantics {
                        contentDescription = day.date.format(fullDateFormatter)
                        if (isToday) stateDescription = "Today"
                    }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = if (isToday) "Today" else day.label,
                    style = CinematicTokens.BodySmallStyle,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = day.date.dayOfMonth.toString(),
                    style = CinematicTokens.LabelLargeStyle.copy(fontFeatureSettings = "tnum"),
                    color = numberColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

// =============================================================================
// 2. Timezone & Preference Status Pill Bar
// =============================================================================

@Composable
fun ScheduleDateHeading(
    date: LocalDate,
    zoneId: ZoneId,
    trailing: (@Composable () -> Unit)? = null,
) {
    val locale = Locale.getDefault()
    val fullDateFormatter = remember(locale) {
        DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL).withLocale(locale)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(
            horizontal = CinematicTokens.ScreenPaddingHorizontal,
            vertical = 8.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                date.format(fullDateFormatter),
                style = CinematicTokens.AnimeTitleMediumStyle.copy(color = CinematicTokens.TextPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                zoneId.getDisplayName(java.time.format.TextStyle.FULL, locale),
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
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
    inLibrary: Boolean = false,
) {
    val feedbackTarget = remember(item.mediaId, item.genres) {
        eu.kanade.domain.feedback.FeedbackTarget(
            "anilist:${item.mediaId}",
            anilistId = item.mediaId,
            features = mapOf("genres" to item.genres.map { it.lowercase() }),
        )
    }
    ScheduleEpisodeContent(item, onClick, modifier, inLibrary) {
        eu.kanade.presentation.feedback.FeedbackMenu(feedbackTarget)
    }
}

@Composable
internal fun ScheduleEpisodeContent(
    item: ScheduleEpisodeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inLibrary: Boolean = false,
    feedback: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = CinematicTokens.ScreenPaddingHorizontal),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().cinematicCardAction(item.title, onClick).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.width(64.dp)) {
                Text(
                    text = item.formattedTime,
                    style = CinematicTokens.LabelLargeStyle.copy(fontFeatureSettings = "tnum"),
                    color = CinematicTokens.TextPrimary,
                )
                Text(
                    text = item.countdownText,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                )
            }
            CinematicAsyncArtwork(
                transitionKey = canonicalAnimeTransitionKey(
                    localAnimeId = null,
                    mediaId = item.mediaId.toLong(),
                    fallbackKey = item.id.toString(),
                ),
                model = item.coverUrl,
                title = item.title,
                aspectRatio = 56f / 84f,
                shape = CinematicTokens.ShapePoster,
                contentDescription = null,
                modifier = Modifier.size(56.dp, 84.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    style = CinematicTokens.AnimeTitleMediumStyle.copy(color = CinematicTokens.TextPrimary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        "Episode ${item.episode}",
                        "Premiere".takeIf { item.isPremiere },
                    ).joinToString(" · "),
                    style = CinematicTokens.BodyMediumStyle.copy(
                        fontFeatureSettings = "tnum",
                        color = CinematicTokens.TextSecondary,
                    ),
                )
                if (inLibrary) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = null,
                            tint = CinematicTokens.AccentGold,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(MR.strings.in_library),
                            style = MaterialTheme.typography.labelSmall.copy(color = CinematicTokens.AccentGold),
                        )
                    }
                }
            }
            feedback()
        }
        androidx.compose.material3.HorizontalDivider(color = CinematicTokens.SubtleBorder)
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
        KineticDialogSurface(
            modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(AYMR.strings.action_select_date),
                    style = CinematicTokens.HeadlineMediumStyle.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                    color = CinematicTokens.TextPrimary,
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
                    CinematicTextButton(
                        text = stringResource(MR.strings.action_cancel),
                        onClick = onDismissRequest,
                        contentColor = CinematicTokens.TextSecondary,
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
        KineticDialogSurface {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = stringResource(AYMR.strings.schedule_notifications_dialog_title),
                    style = CinematicTokens.HeadlineMediumStyle.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                    color = CinematicTokens.TextPrimary,
                )

                Text(
                    text = stringResource(AYMR.strings.schedule_notifications_dialog_desc),
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextSecondary,
                )

                // Master toggle switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = CinematicTokens.SettingsRowMinHeight)
                        .clip(CinematicTokens.ShapeMedium)
                        .background(CinematicTokens.ElevatedGraphite)
                        .clickable { onToggleNotifications(!notificationsEnabled) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(AYMR.strings.pref_airing_notifications),
                        style = CinematicTokens.LabelLargeStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = CinematicTokens.TextPrimary,
                    )
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { onToggleNotifications(it) },
                        colors = cinematicSwitchColors(),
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
        subtitle = stringResource(AYMR.strings.schedule_empty_day_subtitle),
        icon = Icons.Outlined.CalendarMonth,
        actionText = if (onReturnToToday != null) stringResource(AYMR.strings.action_return_to_today) else null,
        onActionClick = onReturnToToday,
        modifier = modifier.fillMaxSize(),
    )
}
