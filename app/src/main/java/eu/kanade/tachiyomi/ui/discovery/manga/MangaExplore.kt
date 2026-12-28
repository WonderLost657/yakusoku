package eu.kanade.tachiyomi.ui.discovery.manga

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.ui.discovery.CinematicCategoryTabsRow
import eu.kanade.tachiyomi.ui.discovery.DiscoveryAdaptiveGrid
import eu.kanade.tachiyomi.ui.discovery.DiscoveryLoadingSkeleton
import eu.kanade.tachiyomi.ui.discovery.ExploreEditorialFeed
import eu.kanade.tachiyomi.ui.entries.manga.CanonicalMangaMatcher
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.util.lang.runSuspendCatching
import tachiyomi.domain.entries.manga.interactor.GetLibraryManga
import tachiyomi.domain.tasterank.ml.ArtifactValidationResult
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.rankReadingCatalog
import tachiyomi.presentation.core.components.material.PullRefresh
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun MangaExplore(
    model: MangaExploreModel,
    openSources: () -> Unit,
    openSearch: (openFilters: Boolean) -> Unit = {},
) {
    var region by rememberSaveable { mutableStateOf(MangaRegionFilter.ALL) }
    var category by rememberSaveable { mutableStateOf(MangaExploreCategory.FOR_YOU) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }

    val recPrefs = remember { runCatching { Injekt.get<RecommendationPreferences>() }.getOrNull() }
    val showReasonsPref = remember(recPrefs) { recPrefs?.showPersonalizedReasons() }
    var showPersonalizedReasons by remember(showReasonsPref) {
        mutableStateOf(runCatching { (showReasonsPref?.get() as Any?) as? Boolean }.getOrNull() ?: true)
    }
    LaunchedEffect(showReasonsPref) {
        runSuspendCatching {
            showReasonsPref?.changes()?.collect { value ->
                ((value as Any?) as? Boolean)?.let { showPersonalizedReasons = it }
            }
        }
    }

    val activeFilter = CatalogueFilter("", region, category, genre)
    val resetFilters = {
        region = MangaRegionFilter.ALL
        category = MangaExploreCategory.FOR_YOU
        genre = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas),
    ) {
        PullRefresh(
            refreshing = model.refreshing,
            enabled = !model.loading,
            onRefresh = { model.refresh() },
        ) {
            val maxWidth = recommendedContentMaxWidth()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
                ) {
                    // Header matching DiscoveryTab
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CinematicTokens.OuterMarginPhone)
                            .padding(top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.nav_explore),
                            style = CinematicTokens.ScreenHeadingStyle,
                            color = CinematicTokens.TextPrimary,
                        )
                        CinematicTextButton(
                            text = "Sources",
                            onClick = openSources,
                        )
                    }

                    // Read-only search bar matching DiscoveryTab
                    Surface(
                        onClick = { openSearch(false) },
                        shape = CinematicTokens.ShapeCard,
                        color = CinematicTokens.Surface,
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = CinematicTokens.OuterMarginPhone)
                            .padding(bottom = 8.dp)
                            .heightIn(min = 48.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = CinematicTokens.TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Search manga, authors, or sources",
                                style = CinematicTokens.BodyMediumStyle,
                                color = CinematicTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { openSearch(true) },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Filter",
                                    tint = CinematicTokens.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Category tabs matching DiscoveryCategoryChipsRow
                    CinematicCategoryTabsRow(
                        options = MangaExploreCategory.entries,
                        selected = category,
                        label = { it.displayName },
                        onSelected = {
                            category = it
                            if (it != MangaExploreCategory.GENRES) genre = null
                        },
                    )

                    // Region & genre sub-filters matching DiscoverySubFilterRow
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(
                            horizontal = CinematicTokens.OuterMarginPhone,
                            vertical = 8.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(
                            items = MangaRegionFilter.entries,
                            key = { it.name },
                            contentType = { "manga_region_chip" },
                        ) { option ->
                            CinematicFilterChip(
                                selected = option == region,
                                onClick = { region = option },
                                label = option.displayName,
                                shape = CircleShape,
                            )
                        }
                    }

                    if (category == MangaExploreCategory.GENRES) {
                        val genreOptions = remember { listOf(null) + mangaGenres }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(
                                start = CinematicTokens.OuterMarginPhone,
                                end = CinematicTokens.OuterMarginPhone,
                                bottom = 8.dp,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(
                                items = genreOptions,
                                key = { it ?: "__all__" },
                                contentType = { "manga_genre_chip" },
                            ) { option ->
                                CinematicFilterChip(
                                    selected = option == genre,
                                    onClick = { genre = option },
                                    label = option ?: "All genres",
                                    shape = CircleShape,
                                )
                            }
                        }
                    }

                    val bottomDockPadding = 24.dp + LocalFloatingPillPadding.current
                    val motionEnabled = cinematicMotionEnabled()

                    LaunchedEffect(activeFilter) { model.select(activeFilter) }

                    AnimatedContent(
                        targetState = category,
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(animationSpec = CinematicTokens.tabEnterTween())
                                    .togetherWith(fadeOut(animationSpec = CinematicTokens.tabExitTween()))
                            } else {
                                EnterTransition.None.togetherWith(ExitTransition.None)
                            }
                        },
                        label = "manga_explore_category_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { _ ->
                        key(activeFilter) {
                            CatalogueResults(
                                model = model,
                                filter = activeFilter,
                                showPersonalizedReasons = showPersonalizedReasons,
                                bottomDockPadding = bottomDockPadding,
                                onGenreClick = { selectedGenre ->
                                    category = MangaExploreCategory.GENRES
                                    genre = selectedGenre
                                },
                                onResetFilters = resetFilters,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal data class CatalogueFilter(
    val query: String,
    val region: MangaRegionFilter,
    val category: MangaExploreCategory,
    val genre: String?,
) {
    val editorial get() = category == MangaExploreCategory.FOR_YOU && query.isEmpty()
}

// Keep only the current query and its loaded pages while Voyager parks this tab.
internal class MangaExploreModel(
    private val repository: MangaCatalogRepository = MangaCatalogRepository.SHARED_INSTANCE,
    private val readingStoreProvider: () -> ReadingStore? = { runCatching { Injekt.get<ReadingStore>() }.getOrNull() },
    private val basePreferencesProvider: () -> BasePreferences? = {
        runCatching { Injekt.get<BasePreferences>() }.getOrNull()
    },
    private val getLibraryMangaProvider: () -> GetLibraryManga? = {
        runCatching { Injekt.get<GetLibraryManga>() }.getOrNull()
    },
    private val sourcePreferencesProvider: () -> SourcePreferences? = {
        runCatching { Injekt.get<SourcePreferences>() }.getOrNull()
    },
    private val tasteRankCoordinatorProvider: () -> TasteRankCoordinator? = {
        runCatching { Injekt.get<TasteRankCoordinator>() }.getOrNull()
    },
    private val trackerTasteSnapshotStoreProvider: () ->
    eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore? = {
        runCatching { Injekt.get<eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore>() }.getOrNull()
    },
) : ScreenModel {
    var filter by mutableStateOf<CatalogueFilter?>(null)
        private set
    var feed by mutableStateOf(MangaExploreFeed())
        private set
    var rows by mutableStateOf(emptyList<AnilistMedia>())
        private set
    var tasteMatches by mutableStateOf(emptyList<HomeMediaItem>())
        private set
    var isPersonalized by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var more by mutableStateOf(false)
        private set
    private var page = 1
    private var request: Job? = null
    private var rankingJob: Job? = null

    fun select(next: CatalogueFilter) {
        if (filter == next) return
        request?.cancel()
        rankingJob?.cancel()
        filter = next
        page = 1
        rows = emptyList()
        feed = MangaExploreFeed()
        tasteMatches = emptyList()
        isPersonalized = false
        more = false
        loading = false
        refreshing = false
        load()
    }

    fun refresh() {
        val selected = filter ?: return
        if (loading) return
        if (!selected.editorial) {
            page = 1
            rows = emptyList()
            more = false
        }
        load(retry = true, fromRefresh = true)
    }

    fun load(retry: Boolean = false, fromRefresh: Boolean = false) {
        val selected = filter ?: return
        if (loading) return
        val (query, region, category, genre) = selected
        loading = true
        if (fromRefresh) refreshing = true
        error = null
        request = screenModelScope.launch {
            try {
                if (query.isNotEmpty() && page == 1 && !fromRefresh) delay(350)
                if (selected.editorial) {
                    val loaded = withContext(Dispatchers.IO) { repository.getExploreFeed(region, genre, retry) }
                    feed = loaded
                    scheduleTasteRanking(loaded.allDistinct)
                } else {
                    val next = withContext(Dispatchers.IO) {
                        if (query.isEmpty()) {
                            repository.getSectionPage(category, region, genre, page)
                        } else {
                            val sort = if (category ==
                                MangaExploreCategory.FOR_YOU
                            ) {
                                listOf("SEARCH_MATCH")
                            } else {
                                category.apiSort
                            }
                            repository.searchCatalogue(query, region, genre, category.apiStatus, page, sort = sort)
                        }
                    }
                    rows = if (page == 1) next.distinctBy { it.id } else (rows + next).distinctBy { it.id }
                    more = next.size == MangaCatalogRepository.GRID_PER_PAGE
                    page++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ensureActive()
                error = if (e is AnilistRateLimitException) {
                    "AniList is busy. Try again in ${e.retryAfterSeconds ?: 60}s."
                } else {
                    "Couldn’t load AniList."
                }
            } finally {
                if (isActive) {
                    loading = false
                    refreshing = false
                }
            }
        }
    }

    private fun scheduleTasteRanking(pool: List<AnilistMedia>) {
        rankingJob?.cancel()
        if (pool.isEmpty()) {
            tasteMatches = emptyList()
            isPersonalized = false
            return
        }
        val store = readingStoreProvider() ?: run {
            tasteMatches = emptyList()
            isPersonalized = false
            return
        }
        val basePrefs = basePreferencesProvider()
        val getLibrary = getLibraryMangaProvider()
        val sourcePrefs = sourcePreferencesProvider()
        if (basePrefs == null || getLibrary == null || sourcePrefs == null) {
            tasteMatches = emptyList()
            isPersonalized = false
            return
        }
        rankingJob = screenModelScope.launch {
            combine(
                basePrefs.incognitoMode().changes(),
                store.prefs.reading().changes(),
                store.prefs.transfer().changes(),
                store.prefs.rawEventRetentionDays().changes(),
                store.prefs.useTrackerTaste().changes(),
            ) { incognito, readingEnabled, transferEnabled, _, _ ->
                Triple(incognito, readingEnabled, transferEnabled)
            }.collectLatest { (incognito, readingEnabled, transferEnabled) ->
                if (incognito || !readingEnabled || !store.hasCurrentOwner()) {
                    tasteMatches = emptyList()
                    isPersonalized = false
                    return@collectLatest
                }
                val library = getLibrary.subscribe()
                val saved = sourcePrefs.savedMangaCatalogue().changes()
                store.revision.collectLatest {
                    val profiles = if (transferEnabled) store.animeProfiles() else flowOf(null)
                    combine(
                        profiles,
                        library,
                        saved,
                    ) { _, works, bookmarks ->
                        works.map { CanonicalMangaMatcher.normalizeTitle(it.manga.title) }.toSet() to
                            bookmarks.map { it.substringBefore(':') }.toSet()
                    }.collectLatest { (titles, ids) ->
                        val ranked = withContext(Dispatchers.Default) {
                            val profile = store.project().profile
                            val trackerExclusion = if (store.prefs.useTrackerTaste().get()) {
                                eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteMapper.buildExclusionSet(
                                    withContext(Dispatchers.IO) {
                                        trackerTasteSnapshotStoreProvider()?.load()?.mangaEntries.orEmpty()
                                    },
                                )
                            } else {
                                eu.kanade.tachiyomi.data.ytie.tracker.TrackerExclusionSet()
                            }
                            val eligible = pool.filter { work ->
                                work.id.toString() !in ids &&
                                    work.id.toLong() !in trackerExclusion.anilistIds &&
                                    work.allTitles().none {
                                        CanonicalMangaMatcher.normalizeTitle(it) in titles ||
                                            eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteMapper
                                                .normalizeTitle(it) in trackerExclusion.normalizedTitles
                                    }
                            }
                            val artifact = tasteRankCoordinatorProvider()?.activeModelArtifact()
                            val validArtifact = artifact?.takeIf {
                                ModelArtifactValidator.validate(it, requireProductionGate = true) is
                                    ArtifactValidationResult.Valid
                            }
                            val result = TasteRankEngine().rankReadingCatalog(
                                candidates = eligible.map { it.toReadingCatalogCandidate() },
                                profile = profile,
                                engineMode = if (validArtifact != null) {
                                    TasteRankEngineMode.TASTERANK_LEARNED
                                } else {
                                    TasteRankEngineMode.TASTERANK_STATISTICAL
                                },
                                modelArtifact = validArtifact,
                            )
                            result.ranked.mapNotNull { row ->
                                val content = row.candidate.content
                                val reason = content.deduplicatedFeatures.firstOrNull {
                                    it.featureId in profile.explicitPreferences.preferredFeatureIds
                                }?.displayName ?: row.breakdown.positiveMatches.firstOrNull() ?: return@mapNotNull null
                                eligible.find { it.id == content.anilistId }?.toMangaHomeItem(reason)
                            }.take(12)
                        }
                        tasteMatches = ranked
                        isPersonalized = ranked.isNotEmpty()
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogueResults(
    model: MangaExploreModel,
    filter: CatalogueFilter,
    showPersonalizedReasons: Boolean,
    bottomDockPadding: Dp,
    onGenreClick: (String) -> Unit,
    onResetFilters: () -> Unit,
) {
    if (model.filter != filter) {
        DiscoveryLoadingSkeleton(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = bottomDockPadding),
        )
        return
    }
    val navigator = LocalNavigator.currentOrThrow
    val editorial = filter.editorial
    val feed = model.feed
    val rows = model.rows
    val error = model.error
    val loading = model.loading
    val media = remember(feed, rows) { (if (editorial) feed.allDistinct else rows).associateBy { it.id } }
    val open: (HomeMediaItem) -> Unit = { item ->
        media[item.anilistId]?.let { navigator.push(CatalogueDetails(it.id)) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (media.isNotEmpty() && (error != null || feed.isOfflineFallback)) {
            CatalogueCachedBanner(
                message = error ?: "Showing cached titles while offline.",
                retryEnabled = !loading,
                onRetry = { model.load(retry = true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
            )
        }

        when {
            media.isEmpty() && loading -> {
                DiscoveryLoadingSkeleton(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomDockPadding),
                )
            }
            media.isEmpty() && error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomDockPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CinematicErrorState(
                        title = "Unable to load manga",
                        message = error,
                        onRetry = { model.load(retry = true) },
                    )
                }
            }
            media.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = bottomDockPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CinematicEmptyState(
                        title = "No matching manga",
                        subtitle = "Try another keyword, region, category, or genre.",
                        actionText = "Reset filters",
                        onActionClick = onResetFilters,
                    )
                }
            }
            editorial -> {
                val allItems = remember(feed) { feed.allDistinct.map { it.toMangaHomeItem() } }
                val spotlightItem = remember(feed) { feed.featured?.toMangaHomeItem() }
                val usePersonalized = model.isPersonalized && model.tasteMatches.isNotEmpty()
                val fallbackPicks = remember(feed) {
                    buildMangaFallbackRecommendations(
                        pool = feed.allDistinct,
                        excludeIds = setOfNotNull(feed.featured?.id),
                        limit = 6,
                    )
                }
                val recommendationItems =
                    remember(
                        usePersonalized,
                        model.tasteMatches,
                        fallbackPicks,
                        spotlightItem,
                        showPersonalizedReasons,
                    ) {
                        when {
                            usePersonalized -> {
                                val filtered = model.tasteMatches.filterNot { it.id == spotlightItem?.id }.take(6)
                                if (showPersonalizedReasons) filtered else filtered.map { it.copy(explanation = null) }
                            }
                            else -> fallbackPicks
                        }
                    }
                val orderedEditorialItems = remember(spotlightItem, recommendationItems, allItems) {
                    (listOfNotNull(spotlightItem) + recommendationItems + allItems).distinctBy { it.id }
                }
                ExploreEditorialFeed(
                    spotlight = spotlightItem,
                    items = orderedEditorialItems,
                    isPersonalized = usePersonalized,
                    onItemClick = open,
                    onGenreClick = onGenreClick,
                    genres = mangaGenres.take(6),
                    tasteMatchesOverride = recommendationItems,
                    contentPadding = PaddingValues(
                        start = CinematicTokens.OuterMarginPhone,
                        end = CinematicTokens.OuterMarginPhone,
                        top = 16.dp,
                        bottom = bottomDockPadding,
                    ),
                )
            }
            else -> {
                val gridItems = remember(rows) { rows.map { it.toMangaHomeItem() } }
                DiscoveryAdaptiveGrid(
                    items = gridItems,
                    onItemClick = open,
                    onLoadMore = { model.load() },
                    isPaginating = loading,
                    hasNextPage = model.more && error == null,
                    contentPadding = PaddingValues(
                        start = CinematicTokens.OuterMarginPhone,
                        end = CinematicTokens.OuterMarginPhone,
                        top = 12.dp,
                        bottom = bottomDockPadding,
                    ),
                )
            }
        }
    }
}

internal fun buildMangaFallbackRecommendations(
    pool: List<AnilistMedia>,
    excludeIds: Set<Int> = emptySet(),
    limit: Int = 6,
): List<HomeMediaItem> {
    if (pool.isEmpty() || limit <= 0) return emptyList()
    val filtered = if (excludeIds.isEmpty()) pool else pool.filter { it.id !in excludeIds }
    return filtered
        .ifEmpty { pool }
        .distinctBy { it.id }
        .take(limit)
        .map { it.toMangaHomeItem(explanation = null) }
}

@Composable
private fun CatalogueCachedBanner(
    message: String,
    retryEnabled: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CinematicTokens.ShapeSmall,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = CinematicTokens.Warning,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            CinematicTextButton(
                text = "Retry",
                enabled = retryEnabled,
                onClick = onRetry,
            )
        }
    }
}
