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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.home.HomeErrorState
import eu.kanade.presentation.schedule.ScheduleDateHeading
import eu.kanade.presentation.schedule.ScheduleDatePickerDialog
import eu.kanade.presentation.schedule.ScheduleDayTabs
import eu.kanade.presentation.schedule.ScheduleEmptyState
import eu.kanade.presentation.schedule.ScheduleEpisodeCard
import eu.kanade.presentation.schedule.ScheduleLoadingSkeleton
import eu.kanade.presentation.schedule.ScheduleNotificationDialog
import eu.kanade.presentation.schedule.ScheduleSectionHeader
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object ScheduleTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
            return TabOptions(
                index = 3u,
                title = stringResource(MR.strings.label_recent_updates),
                icon = rememberVectorPainter(icon),
            )
        }

    private val scrollToTopEvent = Channel<Unit>(Channel.CONFLATED)

    override suspend fun onReselect(navigator: Navigator) {
        scrollToTopEvent.trySend(Unit)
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
        val maxWidth = recommendedContentMaxWidth()
        val listState = rememberLazyListState()
        val motionEnabled = eu.kanade.presentation.theme.cinematicMotionEnabled()
        LaunchedEffect(Unit) {
            scrollToTopEvent.receiveAsFlow().collect {
                if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                    if (motionEnabled) listState.animateScrollToItem(0) else listState.scrollToItem(0)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top +
                            WindowInsetsSides.Horizontal,
                    ),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                ScheduleHeader(
                    inLibraryOnly = state.inLibraryOnly,
                    onSelectInLibraryOnly = screenModel::setInLibraryOnly,
                )

                // Weekly calendar strip with week navigation arrows
                if (state.days.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CinematicIconButton(
                            icon = Icons.Outlined.ChevronLeft,
                            contentDescription = stringResource(AYMR.strings.schedule_previous_week),
                            onClick = { screenModel.shiftWeek(-1) },
                            size = 36.dp,
                            iconSize = 20.dp,
                        )
                        ScheduleDayTabs(
                            days = state.days,
                            selectedDate = state.selectedDate,
                            today = java.time.LocalDate.now(screenModel.zoneId),
                            onSelectDate = { screenModel.selectDate(it) },
                            modifier = Modifier.weight(1f),
                        )
                        CinematicIconButton(
                            icon = Icons.Outlined.ChevronRight,
                            contentDescription = stringResource(AYMR.strings.schedule_next_week),
                            onClick = { screenModel.shiftWeek(1) },
                            size = 36.dp,
                            iconSize = 20.dp,
                        )
                    }
                    HorizontalDivider(color = CinematicTokens.Divider)
                }

                ScheduleDateHeading(
                    date = state.selectedDate,
                    zoneId = screenModel.zoneId,
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (!state.isToday) {
                                CinematicIconButton(
                                    icon = Icons.Outlined.Today,
                                    contentDescription = stringResource(AYMR.strings.action_return_to_today),
                                    onClick = screenModel::selectToday,
                                    tint = CinematicTokens.AccentGold,
                                    size = 36.dp,
                                    iconSize = 18.dp,
                                )
                            }
                            CinematicIconButton(
                                icon = Icons.Outlined.CalendarMonth,
                                contentDescription = stringResource(AYMR.strings.action_select_date),
                                onClick = { showDatePicker = true },
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                            CinematicIconButton(
                                icon =
                                if (state.notificationsEnabled) {
                                    Icons.Filled
                                        .NotificationsActive
                                } else {
                                    Icons.Outlined
                                        .Notifications
                                },
                                contentDescription = stringResource(AYMR.strings.pref_airing_notifications),
                                onClick = { showNotificationDialog = true },
                                tint =
                                if (state.notificationsEnabled) {
                                    CinematicTokens
                                        .AccentGold
                                } else {
                                    CinematicTokens
                                        .TextSecondary
                                },
                                size = 36.dp,
                                iconSize = 18.dp,
                            )
                        }
                    },
                )

                // Main Content Area
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = state.selectedDate,
                        transitionSpec = {
                            if (motionEnabled) {
                                val direction = if (targetState >= initialState) 1 else -1
                                (
                                    fadeIn(animationSpec = CinematicTokens.tabEnterTween()) +
                                        slideInHorizontally(
                                            animationSpec = CinematicTokens.tabEnterTween(),
                                            initialOffsetX = { direction * 40 },
                                        )
                                    ).togetherWith(
                                    fadeOut(animationSpec = CinematicTokens.tabExitTween()),
                                )
                            } else {
                                EnterTransition.None.togetherWith(ExitTransition.None)
                            }
                        },
                        label = "schedule_date_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { _ ->
                        val visiblePremieres = remember(state.premieres, state.inLibraryOnly, libraryIds) {
                            if (state.inLibraryOnly) {
                                state.premieres
                                    .filter { it.mediaId in libraryIds }
                            } else {
                                state
                                    .premieres
                            }
                        }
                        val visibleEpisodes = remember(state.episodes, state.inLibraryOnly, libraryIds) {
                            if (state.inLibraryOnly) {
                                state.episodes
                                    .filter { it.mediaId in libraryIds }
                            } else {
                                state.episodes
                            }
                        }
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
                            visibleEpisodes.isEmpty() && visiblePremieres.isEmpty() -> {
                                if (
                                    state.inLibraryOnly &&
                                    (state.episodes.isNotEmpty() || state.premieres.isNotEmpty())
                                ) {
                                    eu.kanade.presentation.theme.CinematicEmptyState(
                                        title = stringResource(
                                            AYMR.strings.schedule_in_library_empty_title,
                                        ),
                                        subtitle = stringResource(
                                            AYMR.strings.schedule_in_library_empty_subtitle,
                                        ),
                                        icon = Icons.Outlined.CalendarMonth,
                                        actionText = stringResource(
                                            AYMR.strings.schedule_in_library_show_all,
                                        ),
                                        onActionClick = { screenModel.setInLibraryOnly(false) },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    ScheduleEmptyState(
                                        onReturnToToday = if (!state.isToday) {
                                            { screenModel.selectToday() }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                            else -> {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(bottom = LocalFloatingPillPadding.current),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    // Premieres section
                                    if (visiblePremieres.isNotEmpty()) {
                                        item(key = "premieres_header") {
                                            ScheduleSectionHeader(
                                                title = stringResource(AYMR.strings.schedule_premieres_title),
                                            )
                                        }
                                        items(
                                            items = visiblePremieres,
                                            key = { "prem_${it.id}" },
                                            contentType = { "schedule_premiere_item" },
                                        ) { item ->
                                            ScheduleEpisodeCard(
                                                item = item,
                                                inLibrary = item.mediaId in libraryIds,
                                                onClick = {
                                                    screenModel.resolveAndOpenAnime(
                                                        item,
                                                        navigator,
                                                    )
                                                },
                                            )
                                        }
                                    }

                                    // Upcoming episodes section
                                    if (visibleEpisodes.isNotEmpty()) {
                                        item(key = "episodes_header") {
                                            ScheduleSectionHeader(
                                                title = stringResource(AYMR.strings.schedule_episodes_title),
                                            )
                                        }
                                        items(
                                            items = visibleEpisodes,
                                            key = { "ep_${it.id}" },
                                            contentType = { "schedule_episode_item" },
                                        ) { item ->
                                            ScheduleEpisodeCard(
                                                item = item,
                                                inLibrary = item.mediaId in libraryIds,
                                                onClick = {
                                                    screenModel.resolveAndOpenAnime(
                                                        item,
                                                        navigator,
                                                    )
                                                },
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
    inLibraryOnly: Boolean,
    onSelectInLibraryOnly: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = CinematicTokens.OuterMarginPhone,
                end = CinematicTokens.OuterMarginPhone,
                top = 12.dp,
                bottom = 4.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(AYMR.strings.label_schedule),
                style = CinematicTokens.ScreenHeadingStyle,
                color = CinematicTokens.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CinematicFilterChip(
                selected = !inLibraryOnly,
                onClick = { onSelectInLibraryOnly(false) },
                label = stringResource(AYMR.strings.schedule_all_airing),
            )
            CinematicFilterChip(
                selected = inLibraryOnly,
                onClick = { onSelectInLibraryOnly(true) },
                label = stringResource(MR.strings.in_library),
            )
        }
    }
}
