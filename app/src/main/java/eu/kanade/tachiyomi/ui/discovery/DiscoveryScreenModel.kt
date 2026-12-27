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

package eu.kanade.tachiyomi.ui.discovery

import android.content.Context
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.recommendationChanges
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.home.toSourceUrlOrNull
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.lang.runSuspendCatching
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Calendar
import kotlin.coroutines.coroutineContext

class DiscoveryScreenModel(
    private val candidateCatalogRepository: CandidateCatalogRepository = CandidateCatalogRepository.SHARED_INSTANCE,
    private val recommendationEngine: LocalAnimeRecommendationEngine = LocalAnimeRecommendationEngine(),
    private val getAnimeHistory: GetAnimeHistory = Injekt.get(),
    private val getLibraryAnime: GetLibraryAnime = Injekt.get(),
    private val recommendationPreferences: RecommendationPreferences = Injekt.get(),
    private val seriesGrouper: AnimeSeriesGrouper = AnimeSeriesGrouper(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope? = null,
    private val feedbackRepository: FeedbackRepository? = runCatching { Injekt.get<FeedbackRepository>() }.getOrNull(),
    private val ytieEngine: eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>()
    }.getOrNull(),
    private val tasteRankCoordinator: eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator>()
    }.getOrNull(),
    private val tasteFusionRepository: tachiyomi.domain.tastefusion.repository.TasteFusionRepository? = runCatching {
        Injekt.get<tachiyomi.domain.tastefusion.repository.TasteFusionRepository>()
    }.getOrNull(),
) : StateScreenModel<DiscoveryState>(DiscoveryState()) {

    private val modelScope = scope ?: screenModelScope
    private var activeJob: Job? = null
    private var lastRecommendationRequestId: String? = null
    private var lastRecommendationAlgoVersion: String? = null
    private var lastRecommendationProfileRevision: Long? = null
    private var lastRecommendationContextName: String? = null
    private var lastRecommendationIsPersonalized: Boolean? = null
    private val effectiveTasteRankCoordinator by lazy {
        tasteRankCoordinator ?: eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator(
            legacyEngine = recommendationEngine,
            recommendationPreferences = recommendationPreferences,
            feedbackRepository = feedbackRepository,
            computeDispatcher = if (ioDispatcher == Dispatchers.IO) Dispatchers.Default else ioDispatcher,
        )
    }

    init {
        selectCategory(DiscoveryCategory.RECOMMENDED)
        feedbackRepository?.let { repo ->
            modelScope.launch {
                repo.state.recommendationChanges(repo.deviceId).drop(1).collectLatest {
                    if (state.value.selectedCategory == DiscoveryCategory.RECOMMENDED) {
                        activeJob?.cancel()
                        activeJob = modelScope.launch { loadRecommendedData(refresh = false, feedbackOnly = true) }
                    }
                }
            }
        }
        tasteRankCoordinator?.let { coordinator ->
            modelScope.launch {
                coordinator.transferChanges.collectLatest {
                    if (state.value.selectedCategory == DiscoveryCategory.RECOMMENDED) {
                        activeJob?.cancel()
                        activeJob = modelScope.launch { loadRecommendedData(refresh = false, feedbackOnly = true) }
                    }
                }
            }
        }
        tasteFusionRepository?.let { repo ->
            modelScope.launch {
                repo.subscribeProfile()
                    .drop(1)
                    .distinctUntilChangedBy { it?.profileRevision }
                    .collectLatest {
                        if (state.value.selectedCategory == DiscoveryCategory.RECOMMENDED) {
                            activeJob?.cancel()
                            activeJob = modelScope.launch { loadRecommendedData(refresh = false, feedbackOnly = true) }
                        }
                    }
            }
        }
    }

    fun selectCategory(category: DiscoveryCategory) {
        val prevCategory = state.value.selectedCategory
        if (prevCategory != category) {
            ytieEngine?.recordSemanticInteraction(
                screen = tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY,
                action = "filter_changed",
                category = "discovery_category",
                previousValue = prevCategory.name,
                newValue = category.name,
            )
        }
        activeJob?.cancel()
        val defaultGenre = if (category == DiscoveryCategory.GENRES) {
            state.value.selectedGenre ?: DiscoveryDefaults.GENRES.first()
        } else {
            null
        }
        val defaultSeason = if (category == DiscoveryCategory.SEASONAL) {
            state.value.selectedSeason ?: getCurrentSeason()
        } else {
            null
        }
        val defaultYear = if (category == DiscoveryCategory.SEASONAL) {
            state.value.selectedYear ?: Calendar.getInstance().get(Calendar.YEAR)
        } else {
            null
        }
        val defaultStudio = if (category == DiscoveryCategory.STUDIOS) {
            state.value.selectedStudio ?: DiscoveryDefaults.STUDIOS.first()
        } else {
            null
        }

        mutableState.update {
            it.copy(
                selectedCategory = category,
                selectedGenre = defaultGenre,
                selectedSeason = defaultSeason,
                selectedYear = defaultYear,
                selectedStudio = defaultStudio,
                currentPage = 1,
                hasNextPage = true,
                isLoading = true,
                error = null,
                items = emptyList(),
                spotlightHero = null,
            )
        }

        activeJob = modelScope.launch {
            loadCurrentCategoryData(refresh = false)
        }
    }

    fun selectGenre(genre: String) {
        if (state.value.selectedGenre == genre && state.value.items.isNotEmpty()) return
        activeJob?.cancel()
        mutableState.update {
            it.copy(
                selectedGenre = genre,
                currentPage = 1,
                hasNextPage = true,
                isLoading = true,
                error = null,
                items = emptyList(),
            )
        }
        activeJob = modelScope.launch {
            loadGenreData(genre, page = 1)
        }
    }

    fun selectSeason(season: AnimeSeason, year: Int) {
        if (state.value.selectedSeason == season &&
            state.value.selectedYear == year &&
            state.value.items.isNotEmpty()
        ) {
            return
        }
        activeJob?.cancel()
        mutableState.update {
            it.copy(
                selectedSeason = season,
                selectedYear = year,
                currentPage = 1,
                hasNextPage = true,
                isLoading = true,
                error = null,
                items = emptyList(),
            )
        }
        activeJob = modelScope.launch {
            loadSeasonalData(season, year, page = 1)
        }
    }

    fun selectStudio(studio: String) {
        if (state.value.selectedStudio == studio && state.value.items.isNotEmpty()) return
        activeJob?.cancel()
        mutableState.update {
            it.copy(
                selectedStudio = studio,
                currentPage = 1,
                hasNextPage = false,
                isLoading = true,
                error = null,
                items = emptyList(),
            )
        }
        activeJob = modelScope.launch {
            loadStudioData(studio)
        }
    }

    fun loadMore() {
        val current = state.value
        if (current.isLoading || current.isPaginating || !current.hasNextPage) return

        val nextPage = current.currentPage + 1
        mutableState.update { it.copy(isPaginating = true) }

        modelScope.launch {
            try {
                val newItems = when (current.selectedCategory) {
                    DiscoveryCategory.RECOMMENDED -> emptyList()
                    DiscoveryCategory.TRENDING -> candidateCatalogRepository.fetchCuratedCollection(
                        "TRENDING",
                        page = nextPage,
                    )
                    DiscoveryCategory.POPULAR -> candidateCatalogRepository.fetchCuratedCollection(
                        "POPULARITY",
                        page = nextPage,
                    )
                    DiscoveryCategory.GENRES -> {
                        val genre = current.selectedGenre ?: DiscoveryDefaults.GENRES.first()
                        candidateCatalogRepository.fetchGenreCandidates(genre, page = nextPage)
                    }
                    DiscoveryCategory.SEASONAL -> {
                        val season = current.selectedSeason ?: getCurrentSeason()
                        val year = current.selectedYear ?: Calendar.getInstance().get(Calendar.YEAR)
                        candidateCatalogRepository.fetchSeasonalCandidates(season.apiValue, year, page = nextPage)
                    }
                    DiscoveryCategory.STUDIOS -> emptyList()
                    DiscoveryCategory.FRANCHISES -> emptyList()
                }

                mutableState.update {
                    val combined = (it.items + newItems).distinctBy { item -> item.id }
                    it.copy(
                        items = combined,
                        currentPage = nextPage,
                        hasNextPage = newItems.isNotEmpty(),
                        isPaginating = false,
                        totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                    )
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                logcat(LogPriority.WARN, e) { "Discovery loadMore failed" }
                mutableState.update { it.copy(isPaginating = false) }
            }
        }
    }

    fun refresh() {
        mutableState.update { it.copy(isLoading = true, error = null) }
        activeJob?.cancel()
        activeJob = modelScope.launch {
            loadCurrentCategoryData(refresh = true)
        }
    }

    private suspend fun loadCurrentCategoryData(refresh: Boolean) {
        val category = state.value.selectedCategory
        when (category) {
            DiscoveryCategory.RECOMMENDED -> loadRecommendedData(refresh)
            DiscoveryCategory.TRENDING -> loadCuratedData("TRENDING")
            DiscoveryCategory.POPULAR -> loadCuratedData("POPULARITY")
            DiscoveryCategory.GENRES -> {
                val genre = state.value.selectedGenre ?: DiscoveryDefaults.GENRES.first()
                loadGenreData(genre, page = 1)
            }
            DiscoveryCategory.SEASONAL -> {
                val season = state.value.selectedSeason ?: getCurrentSeason()
                val year = state.value.selectedYear ?: Calendar.getInstance().get(Calendar.YEAR)
                loadSeasonalData(season, year, page = 1)
            }
            DiscoveryCategory.STUDIOS -> {
                val studio = state.value.selectedStudio ?: DiscoveryDefaults.STUDIOS.first()
                loadStudioData(studio)
            }
            DiscoveryCategory.FRANCHISES -> loadFranchisesData()
        }
    }

    private suspend fun loadRecommendedData(refresh: Boolean, feedbackOnly: Boolean = false) {
        try {
            if (!feedbackOnly && (candidateCatalogRepository.getCandidatesCount() < 15 || refresh)) {
                val trending = candidateCatalogRepository.fetchCuratedCollection("TRENDING", page = 1, perPage = 25)
                val popular = candidateCatalogRepository.fetchCuratedCollection("POPULARITY", page = 1, perPage = 25)
                candidateCatalogRepository.addCandidates(trending + popular)
            }

            val allCandidates = candidateCatalogRepository.getCandidates()
            val libraryList: List<LibraryAnime> = runSuspendCatching {
                getLibraryAnime.await()
            }.getOrDefault(emptyList())
            val historyList: List<AnimeHistoryWithRelations> = runSuspendCatching {
                getAnimeHistory.subscribe("").first()
            }.getOrDefault(emptyList())
            val feedback = feedbackRepository?.state?.value
            val dismissedIds: Set<String> = if (feedback != null &&
                feedback.account != "guest"
            ) {
                emptySet()
            } else {
                runCatching { recommendationPreferences.dismissedAnimeIds().get() }.getOrDefault(emptySet())
            }
            val localAnimeMap: Map<Long, Anime> = libraryList.associate { it.anime.id to it.anime }

            val coordinated = effectiveTasteRankCoordinator.computeRecommendations(
                candidates = allCandidates,
                library = libraryList,
                history = historyList,
                localAnimeById = localAnimeMap,
                fallbackPool = allCandidates.take(20),
                dismissedAnimeIds = dismissedIds,
                feedback = feedback?.document?.records?.values.orEmpty(),
                remoteModels = feedback?.document?.remoteModels?.filterKeys {
                    it != feedbackRepository?.deviceId
                }?.values.orEmpty(),
                limit = 30,
                context = tachiyomi.domain.tasterank.model.RecommendationContext.PERSONALIZED_DISCOVERY,
            )
            val result = coordinated.result

            coroutineContext.ensureActive()
            if (feedback?.account != feedbackRepository?.state?.value?.account ||
                state.value.selectedCategory != DiscoveryCategory.RECOMMENDED
            ) {
                return
            }
            lastRecommendationAlgoVersion = coordinated.algorithmVersion
            lastRecommendationProfileRevision = coordinated.profileRevision
            lastRecommendationContextName = coordinated.context.name
            lastRecommendationIsPersonalized = result.isPersonalized
            lastRecommendationRequestId = ytieEngine?.recordRecommendationListGenerated(
                isPersonalized = result.isPersonalized,
                itemCount = result.items.size,
                originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY,
                algorithmVersion = coordinated.algorithmVersion,
                profileRevision = coordinated.profileRevision,
                recommendationContext = coordinated.context.name,
            )
            mutableState.update {
                it.copy(
                    isLoading = false,
                    recommendedRail = result.items,
                    isPersonalized = result.isPersonalized,
                    items = result.items,
                    spotlightHero = result.items.firstOrNull(),
                    totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                    hasNextPage = false,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.ERROR, e) { "Failed to compute recommended discovery" }
            mutableState.update {
                it.copy(
                    isLoading = false,
                    error = "Unable to load recommendations. Tap to retry.",
                )
            }
        }
    }

    private suspend fun loadCuratedData(sortType: String) {
        try {
            val results = candidateCatalogRepository.fetchCuratedCollection(sortType, page = 1, perPage = 20)
            mutableState.update {
                it.copy(
                    isLoading = false,
                    items = results,
                    spotlightHero = results.firstOrNull(),
                    hasNextPage = results.isNotEmpty(),
                    totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to load curated collection $sortType" }
            mutableState.update {
                it.copy(
                    isLoading = false,
                    error = "Failed to load ${sortType.lowercase()}. Check connection.",
                )
            }
        }
    }

    private suspend fun loadGenreData(genre: String, page: Int) {
        try {
            val results = candidateCatalogRepository.fetchGenreCandidates(genre, page = page, perPage = 20)
            mutableState.update {
                it.copy(
                    isLoading = false,
                    items = results,
                    spotlightHero = results.firstOrNull(),
                    hasNextPage = results.isNotEmpty(),
                    totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to load genre: $genre" }
            mutableState.update {
                it.copy(
                    isLoading = false,
                    error = "Failed to load $genre anime.",
                )
            }
        }
    }

    private suspend fun loadSeasonalData(season: AnimeSeason, year: Int, page: Int) {
        try {
            val results = candidateCatalogRepository.fetchSeasonalCandidates(
                season = season.apiValue,
                year = year,
                page = page,
                perPage = 20,
            )
            mutableState.update {
                it.copy(
                    isLoading = false,
                    items = results,
                    spotlightHero = results.firstOrNull(),
                    hasNextPage = results.isNotEmpty(),
                    totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to load season $season $year" }
            mutableState.update {
                it.copy(
                    isLoading = false,
                    error = "Failed to load ${season.displayName} $year anime.",
                )
            }
        }
    }

    private suspend fun loadStudioData(studio: String) {
        try {
            var studioItems = candidateCatalogRepository.getStudioCandidates(studio)
            if (studioItems.isEmpty()) {
                val onlineSource = sourceManager.getOnlineSources().firstOrNull()
                if (onlineSource != null) {
                    val searchResult = withContext(ioDispatcher) {
                        runSuspendCatching {
                            onlineSource.getSearchAnime(1, studio, onlineSource.getFilterList())
                        }.onFailure {
                            if (it is LinkageError) {
                                logcat(LogPriority.WARN, it) {
                                    "Online source studio search incompatible for $studio"
                                }
                            }
                        }.getOrNull()
                    }
                    if (searchResult != null) {
                        val mapped = searchResult.animes.map { sAnime ->
                            HomeMediaItem(
                                id = "source_${sAnime.url.trim()}",
                                title = sAnime.title,
                                coverUrl = sAnime.thumbnail_url,
                                bannerUrl = null,
                                description = sAnime.description,
                                score = null,
                                format = "Anime",
                                year = null,
                                status = null,
                                genres = sAnime.genre?.split(",")?.map {
                                    it.trim()
                                }?.filter { it.isNotEmpty() }.orEmpty(),
                                studio = sAnime.author?.takeIf { it.isNotBlank() } ?: studio,
                                sourceId = onlineSource.id,
                            )
                        }
                        candidateCatalogRepository.addCandidates(mapped)
                        studioItems = mapped
                    }
                }
            }

            mutableState.update {
                it.copy(
                    isLoading = false,
                    items = studioItems,
                    spotlightHero = studioItems.firstOrNull(),
                    hasNextPage = false,
                    totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to load studio: $studio" }
            mutableState.update {
                it.copy(
                    isLoading = false,
                    error = "Failed to load anime from $studio.",
                )
            }
        }
    }

    private suspend fun loadFranchisesData() {
        try {
            var candidates = candidateCatalogRepository.getCandidates()
            if (candidates.isEmpty()) {
                val trending = candidateCatalogRepository.fetchCuratedCollection("TRENDING", page = 1, perPage = 30)
                val popular = candidateCatalogRepository.fetchCuratedCollection("POPULARITY", page = 1, perPage = 30)
                candidates = (trending + popular).distinctBy { it.id }
                candidateCatalogRepository.addCandidates(candidates)
            }

            val displayItems = candidates

            mutableState.update {
                it.copy(
                    isLoading = false,
                    items = displayItems,
                    franchiseGroups = displayItems,
                    spotlightHero = displayItems.firstOrNull(),
                    hasNextPage = false,
                    totalCatalogCandidates = candidateCatalogRepository.getCandidatesCount(),
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            logcat(LogPriority.WARN, e) { "Failed to load franchise groups" }
            mutableState.update {
                it.copy(
                    isLoading = false,
                    error = "Failed to organize franchise collections.",
                )
            }
        }
    }

    private fun getCurrentSeason(): AnimeSeason {
        val month = Calendar.getInstance().get(Calendar.MONTH)
        return when (month) {
            11, 0, 1 -> AnimeSeason.WINTER
            2, 3, 4 -> AnimeSeason.SPRING
            5, 6, 7 -> AnimeSeason.SUMMER
            else -> AnimeSeason.FALL
        }
    }

    fun onRecommendationItemDisplayed(item: HomeMediaItem, positionIndex: Int) {
        if (state.value.selectedCategory != DiscoveryCategory.RECOMMENDED) return
        val reqId = lastRecommendationRequestId ?: return
        val resolvedPosition = state.value.items
            .indexOfFirst { it.id == item.id }
            .takeIf { it >= 0 }
            ?: positionIndex
        ytieEngine?.recordRecommendationImpression(
            requestId = reqId,
            item = item,
            positionIndex = resolvedPosition,
            originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY,
            algorithmVersion = lastRecommendationAlgoVersion,
            profileRevision = lastRecommendationProfileRevision,
            recommendationContext = lastRecommendationContextName,
            isPersonalized = lastRecommendationIsPersonalized ?: state.value.isPersonalized,
        )
    }

    fun playOrResolveAnime(
        item: HomeMediaItem,
        context: Context,
        navigator: Navigator,
        resumePlayback: Boolean = true,
    ) {
        if (state.value.selectedCategory == DiscoveryCategory.RECOMMENDED) {
            val pos = state.value.items.indexOfFirst { it.id == item.id }.takeIf { it >= 0 }
            ytieEngine?.recordRecommendationSelected(
                requestId = lastRecommendationRequestId,
                item = item,
                positionIndex = pos,
                originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY,
                algorithmVersion = lastRecommendationAlgoVersion,
                profileRevision = lastRecommendationProfileRevision,
                recommendationContext = lastRecommendationContextName,
                isPersonalized = lastRecommendationIsPersonalized ?: state.value.isPersonalized,
            )
        } else {
            ytieEngine?.recordSemanticInteraction(
                screen = tachiyomi.domain.ytie.model.YtieScreenContext.DISCOVERY,
                action = "anime_opened",
            )
        }
        modelScope.launch {
            try {
                var localId = item.localAnimeId
                if (localId == null) {
                    val library = runSuspendCatching { getLibraryAnime.await() }.getOrDefault(emptyList())
                    val matchingLib = library.firstOrNull {
                        it.anime.title.equals(item.title, ignoreCase = true) ||
                            recommendationEngine.normalizeTitle(it.anime.title) ==
                            recommendationEngine.normalizeTitle(item.title)
                    }
                    localId = matchingLib?.anime?.id
                }

                if (localId != null) {
                    val history = runSuspendCatching { getAnimeHistory.await(localId) }.getOrNull()
                    val lastHistory = history?.maxByOrNull { it.seenAt?.time ?: 0L }
                    if (resumePlayback && lastHistory != null) {
                        val intent = PlayerActivity.newIntent(context, localId, lastHistory.episodeId)
                        context.startActivity(intent)
                        return@launch
                    }
                    navigator.push(AnimeScreen(localId))
                    return@launch
                }

                val confirmedAnilistId = item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull()
                val sourceUrl = item.toSourceUrlOrNull() ?: item.id
                val targetSourceId = item.sourceId ?: LocalAnimeSource.ID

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
                    if (confirmedAnilistId != null && currentId != confirmedAnilistId) {
                        created.withAnilistId(confirmedAnilistId)
                    } else {
                        created
                    }
                }
                currentCoroutineContext().ensureActive()
                navigator.push(AnimeScreen(localAnime.id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "DiscoveryScreenModel failed to open anime: ${item.title}" }
            }
        }
    }

    fun openAnimeDetails(animeId: Long, navigator: Navigator) {
        navigator.push(AnimeScreen(animeId))
    }
}
