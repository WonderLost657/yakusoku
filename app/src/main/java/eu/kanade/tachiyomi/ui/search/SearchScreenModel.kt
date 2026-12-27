/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.ui.search

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.prefetch.PrefetchManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId as getSourceAnilistId

@Immutable
data class SearchState(
    val query: String = "",
    val isLoading: Boolean = false,
    val results: List<HomeMediaItem> = emptyList(),
    val error: String? = null,
    val filters: SearchFilterState = SearchFilterState(),
    val isFilterSheetOpen: Boolean = false,
)

class SearchScreenModel(
    initialQuery: String = "",
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val searchRanker: AnimeSearchRanker = AnimeSearchRanker(),
    private val updateAnime: UpdateAnime? = runCatching { Injekt.get<UpdateAnime>() }.getOrNull(),
    private val prefetchManager: PrefetchManager? = runCatching { Injekt.get<PrefetchManager>() }.getOrNull(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = if (ioDispatcher ==
        Dispatchers.IO
    ) {
        Dispatchers.Default
    } else {
        ioDispatcher
    },
    scope: CoroutineScope? = null,
    private val ytieEngine: eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>()
    }.getOrNull(),
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) : StateScreenModel<SearchState>(SearchState(query = initialQuery)) {

    private val modelScope = scope ?: screenModelScope
    private var searchJob: Job? = null
    private var enrichmentJob: Job? = null
    private var searchGeneration = 0L
    private var lastExecutedQuery: String? = null
    private var lastExecutedFilters: SearchFilterState? = null
    private val searchSessionId: String? = ytieEngine?.startSearchSession()

    private data class SearchCacheKey(val normalizedQuery: String, val filters: SearchFilterState)
    private data class CachedSearchResult(val items: List<HomeMediaItem>, val timestampMs: Long)
    private data class FetchOutcome<T>(val data: T, val failed: Boolean, val timedOut: Boolean = false)

    private val resultCache = object : LinkedHashMap<SearchCacheKey, CachedSearchResult>(
        CACHE_MAX_ENTRIES,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SearchCacheKey, CachedSearchResult>?): Boolean {
            return size > CACHE_MAX_ENTRIES
        }
    }

    private fun getCached(key: SearchCacheKey): List<HomeMediaItem>? = synchronized(resultCache) {
        val entry = resultCache[key] ?: return null
        if (clockMs() - entry.timestampMs < CACHE_TTL_MS) {
            entry.items
        } else {
            resultCache.remove(key)
            null
        }
    }

    private fun putCached(key: SearchCacheKey, items: List<HomeMediaItem>) = synchronized(resultCache) {
        resultCache[key] = CachedSearchResult(items, clockMs())
    }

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
        enrichmentJob?.cancel()
        prefetchManager?.cancelAll()

        if (newQuery.isBlank() && state.value.filters.isEmpty) {
            loadSuggestions()
            return
        }

        searchJob = modelScope.launch {
            delay(DEBOUNCE_MS)
            performSearch(newQuery.trim())
        }
    }

    fun submitQuery(query: String) {
        ++searchGeneration
        val trimmed = query.trim()
        mutableState.update { it.copy(query = query) }
        searchJob?.cancel()
        enrichmentJob?.cancel()
        prefetchManager?.cancelAll()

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
        enrichmentJob?.cancel()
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

    fun setFilterSheetOpen(isOpen: Boolean) {
        mutableState.update { it.copy(isFilterSheetOpen = isOpen) }
    }

    fun applyFilters(newFilters: SearchFilterState) {
        mutableState.update { it.copy(filters = newFilters, isFilterSheetOpen = false) }
        if (searchSessionId != null) {
            ytieEngine?.recordSearchFilterChanged(
                searchSessionId = searchSessionId,
                filtersSummary = summarizeFilters(newFilters),
                sortMode = newFilters.sort,
            )
        }
        search()
    }

    fun resetFilters() {
        val reset = SearchFilterState()
        mutableState.update { it.copy(filters = reset, isFilterSheetOpen = false) }
        if (searchSessionId != null) {
            ytieEngine?.recordSearchFilterChanged(
                searchSessionId = searchSessionId,
                filtersSummary = emptyList(),
                sortMode = reset.sort,
            )
        }
        if (state.value.query.isBlank()) {
            loadSuggestions()
        } else {
            search()
        }
    }

    fun removeFilter(category: FilterCategory, value: String) {
        val updated = state.value.filters.without(category, value)
        mutableState.update { it.copy(filters = updated) }
        if (searchSessionId != null) {
            ytieEngine?.recordSearchFilterChanged(
                searchSessionId = searchSessionId,
                filtersSummary = summarizeFilters(updated),
                sortMode = updated.sort,
            )
        }
        if (state.value.query.isBlank() && updated.isEmpty) {
            loadSuggestions()
        } else {
            search()
        }
    }

    private fun summarizeFilters(filters: SearchFilterState): List<String> = buildList {
        filters.genres.forEach { add("genre:$it") }
        filters.languages.forEach { add("lang:$it") }
        filters.types.forEach { add("type:$it") }
        filters.statuses.forEach { add("status:$it") }
        filters.years.forEach { add("year:$it") }
    }

    fun toggleGenre(genre: String) {
        val updated = state.value.filters.withToggled(FilterCategory.GENRE, genre)
        applyFilters(updated)
    }

    private suspend fun performSearch(query: String, force: Boolean = false) {
        val currentFilters = state.value.filters
        val generation = searchGeneration
        val cacheKey = SearchCacheKey(query.lowercase(), currentFilters)

        if (!force &&
            query.equals(lastExecutedQuery, ignoreCase = true) &&
            currentFilters == lastExecutedFilters &&
            state.value.results.isNotEmpty()
        ) {
            return
        }

        if (!force && query.isNotBlank()) {
            val cached = getCached(cacheKey)
            if (cached != null) {
                lastExecutedQuery = query
                lastExecutedFilters = currentFilters
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = cached,
                        error = null,
                    )
                }
                return
            }
        }

        lastExecutedQuery = query
        lastExecutedFilters = currentFilters
        mutableState.update { it.copy(isLoading = true, error = null) }

        try {
            val filterList = currentFilters.toAnimeFilterList()
            val (sourceOutcome, anilistOutcome) = coroutineScope {
                val sourceDeferred = async(ioDispatcher) {
                    try {
                        val result = withTimeoutOrNull(SOURCE_SEARCH_TIMEOUT_MS) {
                            val onlineSource = sourceManager.getOnlineSources().firstOrNull()
                            if (onlineSource != null) {
                                onlineSource.getSearchAnime(1, query, filterList).animes
                            } else {
                                emptyList()
                            }
                        }
                        if (result == null) {
                            logcat(LogPriority.WARN) {
                                "Online source search timed out after ${SOURCE_SEARCH_TIMEOUT_MS}ms"
                            }
                            FetchOutcome(emptyList(), failed = true, timedOut = true)
                        } else {
                            FetchOutcome(result, failed = false)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: LinkageError) {
                        logcat(LogPriority.WARN, e) { "Extension linkage error during search" }
                        FetchOutcome(emptyList(), failed = true)
                    } catch (e: Exception) {
                        logcat(LogPriority.WARN, e) { "Online source search failed" }
                        FetchOutcome(emptyList(), failed = true)
                    }
                }

                val anilistDeferred = async(ioDispatcher) {
                    if (query.isNotBlank()) {
                        try {
                            val result = withTimeoutOrNull(ANILIST_SEARCH_TIMEOUT_MS) {
                                anilistMetadataService.searchAnime(query = query, page = 1, perPage = 20)
                            }
                            if (result == null) {
                                logcat(LogPriority.WARN) {
                                    "AniList search timed out after ${ANILIST_SEARCH_TIMEOUT_MS}ms"
                                }
                                FetchOutcome(emptyList(), failed = true, timedOut = true)
                            } else {
                                FetchOutcome(result, failed = false)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: LinkageError) {
                            logcat(LogPriority.WARN, e) { "AniList linkage error during search" }
                            FetchOutcome(emptyList(), failed = true)
                        } catch (e: Exception) {
                            logcat(LogPriority.WARN, e) { "AniList search failed" }
                            FetchOutcome(emptyList(), failed = true)
                        }
                    } else {
                        FetchOutcome(emptyList(), failed = false)
                    }
                }

                Pair(sourceDeferred.await(), anilistDeferred.await())
            }

            val sourceResults = sourceOutcome.data
            val anilistResults = anilistOutcome.data
            val groupedResults =
                withContext(defaultDispatcher) { projectSearchResults(query, sourceResults, anilistResults) }
            if (generation != searchGeneration) return
            kotlinx.coroutines.currentCoroutineContext().ensureActive()

            val isCurrent = generation == searchGeneration &&
                state.value.query.trim() == query &&
                state.value.filters == currentFilters
            if (!isCurrent) return

            val bothFailed = query.isNotBlank() && sourceOutcome.failed && anilistOutcome.failed
            if (bothFailed && groupedResults.isEmpty()) {
                lastExecutedQuery = null
                lastExecutedFilters = null
                val message = if (sourceOutcome.timedOut && anilistOutcome.timedOut) {
                    "Search timed out. Check your connection and retry."
                } else {
                    "Search unavailable right now. Check your connection or switch sources."
                }
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = emptyList(),
                        error = message,
                    )
                }
                return
            }

            mutableState.update {
                it.copy(
                    isLoading = false,
                    results = groupedResults,
                    error = null,
                )
            }
            if (groupedResults.isNotEmpty() && !sourceOutcome.failed && !anilistOutcome.failed) {
                putCached(cacheKey, groupedResults)
            } else if (sourceOutcome.failed || anilistOutcome.failed) {
                lastExecutedQuery = null
            }
            if (searchSessionId != null) {
                ytieEngine?.recordSearchSubmitted(
                    searchSessionId = searchSessionId,
                    query = query,
                    filtersSummary = summarizeFilters(currentFilters),
                    sortMode = currentFilters.sort,
                    resultCount = groupedResults.size,
                )
            }
            prefetchManager?.prefetchMediaItems(groupedResults, limit = 4)

            val expanded = anilistResults.associateBy { it.id }.toMutableMap()
            val missingIds = sourceResults.mapNotNull {
                it.getSourceAnilistId()
            }.distinct().filterNot { it in expanded }.take(MAX_ENRICHMENT_IDS)
            if (missingIds.isNotEmpty()) {
                enrichmentJob = modelScope.launch {
                    val fetchedMedia = try {
                        withTimeoutOrNull(ENRICHMENT_TOTAL_TIMEOUT_MS) {
                            val enrichmentSemaphore = Semaphore(MAX_CONCURRENT_ENRICHMENT_REQUESTS)
                            coroutineScope {
                                missingIds.map { id ->
                                    async(ioDispatcher) {
                                        try {
                                            enrichmentSemaphore.withPermit {
                                                coroutineContext.ensureActive()
                                                if (generation != searchGeneration) {
                                                    throw CancellationException("Search generation changed")
                                                }
                                                anilistMetadataService.getAnimeById(id)
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: LinkageError) {
                                            logcat(LogPriority.WARN, e) { "Linkage error enriching AniList ID $id" }
                                            null
                                        } catch (e: Exception) {
                                            logcat(LogPriority.WARN, e) {
                                                "Recoverable failure enriching AniList ID $id"
                                            }
                                            null
                                        }
                                    }
                                }.awaitAll().filterNotNull()
                            }
                        }.orEmpty()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: LinkageError) {
                        logcat(LogPriority.WARN, e) { "Linkage error during background enrichment" }
                        emptyList()
                    } catch (e: Exception) {
                        logcat(LogPriority.WARN, e) { "Background enrichment failed" }
                        emptyList()
                    }

                    if (fetchedMedia.isEmpty()) return@launch
                    for (media in fetchedMedia) {
                        expanded[media.id] = media
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (generation != searchGeneration) return@launch
                    val upgradedResults = withContext(defaultDispatcher) {
                        projectSearchResults(query, sourceResults, expanded.values.toList())
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    if (generation == searchGeneration &&
                        state.value.query.trim() == query &&
                        state.value.filters == currentFilters
                    ) {
                        mutableState.update { it.copy(results = upgradedResults) }
                        if (upgradedResults.isNotEmpty() && !sourceOutcome.failed && !anilistOutcome.failed) {
                            putCached(cacheKey, upgradedResults)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            logcat(LogPriority.ERROR, e) { "Linkage error searching anime" }
            if (generation == searchGeneration &&
                state.value.query.trim() == query &&
                state.value.filters == currentFilters
            ) {
                lastExecutedQuery = null
                lastExecutedFilters = null
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        error = "Search unavailable right now. Check your connection or switch sources.",
                    )
                }
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed searching anime" }
            if (generation == searchGeneration &&
                state.value.query.trim() == query &&
                state.value.filters == currentFilters
            ) {
                lastExecutedQuery = null
                lastExecutedFilters = null
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        error = "Search failed: ${e.message}",
                    )
                }
            }
        }
    }

    private fun projectSearchResults(
        query: String,
        sourceResults: List<SAnime>,
        anilistResults: List<AnilistMedia>,
    ): List<HomeMediaItem> {
        val titleCandidates = anilistResults.flatMap { m ->
            m.allTitles().map { searchRanker.normalizeCompact(it) to m }
        }
        val anilistByNormTitle = titleCandidates.filter { it.first.isNotEmpty() }.groupBy { it.first }
            .mapNotNull { (key, values) ->
                values.map { it.second }.distinctBy { it.id }.singleOrNull()?.let { key to it }
            }.toMap()

        val combined = mutableListOf<HomeMediaItem>()
        val seenCanonicalTitles = mutableSetOf<String>()
        val seenAnilistIds = mutableSetOf<Int>()
        val seenIds = mutableSetOf<String>()

        val onlineSource = sourceManager.getOnlineSources().firstOrNull()

        sourceResults.forEach { sAnime ->
            val norm = searchRanker.normalizeCompact(sAnime.title)
            val id = "source_${sAnime.url.trim()}"
            if (seenIds.add(id)) {
                seenCanonicalTitles.add(norm)

                val matchedAnilist =
                    sAnime.getSourceAnilistId()?.let { aid -> anilistResults.singleOrNull { it.id == aid } }
                        ?: anilistByNormTitle[norm]
                if (matchedAnilist != null) {
                    seenAnilistIds.add(matchedAnilist.id)
                    matchedAnilist.allTitles().forEach { t ->
                        val altNorm = searchRanker.normalizeCompact(t)
                        if (altNorm.isNotEmpty()) seenCanonicalTitles.add(altNorm)
                    }
                }

                val altTitles = (matchedAnilist?.allTitles().orEmpty() + listOf(sAnime.title)).distinct()
                val relIds = extractRelatedIds(sAnime.memo)

                combined.add(
                    HomeMediaItem(
                        id = id,
                        sourceId = onlineSource?.id,
                        title = sAnime.title,
                        coverUrl = matchedAnilist?.coverImageUrl ?: sAnime.thumbnail_url,
                        bannerUrl = matchedAnilist?.bannerImageUrl,
                        description = sAnime.description ?: matchedAnilist?.description,
                        score =
                        extractScoreFromDescription(sAnime.description)
                            ?: matchedAnilist?.averageScore?.let { "$it%" },
                        format = extractTypeFromDescription(sAnime.description) ?: matchedAnilist?.format ?: "Anime",
                        year = extractYearFromDescription(sAnime.description) ?: matchedAnilist?.seasonYear?.toString(),
                        status = when (sAnime.status) {
                            SAnime.COMPLETED -> "Completed"
                            SAnime.ONGOING -> "Ongoing"
                            else -> null
                        },
                        alternateTitles = altTitles,
                        relatedIds = relIds,
                        anilistId = matchedAnilist?.id,
                        genres = sAnime.genre?.split(",")?.map {
                            it.trim()
                        }?.filter { it.isNotEmpty() }.orEmpty().ifEmpty { matchedAnilist?.genres.orEmpty() },
                        studio = sAnime.author?.takeIf { it.isNotBlank() },
                    ),
                )
            }
        }

        anilistResults.forEach { media ->
            val id = media.id.toString()
            val norm = searchRanker.normalizeCompact(media.preferredTitle)
            val alreadySeen = seenAnilistIds.contains(media.id) ||
                (norm.isNotEmpty() && seenCanonicalTitles.contains(norm))

            if (!alreadySeen && seenIds.add(id)) {
                if (norm.isNotEmpty()) seenCanonicalTitles.add(norm)
                seenAnilistIds.add(media.id)
                combined.add(media.toHomeMediaItem())
            }
        }

        return searchRanker.rankAndFilter(query, combined)
    }

    private fun loadSuggestions() {
        val generation = ++searchGeneration
        lastExecutedQuery = null
        lastExecutedFilters = null
        searchJob?.cancel()
        enrichmentJob?.cancel()
        searchJob = modelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            try {
                // Fetch popular and latest in parallel under a bounded timeout
                val onlineSuggestions = withContext(ioDispatcher) {
                    try {
                        withTimeoutOrNull(SUGGESTIONS_TIMEOUT_MS) {
                            val onlineSource = sourceManager.getOnlineSources().firstOrNull()
                                ?: return@withTimeoutOrNull emptyList()
                            coroutineScope {
                                val popularDeferred = async {
                                    try {
                                        onlineSource.getPopularAnime(1).animes
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: LinkageError) {
                                        logcat(LogPriority.WARN, e) { "Linkage error loading popular suggestions" }
                                        emptyList()
                                    } catch (e: Exception) {
                                        logcat(LogPriority.WARN, e) { "Failed loading popular suggestions" }
                                        emptyList()
                                    }
                                }
                                val latestDeferred = async {
                                    try {
                                        onlineSource.getLatestUpdates(1).animes
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: LinkageError) {
                                        logcat(LogPriority.WARN, e) { "Linkage error loading latest suggestions" }
                                        emptyList()
                                    } catch (e: Exception) {
                                        logcat(LogPriority.WARN, e) { "Failed loading latest suggestions" }
                                        emptyList()
                                    }
                                }
                                (popularDeferred.await() + latestDeferred.await())
                                    .distinctBy { it.url }
                                    .map { sAnime ->
                                        HomeMediaItem(
                                            id = "source_${onlineSource.id}_${sAnime.url.trim()}",
                                            sourceId = onlineSource.id,
                                            title = sAnime.title,
                                            coverUrl = sAnime.thumbnail_url,
                                            bannerUrl = null,
                                            description = sAnime.description,
                                            score = extractScoreFromDescription(sAnime.description),
                                            format = extractTypeFromDescription(sAnime.description) ?: "Anime",
                                            year = extractYearFromDescription(sAnime.description),
                                            status = when (sAnime.status) {
                                                SAnime.COMPLETED -> "Completed"
                                                SAnime.ONGOING -> "Ongoing"
                                                else -> null
                                            },
                                        )
                                    }
                            }
                        }.orEmpty()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: LinkageError) {
                        logcat(LogPriority.WARN, e) { "Linkage error loading source suggestions" }
                        emptyList()
                    } catch (e: Exception) {
                        logcat(LogPriority.WARN, e) { "Failed loading source suggestions" }
                        emptyList()
                    }
                }

                val finalSuggestions = if (onlineSuggestions.isNotEmpty()) {
                    onlineSuggestions
                } else {
                    withContext(ioDispatcher) {
                        try {
                            withTimeoutOrNull(ANILIST_SEARCH_TIMEOUT_MS) {
                                anilistMetadataService.getCuratedAnime(
                                    sort = listOf("TRENDING_DESC"),
                                    page = 1,
                                    perPage = 20,
                                ).map { it.toHomeMediaItem() }
                            }.orEmpty()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: LinkageError) {
                            logcat(LogPriority.WARN, e) { "Linkage error loading AniList trending suggestions" }
                            emptyList()
                        } catch (e: Exception) {
                            logcat(LogPriority.WARN, e) { "Failed loading AniList trending suggestions" }
                            emptyList()
                        }
                    }
                }

                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (generation != searchGeneration) return@launch
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = finalSuggestions,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.update { it.copy(isLoading = false) }
            }
        }
    }

    private var navigationJob: Job? = null

    fun resolveAndOpenAnime(item: HomeMediaItem, navigator: Navigator) {
        val targetItem = item
        val rank = state.value.results.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: 0
        if (searchSessionId != null) {
            ytieEngine?.recordSearchResultSelected(
                searchSessionId = searchSessionId,
                item = targetItem,
                rank = rank,
            )
        }
        navigationJob?.cancel()
        val confirmedAnilistId = targetItem.anilistId ?: targetItem.id.removePrefix("anilist_").toIntOrNull()

        if (item.localAnimeId != null) {
            navigationJob = modelScope.launch {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(AnimeScreen(item.localAnimeId))
            }
            return
        }

        navigationJob = modelScope.launch {
            try {
                val directUrl = when {
                    targetItem.id.startsWith("animekai_") -> targetItem.id.removePrefix("animekai_")
                    targetItem.id.startsWith("anidb_") -> targetItem.id.removePrefix("anidb_")
                    targetItem.id.startsWith("source_") -> {
                        val after = targetItem.id.removePrefix("source_")
                        val parts = after.split("_", limit = 2)
                        if (parts.size == 2 && parts[0].toLongOrNull() != null) parts[1] else after
                    }
                    else -> targetItem.id
                }
                val onlineSource = sourceManager.getOnlineSources().firstOrNull()
                val targetSourceId = targetItem.sourceId ?: onlineSource?.id ?: LocalAnimeSource.ID

                val sAnime = SAnime.create().apply {
                    url = directUrl.trim()
                    title = targetItem.title
                    thumbnail_url = targetItem.coverUrl
                    description = targetItem.description
                }
                if (confirmedAnilistId != null) {
                    sAnime.withAnilistId(confirmedAnilistId)
                }
                val localAnime = withContext(ioDispatcher) {
                    val created = networkToLocalAnime.await(sAnime.toDomainAnime(targetSourceId))
                    val currentId = created.getAnilistId()
                    val updated = if (confirmedAnilistId != null && currentId != confirmedAnilistId) {
                        created.withAnilistId(confirmedAnilistId)
                    } else {
                        created
                    }
                    if (updated.memo != created.memo) {
                        try {
                            updateAnime?.await(AnimeUpdate(id = created.id, memo = updated.memo))
                        } catch (e: Exception) {
                            logcat(LogPriority.ERROR, e) {
                                "Failed to persist confirmed identity for anime ${created.id}"
                            }
                        }
                    }
                    updated
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(AnimeScreen(localAnime.id, fromSource = targetItem.sourceId != null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to resolve anime for search item: ${targetItem.title}" }
            }
        }
    }

    private fun normalizeTitle(title: String): String {
        return title.lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    override fun onDispose() {
        searchSessionId?.let { ytieEngine?.endSearchSession(it) }
        searchJob?.cancel()
        enrichmentJob?.cancel()
        prefetchManager?.cancelAll()
        super.onDispose()
    }

    companion object {
        const val MAX_CONCURRENT_ENRICHMENT_REQUESTS = 4
        const val MAX_ENRICHMENT_IDS = 8
        const val DEBOUNCE_MS = 220L
        const val SOURCE_SEARCH_TIMEOUT_MS = 6_000L
        const val ANILIST_SEARCH_TIMEOUT_MS = 8_000L
        const val SUGGESTIONS_TIMEOUT_MS = 4_500L
        const val ENRICHMENT_TOTAL_TIMEOUT_MS = 5_000L
        const val CACHE_MAX_ENTRIES = 20
        const val CACHE_TTL_MS = 3 * 60 * 1000L
    }
}

private fun extractScoreFromDescription(description: String?): String? {
    if (description == null) return null
    val match = Regex("""[★☆]+\s*([0-9.]+)""").find(description)
    return match?.groupValues?.get(1)
}

private fun extractYearFromDescription(description: String?): String? {
    if (description == null) return null
    val match = Regex("""\*\*Season:\*\*\s*([A-Za-z0-9\s]+)""").find(description)
    return match?.groupValues?.get(1)?.trim()
}

private fun extractTypeFromDescription(description: String?): String? {
    if (description == null) return null
    val match = Regex("""\*\*Type:\*\*\s*([A-Za-z0-9]+)""").find(description)
    return match?.groupValues?.get(1)?.trim()
}

private fun AnilistMedia.toHomeMediaItem(): HomeMediaItem {
    return HomeMediaItem(
        id = id.toString(),
        title = preferredTitle,
        coverUrl = coverImageUrl,
        bannerUrl = bannerImageUrl,
        description = description,
        score = averageScore?.let { "$it%" },
        format = format,
        year = seasonYear?.toString(),
        status = when (status) {
            SAnime.COMPLETED -> "Completed"
            SAnime.ONGOING -> "Ongoing"
            SAnime.UPCOMING -> "Upcoming"
            else -> null
        },
        alternateTitles = allTitles(),
        anilistId = id,
    )
}

private fun extractRelatedIds(memo: JsonObject?): List<String> {
    if (memo == null) return emptyList()
    return memo["anidb.related_ids"]?.jsonArray?.mapNotNull {
        (it as? kotlinx.serialization.json.JsonPrimitive)?.content
    }.orEmpty()
}
