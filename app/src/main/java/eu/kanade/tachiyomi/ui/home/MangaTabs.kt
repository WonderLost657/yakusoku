package eu.kanade.tachiyomi.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Update
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.home.AnimeContentRail
import eu.kanade.presentation.home.AnimeSpotlightCarousel
import eu.kanade.presentation.home.ContinueReadingRail
import eu.kanade.presentation.home.HomeErrorState
import eu.kanade.presentation.home.HomeHeader
import eu.kanade.presentation.home.HomeLoadingSkeleton
import eu.kanade.presentation.home.MangaHomeCatalogueErrorBanner
import eu.kanade.presentation.home.MangaHomeEmptyState
import eu.kanade.presentation.home.MangaHomeLoadingPlaceholder
import eu.kanade.presentation.home.MangaLibraryHighlightsRail
import eu.kanade.presentation.home.MangaNoOnlineSourceBanner
import eu.kanade.presentation.home.MangaShowcaseRail
import eu.kanade.presentation.home.toHomeMediaItem
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.mangaSourcesTab
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.discovery.manga.*
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.history.manga.MangaReadingHistoryScreen
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.updates.manga.mangaUpdatesTab
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.source.manga.interactor.GetRemoteManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.entries.manga.LocalMangaSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

private sealed interface MangaSpotlightEntry {
    val item: HomeMediaItem

    data class Local(
        val showcase: MangaShowcaseItem,
        override val item: HomeMediaItem,
        val continueItem: ContinueReadingItem?,
    ) : MangaSpotlightEntry

    data class Catalogue(
        override val item: HomeMediaItem,
    ) : MangaSpotlightEntry
}

internal val mangaTabs = listOf(MangaHomeTab, MangaExploreTab, MangaLibraryTab, MangaUpdatesTab, MoreTab)

internal data object MangaHomeTab : Tab {
    override val options: TabOptions
        @Composable get() = HomeTab.options

    private val scrollToTopEvent = Channel<Unit>(Channel.CONFLATED)

    override suspend fun onReselect(navigator: Navigator) {
        scrollToTopEvent.trySend(Unit)
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val tabNavigator = LocalTabNavigator.current
        val context = LocalContext.current
        val screenModel = rememberScreenModel { MangaHomeScreenModel() }
        val state by screenModel.state.collectAsState()

        val recPrefs = remember { runCatching { Injekt.get<RecommendationPreferences>() }.getOrNull() }
        val showReasonsPref = remember(recPrefs) { recPrefs?.showPersonalizedReasons() }
        var showPersonalizedReasons by remember(showReasonsPref) {
            mutableStateOf(runCatching { (showReasonsPref?.get() as Any?) as? Boolean }.getOrNull() ?: true)
        }
        LaunchedEffect(showReasonsPref) {
            runCatching {
                showReasonsPref?.changes()?.collect { value ->
                    ((value as Any?) as? Boolean)?.let { showPersonalizedReasons = it }
                }
            }
        }

        val scrollState = rememberLazyListState()
        val motionEnabled = cinematicMotionEnabled()
        LaunchedEffect(Unit) {
            scrollToTopEvent.receiveAsFlow().collect {
                if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                    if (motionEnabled) scrollState.animateScrollToItem(0) else scrollState.scrollToItem(0)
                }
            }
        }
        LaunchedEffect(state.hasLoadedLocalData) {
            if (state.hasLoadedLocalData) {
                (context as? MainActivity)?.ready = true
            }
        }

        val maxWidth = recommendedContentMaxWidth()
        val constrainedModifier = if (maxWidth != Dp.Unspecified) {
            Modifier.widthIn(max = maxWidth).fillMaxWidth()
        } else {
            Modifier.fillMaxWidth()
        }

