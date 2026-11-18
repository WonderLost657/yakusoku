package eu.kanade.presentation.entries.anime

import eu.kanade.presentation.feedback.AnimeFeedbackButtons
import eu.kanade.domain.feedback.FeedbackTarget
import androidx.activity.compose.BackHandler
import eu.kanade.presentation.theme.rememberContentReplacementMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.util.fastAll
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastMap
import aniyomi.domain.anime.SeasonAnime
import aniyomi.domain.anime.SeasonDisplayMode
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.entries.anime.model.episodesFiltered
import eu.kanade.domain.entries.anime.model.seasonsFiltered
import eu.kanade.presentation.components.relativeDateTimeText
import eu.kanade.presentation.entries.EntryScreenItem
import eu.kanade.presentation.entries.anime.components.AnimeActionRow
import eu.kanade.presentation.entries.anime.components.formatEpisodeTime
import eu.kanade.presentation.entries.anime.components.AnimeEpisodeListItem
import eu.kanade.presentation.entries.anime.components.AnimeInfoBox
import eu.kanade.presentation.entries.anime.components.AnimePlayResumeHeroButton
import eu.kanade.presentation.entries.anime.components.AnimeSeasonListItem
import eu.kanade.presentation.entries.anime.components.ExpandableAnimeDescription
import eu.kanade.presentation.entries.anime.components.NextEpisodeAiringListItem
import eu.kanade.presentation.entries.components.EntryBottomActionMenu
import eu.kanade.presentation.entries.components.EntryToolbar
import eu.kanade.presentation.entries.components.ItemHeader
import eu.kanade.presentation.entries.components.MissingItemCountListItem
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.source.anime.getNameForAnimeInfo
import eu.kanade.tachiyomi.ui.browse.anime.extension.details.AnimeSourcePreferencesScreen
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import eu.kanade.tachiyomi.ui.entries.anime.AnimeSeasonItem
import eu.kanade.tachiyomi.ui.entries.anime.EpisodeList
import eu.kanade.tachiyomi.util.system.copyToClipboard
import kotlinx.coroutines.delay
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.service.missingEntriesCount
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.model.StubAnimeSource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.FastScrollLazyVerticalGrid
import tachiyomi.presentation.core.components.TwoPanelBox
import tachiyomi.presentation.core.components.material.ExtendedFloatingActionButton
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.shouldExpandFAB
import java.util.concurrent.TimeUnit

