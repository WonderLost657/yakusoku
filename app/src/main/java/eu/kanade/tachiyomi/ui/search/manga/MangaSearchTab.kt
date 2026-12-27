package eu.kanade.tachiyomi.ui.search.manga

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.search.ActiveFiltersRow
import eu.kanade.presentation.search.MangaSearchFilterSheet
import eu.kanade.presentation.search.QuickSearchFilterChip
import eu.kanade.presentation.search.SearchAnimeGrid
import eu.kanade.presentation.search.SearchEmptyState
import eu.kanade.presentation.search.SearchErrorState
import eu.kanade.presentation.search.SearchInputField
import eu.kanade.presentation.search.SearchLoadingSkeleton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.ui.discovery.manga.CatalogueDetails
import eu.kanade.tachiyomi.ui.discovery.manga.MangaCatalogRepository
import eu.kanade.tachiyomi.ui.discovery.manga.MangaExploreCategory
import eu.kanade.tachiyomi.ui.discovery.manga.MangaRegionFilter
import eu.kanade.tachiyomi.ui.discovery.manga.toMangaHomeItem
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.HomeScreen
import eu.kanade.tachiyomi.ui.home.MangaSources
import eu.kanade.tachiyomi.ui.search.ActiveFilterItem
import eu.kanade.tachiyomi.ui.search.AnimeSearchRanker
import eu.kanade.tachiyomi.ui.search.FilterCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.behavioursense.model.ReadingKind
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

object MangaSearchFilters {
    const val DEFAULT_SORT = "SEARCH_MATCH"

    val SORTS: List<Pair<String, String>> = listOf(
        "Relevance" to DEFAULT_SORT,
        "Trending" to "TRENDING_DESC",
        "Popular" to "POPULARITY_DESC",
        "Top Rated" to "SCORE_DESC",
    )

    val STATUSES: List<Pair<String, String>> = listOf(
        "Publishing" to "RELEASING",
        "Completed" to "FINISHED",
        "Hiatus" to "HIATUS",
        "Cancelled" to "CANCELLED",
        "Upcoming" to "NOT_YET_RELEASED",
    )
}

@Immutable
data class MangaSearchFilterState(
    val sort: String = MangaSearchFilters.DEFAULT_SORT,
    val region: MangaRegionFilter = MangaRegionFilter.ALL,
    val status: String? = null,
    val genre: String? = null,
) {
    val activeFilterCount: Int
        get() = (if (sort != MangaSearchFilters.DEFAULT_SORT && sort.isNotBlank()) 1 else 0) +
            (if (region != MangaRegionFilter.ALL) 1 else 0) +
            (if (!status.isNullOrBlank()) 1 else 0) +
            (if (!genre.isNullOrBlank()) 1 else 0)

    val isEmpty: Boolean
        get() = activeFilterCount == 0

    fun apiSortList(): List<String> = when (sort) {
        "TRENDING_DESC" -> listOf("TRENDING_DESC", "POPULARITY_DESC")
        "SCORE_DESC" -> listOf("SCORE_DESC", "POPULARITY_DESC")
        "POPULARITY_DESC" -> listOf("POPULARITY_DESC")
        else -> listOf(MangaSearchFilters.DEFAULT_SORT)
    }

    fun toActiveFilterItems(): List<ActiveFilterItem> = buildList {
        if (sort != MangaSearchFilters.DEFAULT_SORT && sort.isNotBlank()) {
            val label = MangaSearchFilters.SORTS.firstOrNull { it.second == sort }?.first ?: sort
            add(ActiveFilterItem(FilterCategory.SORT, sort, label))
        }
        if (region != MangaRegionFilter.ALL) {
            add(ActiveFilterItem(FilterCategory.TYPE, region.name, region.displayName))
        }
        status?.takeIf { it.isNotBlank() }?.let { value ->
            val label = MangaSearchFilters.STATUSES.firstOrNull { it.second == value }?.first ?: value
            add(ActiveFilterItem(FilterCategory.STATUS, value, label))
        }
        genre?.takeIf { it.isNotBlank() }?.let { value ->
            add(ActiveFilterItem(FilterCategory.GENRE, value, value))
        }
    }

    fun without(category: FilterCategory, value: String): MangaSearchFilterState = when (category) {
        FilterCategory.SORT -> copy(sort = MangaSearchFilters.DEFAULT_SORT)
        FilterCategory.TYPE -> copy(region = MangaRegionFilter.ALL)
        FilterCategory.STATUS -> if (status == value) copy(status = null) else this
        FilterCategory.GENRE -> if (genre == value) copy(genre = null) else this
        else -> this
    }
}

