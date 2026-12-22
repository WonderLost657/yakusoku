package eu.kanade.presentation.browse.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.browse.GlobalSearchLoadingResultItem
import eu.kanade.presentation.browse.GlobalSearchResultItem
import eu.kanade.presentation.browse.manga.components.GlobalMangaSearchCardRow
import eu.kanade.presentation.browse.manga.components.GlobalMangaSearchToolbar
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchItemResult
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSearchScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter
import eu.kanade.tachiyomi.util.system.LocaleHelper
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun GlobalMangaSearchScreen(
    state: MangaSearchScreenModel.State,
    navigateUp: () -> Unit,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    onChangeSearchFilter: (MangaSourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickSource: (CatalogueSource) -> Unit,
    onClickItem: (Manga) -> Unit,
    onLongClickItem: (Manga) -> Unit,
    onCancelSearch: (() -> Unit)? = null,
    onRetrySource: ((CatalogueSource) -> Unit)? = null,
    onResetFilters: (() -> Unit)? = null,
) {
    val maxWidth = recommendedContentMaxWidth()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            topBar = { scrollBehavior ->
                GlobalMangaSearchToolbar(
                    searchQuery = state.searchQuery,
                    progress = state.progress,
                    total = state.total,
                    navigateUp = navigateUp,
                    onChangeSearchQuery = onChangeSearchQuery,
                    onSearch = onSearch,
                    sourceFilter = state.sourceFilter,
                    onChangeSearchFilter = onChangeSearchFilter,
                    onlyShowHasResults = state.onlyShowHasResults,
                    onToggleResults = onToggleResults,
                    scrollBehavior = scrollBehavior,
                    onCancelSearch = onCancelSearch,
                )
            },
        ) { paddingValues ->
            GlobalSearchContent(
                items = state.filteredItems,
                contentPadding = paddingValues,
                getManga = getManga,
                onClickSource = onClickSource,
                onClickItem = onClickItem,
                onLongClickItem = onLongClickItem,
                onRetrySource = onRetrySource,
                totalSourcesQueried = state.total,
                isSearching = state.isSearching,
                hasQuery = !state.searchQuery.isNullOrBlank(),
                onResetFilters = onResetFilters,
            )
        }
    }
}

@Composable
internal fun GlobalSearchContent(
    items: Map<CatalogueSource, MangaSearchItemResult>,
    contentPadding: PaddingValues,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickSource: (CatalogueSource) -> Unit,
    onClickItem: (Manga) -> Unit,
    onLongClickItem: (Manga) -> Unit,
    fromSourceId: Long? = null,
    onRetrySource: ((CatalogueSource) -> Unit)? = null,
    totalSourcesQueried: Int = items.size,
    isSearching: Boolean = false,
    hasQuery: Boolean = true,
    onResetFilters: (() -> Unit)? = null,
) {
    val listState = rememberLazyListState()

    if (items.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .padding(contentPadding),
            contentAlignment = Alignment.Center,
        ) {
            when {
                totalSourcesQueried == 0 && !hasQuery -> {
                    CinematicEmptyState(
                        title = "Search manga sources",
                        subtitle = "Enter a title, author, or tag and press Search to query your enabled sources.",
                        icon = Icons.Outlined.Search,
                    )
                }
                totalSourcesQueried == 0 && hasQuery -> {
                    CinematicEmptyState(
                        title = "No enabled manga sources",
                        subtitle = "Enable languages, unfilter pinned sources, or add local manga to search.",
                        icon = Icons.Outlined.SearchOff,
                        actionText = if (onResetFilters != null) "Reset filters" else null,
                        onActionClick = onResetFilters,
                    )
                }
                else -> {
                    CinematicEmptyState(
                        title = stringResource(MR.strings.no_results_found),
                        subtitle = if (isSearching) {
                            "Waiting for remaining sources..."
                        } else {
                            "No matching manga were returned by the filtered sources."
                        },
                        icon = Icons.Outlined.SearchOff,
                        actionText = if (!isSearching && onResetFilters != null) "Show all sources" else null,
                        onActionClick = onResetFilters,
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas),
        contentPadding = contentPadding,
    ) {
        items.forEach { (source, result) ->
            item(key = source.id) {
                val countSuffix = (result as? MangaSearchItemResult.Success)?.let {
                    if (it.result.isNotEmpty()) " (${it.result.size})" else ""
                }.orEmpty()
                GlobalSearchResultItem(
                    title = (
                        fromSourceId?.let {
                            "▶ ${source.name}".takeIf { source.id == fromSourceId }
                        } ?: source.name
                        ) +
                        countSuffix,
                    subtitle = LocaleHelper.getLocalizedDisplayName(source.lang),
                    onClick = { onClickSource(source) },
                    modifier = Modifier.animateItem(),
                ) {
                    when (result) {
                        MangaSearchItemResult.Loading -> {
                            GlobalSearchLoadingResultItem()
                        }
                        is MangaSearchItemResult.Success -> {
                            GlobalMangaSearchCardRow(
                                titles = result.result,
                                getManga = getManga,
                                onClick = onClickItem,
                                onLongClick = onLongClickItem,
                            )
                        }
                        is MangaSearchItemResult.Error -> {
                            Surface(
                                shape = CinematicTokens.ShapeCard,
                                color = CinematicTokens.Surface,
                                border = BorderStroke(1.dp, CinematicTokens.Divider),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = result.throwable.message ?: "Search failed",
                                        style = CinematicTokens.BodySmallStyle,
                                        color = CinematicTokens.Error,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (onRetrySource != null) {
                                        CinematicSecondaryButton(
                                            text = stringResource(MR.strings.action_retry),
                                            icon = Icons.Outlined.Refresh,
                                            onClick = { onRetrySource(source) },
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
}
