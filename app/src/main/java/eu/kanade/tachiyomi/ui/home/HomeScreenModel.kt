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

package eu.kanade.tachiyomi.ui.home

import android.content.Context
import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbHomeFeed
import eu.kanade.tachiyomi.animesource.builtin.anidb.AniDbSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.search.SearchTab
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Immutable
data class HomeState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val spotlight: List<HomeMediaItem> = emptyList(),
    val heroItem: HomeMediaItem? = null,
    val continueWatching: List<ContinueWatchingItem> = emptyList(),
    val trending: List<HomeMediaItem> = emptyList(),
    val popular: List<HomeMediaItem> = emptyList(),
    val newReleases: List<HomeMediaItem> = emptyList(),
    val recommended: List<HomeMediaItem> = emptyList(),
    val isPersonalizedRecommendation: Boolean = false,
)

data class HomeMediaItem(
    val id: String,
    val title: String,
    val coverUrl: String?,
    val bannerUrl: String?,
    val description: String?,
    val score: String?,
    val format: String?,
    val year: String?,
    val status: String?,
    val localAnimeId: Long? = null,
    val genres: List<String> = emptyList(),
)

data class ContinueWatchingItem(
    val animeId: Long,
    val episodeId: Long,
    val animeTitle: String,
    val episodeNumber: Double,
    val coverData: Any?,
    val progressPercent: Float,
    val lastSecond: Long,
    val totalSeconds: Long,
)

