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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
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
import kotlinx.coroutines.flow.map
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.getAnilistId
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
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
import eu.kanade.presentation.schedule.ScheduleDateHeading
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
        val libraryIds by remember {
            Injekt.get<GetLibraryAnime>().subscribe().map { entries ->
                entries.mapNotNull { it.anime.getAnilistId() }.toSet()
            }
        }.collectAsState(initial = emptySet())
        val context = LocalContext.current

        var showDatePicker by remember { mutableStateOf(false) }
        var showNotificationDialog by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            ScheduleHeader(
                isToday = state.isToday,
                notificationsEnabled = state.notificationsEnabled,
                onToday = screenModel::selectToday,
                onSelectDate = { showDatePicker = true },
                onNotifications = { showNotificationDialog = true },
            )

            // Day Selector Tabs
            if (state.days.isNotEmpty()) {
                ScheduleDayTabs(
                    days = state.days,
                    selectedDate = state.selectedDate,
                    today = java.time.LocalDate.now(screenModel.zoneId),
                    onSelectDate = { screenModel.selectDate(it) },
                )
            }

            ScheduleDateHeading(date = state.selectedDate, zoneId = screenModel.zoneId)

            // Main Content Area
            Box(modifier = Modifier.fillMaxSize()) {
                val motionEnabled = eu.kanade.presentation.theme.cinematicMotionEnabled()
                AnimatedContent(
                    targetState = state.selectedDate,
                    transitionSpec = {
                        if (motionEnabled) {
                            (fadeIn(animationSpec = androidx.compose.animation.core.tween(220)) +
                                slideInHorizontally(
                                    animationSpec = androidx.compose.animation.core.spring(
                                        dampingRatio = 0.82f,
                                        stiffness = 380f,
                                    ),
                                    initialOffsetX = { 50 },
                                )).togetherWith(
                                fadeOut(animationSpec = androidx.compose.animation.core.tween(150)),
                            )
                        } else {
                            androidx.compose.animation.EnterTransition.None
                                .togetherWith(androidx.compose.animation.ExitTransition.None)
                        }
                    },
                    label = "schedule_date_transition",
                    modifier = Modifier.fillMaxSize(),
                ) { _ ->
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
                                } else {
                                    null
                                },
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
                                        )
                                    }
                                    items(
                                        items = state.premieres,
                                        key = { "prem_${it.id}" },
                                    ) { item ->
                                        ScheduleEpisodeCard(
                                            item = item,
                                            inLibrary = item.mediaId in libraryIds,
                                            onClick = { screenModel.resolveAndOpenAnime(item, navigator) },
                                        )
                                    }
                                }

                                // Upcoming episodes section
                                if (state.episodes.isNotEmpty()) {
                                    item(key = "episodes_header") {
                                        ScheduleSectionHeader(
                                            title = stringResource(AYMR.strings.schedule_episodes_title),
                                        )
                                    }
                                    items(
                                        items = state.episodes,
                                        key = { "ep_${it.id}" },
                                    ) { item ->
                                        ScheduleEpisodeCard(
                                            item = item,
                                            inLibrary = item.mediaId in libraryIds,
                                            onClick = { screenModel.resolveAndOpenAnime(item, navigator) },
                                        )
                                    }
                                }

                                item(key = "bottom_space") {
                                    Spacer(modifier = Modifier.height(24.dp))
                                }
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

/** Schedule owns its single contextual header; the destination applies system insets. */
@Composable
internal fun ScheduleHeader(
    isToday: Boolean,
    notificationsEnabled: Boolean,
    onToday: () -> Unit,
    onSelectDate: () -> Unit,
    onNotifications: () -> Unit,
) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Schedule", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                // "Return to Today" button when a different date is selected
                if (!isToday) {
                    CinematicSecondaryButton(
                        text = stringResource(AYMR.strings.action_return_to_today),
                        icon = Icons.Outlined.Today,
                        onClick = onToday,
                        shape = CinematicTokens.ShapePill,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 12.dp,
                            vertical = 6.dp,
                        ),
                    )
                }

                // Calendar date picker dialog launcher
                CinematicIconButton(
                    icon = Icons.Outlined.CalendarMonth,
                    contentDescription = stringResource(AYMR.strings.action_select_date),
                    onClick = onSelectDate,
                    size = CinematicTokens.CompactIconSurface,
                    iconSize = 18.dp,
                )

                // Notification preference & info dialog launcher
                CinematicIconButton(
                    icon = if (notificationsEnabled) Icons.Filled.NotificationsActive else Icons.Outlined.Notifications,
                    contentDescription = stringResource(AYMR.strings.pref_airing_notifications),
                    onClick = onNotifications,
                    tint = if (notificationsEnabled) MaterialTheme.colorScheme.primaryContainer else CinematicTokens.TextSecondary,
                    size = CinematicTokens.CompactIconSurface,
                    iconSize = 18.dp,
                )
            }

}