@Composable
fun AnimeScreen(
    state: AnimeScreenModel.State.Success,
    snackbarHostState: SnackbarHostState,
    isTabletUi: Boolean,
    episodeSwipeStartAction: LibraryPreferences.EpisodeSwipeAction,
    episodeSwipeEndAction: LibraryPreferences.EpisodeSwipeAction,
    showNextEpisodeAirTime: Boolean,
    alwaysUseExternalPlayer: Boolean,
    navigateUp: () -> Unit,
    onEpisodeClicked: (episode: Episode, alt: Boolean) -> Unit,
    onAddToLibraryClicked: () -> Unit,
    onTrackingClicked: (() -> Unit)?,

    // For tags menu
    onTagSearch: (String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueWatching: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditFetchIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    changeAnimeSkipIntro: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Episode>, bookmarked: Boolean) -> Unit,
    onMultiFillermarkClicked: (List<Episode>, fillermarked: Boolean) -> Unit,
    onMultiMarkAsSeenClicked: (List<Episode>, markAsSeen: Boolean) -> Unit,
    onMarkPreviousAsSeenClicked: (Episode) -> Unit,

    // For episode swipe
    onEpisodeSwipe: (EpisodeList.Item, LibraryPreferences.EpisodeSwipeAction) -> Unit,

    // Episode selection
    onEpisodeSelected: (EpisodeList.Item, Boolean, Boolean, Boolean) -> Unit,
    onAllEpisodeSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,

    // Season clicked
    onSeasonClicked: (SeasonAnime) -> Unit,
    onContinueWatchingClicked: ((SeasonAnime) -> Unit)?,

    // Related anime clicked
    onRelatedAnimeClicked: (Anime) -> Unit,
    onRelatedAnimeLongClicked: (Anime) -> Unit,
    relatedAnimeDisplayMode: LibraryDisplayMode,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
    onSelectTab: (Int) -> Unit = {},
    onSelectSource: (Long?) -> Unit = {},
    onSelectProviderCandidate: (SAnime) -> Unit = {},
) {
    val context = LocalContext.current
    val onCopyTagToClipboard: (tag: String) -> Unit = {
        if (it.isNotEmpty()) {
            context.copyToClipboard(it, it)
        }
    }

    val navigator = LocalNavigator.currentOrThrow
    val onSettingsClicked: (() -> Unit)? = {
        navigator.push(AnimeSourcePreferencesScreen(state.source.id))
    }.takeIf { state.source is ConfigurableAnimeSource }

    if (!isTabletUi) {
        AnimeScreenSmallImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            episodeSwipeStartAction = episodeSwipeStartAction,
            episodeSwipeEndAction = episodeSwipeEndAction,
            showNextEpisodeAirTime = showNextEpisodeAirTime,
            alwaysUseExternalPlayer = alwaysUseExternalPlayer,
            navigateUp = navigateUp,
            onEpisodeClicked = onEpisodeClicked,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onTrackingClicked = onTrackingClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterClicked = onFilterButtonClicked,
            onRefresh = onRefresh,
            onContinueWatching = onContinueWatching,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            onMigrateClicked = onMigrateClicked,
            changeAnimeSkipIntro = changeAnimeSkipIntro,
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiFillermarkClicked = onMultiFillermarkClicked,
            onMultiMarkAsSeenClicked = onMultiMarkAsSeenClicked,
            onMarkPreviousAsSeenClicked = onMarkPreviousAsSeenClicked,
            onEpisodeSwipe = onEpisodeSwipe,
            onEpisodeSelected = onEpisodeSelected,
            onAllEpisodeSelected = onAllEpisodeSelected,
            onInvertSelection = onInvertSelection,
            onSettingsClicked = onSettingsClicked,
            onSeasonClicked = onSeasonClicked,
            onClickContinueWatching = onContinueWatchingClicked,
            onRelatedAnimeClicked = onRelatedAnimeClicked,
            onRelatedAnimeLongClicked = onRelatedAnimeLongClicked,
            relatedAnimeDisplayMode = relatedAnimeDisplayMode,
            onRefreshAnilistTracking = onRefreshAnilistTracking,
            onEditAnilistTracking = onEditAnilistTracking,
            onSelectTab = onSelectTab,
            onSelectSource = onSelectSource,
            onSelectProviderCandidate = onSelectProviderCandidate,
        )
    } else {
        AnimeScreenLargeImpl(
            state = state,
            snackbarHostState = snackbarHostState,
            episodeSwipeStartAction = episodeSwipeStartAction,
            episodeSwipeEndAction = episodeSwipeEndAction,
            showNextEpisodeAirTime = showNextEpisodeAirTime,
            alwaysUseExternalPlayer = alwaysUseExternalPlayer,
            navigateUp = navigateUp,
            onEpisodeClicked = onEpisodeClicked,
            onAddToLibraryClicked = onAddToLibraryClicked,
            onTrackingClicked = onTrackingClicked,
            onTagSearch = onTagSearch,
            onCopyTagToClipboard = onCopyTagToClipboard,
            onFilterButtonClicked = onFilterButtonClicked,
            onRefresh = onRefresh,
            onContinueWatching = onContinueWatching,
            onSearch = onSearch,
            onCoverClicked = onCoverClicked,
            onShareClicked = onShareClicked,
            onEditCategoryClicked = onEditCategoryClicked,
            onEditIntervalClicked = onEditFetchIntervalClicked,
            changeAnimeSkipIntro = changeAnimeSkipIntro,
            onMigrateClicked = onMigrateClicked,
            onMultiBookmarkClicked = onMultiBookmarkClicked,
            onMultiFillermarkClicked = onMultiFillermarkClicked,
            onMultiMarkAsSeenClicked = onMultiMarkAsSeenClicked,
            onMarkPreviousAsSeenClicked = onMarkPreviousAsSeenClicked,
            onEpisodeSwipe = onEpisodeSwipe,
            onEpisodeSelected = onEpisodeSelected,
            onAllEpisodeSelected = onAllEpisodeSelected,
            onInvertSelection = onInvertSelection,
            onSettingsClicked = onSettingsClicked,
            onSeasonClicked = onSeasonClicked,
            onClickContinueWatching = onContinueWatchingClicked,
            onRelatedAnimeClicked = onRelatedAnimeClicked,
            onRelatedAnimeLongClicked = onRelatedAnimeLongClicked,
            relatedAnimeDisplayMode = relatedAnimeDisplayMode,
            onRefreshAnilistTracking = onRefreshAnilistTracking,
            onEditAnilistTracking = onEditAnilistTracking,
            onSelectTab = onSelectTab,
            onSelectSource = onSelectSource,
            onSelectProviderCandidate = onSelectProviderCandidate,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnimeScreenSmallImpl(
    state: AnimeScreenModel.State.Success,
    snackbarHostState: SnackbarHostState,
    episodeSwipeStartAction: LibraryPreferences.EpisodeSwipeAction,
    episodeSwipeEndAction: LibraryPreferences.EpisodeSwipeAction,
    showNextEpisodeAirTime: Boolean,
    alwaysUseExternalPlayer: Boolean,
    navigateUp: () -> Unit,
    onEpisodeClicked: (Episode, Boolean) -> Unit,
    onAddToLibraryClicked: () -> Unit,
    onTrackingClicked: (() -> Unit)?,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueWatching: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    changeAnimeSkipIntro: (() -> Unit)?,
    onSettingsClicked: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Episode>, bookmarked: Boolean) -> Unit,
    onMultiFillermarkClicked: (List<Episode>, fillermarked: Boolean) -> Unit,
    onMultiMarkAsSeenClicked: (List<Episode>, markAsSeen: Boolean) -> Unit,
    onMarkPreviousAsSeenClicked: (Episode) -> Unit,

    // For episode swipe
    onEpisodeSwipe: (EpisodeList.Item, LibraryPreferences.EpisodeSwipeAction) -> Unit,

    // Episode selection
    onEpisodeSelected: (EpisodeList.Item, Boolean, Boolean, Boolean) -> Unit,
    onAllEpisodeSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,

    // Season clicked
    onSeasonClicked: (SeasonAnime) -> Unit,
    onClickContinueWatching: ((SeasonAnime) -> Unit)?,

    // Related anime clicked
    onRelatedAnimeClicked: (Anime) -> Unit,
    onRelatedAnimeLongClicked: (Anime) -> Unit,
    relatedAnimeDisplayMode: LibraryDisplayMode,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
    onSelectTab: (Int) -> Unit = {},
    onSelectSource: (Long?) -> Unit = {},
    onSelectProviderCandidate: (SAnime) -> Unit = {},
) {
    val density = LocalDensity.current
    val offsetGridPaddingPx = with(density) { GRID_PADDING.roundToPx() }
    val gridSize = remember(state.anime) { state.anime.seasonDisplayGridSize }

    val itemListState = rememberLazyGridState()

    val seasons = remember(state) { state.processedSeasons }
    val episodeOpacity = rememberContentReplacementMotion(state.anime.id)
    val episodeMotion = if (episodeOpacity.isRunning) Modifier.graphicsLayer { alpha = episodeOpacity.value } else Modifier
    val episodes = remember(state) { state.processedEpisodes }
    val listItem = remember(state) { state.episodeListItems }
    val hasFilters = remember(state) {
        when (state.anime.fetchType) {
            FetchType.Seasons -> state.anime.seasonsFiltered()
            FetchType.Episodes -> state.anime.episodesFiltered()
        }
    }

    var toolbarHeight by remember { mutableIntStateOf(0) }

    val isAnySelected by remember {
        derivedStateOf {
            episodes.fastAny { it.selected }
        }
    }

    BackHandler(onBack = {
        if (isAnySelected) {
            onAllEpisodeSelected(false)
        } else {
            navigateUp()
        }
    })

    BoxWithConstraints {
        val density = LocalDensity.current
        val containerHeightPx = with(density) { this@BoxWithConstraints.maxHeight.roundToPx() }
        Scaffold(
            topBar = {
                val selectedEpisodeCount: Int = remember(episodes) {
                    episodes.count { it.selected }
                }
                val isFirstItemVisible by remember {
                    derivedStateOf { itemListState.firstVisibleItemIndex == 0 }
                }
                val isFirstItemScrolled by remember {
                    derivedStateOf { itemListState.firstVisibleItemScrollOffset > 0 }
                }
                val titleAlpha by animateFloatAsState(
                    if (!isFirstItemVisible) 1f else 0f,
                    label = "Top Bar Title",
                )
                val backgroundAlpha by animateFloatAsState(
                    if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
                    label = "Top Bar Background",
                )
                EntryToolbar(
                    title = state.anime.title,
                    hasFilters = hasFilters,
                    navigateUp = navigateUp,
                    onClickDownload = null,
                    onClickFilter = onFilterClicked,
                    onClickShare = onShareClicked,
                    onClickEditCategory = onEditCategoryClicked,
                    onClickEditInterval = onEditIntervalClicked,
                    onClickRefresh = onRefresh,
                    onClickMigrate = onMigrateClicked,
                    onClickSettings = onSettingsClicked,
                    changeAnimeSkipIntro = changeAnimeSkipIntro,
                    actionModeCounter = selectedEpisodeCount,
                    onCancelActionMode = { onAllEpisodeSelected(false) },
                    onSelectAll = { onAllEpisodeSelected(true) },
                    onInvertSelection = { onInvertSelection() },
                    titleAlphaProvider = { titleAlpha },
                    backgroundAlphaProvider = { backgroundAlpha },
                    isManga = false,
                    modifier = Modifier.onSizeChanged { toolbarHeight = it.height },
                )
            },
            bottomBar = {
                val selectedEpisodes = remember(episodes) {
                    episodes.filter { it.selected }
                }
                SharedAnimeBottomActionMenu(
                    selected = selectedEpisodes,
                    onEpisodeClicked = onEpisodeClicked,
                    onMultiBookmarkClicked = onMultiBookmarkClicked,
                    onMultiFillermarkClicked = onMultiFillermarkClicked,
                    onMultiMarkAsSeenClicked = onMultiMarkAsSeenClicked,
                    onMarkPreviousAsSeenClicked = onMarkPreviousAsSeenClicked,
                    fillFraction = 1f,
                    alwaysUseExternalPlayer = alwaysUseExternalPlayer,
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                val hasScrolledPastHero by remember {
                    derivedStateOf {
                        itemListState.firstVisibleItemIndex >= 2
                    }
                }
                val isFABVisible = remember(episodes) {
                    episodes.fastAny { !it.episode.seen } && !isAnySelected
                } && hasScrolledPastHero
                AnimatedVisibility(
                    visible = isFABVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ExtendedFloatingActionButton(
                        text = {
                            val isWatching = remember(state.episodes) {
                                state.episodes.fastAny { it.episode.seen }
                            }
                            Text(
                                text = stringResource(
                                    if (isWatching) MR.strings.action_resume else MR.strings.action_start,
                                ),
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                            )
                        },
                        onClick = onContinueWatching,
                        expanded = itemListState.shouldExpandFAB(),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            },
        ) { contentPadding ->
            val topPadding = contentPadding.calculateTopPadding()

            PullRefresh(
                refreshing = state.isRefreshingData,
                onRefresh = onRefresh,
                enabled = !isAnySelected,
                indicatorPadding = PaddingValues(top = topPadding),
            ) {
                val layoutDirection = LocalLayoutDirection.current
                FastScrollLazyVerticalGrid(
                    modifier = Modifier.fillMaxHeight(),
                    state = itemListState,
                    columns = if (gridSize == 0) GridCells.Adaptive(128.dp) else GridCells.Fixed(gridSize),
                    contentPadding = PaddingValues(
                        start = GRID_PADDING + contentPadding.calculateStartPadding(layoutDirection),
                        end = GRID_PADDING + contentPadding.calculateEndPadding(layoutDirection),
                        bottom = contentPadding.calculateBottomPadding(),
                    ),
                ) {
                    item(
                        key = EntryScreenItem.INFO_BOX,
                        contentType = EntryScreenItem.INFO_BOX,
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        AnimeInfoBox(
                            isTabletUi = false,
                            appBarPadding = topPadding,
                            anime = state.anime,
                            sourceName = remember { state.source.getNameForAnimeInfo() },
                            isStubSource = remember { state.source is StubAnimeSource },
                            onCoverClick = onCoverClicked,
                            doSearch = onSearch,
                            anilistMedia = state.anilistMedia,
                            anilistTrackingState = state.anilistTrackingState,
                            onRefreshAnilistTracking = onRefreshAnilistTracking,
                            onEditAnilistTracking = onEditAnilistTracking,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                        )
                    }

                    item(
                        key = EntryScreenItem.ACTION_ROW,
                        contentType = EntryScreenItem.ACTION_ROW,
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        AnimeActionRow(
                            favorite = state.anime.favorite,
                            trackingCount = state.trackingCount,
                            onAddToLibraryClicked = onAddToLibraryClicked,
                            onTrackingClicked = onTrackingClicked,
                            feedback = {
                                AnimeFeedbackButtons(remember(state.anime) { FeedbackTarget.anime(state.anime) })
                            },
                            onEditCategory = onEditCategoryClicked,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                        )
                    }

                    if (state.anime.fetchType == FetchType.Episodes && episodes.isNotEmpty()) {
                        item(
                            key = "play_resume_cta",
                            contentType = "play_resume_cta",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            val isWatching = remember(episodes) {
                                episodes.fastAny { it.episode.seen }
                            }
                            val nextEpisode = remember(episodes) {
                                episodes.firstOrNull { !it.episode.seen } ?: episodes.firstOrNull()
                            }
                            val nextLabel = remember(nextEpisode) {
                                nextEpisode?.let { ep ->
                                    val num = ep.episode.episodeNumber
                                    if (num > 0) {
                                        if (num % 1.0 == 0.0) "Ep. ${num.toInt()}" else "Ep. $num"
                                    } else {
                                        null
                                    }
                                }
                            }
                            AnimePlayResumeHeroButton(
                                isWatching = isWatching,
                                nextEpisodeLabel = nextLabel,
                                onClick = onContinueWatching,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }
                    }

                    item(
                        key = "anime_segmented_tabs",
                        contentType = "anime_segmented_tabs",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        AnimeDetailsSegmentedTabs(
                            selectedTab = state.selectedTab,
                            onTabSelected = onSelectTab,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                        )
                    }

                    if (state.selectedTab == 0) {
                        item(
                            key = EntryScreenItem.DESCRIPTION_WITH_TAG,
                            contentType = EntryScreenItem.DESCRIPTION_WITH_TAG,
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            ExpandableAnimeDescription(
                                defaultExpandState = state.isFromSource,
                                description = state.anime.description.takeIf { !it.isNullOrBlank() }
                                    ?: state.anilistMedia?.description,
                                tagsProvider = { state.anime.genre },
                                onTagSearch = onTagSearch,
                                onCopyTagToClipboard = onCopyTagToClipboard,
                                relations = state.relatedAnime,
                                onRelatedClick = onRelatedAnimeClicked,
                                onRelatedLongClick = onRelatedAnimeLongClicked,
                                relatedDisplayMode = relatedAnimeDisplayMode,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                anilistMedia = state.anilistMedia,
                            )
                        }
                    } else {
                        item(
                            key = "anime_source_picker",
                            contentType = "anime_source_picker",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AnimeSourcePicker(
                                selectedSourceId = state.selectedSourceId,
                                availableSources = state.availableExtensionSources,
                                onSourceSelected = onSelectSource,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }

                        if (state.matchingStatus != AnimeScreenModel.MatchingStatus.Idle && state.matchingStatus != AnimeScreenModel.MatchingStatus.Failed) {
                            item(
                                key = "thinking_indicator",
                                contentType = "thinking_indicator",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                ProviderMatchingThinkingIndicator(
                                    status = state.matchingStatus,
                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                )
                            }
                        }

                        if (state.matchingStatus == AnimeScreenModel.MatchingStatus.Failed || state.episodesError != null) {
                            item(
                                key = "source_error_card",
                                contentType = "source_error_card",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                SourceErrorCard(
                                    errorMessage = state.episodesError ?: "No unambiguous provider identity found. Matching failed safely.",
                                    onRetry = onRefresh,
                                    onChangeSource = { onSelectSource(null) },
                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                )
                            }
                        } else if (state.selectedSourceId == null) {
                            item(
                                key = "empty_source_card",
                                contentType = "empty_source_card",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                val navigator = LocalNavigator.currentOrThrow
                                EmptySourceSelectionCard(
                                    hasAvailableSources = state.availableExtensionSources.isNotEmpty(),
                                    onOpenExtensionHub = { navigator.push(ExtensionHubScreen()) },
                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                )
                            }
                        } else if (state.isEpisodesLoading) {
                            item(
                                key = "episodes_loading",
                                contentType = "episodes_loading",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                        } else {
                            if (episodes.isNotEmpty() || seasons.isNotEmpty()) {
                                item(
                                    key = EntryScreenItem.ITEM_HEADER,
                                    contentType = EntryScreenItem.ITEM_HEADER,
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    val missingEpisodesCount = remember(episodes) {
                                        episodes.map { it.episode.episodeNumber }.missingEntriesCount()
                                    }
                                    val missingSeasonsCount = remember(seasons) {
                                        seasons.map { it.seasonAnime.anime.seasonNumber }.missingEntriesCount()
                                    }
                                    ItemHeader(
                                        enabled = !isAnySelected,
                                        itemCount = when (state.anime.fetchType) {
                                            FetchType.Seasons -> seasons.size
                                            FetchType.Episodes -> episodes.size
                                        },
                                        missingItemsCount = maxOf(missingEpisodesCount, missingSeasonsCount),
                                        onClick = onFilterClicked,
                                        isManga = false,
                                        fetchType = state.anime.fetchType,
                                        modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
                                }
                            }

                            when (state.anime.fetchType) {
                                FetchType.Seasons -> {
                                    sharedSeasons(
                                        anime = state.anime,
                                        seasons = seasons,
                                        containerHeight = containerHeightPx - toolbarHeight,
                                        onSeasonClicked = onSeasonClicked,
                                        onClickContinueWatching = onClickContinueWatching,
                                        listItemModifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
                                }

                                FetchType.Episodes -> {
                                    if (state.airingTime > 0L) {
                                        item(
                                            key = EntryScreenItem.AIRING_TIME,
                                            contentType = EntryScreenItem.AIRING_TIME,
                                            span = { GridItemSpan(maxLineSpan) },
                                        ) {
                                            // Handles the second by second countdown
                                            var timer by remember { mutableLongStateOf(state.airingTime) }
                                            LaunchedEffect(key1 = timer) {
                                                if (timer > 0L) {
                                                    delay(1000L)
                                                    timer -= 1000L
                                                }
                                            }
                                            if (timer > 0L &&
                                                showNextEpisodeAirTime &&
                                                state.anime.status.toInt() != SAnime.COMPLETED
                                            ) {
                                                NextEpisodeAiringListItem(
                                                    title = stringResource(
                                                        AYMR.strings.display_mode_episode,
                                                        formatEpisodeNumber(state.airingEpisodeNumber),
                                                    ),
                                                    date = formatTime(state.airingTime, useDayFormat = true),
                                                    modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                                )
                                            }
                                        }
                                    }

                                    sharedEpisodeItems(
                                        anime = state.anime,
                                        episodes = listItem,
                                        isAnyEpisodeSelected = episodes.fastAny { it.selected },
                                        showSummaries = state.showSummaries,
                                        showPreviews = state.showPreviews,
                                        episodeSwipeStartAction = episodeSwipeStartAction,
                                        episodeSwipeEndAction = episodeSwipeEndAction,
                                        onEpisodeClicked = onEpisodeClicked,
                                        onEpisodeSelected = onEpisodeSelected,
                                        onEpisodeSwipe = onEpisodeSwipe,
                                        itemModifier = Modifier.ignorePadding(offsetGridPaddingPx).then(episodeMotion),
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeScreenLargeImpl(
    state: AnimeScreenModel.State.Success,
    snackbarHostState: SnackbarHostState,
    episodeSwipeStartAction: LibraryPreferences.EpisodeSwipeAction,
    episodeSwipeEndAction: LibraryPreferences.EpisodeSwipeAction,
    showNextEpisodeAirTime: Boolean,
    alwaysUseExternalPlayer: Boolean,
    navigateUp: () -> Unit,
    onEpisodeClicked: (Episode, Boolean) -> Unit,
    onAddToLibraryClicked: () -> Unit,
    onTrackingClicked: (() -> Unit)?,

    // For tags menu
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,

    onFilterButtonClicked: () -> Unit,
    onRefresh: () -> Unit,
    onContinueWatching: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,

    // For cover dialog
    onCoverClicked: () -> Unit,

    // For top action menu
    onShareClicked: (() -> Unit)?,
    onEditCategoryClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onMigrateClicked: (() -> Unit)?,
    changeAnimeSkipIntro: (() -> Unit)?,
    onSettingsClicked: (() -> Unit)?,

    // For bottom action menu
    onMultiBookmarkClicked: (List<Episode>, bookmarked: Boolean) -> Unit,
    onMultiFillermarkClicked: (List<Episode>, fillermarked: Boolean) -> Unit,
    onMultiMarkAsSeenClicked: (List<Episode>, markAsSeen: Boolean) -> Unit,
    onMarkPreviousAsSeenClicked: (Episode) -> Unit,

    // For swipe actions
    onEpisodeSwipe: (EpisodeList.Item, LibraryPreferences.EpisodeSwipeAction) -> Unit,

    // Episode selection
    onEpisodeSelected: (EpisodeList.Item, Boolean, Boolean, Boolean) -> Unit,
    onAllEpisodeSelected: (Boolean) -> Unit,
    onInvertSelection: () -> Unit,

    // Season clicked
    onSeasonClicked: (SeasonAnime) -> Unit,
    onClickContinueWatching: ((SeasonAnime) -> Unit)?,

    // Related anime clicked
    onRelatedAnimeClicked: (Anime) -> Unit,
    onRelatedAnimeLongClicked: (Anime) -> Unit,
    relatedAnimeDisplayMode: LibraryDisplayMode,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
    onSelectTab: (Int) -> Unit = {},
    onSelectSource: (Long?) -> Unit = {},
    onSelectProviderCandidate: (SAnime) -> Unit = {},
) {
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val seasons = remember(state) { state.processedSeasons }
    val episodeOpacity = rememberContentReplacementMotion(state.anime.id)
    val episodeMotion = if (episodeOpacity.isRunning) Modifier.graphicsLayer { alpha = episodeOpacity.value } else Modifier
    val episodes = remember(state) { state.processedEpisodes }
    val listItem = remember(state) { state.episodeListItems }

    val isAnySelected by remember {
        derivedStateOf {
            episodes.fastAny { it.selected }
        }
    }

    val insetPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues()
    var topBarHeight by remember { mutableIntStateOf(0) }
    val offsetGridPaddingPx = with(density) { GRID_PADDING.roundToPx() }
    val gridSize = remember(state.anime) { state.anime.seasonDisplayGridSize }

    val itemListState = rememberLazyGridState()
    val hasFilters = remember(state) {
        when (state.anime.fetchType) {
            FetchType.Seasons -> state.anime.seasonsFiltered()
            FetchType.Episodes -> state.anime.episodesFiltered()
        }
    }

    BackHandler(onBack = {
        if (isAnySelected) {
            onAllEpisodeSelected(false)
        } else {
            navigateUp()
        }
    })

    BoxWithConstraints {
        val density = LocalDensity.current
        val containerHeightPx = with(density) { this@BoxWithConstraints.maxHeight.roundToPx() }
        Scaffold(
            topBar = {
                val selectedChapterCount = remember(episodes) {
                    episodes.count { it.selected }
                }
                EntryToolbar(
                    modifier = Modifier.onSizeChanged { topBarHeight = it.height },
                    title = state.anime.title,
                    hasFilters = hasFilters,
                    navigateUp = navigateUp,
                    onClickDownload = null,
                    onClickFilter = onFilterButtonClicked,
                    onClickShare = onShareClicked,
                    onClickEditCategory = onEditCategoryClicked,
                    onClickEditInterval = onEditIntervalClicked,
                    onClickRefresh = onRefresh,
                    onClickMigrate = onMigrateClicked,
                    onCancelActionMode = { onAllEpisodeSelected(false) },
                    onClickSettings = onSettingsClicked,
                    changeAnimeSkipIntro = changeAnimeSkipIntro,
                    actionModeCounter = selectedChapterCount,
                    onSelectAll = { onAllEpisodeSelected(true) },
                    onInvertSelection = { onInvertSelection() },
                    titleAlphaProvider = { 1f },
                    backgroundAlphaProvider = { 1f },
                    isManga = false,
                )
            },
            bottomBar = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.BottomEnd,
                ) {
                    val selectedEpisodes = remember(episodes) {
                        episodes.filter { it.selected }
                    }
                    SharedAnimeBottomActionMenu(
                        selected = selectedEpisodes,
                        onEpisodeClicked = onEpisodeClicked,
                        onMultiBookmarkClicked = onMultiBookmarkClicked,
                        onMultiFillermarkClicked = onMultiFillermarkClicked,
                        onMultiMarkAsSeenClicked = onMultiMarkAsSeenClicked,
                        onMarkPreviousAsSeenClicked = onMarkPreviousAsSeenClicked,
                        fillFraction = 0.5f,
                        alwaysUseExternalPlayer = alwaysUseExternalPlayer,
                    )
                }
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                val hasScrolledPastHero by remember {
                    derivedStateOf {
                        itemListState.firstVisibleItemIndex >= 1
                    }
                }
                val isFABVisible = remember(episodes) {
                    episodes.fastAny { !it.episode.seen } && !isAnySelected
                } && hasScrolledPastHero
                AnimatedVisibility(
                    visible = isFABVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ExtendedFloatingActionButton(
                        text = {
                            val isWatching = remember(state.episodes) {
                                state.episodes.fastAny { it.episode.seen }
                            }
                            Text(
                                text = stringResource(
                                    if (isWatching) MR.strings.action_resume else MR.strings.action_start,
                                ),
                            )
                        },
                        icon = { Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null) },
                        onClick = onContinueWatching,
                        expanded = itemListState.shouldExpandFAB(),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            },
        ) { contentPadding ->
            PullRefresh(
                refreshing = state.isRefreshingData,
                onRefresh = onRefresh,
                enabled = !isAnySelected,
                indicatorPadding = PaddingValues(
                    start = insetPadding.calculateStartPadding(layoutDirection),
                    top = with(density) { topBarHeight.toDp() },
                    end = insetPadding.calculateEndPadding(layoutDirection),
                ),
            ) {
                TwoPanelBox(
                    modifier = Modifier.padding(
                        start = contentPadding.calculateStartPadding(layoutDirection),
                        end = contentPadding.calculateEndPadding(layoutDirection),
                    ),
                    startContent = {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(bottom = contentPadding.calculateBottomPadding()),
                        ) {
                            AnimeInfoBox(
                                isTabletUi = true,
                                appBarPadding = contentPadding.calculateTopPadding(),
                                anime = state.anime,
                                sourceName = remember { state.source.getNameForAnimeInfo() },
                                isStubSource = remember { state.source is StubAnimeSource },
                                onCoverClick = onCoverClicked,
                                doSearch = onSearch,
                                anilistMedia = state.anilistMedia,
                                anilistTrackingState = state.anilistTrackingState,
                                onRefreshAnilistTracking = onRefreshAnilistTracking,
                                onEditAnilistTracking = onEditAnilistTracking,
                            )
                            AnimeActionRow(
                                favorite = state.anime.favorite,
                                trackingCount = state.trackingCount,
                                onAddToLibraryClicked = onAddToLibraryClicked,
                                onTrackingClicked = onTrackingClicked,
                                feedback = {
                                    AnimeFeedbackButtons(remember(state.anime) { FeedbackTarget.anime(state.anime) })
                                },
                                onEditCategory = onEditCategoryClicked,
                            )
                            if (state.anime.fetchType == FetchType.Episodes && episodes.isNotEmpty()) {
                                val isWatching = remember(episodes) {
                                    episodes.fastAny { it.episode.seen }
                                }
                                val nextEpisode = remember(episodes) {
                                    episodes.firstOrNull { !it.episode.seen } ?: episodes.firstOrNull()
                                }
                                val nextLabel = remember(nextEpisode) {
                                    nextEpisode?.let { ep ->
                                        val num = ep.episode.episodeNumber
                                        if (num > 0) {
                                            if (num % 1.0 == 0.0) "Ep. ${num.toInt()}" else "Ep. $num"
                                        } else {
                                            null
                                        }
                                    }
                                }
                                AnimePlayResumeHeroButton(
                                    isWatching = isWatching,
                                    nextEpisodeLabel = nextLabel,
                                    onClick = onContinueWatching,
                                )
                            }
                        }
                    },
                    endContent = {
                        FastScrollLazyVerticalGrid(
                            modifier = Modifier.fillMaxHeight(),
                            state = itemListState,
                            columns = if (gridSize == 0) GridCells.Adaptive(128.dp) else GridCells.Fixed(gridSize),
                            contentPadding = PaddingValues(
                                start = GRID_PADDING,
                                end = GRID_PADDING,
                                top = contentPadding.calculateTopPadding(),
                                bottom = contentPadding.calculateBottomPadding(),
                            ),
                        ) {
                            item(
                                key = "anime_segmented_tabs",
                                contentType = "anime_segmented_tabs",
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                AnimeDetailsSegmentedTabs(
                                    selectedTab = state.selectedTab,
                                    onTabSelected = onSelectTab,
                                )
                            }

                            if (state.selectedTab == 0) {
                                item(
                                    key = EntryScreenItem.DESCRIPTION_WITH_TAG,
                                    contentType = EntryScreenItem.DESCRIPTION_WITH_TAG,
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    ExpandableAnimeDescription(
                                        defaultExpandState = true,
                                        description = state.anime.description.takeIf { !it.isNullOrBlank() }
                                            ?: state.anilistMedia?.description,
                                        tagsProvider = { state.anime.genre },
                                        onTagSearch = onTagSearch,
                                        onCopyTagToClipboard = onCopyTagToClipboard,
                                        relations = state.relatedAnime,
                                        onRelatedClick = onRelatedAnimeClicked,
                                        onRelatedLongClick = onRelatedAnimeLongClicked,
                                        relatedDisplayMode = relatedAnimeDisplayMode,
                                        anilistMedia = state.anilistMedia,
                                    )
                                }
                            } else {
                                item(
                                    key = "anime_source_picker",
                                    contentType = "anime_source_picker",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    AnimeSourcePicker(
                                        selectedSourceId = state.selectedSourceId,
                                        availableSources = state.availableExtensionSources,
                                        onSourceSelected = onSelectSource,
                                    )
                                }

                                if (state.matchingStatus != AnimeScreenModel.MatchingStatus.Idle && state.matchingStatus != AnimeScreenModel.MatchingStatus.Failed) {
                                    item(
                                        key = "thinking_indicator",
                                        contentType = "thinking_indicator",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        ProviderMatchingThinkingIndicator(
                                            status = state.matchingStatus,
                                        )
                                    }
                                }

                                if (state.matchingStatus == AnimeScreenModel.MatchingStatus.Failed || state.episodesError != null) {
                                    item(
                                        key = "source_error_card",
                                        contentType = "source_error_card",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        SourceErrorCard(
                                            errorMessage = state.episodesError ?: "No unambiguous provider identity found. Matching failed safely.",
                                            onRetry = onRefresh,
                                            onChangeSource = { onSelectSource(null) },
                                        )
                                    }
                                } else if (state.selectedSourceId == null) {
                                    item(
                                        key = "empty_source_card",
                                        contentType = "empty_source_card",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        val navigator = LocalNavigator.currentOrThrow
                                        EmptySourceSelectionCard(
                                            hasAvailableSources = state.availableExtensionSources.isNotEmpty(),
                                            onOpenExtensionHub = { navigator.push(ExtensionHubScreen()) },
                                        )
                                    }
                                } else if (state.isEpisodesLoading) {
                                    item(
                                        key = "episodes_loading",
                                        contentType = "episodes_loading",
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(32.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                } else {
                                    if (episodes.isNotEmpty() || seasons.isNotEmpty()) {
                                        item(
                                            key = EntryScreenItem.ITEM_HEADER,
                                            contentType = EntryScreenItem.ITEM_HEADER,
                                            span = { GridItemSpan(maxLineSpan) },
                                        ) {
                                            val missingEpisodesCount = remember(episodes) {
                                                episodes.map { it.episode.episodeNumber }.missingEntriesCount()
                                            }
                                            val missingSeasonsCount = remember(seasons) {
                                                seasons.map { it.seasonAnime.anime.seasonNumber }.missingEntriesCount()
                                            }
                                            ItemHeader(
                                                enabled = !isAnySelected,
                                                itemCount = when (state.anime.fetchType) {
                                                    FetchType.Seasons -> seasons.size
                                                    FetchType.Episodes -> episodes.size
                                                },
                                                missingItemsCount = maxOf(missingEpisodesCount, missingSeasonsCount),
                                                onClick = onFilterButtonClicked,
                                                isManga = false,
                                                fetchType = state.anime.fetchType,
                                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                            )
                                        }
                                    }

                                    when (state.anime.fetchType) {
                                        FetchType.Seasons -> {
                                            sharedSeasons(
                                                anime = state.anime,
                                                seasons = seasons,
                                                containerHeight = containerHeightPx - topBarHeight,
                                                onSeasonClicked = onSeasonClicked,
                                                onClickContinueWatching = onClickContinueWatching,
                                                listItemModifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                            )
                                        }

                                        FetchType.Episodes -> {
                                            if (state.airingTime > 0L) {
                                                item(
                                                    key = EntryScreenItem.AIRING_TIME,
                                                    contentType = EntryScreenItem.AIRING_TIME,
                                                ) {
                                                    // Handles the second by second countdown reseting
                                                    var timer by remember { mutableLongStateOf(state.airingTime) }
                                                    LaunchedEffect(key1 = timer) {
                                                        if (timer > 0L) {
                                                            delay(1000L)
                                                            timer -= 1000L
                                                        }
                                                    }
                                                    if (timer > 0L &&
                                                        showNextEpisodeAirTime &&
                                                        state.anime.status.toInt() != SAnime.COMPLETED
                                                    ) {
                                                        NextEpisodeAiringListItem(
                                                            title = stringResource(
                                                                AYMR.strings.display_mode_episode,
                                                                formatEpisodeNumber(state.airingEpisodeNumber),
                                                            ),
                                                            date = formatTime(state.airingTime, useDayFormat = true),
                                                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                                        )
                                                    }
                                                }
                                            }

                                            sharedEpisodeItems(
                                                anime = state.anime,
                                                episodes = listItem,
                                                isAnyEpisodeSelected = episodes.fastAny { it.selected },
                                                showSummaries = state.showSummaries,
                                                showPreviews = state.showPreviews,
                                                episodeSwipeStartAction = episodeSwipeStartAction,
                                                episodeSwipeEndAction = episodeSwipeEndAction,
                                                onEpisodeClicked = onEpisodeClicked,
                                                onEpisodeSelected = onEpisodeSelected,
                                                onEpisodeSwipe = onEpisodeSwipe,
                                                itemModifier = Modifier.ignorePadding(offsetGridPaddingPx).then(episodeMotion),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SharedAnimeBottomActionMenu(
    selected: List<EpisodeList.Item>,
    onEpisodeClicked: (Episode, Boolean) -> Unit,
    onMultiBookmarkClicked: (List<Episode>, bookmarked: Boolean) -> Unit,
    onMultiFillermarkClicked: (List<Episode>, fillermarked: Boolean) -> Unit,
    onMultiMarkAsSeenClicked: (List<Episode>, markAsSeen: Boolean) -> Unit,
    onMarkPreviousAsSeenClicked: (Episode) -> Unit,
    fillFraction: Float,
    alwaysUseExternalPlayer: Boolean,
    modifier: Modifier = Modifier,
) {
    EntryBottomActionMenu(
        visible = selected.isNotEmpty(),
        modifier = modifier.fillMaxWidth(fillFraction),
        onBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.episode }, true)
        }.takeIf { selected.fastAny { !it.episode.bookmark } },
        onRemoveBookmarkClicked = {
            onMultiBookmarkClicked.invoke(selected.fastMap { it.episode }, false)
        }.takeIf { selected.fastAll { it.episode.bookmark } },
        onFillermarkClicked = {
            onMultiFillermarkClicked.invoke(selected.fastMap { it.episode }, true)
        }.takeIf { selected.fastAny { !it.episode.fillermark } },
        onRemoveFillermarkClicked = {
            onMultiFillermarkClicked.invoke(selected.fastMap { it.episode }, false)
        }.takeIf { selected.fastAll { it.episode.fillermark } },
        onMarkAsViewedClicked = {
            onMultiMarkAsSeenClicked(selected.fastMap { it.episode }, true)
        }.takeIf { selected.fastAny { !it.episode.seen } },
        onMarkAsUnviewedClicked = {
            onMultiMarkAsSeenClicked(selected.fastMap { it.episode }, false)
        }.takeIf { selected.fastAny { it.episode.seen || it.episode.lastSecondSeen > 0L } },
        onMarkPreviousAsViewedClicked = {
            onMarkPreviousAsSeenClicked(selected[0].episode)
        }.takeIf { selected.size == 1 },
        onExternalClicked = {
            onEpisodeClicked(selected.fastMap { it.episode }.first(), true)
        }.takeIf { !alwaysUseExternalPlayer && selected.size == 1 },
        onInternalClicked = {
            onEpisodeClicked(selected.fastMap { it.episode }.first(), true)
        }.takeIf { alwaysUseExternalPlayer && selected.size == 1 },
        isManga = false,
    )
}

private fun LazyGridScope.sharedSeasons(
    anime: Anime,
    seasons: List<AnimeSeasonItem>,
    containerHeight: Int,
    onSeasonClicked: (SeasonAnime) -> Unit,
    onClickContinueWatching: ((SeasonAnime) -> Unit)?,
    listItemModifier: Modifier = Modifier,
) {
    items(
        items = seasons,
        key = { season -> season.seasonAnime.anime },
        span = { GridItemSpan(if (anime.seasonDisplayGridMode == SeasonDisplayMode.List) maxLineSpan else 1) },
    ) { item ->
        AnimeSeasonListItem(
            anime = anime,
            item = item,
            containerHeight = containerHeight,
            onSeasonClicked = onSeasonClicked,
            onClickContinueWatching = onClickContinueWatching,
            listItemModifier = listItemModifier,
        )
    }
}

private fun LazyGridScope.sharedEpisodeItems(
    anime: Anime,
    episodes: List<EpisodeList>,
    isAnyEpisodeSelected: Boolean,
    showSummaries: Boolean,
    showPreviews: Boolean,
    episodeSwipeStartAction: LibraryPreferences.EpisodeSwipeAction,
    episodeSwipeEndAction: LibraryPreferences.EpisodeSwipeAction,
    onEpisodeClicked: (Episode, Boolean) -> Unit,
    onEpisodeSelected: (EpisodeList.Item, Boolean, Boolean, Boolean) -> Unit,
    onEpisodeSwipe: (EpisodeList.Item, LibraryPreferences.EpisodeSwipeAction) -> Unit,
    itemModifier: Modifier = Modifier,
) {
    items(
        items = episodes,
        key = { episodeItem ->
            when (episodeItem) {
                is EpisodeList.MissingCount -> "missing-count-${episodeItem.id}"
                is EpisodeList.Item -> "episode-${episodeItem.id}"
            }
        },
        contentType = { EntryScreenItem.ITEM },
        span = { GridItemSpan(maxLineSpan) },
    ) { episodeItem ->
        val haptic = LocalHapticFeedback.current

        when (episodeItem) {
            is EpisodeList.MissingCount -> {
                MissingItemCountListItem(
                    count = episodeItem.count,
                    modifier = itemModifier,
                )
            }
            is EpisodeList.Item -> {
                AnimeEpisodeListItem(
                    title = if (anime.displayMode == Anime.EPISODE_DISPLAY_NUMBER) {
                        stringResource(
                            AYMR.strings.display_mode_episode,
                            formatEpisodeNumber(episodeItem.episode.episodeNumber),
                        )
                    } else {
                        episodeItem.episode.name
                    },
                    date = relativeDateTimeText(episodeItem.episode.dateUpload),
                    watchProgress = episodeItem.episode.lastSecondSeen
                        .takeIf { !episodeItem.episode.seen && it > 0L }
                        ?.let {
                            stringResource(
                                AYMR.strings.episode_progress,
                                formatEpisodeTime(it),
                                formatEpisodeTime(episodeItem.episode.totalSeconds),
                            )
                        },
                    scanlator = episodeItem.episode.scanlator.takeIf { !it.isNullOrBlank() },
                    summary = episodeItem.episode.summary.takeIf { !it.isNullOrBlank() && showSummaries },
                    previewUrl = episodeItem.episode.previewUrl.takeIf { !it.isNullOrBlank() && showPreviews },
                    seen = episodeItem.episode.seen,
                    bookmark = episodeItem.episode.bookmark,
                    fillermark = episodeItem.episode.fillermark,
                    selected = episodeItem.selected,
                    isAnyEpisodeSelected = isAnyEpisodeSelected,
                    episodeSwipeStartAction = episodeSwipeStartAction,
                    episodeSwipeEndAction = episodeSwipeEndAction,
                    onLongClick = {
                        onEpisodeSelected(episodeItem, !episodeItem.selected, true, true)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onClick = {
                        onEpisodeItemClick(
                            episodeItem = episodeItem,
                            isAnyEpisodeSelected = isAnyEpisodeSelected,
                            onToggleSelection = { onEpisodeSelected(episodeItem, !episodeItem.selected, true, false) },
                            onEpisodeClicked = onEpisodeClicked,
                        )
                    },
                    onEpisodeSwipe = {
                        onEpisodeSwipe(episodeItem, it)
                    },
                    episodeNumber = episodeItem.episode.episodeNumber,
                    durationMs = episodeItem.episode.totalSeconds,
                    positionMs = episodeItem.episode.lastSecondSeen,
                    fallbackCoverUrl = anime.thumbnailUrl,
                    feedbackTarget = remember(anime, episodeItem.episode) {
                        FeedbackTarget.episode(anime, episodeItem.episode)
                    },
                    modifier = itemModifier,
                )
            }
        }
    }
}

private fun onEpisodeItemClick(
    episodeItem: EpisodeList.Item,
    isAnyEpisodeSelected: Boolean,
    onToggleSelection: (Boolean) -> Unit,
    onEpisodeClicked: (Episode, Boolean) -> Unit,
) {
    when {
        episodeItem.selected -> onToggleSelection(false)
        isAnyEpisodeSelected -> onToggleSelection(true)
        else -> onEpisodeClicked(episodeItem.episode, false)
    }
}

private fun formatTime(milliseconds: Long, useDayFormat: Boolean = false): String {
    return if (useDayFormat) {
        String.format(
            "Airing in %02dd %02dh %02dm %02ds",
            TimeUnit.MILLISECONDS.toDays(milliseconds),
            TimeUnit.MILLISECONDS.toHours(milliseconds) -
                TimeUnit.DAYS.toHours(TimeUnit.MILLISECONDS.toDays(milliseconds)),
            TimeUnit.MILLISECONDS.toMinutes(milliseconds) -
                TimeUnit.HOURS.toMinutes(TimeUnit.MILLISECONDS.toHours(milliseconds)),
            TimeUnit.MILLISECONDS.toSeconds(milliseconds) -
                TimeUnit.MINUTES.toSeconds(TimeUnit.MILLISECONDS.toMinutes(milliseconds)),
        )
    } else if (milliseconds > 3600000L) {
        String.format(
            "%d:%02d:%02d",
            TimeUnit.MILLISECONDS.toHours(milliseconds),
            TimeUnit.MILLISECONDS.toMinutes(milliseconds) -
                TimeUnit.HOURS.toMinutes(TimeUnit.MILLISECONDS.toHours(milliseconds)),
            TimeUnit.MILLISECONDS.toSeconds(milliseconds) -
                TimeUnit.MINUTES.toSeconds(TimeUnit.MILLISECONDS.toMinutes(milliseconds)),
        )
    } else {
        String.format(
            "%d:%02d",
            TimeUnit.MILLISECONDS.toMinutes(milliseconds),
            TimeUnit.MILLISECONDS.toSeconds(milliseconds) -
                TimeUnit.MINUTES.toSeconds(TimeUnit.MILLISECONDS.toMinutes(milliseconds)),
        )
    }
}

private val GRID_PADDING = 14.dp
private fun Modifier.ignorePadding(gridPadding: Int) = layout { measurable, constraints ->
    val looseConstraints = constraints.offset(gridPadding * 2, 0)
    val placeable = measurable.measure(looseConstraints)

    layout(placeable.width, placeable.height) {
        placeable.placeRelative(0, 0)
    }
}

@Composable
fun ProviderMatchingThinkingIndicator(
    status: AnimeScreenModel.MatchingStatus,
    modifier: Modifier = Modifier,
) {
    if (status == AnimeScreenModel.MatchingStatus.Idle || status == AnimeScreenModel.MatchingStatus.Failed) {
        return
    }

    val text = when (status) {
        AnimeScreenModel.MatchingStatus.Searching -> "Searching available entries..."
        AnimeScreenModel.MatchingStatus.Comparing -> "Comparing anime titles..."
        AnimeScreenModel.MatchingStatus.Verifying -> "Checking season identity..."
        AnimeScreenModel.MatchingStatus.Matched -> "Correct entry selected ✓"
        AnimeScreenModel.MatchingStatus.LoadingEpisodes -> "Evaluating the best match..."
        else -> "Matching provider entry..."
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun AnimeDetailsSegmentedTabs(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
        ) {
            val tabs = listOf("Overview", "Episodes")
            tabs.forEachIndexed { index, title ->
                val isSelected = selectedTab == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        )
                        .testTag(if (index == 0) "anime_details_tab_overview" else "anime_details_tab_episodes")
                        .clickable { onTabSelected(index) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun AnimeSourcePicker(
    selectedSourceId: Long?,
    availableSources: List<AnimeSource>,
    onSourceSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedSource = remember(selectedSourceId, availableSources) {
        availableSources.find { it.id == selectedSourceId }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "STREAMING PROVIDER SOURCE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = selectedSource?.let { "${it.name} (${it.lang.uppercase()})" } ?: "No source selected",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select Source",
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("None (Empty state)", color = MaterialTheme.colorScheme.error) },
                onClick = {
                    onSourceSelected(null)
                    expanded = false
                },
            )
            HorizontalDivider()
            if (availableSources.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("No compatible installed sources available") },
                    onClick = { expanded = false },
                    enabled = false,
                )
            } else {
                availableSources.forEach { source ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(source.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Lang: ${source.lang.uppercase()} • ID: ${source.id}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        onClick = {
                            onSourceSelected(source.id)
                            expanded = false
                        },
                        leadingIcon = if (source.id == selectedSourceId) {
                            { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        } else null,
                    )
                }
            }
        }
    }
}

@Composable
fun EmptySourceSelectionCard(
    hasAvailableSources: Boolean,
    onOpenExtensionHub: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.TravelExplore,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Choose a source to view episodes.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (hasAvailableSources) {
                    "Select an installed extension provider from the source picker dropdown above to load playable streams."
                } else {
                    "No compatible anime extension sources are currently installed or enabled. Install a provider from Extension Hub."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasAvailableSources) {
                Spacer(Modifier.height(16.dp))
                Button(onClick = onOpenExtensionHub) {
                    Icon(Icons.Default.Extension, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manage Extensions")
                }
            }
        }
    }
}


@Composable
fun SourceErrorCard(
    errorMessage: String,
    onRetry: () -> Unit,
    onChangeSource: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Retry")
                }
                OutlinedButton(onClick = onChangeSource) {
                    Text("Change Source")
                }
            }
        }
    }
}
