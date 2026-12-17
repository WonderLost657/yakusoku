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
import androidx.compose.material.icons.outlined.Update
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import eu.kanade.tachiyomi.ui.discovery.manga.*
import eu.kanade.presentation.home.AnimeContentRail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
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
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.home.ContinueReadingRail
import eu.kanade.presentation.home.HomeHeader
import eu.kanade.presentation.home.MangaHeroBanner
import eu.kanade.presentation.home.MangaHomeCatalogueErrorBanner
import eu.kanade.presentation.home.MangaHomeEmptyState
import eu.kanade.presentation.home.MangaHomeLoadingPlaceholder
import eu.kanade.presentation.home.MangaLibraryHighlightsRail
import eu.kanade.presentation.home.MangaNoOnlineSourceBanner
import eu.kanade.presentation.home.MangaQuickAccessStrip
import eu.kanade.presentation.home.MangaShowcaseRail
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.mangaSourcesTab
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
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
import tachiyomi.domain.source.manga.interactor.GetRemoteManga
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.source.local.entries.manga.LocalMangaSource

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

        val catalogue by produceState(MangaExploreFeed(), state.isRefreshing) {
            if (!state.isRefreshing) {
                try {
                    value = withContext(Dispatchers.IO) { MangaCatalogRepository.SHARED_INSTANCE.getExploreFeed() }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Local shelves remain available offline.
                }
            }
        }
        val openCatalogue: (HomeMediaItem) -> Unit = { item ->
            item.anilistId?.let { navigator.push(CatalogueDetails(it)) }
        }
        val featuredItem = state.featuredItem.takeIf { catalogue.featured == null || state.continueReading.isNotEmpty() }
        val hasFeatured = featuredItem != null || catalogue.featured != null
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
        ) {
            PullRefresh(
                refreshing = state.isRefreshing,
                enabled = !state.isLoadingCatalogues,
                onRefresh = screenModel::refresh,
                indicatorPadding = PaddingValues(top = 64.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                val hasAnyContent = hasFeatured ||
                    state.continueReading.isNotEmpty() ||
                    state.libraryHighlights.isNotEmpty() ||
                    state.localManga.isNotEmpty() ||
                    state.popular.isNotEmpty() ||
                    state.recentlyUpdated.isNotEmpty()

                LazyColumn(
                    state = scrollState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    contentPadding = PaddingValues(
                        top = if (!hasFeatured) 72.dp else 0.dp,
                        bottom = 24.dp,
                    ),
                ) {
                    if (featuredItem == null) {
                        catalogue.featured?.let { media ->
                            item(key = "catalogue_featured") { CatalogueHero(media, openCatalogue) }
                        }
                    }
                    if (featuredItem != null) {
                        item(key = "manga_hero") {
                            val matchingContinue = state.continueReading.firstOrNull {
                                it.mangaId == featuredItem.manga.id
                            }
                            MangaHeroBanner(
                                item = featuredItem,
                                continueItem = matchingContinue,
                                onPrimaryAction = {
                                    if (matchingContinue != null) {
                                        resumeReading(matchingContinue)
                                    } else {
                                        navigator.push(
                                            MangaScreen(
                                                featuredItem.manga.id,
                                                fromSource = !featuredItem.isLocal && !featuredItem.manga.favorite,
                                            ),
                                        )
                                    }
                                },
                                onDetailsClick = {
                                    navigator.push(
                                        MangaScreen(
                                            featuredItem.manga.id,
                                            fromSource = !featuredItem.isLocal && !featuredItem.manga.favorite,
                                        ),
                                    )
                                },
                            )
                        }
                    }

                    item(key = "manga_quick_access") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                            MangaQuickAccessStrip(
                                libraryCount = state.libraryHighlights.size,
                                onOpenLibrary = openLibrary,
                                onOpenHistory = openHistory,
                                onOpenLocalManga = openLocalManga,
                                onOpenExtensions = openExtensions,
                                modifier = constrainedModifier,
                            )
                        }
                    }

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

                    item(key = "reading_matches") { MangaMatches(screenModel, "Home", constrainedModifier) }

                    if (catalogue.trending.isNotEmpty()) {
                        item(key = "catalogue_trending") {
                            AnimeContentRail("Trending on AniList", catalogue.trending.map { it.toMangaHomeItem() }, openCatalogue)
                        }
                    }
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

                    if (!hasAnyContent && state.hasLoadedLocalData && !state.isLoadingCatalogues) {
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
        MangaExplore { navigator.push(MangaSources()) }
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
