package eu.kanade.presentation.history.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.history.manga.components.MangaHistoryItem
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.util.animateItemFastScroll
import eu.kanade.tachiyomi.ui.history.manga.MangaHistoryScreenModel
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.FastScrollLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.plus
import java.time.LocalDate

@Composable
fun MangaHistoryScreen(
    state: MangaHistoryScreenModel.State,
    snackbarHostState: SnackbarHostState,
    onClickCover: (mangaId: Long) -> Unit,
    onClickResume: (mangaId: Long, chapterId: Long) -> Unit,
    onClickFavorite: (mangaId: Long) -> Unit,
    onDialogChange: (MangaHistoryScreenModel.Dialog?) -> Unit,
    searchQuery: String? = null,
    onClearSearch: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val maxWidth = recommendedContentMaxWidth()

    Scaffold(
        containerColor = CinematicTokens.Canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        val mergedPadding = innerPadding + contentPadding
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                state.list.let { list ->
                    if (list == null) {
                        MangaHistoryLoadingSkeleton(Modifier.padding(mergedPadding))
                    } else if (list.isEmpty()) {
                        val hasQuery = !searchQuery.isNullOrEmpty()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(mergedPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            CinematicEmptyState(
                                title = stringResource(
                                    if (hasQuery) {
                                        MR.strings.no_results_found
                                    } else {
                                        MR.strings
                                            .information_no_recent_manga
                                    },
                                ),
                                subtitle = if (hasQuery) {
                                    "No reading history entries matched \"$searchQuery\"."
                                } else {
                                    "Chapters you open in the reader will appear here unless incognito mode is enabled."
                                },
                                icon = if (hasQuery) Icons.Outlined.SearchOff else Icons.Outlined.History,
                                actionText = if (hasQuery && onClearSearch != null) "Clear search" else null,
                                onActionClick = onClearSearch,
                            )
                        }
                    } else {
                        MangaHistoryScreenContent(
                            history = list,
                            contentPadding = mergedPadding + PaddingValues(bottom = 24.dp),
                            onClickCover = { history -> onClickCover(history.mangaId) },
                            onClickResume = { history -> onClickResume(history.mangaId, history.chapterId) },
                            onClickDelete = { item -> onDialogChange(MangaHistoryScreenModel.Dialog.Delete(item)) },
                            onClickFavorite = { history -> onClickFavorite(history.mangaId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaHistoryLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = CinematicTokens.RowHorizontalPadding, vertical = 12.dp),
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
                        .width(52.dp)
                        .aspectRatio(CinematicTokens.PosterAspectRatio),
                    shape = CinematicTokens.ShapePosterV2,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CinematicShimmerBox(modifier = Modifier.fillMaxWidth(0.7f).height(16.dp))
                    CinematicShimmerBox(modifier = Modifier.fillMaxWidth(0.5f).height(14.dp))
                    CinematicShimmerBox(modifier = Modifier.fillMaxWidth(0.4f).height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun MangaHistoryScreenContent(
    history: List<MangaHistoryUiModel>,
    contentPadding: PaddingValues,
    onClickCover: (MangaHistoryWithRelations) -> Unit,
    onClickResume: (MangaHistoryWithRelations) -> Unit,
    onClickDelete: (MangaHistoryWithRelations) -> Unit,
    onClickFavorite: (MangaHistoryWithRelations) -> Unit,
) {
    FastScrollLazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        items(
            items = history,
            key = {
                when (it) {
                    is MangaHistoryUiModel.Header -> "historyHeader-${it.date}"
                    is MangaHistoryUiModel.Item -> "history-${it.item.id}-${it.item.chapterId}"
                }
            },
            contentType = {
                when (it) {
                    is MangaHistoryUiModel.Header -> "header"
                    is MangaHistoryUiModel.Item -> "item"
                }
            },
        ) { item ->
            when (item) {
                is MangaHistoryUiModel.Header -> {
                    Text(
                        text = relativeDateText(item.date),
                        style = CinematicTokens.OverlineStyle,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier
                            .animateItemFastScroll()
                            .semantics { heading() }
                            .padding(
                                start = CinematicTokens.RowHorizontalPadding,
                                end = CinematicTokens.RowHorizontalPadding,
                                top = 16.dp,
                                bottom = 6.dp,
                            ),
                    )
                }
                is MangaHistoryUiModel.Item -> {
                    val value = item.item
                    MangaHistoryItem(
                        modifier = Modifier.animateItemFastScroll(),
                        history = value,
                        chapterName = item.chapterName,
                        scanlator = item.scanlator,
                        lastPageRead = item.lastPageRead,
                        isChapterRead = item.isChapterRead,
                        sourceName = item.sourceName,
                        onClickCover = { onClickCover(value) },
                        onClickResume = { onClickResume(value) },
                        onClickDelete = { onClickDelete(value) },
                        onClickFavorite = { onClickFavorite(value) },
                    )
                }
            }
        }
    }
}

sealed interface MangaHistoryUiModel {
    data class Header(val date: LocalDate) : MangaHistoryUiModel
    data class Item(
        val item: MangaHistoryWithRelations,
        val chapterName: String? = null,
        val scanlator: String? = null,
        val lastPageRead: Long = 0L,
        val isChapterRead: Boolean = false,
        val sourceName: String = "",
    ) : MangaHistoryUiModel
}

@PreviewLightDark
@Composable
internal fun HistoryScreenPreviews(
    @PreviewParameter(MangaHistoryScreenModelStateProvider::class)
    historyState: MangaHistoryScreenModel.State,
) {
    TachiyomiPreviewTheme {
        MangaHistoryScreen(
            state = historyState,
            snackbarHostState = SnackbarHostState(),
            searchQuery = null,
            onClickCover = {},
            onClickResume = { _, _ -> run {} },
            onDialogChange = {},
            onClickFavorite = {},
        )
    }
}
