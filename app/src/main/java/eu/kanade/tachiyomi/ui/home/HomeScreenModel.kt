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
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.recommendationChanges
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.prefetch.PrefetchManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.ui.discovery.CandidateCatalogRepository
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.search.SearchTab
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import tachiyomi.core.common.util.lang.runSuspendCatching
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.GetNextEpisodes
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.i18n.MR
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data class AnimeHomeFeed(
    val featured: SAnime? = null,
    val spotlight: List<SAnime> = emptyList(),
    val trending: List<SAnime> = emptyList(),
    val popular: List<SAnime> = emptyList(),
    val topAiring: List<SAnime> = emptyList(),
)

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
    val recommendationRequestId: String? = null,
)

@Immutable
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
    val studio: String? = null,
    val sourceId: Long? = null,
) : java.io.Serializable

@Immutable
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
    private val updateAnime: UpdateAnime? = runCatching { Injekt.get<UpdateAnime>() }.getOrNull(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope? = null,
    private val feedbackRepository: FeedbackRepository? = runCatching { Injekt.get<FeedbackRepository>() }.getOrNull(),
    private val getNextEpisodes: GetNextEpisodes? = runCatching { Injekt.get<GetNextEpisodes>() }.getOrNull(),
    private val prefetchManager: PrefetchManager? = runCatching { Injekt.get<PrefetchManager>() }.getOrNull(),
    private val elapsedRealtime: () -> Long = { SystemClock.elapsedRealtime() },
    private val ytieEngine: eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>()
    }.getOrNull(),
    private val tasteRankCoordinator: eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator>()
    }.getOrNull(),
    private val tasteFusionRepository: tachiyomi.domain.tastefusion.repository.TasteFusionRepository? = runCatching {
        Injekt.get<tachiyomi.domain.tastefusion.repository.TasteFusionRepository>()
    }.getOrNull(),
    private val basePreferences: BasePreferences? = runCatching {
        Injekt.get<BasePreferences>()
    }.getOrNull(),
) : StateScreenModel<HomeState>(HomeState()) {

    private val modelScope = scope ?: screenModelScope
    private val defaultDispatcher = if (ioDispatcher == Dispatchers.IO) Dispatchers.Default else ioDispatcher
    private val effectiveTasteRankCoordinator by lazy {
        tasteRankCoordinator ?: eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator(
            legacyEngine = recommendationEngine,
            recommendationPreferences = recommendationPreferences,
            feedbackRepository = feedbackRepository,
            computeDispatcher = defaultDispatcher,
        )
    }

    @Volatile
    private var lastRecommendationAlgoVersion: String? = null

    @Volatile
    private var lastRecommendationProfileRevision: Long? = null

    @Volatile
    private var lastRecommendationContextName: String? = null

    @Volatile
    private var lastRecommendationIsPersonalized: Boolean? = null
    private var currentHistory: List<AnimeHistoryWithRelations> = emptyList()
    private var loadDataJob: Job? = null

    @Volatile
    private var lastPlaybackLaunchTime: Long = 0L

    @Volatile
    private var lastPlaybackEpisodeId: Long = 0L

    @Volatile
    private var recommendationGeneration: Long = 0L
    private var recommendationJob: Job? = null

    // Cached catalog and metadata to support dynamic recommendation updates without re-fetching network feeds
    private var cachedCandidates: List<HomeMediaItem> = emptyList()
    private var cachedLibrary: List<LibraryAnime> = emptyList()
    private var cachedLocalAnimeMap: Map<Long, Anime> = emptyMap()
    private var cachedFallbackPool: List<HomeMediaItem> = emptyList()

    init {
        loadData()
        observeContinueWatching()
        observeDismissals()
        feedbackRepository?.let { repo ->
            modelScope.launch {
                repo.state.recommendationChanges(repo.deviceId).collectLatest { refreshRecommendations() }
            }
        }
        tasteRankCoordinator?.let { coordinator ->
            modelScope.launch { coordinator.transferChanges.collectLatest { refreshRecommendations() } }
        }
        tasteFusionRepository?.let { repo ->
            modelScope.launch {
                repo.subscribeProfile()
                    .drop(1)
                    .distinctUntilChangedBy { it?.profileRevision }
                    .collectLatest { refreshRecommendations() }
            }
        }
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

                // Synchronize watch history concurrently to prevent cold-start race for returning users
                val historyDeferred = async(ioDispatcher) {
                    if (!refresh && currentHistory.isNotEmpty()) {
                        currentHistory
                    } else {
                        runSuspendCatching {
                            withTimeoutOrNull(2000L) {
                                getAnimeHistory.subscribe("").first()
                            }
                        }.getOrNull() ?: currentHistory
                    }
                }

                // Fetch local library concurrently for recommendation filtering
                val libraryDeferred = async(ioDispatcher) {
                    runSuspendCatching { getLibraryAnime.await() }.getOrDefault(emptyList())
                }
                val dismissedIds = runCatching {
                    recommendationPreferences.dismissedAnimeIds().get()
                }.getOrNull() ?: emptySet()

                // Fetch structured home feed directly from online source
                val onlineSource = sourceManager.getOnlineSources().firstOrNull()

                val onlineFeed = if (onlineSource != null) {
                    withContext(ioDispatcher) {
                        runSuspendCatching {
                            val popularList = onlineSource.getPopularAnime(1).animes
                            val latestList = runSuspendCatching {
                                onlineSource.getLatestUpdates(1).animes
                            }.onFailure {
                                if (it is LinkageError) {
                                    logcat(LogPriority.WARN, it) { "Online source latest updates incompatible" }
                                }
                            }.getOrDefault(emptyList())
                            AnimeHomeFeed(
                                featured = popularList.firstOrNull(),
                                spotlight = popularList.take(6),
                                trending = popularList.drop(6).take(10),
                                popular = popularList,
                                topAiring = latestList,
                            )
                        }.onFailure {
                            if (it is LinkageError) {
                                logcat(LogPriority.WARN, it) { "Online source home feed incompatible" }
                            }
                        }.getOrNull()
                    }
                } else {
                    null
                }

                val hasOnlineContent = onlineFeed != null &&
                    (
                        onlineFeed.spotlight.isNotEmpty() ||
                            onlineFeed.trending.isNotEmpty() ||
                            onlineFeed.popular.isNotEmpty() ||
                            onlineFeed.topAiring.isNotEmpty() ||
                            onlineFeed.featured != null
                        )

                if (hasOnlineContent) {
                    val spotlightList = onlineFeed!!.spotlight.map { it.toHomeMediaItem() }
                    val trendingList = onlineFeed.trending.map { it.toHomeMediaItem() }
                    val popularList = onlineFeed.popular.map { it.toHomeMediaItem() }
                    val newReleasesList = onlineFeed.topAiring.map { it.toHomeMediaItem() }

                    val hero = onlineFeed.featured?.toHomeMediaItem()
                        ?: spotlightList.firstOrNull()
                        ?: popularList.firstOrNull()

                    val finalSpotlight = if (spotlightList.isNotEmpty()) {
                        spotlightList.take(6)
                    } else if (hero != null) {
                        listOf(hero)
                    } else {
                        emptyList()
                    }

                    // Speculatively prefetch top spotlight items
                    prefetchManager?.prefetchMediaItems(finalSpotlight, limit = 4)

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
                    runCatching { CandidateCatalogRepository.SHARED_INSTANCE.addCandidates(allCatalogCandidates) }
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
                    val historyList = historyDeferred.await().ifEmpty { currentHistory }
                    currentHistory = historyList

                    cachedCandidates = allCatalogCandidates
                    cachedLibrary = libraryList
                    cachedLocalAnimeMap =
                        if (cachedLocalAnimeMap.isEmpty()) localAnimeMap else (cachedLocalAnimeMap + localAnimeMap)
                    cachedFallbackPool = popularList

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

                    // Compute recommendations asynchronously with generation guarding
                    refreshRecommendations(
                        history = historyList,
                        candidates = allCatalogCandidates,
                        library = libraryList,
                        localAnimeMap = localAnimeMap,
                        fallbackPool = popularList,
                    )
                    return@launch
                }

                // 2. Fallback: If AniDB is unreachable, fall back to AniList curated feeds
                val trendingDeferred = async(ioDispatcher) {
                    runSuspendCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("TRENDING_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val popularDeferred = async(ioDispatcher) {
                    runSuspendCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("POPULARITY_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val newReleasesDeferred = async(ioDispatcher) {
                    runSuspendCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("START_DATE_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val scoreDeferred = async(ioDispatcher) {
                    runSuspendCatching {
                        anilistMetadataService.getCuratedAnime(
                            sort = listOf("SCORE_DESC"),
                            page = 1,
                            perPage = 15,
                        )
                    }.getOrDefault(emptyList())
                }

                val trendingMedia = trendingDeferred.await()
                val popularMedia = popularDeferred.await()
                val releasesMedia = newReleasesDeferred.await()
                val scoreMedia = scoreDeferred.await()
                fun project(items: List<AnilistMedia>) = items.map { it.toHomeMediaItem() }
                val (trendingList, popularList, newReleasesList, scoreList) = withContext(defaultDispatcher) {
                    listOf(project(trendingMedia), project(popularMedia), project(releasesMedia), project(scoreMedia))
                }
                val libraryList = libraryDeferred.await()
                val historyList = historyDeferred.await().ifEmpty { currentHistory }
                currentHistory = historyList

                val finalPopular = if (popularList.isEmpty()) {
                    loadOnlinePopularFallback()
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
                runCatching { CandidateCatalogRepository.SHARED_INSTANCE.addCandidates(allCatalogCandidates) }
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

                if (!isTotalFailure || cachedCandidates.isEmpty()) {
                    cachedCandidates = allCatalogCandidates
                    cachedFallbackPool = scoreList.ifEmpty { finalPopular }
                }
                if (libraryList.isNotEmpty() || cachedLibrary.isEmpty()) {
                    cachedLibrary = libraryList
                    cachedLocalAnimeMap =
                        if (cachedLocalAnimeMap.isEmpty()) localAnimeMap else (cachedLocalAnimeMap + localAnimeMap)
                }

                // Emit curated catalog immediately
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        spotlight = if (isTotalFailure && it.spotlight.isNotEmpty()) it.spotlight else finalSpotlight,
                        heroItem = if (isTotalFailure && it.heroItem != null) it.heroItem else hero,
                        libraryShortcuts = if (isTotalFailure &&
                            it.libraryShortcuts.isNotEmpty()
                        ) {
                            it.libraryShortcuts
                        } else {
                            libraryShortcuts
                        },
                        trending = if (isTotalFailure && it.trending.isNotEmpty()) it.trending else trendingList,
                        popular = if (isTotalFailure && it.popular.isNotEmpty()) it.popular else finalPopular,
                        newReleases = if (isTotalFailure &&
                            it.newReleases.isNotEmpty()
                        ) {
                            it.newReleases
                        } else {
                            newReleasesList
                        },
                        error = if (isTotalFailure) {
                            "Unable to load anime catalog. Check your connection."
                        } else {
                            null
                        },
                    )
                }

                if (!isTotalFailure) {
                    refreshRecommendations(
                        history = historyList,
                        candidates = allCatalogCandidates,
                        library = libraryList,
                        localAnimeMap = localAnimeMap,
                        fallbackPool = scoreList.ifEmpty { finalPopular },
                    )
                } else if (cachedCandidates.isNotEmpty()) {
                    refreshRecommendations(
                        history = historyList,
                        candidates = cachedCandidates,
                        library = cachedLibrary,
                        localAnimeMap = cachedLocalAnimeMap,
                        fallbackPool = cachedFallbackPool,
                    )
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
                if (cachedCandidates.isNotEmpty()) {
                    refreshRecommendations(
                        history = currentHistory,
                        candidates = cachedCandidates,
                        library = cachedLibrary,
                        localAnimeMap = cachedLocalAnimeMap,
                        fallbackPool = cachedFallbackPool,
                    )
                }
            }
        }
    }

    private suspend fun loadOnlinePopularFallback(): List<HomeMediaItem> = withContext(ioDispatcher) {
        val onlineSource = sourceManager.getOnlineSources().firstOrNull() ?: return@withContext emptyList()
        try {
            val page = onlineSource.getPopularAnime(1)
            page.animes.map { it.toHomeMediaItem() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            logcat(LogPriority.WARN, e) { "Online source popular fallback incompatible" }
            emptyList()
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Online source popular fallback failed" }
            emptyList()
        }
    }

    private fun observeContinueWatching() {
        val dismissedFlow = basePreferences?.dismissedContinueWatching()?.changes()
            ?.map(BasePreferences::decodeDismissedTimestamps)
            ?.distinctUntilChanged()
            ?: flowOf(emptyMap())

        modelScope.launch {
            combine(
                getAnimeHistory.subscribe(""),
                dismissedFlow,
            ) { historyList, dismissed -> historyList to dismissed }
                .collectLatest { (historyList, dismissed) ->
                    val previousHistory = currentHistory
                    currentHistory = historyList
                    val distinctHistory = filterDismissedHistory(historyList, dismissed)
                        .distinctBy { it.animeId }
                        .take(10)

                    val items = distinctHistory.mapNotNull { history ->
                        val episode = getEpisode.await(history.episodeId) ?: return@mapNotNull null
                        val totalSeconds = episode.totalSeconds
                        val lastSecond = episode.lastSecondSeen
                        val progress = if (totalSeconds > 0L &&
                            totalSeconds != Long.MAX_VALUE &&
                            lastSecond >= 0L &&
                            lastSecond != Long.MAX_VALUE
                        ) {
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

                    // Trigger recommendation refresh if history has meaningfully changed
                    if (hasHistoryMeaningfullyChanged(previousHistory, historyList)) {
                        refreshRecommendations(history = historyList)
                    }
                }
        }
    }

    fun dismissContinueWatching(item: ContinueWatchingItem) {
        val latestSeenAtUtcMs = currentHistory
            .filter { it.animeId == item.animeId }
            .maxOfOrNull { runCatching { it.seenAt?.time }.getOrNull() ?: 0L }
            ?: 0L
        val dismissedAtUtcMs = maxOf(System.currentTimeMillis(), latestSeenAtUtcMs)
        mutableState.update { current ->
            current.copy(continueWatching = current.continueWatching.filterNot { it.animeId == item.animeId })
        }
        basePreferences?.dismissedContinueWatching()?.let { pref ->
            runCatching {
                BasePreferences.recordDismissedTimestamp(pref, item.animeId, dismissedAtUtcMs)
            }.onFailure { e ->
                logcat(LogPriority.ERROR, e) {
                    "Failed to persist Continue Watching dismissal for animeId=${item.animeId}"
                }
            }
        }
    }

    internal fun filterDismissedHistory(
        historyList: List<AnimeHistoryWithRelations>,
        dismissed: Map<Long, Long>,
    ): List<AnimeHistoryWithRelations> {
        if (dismissed.isEmpty()) return historyList
        return historyList.filterNot { history ->
            val dismissedAt = dismissed[history.animeId] ?: return@filterNot false
            val seenAt = runCatching { history.seenAt?.time }.getOrNull() ?: 0L
            seenAt <= dismissedAt
        }
    }

    internal fun hasHistoryMeaningfullyChanged(
        oldHistory: List<AnimeHistoryWithRelations>,
        newHistory: List<AnimeHistoryWithRelations>,
    ): Boolean {
        if (oldHistory.isEmpty() && newHistory.isEmpty()) return false
        if (oldHistory.size != newHistory.size) return true
        val oldMap = oldHistory.associate {
            it.episodeId to (runCatching { it.seenAt?.time }.getOrNull() ?: 0L)
        }
        for (item in newHistory) {
            val oldSeen = oldMap[item.episodeId]
            if (oldSeen == null) {
                // New episode watched
                return true
            }
            val newSeen = runCatching { item.seenAt?.time }.getOrNull() ?: 0L
            val diff = kotlin.math.abs(newSeen - oldSeen)
            if (diff >= REWATCH_THRESHOLD_MS) {
                // Significant time gap indicates a rewatch session rather than minor progress tick
                return true
            }
        }
        return false
    }

    /**
     * Refreshes recommendations using the specified or cached history and candidates.
     * Uses a monotonic generation counter to ensure that rapid or concurrent invocations
     * never overwrite newer recommendation results with older or stale computations.
     */
    internal fun refreshRecommendations(
        history: List<AnimeHistoryWithRelations> = currentHistory,
        candidates: List<HomeMediaItem> = cachedCandidates,
        library: List<LibraryAnime> = cachedLibrary,
        localAnimeMap: Map<Long, Anime> = cachedLocalAnimeMap,
        fallbackPool: List<HomeMediaItem> = cachedFallbackPool,
    ) {
        if (candidates.isEmpty()) return

        recommendationJob?.cancel()
        val generation = ++recommendationGeneration

        recommendationJob = modelScope.launch {
            val feedbackState = feedbackRepository?.state?.value
            val dismissedIds = if (feedbackState != null &&
                feedbackState.account != "guest"
            ) {
                emptySet()
            } else {
                runCatching {
                    recommendationPreferences.dismissedAnimeIds().get()
                }.getOrNull() ?: emptySet()
            }

            val coordinated = effectiveTasteRankCoordinator.computeRecommendations(
                candidates = run {
                    val pooled = runCatching {
                        CandidateCatalogRepository.SHARED_INSTANCE.getCandidates()
                    }.getOrDefault(emptyList())
                    if (pooled.isEmpty()) candidates else (candidates + pooled).distinctBy { it.id }
                },
                library = library,
                history = history,
                localAnimeById = localAnimeMap,
                fallbackPool = fallbackPool,
                dismissedAnimeIds = dismissedIds,
                feedback = feedbackState?.document?.records?.values.orEmpty(),
                remoteModels = feedbackState?.document?.remoteModels?.filterKeys {
                    it != feedbackRepository?.deviceId
                }?.values.orEmpty(),
                limit = 15,
                context = tachiyomi.domain.tasterank.model.RecommendationContext.PERSONALIZED_DISCOVERY,
            )
            val recommendationResult = coordinated.result

            if (isActive &&
                generation == recommendationGeneration &&
                feedbackState?.account == feedbackRepository?.state?.value?.account
            ) {
                lastRecommendationAlgoVersion = coordinated.algorithmVersion
                lastRecommendationProfileRevision = coordinated.profileRevision
                lastRecommendationContextName = coordinated.context.name
                lastRecommendationIsPersonalized = recommendationResult.isPersonalized
                val reqId = ytieEngine?.recordRecommendationListGenerated(
                    isPersonalized = recommendationResult.isPersonalized,
                    itemCount = recommendationResult.items.size,
                    originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.HOME,
                    algorithmVersion = coordinated.algorithmVersion,
                    profileRevision = coordinated.profileRevision,
                    recommendationContext = coordinated.context.name,
                )
                mutableState.update {
                    it.copy(
                        recommended = recommendationResult.items,
                        isPersonalizedRecommendation = recommendationResult.isPersonalized,
                        recommendationRequestId = reqId,
                    )
                }
            }
        }
    }

    fun resumePlayback(item: ContinueWatchingItem, context: Context, navigator: Navigator? = null) {
        val now = elapsedRealtime()
        if (item.episodeId == lastPlaybackEpisodeId && (now - lastPlaybackLaunchTime < 800L)) {
            return
        }
        lastPlaybackLaunchTime = now
        lastPlaybackEpisodeId = item.episodeId

        modelScope.launch {
            try {
                val episode = getEpisode.await(item.episodeId)
                if (episode == null) {
                    try {
                        withUIContext {
                            context.toast(MR.strings.internal_error)
                        }
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        logcat(LogPriority.WARN, e) { "Failed to display toast for missing episode" }
                    }
                    if (navigator != null) {
                        openAnimeDetails(item.animeId, navigator)
                    }
                    return@launch
                }

                val targetEpisodeId = if (episode.seen) {
                    val nextEpisodes = runSuspendCatching {
                        getNextEpisodes?.await(item.animeId, item.episodeId, onlyUnseen = true)
                    }.getOrNull()
                    val next = nextEpisodes?.firstOrNull { it.id != item.episodeId }
                    next?.id ?: item.episodeId
                } else {
                    item.episodeId
                }

                val intent = PlayerActivity.newIntent(context, item.animeId, targetEpisodeId)
                context.startActivity(intent)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logcat(LogPriority.ERROR, e) {
                    "Failed to resume playback for animeId=${item.animeId}, episodeId=${item.episodeId}"
                }
                try {
                    withUIContext {
                        context.toast(MR.strings.internal_error)
                    }
                } catch (toastEx: Exception) {
                    if (toastEx is CancellationException) throw toastEx
                    logcat(LogPriority.WARN, toastEx) { "Failed to display error toast" }
                }
                if (navigator != null) {
                    openAnimeDetails(item.animeId, navigator)
                }
            }
        }
    }

    fun openAnimeDetails(animeId: Long, navigator: Navigator) {
        ytieEngine?.recordSemanticInteraction(
            screen = tachiyomi.domain.ytie.model.YtieScreenContext.HOME,
            action = "anime_opened",
        )
        navigator.push(AnimeScreen(animeId))
    }

    fun onRecommendationItemDisplayed(item: HomeMediaItem, positionIndex: Int) {
        val reqId = state.value.recommendationRequestId ?: return
        ytieEngine?.recordRecommendationImpression(
            requestId = reqId,
            item = item,
            positionIndex = positionIndex,
            originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.HOME,
            algorithmVersion = lastRecommendationAlgoVersion,
            profileRevision = lastRecommendationProfileRevision,
            recommendationContext = lastRecommendationContextName,
            isPersonalized = lastRecommendationIsPersonalized ?: state.value.isPersonalizedRecommendation,
        )
    }

    fun onRecommendationItemSelected(item: HomeMediaItem, positionIndex: Int?, navigator: Navigator) {
        ytieEngine?.recordRecommendationSelected(
            requestId = state.value.recommendationRequestId,
            item = item,
            positionIndex = positionIndex,
            originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.HOME,
            algorithmVersion = lastRecommendationAlgoVersion,
            profileRevision = lastRecommendationProfileRevision,
            recommendationContext = lastRecommendationContextName,
            isPersonalized = lastRecommendationIsPersonalized ?: state.value.isPersonalizedRecommendation,
        )
        resolveAndOpenAnime(item, navigator)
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
        navigationJob?.cancel()
        navigationJob = modelScope.launch {
            try {
                var localId = item.localAnimeId

                if (localId == null) {
                    val library = runSuspendCatching { getLibraryAnime.await() }.getOrDefault(emptyList())
                    val expectedId = item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull()
                    val matchingLib = library.filter { entry ->
                        if (expectedId != null) {
                            entry.anime.getAnilistId() == expectedId
                        } else {
                            tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity.matchesTitle(
                                entry.anime.title,
                                listOf(item.title) + item.alternateTitles,
                            )
                        }
                    }.singleOrNull()
                    localId = matchingLib?.anime?.id
                }

                if (localId != null) {
                    val history = runSuspendCatching { getAnimeHistory.await(localId) }.getOrNull()
                    val lastHistory = history?.maxByOrNull { it.seenAt?.time ?: 0L }
                    if (lastHistory != null) {
                        val intent = PlayerActivity.newIntent(context, localId, lastHistory.episodeId)
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        context.startActivity(intent)
                        return@launch
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    navigator.push(AnimeScreen(localId))
                    return@launch
                }

                // If item has a direct source URL, resolve directly without title search
                val sourceUrl = item.toSourceUrlOrNull()
                val confirmedAnilistId = item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull()
                val targetSource =
                    sourceManager.getOnlineSources().firstOrNull() ?: sourceManager.get(LocalAnimeSource.ID)
                val targetSourceId = item.sourceId ?: targetSource?.id ?: LocalAnimeSource.ID
                if (sourceUrl != null) {
                    val sAnime = SAnime.create().apply {
                        url = sourceUrl
                        title = item.title
                        thumbnail_url = item.coverUrl
                        description = item.description
                    }
                    if (confirmedAnilistId != null) {
                        sAnime.withAnilistId(confirmedAnilistId)
                    }
                    val created = networkToLocalAnime.await(sAnime.toDomainAnime(targetSourceId))
                    val currentId = created.getAnilistId()
                    val localAnime = if (confirmedAnilistId != null && currentId != confirmedAnilistId) {
                        require(currentId == null) { "Provider entry has a conflicting confirmed AniList identity" }
                        val updated = created.withAnilistId(confirmedAnilistId)
                        try {
                            val success = updateAnime?.await(AnimeUpdate(id = created.id, memo = updated.memo)) ?: false
                            if (!success) {
                                logcat(LogPriority.WARN) {
                                    "Confirmed AniList ID $confirmedAnilistId could not be durably saved to database for anime ${created.id}"
                                }
                            }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            logcat(LogPriority.ERROR, e) {
                                "Failed to persist confirmed AniList ID $confirmedAnilistId for anime ${created.id}"
                            }
                        }
                        updated
                    } else {
                        created
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                    return@launch
                }

                val onlineSource = sourceManager.getOnlineSources().firstOrNull()
                val searchResult = if (onlineSource != null) {
                    withContext(ioDispatcher) {
                        runSuspendCatching {
                            onlineSource.getSearchAnime(1, item.title, onlineSource.getFilterList())
                        }.onFailure {
                            if (it is LinkageError) {
                                logcat(LogPriority.WARN, it) {
                                    "Online source search incompatible for ${item.title}"
                                }
                            }
                        }.getOrNull()
                    }
                } else {
                    null
                }

                val matchedAnime = if (searchResult != null) {
                    tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity.matchProvider(
                        searchResult.animes,
                        confirmedAnilistId,
                        listOf(item.title) + item.alternateTitles,
                    )
                } else {
                    null
                }
                if (matchedAnime != null && onlineSource != null) {
                    val created = networkToLocalAnime.await(
                        matchedAnime.toDomainAnime(onlineSource.id).let {
                            if (confirmedAnilistId != null) it.withAnilistId(confirmedAnilistId) else it
                        },
                    )
                    val currentId = created.getAnilistId()
                    val localAnime = if (confirmedAnilistId != null && currentId != confirmedAnilistId) {
                        require(currentId == null) { "Provider entry has a conflicting confirmed AniList identity" }
                        val updated = created.withAnilistId(confirmedAnilistId)
                        try {
                            val success = updateAnime?.await(AnimeUpdate(id = created.id, memo = updated.memo)) ?: false
                            if (!success) {
                                logcat(LogPriority.WARN) {
                                    "Confirmed AniList ID $confirmedAnilistId could not be durably saved to database for anime ${created.id}"
                                }
                            }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            logcat(LogPriority.ERROR, e) {
                                "Failed to persist confirmed AniList ID $confirmedAnilistId for anime ${created.id}"
                            }
                        }
                        updated
                    } else {
                        created
                    }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    navigator.push(AnimeScreen(localAnime.id, fromSource = true))
                } else {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    navigator.push(SearchTab(initialQuery = item.title))
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logcat(LogPriority.WARN, e) { "Online source incompatible while resolving anime: ${item.title}" }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(SearchTab(initialQuery = item.title))
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to play/resolve anime: ${item.title}" }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(SearchTab(initialQuery = item.title))
            }
        }
    }

    private var navigationJob: Job? = null

    fun resolveAndOpenAnime(item: HomeMediaItem, navigator: Navigator) {
        navigationJob?.cancel()
        val confirmedAnilistId = item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull()

        if (item.localAnimeId != null) {
            navigationJob = modelScope.launch {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(AnimeScreen(item.localAnimeId))
            }
            return
        }

        navigationJob = modelScope.launch {
            try {
                val sourceUrl = item.toSourceUrlOrNull() ?: item.id
                val targetSource =
                    sourceManager.getOnlineSources().firstOrNull() ?: sourceManager.get(LocalAnimeSource.ID)
                val targetSourceId = item.sourceId ?: targetSource?.id ?: LocalAnimeSource.ID

                val sAnime = SAnime.create().apply {
                    url = sourceUrl
                    title = item.title
                    thumbnail_url = item.coverUrl
                    description = item.description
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
                            if (e is CancellationException) throw e
                            logcat(LogPriority.ERROR, e) {
                                "Failed to persist confirmed AniList ID $confirmedAnilistId for anime ${created.id}"
                            }
                        }
                    }
                    updated
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                navigator.push(AnimeScreen(localAnime.id, fromSource = item.sourceId != null))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to resolve anime: ${item.title}" }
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
                recommendationEngine.isItemDismissed(
                    rec,
                    setOf(item.id, "title:${recommendationEngine.normalizeTitle(item.title)}"),
                ) ||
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
        effectiveTasteRankCoordinator.invalidateCache()
        ytieEngine?.recordRecommendationDismissed(
            requestId = state.value.recommendationRequestId,
            item = item,
            originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.HOME,
            algorithmVersion = lastRecommendationAlgoVersion,
            profileRevision = lastRecommendationProfileRevision,
            recommendationContext = lastRecommendationContextName,
            isPersonalized = lastRecommendationIsPersonalized ?: state.value.isPersonalizedRecommendation,
        )

        // 3. User confirmation
        context?.toast("Removed from recommendations")
    }

    private fun observeDismissals() {
        modelScope.launch {
            recommendationPreferences.dismissedAnimeIds().changes()
                .collectLatest { dismissedTokens ->
                    if (feedbackRepository?.state?.value?.account?.let { it != "guest" } == true) return@collectLatest
                    mutableState.update { currentState ->
                        if (currentState.recommended.isEmpty()) return@update currentState
                        val filtered = currentState.recommended.filterNot { item ->
                            val reaction = FeedbackTarget.anime(item)?.let {
                                feedbackRepository?.state?.value?.document?.records?.get(it.key)?.reaction
                            }
                            reaction != Reaction.LIKE && recommendationEngine.isItemDismissed(item, dismissedTokens)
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
            effectiveTasteRankCoordinator.invalidateCache()
            withContext(Dispatchers.Main) {
                context?.toast("Recommendations reset")
            }
            loadData(refresh = true)
        }
    }

    internal fun setRecommendedForTest(items: List<HomeMediaItem>) {
        mutableState.update { it.copy(recommended = items) }
    }

    internal fun getCachedCandidatesForTest(): List<HomeMediaItem> = cachedCandidates
    internal fun setCachedCandidatesForTest(candidates: List<HomeMediaItem>) {
        cachedCandidates = candidates
    }
    internal fun getCachedLibraryForTest(): List<LibraryAnime> = cachedLibrary
    internal fun setCachedLibraryForTest(library: List<LibraryAnime>) {
        cachedLibrary = library
    }
    internal fun getCachedLocalAnimeMapForTest(): Map<Long, Anime> = cachedLocalAnimeMap
    internal fun setCachedLocalAnimeMapForTest(map: Map<Long, Anime>) {
        cachedLocalAnimeMap = map
    }
    internal fun getRecommendationGenerationForTest(): Long = recommendationGeneration

    override fun onDispose() {
        loadDataJob?.cancel()
        recommendationJob?.cancel()
        prefetchManager?.cancelAll()
        super.onDispose()
    }

    companion object {
        internal const val REWATCH_THRESHOLD_MS = 30 * 60 * 1000L // 30 minutes
    }
}

internal fun HomeMediaItem.toSourceUrlOrNull(): String? {
    if (id.startsWith("source_")) {
        val raw = id.removePrefix("source_").trim()
        if (raw.isNotEmpty()) return raw
    }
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

internal fun SAnime.toHomeMediaItem(): HomeMediaItem {
    val statusText = when (status) {
        SAnime.COMPLETED -> "Completed"
        SAnime.ONGOING -> "Ongoing"
        else -> null
    }

    return HomeMediaItem(
        id = "source_${url.trim()}",
        title = title,
        coverUrl = thumbnail_url,
        bannerUrl = background_url,
        description = description,
        score = extractScoreFromDescription(description),
        format = extractTypeFromDescription(description) ?: "Anime",
        year = extractYearFromDescription(description),
        status = statusText,
        genres = genre?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty(),
        studio = author?.takeIf { it.isNotBlank() },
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
        anilistId = id,
        alternateTitles = allTitles(),
    )
}
