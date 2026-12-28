package eu.kanade.presentation.browse.manga

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import eu.kanade.presentation.browse.manga.components.BrowseMangaSourceComfortableGrid
import eu.kanade.presentation.browse.manga.components.BrowseMangaSourceCompactGrid
import eu.kanade.presentation.browse.manga.components.BrowseMangaSourceList
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.PosterGridLoadingSkeleton
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.source.MangaSource
import kotlinx.coroutines.flow.StateFlow
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.source.manga.model.StubMangaSource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.entries.manga.LocalMangaSource

@Composable
fun BrowseSourceContent(
    source: MangaSource?,
    mangaList: LazyPagingItems<StateFlow<Manga>>,
    columns: GridCells,
    entries: Int = 0,
    topBarHeight: Int = 0,
    displayMode: LibraryDisplayMode,
    snackbarHostState: SnackbarHostState,
    contentPadding: PaddingValues,
    onWebViewClick: () -> Unit,
    onHelpClick: () -> Unit,
    onLocalSourceHelpClick: () -> Unit,
    onMangaClick: (Manga) -> Unit,
    onMangaLongClick: (Manga) -> Unit,
) {
    val context = LocalContext.current

    val errorState = mangaList.loadState.refresh.takeIf { it is LoadState.Error }
        ?: mangaList.loadState.append.takeIf { it is LoadState.Error }

    val getErrorMessage: (LoadState.Error) -> String = { state ->
        with(context) { state.error.formattedMessage }
    }

    LaunchedEffect(errorState) {
        if (mangaList.itemCount > 0 && errorState != null && errorState is LoadState.Error) {
            val result = snackbarHostState.showSnackbar(
                message = getErrorMessage(errorState),
                actionLabel = context.stringResource(MR.strings.action_retry),
                duration = SnackbarDuration.Indefinite,
            )
            when (result) {
                SnackbarResult.Dismissed -> snackbarHostState.currentSnackbarData?.dismiss()
                SnackbarResult.ActionPerformed -> mangaList.retry()
            }
        }
    }

    val maxWidth = recommendedContentMaxWidth()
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
            if (mangaList.itemCount <= 0 && errorState != null && errorState is LoadState.Error) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CinematicErrorState(
                            title = source?.name ?: "Unable to load source",
                            message = getErrorMessage(errorState),
                            onRetry = if (source is LocalMangaSource) onLocalSourceHelpClick else mangaList::refresh,
                            retryText = stringResource(
                                if (source is LocalMangaSource) {
                                    MR.strings.local_source_help_guide
                                } else {
                                    MR.strings
                                        .action_retry
                                },
                            ),
                        )
                        if (source !is LocalMangaSource) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = CinematicTokens.OuterMarginPhone),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CinematicSecondaryButton(
                                    text = stringResource(MR.strings.action_open_in_web_view),
                                    icon = Icons.Outlined.Public,
                                    onClick = onWebViewClick,
                                    modifier = Modifier.weight(1f),
                                )
                                CinematicOutlinedButton(
                                    text = stringResource(MR.strings.label_help),
                                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                                    onClick = onHelpClick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                return
            }

            if (mangaList.itemCount == 0 && mangaList.loadState.refresh is LoadState.Loading) {
                PosterGridLoadingSkeleton(
                    contentPadding = contentPadding,
                )
                return
            }

            if (mangaList.itemCount == 0 && mangaList.loadState.refresh is LoadState.NotLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CinematicEmptyState(
                        title = stringResource(MR.strings.no_results_found),
                        subtitle = if (source is LocalMangaSource) {
                            "Place manga folders, CBZ/CBR/ZIP archives, or EPUB files in your local manga folder."
                        } else {
                            "Try another query, filter, or listing for ${source?.name ?: "this source"}."
                        },
                        icon = Icons.Outlined.SearchOff,
                        actionText = if (source is LocalMangaSource) {
                            stringResource(MR.strings.local_source_help_guide)
                        } else {
                            stringResource(MR.strings.action_retry)
                        },
                        onActionClick = if (source is LocalMangaSource) onLocalSourceHelpClick else mangaList::refresh,
                    )
                }
                return
            }

            when (displayMode) {
                LibraryDisplayMode.ComfortableGrid -> {
                    BrowseMangaSourceComfortableGrid(
                        mangaList = mangaList,
                        columns = columns,
                        contentPadding = contentPadding,
                        onMangaClick = onMangaClick,
                        onMangaLongClick = onMangaLongClick,
                    )
                }
                LibraryDisplayMode.List -> {
                    BrowseMangaSourceList(
                        mangaList = mangaList,
                        entries = entries,
                        topBarHeight = topBarHeight,
                        contentPadding = contentPadding,
                        onMangaClick = onMangaClick,
                        onMangaLongClick = onMangaLongClick,
                    )
                }
                LibraryDisplayMode.CompactGrid, LibraryDisplayMode.CoverOnlyGrid -> {
                    BrowseMangaSourceCompactGrid(
                        mangaList = mangaList,
                        columns = columns,
                        contentPadding = contentPadding,
                        onMangaClick = onMangaClick,
                        onMangaLongClick = onMangaLongClick,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MissingSourceScreen(
    source: StubMangaSource,
    navigateUp: () -> Unit,
) {
    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                title = source.name,
                navigateUp = navigateUp,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .padding(paddingValues),
            contentAlignment = Alignment.Center,
        ) {
            CinematicEmptyState(
                title = source.name,
                subtitle = stringResource(MR.strings.source_not_installed, source.toString()),
            )
        }
    }
}
