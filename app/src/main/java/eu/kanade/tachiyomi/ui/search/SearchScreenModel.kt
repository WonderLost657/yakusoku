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
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
)

class SearchScreenModel(
    initialQuery: String = "",
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val searchRanker: AnimeSearchRanker = AnimeSearchRanker(),
    private val seriesGrouper: AnimeSeriesGrouper = AnimeSeriesGrouper(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = if (ioDispatcher == Dispatchers.IO) Dispatchers.Default else ioDispatcher,
    scope: CoroutineScope? = null,
) : StateScreenModel<SearchState>(SearchState(query = initialQuery)) {

    private val modelScope = scope ?: screenModelScope
    private var searchJob: Job? = null

    init {
        if (initialQuery.isNotBlank()) {
            search()
        } else {
            loadSuggestions()
        }
    }

    fun updateQuery(newQuery: String) {
        mutableState.update { it.copy(query = newQuery) }
        searchJob?.cancel()

        if (newQuery.isBlank()) {
            loadSuggestions()
            return
        }

        searchJob = modelScope.launch {
            delay(350) // Debounce rapid keystrokes
            performSearch(newQuery.trim())
        }
    }

    fun search() {
        val query = state.value.query.trim()
        if (query.isBlank()) {
            loadSuggestions()
            return
        }

        searchJob?.cancel()
        searchJob = modelScope.launch {
            performSearch(query)
        }
    }

    private suspend fun performSearch(query: String) {
        mutableState.update { it.copy(isLoading = true, error = null) }

        try {
            // 1. Search built-in AniDB catalog first as primary concurrently with AniList metadata.
            // Use coroutineScope so both deferred jobs are children of the current (cancellable)
            // coroutine rather than modelScope, ensuring searchJob cancellation propagates.
            val (aniDbResults, anilistResults) = coroutineScope {
                val aniDbDeferred = async(ioDispatcher) {
                    runCatching {
                        val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                        aniDb.getSearchAnime(1, query, aniDb.getFilterList()).animes
                    }.getOrDefault(emptyList())
                }

                val anilistDeferred = async(ioDispatcher) {
                    runCatching {
                        anilistMetadataService.searchAnime(query = query, page = 1, perPage = 20)
                    }.getOrDefault(emptyList())
                }

                Pair(aniDbDeferred.await(), anilistDeferred.await())
            }

            val groupedResults = withContext(defaultDispatcher) {
                // Index AniList results by normalized titles to enrich AniDB primary items with alternate titles
                val anilistByNormTitle = mutableMapOf<String, AnilistMedia>()
                anilistResults.forEach { media ->
                    media.allTitles().forEach { t ->
                        val norm = searchRanker.normalizeCompact(t)
                        if (norm.isNotEmpty() && !anilistByNormTitle.containsKey(norm)) {
                            anilistByNormTitle[norm] = media
                        }
                    }
                }

                // Merge and deduplicate by canonical identity, prioritizing AniDB primary items
                val combined = mutableListOf<HomeMediaItem>()
                val seenCanonicalTitles = mutableSetOf<String>()
                val seenIds = mutableSetOf<String>()

                aniDbResults.forEach { sAnime ->
                    val norm = searchRanker.normalizeCompact(sAnime.title)
                    val id = "anidb_${sAnime.url.trim()}"
                    if (seenIds.add(id)) {
                        seenCanonicalTitles.add(norm)
                        val matchedAnilist = anilistByNormTitle[norm]
                        val altTitles = (matchedAnilist?.allTitles().orEmpty() + listOf(sAnime.title)).distinct()

                        combined.add(
                            HomeMediaItem(
                                id = id,
                                title = sAnime.title,
                                coverUrl = sAnime.thumbnail_url ?: matchedAnilist?.coverImageUrl,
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
                            ),
                        )
                    }
                }

                anilistResults.forEach { media ->
                    val norm = searchRanker.normalizeCompact(media.preferredTitle)
                    val id = media.id.toString()
                    // Only add AniList items if they are not already represented by an AniDB record
                    if (!seenCanonicalTitles.contains(norm) && seenIds.add(id)) {
                        seenCanonicalTitles.add(norm)
                        combined.add(media.toHomeMediaItem())
                    }
                }

                val rankedAndFiltered = searchRanker.rankAndFilter(query, combined)

                val anilistMediaMap = mutableMapOf<String, AnilistMedia>()
                anilistResults.forEach { media ->
                    anilistMediaMap[media.id.toString()] = media
                    media.allTitles().forEach { t ->
                        val norm = searchRanker.normalizeCompact(t)
                        if (norm.isNotEmpty()) {
                            anilistMediaMap[norm] = media
                        }
                    }
                }
                combined.forEach { item ->
                    val matched = anilistByNormTitle[searchRanker.normalizeCompact(item.title)]
                    if (matched != null) {
                        anilistMediaMap[item.id] = matched
                    }
                }

                seriesGrouper.groupSeries(query, rankedAndFiltered, anilistMediaMap)
            }

            // Guard against stale results overwriting a newer query
            if (state.value.query.trim() == query) {
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = groupedResults,
                        error = null,
                    )
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "Failed searching anime" }
            if (state.value.query.trim() == query) {
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        error = "Search failed: ${e.message}",
                    )
                }
            }
        }
    }

    private fun loadSuggestions() {
        searchJob?.cancel()
        searchJob = modelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }
            try {
                // Load suggestions primarily from AniDB trending / popular
                val aniDbSuggestions = withContext(ioDispatcher) {
                    runCatching {
                        val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                        val feed = aniDb.getHomeFeed(10)
                        (feed.trending + feed.popular).distinctBy { it.url }.map { sAnime ->
                            HomeMediaItem(
                                id = "anidb_${sAnime.url.trim()}",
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

                val finalSuggestions = if (aniDbSuggestions.isNotEmpty()) {
                    aniDbSuggestions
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

    fun resolveAndOpenAnime(item: HomeMediaItem, navigator: Navigator) {
        if (item.localAnimeId != null) {
            navigator.push(AnimeScreen(item.localAnimeId, seriesGroup = item.seriesGroup))
            return
        }

        modelScope.launch {
            try {
                // If item has a seriesGroup, select the default installment to open initially
                val targetItem = if (item.seriesGroup != null) {
                    val defaultInst = item.seriesGroup.defaultInstallment
                    if (defaultInst != null && defaultInst.id != item.id) {
                        item.copy(
                            id = defaultInst.id,
                            title = defaultInst.title,
                            coverUrl = defaultInst.coverUrl ?: item.coverUrl,
                            description = defaultInst.description ?: item.description,
                        )
                    } else {
                        item
                    }
                } else {
                    item
                }

                // If item has an AniDB post ID or URL, resolve directly without search
                if (targetItem.id.startsWith("anidb_")) {
                    val sAnime = SAnime.create().apply {
                        url = targetItem.id.removePrefix("anidb_").trim()
                        title = targetItem.title
                        thumbnail_url = targetItem.coverUrl
                        description = targetItem.description
                    }
                    val localAnime = withContext(ioDispatcher) {
                        networkToLocalAnime.await(sAnime.toDomainAnime(AniDbSource.ID))
                    }
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true, seriesGroup = item.seriesGroup))
                    return@launch
                }

                // Fallback: search built-in AniDB by title with strict verification against unrelated matches
                val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                val searchResult = withContext(ioDispatcher) {
                    aniDb.getSearchAnime(1, targetItem.title, aniDb.getFilterList())
                }

                val matchedAnime = if (searchResult.animes.isNotEmpty()) {
                    val candidateMedia = searchResult.animes.map { s ->
                        HomeMediaItem(
                            id = "anidb_${s.url.trim()}",
                            title = s.title,
                            coverUrl = s.thumbnail_url,
                            bannerUrl = null,
                            description = s.description,
                            score = null,
                            format = "Anime",
                            year = null,
                            status = null,
                            alternateTitles = emptyList(),
                        )
                    }
                    val ranked = searchRanker.rankAndFilter(targetItem.title, candidateMedia)
                    val best = ranked.firstOrNull()
                    if (best != null) {
                        searchResult.animes.firstOrNull { "anidb_${it.url.trim()}" == best.id }
                    } else {
                        null
                    }
                } else {
                    null
                }

                if (matchedAnime != null) {
                    val localAnime = withContext(ioDispatcher) {
                        networkToLocalAnime.await(matchedAnime.toDomainAnime(AniDbSource.ID))
                    }
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true, seriesGroup = item.seriesGroup))
                } else {
                    mutableState.update {
                        it.copy(error = "No streaming source available on AniDB for \"${targetItem.title}\"")
                    }
                }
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
        status = null,
        alternateTitles = allTitles(),
    )
}