class HomeScreenModel(
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val getAnimeHistory: GetAnimeHistory = Injekt.get(),
    private val getLibraryAnime: GetLibraryAnime = Injekt.get(),
    private val getEpisode: GetEpisode = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val recommendationEngine: LocalAnimeRecommendationEngine = LocalAnimeRecommendationEngine(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope? = null,
) : StateScreenModel<HomeState>(HomeState()) {

    private val modelScope = scope ?: screenModelScope
    private var currentHistory: List<AnimeHistoryWithRelations> = emptyList()

    init {
        loadData()
        observeContinueWatching()
    }

    fun loadData(refresh: Boolean = false) {
        modelScope.launch {
            mutableState.update {
                it.copy(
                    isLoading = if (!refresh) true else it.isLoading,
                    isRefreshing = refresh,
                    error = null,
                )
            }

            try {
                // Fetch local library concurrently for recommendation filtering
                val libraryDeferred = async(ioDispatcher) {
                    runCatching { getLibraryAnime.await() }.getOrDefault(emptyList())
                }

                // 1. Primary: Fetch structured AniDB home feed
                val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                val aniDbFeed = withContext(ioDispatcher) {
                    runCatching { aniDb.getHomeFeed(12) }.getOrNull()
                }

                val hasAniDbContent = aniDbFeed != null && (
                    aniDbFeed.spotlight.isNotEmpty() ||
                        aniDbFeed.trending.isNotEmpty() ||
                        aniDbFeed.popular.isNotEmpty() ||
                        aniDbFeed.topAiring.isNotEmpty() ||
                        aniDbFeed.featured != null
                )

                if (hasAniDbContent) {
                    val feed = aniDbFeed!!
                    val spotlightList = feed.spotlight.map { it.toHomeMediaItem() }
                    val trendingList = feed.trending.map { it.toHomeMediaItem() }
                    val popularList = feed.popular.map { it.toHomeMediaItem() }
                    val newReleasesList = feed.topAiring.map { it.toHomeMediaItem() }

                    val hero = feed.featured?.toHomeMediaItem()
                        ?: spotlightList.firstOrNull()
                        ?: popularList.firstOrNull()

                    val finalSpotlight = if (spotlightList.isNotEmpty()) {
                        spotlightList.take(6)
                    } else if (hero != null) {
                        listOf(hero)
                    } else {
                        emptyList()
                    }

                    val allCatalogCandidates = (spotlightList + trendingList + popularList + newReleasesList)
                        .distinctBy { it.id }
                    val libraryList = libraryDeferred.await()
                    val localAnimeMap = libraryList.associate { it.anime.id to it.anime }

                    val recommendationResult = recommendationEngine.computeRecommendations(
                        candidates = allCatalogCandidates,
                        library = libraryList,
                        history = currentHistory,
                        localAnimeById = localAnimeMap,
                        fallbackPool = popularList,
                        limit = 15,
                    )

                    mutableState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            spotlight = finalSpotlight,
                            heroItem = hero,
                            trending = trendingList,
                            popular = popularList,
                            newReleases = newReleasesList,
                            recommended = recommendationResult.items,
                            isPersonalizedRecommendation = recommendationResult.isPersonalized,
                            error = null,
                        )
                    }
                    return@launch
                }

                // 2. Fallback: If AniDB is unreachable, fall back to AniList curated feeds
                val trendingDeferred = async(ioDispatcher) {
                    runCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("TRENDING_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val popularDeferred = async(ioDispatcher) {
                    runCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("POPULARITY_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val newReleasesDeferred = async(ioDispatcher) {
                    runCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("START_DATE_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val scoreDeferred = async(ioDispatcher) {
                    runCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("SCORE_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val trendingList = trendingDeferred.await().map { it.toHomeMediaItem() }
                val popularList = popularDeferred.await().map { it.toHomeMediaItem() }
                val newReleasesList = newReleasesDeferred.await().map { it.toHomeMediaItem() }
                val scoreList = scoreDeferred.await().map { it.toHomeMediaItem() }
                val libraryList = libraryDeferred.await()

                val finalPopular = if (popularList.isEmpty()) {
                    loadAniDbPopularFallback()
                } else {
                    popularList
                }

                val spotlightCandidates = (trendingList + popularList + newReleasesList)
                    .distinctBy { it.id }
                val banners = spotlightCandidates.filter { !it.bannerUrl.isNullOrBlank() }
                val nonBanners = spotlightCandidates.filter { it.bannerUrl.isNullOrBlank() }
                val spotlightItems = (banners + nonBanners)
                    .distinctBy { recommendationEngine.normalizeTitle(it.title) }
                    .take(6)

                val hero = spotlightItems.firstOrNull() ?: finalPopular.firstOrNull()
                val finalSpotlight = if (spotlightItems.isEmpty() && hero != null) {
                    listOf(hero)
                } else {
                    spotlightItems
                }

                val allCatalogCandidates = (trendingList + popularList + newReleasesList + scoreList)
                    .distinctBy { it.id }
                val localAnimeMap = libraryList.associate { it.anime.id to it.anime }

                val recommendationResult = recommendationEngine.computeRecommendations(
                    candidates = allCatalogCandidates,
                    library = libraryList,
                    history = currentHistory,
                    localAnimeById = localAnimeMap,
                    fallbackPool = scoreList.ifEmpty { finalPopular },
                    limit = 15,
                )

                mutableState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        spotlight = finalSpotlight,
                        heroItem = hero,
                        trending = trendingList,
                        popular = finalPopular,
                        newReleases = newReleasesList,
                        recommended = recommendationResult.items,
                        isPersonalizedRecommendation = recommendationResult.isPersonalized,
                        error = if (trendingList.isEmpty() && finalPopular.isEmpty()) {
                            "Unable to load anime catalog. Check your connection."
                        } else {
                            null
                        },
                    )
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to load Home data" }
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = "Failed to load anime catalog: ${e.message ?: "Unknown error"}",
                    )
                }
            }
        }
    }

    private suspend fun loadAniDbPopularFallback(): List<HomeMediaItem> = withContext(ioDispatcher) {
        try {
            val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
            val page = aniDb.getPopularAnime(1)
            page.animes.map { it.toHomeMediaItem() }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "AniDB popular fallback also failed" }
            emptyList()
        }
    }

    private fun observeContinueWatching() {
        modelScope.launch {
            getAnimeHistory.subscribe("")
                .collectLatest { historyList ->
                    currentHistory = historyList
                    val distinctHistory = historyList
                        .distinctBy { it.animeId }
                        .take(10)

                    val items = distinctHistory.mapNotNull { history ->
                        val episode = getEpisode.await(history.episodeId) ?: return@mapNotNull null
                        val totalSeconds = episode.totalSeconds
                        val lastSecond = episode.lastSecondSeen
                        val progress = if (totalSeconds > 0) {
                            (lastSecond.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }

                        ContinueWatchingItem(
                            animeId = history.animeId,
                            episodeId = history.episodeId,
                            animeTitle = history.title,
                            episodeNumber = history.episodeNumber,
                            coverData = history.coverData,
                            progressPercent = progress,
                            lastSecond = lastSecond,
                            totalSeconds = totalSeconds,
                        )
                    }

                    mutableState.update { it.copy(continueWatching = items) }
                }
        }
    }

    fun resumePlayback(item: ContinueWatchingItem, context: Context) {
        val intent = PlayerActivity.newIntent(context, item.animeId, item.episodeId)
        context.startActivity(intent)
    }

    fun openAnimeDetails(animeId: Long, navigator: Navigator) {
        navigator.push(AnimeScreen(animeId))
    }

    /**
     * Resolves a catalog anime item for playback.
     *
     * 1. If the item already has a local anime ID or matches an item in the user's library:
     *    - If there is watch history, resumes directly into PlayerActivity.
     *    - If no watch history exists, navigates to AnimeScreen so the user can select an episode.
     * 2. If the item is not locally tracked, resolves the title with the built-in AniDB source:
     *    - If resolved, opens AnimeScreen backed by AniDB.
     *    - If unresolvable, falls back safely to SearchTab.
     */
    fun playOrResolveAnime(item: HomeMediaItem, context: Context, navigator: Navigator) {
        modelScope.launch {
            try {
                var localId = item.localAnimeId

                if (localId == null) {
                    val library = runCatching { getLibraryAnime.await() }.getOrDefault(emptyList())
                    val matchingLib = library.firstOrNull {
                        it.anime.title.equals(item.title, ignoreCase = true) ||
                            recommendationEngine.normalizeTitle(it.anime.title) == recommendationEngine.normalizeTitle(item.title)
                    }
                    localId = matchingLib?.anime?.id
                }

                if (localId != null) {
                    val history = runCatching { getAnimeHistory.await(localId) }.getOrNull()
                    val lastHistory = history?.maxByOrNull { it.seenAt?.time ?: 0L }
                    if (lastHistory != null) {
                        val intent = PlayerActivity.newIntent(context, localId, lastHistory.episodeId)
                        context.startActivity(intent)
                        return@launch
                    }
                    navigator.push(AnimeScreen(localId))
                    return@launch
                }

                // If item has a direct AniDB post ID or URL, resolve directly without title search
                val aniDbUrl = item.toAniDbUrlOrNull()
                if (aniDbUrl != null) {
                    val sAnime = SAnime.create().apply {
                        url = aniDbUrl
                        title = item.title
                        thumbnail_url = item.coverUrl
                        description = item.description
                    }
                    val localAnime = networkToLocalAnime.await(sAnime.toDomainAnime(AniDbSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                    return@launch
                }

                val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                val searchResult = withContext(ioDispatcher) {
                    aniDb.getSearchAnime(1, item.title, aniDb.getFilterList())
                }

                val matchedAnime = searchResult.animes.firstOrNull()
                if (matchedAnime != null) {
                    val localAnime = networkToLocalAnime.await(matchedAnime.toDomainAnime(AniDbSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                } else {
                    navigator.push(SearchTab(initialQuery = item.title))
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to play/resolve anime: ${item.title}" }
                navigator.push(SearchTab(initialQuery = item.title))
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
                // If item has a direct AniDB post ID or URL, resolve directly without title search
                val aniDbUrl = item.toAniDbUrlOrNull()
                if (aniDbUrl != null) {
                    val sAnime = SAnime.create().apply {
                        url = aniDbUrl
                        title = item.title
                        thumbnail_url = item.coverUrl
                        description = item.description
                    }
                    val localAnime = networkToLocalAnime.await(sAnime.toDomainAnime(AniDbSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                    return@launch
                }

                // Fallback: Search built-in AniDB for the title
                val aniDb = sourceManager.get(AniDbSource.ID) as? AniDbSource ?: AniDbSource()
                val searchResult = withContext(ioDispatcher) {
                    aniDb.getSearchAnime(1, item.title, aniDb.getFilterList())
                }

                val matchedAnime = searchResult.animes.firstOrNull()
                if (matchedAnime != null) {
                    val localAnime = networkToLocalAnime.await(matchedAnime.toDomainAnime(AniDbSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                } else {
                    // Fallback: Open search tab with query prefilled
                    navigator.push(SearchTab(initialQuery = item.title))
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to resolve anime from AniDB" }
                navigator.push(SearchTab(initialQuery = item.title))
            }
        }
    }
}

private fun HomeMediaItem.toAniDbUrlOrNull(): String? {
    if (id.startsWith("anidb_")) {
        val raw = id.removePrefix("anidb_").trim()
        if (raw.isNotEmpty()) return raw
    }
    val numeric = id.toLongOrNull()
    if (numeric != null && numeric >= 1_000_000_000L) {
        return id
    }
    return null
}

private fun SAnime.toHomeMediaItem(): HomeMediaItem {
    val statusText = when (status) {
        SAnime.COMPLETED -> "Completed"
        SAnime.ONGOING -> "Ongoing"
        else -> null
    }

    return HomeMediaItem(
        id = "anidb_${url.trim()}",
        title = title,
        coverUrl = thumbnail_url,
        bannerUrl = null,
        description = description,
        score = extractScoreFromDescription(description),
        format = extractTypeFromDescription(description) ?: "Anime",
        year = extractYearFromDescription(description),
        status = statusText,
        genres = genre?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
    )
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
    val scoreText = averageScore?.let { "$it%" }
    val yearText = seasonYear?.toString()
    val statusText = when (status) {
        SAnime.COMPLETED -> "Completed"
        SAnime.ONGOING -> "Ongoing"
        SAnime.UPCOMING -> "Upcoming"
        else -> null
    }

    return HomeMediaItem(
        id = id.toString(),
        title = preferredTitle,
        coverUrl = coverImageUrl,
        bannerUrl = bannerImageUrl,
        description = description,
        score = scoreText,
        format = format,
        year = yearText,
        status = statusText,
        genres = genres,
    )
}
