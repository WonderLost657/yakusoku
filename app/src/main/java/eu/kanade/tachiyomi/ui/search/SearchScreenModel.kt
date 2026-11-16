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
import eu.kanade.tachiyomi.animesource.builtin.animekai.AnimeKaiSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId as getSourceAnilistId
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphTraverser
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import eu.kanade.tachiyomi.data.prefetch.PrefetchManager
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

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
    private val seriesGrouper: AnimeSeriesGrouper = AnimeSeriesGrouper(),
    private val updateAnime: UpdateAnime? = runCatching { Injekt.get<UpdateAnime>() }.getOrNull(),
    private val prefetchManager: PrefetchManager? = runCatching { Injekt.get<PrefetchManager>() }.getOrNull(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = if (ioDispatcher == Dispatchers.IO) Dispatchers.Default else ioDispatcher,
    scope: CoroutineScope? = null,
) : StateScreenModel<SearchState>(SearchState(query = initialQuery)) {

    private val modelScope = scope ?: screenModelScope
    private var searchJob: Job? = null
    private var searchGeneration = 0L
    private var lastExecutedQuery: String? = null
    private var lastExecutedFilters: SearchFilterState? = null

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
        prefetchManager?.cancelAll()

        if (newQuery.isBlank() && state.value.filters.isEmpty) {
            loadSuggestions()
            return
        }

        searchJob = modelScope.launch {
            delay(350) // Debounce rapid keystrokes
            performSearch(newQuery.trim())
        }
    }

    fun search() {
        ++searchGeneration
        val query = state.value.query.trim()
        if (query.isBlank() && state.value.filters.isEmpty) {
            loadSuggestions()
            return
        }

        searchJob?.cancel()
        searchJob = modelScope.launch {
            performSearch(query)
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
        search()
    }

    fun resetFilters() {
        mutableState.update { it.copy(filters = SearchFilterState(), isFilterSheetOpen = false) }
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

    fun toggleGenre(genre: String) {
        val updated = state.value.filters.withToggled(FilterCategory.GENRE, genre)
        applyFilters(updated)
    }

    private suspend fun performSearch(query: String, force: Boolean = false) {
        val currentFilters = state.value.filters
        val generation = searchGeneration
        if (!force && query == lastExecutedQuery && currentFilters == lastExecutedFilters && state.value.results.isNotEmpty()) {
            return
        }
        lastExecutedQuery = query
        lastExecutedFilters = currentFilters
        mutableState.update { it.copy(isLoading = true, error = null) }

        try {
            val filterList = currentFilters.toAnimeFilterList()
            val (animeKaiResults, anilistResults) = coroutineScope {
                val animeKaiDeferred = async(ioDispatcher) {
                    runCatching {
                        val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
                        animeKai.getSearchAnime(1, query, filterList).animes
                    }.getOrDefault(emptyList())
                }

                val anilistDeferred = async(ioDispatcher) {
                    if (query.isNotBlank()) {
                        runCatching {
                            anilistMetadataService.searchAnime(query = query, page = 1, perPage = 20)
                        }.getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                }

                Pair(animeKaiDeferred.await(), anilistDeferred.await())
            }

            var groupedResults = withContext(defaultDispatcher) { projectSearchResults(query, animeKaiResults, anilistResults) }
            if (generation != searchGeneration) return
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            mutableState.update { it.copy(results = groupedResults) }

            val expanded = anilistResults.associateBy { it.id }.toMutableMap()
            val missingIds = animeKaiResults.mapNotNull { it.getSourceAnilistId() }.distinct().filterNot { it in expanded }
            if (missingIds.isNotEmpty()) {
                val enrichmentSemaphore = Semaphore(MAX_CONCURRENT_ENRICHMENT_REQUESTS)
                val inFlightIds = mutableSetOf<Int>()

                val fetchedMedia = coroutineScope {
                    missingIds.mapNotNull { id ->
                        if (!inFlightIds.add(id)) return@mapNotNull null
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
                            } catch (e: Exception) {
                                logcat(LogPriority.WARN, e) { "Recoverable failure enriching AniList ID $id" }
                                null
                            }
                        }
                    }.awaitAll().filterNotNull()
                }
                for (media in fetchedMedia) {
                    expanded[media.id] = media
                }
            }
            var incompleteGraph = false
            val visited = mutableSetOf<Int>()
            for (seed in expanded.values.toList()) {
                val missing = seed.relations.any { it.relationType in setOf("PREQUEL", "SEQUEL") && it.id !in expanded }
                if (!missing || seed.id in visited) continue
                val graph = withContext(ioDispatcher) {
                    FranchiseGraphTraverser(anilistMetadataService).traverse(seed.id, seedMedia = seed,
                        knownMedia = expanded.toMap(), onMedia = { expanded[it.id] = it })
                }
                if (graph.integrity != tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity.VALID) incompleteGraph = true
                visited.addAll(graph.canonSeasons.map { it.anilistId })
            }
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (generation != searchGeneration) return
            if (expanded.size != anilistResults.size) {
                groupedResults = withContext(defaultDispatcher) { projectSearchResults(query, animeKaiResults, expanded.values.toList()) }
            }
            if (expanded.isEmpty() || incompleteGraph) lastExecutedQuery = null

            // Guard against stale results overwriting a newer query
            if (generation == searchGeneration && state.value.query.trim() == query && state.value.filters == currentFilters) {
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = groupedResults,
                        error = null,
                    )
                }
                prefetchManager?.prefetchMediaItems(groupedResults, limit = 4)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "Failed searching anime" }
            if (generation == searchGeneration && state.value.query.trim() == query && state.value.filters == currentFilters) {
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
        animeKaiResults: List<SAnime>,
        anilistResults: List<AnilistMedia>,
    ): List<HomeMediaItem> {
        // Index AniList results by normalized titles and season keys
        val titleCandidates = anilistResults.flatMap { m -> m.allTitles().map { searchRanker.normalizeCompact(it) to m } }
        val anilistByNormTitle = titleCandidates.filter { it.first.isNotEmpty() }.groupBy { it.first }
            .mapNotNull { (key, values) -> values.map { it.second }.distinctBy { it.id }.singleOrNull()?.let { key to it } }.toMap()
        val anilistBySeasonKey = anilistResults.flatMap { m -> m.allTitles().mapNotNull { t ->
            seriesGrouper.getSeasonIdentityKey(t)?.let { it to m }
        } }.groupBy { it.first }.mapNotNull { (key, values) ->
            values.map { it.second }.distinctBy { it.id }.singleOrNull()?.let { key to it }
        }.toMap()

        // Merge and deduplicate by canonical identity, prioritizing AnimeKai primary items
        val combined = mutableListOf<HomeMediaItem>()
        val seenCanonicalTitles = mutableSetOf<String>()
        val seenSeasonKeys = mutableSetOf<String>()
        val seenAnilistIds = mutableSetOf<Int>()
        val seenIds = mutableSetOf<String>()

        animeKaiResults.forEach { sAnime ->
            val norm = searchRanker.normalizeCompact(sAnime.title)
            val seasonKey = seriesGrouper.getSeasonIdentityKey(sAnime.title)
            val id = "animekai_${sAnime.url.trim()}"
            if (seenIds.add(id)) {
                seenCanonicalTitles.add(norm)
                if (seasonKey != null) seenSeasonKeys.add(seasonKey)

                val matchedAnilist = sAnime.getSourceAnilistId()?.let { id -> anilistResults.singleOrNull { it.id == id } }
                    ?: anilistByNormTitle[norm] ?: (seasonKey?.let { anilistBySeasonKey[it] })
                if (matchedAnilist != null) {
                    seenAnilistIds.add(matchedAnilist.id)
                    matchedAnilist.allTitles().forEach { t ->
                        val altNorm = searchRanker.normalizeCompact(t)
                        if (altNorm.isNotEmpty()) seenCanonicalTitles.add(altNorm)
                        seriesGrouper.getSeasonIdentityKey(t)?.let { seenSeasonKeys.add(it) }
                    }
                }

                val altTitles = (matchedAnilist?.allTitles().orEmpty() + listOf(sAnime.title)).distinct()
                val relIds = extractRelatedIds(sAnime.memo)

                combined.add(
                    HomeMediaItem(
                        id = id,
                        title = sAnime.title,
                        coverUrl = matchedAnilist?.coverImageUrl ?: sAnime.thumbnail_url,
                        bannerUrl = matchedAnilist?.bannerImageUrl,
                        description = sAnime.description ?: matchedAnilist?.description,
                        score = extractScoreFromDescription(sAnime.description) ?: matchedAnilist?.averageScore?.let { "$it%" },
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
                        genres = sAnime.genre?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty().ifEmpty { matchedAnilist?.genres.orEmpty() },
                        studio = sAnime.author?.takeIf { it.isNotBlank() },
                    ),
                )
            }
        }

        anilistResults.forEach { media ->
            val id = media.id.toString()
            val mediaSeasonKey = media.allTitles().firstNotNullOfOrNull { seriesGrouper.getSeasonIdentityKey(it) }

            val alreadySeen = seenAnilistIds.contains(media.id)

            if (!alreadySeen && seenIds.add(id)) {
                val norm = searchRanker.normalizeCompact(media.preferredTitle)
                seenCanonicalTitles.add(norm)
                if (mediaSeasonKey != null) seenSeasonKeys.add(mediaSeasonKey)
                combined.add(media.toHomeMediaItem())
            }
        }

        val rankedAndFiltered = searchRanker.rankAndFilter(query, combined)

        val anilistMediaMap = mutableMapOf<String, AnilistMedia>()
        anilistResults.forEach { media ->
            anilistMediaMap[media.id.toString()] = media
        }
        anilistByNormTitle.forEach { (key, value) -> anilistMediaMap[key] = value }
        anilistBySeasonKey.forEach { (key, value) -> anilistMediaMap[key] = value }
        combined.forEach { item ->
            val matched = item.anilistId?.let { id -> anilistResults.singleOrNull { it.id == id } }
                ?: anilistByNormTitle[searchRanker.normalizeCompact(item.title)]
                ?: seriesGrouper.getSeasonIdentityKey(item.title)?.let { anilistBySeasonKey[it] }
            if (matched != null) {
                anilistMediaMap[item.id] = matched
            }
        }

        return seriesGrouper.groupSeries(query, rankedAndFiltered, anilistMediaMap)
    }


    private fun loadSuggestions() {
        val generation = ++searchGeneration
        lastExecutedQuery = null
        lastExecutedFilters = null
        searchJob?.cancel()
        searchJob = modelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            try {
                // Load suggestions primarily from AnimeKai trending / popular
                val animeKaiSuggestions = withContext(ioDispatcher) {
                    runCatching {
                        val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
                        val feed = animeKai.getHomeFeed(10)
                        (feed.trending + feed.popular).distinctBy { it.url }.map { sAnime ->
                            HomeMediaItem(
                                id = "animekai_${sAnime.url.trim()}",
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
                    }.getOrDefault(emptyList())
                }

                val finalSuggestions = if (animeKaiSuggestions.isNotEmpty()) {
                    animeKaiSuggestions
                } else {
                    withContext(ioDispatcher) {
                        runCatching {
                            anilistMetadataService.getCuratedAnime(
                                sort = listOf("TRENDING_DESC"),
                                page = 1,
                                perPage = 20,
                            ).map { it.toHomeMediaItem() }
                        }.getOrDefault(emptyList())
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
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mutableState.update { it.copy(isLoading = false) }
            }
        }
    }

    private var navigationJob: Job? = null

    fun resolveAndOpenAnime(item: HomeMediaItem, navigator: Navigator) {
        val defaultInst = item.seriesGroup?.defaultInstallment
        val targetItem = if (defaultInst != null) {
            HomeMediaItem(
                id = defaultInst.id,
                title = defaultInst.title,
                coverUrl = defaultInst.coverUrl ?: item.coverUrl,
                bannerUrl = item.bannerUrl,
                description = defaultInst.description ?: item.description,
                score = defaultInst.score ?: item.score,
                format = defaultInst.format ?: item.format,
                year = defaultInst.year ?: item.year,
                status = item.status,
                localAnimeId = null,
                seriesGroup = item.seriesGroup,
                anilistId = defaultInst.canonicalAnilistId,
                alternateTitles = defaultInst.alternateTitles,
            )
        } else {
            item
        }
        navigationJob?.cancel()
        val confirmedAnilistId = targetItem.anilistId ?: targetItem.id.removePrefix("anilist_").toIntOrNull()
        val effectiveSeriesGroup = item.seriesGroup

        if (item.localAnimeId != null && defaultInst == null) {
            navigationJob = modelScope.launch {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(AnimeScreen(item.localAnimeId, seriesGroup = effectiveSeriesGroup))
            }
            return
        }

        navigationJob = modelScope.launch {
            try {
                // If item has a direct AnimeKai/source URL, resolve directly without search
                if (targetItem.id.startsWith("animekai_") || targetItem.id.startsWith("anidb_")) {
                    val sAnime = SAnime.create().apply {
                        url = targetItem.id.removePrefix("animekai_").removePrefix("anidb_").trim()
                        title = targetItem.title
                        thumbnail_url = targetItem.coverUrl
                        description = targetItem.description
                    }
                    if (confirmedAnilistId != null) {
                        sAnime.withAnilistId(confirmedAnilistId)
                    }
                    val localAnime = withContext(ioDispatcher) {
                        val created = networkToLocalAnime.await(sAnime.toDomainAnime(AnimeKaiSource.ID))
                        val currentId = created.getAnilistId()
                        val base = if (confirmedAnilistId != null && currentId != confirmedAnilistId) {
                            require(currentId == null) { "Provider entry has a conflicting confirmed AniList identity" }
                            created.withAnilistId(confirmedAnilistId)
                        } else {
                            created
                        }
                        val graphToPersist = effectiveSeriesGroup?.franchiseGraph
                        val updated = if (graphToPersist != null && base.getFranchiseGraph() == null) {
                            base.withFranchiseGraph(graphToPersist)
                        } else {
                            base
                        }
                        if (updated.memo != created.memo) {
                            try {
                                val success = updateAnime?.await(AnimeUpdate(id = created.id, memo = updated.memo)) ?: false
                                if (!success) {
                                    logcat(LogPriority.WARN) { "Confirmed identity and graph could not be durably saved to database for anime ${created.id}" }
                                }
                            } catch (e: Exception) {
                                logcat(LogPriority.ERROR, e) { "Failed to persist confirmed identity and graph for anime ${created.id}" }
                            }
                        }
                        updated
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true, seriesGroup = effectiveSeriesGroup))
                    return@launch
                }

                // Fallback: search built-in AnimeKai by title with strict verification against unrelated matches
                val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
                val searchResult = withContext(ioDispatcher) {
                    animeKai.getSearchAnime(1, targetItem.title, animeKai.getFilterList())
                }

                val matchedAnime = tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity.matchProvider(
                    searchResult.animes, confirmedAnilistId, listOf(targetItem.title) + targetItem.alternateTitles,
                )

                if (matchedAnime != null) {
                    val localAnime = withContext(ioDispatcher) {
                        val created = networkToLocalAnime.await(matchedAnime.toDomainAnime(AnimeKaiSource.ID).let {
                            if (confirmedAnilistId != null) it.withAnilistId(confirmedAnilistId) else it
                        })
                        val currentId = created.getAnilistId()
                        val base = if (confirmedAnilistId != null && currentId != confirmedAnilistId) {
                            require(currentId == null) { "Provider entry has a conflicting confirmed AniList identity" }
                            created.withAnilistId(confirmedAnilistId)
                        } else {
                            created
                        }
                        val graphToPersist = effectiveSeriesGroup?.franchiseGraph
                        val updated = if (graphToPersist != null && base.getFranchiseGraph() == null) {
                            base.withFranchiseGraph(graphToPersist)
                        } else {
                            base
                        }
                        if (updated.memo != created.memo) {
                            try {
                                val success = updateAnime?.await(AnimeUpdate(id = created.id, memo = updated.memo)) ?: false
                                if (!success) {
                                    logcat(LogPriority.WARN) { "Confirmed identity and graph could not be durably saved to database for anime ${created.id}" }
                                }
                            } catch (e: Exception) {
                                logcat(LogPriority.ERROR, e) { "Failed to persist confirmed identity and graph for anime ${created.id}" }
                            }
                        }
                        updated
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true, seriesGroup = effectiveSeriesGroup))
                } else {
                    mutableState.update {
                        it.copy(error = "No streaming source available on AnimeKai for \"${targetItem.title}\"")
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to resolve anime from search" }
                mutableState.update {
                    it.copy(error = "Failed to resolve anime: ${e.message}")
                }
            }
        }
    }
    private fun normalizeTitle(title: String): String {
        return title.lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    override fun onDispose() {
        searchJob?.cancel()
        prefetchManager?.cancelAll()
        super.onDispose()
    }

    companion object {
        const val MAX_CONCURRENT_ENRICHMENT_REQUESTS = 4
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