@Immutable
data class MangaSearchState(
    val query: String = "",
    val isLoading: Boolean = false,
    val results: List<HomeMediaItem> = emptyList(),
    val error: String? = null,
    val filters: MangaSearchFilterState = MangaSearchFilterState(),
    val isFilterSheetOpen: Boolean = false,
)

internal class MangaSearchScreenModel(
    initialQuery: String = "",
    openFiltersOnStart: Boolean = false,
    private val repository: MangaCatalogRepository = MangaCatalogRepository.SHARED_INSTANCE,
    private val searchRanker: AnimeSearchRanker = AnimeSearchRanker(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope? = null,
    private val readingStoreProvider: () -> ReadingStore? = {
        runCatching { Injekt.get<ReadingStore>() }.getOrNull()
    },
) : StateScreenModel<MangaSearchState>(
    MangaSearchState(query = initialQuery, isFilterSheetOpen = openFiltersOnStart),
) {
    private val modelScope = scope ?: screenModelScope
    private var searchJob: Job? = null
    private var searchGeneration = 0L
    private var lastExecutedQueryKey: String? = null
    private var lastExecutedFilters: MangaSearchFilterState? = null

    init {
        if (initialQuery.isNotBlank()) {
            search()
        } else {
            loadSuggestions()
        }
    }

    fun updateQuery(newQuery: String) {
        ++searchGeneration
        mutableState.update { it.copy(query = newQuery) }
        searchJob?.cancel()

        if (newQuery.isBlank() && state.value.filters.isEmpty) {
            loadSuggestions()
            return
        }

        searchJob = modelScope.launch {
            delay(MANGA_DEBOUNCE_MS)
            performSearch(newQuery.trim())
        }
    }

    fun submitQuery(query: String) {
        ++searchGeneration
        val trimmed = query.trim()
        mutableState.update { it.copy(query = query) }
        searchJob?.cancel()

        if (trimmed.isBlank() && state.value.filters.isEmpty) {
            loadSuggestions()
            return
        }

        searchJob = modelScope.launch {
            performSearch(trimmed)
        }
    }

    fun search(force: Boolean = false) {
        ++searchGeneration
        val query = state.value.query.trim()
        if (query.isBlank() && state.value.filters.isEmpty) {
            loadSuggestions()
            return
        }

        searchJob?.cancel()
        searchJob = modelScope.launch {
            performSearch(query, force = force)
        }
    }

    fun openFilterSheet() {
        mutableState.update { it.copy(isFilterSheetOpen = true) }
    }

    fun closeFilterSheet() {
        mutableState.update { it.copy(isFilterSheetOpen = false) }
    }

    fun applyFilters(newFilters: MangaSearchFilterState) {
        mutableState.update { it.copy(filters = newFilters, isFilterSheetOpen = false) }
        if (state.value.query.isBlank() && newFilters.isEmpty) {
            loadSuggestions()
        } else {
            search()
        }
    }

    fun resetFilters() {
        mutableState.update { it.copy(filters = MangaSearchFilterState(), isFilterSheetOpen = false) }
        if (state.value.query.isBlank()) {
            loadSuggestions()
        } else {
            search()
        }
    }

    fun removeFilter(category: FilterCategory, value: String) {
        val updated = state.value.filters.without(category, value)
        mutableState.update { it.copy(filters = updated) }
        if (state.value.query.isBlank() && updated.isEmpty) {
            loadSuggestions()
        } else {
            search()
        }
    }

    fun openDetails(item: HomeMediaItem, navigator: Navigator) {
        val anilistId = item.anilistId ?: item.id.removePrefix("anilist_manga_").toIntOrNull() ?: return
        readingStoreProvider()?.recordCatalogueWork(
            anilistId = anilistId,
            title = item.title,
            genres = item.genres,
            tags = emptyList(),
            format = item.format,
            kind = ReadingKind.SELECTION,
        )
        navigator.push(CatalogueDetails(anilistId))
    }

    private suspend fun performSearch(query: String, force: Boolean = false) {
        val currentFilters = state.value.filters
        val generation = searchGeneration
        val queryKey = query.lowercase()
        if (!force &&
            queryKey == lastExecutedQueryKey &&
            currentFilters == lastExecutedFilters &&
            state.value.results.isNotEmpty()
        ) {
            return
        }
        mutableState.update { it.copy(isLoading = true, error = null) }

        try {
            val works = withContext(ioDispatcher) {
                withTimeoutOrNull(MANGA_SEARCH_TIMEOUT_MS) {
                    if (query.isBlank()) {
                        val sort = if (currentFilters.sort == MangaSearchFilters.DEFAULT_SORT) {
                            listOf("TRENDING_DESC", "POPULARITY_DESC")
                        } else {
                            currentFilters.apiSortList()
                        }
                        repository.browseCatalogue(
                            region = currentFilters.region,
                            genre = currentFilters.genre,
                            status = currentFilters.status,
                            sort = sort,
                            page = 1,
                        )
                    } else {
                        repository.searchCatalogue(
                            query = query,
                            region = currentFilters.region,
                            genre = currentFilters.genre,
                            status = currentFilters.status,
                            page = 1,
                            sort = currentFilters.apiSortList(),
                        )
                    }
                }
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (generation == searchGeneration &&
                state.value.query.trim() == query &&
                state.value.filters == currentFilters
            ) {
                if (works == null) {
                    lastExecutedQueryKey = null
                    lastExecutedFilters = null
                    mutableState.update {
                        it.copy(
                            isLoading = false,
                            error = TIMEOUT_ERROR_MESSAGE,
                        )
                    }
                    return
                }
                val mapped = works.distinctBy { work -> work.id }.map { work -> work.toMangaHomeItem() }
                val finalResults = if (query.isNotBlank() && currentFilters.sort == MangaSearchFilters.DEFAULT_SORT) {
                    val ranked = searchRanker.rankAndFilter(query, mapped)
                    val rankedIds = ranked.mapTo(mutableSetOf()) { it.id }
                    ranked + mapped.filterNot { it.id in rankedIds }
                } else {
                    mapped
                }
                lastExecutedQueryKey = queryKey
                lastExecutedFilters = currentFilters
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = finalResults,
                        error = null,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (generation == searchGeneration &&
                state.value.query.trim() == query &&
                state.value.filters == currentFilters
            ) {
                lastExecutedQueryKey = null
                lastExecutedFilters = null
                val message = if (e is AnilistRateLimitException) {
                    "AniList is busy. Try again in ${e.retryAfterSeconds ?: 60}s."
                } else {
                    "Search failed: ${e.message ?: "Unable to load AniList."}"
                }
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        error = message,
                    )
                }
            }
        }
    }

    private fun loadSuggestions() {
        val generation = ++searchGeneration
        lastExecutedQueryKey = null
        lastExecutedFilters = null
        searchJob?.cancel()
        searchJob = modelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            try {
                val trending = withContext(ioDispatcher) {
                    withTimeoutOrNull(MANGA_SEARCH_TIMEOUT_MS) {
                        repository.getSectionPage(
                            category = MangaExploreCategory.TRENDING,
                            page = 1,
                        )
                    }
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (generation != searchGeneration) return@launch
                if (trending == null) {
                    mutableState.update { it.copy(isLoading = false, error = TIMEOUT_ERROR_MESSAGE) }
                    return@launch
                }
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = trending.distinctBy { work -> work.id }.map { work -> work.toMangaHomeItem() },
                        error = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (generation != searchGeneration) return@launch
                val message = if (e is AnilistRateLimitException) {
                    "AniList is busy. Try again in ${e.retryAfterSeconds ?: 60}s."
                } else {
                    "Unable to load suggestions."
                }
                mutableState.update { it.copy(isLoading = false, error = message) }
            }
        }
    }

    override fun onDispose() {
        searchJob?.cancel()
        super.onDispose()
    }

    companion object {
        const val MANGA_DEBOUNCE_MS = 220L
        const val MANGA_SEARCH_TIMEOUT_MS = 8_000L
        const val TIMEOUT_ERROR_MESSAGE = "Search timed out. Check your connection and retry."
    }
}

data class MangaSearchTab(
    val initialQuery: String = "",
    val openFiltersOnStart: Boolean = false,
) : Screen() {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel {
            MangaSearchScreenModel(
                initialQuery = initialQuery,
                openFiltersOnStart = openFiltersOnStart,
            )
        }
        val state by screenModel.state.collectAsState()

        val displayedItems = state.results
        val showingSuggestions = state.query.isBlank() && state.filters.isEmpty
        val recentPreference = remember {
            runCatching {
                Injekt.get<PreferenceStore>().getString("yakusoku_recent_manga_searches", "[]")
            }.getOrNull()
        }
        var recentQueries by remember {
            mutableStateOf(
                recentPreference?.let { pref ->
                    runCatching { Json.decodeFromString<List<String>>(pref.get()) }.getOrDefault(emptyList())
                }.orEmpty(),
            )
        }
        fun rememberQuery(query: String) {
            val value = query.trim()
            if (value.isEmpty()) return
            recentQueries = (listOf(value) + recentQueries.filterNot { it.equals(value, ignoreCase = true) }).take(8)
            recentPreference?.set(Json.encodeToString(recentQueries))
        }

        val maxWidth = recommendedContentMaxWidth()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top +
                            WindowInsetsSides.Horizontal,
                    ),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                SearchInputField(
                    query = state.query,
                    onQueryChange = screenModel::updateQuery,
                    onSearch = {
                        rememberQuery(state.query)
                        screenModel.search()
                    },
                    onFilterClick = screenModel::openFilterSheet,
                    isFilterActive = !state.filters.isEmpty,
                    isSearching = state.isLoading,
                    placeholder = "Search manga, authors, or sources",
                    autoFocus = !openFiltersOnStart,
                    onBackClick = {
                        if (navigator.canPop) {
                            navigator.pop()
                        } else {
                            navigator.replaceAll(HomeScreen)
                        }
                    },
                )

                // Quick filter strip mirroring SearchTab
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CinematicTokens.Canvas),
                    contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item("sources") {
                        QuickSearchFilterChip(
                            label = "All sources",
                            selected = false,
                            onClick = { navigator.push(MangaSources()) },
                        )
                    }
                    item("manhwa") {
                        val manhwaSelected = state.filters.region == MangaRegionFilter.MANHWA
                        QuickSearchFilterChip(
                            label = "Manhwa",
                            selected = manhwaSelected,
                            onClick = {
                                screenModel.applyFilters(
                                    state.filters.copy(
                                        region =
                                        if (manhwaSelected) MangaRegionFilter.ALL else MangaRegionFilter.MANHWA,
                                    ),
                                )
                            },
                        )
                    }
                    item("publishing") {
                        val publishingSelected = state.filters.status == "RELEASING"
                        QuickSearchFilterChip(
                            label = "Publishing",
                            selected = publishingSelected,
                            onClick = {
                                screenModel.applyFilters(
                                    state.filters.copy(
                                        status = if (publishingSelected) null else "RELEASING",
                                    ),
                                )
                            },
                        )
                    }
                    item("sort") {
                        val sortDisplay =
                            MangaSearchFilters.SORTS.firstOrNull { it.second == state.filters.sort }?.first
                                ?: "Relevance"
                        QuickSearchFilterChip(
                            label = "Sort: $sortDisplay",
                            selected = state.filters.sort != MangaSearchFilters.DEFAULT_SORT,
                            onClick = screenModel::openFilterSheet,
                        )
                    }
                }
                HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)

                ActiveFiltersRow(
                    items = state.filters.toActiveFilterItems(),
                    onRemoveFilter = screenModel::removeFilter,
                    onClearAll = screenModel::resetFilters,
                )

                if (recentQueries.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Recent searches",
                                style = CinematicTokens.LabelMediumStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            CinematicTextButton(
                                text = "Clear",
                                onClick = {
                                    recentQueries = emptyList()
                                    recentPreference?.set("[]")
                                },
                                contentColor = CinematicTokens.AccentGold,
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            itemsIndexed(recentQueries, key = { _, q -> q }) { index, query ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                screenModel.submitQuery(query)
                                            }
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(
                                            text = query,
                                            style = CinematicTokens.BodyMediumStyle,
                                            color = CinematicTokens.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (index < recentQueries.lastIndex) {
                                        Text(
                                            text = "•",
                                            style = CinematicTokens.BodySmallStyle,
                                            color = CinematicTokens.Divider,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val topSuggestion = displayedItems.firstOrNull()?.title
                if (state.query.isNotBlank() &&
                    !topSuggestion.isNullOrBlank() &&
                    !topSuggestion.equals(state.query.trim(), ignoreCase = true)
                ) {
                    HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                rememberQuery(topSuggestion)
                                screenModel.submitQuery(topSuggestion)
                            }
                            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = CinematicTokens.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = topSuggestion,
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Outlined.NorthWest,
                            contentDescription = null,
                            tint = CinematicTokens.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val searchStateKey = when {
                        state.isLoading && displayedItems.isEmpty() -> 0
                        state.error != null -> 1
                        displayedItems.isEmpty() -> 2
                        else -> 3
                    }
                    val motionEnabled = cinematicMotionEnabled()
                    val refiningAlpha by animateFloatAsState(
                        targetValue = if (state.isLoading && displayedItems.isNotEmpty()) 0.6f else 1f,
                        animationSpec = if (motionEnabled) {
                            CinematicTokens.selectionFeedbackTween()
                        } else {
                            snap()
                        },
                        label = "manga_search_refining_alpha",
                    )
                    AnimatedContent(
                        targetState = searchStateKey,
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(animationSpec = CinematicTokens.tabEnterTween())
                                    .togetherWith(fadeOut(animationSpec = CinematicTokens.tabExitTween()))
                            } else {
                                EnterTransition.None.togetherWith(ExitTransition.None)
                            }
                        },
                        label = "manga_search_results_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { key ->
                        when (key) {
                            0 -> SearchLoadingSkeleton(statusText = "Searching manga…")
                            1 -> SearchErrorState(
                                message = state.error
                                    ?: "Could not connect to AniList. Check your network or browse sources.",
                                onRetry = { screenModel.search(force = true) },
                                onSwitchSource = { navigator.push(MangaSources()) },
                            )
                            2 -> SearchEmptyState(
                                message = "No manga found",
                                onReset = {
                                    screenModel.resetFilters()
                                    screenModel.updateQuery("")
                                },
                            )
                            else -> SearchAnimeGrid(
                                items = displayedItems,
                                onItemClick = { item ->
                                    rememberQuery(state.query)
                                    screenModel.openDetails(item, navigator)
                                },
                                modifier = Modifier.graphicsLayer { alpha = refiningAlpha },
                                header = {
                                    Column {
                                        Text(
                                            text = if (showingSuggestions) "Suggestions" else "Results",
                                            style = CinematicTokens.SectionHeadingStyle,
                                            color = CinematicTokens.TextPrimary,
                                            modifier = Modifier.padding(
                                                horizontal = CinematicTokens.OuterMarginPhone,
                                                vertical = 12.dp,
                                            ),
                                        )
                                        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        if (state.isFilterSheetOpen) {
            MangaSearchFilterSheet(
                filters = state.filters,
                onApply = screenModel::applyFilters,
                onReset = screenModel::resetFilters,
                onDismiss = screenModel::closeFilterSheet,
            )
        }
    }
}
