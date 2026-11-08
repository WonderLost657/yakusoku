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

package eu.kanade.tachiyomi.ui.schedule

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.home.HomeErrorState
import eu.kanade.presentation.schedule.ScheduleDatePickerDialog
import eu.kanade.presentation.schedule.ScheduleDayTabs
import eu.kanade.presentation.schedule.ScheduleEmptyState
import eu.kanade.presentation.schedule.ScheduleEpisodeCard
import eu.kanade.presentation.schedule.ScheduleLoadingSkeleton
import eu.kanade.presentation.schedule.ScheduleNotificationDialog
import eu.kanade.presentation.schedule.ScheduleSectionHeader
import eu.kanade.presentation.schedule.ScheduleTimezoneBar
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

data object ScheduleTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
            return TabOptions(
                index = 1u,
                title = stringResource(AYMR.strings.label_schedule),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Refresh or scroll up
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel { ScheduleScreenModel() }
        val state by screenModel.state.collectAsState()
        val context = LocalContext.current

        var showDatePicker by remember { mutableStateOf(false) }
        var showNotificationDialog by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        ) {
            // Stitch Brand Header Lockup
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 32dp Squircle Logo Container
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CinematicTokens.SurfaceContainer)
                            .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), RoundedCornerShape(8.dp))
                            .padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_yakusoku_emblem),
                            contentDescription = "Yakusoku Logo",
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Brand Lockup Text Column
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "YAKUSOKU",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 1.2.sp,
                                ),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "約束",
                                style = CinematicTokens.JapaneseSubtitleStyle.copy(
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                ),
                            )
                        }
                        Text(
                            text = "BROADCAST SCHEDULE",
                            style = CinematicTokens.LabelTagStyle.copy(
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 2.sp,
                                color = CinematicTokens.TextSecondary,
                            ),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // "Return to Today" button when a different date is selected
                    if (!state.isToday) {
                        CinematicSecondaryButton(
                            text = stringResource(AYMR.strings.action_return_to_today),
                            icon = Icons.Outlined.Today,
                            onClick = { screenModel.selectToday() },
                            shape = CinematicTokens.ShapePill,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }

                    // Calendar date picker dialog launcher
                    CinematicIconButton(
                        icon = Icons.Outlined.CalendarMonth,
                        contentDescription = stringResource(AYMR.strings.action_select_date),
                        onClick = { showDatePicker = true },
                        size = 38.dp,
                        iconSize = 18.dp,
                    )

                    // Notification preference & info dialog launcher
                    CinematicIconButton(
                        icon = if (state.notificationsEnabled) Icons.Filled.NotificationsActive else Icons.Outlined.Notifications,
                        contentDescription = stringResource(AYMR.strings.pref_airing_notifications),
                        onClick = { showNotificationDialog = true },
                        tint = if (state.notificationsEnabled) MaterialTheme.colorScheme.primaryContainer else CinematicTokens.TextSecondary,
                        size = 38.dp,
                        iconSize = 18.dp,
                    )
                }
            }

            // Day Selector Tabs
            if (state.days.isNotEmpty()) {
                ScheduleDayTabs(
                    days = state.days,
                    selectedDate = state.selectedDate,
                    knownDatesWithEpisodes = state.knownDatesWithEpisodes,
                    onSelectDate = { screenModel.selectDate(it) },
                )
            }

            // Timezone & Preference Pill Bar
            ScheduleTimezoneBar(
                zoneId = screenModel.zoneId,
                is24Hour = screenModel.is24Hour,
            )

            // Main Content Area
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading -> {
                        ScheduleLoadingSkeleton()
                    }
                    state.error != null -> {
                        HomeErrorState(
                            message = state.error!!,
                            onRetry = { screenModel.retry() },
                        )
                    }
                    state.episodes.isEmpty() && state.premieres.isEmpty() -> {
                        ScheduleEmptyState(
                            onReturnToToday = if (!state.isToday) {
                                { screenModel.selectToday() }
                            } else null,
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            // Premieres section
                            if (state.premieres.isNotEmpty()) {
                                item(key = "premieres_header") {
                                    ScheduleSectionHeader(
                                        title = stringResource(AYMR.strings.schedule_premieres_title),
                                        badgeText = "${state.premieres.size} PREMIERES",
                                    )
                                }
                                items(
                                    items = state.premieres,
                                    key = { "prem_${it.id}" },
                                ) { item ->
                                    ScheduleEpisodeCard(
                                        item = item,
                                        onClick = { screenModel.resolveAndOpenAnime(item, navigator) },
                                    )
                                }
                            }

                            // Upcoming episodes section
                            if (state.episodes.isNotEmpty()) {
                                item(key = "episodes_header") {
                                    ScheduleSectionHeader(
                                        title = stringResource(AYMR.strings.schedule_episodes_title),
                                        badgeText = "${state.episodes.size} EPISODES",
                                    )
                                }
                                items(
                                    items = state.episodes,
                                    key = { "ep_${it.id}" },
                                ) { item ->
                                    ScheduleEpisodeCard(
                                        item = item,
                                        onClick = { screenModel.resolveAndOpenAnime(item, navigator) },
                                    )
                                }
                            }

                            item(key = "bottom_space") {
                                Spacer(modifier = Modifier.height(96.dp))
                            }
                        }
                    }
                }
            }
        }

        // Calendar date picker dialog
        if (showDatePicker) {
            ScheduleDatePickerDialog(
                initialDate = state.selectedDate,
                onDateSelected = { screenModel.selectDate(it) },
                onDismissRequest = { showDatePicker = false },
            )
        }

        // Airing notification dialog
        if (showNotificationDialog) {
            ScheduleNotificationDialog(
                notificationsEnabled = state.notificationsEnabled,
                onToggleNotifications = { screenModel.toggleAiringNotifications(context, it) },
                onDismissRequest = { showNotificationDialog = false },
            )
        }
    }
}
