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
import eu.kanade.tachiyomi.animesource.builtin.animekai.AnimeKaiHomeFeed
import eu.kanade.tachiyomi.animesource.builtin.animekai.AnimeKaiSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.search.SearchTab
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.util.system.toast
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
    val libraryShortcuts: List<HomeMediaItem> = emptyList(),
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
    val explanation: String? = null,
    val alternateTitles: List<String> = emptyList(),
    val seriesGroup: eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup? = null,
    val relatedIds: List<String> = emptyList(),
    val anilistId: Int? = null,
) : java.io.Serializable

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
    private val recommendationPreferences: RecommendationPreferences = Injekt.get(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope? = null,
) : StateScreenModel<HomeState>(HomeState()) {

    private val modelScope = scope ?: screenModelScope
    private var currentHistory: List<AnimeHistoryWithRelations> = emptyList()
    private var loadDataJob: Job? = null

    init {
        loadData()
        observeContinueWatching()
        observeDismissals()
    }

    fun loadData(refresh: Boolean = false) {
        if (!refresh && loadDataJob?.isActive == true) {
            return
        }
        if (refresh) {
            loadDataJob?.cancel()
        }
        loadDataJob = modelScope.launch {
            mutableState.update {
                it.copy(
                    isLoading = if (!refresh) true else it.isLoading,
                    isRefreshing = refresh,
                    error = null,
                )
            }

            try {
                if (refresh) {
                    anilistMetadataService.clearCache()
                }

                // Fetch local library concurrently for recommendation filtering
                val libraryDeferred = async(ioDispatcher) {
                    runCatching { getLibraryAnime.await() }.getOrDefault(emptyList())
                }
                val dismissedIds = runCatching {
                    recommendationPreferences.dismissedAnimeIds().get()
                }.getOrNull() ?: emptySet()

                // 1. Primary: Fetch structured AnimeKai home feed
                val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
                val animeKaiFeed = withContext(ioDispatcher) {
                    runCatching { animeKai.getHomeFeed(12) }.getOrNull()
                }

                val hasAnimeKaiContent = animeKaiFeed != null && (
                    animeKaiFeed.spotlight.isNotEmpty() ||
                        animeKaiFeed.trending.isNotEmpty() ||
                        animeKaiFeed.popular.isNotEmpty() ||
                        animeKaiFeed.topAiring.isNotEmpty() ||
                        animeKaiFeed.featured != null
                )

                if (hasAnimeKaiContent) {
                    val feed = animeKaiFeed!!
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

                    // Deduplicate across sections so the same anime doesn't repeat down the page
                    val spotlightIds = finalSpotlight.map { it.id }.toSet()
                    val distinctTrending = if (trendingList.size > 2) {
                        trendingList.filter { it.id !in spotlightIds }
                    } else {
                        trendingList
                    }
                    val trendingIds = spotlightIds + distinctTrending.map { it.id }.toSet()
                    val distinctPopular = if (popularList.size > 2) {
                        popularList.filter { it.id !in trendingIds }
                    } else {
                        popularList
                    }
                    val popularIds = trendingIds + distinctPopular.map { it.id }.toSet()
                    val distinctNewReleases = if (newReleasesList.size > 2) {
                        newReleasesList.filter { it.id !in popularIds }
                    } else {
                        newReleasesList
                    }

                    val allCatalogCandidates = (spotlightList + trendingList + popularList + newReleasesList)
                        .distinctBy { it.id }
                    val libraryList = libraryDeferred.await()
                    val libraryShortcuts = libraryList.take(10).map { lib ->
                        HomeMediaItem(
                            id = "local_${lib.anime.id}",
                            title = lib.anime.title,
                            coverUrl = lib.anime.thumbnailUrl,
                            bannerUrl = null,
                            description = lib.anime.description,
                            score = null,
                            format = "In Library",
                            year = null,
                            status = when (lib.anime.status.toInt()) {
                                SAnime.COMPLETED -> "Completed"
                                SAnime.ONGOING -> "Ongoing"
                                else -> null
                            },
                            localAnimeId = lib.anime.id,
                        )
                    }
                    val localAnimeMap = libraryList.associate { it.anime.id to it.anime }

                    // Emit parsed Home feed immediately for fast first-frame rendering
                    mutableState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            spotlight = finalSpotlight,
                            heroItem = hero,
                            libraryShortcuts = libraryShortcuts,
                            trending = distinctTrending.ifEmpty { trendingList },
                            popular = distinctPopular.ifEmpty { popularList },
                            newReleases = distinctNewReleases.ifEmpty { newReleasesList },
                            error = null,
                        )
                    }

                    // Compute recommendations asynchronously on Default dispatcher without blocking UI
                    val defaultDispatcher = if (ioDispatcher == Dispatchers.IO) Dispatchers.Default else ioDispatcher
                    val recommendationResult = withContext(defaultDispatcher) {
                        recommendationEngine.computeRecommendations(
                            candidates = allCatalogCandidates,
                            library = libraryList,
                            history = currentHistory,
                            localAnimeById = localAnimeMap,
                            fallbackPool = popularList,
                            dismissedAnimeIds = dismissedIds,
                            limit = 15,
                        )
                    }

                    // Guard: skip if a newer loadData (e.g. a refresh) has superseded this job
                    if (isActive) {
                        mutableState.update {
                            it.copy(
                                recommended = recommendationResult.items,
                                isPersonalizedRecommendation = recommendationResult.isPersonalized,
                            )
                        }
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
                    loadAnimeKaiPopularFallback()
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
                val libraryShortcuts = libraryList.take(10).map { lib ->
                    HomeMediaItem(
                        id = "local_${lib.anime.id}",
                        title = lib.anime.title,
                        coverUrl = lib.anime.thumbnailUrl,
                        bannerUrl = null,
                        description = lib.anime.description,
                        score = null,
                        format = "In Library",
                        year = null,
                        status = when (lib.anime.status.toInt()) {
                            SAnime.COMPLETED -> "Completed"
                            SAnime.ONGOING -> "Ongoing"
                            else -> null
                        },
                        localAnimeId = lib.anime.id,
                    )
                }
                val localAnimeMap = libraryList.associate { it.anime.id to it.anime }

                val isTotalFailure = trendingList.isEmpty() && finalPopular.isEmpty()
                // Emit curated catalog immediately
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        spotlight = if (isTotalFailure && it.spotlight.isNotEmpty()) it.spotlight else finalSpotlight,
                        heroItem = if (isTotalFailure && it.heroItem != null) it.heroItem else hero,
                        libraryShortcuts = if (isTotalFailure && it.libraryShortcuts.isNotEmpty()) it.libraryShortcuts else libraryShortcuts,
                        trending = if (isTotalFailure && it.trending.isNotEmpty()) it.trending else trendingList,
                        popular = if (isTotalFailure && it.popular.isNotEmpty()) it.popular else finalPopular,
                        newReleases = if (isTotalFailure && it.newReleases.isNotEmpty()) it.newReleases else newReleasesList,
                        error = if (isTotalFailure) {
                            "Unable to load anime catalog. Check your connection."
                        } else {
                            null
                        },
                    )
                }

                if (!isTotalFailure) {
                    val defaultDispatcher = if (ioDispatcher == Dispatchers.IO) Dispatchers.Default else ioDispatcher
                    val recommendationResult = withContext(defaultDispatcher) {
                        recommendationEngine.computeRecommendations(
                            candidates = allCatalogCandidates,
                            library = libraryList,
                            history = currentHistory,
                            localAnimeById = localAnimeMap,
                            fallbackPool = scoreList.ifEmpty { finalPopular },
                            dismissedAnimeIds = dismissedIds,
                            limit = 15,
                        )
                    }

                    // Guard: skip if a newer loadData has superseded this job
                    if (isActive) {
                        mutableState.update {
                            it.copy(
                                recommended = recommendationResult.items,
                                isPersonalizedRecommendation = recommendationResult.isPersonalized,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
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

    private suspend fun loadAnimeKaiPopularFallback(): List<HomeMediaItem> = withContext(ioDispatcher) {
        try {
            val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
            val page = animeKai.getPopularAnime(1)
            page.animes.map { it.toHomeMediaItem() }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "AnimeKai popular fallback also failed" }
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

                // If item has a direct AnimeKai/source URL, resolve directly without title search
                val sourceUrl = item.toSourceUrlOrNull()
                if (sourceUrl != null) {
                    val sAnime = SAnime.create().apply {
                        url = sourceUrl
                        title = item.title
                        thumbnail_url = item.coverUrl
                        description = item.description
                    }
                    val localAnime = networkToLocalAnime.await(sAnime.toDomainAnime(AnimeKaiSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                    return@launch
                }

                val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
                val searchResult = withContext(ioDispatcher) {
                    animeKai.getSearchAnime(1, item.title, animeKai.getFilterList())
                }

                val normTarget = recommendationEngine.normalizeTitle(item.title)
                val matchedAnime = searchResult.animes.firstOrNull { sAnime ->
                    val normCandidate = recommendationEngine.normalizeTitle(sAnime.title)
                    normTarget.isNotEmpty() && (normTarget == normCandidate || normCandidate.contains(normTarget) || normTarget.contains(normCandidate))
                }
                if (matchedAnime != null) {
                    val localAnime = networkToLocalAnime.await(matchedAnime.toDomainAnime(AnimeKaiSource.ID))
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
                // If item has a direct AnimeKai/source URL, resolve directly without title search
                val sourceUrl = item.toSourceUrlOrNull()
                if (sourceUrl != null) {
                    val sAnime = SAnime.create().apply {
                        url = sourceUrl
                        title = item.title
                        thumbnail_url = item.coverUrl
                        description = item.description
                    }
                    val localAnime = networkToLocalAnime.await(sAnime.toDomainAnime(AnimeKaiSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                    return@launch
                }

                // Fallback: Search built-in AnimeKai for the title with verified match check
                val animeKai = sourceManager.get(AnimeKaiSource.ID) as? AnimeKaiSource ?: AnimeKaiSource()
                val searchResult = withContext(ioDispatcher) {
                    animeKai.getSearchAnime(1, item.title, animeKai.getFilterList())
                }

                val normTarget = recommendationEngine.normalizeTitle(item.title)
                val matchedAnime = searchResult.animes.firstOrNull { sAnime ->
                    val normCandidate = recommendationEngine.normalizeTitle(sAnime.title)
                    normTarget.isNotEmpty() && (normTarget == normCandidate || normCandidate.contains(normTarget) || normTarget.contains(normCandidate))
                }
                if (matchedAnime != null) {
                    val localAnime = networkToLocalAnime.await(matchedAnime.toDomainAnime(AnimeKaiSource.ID))
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                } else {
                    // Fallback: Open search tab with query prefilled
                    navigator.push(SearchTab(initialQuery = item.title))
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to resolve anime from AnimeKai" }
                navigator.push(SearchTab(initialQuery = item.title))
            }
        }
    }

    /**
     * Dismisses an anime from recommendations ("Not Interested").
     * Immediately updates in-memory UI state to remove the dismissed title,
     * persists the dismissal across app restarts, and confirms via toast.
     */
    fun dismissRecommendation(item: HomeMediaItem, context: Context? = null) {
        // 1. Instant in-memory removal from current UI state
        mutableState.update { currentState ->
            val updatedRecommended = currentState.recommended.filterNot { rec ->
                recommendationEngine.isItemDismissed(rec, setOf(item.id, "title:${recommendationEngine.normalizeTitle(item.title)}")) ||
                    rec.id == item.id ||
                    (rec.localAnimeId != null && item.localAnimeId != null && rec.localAnimeId == item.localAnimeId) ||
                    recommendationEngine.normalizeTitle(rec.title) == recommendationEngine.normalizeTitle(item.title)
            }
            currentState.copy(recommended = updatedRecommended)
        }

        // 2. Persist dismissal synchronously and durably with canonical tokens
        runCatching {
            recommendationPreferences.dismissAnime(item.id, item.title)
        }.onFailure { e ->
            logcat(LogPriority.ERROR, e) { "Failed to persist recommendation dismissal for ${item.title} (${item.id})" }
        }

        // 3. User confirmation
        context?.toast("Removed from recommendations")
    }

    private fun observeDismissals() {
        modelScope.launch {
            recommendationPreferences.dismissedAnimeIds().changes()
                .collectLatest { dismissedTokens ->
                    mutableState.update { currentState ->
                        if (currentState.recommended.isEmpty()) return@update currentState
                        val filtered = currentState.recommended.filterNot { item ->
                            recommendationEngine.isItemDismissed(item, dismissedTokens)
                        }
                        currentState.copy(recommended = filtered)
                    }
                }
        }
    }

    /**
     * Clears all dismissed anime IDs and refreshes recommendations.
     */
    fun clearRecommendationFeedback(context: Context? = null) {
        modelScope.launch(ioDispatcher) {
            runCatching {
                recommendationPreferences?.clearDismissedAnime()
            }
            withContext(Dispatchers.Main) {
                context?.toast("Recommendations reset")
            }
            loadData(refresh = true)
        }
    }

    internal fun setRecommendedForTest(items: List<HomeMediaItem>) {
        mutableState.update { it.copy(recommended = items) }
    }
}

private fun HomeMediaItem.toSourceUrlOrNull(): String? {
    if (id.startsWith("animekai_")) {
        val raw = id.removePrefix("animekai_").trim()
        if (raw.isNotEmpty()) return raw
    }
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
        id = "animekai_${url.trim()}",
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
