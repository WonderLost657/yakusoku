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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarMonth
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
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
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
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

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
        LaunchedEffect(Unit) {
            if (overview.filter == null) {
                overview.select(CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.FOR_YOU, null))
            }
        }
        val catalogue = overview.feed
        val openCatalogue: (HomeMediaItem) -> Unit = { item ->
            item.anilistId?.let { navigator.push(CatalogueDetails(it)) }
        }
        val refreshHome = {
            screenModel.refresh()
            if (overview.filter == null) {
                overview.select(CatalogueFilter("", MangaRegionFilter.ALL, MangaExploreCategory.FOR_YOU, null))
            } else {
                overview.refresh()
            }
        }

        val spotlightItems = remember(catalogue.featured, catalogue.trending) {
            (listOfNotNull(catalogue.featured) + catalogue.trending)
                .distinctBy { it.id }
                .sortedByDescending { !it.bannerImageUrl.isNullOrBlank() }
                .take(5)
                .map { it.toMangaHomeItem() }
        }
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
        val openExplore = { tabNavigator.current = MangaExploreTab }
        val resumeReading: (ContinueReadingItem) -> Unit = { item ->
            context.startActivity(ReaderActivity.newIntent(context, item.mangaId, item.chapterId))
        }

        val hasAnyContent = hasFeatured ||
            state.continueReading.isNotEmpty() ||
            overview.tasteMatches.isNotEmpty() ||
            catalogue.trending.isNotEmpty() ||
            catalogue.popular.isNotEmpty() ||
            catalogue.publishing.isNotEmpty() ||
            catalogue.topRated.isNotEmpty()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
        ) {
            PullRefresh(
                refreshing = state.isRefreshing || overview.refreshing,
                enabled = !overview.loading,
                onRefresh = refreshHome,
                indicatorPadding = PaddingValues(top = 64.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    !hasAnyContent && (!state.hasLoadedLocalData || overview.loading) -> {
                        HomeLoadingSkeleton()
                    }
                    !hasAnyContent && overview.error != null -> {
                        HomeErrorState(
                            message = overview.error!!,
                            modifier = Modifier.padding(top = 64.dp),
                            onRetry = {
                                screenModel.refresh()
                                overview.load(retry = true)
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
                            // 1. Full-bleed AniList Spotlight Carousel
                            if (spotlightItems.isNotEmpty()) {
                                item(key = "manga_spotlight_carousel") {
                                    AnimeSpotlightCarousel(
                                        items = spotlightItems,
                                        eyebrowLabel = { "Featured · AniList" },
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
                                        playLabel = { "Read" },
                                        primaryIcon = { Icons.AutoMirrored.Outlined.MenuBook },
                                        secondaryLabel = { "Details" },
                                        onPlayClick = openCatalogue,
                                        onDetailsClick = openCatalogue,
                                    )
                                }
                            }

                            // 2. Continue Reading (local reading history/progress)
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

                            // 3. Picked for your taste / Recommended for you (YTIE or AniList fallback)
                            val spotlightIds = spotlightItems.mapNotNull { it.anilistId }.toSet()
                            val fallbackRecommendations = buildMangaFallbackRecommendations(
                                pool = catalogue.allDistinct,
                                excludeIds = spotlightIds,
                                limit = 12,
                            )
                            val usePersonalizedMatches = !state.incognitoMode &&
                                overview.isPersonalized &&
                                overview.tasteMatches.isNotEmpty()
                            val homeRecommendations = if (usePersonalizedMatches) {
                                overview.tasteMatches
                            } else {
                                fallbackRecommendations
                            }
                            if (homeRecommendations.isNotEmpty()) {
                                item(key = "reading_matches") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        MangaMatches(
                                            model = screenModel,
                                            items = homeRecommendations,
                                            isPersonalized = usePersonalizedMatches,
                                            onItemClick = openCatalogue,
                                            showReasons = showPersonalizedReasons && usePersonalizedMatches,
                                            modifier = constrainedModifier,
                                        )
                                    }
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

                            // 5. Popular Manga & Manhwa
                            if (catalogue.popular.isNotEmpty()) {
                                item(key = "catalogue_popular") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        AnimeContentRail(
                                            title = "Popular Manga & Manhwa",
                                            items = catalogue.popular.map { it.toMangaHomeItem() },
                                            onItemClick = openCatalogue,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 6. Currently Publishing
                            if (catalogue.publishing.isNotEmpty()) {
                                item(key = "catalogue_publishing") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        AnimeContentRail(
                                            title = "Currently Publishing",
                                            items = catalogue.publishing.map { it.toMangaHomeItem() },
                                            onItemClick = openCatalogue,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 7. Top Rated
                            if (catalogue.topRated.isNotEmpty()) {
                                item(key = "catalogue_top_rated") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        AnimeContentRail(
                                            title = "Top Rated",
                                            items = catalogue.topRated.map { it.toMangaHomeItem() },
                                            onItemClick = openCatalogue,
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
        @Composable get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.CalendarMonth else Icons.Outlined.CalendarMonth
            return TabOptions(
                index = 3u,
                title = stringResource(MR.strings.label_recent_updates),
                icon = rememberVectorPainter(icon),
            )
        }

    @Composable
    override fun Content() {
        TabbedScreen(
            MR.strings.label_recent_updates,
            persistentListOf(mangaUpdatesTab(LocalContext.current, fromMore = false)),
            useScreenHeadingTitle = true,
        )
    }
}
