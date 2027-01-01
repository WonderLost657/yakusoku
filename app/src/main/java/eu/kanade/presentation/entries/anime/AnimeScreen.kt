package eu.kanade.presentation.entries.anime

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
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
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.presentation.components.relativeDateTimeText
import eu.kanade.presentation.entries.EntryScreenItem
import eu.kanade.presentation.entries.anime.components.AnimeActionRow
import eu.kanade.presentation.entries.anime.components.AnimeEpisodeListItem
import eu.kanade.presentation.entries.anime.components.AnimeInfoBox
import eu.kanade.presentation.entries.anime.components.AnimePlayResumeHeroButton
import eu.kanade.presentation.entries.anime.components.AnimeSeasonListItem
import eu.kanade.presentation.entries.anime.components.ExpandableAnimeDescription
import eu.kanade.presentation.entries.anime.components.NextEpisodeAiringListItem
import eu.kanade.presentation.entries.anime.components.formatEpisodeTime
import eu.kanade.presentation.entries.components.EntryBottomActionMenu
import eu.kanade.presentation.entries.components.EntryToolbar
import eu.kanade.presentation.entries.components.ItemHeader
import eu.kanade.presentation.entries.components.MissingItemCountListItem
import eu.kanade.presentation.entries.components.MoreLikeThisShelf
import eu.kanade.presentation.feedback.AnimeFeedbackButtons
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.rememberContentReplacementMotion
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.ConfigurableAnimeSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistRecommendation
import eu.kanade.tachiyomi.source.anime.getNameForAnimeInfo
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.browse.anime.extension.details.AnimeSourcePreferencesScreen
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreenModel
import eu.kanade.tachiyomi.ui.entries.anime.AnimeSeasonItem
import eu.kanade.tachiyomi.ui.entries.anime.EpisodeList
import eu.kanade.tachiyomi.util.episode.getNextUnseen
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
import tachiyomi.source.local.entries.anime.LocalAnimeSource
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
    onSynopsisToggled: ((Boolean) -> Unit)? = null,
    onMoreLikeThisClicked: (AnilistRecommendation) -> Unit = {},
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
            onSynopsisToggled = onSynopsisToggled,
            onMoreLikeThisClicked = onMoreLikeThisClicked,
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
            onSynopsisToggled = onSynopsisToggled,
            onMoreLikeThisClicked = onMoreLikeThisClicked,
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
    onSynopsisToggled: ((Boolean) -> Unit)? = null,
    onMoreLikeThisClicked: (AnilistRecommendation) -> Unit = {},
) {
    val density = LocalDensity.current
    val offsetGridPaddingPx = with(density) { GRID_PADDING.roundToPx() }
    val gridSize = remember(state.anime) { state.anime.seasonDisplayGridSize }

    val itemListState = rememberLazyGridState()

    val seasons = remember(state) { state.processedSeasons }
    val episodeOpacity = rememberContentReplacementMotion(state.anime.id)
    val episodeMotion = if (episodeOpacity.isRunning) {
        Modifier.graphicsLayer {
            alpha =
                episodeOpacity.value
        }
    } else {
        Modifier
    }
    val episodes = remember(state) { state.processedEpisodes }
    val nextEpisode = remember(state.episodes, state.anime) { state.episodes.getNextUnseen(state.anime) }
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
            containerColor = eu.kanade.presentation.theme.CinematicTokens.Canvas,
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
                val titleAlpha = animateFloatAsState(
                    if (!isFirstItemVisible) 1f else 0f,
                    label = "Top Bar Title",
                )
                val backgroundAlpha = animateFloatAsState(
                    if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
                    label = "Top Bar Background",
                )
                EntryToolbar(
                    title = state.anime.title,
                    hasFilters = hasFilters,
                    navigateUp = navigateUp,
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
                    titleAlphaProvider = { titleAlpha.value },
                    backgroundAlphaProvider = { backgroundAlpha.value },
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
                val isFABVisible = nextEpisode != null && !isAnySelected && hasScrolledPastHero
                AnimatedVisibility(
                    visible = isFABVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ExtendedFloatingActionButton(
                        text = {
                            val isWatching = (nextEpisode?.lastSecondSeen ?: 0L) > 0L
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
                        containerColor = eu.kanade.presentation.theme.CinematicTokens.AccentGold,
                        contentColor = eu.kanade.presentation.theme.CinematicTokens.OnAccent,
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
                            showRelatedInline = false,
                            onSynopsisToggled = onSynopsisToggled,
                        )
                    }

                    if (state.anime.fetchType == FetchType.Episodes && nextEpisode != null) {
                        item(
                            key = "play_resume_cta",
                            contentType = "play_resume_cta",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AnimePlayResumeHeroButton(
                                episode = nextEpisode,
                                onClick = onContinueWatching,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }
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

                    item(
                        key = "anime_source_picker",
                        contentType = "anime_source_picker",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        AnimeSourcePicker(
                            selectedSourceId = state.selectedSourceId,
                            availableSources = state.availableExtensionSources,
                            onSourceSelected = onSelectSource,
                            fallbackSourceName = remember { state.source.getNameForAnimeInfo() },
                            animeTitle = state.anime.title,
                            isAutoSelected = state.isAutoSelectedSource,
                            modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                        )
                    }

                    if (state.matchingStatus != AnimeScreenModel.MatchingStatus.Idle &&
                        state.matchingStatus != AnimeScreenModel.MatchingStatus.Failed
                    ) {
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
                                errorMessage = state.episodesError
                                    ?: "No unambiguous provider identity found. Matching failed safely.",
                                onRetry = onRefresh,
                                onChangeSource = { onSelectSource(null) },
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }
                    } else if (state.selectedSourceId == null && state.source !is LocalAnimeSource) {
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
                                CinematicCircularProgressIndicator()
                            }
                        }
                    } else {
                        if (episodes.isNotEmpty() || seasons.isNotEmpty()) {
                            item(
                                key = EntryScreenItem.ITEM_HEADER,
                                contentType = EntryScreenItem.ITEM_HEADER,
                                span = { GridItemSpan(maxLineSpan) },
                            ) {
                                AnimeEpisodesSectionHeader(
                                    enabled = !isAnySelected,
                                    hasFilters = hasFilters,
                                    onFilterClick = onFilterClicked,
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

                    if (state.relatedAnime.isNotEmpty()) {
                        item(
                            key = "related_anime_section",
                            contentType = "related_anime_section",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            eu.kanade.presentation.entries.anime.components.RelatedAnimeSection(
                                relations = state.relatedAnime,
                                onRelatedClick = onRelatedAnimeClicked,
                                onRelatedLongClick = onRelatedAnimeLongClicked,
                                relatedDisplayMode = relatedAnimeDisplayMode,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
                        }
                    }

                    if (state.moreLikeThis.isNotEmpty()) {
                        item(
                            key = "more_like_this_section",
                            contentType = "more_like_this_section",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            MoreLikeThisShelf(
                                items = state.moreLikeThis,
                                onItemClick = onMoreLikeThisClicked,
                                modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                            )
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
    onSynopsisToggled: ((Boolean) -> Unit)? = null,
    onMoreLikeThisClicked: (AnilistRecommendation) -> Unit = {},
) {
    val layoutDirection = LocalLayoutDirection.current
    val density = LocalDensity.current

    val seasons = remember(state) { state.processedSeasons }
    val episodeOpacity = rememberContentReplacementMotion(state.anime.id)
    val episodeMotion = if (episodeOpacity.isRunning) {
        Modifier.graphicsLayer {
            alpha =
                episodeOpacity.value
        }
    } else {
        Modifier
    }
    val episodes = remember(state) { state.processedEpisodes }
    val nextEpisode = remember(state.episodes, state.anime) { state.episodes.getNextUnseen(state.anime) }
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
            containerColor = eu.kanade.presentation.theme.CinematicTokens.Canvas,
            topBar = {
                val selectedChapterCount = remember(episodes) {
                    episodes.count { it.selected }
                }
                EntryToolbar(
                    modifier = Modifier.onSizeChanged { topBarHeight = it.height },
                    title = state.anime.title,
                    hasFilters = hasFilters,
                    navigateUp = navigateUp,
                    onClickFilter = null,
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
                val isFABVisible = nextEpisode != null && !isAnySelected && hasScrolledPastHero
                AnimatedVisibility(
                    visible = isFABVisible,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    ExtendedFloatingActionButton(
                        text = {
                            val isWatching = (nextEpisode?.lastSecondSeen ?: 0L) > 0L
                            Text(
                                text = stringResource(
                                    if (isWatching) MR.strings.action_resume else MR.strings.action_start,
                                ),
                            )
                        },
                        icon = { Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null) },
                        onClick = onContinueWatching,
                        expanded = itemListState.shouldExpandFAB(),
                        containerColor = eu.kanade.presentation.theme.CinematicTokens.AccentGold,
                        contentColor = eu.kanade.presentation.theme.CinematicTokens.OnAccent,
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
                                showRelatedInline = false,
                                onSynopsisToggled = onSynopsisToggled,
                            )
                            if (state.anime.fetchType == FetchType.Episodes && nextEpisode != null) {
                                AnimePlayResumeHeroButton(
                                    episode = nextEpisode,
                                    onClick = onContinueWatching,
                                )
                            }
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
                            AnimeSourcePicker(
                                selectedSourceId = state.selectedSourceId,
                                availableSources = state.availableExtensionSources,
                                onSourceSelected = onSelectSource,
                                fallbackSourceName = remember { state.source.getNameForAnimeInfo() },
                                animeTitle = state.anime.title,
                                isAutoSelected = state.isAutoSelectedSource,
                            )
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
                            if (state.matchingStatus != AnimeScreenModel.MatchingStatus.Idle &&
                                state.matchingStatus != AnimeScreenModel.MatchingStatus.Failed
                            ) {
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

                            if (state.matchingStatus == AnimeScreenModel.MatchingStatus.Failed ||
                                state.episodesError != null
                            ) {
                                item(
                                    key = "source_error_card",
                                    contentType = "source_error_card",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    SourceErrorCard(
                                        errorMessage = state.episodesError
                                            ?: "No unambiguous provider identity found. Matching failed safely.",
                                        onRetry = onRefresh,
                                        onChangeSource = { onSelectSource(null) },
                                    )
                                }
                            } else if (state.selectedSourceId == null && state.source !is LocalAnimeSource) {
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
                                        CinematicCircularProgressIndicator()
                                    }
                                }
                            } else {
                                if (episodes.isNotEmpty() || seasons.isNotEmpty()) {
                                    item(
                                        key = EntryScreenItem.ITEM_HEADER,
                                        contentType = EntryScreenItem.ITEM_HEADER,
                                        span = { GridItemSpan(maxLineSpan) },
                                    ) {
                                        AnimeEpisodesSectionHeader(
                                            enabled = !isAnySelected,
                                            hasFilters = hasFilters,
                                            onFilterClick = onFilterButtonClicked,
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
                                            itemModifier =
                                            Modifier.ignorePadding(offsetGridPaddingPx).then(episodeMotion),
                                        )
                                    }
                                }
                            }

                            if (state.relatedAnime.isNotEmpty()) {
                                item(
                                    key = "related_anime_section",
                                    contentType = "related_anime_section",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    eu.kanade.presentation.entries.anime.components.RelatedAnimeSection(
                                        relations = state.relatedAnime,
                                        onRelatedClick = onRelatedAnimeClicked,
                                        onRelatedLongClick = onRelatedAnimeLongClicked,
                                        relatedDisplayMode = relatedAnimeDisplayMode,
                                        modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
                                }
                            }

                            if (state.moreLikeThis.isNotEmpty()) {
                                item(
                                    key = "more_like_this_section",
                                    contentType = "more_like_this_section",
                                    span = { GridItemSpan(maxLineSpan) },
                                ) {
                                    MoreLikeThisShelf(
                                        items = state.moreLikeThis,
                                        onItemClick = onMoreLikeThisClicked,
                                        modifier = Modifier.ignorePadding(offsetGridPaddingPx),
                                    )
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
        key = { season -> season.seasonAnime.anime.id },
        contentType = { "anime_season_item" },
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
        contentType = { episodeItem ->
            when (episodeItem) {
                is EpisodeList.MissingCount -> "missing_count"
                is EpisodeList.Item -> EntryScreenItem.ITEM
            }
        },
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
            CinematicCircularProgressIndicator(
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
                        color =
                        if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme
                                .onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun AnimeEpisodesSectionHeader(
    enabled: Boolean,
    hasFilters: Boolean,
    onFilterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = eu.kanade.presentation.theme.CinematicTokens.OuterMarginPhone, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Episodes",
                style = eu.kanade.presentation.theme.CinematicTokens.SectionHeadingStyle,
                color = eu.kanade.presentation.theme.CinematicTokens.TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                androidx.compose.material3.IconButton(
                    onClick = onFilterClick,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Sort,
                        contentDescription = "Sort episodes",
                        tint = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                    )
                }
                androidx.compose.material3.IconButton(
                    onClick = onFilterClick,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FilterList,
                        contentDescription = stringResource(MR.strings.action_filter),
                        tint = if (hasFilters) {
                            eu.kanade.presentation.theme.CinematicTokens.AccentGold
                        } else {
                            eu.kanade.presentation.theme.CinematicTokens.TextSecondary
                        },
                    )
                }
            }
        }
        HorizontalDivider(
            color = eu.kanade.presentation.theme.CinematicTokens.Divider,
            thickness = 1.dp,
            modifier = Modifier.padding(horizontal = eu.kanade.presentation.theme.CinematicTokens.OuterMarginPhone),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeSourcePicker(
    selectedSourceId: Long?,
    availableSources: List<AnimeSource>,
    onSourceSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    fallbackSourceName: String? = null,
    animeTitle: String? = null,
    isAutoSelected: Boolean = false,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    var pendingSourceId by remember(selectedSourceId, sheetOpen) { mutableStateOf(selectedSourceId) }
    val selectedSource = remember(selectedSourceId, availableSources) {
        availableSources.find { it.id == selectedSourceId }
    }
    val displaySource = selectedSource?.name ?: fallbackSourceName ?: "None selected"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = eu.kanade.presentation.theme.CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        shape = eu.kanade.presentation.theme.CinematicTokens.ShapeCard,
        color = eu.kanade.presentation.theme.CinematicTokens.Surface,
        border = BorderStroke(1.dp, eu.kanade.presentation.theme.CinematicTokens.Divider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    pendingSourceId = selectedSourceId
                    sheetOpen = true
                }
                .heightIn(min = 56.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Source: ",
                    style = eu.kanade.presentation.theme.CinematicTokens.BodySmallStyle,
                    color = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                )
                Text(
                    text = displaySource,
                    style = eu.kanade.presentation.theme.CinematicTokens.BodySmallStyle.copy(
                        fontWeight =
                        FontWeight.Medium,
                    ),
                    color = eu.kanade.presentation.theme.CinematicTokens.TextPrimary,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isAutoSelected && selectedSource != null) {
                    Surface(
                        modifier = Modifier.padding(start = 6.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                        color = eu.kanade.presentation.theme.CinematicTokens.AccentGold.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            eu.kanade.presentation.theme.CinematicTokens.AccentGold.copy(alpha = 0.35f),
                        ),
                    ) {
                        Text(
                            text = "Auto",
                            style = eu.kanade.presentation.theme.CinematicTokens.LabelTagStyle,
                            color = eu.kanade.presentation.theme.CinematicTokens.AccentGold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            Text(
                text = "Switch",
                style = eu.kanade.presentation.theme.CinematicTokens.LabelMediumStyle,
                color = eu.kanade.presentation.theme.CinematicTokens.AccentGold,
            )
        }
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
            shape = eu.kanade.presentation.theme.CinematicTokens.ShapeSheetV2,
            containerColor = eu.kanade.presentation.theme.CinematicTokens.Surface,
            contentColor = eu.kanade.presentation.theme.CinematicTokens.TextPrimary,
            scrimColor = eu.kanade.presentation.theme.CinematicTokens.Scrim,
            dragHandle = { eu.kanade.presentation.theme.CinematicBottomSheetDragHandle() },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp),
                ) {
                    Text(
                        text = "Select playback source",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = eu.kanade.presentation.theme.CinematicTokens.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (!animeTitle.isNullOrBlank()) {
                        Text(
                            text = animeTitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                            ),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                HorizontalDivider(color = eu.kanade.presentation.theme.CinematicTokens.Divider)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup()
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (availableSources.isEmpty()) {
                        Text(
                            text = "No compatible installed sources available.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                            ),
                            modifier = Modifier.padding(20.dp),
                        )
                    } else {
                        availableSources.forEach { source ->
                            val isSelected = source.id == pendingSourceId
                            val isCurrentSaved = source.id == selectedSourceId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.RadioButton,
                                        onClick = { pendingSourceId = source.id },
                                    )
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = source.name,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = eu.kanade.presentation.theme.CinematicTokens.TextPrimary,
                                        ),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                    val sub = if (isCurrentSaved) {
                                        "Currently selected · ${source.lang.uppercase()}"
                                    } else {
                                        "Available · ${source.lang.uppercase()}"
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = if (isSelected) {
                                                eu.kanade.presentation.theme.CinematicTokens.AccentGold
                                            } else {
                                                eu.kanade.presentation.theme.CinematicTokens.TextSecondary
                                            },
                                        ),
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                eu.kanade.presentation.theme.CinematicTokens.AccentGold
                                            } else {
                                                eu.kanade.presentation.theme.CinematicTokens.Divider
                                            },
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(eu.kanade.presentation.theme.CinematicTokens.AccentGold),
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = eu.kanade.presentation.theme.CinematicTokens.Divider)
                        }
                        if (selectedSourceId != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = pendingSourceId == null,
                                        role = Role.RadioButton,
                                        onClick = { pendingSourceId = null },
                                    )
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Clear selection",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                                    ),
                                )
                            }
                            HorizontalDivider(color = eu.kanade.presentation.theme.CinematicTokens.Divider)
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    eu.kanade.presentation.theme.CinematicPrimaryButton(
                        text = "Confirm source",
                        onClick = {
                            onSourceSelected(pendingSourceId)
                            sheetOpen = false
                        },
                        enabled = availableSources.isNotEmpty() || selectedSourceId != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    eu.kanade.presentation.theme.CinematicTextButton(
                        text = "Cancel",
                        onClick = { sheetOpen = false },
                        contentColor = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                        modifier = Modifier.fillMaxWidth(),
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
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = eu.kanade.presentation.theme.CinematicTokens.OuterMarginPhone, vertical = 12.dp),
        shape = eu.kanade.presentation.theme.CinematicTokens.ShapeCard,
        color = eu.kanade.presentation.theme.CinematicTokens.Surface,
        border = BorderStroke(1.dp, eu.kanade.presentation.theme.CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Outlined.TravelExplore,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = eu.kanade.presentation.theme.CinematicTokens.AccentGold,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Choose a source to view episodes",
                style = eu.kanade.presentation.theme.CinematicTokens.SectionHeadingStyle,
                color = eu.kanade.presentation.theme.CinematicTokens.TextPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = if (hasAvailableSources) {
                    "Tap Switch above to pick an installed source and load episodes."
                } else {
                    "No compatible anime extension sources are installed. Add a source in Extension Hub."
                },
                style = eu.kanade.presentation.theme.CinematicTokens.BodySmallStyle,
                color = eu.kanade.presentation.theme.CinematicTokens.TextSecondary,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (!hasAvailableSources) {
                Spacer(Modifier.height(14.dp))
                eu.kanade.presentation.theme.CinematicPrimaryButton(
                    text = "Manage extensions",
                    icon = Icons.Default.Extension,
                    onClick = onOpenExtensionHub,
                )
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
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = eu.kanade.presentation.theme.CinematicTokens.OuterMarginPhone, vertical = 12.dp),
        shape = eu.kanade.presentation.theme.CinematicTokens.ShapeCard,
        color = eu.kanade.presentation.theme.CinematicTokens.Surface,
        border = BorderStroke(1.dp, eu.kanade.presentation.theme.CinematicTokens.Divider),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = errorMessage,
                style = eu.kanade.presentation.theme.CinematicTokens.BodyMediumStyle.copy(
                    fontWeight =
                    FontWeight.Medium,
                ),
                color = eu.kanade.presentation.theme.CinematicTokens.Error,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                eu.kanade.presentation.theme.CinematicPrimaryButton(
                    text = "Retry",
                    icon = Icons.Default.Refresh,
                    onClick = onRetry,
                )
                eu.kanade.presentation.theme.CinematicSecondaryButton(
                    text = "Switch source",
                    onClick = onChangeSource,
                )
            }
        }
    }
}
