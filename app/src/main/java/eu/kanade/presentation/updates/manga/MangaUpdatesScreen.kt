package eu.kanade.presentation.updates.manga

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import eu.kanade.presentation.entries.components.EntryBottomActionMenu
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesFilter
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesItem
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesScreenModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.util.plus
import java.time.LocalDate
import kotlin.time.Duration.Companion.seconds

@Composable
fun MangaUpdateScreen(
    state: MangaUpdatesScreenModel.State,
    snackbarHostState: SnackbarHostState,
    lastUpdated: Long,
    onClickCover: (MangaUpdatesItem) -> Unit,
    onSelectAll: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,
    onUpdateLibrary: () -> Boolean,
    onMultiBookmarkClicked: (List<MangaUpdatesItem>, bookmark: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<MangaUpdatesItem>, read: Boolean) -> Unit,
    onMultiDeleteClicked: (List<MangaUpdatesItem>) -> Unit,
    onUpdateSelected: (MangaUpdatesItem, Boolean, Boolean, Boolean) -> Unit,
    onOpenChapter: (MangaUpdatesItem) -> Unit,
    onFilterChange: (MangaUpdatesFilter) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(),
) {
    BackHandler(enabled = state.selectionMode, onBack = { onSelectAll(false) })

    val maxWidth = recommendedContentMaxWidth()
    val floatingPillPadding = LocalFloatingPillPadding.current

    Scaffold(
        containerColor = CinematicTokens.Canvas,
        bottomBar = {
            MangaUpdatesBottomBar(
                selected = state.selected,
                onMultiBookmarkClicked = onMultiBookmarkClicked,
                onMultiMarkAsReadClicked = onMultiMarkAsReadClicked,
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = floatingPillPadding),
            )
        },
    ) { innerPadding ->
        val mergedPadding = innerPadding + contentPadding
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                when {
                    state.isLoading -> MangaUpdatesLoadingSkeleton(Modifier.padding(mergedPadding))
                    else -> {
                        val uiModels = remember(state.items, state.filter) { state.getUiModel() }
                        if (!state.selectionMode) {
                            MangaUpdatesFilterRow(
                                activeFilter = state.filter,
                                totalCount = state.items.size,
                                unreadCount = state.items.count { !it.update.read },
                                bookmarkedCount = state.items.count { it.update.bookmark },
                                onSelectFilter = onFilterChange,
                                modifier = Modifier.padding(top = mergedPadding.calculateTopPadding()),
                            )
                            HorizontalDivider(color = CinematicTokens.Divider)
                        }
                        if (uiModels.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(bottom = mergedPadding.calculateBottomPadding()),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (state.items.isEmpty()) {
                                    CinematicEmptyState(
                                        title = "No recent chapter updates",
                                        subtitle =
                                        "Refresh your library to check enabled sources for newly discovered " +
                                            "chapters.",
                                        icon = Icons.Outlined.Update,
                                        actionText = "Refresh library",
                                        onActionClick = { onUpdateLibrary() },
                                    )
                                } else {
                                    CinematicEmptyState(
                                        title = "No matching updates",
                                        subtitle = "No discovered chapters match the active filter.",
                                        icon = Icons.Outlined.FilterAltOff,
                                        actionText = "Show all",
                                        onActionClick = { onFilterChange(MangaUpdatesFilter.ALL) },
                                    )
                                }
                            }
                        } else {
                            val scope = rememberCoroutineScope()
                            var isRefreshing by remember { mutableStateOf(false) }

                            PullRefresh(
                                refreshing = isRefreshing,
                                onRefresh = {
                                    val started = onUpdateLibrary()
                                    if (!started) return@PullRefresh
                                    scope.launch {
                                        isRefreshing = true
                                        delay(1.seconds)
                                        isRefreshing = false
                                    }
                                },
                                enabled = !state.selectionMode,
                                indicatorPadding = PaddingValues(bottom = mergedPadding.calculateBottomPadding()),
                                modifier = Modifier.weight(1f),
                            ) {
                                FastScrollLazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        bottom = mergedPadding.calculateBottomPadding() + 24.dp + floatingPillPadding,
                                    ),
                                ) {
                                    mangaUpdatesLastUpdatedItem(lastUpdated)

                                    mangaUpdatesUiItems(
                                        uiModels = uiModels,
                                        selectionMode = state.selectionMode,
                                        onUpdateSelected = onUpdateSelected,
                                        onClickCover = onClickCover,
                                        onClickUpdate = onOpenChapter,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaUpdatesFilterRow(
    activeFilter: MangaUpdatesFilter,
    totalCount: Int,
    unreadCount: Int,
    bookmarkedCount: Int,
    onSelectFilter: (MangaUpdatesFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CinematicFilterChip(
            selected = activeFilter == MangaUpdatesFilter.ALL,
            onClick = { onSelectFilter(MangaUpdatesFilter.ALL) },
            label = if (totalCount > 0) "All ($totalCount)" else "All",
        )
        CinematicFilterChip(
            selected = activeFilter == MangaUpdatesFilter.UNREAD,
            onClick = { onSelectFilter(MangaUpdatesFilter.UNREAD) },
            label = if (unreadCount > 0) "Unread ($unreadCount)" else "Unread",
        )
        CinematicFilterChip(
            selected = activeFilter == MangaUpdatesFilter.BOOKMARKED,
            onClick = { onSelectFilter(MangaUpdatesFilter.BOOKMARKED) },
            label = if (bookmarkedCount > 0) "Bookmarked ($bookmarkedCount)" else "Bookmarked",
        )
    }
}

@Composable
private fun MangaUpdatesLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        repeat(6) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .width(48.dp)
                        .aspectRatio(CinematicTokens.PosterAspectRatio),
                    shape = CinematicTokens.ShapePoster,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CinematicShimmerBox(modifier = Modifier.fillMaxWidth(0.65f).height(16.dp))
                    CinematicShimmerBox(modifier = Modifier.fillMaxWidth(0.45f).height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun MangaUpdatesBottomBar(
    selected: List<MangaUpdatesItem>,
    onMultiBookmarkClicked: (List<MangaUpdatesItem>, bookmark: Boolean) -> Unit,
    onMultiMarkAsReadClicked: (List<MangaUpdatesItem>, read: Boolean) -> Unit,
) {
    EntryBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = Modifier.fillMaxWidth(),
        onBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected, true)
        }.takeIf { selected.fastAny { !it.update.bookmark } },
        onRemoveBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected, false)
        }.takeIf { selected.fastAll { it.update.bookmark } },
        onMarkAsViewedClicked = {
            onMultiMarkAsReadClicked(selected, true)
        }.takeIf { selected.fastAny { !it.update.read } },
        onMarkAsUnviewedClicked = {
            onMultiMarkAsReadClicked(selected, false)
        }.takeIf { selected.fastAny { it.update.read || it.update.lastPageRead > 0L } },
        onDeleteClicked = null,
        isManga = true,
    )
}

sealed interface MangaUpdatesUiModel {
    data class Header(val date: LocalDate) : MangaUpdatesUiModel
    data class MangaGroup(
        val date: LocalDate,
        val mangaId: Long,
        val mangaTitle: String,
        val sourceName: String,
        val coverData: MangaCover,
        val items: List<MangaUpdatesItem>,
    ) : MangaUpdatesUiModel
}
