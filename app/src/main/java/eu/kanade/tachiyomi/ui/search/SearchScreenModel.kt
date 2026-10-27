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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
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
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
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
            search()
        }
    }

    fun search() {
        val query = state.value.query.trim()
        if (query.isBlank()) {
            loadSuggestions()
            return
        }

        modelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }

            try {
                // 1. Search built-in AniDB catalog first as primary concurrently with AniList metadata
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

                val aniDbResults = aniDbDeferred.await()
                val anilistResults = anilistDeferred.await()

                // Merge and deduplicate by normalized title, with AniDB primary results prioritized
                val combined = mutableListOf<HomeMediaItem>()
                val seenTitles = mutableSetOf<String>()

                aniDbResults.forEach { sAnime ->
                    val norm = normalizeTitle(sAnime.title)
                    if (seenTitles.add(norm)) {
                        combined.add(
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
                            ),
                        )
                    }
                }

                anilistResults.forEach { media ->
                    val norm = normalizeTitle(media.preferredTitle)
                    if (seenTitles.add(norm)) {
                        combined.add(media.toHomeMediaItem())
                    }
                }

                mutableState.update {
                    it.copy(
                        isLoading = false,
                        results = combined,
                        error = null,
                    )
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed searching anime" }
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
        modelScope.launch {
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
                mutableState.update { it.copy(isLoading = false) }
            }
        }
    }

    fun resolveAndOpenAnime(item: HomeMediaItem, navigator: Navigator) {
        if (item.localAnimeId != null) {
            navigator.push(AnimeScreen(item.localAnimeId))
            return
        }

        modelScope.launch {
            try {
                // If item has an AniDB post ID or URL, resolve directly without search
                if (item.id.startsWith("anidb_")) {
                    val sAnime = SAnime.create().apply {
                        url = item.id.removePrefix("anidb_").trim()
                        title = item.title
                        thumbnail_url = item.coverUrl
                        description = item.description
                    }
                    val localAnime = networkToLocalAnime.await(sAnime.toDomainAnime(AniDbSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                    return@launch
                }

                // Fallback: search built-in AniDB by title
                val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                val searchResult = withContext(ioDispatcher) {
                    aniDb.getSearchAnime(1, item.title, aniDb.getFilterList())
                }

                val matchedAnime = searchResult.animes.firstOrNull()
                if (matchedAnime != null) {
                    val localAnime = networkToLocalAnime.await(matchedAnime.toDomainAnime(AniDbSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                } else {
                    mutableState.update {
                        it.copy(error = "No streaming source available on AniDB for \"${item.title}\"")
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
    )
}