        val overview = rememberScreenModel { MangaExploreModel() }
        LaunchedEffect(state.isRefreshing) {
            if (!state.isRefreshing) {
                if (overview.filter == null) {
                    overview.select(CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.FOR_YOU, null))
                } else {
                    overview.load()
                }
            }
        }
        val catalogue = overview.feed
        val openCatalogue: (HomeMediaItem) -> Unit = { item ->
            item.anilistId?.let { navigator.push(CatalogueDetails(it)) }
        }

        val spotlightEntries = remember(state.featuredItem, state.continueReading, catalogue.featured, catalogue.trending) {
            buildList {
                state.featuredItem?.let { featured ->
                    val matchingContinue = state.continueReading.firstOrNull { it.mangaId == featured.manga.id }
                    add(
                        MangaSpotlightEntry.Local(
                            showcase = featured,
                            item = featured.toHomeMediaItem(),
                            continueItem = matchingContinue,
                        ),
                    )
                }
                val cataloguePool = (listOfNotNull(catalogue.featured) + catalogue.trending)
                    .distinctBy { it.id }
                    .sortedByDescending { !it.bannerImageUrl.isNullOrBlank() }
                cataloguePool.take((5 - size).coerceAtLeast(0)).forEach { media ->
                    add(MangaSpotlightEntry.Catalogue(media.toMangaHomeItem()))
                }
            }
        }
        val spotlightItems = remember(spotlightEntries) { spotlightEntries.map { it.item } }
        val spotlightById = remember(spotlightEntries) { spotlightEntries.associateBy { it.item.id } }
        val hasFeatured = spotlightItems.isNotEmpty()
        var previousHasFeatured by remember { mutableStateOf(hasFeatured) }
        LaunchedEffect(hasFeatured) {
            if (!previousHasFeatured &&
                hasFeatured &&
                scrollState.firstVisibleItemIndex <= 1 &&
                scrollState.firstVisibleItemScrollOffset == 0
            ) {
                scrollState.scrollToItem(0)
            }
            previousHasFeatured = hasFeatured
        }
        val headerOpaque by remember(scrollState, hasFeatured) {
            derivedStateOf {
                !hasFeatured || scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 140
            }
        }
        val openHistory = { navigator.push(MangaReadingHistoryScreen()) }
        val openLibrary = { tabNavigator.current = MangaLibraryTab }
        val openExplore = { tabNavigator.current = MangaExploreTab }
        val openExtensions = { navigator.push(ExtensionHubScreen(startManga = true)) }
        val openLocalManga = {
            navigator.push(BrowseMangaSourceScreen(LocalMangaSource.ID, GetRemoteManga.QUERY_POPULAR))
        }
        val resumeReading: (ContinueReadingItem) -> Unit = { item ->
            context.startActivity(ReaderActivity.newIntent(context, item.mangaId, item.chapterId))
        }

        val hasAnyContent = hasFeatured ||
            state.continueReading.isNotEmpty() ||
            state.libraryHighlights.isNotEmpty() ||
            state.localManga.isNotEmpty() ||
            state.popular.isNotEmpty() ||
            state.recentlyUpdated.isNotEmpty() ||
            catalogue.trending.isNotEmpty()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
        ) {
            PullRefresh(
                refreshing = state.isRefreshing || overview.refreshing,
                enabled = !state.isLoadingCatalogues,
                onRefresh = {
                    screenModel.refresh()
                    overview.refresh()
                },
                indicatorPadding = PaddingValues(top = 64.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    !hasAnyContent && (!state.hasLoadedLocalData || state.isLoadingCatalogues) -> {
                        HomeLoadingSkeleton()
                    }
                    !hasAnyContent && state.catalogueError != null && state.hasOnlineSources -> {
                        HomeErrorState(
                            message = state.catalogueError!!,
                            modifier = Modifier.padding(top = 64.dp),
                            onRetry = {
                                screenModel.refresh()
                                overview.refresh()
                            },
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = scrollState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                            contentPadding = PaddingValues(
                                top = if (!hasFeatured) 72.dp else 0.dp,
                                bottom = 24.dp + LocalFloatingPillPadding.current,
                            ),
                        ) {
                            // 1. Full-bleed Cinematic Spotlight Carousel
                            if (spotlightItems.isNotEmpty()) {
                                item(key = "manga_spotlight_carousel") {
                                    AnimeSpotlightCarousel(
                                        items = spotlightItems,
                                        eyebrowLabel = { item ->
                                            when (val entry = spotlightById[item.id]) {
                                                is MangaSpotlightEntry.Local ->
                                                    if (entry.continueItem != null) "Continue reading" else "Featured"
                                                is MangaSpotlightEntry.Catalogue -> "Featured · AniList"
                                                null -> null
                                            }
                                        },
                                        metaPills = { item ->
                                            buildList {
                                                item.format?.split(" · ")?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(::add)
                                                item.status?.takeIf { it.isNotBlank() }?.let(::add)
                                                item.score?.takeIf { it.isNotBlank() }?.let(::add)
                                                item.genres.take(2).forEach { genre ->
                                                    if (genre.isNotBlank()) add(genre)
                                                }
                                            }.distinct().take(4)
                                        },
                                        playLabel = { item ->
                                            when (val entry = spotlightById[item.id]) {
                                                is MangaSpotlightEntry.Local ->
                                                    if (entry.continueItem?.isChapterInProgress == true) "Continue" else "Read"
                                                else -> "Read"
                                            }
                                        },
                                        primaryIcon = { item ->
                                            val entry = spotlightById[item.id]
                                            if (entry is MangaSpotlightEntry.Local && entry.continueItem?.isChapterInProgress == true) {
                                                Icons.Default.PlayArrow
                                            } else {
                                                Icons.AutoMirrored.Outlined.MenuBook
                                            }
                                        },
                                        secondaryLabel = { "Details" },
                                        artworkModel = { item ->
                                            (spotlightById[item.id] as? MangaSpotlightEntry.Local)?.showcase?.manga?.asMangaCover()
                                        },
                                        onPlayClick = { item ->
                                            when (val entry = spotlightById[item.id]) {
                                                is MangaSpotlightEntry.Local -> {
                                                    if (entry.continueItem != null) {
                                                        resumeReading(entry.continueItem)
                                                    } else {
                                                        navigator.push(
                                                            MangaScreen(
                                                                entry.showcase.manga.id,
                                                                fromSource = !entry.showcase.isLocal && !entry.showcase.manga.favorite,
                                                            ),
                                                        )
                                                    }
                                                }
                                                is MangaSpotlightEntry.Catalogue -> openCatalogue(entry.item)
                                                null -> Unit
                                            }
                                        },
                                        onDetailsClick = { item ->
                                            when (val entry = spotlightById[item.id]) {
                                                is MangaSpotlightEntry.Local -> {
                                                    navigator.push(
                                                        MangaScreen(
                                                            entry.showcase.manga.id,
                                                            fromSource = !entry.showcase.isLocal && !entry.showcase.manga.favorite,
                                                        ),
                                                    )
                                                }
                                                is MangaSpotlightEntry.Catalogue -> openCatalogue(entry.item)
                                                null -> Unit
                                            }
                                        },
                                    )
                                }
                            }

                            // 2. Continue Reading
                            if (state.continueReading.isNotEmpty()) {
                                item(key = "manga_continue_reading") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        ContinueReadingRail(
                                            items = state.continueReading,
                                            onCardClick = { item -> navigator.push(MangaScreen(item.mangaId)) },
                                            onResumeClick = resumeReading,
                                            onOpenHistory = openHistory,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            if (state.isLoadingCatalogues && state.popular.isEmpty() && state.recentlyUpdated.isEmpty()) {
                                item(key = "manga_catalogue_loading") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaHomeLoadingPlaceholder(modifier = constrainedModifier)
                                    }
                                }
                            }

                            // 3. Taste Picks (PickedForYourTasteSection)
                            item(key = "reading_matches") {
                                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                    MangaMatches(
                                        model = screenModel,
                                        surface = "Home",
                                        modifier = constrainedModifier,
                                        showReasons = showPersonalizedReasons,
                                    )
                                }
                            }

                            // 4. Trending on AniList
                            if (catalogue.trending.isNotEmpty()) {
                                item(key = "catalogue_trending") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        AnimeContentRail(
                                            title = "Trending on AniList",
                                            items = catalogue.trending.map { it.toMangaHomeItem() },
                                            onItemClick = openCatalogue,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 5. Popular manga
                            if (state.popular.isNotEmpty()) {
                                val primaryPopularSourceId = state.sourceCollections.firstOrNull { it.popularItems.isNotEmpty() }?.sourceId
                                item(key = "manga_popular") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaShowcaseRail(
                                            title = "Popular manga",
                                            items = state.popular,
                                            onItemClick = { item ->
                                                navigator.push(MangaScreen(item.manga.id, fromSource = true))
                                            },
                                            actionText = if (primaryPopularSourceId != null) "Browse" else null,
                                            onActionClick = primaryPopularSourceId?.let { id ->
                                                { navigator.push(BrowseMangaSourceScreen(id, GetRemoteManga.QUERY_POPULAR)) }
                                            },
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 6. Recently updated
                            if (state.recentlyUpdated.isNotEmpty()) {
                                val primaryLatestSourceId = state.sourceCollections.firstOrNull { it.latestItems.isNotEmpty() }?.sourceId
                                item(key = "manga_recently_updated") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaShowcaseRail(
                                            title = "Recently updated",
                                            items = state.recentlyUpdated,
                                            onItemClick = { item ->
                                                navigator.push(MangaScreen(item.manga.id, fromSource = true))
                                            },
                                            actionText = if (primaryLatestSourceId != null) "Browse" else null,
                                            onActionClick = primaryLatestSourceId?.let { id ->
                                                { navigator.push(BrowseMangaSourceScreen(id, GetRemoteManga.QUERY_LATEST)) }
                                            },
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 7. Source collections
                            state.sourceCollections.forEach { collection ->
                                if (collection.popularItems.isNotEmpty()) {
                                    item(key = "manga_source_collection_${collection.sourceId}") {
                                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                            MangaShowcaseRail(
                                                title = collection.sourceName,
                                                subtitle = collection.language.uppercase(),
                                                items = collection.popularItems,
                                                onItemClick = { item ->
                                                    navigator.push(MangaScreen(item.manga.id, fromSource = true))
                                                },
                                                actionText = "See all",
                                                onActionClick = {
                                                    navigator.push(
                                                        BrowseMangaSourceScreen(collection.sourceId, GetRemoteManga.QUERY_POPULAR),
                                                    )
                                                },
                                                modifier = constrainedModifier,
                                            )
                                        }
                                    }
                                }
                            }

                            // 8. Library highlights
                            if (state.libraryHighlights.isNotEmpty()) {
                                item(key = "manga_library_highlights") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaLibraryHighlightsRail(
                                            items = state.libraryHighlights,
                                            onItemClick = { lib -> navigator.push(MangaScreen(lib.manga.id)) },
                                            onOpenLibrary = openLibrary,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 9. Local manga rail (only when local manga exists)
                            if (state.localManga.isNotEmpty()) {
                                item(key = "manga_local") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaShowcaseRail(
                                            title = stringResource(MR.strings.local_source),
                                            items = state.localManga,
                                            onItemClick = { item ->
                                                navigator.push(MangaScreen(item.manga.id, fromSource = false))
                                            },
                                            actionText = "Browse",
                                            onActionClick = openLocalManga,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            if (!state.hasOnlineSources && state.hasLoadedLocalData) {
                                item(key = "manga_no_online_sources") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaNoOnlineSourceBanner(
                                            onOpenExplore = openExplore,
                                            onOpenExtensions = openExtensions,
                                            onOpenLocalManga = openLocalManga,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            val catalogueError = state.catalogueError
                            if (catalogueError != null && state.hasOnlineSources) {
                                item(key = "manga_catalogue_error") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaHomeCatalogueErrorBanner(
                                            message = catalogueError,
                                            onRetry = screenModel::refresh,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            if (!hasAnyContent && state.hasLoadedLocalData && !state.isLoadingCatalogues && catalogueError == null) {
                                item(key = "manga_home_empty") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaHomeEmptyState(
                                            onOpenExplore = openExplore,
                                            onOpenExtensions = openExtensions,
                                            onOpenLocalManga = openLocalManga,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HomeHeader(
                onSearch = openExplore,
                solidBackground = headerOpaque,
            )
        }
    }
}

internal data object MangaExploreTab : Tab {
    override val options: TabOptions
        @Composable get() = DiscoveryTab.options

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        MangaExplore(rememberScreenModel { MangaExploreModel() }) { navigator.push(MangaSources()) }
        LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }
    }
}

private class MangaSources : eu.kanade.presentation.util.Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        TabbedScreen(
            AYMR.strings.label_manga_sources,
            persistentListOf(mangaSourcesTab().copy(navigateUp = { navigator.pop() })),
            useScreenHeadingTitle = true,
        )
    }
}

internal data object MangaUpdatesTab : Tab {
    override val options: TabOptions
        @Composable get() = TabOptions(
            index = 3u,
            title = stringResource(MR.strings.label_recent_updates),
            icon = rememberVectorPainter(Icons.Outlined.Update),
        )

    @Composable
    override fun Content() {
        TabbedScreen(
            MR.strings.label_recent_updates,
            persistentListOf(mangaUpdatesTab(LocalContext.current, fromMore = false)),
            useScreenHeadingTitle = true,
        )
    }
}
