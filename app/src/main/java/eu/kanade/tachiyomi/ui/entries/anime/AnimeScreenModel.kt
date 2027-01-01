package eu.kanade.tachiyomi.ui.entries.anime

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Immutable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import aniyomi.core.common.torrent.TorrentPreferences
import aniyomi.core.common.torrent.TorrentServerUtils
import aniyomi.domain.anime.SeasonAnime
import aniyomi.domain.anime.SeasonDisplayMode
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.core.util.addOrRemove
import eu.kanade.core.util.insertSeparators
import eu.kanade.domain.entries.anime.interactor.SetAnimeViewerFlags
import eu.kanade.domain.entries.anime.interactor.SyncRelatedAnimeWithSource
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.downloadedFilter
import eu.kanade.domain.entries.anime.model.seasonDownloadedFilter
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import eu.kanade.domain.items.episode.model.playbackSourceId
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.anime.interactor.AddAnimeTracks
import eu.kanade.domain.track.anime.interactor.RefreshAnimeTracks
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.UnmeteredSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackMutationResult
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackRefreshResult
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRecommendation
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.source.anime.isLocalOrStub
import eu.kanade.tachiyomi.source.anime.isSourceForTorrents
import eu.kanade.tachiyomi.ui.discovery.MoreLikeThisRanker
import eu.kanade.tachiyomi.ui.discovery.RankedRecommendation
import eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker
import eu.kanade.tachiyomi.ui.entries.anime.track.AnimeTrackItem
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.util.AniChartApi
import eu.kanade.tachiyomi.util.episode.getNextUnseen
import eu.kanade.tachiyomi.util.removeCovers
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import logcat.LogPriority
import mihon.domain.source.interactor.UpdateAnimeFromRemote
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.mapAsCheckboxState
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.anime.interactor.GetAnimeCategories
import tachiyomi.domain.category.anime.interactor.SetAnimeCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.anime.interactor.GetAnimeWithEpisodesAndSeasons
import tachiyomi.domain.entries.anime.interactor.GetDuplicateLibraryAnime
import tachiyomi.domain.entries.anime.interactor.GetRelatedAnime
import tachiyomi.domain.entries.anime.interactor.SetAnimeEpisodeFlags
import tachiyomi.domain.entries.anime.interactor.SetAnimeSeasonFlags
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeRelationGroup
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.NoSeasonsException
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.entries.applyFilter
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.interactor.SetAnimeDefaultEpisodeFlags
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.model.NoEpisodesException
import tachiyomi.domain.items.episode.service.calculateEpisodeGap
import tachiyomi.domain.items.episode.service.getEpisodeSort
import tachiyomi.domain.items.season.interactor.SetAnimeDefaultSeasonFlags
import tachiyomi.domain.items.season.service.getSeasonSortComparator
import tachiyomi.domain.items.season.service.seasonSortAlphabetically
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import tachiyomi.source.local.entries.anime.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Calendar
import kotlin.math.floor

class AnimeScreenModel(
    private val context: Context,
    private val lifecycle: Lifecycle,
    private val animeId: Long,
    private val isFromSource: Boolean,
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val trackPreferences: TrackPreferences = Injekt.get(),
    internal val playerPreferences: PlayerPreferences = Injekt.get(),
    internal val gesturePreferences: GesturePreferences = Injekt.get(),
    private val torrentPreferences: TorrentPreferences = Injekt.get(),
    private val sourcePreferences: SourcePreferences = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
    private val trackEpisode: TrackEpisode = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val extensionManager: AnimeExtensionManager = Injekt.get(),
    private val downloadManager: AnimeDownloadManager = Injekt.get(),
    private val downloadCache: AnimeDownloadCache = Injekt.get(),
    private val getAnimeAndEpisodesAndSeasons: GetAnimeWithEpisodesAndSeasons = Injekt.get(),
    private val getDuplicateLibraryAnime: GetDuplicateLibraryAnime = Injekt.get(),
    private val setAnimeEpisodeFlags: SetAnimeEpisodeFlags = Injekt.get(),
    private val setAnimeDefaultEpisodeFlags: SetAnimeDefaultEpisodeFlags = Injekt.get(),
    private val setAnimeSeasonFlags: SetAnimeSeasonFlags = Injekt.get(),
    private val setAnimeDefaultSeasonFlags: SetAnimeDefaultSeasonFlags = Injekt.get(),
    private val getRelatedAnime: GetRelatedAnime = Injekt.get(),
    private val syncRelatedAnimeWithSource: SyncRelatedAnimeWithSource = Injekt.get(),
    private val setSeenStatus: SetSeenStatus = Injekt.get(),
    private val updateEpisode: UpdateEpisode = Injekt.get(),
    private val updateAnime: UpdateAnime = Injekt.get(),
    private val getCategories: GetAnimeCategories = Injekt.get(),
    private val getTracks: GetAnimeTracks = Injekt.get(),
    private val insertTrack: InsertAnimeTrack = Injekt.get(),
    private val addTracks: AddAnimeTracks = Injekt.get(),
    private val setAnimeCategories: SetAnimeCategories = Injekt.get(),
    private val animeRepository: AnimeRepository = Injekt.get(),
    private val getEpisodesByAnimeId: GetEpisodesByAnimeId = Injekt.get(),
    private val updateAnimeFromRemote: UpdateAnimeFromRemote = Injekt.get(),
    private val torrentServerUtils: TorrentServerUtils = Injekt.get(),
    internal val setAnimeViewerFlags: SetAnimeViewerFlags = Injekt.get(),
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    internal val anilistCoordinator: AnilistDetailsCoordinator = AnilistDetailsCoordinator(
        anilistMetadataService = anilistMetadataService,
        updateAnime = updateAnime,
    ),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    val snackbarHostState: SnackbarHostState = SnackbarHostState(),
    private val ytieEngine: eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>()
    }.getOrNull(),
    private val ytieEventRepository: tachiyomi.domain.ytie.repository.YtieEventRepository? = runCatching {
        Injekt.get<tachiyomi.domain.ytie.repository.YtieEventRepository>()
    }.getOrNull(),
    private val ytiePreferences: eu.kanade.tachiyomi.data.ytie.YtiePreferences? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.ytie.YtiePreferences>()
    }.getOrNull(),
    private val basePreferences: eu.kanade.domain.base.BasePreferences? = runCatching {
        Injekt.get<eu.kanade.domain.base.BasePreferences>()
    }.getOrNull(),
) : StateScreenModel<AnimeScreenModel.State>(State.Loading) {

    @Volatile
    private var detailsVisitSessionId: String? = null

    private val successState: State.Success?
        get() = state.value as? State.Success

    val anime: Anime?
        get() = successState?.anime

    val source: AnimeSource?
        get() = successState?.source

    private val isFavorited: Boolean
        get() = anime?.favorite ?: false

    private val processedEpisodes: List<EpisodeList.Item>?
        get() = successState?.processedEpisodes

    val episodeSwipeStartAction = libraryPreferences.swipeEpisodeEndAction().get()
    val episodeSwipeEndAction = libraryPreferences.swipeEpisodeStartAction().get()
    var autoTrackState = trackPreferences.autoUpdateTrackOnMarkRead().get()

    val showNextEpisodeAirTime = trackPreferences.showNextEpisodeAiringTime().get()
    val alwaysUseExternalPlayer = playerPreferences.alwaysUseExternalPlayer().get()

    val relatedAnimeDisplayMode = sourcePreferences.sourceDisplayMode().get()

    val isUpdateIntervalEnabled =
        LibraryPreferences.ENTRY_OUTSIDE_RELEASE_PERIOD in libraryPreferences.autoUpdateItemRestrictions().get()

    private val selectedPositions: Array<Int> = arrayOf(-1, -1) // first and last selected index in list
    private val selectedEpisodeIds: HashSet<Long> = HashSet()

    internal var isFromChangeCategory: Boolean = false

    internal val autoOpenTrack: Boolean
        get() = successState?.hasLoggedInTrackers == true && trackPreferences.trackOnAddingToLibrary().get()

    /**
     * Helper function to update the UI state only if it's currently in success state
     */
    private inline fun updateSuccessState(func: (State.Success) -> State.Success) {
        mutableState.update {
            when (it) {
                State.Loading -> it
                is State.Success -> func(it)
            }
        }
    }

    private val currentAnimeId = MutableStateFlow(animeId)

    init {
        screenModelScope.launch(ioDispatcher) {
            currentAnimeId
                .flatMapLatest { id ->
                    getAnimeAndEpisodesAndSeasons.subscribe(id).distinctUntilChanged()
                }
                .flowWithLifecycle(lifecycle)
                .collectLatest { (anime, episodes, seasons) ->
                    updateSuccessState {
                        if (anime.id == currentAnimeId.value && anime.id == it.anime.id) {
                            it.copy(
                                anime = anime,
                                episodes = episodes.toEpisodeListItems(anime),
                                seasons = seasons.toAnimeSeasonItems(),
                            )
                        } else {
                            it
                        }
                    }
                }
        }

        screenModelScope.launch(ioDispatcher) {
            val anime = getAnimeAndEpisodesAndSeasons.awaitAnime(animeId)
            val source = sourceManager.getOrStub(anime.source)

            val episodes = if (anime.fetchType == FetchType.Seasons) {
                emptyList()
            } else {
                getAnimeAndEpisodesAndSeasons.awaitEpisodes(animeId)
                    .toEpisodeListItems(anime)
            }

            val seasons = if (anime.fetchType == FetchType.Episodes) {
                emptyList()
            } else {
                getAnimeAndEpisodesAndSeasons.awaitSeasons(animeId)
                    .toAnimeSeasonItems()
            }

            if (!anime.favorite) {
                setAnimeDefaultEpisodeFlags.await(anime)
                setAnimeDefaultSeasonFlags.await(anime)
            }

            val needRefreshInfo = !anime.initialized
            val needRefreshEpisode = episodes.isEmpty() && anime.fetchType == FetchType.Episodes
            val needRefreshSeason = seasons.isEmpty() && anime.fetchType == FetchType.Seasons

            // Show what we have earlier
            mutableState.update {
                State.Success(
                    anime = anime,
                    source = source,
                    isFromSource = isFromSource,
                    episodes = episodes,
                    seasons = seasons,
                    isRefreshingData = needRefreshInfo || needRefreshEpisode || needRefreshSeason,
                    dialog = null,
                )
            }
            if (detailsVisitSessionId == null) {
                detailsVisitSessionId = ytieEngine?.startDetailsVisit(
                    anime = anime,
                    navigationOrigin = if (isFromSource) "source_or_catalog" else "library_or_direct",
                )
            }
            // Start observe tracking since it only needs animeId
            observeTrackers()

            observeRelatedAnime()
            syncRelatedAnime()

            fetchAnilistMetadata(anime)
            observeAvailableExtensionSources(anime)

            if (source is LocalAnimeSource && (needRefreshInfo || needRefreshEpisode || needRefreshSeason)) {
                fetchAllFromSource(
                    manualFetch = false,
                    fetchDetails = needRefreshInfo,
                    fetchEpisodes = needRefreshEpisode,
                    fetchSeasons = needRefreshSeason,
                )
            }
            updateSuccessState { it.copy(isRefreshingData = false) }
        }
    }

    private fun observeAvailableExtensionSources(anime: Anime) {
        observeSourcesJob?.cancel()
        observeSourcesJob = screenModelScope.launch(ioDispatcher) {
            combine(
                extensionManager.installedExtensionsFlow,
                sourcePreferences.disabledAnimeSources().changes(),
            ) { installed, disabledSet ->
                val sources = installed.flatMap { ext ->
                    if (!AnimeExtensionLoader.supportsLibraryVersion(ext.libVersion)) {
                        emptyList()
                    } else {
                        ext.sources.filter { source ->
                            source.id.toString() !in disabledSet && !source.isLocalOrStub()
                        }
                    }
                }.distinctBy { it.id }
                Triple(installed, disabledSet, sources)
            }.collectLatest { (installed, disabledSet, sources) ->
                val latestAnime = runCatching {
                    getAnimeAndEpisodesAndSeasons.awaitAnime(anime.id)
                }.getOrDefault(anime)
                val savedSourceId = getSavedSelectedSourceId(latestAnime)
                val manualOverrideId = savedSourceId?.takeIf { id -> sources.any { it.id == id } }
                val existingFallbackId = if (
                    latestAnime.source != LocalAnimeSource.ID &&
                    sources.any { it.id == latestAnime.source }
                ) {
                    latestAnime.source
                } else {
                    null
                }

                if (manualOverrideId != null) {
                    adaptiveSourceJob?.cancel()
                    manualSelectionLocked = true
                    updateSuccessState { success ->
                        success.copy(
                            availableExtensionSources = sources,
                            selectedSourceId = manualOverrideId,
                            isAutoSelectedSource = false,
                        )
                    }
                    val state = successState ?: return@collectLatest
                    val needsProviderSync = manualOverrideId != state.anime.source &&
                        state.anime.memo.containsKey("yakusoku.provider_url_$manualOverrideId") &&
                        state.episodes.none { it.episode.playbackSourceId(state.anime.source) == manualOverrideId }
                    if (state.episodes.isEmpty() || needsProviderSync) {
                        applySelectedSource(
                            sourceId = manualOverrideId,
                            candidateUrl = null,
                            persistManualSelection = false,
                            emitYtieChange = false,
                        )
                    }
                    return@collectLatest
                }

                val currentState = successState ?: return@collectLatest
                val currentSelectedStillValid = currentState.selectedSourceId?.let { cur ->
                    sources.any { it.id == cur }
                } == true

                if (manualSelectionLocked && currentSelectedStillValid) {
                    updateSuccessState { it.copy(availableExtensionSources = sources) }
                    return@collectLatest
                }

                val sourceIds = sources.map { it.id }.toSet()
                val hasLocalEpisodesOnDisk = latestAnime.source == LocalAnimeSource.ID &&
                    currentState.episodes.any { it.episode.playbackSourceId(latestAnime.source) == LocalAnimeSource.ID }

                val autoSelectAllowed = !manualSelectionLocked &&
                    !(isFromSource && existingFallbackId != null) &&
                    !hasLocalEpisodesOnDisk &&
                    isAdaptiveAutoSelectEnabled() &&
                    sources.isNotEmpty()

                if (autoSelectAllowed) {
                    if (lastAdaptiveSelectionKey == sourceIds && currentSelectedStillValid) {
                        updateSuccessState { it.copy(availableExtensionSources = sources) }
                        return@collectLatest
                    }
                    lastAdaptiveSelectionKey = sourceIds
                    updateSuccessState { success ->
                        success.copy(
                            availableExtensionSources = sources,
                            selectedSourceId =
                            if (currentSelectedStillValid) success.selectedSourceId else existingFallbackId,
                        )
                    }
                    startAdaptiveSourceSelection(
                        anime = latestAnime,
                        installed = installed,
                        disabledSet = disabledSet,
                        eligibleFallbackSources = sources,
                        fallbackSourceId = existingFallbackId,
                    )
                } else {
                    updateSuccessState { success ->
                        success.copy(
                            availableExtensionSources = sources,
                            selectedSourceId = existingFallbackId,
                            isAutoSelectedSource = false,
                        )
                    }
                    val state = successState ?: return@collectLatest
                    val needsProviderSync = existingFallbackId != null &&
                        existingFallbackId != state.anime.source &&
                        state.anime.memo.containsKey("yakusoku.provider_url_$existingFallbackId") &&
                        state.episodes.none { it.episode.playbackSourceId(state.anime.source) == existingFallbackId }
                    if (existingFallbackId != null && (state.episodes.isEmpty() || needsProviderSync)) {
                        applySelectedSource(
                            sourceId = existingFallbackId,
                            candidateUrl = null,
                            persistManualSelection = false,
                            emitYtieChange = false,
                        )
                    }
                }
            }
        }
    }

    private fun isAdaptiveAutoSelectEnabled(): Boolean {
        val autoSelect = runCatching { sourcePreferences.autoSelectPreferredAnimeSource().get() }.getOrDefault(false)
        if (!autoSelect) return false
        return !runCatching { basePreferences?.incognitoMode()?.get() == true }.getOrDefault(false)
    }

    private var episodeLoadJob: Job? = null
    private var adaptiveSourceJob: Job? = null
    private var observeSourcesJob: Job? = null
    private var sourceOperation = 0L

    @Volatile
    private var manualSelectionLocked = false

    @Volatile
    private var lastAdaptiveSelectionKey: Set<Long>? = null
    private val sourceMemoMutex = Mutex()

    @Synchronized
    private fun updateSourceOperation(operation: Long, update: (State.Success) -> State.Success) {
        if (operation == sourceOperation) updateSuccessState(update)
    }

    @Synchronized
    private fun isCurrentSourceOperation(operation: Long) = operation == sourceOperation

    fun selectSource(sourceId: Long?) {
        manualSelectionLocked = true
        adaptiveSourceJob?.cancel()
        applySelectedSource(
            sourceId = sourceId,
            candidateUrl = null,
            persistManualSelection = true,
            emitYtieChange = true,
        )
    }

    @Synchronized
    private fun applySelectedSource(
        sourceId: Long?,
        candidateUrl: String?,
        persistManualSelection: Boolean,
        emitYtieChange: Boolean,
    ) {
        val state = successState ?: return
        if (emitYtieChange && state.selectedSourceId != sourceId) {
            ytieEngine?.markDetailsSourceChanged(detailsVisitSessionId, state.anime, state.selectedSourceId, sourceId)
        }
        val operation = ++sourceOperation
        episodeLoadJob?.cancel()

        if (persistManualSelection) {
            screenModelScope.launch(ioDispatcher) {
                sourceMemoMutex.withLock {
                    if (isCurrentSourceOperation(operation)) {
                        saveSelectedSourceId(getAnimeAndEpisodesAndSeasons.awaitAnime(state.anime.id), sourceId)
                    }
                }
            }
        }

        if (sourceId == null) {
            updateSuccessState {
                it.copy(
                    selectedSourceId = null,
                    isAutoSelectedSource = false,
                    episodes = emptyList(),
                    isEpisodesLoading = false,
                    episodesError = null,
                    providerCandidates = null,
                    matchingStatus = MatchingStatus.Idle,
                )
            }
            return
        }

        val selectedSource = state.availableExtensionSources.find { it.id == sourceId }
            ?: sourceManager.get(sourceId)
            ?: run {
                updateSuccessState {
                    it.copy(
                        isEpisodesLoading = false,
                        providerCandidates = null,
                        matchingStatus = MatchingStatus.Failed,
                        episodesError = "Source unavailable.",
                    )
                }
                return
            }

        val providerUrlKey = "yakusoku.provider_url_$sourceId"
        val mappedUrl = candidateUrl ?: state.anime.memo[providerUrlKey]?.jsonPrimitive?.content

        updateSuccessState {
            it.copy(
                selectedSourceId = sourceId,
                isAutoSelectedSource = false,
                source = selectedSource,
                isEpisodesLoading = true,
                episodesError = null,
                providerCandidates = null,
                matchingStatus = if (mappedUrl != null) MatchingStatus.LoadingEpisodes else MatchingStatus.Searching,
            )
        }

        episodeLoadJob = screenModelScope.launch(ioDispatcher) {
            try {
                val anime = state.anime
                if (candidateUrl != null) {
                    try {
                        saveProviderMapping(anime.id, providerUrlKey, candidateUrl, operation)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logcat(LogPriority.ERROR, e) { "Failed to persist chosen candidate mapping" }
                    }
                    coroutineContext.ensureActive()
                }

                val resolvedAnimeUrl = if (mappedUrl != null) {
                    mappedUrl
                } else {
                    val aliases = buildList {
                        add(anime.title)
                        state.anilistMedia?.preferredTitle?.let { add(it) }
                        state.anilistMedia?.englishTitle?.let { add(it) }
                        state.anilistMedia?.romajiTitle?.let { add(it) }
                        state.anilistMedia?.nativeTitle?.let { add(it) }
                        state.anilistMedia?.synonyms?.let { addAll(it) }
                    }.filter { it.isNotBlank() }.distinct()

                    val searchResult: List<SAnime> = if (selectedSource is AnimeHttpSource) {
                        withContext(ioDispatcher) {
                            selectedSource.getSearchAnime(1, anime.title, selectedSource.getFilterList()).animes
                        }
                    } else {
                        emptyList()
                    }

                    coroutineContext.ensureActive()

                    updateSourceOperation(operation) { it.copy(matchingStatus = MatchingStatus.Comparing) }

                    updateSourceOperation(operation) { it.copy(matchingStatus = MatchingStatus.Verifying) }

                    val matched = tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity.matchProvider(
                        searchResult,
                        anime.getAnilistId(),
                        aliases,
                    )

                    if (matched != null) {
                        try {
                            saveProviderMapping(anime.id, providerUrlKey, matched.url, operation)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logcat(LogPriority.ERROR, e) { "Failed to persist provider URL mapping" }
                        }
                        coroutineContext.ensureActive()
                        updateSourceOperation(operation) { it.copy(matchingStatus = MatchingStatus.Matched) }
                        updateSourceOperation(operation) { it.copy(matchingStatus = MatchingStatus.LoadingEpisodes) }
                        matched.url
                    } else {
                        updateSourceOperation(operation) {
                            it.copy(
                                isEpisodesLoading = false,
                                episodesError =
                                "No unambiguous provider identity found for ${anime.title}. Matching failed " +
                                    "safely.",
                                matchingStatus = MatchingStatus.Failed,
                            )
                        }
                        return@launch
                    }
                }

                val freshEpisodes = sourceMemoMutex.withLock {
                    coroutineContext.ensureActive()
                    val targetAnime = getAnimeAndEpisodesAndSeasons.awaitAnime(anime.id).copy(url = resolvedAnimeUrl)
                    updateAnimeFromRemote.awaitEpisodesUpdate(
                        source = selectedSource,
                        anime = targetAnime,
                        fetchDetails = false,
                        fetchEpisodes = true,
                        manualFetch = true,
                    ).getOrThrow()
                    coroutineContext.ensureActive()
                    getAnimeAndEpisodesAndSeasons.awaitEpisodes(anime.id).toEpisodeListItems(anime)
                }

                coroutineContext.ensureActive()
                if (persistManualSelection && freshEpisodes.isNotEmpty()) {
                    val isIncognito = runCatching {
                        basePreferences?.incognitoMode()?.get() == true
                    }.getOrDefault(false)
                    if (!isIncognito && sourceId != 0L && sourceId != -1L && sourceId != LocalAnimeSource.ID) {
                        sourcePreferences.lastUsedAnimeSource().set(sourceId)
                        sourcePreferences.recordAnimeSourceSelection(sourceId)
                    }
                }
                updateSourceOperation(operation) {
                    it.copy(
                        source = selectedSource,
                        isAutoSelectedSource = false,
                        episodes = freshEpisodes,
                        isEpisodesLoading = false,
                        episodesError = if (freshEpisodes.isEmpty()) "No episodes found in this source." else null,
                        matchingStatus = if (freshEpisodes.isEmpty()) MatchingStatus.Failed else MatchingStatus.Idle,
                    )
                }
            } catch (e: CancellationException) {
                updateSourceOperation(operation) {
                    it.copy(isEpisodesLoading = false, providerCandidates = null, matchingStatus = MatchingStatus.Idle)
                }
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to load episodes for source $sourceId" }
                updateSourceOperation(operation) {
                    it.copy(
                        isEpisodesLoading = false,
                        episodesError = "Failed to load episodes: ${e.message}",
                        matchingStatus = MatchingStatus.Failed,
                    )
                }
            }
        }
    }

    private fun buildAliases(anime: Anime): List<String> {
        val state = successState
        return buildList {
            add(anime.title)
            state?.anilistMedia?.preferredTitle?.let { add(it) }
            state?.anilistMedia?.englishTitle?.let { add(it) }
            state?.anilistMedia?.romajiTitle?.let { add(it) }
            state?.anilistMedia?.nativeTitle?.let { add(it) }
            state?.anilistMedia?.synonyms?.let { addAll(it) }
        }.filter { it.isNotBlank() }.distinct()
    }

    private fun startAdaptiveSourceSelection(
        anime: Anime,
        installed: List<AnimeExtension.Installed>,
        disabledSet: Set<String>,
        eligibleFallbackSources: List<AnimeSource>,
        fallbackSourceId: Long?,
    ) {
        adaptiveSourceJob?.cancel()
        val repo = ytieEventRepository
        val operation = synchronized(this) { ++sourceOperation }

        adaptiveSourceJob = screenModelScope.launch(ioDispatcher) {
            try {
                val useYtieStats = repo != null &&
                    runCatching { ytiePreferences?.enabled()?.get() != false }.getOrDefault(false)
                val sessionStats = if (useYtieStats) {
                    withContext(ioDispatcher) {
                        runCatching { repo.getSuccessfulSourceUsageStats() }.getOrDefault(emptyList())
                    }
                } else {
                    emptyList()
                }
                val manualStats = runCatching { sourcePreferences.getAnimeSourceSelectionStats() }
                    .getOrDefault(emptyMap())
                val usageStats = AdaptiveSourceRanker.mergeUsageStats(sessionStats, manualStats)
                val fallbackLastUsed = runCatching {
                    sourcePreferences.lastUsedAnimeSource().get().takeIf { it != -1L }
                }.getOrNull()
                coroutineContext.ensureActive()
                if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch

                val enabledLanguages =
                    runCatching { sourcePreferences.enabledLanguages().get() }.getOrDefault(emptySet())
                val showNsfw = runCatching { sourcePreferences.showNsfwSource().get() }.getOrDefault(true)
                val ranked = AdaptiveSourceSelector.rankCandidates(
                    installedExtensions = installed,
                    usageStats = usageStats,
                    disabledSources = disabledSet,
                    enabledLanguages = enabledLanguages,
                    showNsfwSource = showNsfw,
                    fallbackLastUsedSourceId = fallbackLastUsed,
                )

                val currentAnime = runCatching {
                    getAnimeAndEpisodesAndSeasons.awaitAnime(anime.id)
                }.getOrDefault(anime)
                if (getSavedSelectedSourceId(currentAnime) != null ||
                    manualSelectionLocked ||
                    !isCurrentSourceOperation(operation)
                ) {
                    return@launch
                }

                if (ranked.isEmpty()) {
                    applyFallbackSourceIfNeeded(currentAnime, fallbackSourceId, operation)
                    return@launch
                }

                val aliases = buildAliases(currentAnime)
                for (candidate in ranked.take(MAX_ADAPTIVE_SOURCE_ATTEMPTS)) {
                    coroutineContext.ensureActive()
                    if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch
                    if (eligibleFallbackSources.none { it.id == candidate.source.id }) continue

                    val resolvedUrl = resolveCandidateUrlForAutoSelect(
                        anime = currentAnime,
                        candidateSource = candidate.source,
                        aliases = aliases,
                        operation = operation,
                    ) ?: continue

                    coroutineContext.ensureActive()
                    if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch

                    val loadedEpisodes = tryLoadEpisodesForAutoSelect(
                        anime = currentAnime,
                        candidateSource = candidate.source,
                        resolvedAnimeUrl = resolvedUrl,
                    )
                    coroutineContext.ensureActive()
                    if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch

                    if (!loadedEpisodes.isNullOrEmpty()) {
                        updateSourceOperation(operation) {
                            it.copy(
                                selectedSourceId = candidate.source.id,
                                isAutoSelectedSource = true,
                                source = candidate.source,
                                episodes = loadedEpisodes,
                                isEpisodesLoading = false,
                                episodesError = null,
                                providerCandidates = null,
                                matchingStatus = MatchingStatus.Idle,
                            )
                        }
                        return@launch
                    }
                }

                if (!manualSelectionLocked && isCurrentSourceOperation(operation)) {
                    applyFallbackSourceIfNeeded(currentAnime, fallbackSourceId, operation)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Adaptive source selection failed; using fallback" }
                if (!manualSelectionLocked && isCurrentSourceOperation(operation)) {
                    applyFallbackSourceIfNeeded(anime, fallbackSourceId, operation)
                }
            }
        }
    }

    private suspend fun resolveCandidateUrlForAutoSelect(
        anime: Anime,
        candidateSource: AnimeSource,
        aliases: List<String>,
        operation: Long,
    ): String? {
        val latest = runCatching { getAnimeAndEpisodesAndSeasons.awaitAnime(anime.id) }.getOrDefault(anime)
        val providerUrlKey = "yakusoku.provider_url_${candidateSource.id}"
        val cached = latest.memo[providerUrlKey]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        if (cached != null) return cached
        if (candidateSource !is AnimeHttpSource) return null

        val searchResult = try {
            withTimeoutOrNull(ADAPTIVE_SEARCH_TIMEOUT_MS) {
                withContext(ioDispatcher) {
                    candidateSource.getSearchAnime(1, latest.title, candidateSource.getFilterList()).animes
                }
            } ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Adaptive search failed for source ${candidateSource.id}" }
            return null
        }

        if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return null
        val matched = tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity.matchProvider(
            candidates = searchResult,
            targetAnilistId = latest.getAnilistId(),
            aliases = aliases,
        ) ?: return null

        if (matched.url.isBlank() || manualSelectionLocked || !isCurrentSourceOperation(operation)) return null
        try {
            saveProviderMapping(latest.id, providerUrlKey, matched.url, operation)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed caching adaptive provider URL" }
        }
        return matched.url
    }

    private suspend fun tryLoadEpisodesForAutoSelect(
        anime: Anime,
        candidateSource: AnimeSource,
        resolvedAnimeUrl: String,
    ): List<EpisodeList.Item>? {
        val currentEpisodes = successState?.episodes.orEmpty()
        return try {
            sourceMemoMutex.withLock {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val targetAnime = getAnimeAndEpisodesAndSeasons.awaitAnime(anime.id).copy(url = resolvedAnimeUrl)
                val result = withTimeoutOrNull(ADAPTIVE_EPISODE_LOAD_TIMEOUT_MS) {
                    updateAnimeFromRemote.awaitEpisodesUpdate(
                        source = candidateSource,
                        anime = targetAnime,
                        fetchDetails = false,
                        fetchEpisodes = true,
                        manualFetch = true,
                    )
                }
                if (result == null || result.isFailure) {
                    val cachedForSource = currentEpisodes.filter {
                        it.episode.playbackSourceId(anime.source) == candidateSource.id
                    }
                    return@withLock cachedForSource.takeIf { it.isNotEmpty() }
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                getAnimeAndEpisodesAndSeasons.awaitEpisodes(anime.id).toEpisodeListItems(anime)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Adaptive episode load failed for source ${candidateSource.id}" }
            currentEpisodes.filter { it.episode.playbackSourceId(anime.source) == candidateSource.id }
                .takeIf { it.isNotEmpty() }
        }
    }

    private fun applyFallbackSourceIfNeeded(anime: Anime, fallbackSourceId: Long?, operation: Long) {
        if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return
        val state = successState ?: return
        if (fallbackSourceId == null) {
            updateSourceOperation(operation) {
                it.copy(
                    selectedSourceId = null,
                    isAutoSelectedSource = false,
                    isEpisodesLoading = false,
                    providerCandidates = null,
                    matchingStatus = MatchingStatus.Idle,
                )
            }
            return
        }
        val needsSync = state.episodes.isEmpty() ||
            (
                fallbackSourceId != state.anime.source &&
                    anime.memo.containsKey("yakusoku.provider_url_$fallbackSourceId") &&
                    state.episodes.none { it.episode.playbackSourceId(state.anime.source) == fallbackSourceId }
                )
        if (needsSync) {
            applySelectedSource(
                sourceId = fallbackSourceId,
                candidateUrl = null,
                persistManualSelection = false,
                emitYtieChange = false,
            )
        } else {
            val fallbackSource = state.availableExtensionSources.find { it.id == fallbackSourceId }
                ?: sourceManager.get(fallbackSourceId)
            updateSourceOperation(operation) {
                it.copy(
                    selectedSourceId = fallbackSourceId,
                    isAutoSelectedSource = false,
                    source = fallbackSource ?: it.source,
                    isEpisodesLoading = false,
                    providerCandidates = null,
                    matchingStatus = MatchingStatus.Idle,
                )
            }
        }
    }

    @Synchronized
    fun selectProviderCandidate(candidate: SAnime) {
        val sourceId = successState?.selectedSourceId ?: return
        manualSelectionLocked = true
        adaptiveSourceJob?.cancel()
        applySelectedSource(
            sourceId = sourceId,
            candidateUrl = candidate.url,
            persistManualSelection = true,
            emitYtieChange = true,
        )
    }

    fun selectTab(tabIndex: Int) {
        updateSuccessState { it.copy(selectedTab = tabIndex) }
    }

    private suspend fun saveProviderMapping(animeId: Long, key: String, url: String, operation: Long) {
        sourceMemoMutex.withLock {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!isCurrentSourceOperation(operation)) throw CancellationException("Source selection replaced")
            val memo = getAnimeAndEpisodesAndSeasons.awaitAnime(animeId).memo.toMutableMap()
            memo[key] = kotlinx.serialization.json.JsonPrimitive(url)
            updateAnime.await(AnimeUpdate(id = animeId, memo = kotlinx.serialization.json.JsonObject(memo)))
        }
    }

    private fun getSavedSelectedSourceId(anime: Anime): Long? {
        return anime.memo["yakusoku.selected_source_id"]?.jsonPrimitive?.content?.toLongOrNull()
    }

    private suspend fun saveSelectedSourceId(anime: Anime, sourceId: Long?) {
        val currentMemoMap = anime.memo.toMutableMap()
        if (sourceId != null) {
            currentMemoMap["yakusoku.selected_source_id"] =
                kotlinx.serialization.json.JsonPrimitive(sourceId.toString())
        } else {
            currentMemoMap.remove("yakusoku.selected_source_id")
        }
        val newMemo = kotlinx.serialization.json.JsonObject(currentMemoMap)
        if (newMemo != anime.memo) {
            try {
                updateAnime.await(AnimeUpdate(id = anime.id, memo = newMemo))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to persist selected source ID" }
            }
        }
    }

    fun fetchAllFromSource(manualFetch: Boolean = true) {
        val state = successState ?: return
        val selectedSourceId = state.selectedSourceId
        if (selectedSourceId != null && selectedSourceId != state.anime.source) {
            selectSource(selectedSourceId)
            return
        }
        screenModelScope.launch {
            updateSuccessState { it.copy(isRefreshingData = true) }
            fetchAllFromSource(
                manualFetch = manualFetch,
                fetchDetails = true,
                fetchEpisodes = true,
                fetchSeasons = true,
            )
            updateSuccessState { it.copy(isRefreshingData = false) }
            successState?.let { updateAiringTime(it.anime, it.trackItems, manualFetch) }
            successState?.let { fetchAnilistMetadata(it.anime, force = manualFetch) }
        }
    }

    private suspend fun fetchAllFromSource(
        manualFetch: Boolean,
        fetchDetails: Boolean,
        fetchEpisodes: Boolean,
        fetchSeasons: Boolean,
    ) {
        val state = successState ?: return

        startTorrentServer(state.source)

        if (fetchDetails) {
            syncRelatedAnime(forceRefresh = true)
        }

        try {
            withUIContext {
                when (state.anime.fetchType) {
                    FetchType.Episodes -> {
                        updateAnimeFromRemote.awaitEpisodesUpdate(
                            source = state.source,
                            anime = state.anime,
                            fetchDetails = fetchDetails,
                            fetchEpisodes = fetchEpisodes,
                            manualFetch = manualFetch,
                        )
                            .getOrThrow()
                    }
                    FetchType.Seasons -> {
                        val update = updateAnimeFromRemote.awaitSeasonsUpdate(
                            source = state.source,
                            anime = state.anime,
                            fetchDetails = fetchDetails,
                            fetchSeasons = fetchSeasons,
                            manualFetch = manualFetch,
                        )
                            .getOrThrow()

                        if (libraryPreferences.updateSeasonOnRefresh().get()) {
                            fetchEpisodesFromSeasons(update.newSeasons, manualFetch)
                        }
                    }
                }
            }
        } catch (_: CancellationException) {
            // ignore
        } catch (e: Exception) {
            val message = when (e) {
                is NoEpisodesException -> {
                    if (!manualFetch) return
                    context.stringResource(AYMR.strings.no_episodes_error)
                }
                is NoSeasonsException -> {
                    if (!manualFetch) return
                    context.stringResource(AYMR.strings.no_seasons_error)
                }
                else -> {
                    logcat(LogPriority.ERROR, e)
                    with(context) { e.formattedMessage }
                }
            }

            screenModelScope.launch {
                val actionLabel = if (e !is NoEpisodesException && e !is NoSeasonsException) {
                    context.stringResource(MR.strings.action_retry)
                } else {
                    null
                }
                val result = snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel = actionLabel,
                    withDismissAction = true,
                )
                if (result == SnackbarResult.ActionPerformed) {
                    fetchAllFromSource(manualFetch = true)
                }
            }
        }
    }

    // Anime info - start

    fun toggleFavorite() {
        toggleFavorite(onRemoved = {})
    }

    /**
     * Update favorite status of anime, (removes / adds) anime (to / from) library.
     */
    fun toggleFavorite(
        onRemoved: () -> Unit,
        checkDuplicate: Boolean = true,
    ) {
        val state = successState ?: return
        screenModelScope.launchIO {
            val anime = state.anime

            if (isFavorited) {
                // Remove from library
                if (updateAnime.awaitUpdateFavorite(anime.id, false)) {
                    ytieEngine?.markDetailsLibraryChanged(detailsVisitSessionId)
                    ytieEngine?.recordLibraryChange(anime, added = false)
                    // Remove covers and update last modified in db
                    if (anime.removeCovers() != anime) {
                        updateAnime.awaitUpdateCoverLastModified(anime.id)
                    }
                    withUIContext { onRemoved() }
                }
            } else {
                // Add to library
                // First, check if duplicate exists if callback is provided
                if (checkDuplicate) {
                    val duplicate = getDuplicateLibraryAnime.await(anime).getOrNull(0)
                    if (duplicate != null) {
                        updateSuccessState {
                            it.copy(
                                dialog = Dialog.DuplicateAnime(anime, duplicate),
                            )
                        }
                        return@launchIO
                    }
                }

                // Now check if user previously set categories, when available
                val categories = getCategories()
                val defaultCategoryId = libraryPreferences.defaultAnimeCategory().get().toLong()
                val defaultCategory = categories.find { it.id == defaultCategoryId }
                when {
                    // Default category set
                    defaultCategory != null -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launchIO
                        moveAnimeToCategory(defaultCategory)
                        ytieEngine?.markDetailsLibraryChanged(detailsVisitSessionId)
                        ytieEngine?.recordLibraryChange(anime, added = true, categories = listOf(defaultCategory.name))
                    }

                    // Automatic 'Default' or no categories
                    defaultCategoryId == 0L || categories.isEmpty() -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launchIO
                        moveAnimeToCategory(null)
                        ytieEngine?.markDetailsLibraryChanged(detailsVisitSessionId)
                        ytieEngine?.recordLibraryChange(anime, added = true)
                    }

                    // Choose a category
                    else -> {
                        isFromChangeCategory = true
                        showChangeCategoryDialog()
                    }
                }

                // Finally match with enhanced tracking when available
                addTracks.bindEnhancedTrackers(anime, state.source)
                if (autoOpenTrack) {
                    showTrackDialog()
                }
            }
        }
    }

    fun showChangeCategoryDialog() {
        val anime = successState?.anime ?: return
        screenModelScope.launch {
            val categories = getCategories()
            val selection = getAnimeCategoryIds(anime)
            updateSuccessState { successState ->
                successState.copy(
                    dialog = Dialog.ChangeCategory(
                        anime = anime,
                        initialSelection = categories.mapAsCheckboxState { it.id in selection }.toImmutableList(),
                    ),
                )
            }
        }
    }

    fun showSetAnimeFetchIntervalDialog() {
        val anime = successState?.anime ?: return
        updateSuccessState {
            it.copy(dialog = Dialog.SetAnimeFetchInterval(anime))
        }
    }

    fun setFetchInterval(anime: Anime, interval: Int) {
        screenModelScope.launchIO {
            if (
                updateAnime.awaitUpdateFetchInterval(
                    // Custom intervals are negative
                    anime.copy(fetchInterval = -interval),
                )
            ) {
                val updatedAnime = animeRepository.getAnimeById(anime.id)
                updateSuccessState { it.copy(anime = updatedAnime) }
            }
        }
    }

    private fun hasDownloads(): Boolean = false

    private fun deleteDownloads() = Unit

    /**
     * Get user categories.
     *
     * @return List of categories, not including the default category
     */
    suspend fun getCategories(): List<Category> {
        return getCategories.await().filterNot { it.isSystemCategory }
    }

    /**
     * Gets the category id's the anime is in, if the anime is not in a category, returns the default id.
     *
     * @param anime the anime to get categories from.
     * @return Array of category ids the anime is in, if none returns default id
     */
    private suspend fun getAnimeCategoryIds(anime: Anime): List<Long> {
        return getCategories.await(anime.id)
            .map { it.id }
    }

    fun moveAnimeToCategoriesAndAddToLibrary(anime: Anime, categories: List<Long>) {
        moveAnimeToCategory(categories)
        if (anime.favorite) {
            ytieEngine?.recordCategoryChange(anime, categories.map { it.toString() })
            return
        }

        screenModelScope.launchIO {
            if (updateAnime.awaitUpdateFavorite(anime.id, true)) {
                ytieEngine?.markDetailsLibraryChanged(detailsVisitSessionId)
                ytieEngine?.recordLibraryChange(anime, added = true, categories = categories.map { it.toString() })
            }
        }
    }

    /**
     * Move the given anime to categories.
     *
     * @param categories the selected categories.
     */
    private fun moveAnimeToCategories(categories: List<Category>) {
        val categoryIds = categories.map { it.id }
        moveAnimeToCategory(categoryIds)
    }

    private fun moveAnimeToCategory(categoryIds: List<Long>) {
        val targetId = currentAnimeId.value
        screenModelScope.launchIO {
            setAnimeCategories.await(targetId, categoryIds)
        }
    }

    /**
     * Move the given anime to the category.
     *
     * @param category the selected category, or null for default category.
     */
    private fun moveAnimeToCategory(category: Category?) {
        moveAnimeToCategories(listOfNotNull(category))
    }

    // Anime info - end

    // Episodes list - start

    private fun List<Episode>.toEpisodeListItems(anime: Anime): List<EpisodeList.Item> {
        val isLocal = anime.isLocal()
        return map { episode ->
            EpisodeList.Item(
                episode = episode,
                isDownloaded = isLocal,
                selected = episode.id in selectedEpisodeIds,
            )
        }
    }

    private fun List<SeasonAnime>.toAnimeSeasonItems(): List<AnimeSeasonItem> {
        return map { seasonAnime ->
            AnimeSeasonItem(
                seasonAnime = seasonAnime,
                downloadCount = -1L,
                unseenCount = seasonAnime.unseenCount,
                isLocal = seasonAnime.anime.isLocal(),
                sourceLanguage = sourceManager.getOrStub(seasonAnime.anime.source).lang,
                showContinueOverlay = false,
            )
        }
    }

    fun isTorrentEnabled(): Boolean {
        return torrentPreferences.torrServerEnable().get()
    }

    private suspend fun startTorrentServer(source: AnimeSource?) {
        if (isTorrentEnabled() && source.isSourceForTorrents()) {
            TorrentServerService.start()
            TorrentServerService.wait(10)
            torrentServerUtils.setTrackersList()
        }
    }

    /**
     * Fetch episodes from all seasons of an anime.
     */
    private suspend fun CoroutineScope.fetchEpisodesFromSeasons(seasons: List<Anime>, manualFetch: Boolean) {
        val state = successState ?: return

        val fetch: suspend (Anime) -> Unit = { s ->
            // Only fetch seasons with `Episodes` fetch type and only for non completed, unless they
            // haven't been fetched at all.
            if (s.fetchType === FetchType.Episodes && (s.lastUpdate == 0L || s.status.toInt() != SAnime.COMPLETED)) {
                try {
                    updateAnimeFromRemote.awaitEpisodesUpdate(
                        source = state.source,
                        anime = s,
                        fetchEpisodes = true,
                        manualFetch = manualFetch,
                    )
                } catch (e: Throwable) {
                    logcat(LogPriority.ERROR, e)
                }
            }
        }

        if (state.source is UnmeteredSource) {
            seasons.map { s ->
                async(Dispatchers.IO) {
                    fetch(s)
                }
            }.awaitAll()
        } else {
            seasons.forEach { s ->
                ensureActive()
                fetch(s)
            }
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.EpisodeSwipeAction.Disabled]
     */
    fun episodeSwipe(episodeItem: EpisodeList.Item, swipeAction: LibraryPreferences.EpisodeSwipeAction) {
        screenModelScope.launch {
            executeEpisodeSwipeAction(episodeItem, swipeAction)
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.EpisodeSwipeAction.Disabled]
     */
    private fun executeEpisodeSwipeAction(
        episodeItem: EpisodeList.Item,
        swipeAction: LibraryPreferences.EpisodeSwipeAction,
    ) {
        val episode = episodeItem.episode
        when (swipeAction) {
            LibraryPreferences.EpisodeSwipeAction.ToggleSeen -> {
                markEpisodesSeen(listOf(episode), !episode.seen)
            }
            LibraryPreferences.EpisodeSwipeAction.ToggleBookmark -> {
                bookmarkEpisodes(listOf(episode), !episode.bookmark)
            }
            LibraryPreferences.EpisodeSwipeAction.ToggleFillermark -> {
                fillermarkEpisodes(listOf(episode), !episode.fillermark)
            }
            LibraryPreferences.EpisodeSwipeAction.Disabled -> throw IllegalStateException()
        }
    }

    suspend fun getNextUnseenEpisode(anime: Anime): Episode? {
        return getEpisodesByAnimeId.await(anime.id).getNextUnseen(anime)
    }

    /**
     * Returns the next unseen episode or null if everything is seen.
     */
    fun getNextUnseenEpisode(): Episode? {
        val successState = successState ?: return null
        return successState.episodes.getNextUnseen(successState.anime)
    }

    fun markPreviousEpisodeSeen(pointer: Episode) {
        val anime = successState?.anime ?: return
        val episodes = processedEpisodes.orEmpty().map { it.episode }.toList()
        val prevEpisodes = if (anime.sortDescending()) episodes.asReversed() else episodes
        val pointerPos = prevEpisodes.indexOf(pointer)
        if (pointerPos != -1) markEpisodesSeen(prevEpisodes.take(pointerPos), true)
    }

    /**
     * Mark the selected episode list as seen/unseen.
     * @param episodes the list of selected episodes.
     * @param seen whether to mark episodes as seen or unseen.
     */
    fun markEpisodesSeen(episodes: List<Episode>, seen: Boolean) {
        toggleAllSelection(false)
        if (episodes.isEmpty()) return
        screenModelScope.launchIO {
            setSeenStatus.await(
                seen = seen,
                episodes = episodes.toTypedArray(),
            )

            if (!seen || successState?.hasLoggedInTrackers == false || autoTrackState == AutoTrackState.NEVER) {
                return@launchIO
            }

            refreshTrackers()

            val targetId = currentAnimeId.value
            val tracks = getTracks.await(targetId)
            val maxEpisodeNumber = episodes.maxOf { it.episodeNumber }
            val shouldPromptTrackingUpdate = tracks.any { track -> maxEpisodeNumber > track.lastEpisodeSeen }

            if (!shouldPromptTrackingUpdate) return@launchIO

            if (autoTrackState == AutoTrackState.ALWAYS) {
                trackEpisode.await(context, targetId, maxEpisodeNumber)
                withUIContext {
                    context.toast(
                        context.stringResource(AYMR.strings.trackers_updated_summary_anime, maxEpisodeNumber.toInt()),
                    )
                }
                return@launchIO
            }

            val result = snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.confirm_tracker_update_anime, maxEpisodeNumber.toInt()),
                actionLabel = context.stringResource(MR.strings.action_ok),
                duration = SnackbarDuration.Short,
                withDismissAction = true,
            )

            if (result == SnackbarResult.ActionPerformed) {
                trackEpisode.await(context, targetId, maxEpisodeNumber)
            }
        }
    }

    private suspend fun refreshTrackers(
        refreshTracks: RefreshAnimeTracks = Injekt.get(),
    ) {
        val targetId = currentAnimeId.value
        refreshTracks.await(targetId)
            .filter { it.first != null }
            .forEach { (track, e) ->
                logcat(LogPriority.ERROR, e) {
                    "Failed to refresh track data animeId=$targetId for service ${track!!.id}"
                }
                withUIContext {
                    context.toast(
                        context.stringResource(
                            MR.strings.track_error,
                            track!!.name,
                            e.message ?: "",
                        ),
                    )
                }
            }
    }

    /**
     * Bookmarks the given list of episodes.
     * @param episodes the list of episodes to bookmark.
     */
    fun bookmarkEpisodes(episodes: List<Episode>, bookmarked: Boolean) {
        screenModelScope.launchIO {
            episodes
                .filterNot { it.bookmark == bookmarked }
                .map { EpisodeUpdate(id = it.id, bookmark = bookmarked) }
                .let { updateEpisode.awaitAll(it) }
        }
        toggleAllSelection(false)
    }

    /**
     * Fillermarks the given list of episodes.
     * @param episodes the list of episodes to fillermark.
     */
    fun fillermarkEpisodes(episodes: List<Episode>, fillermarked: Boolean) {
        screenModelScope.launchIO {
            episodes
                .filterNot { it.fillermark == fillermarked }
                .map { EpisodeUpdate(id = it.id, fillermark = fillermarked) }
                .let { updateEpisode.awaitAll(it) }
        }
        toggleAllSelection(false)
    }

    /**
     * Sets the seen filter and requests an UI update.
     * @param state whether to display only unseen episodes or all episodes.
     */
    fun setUnseenFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_UNSEEN
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_SEEN
        }
        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetUnseenFilter(anime, flag)
        }
    }

    /**
     * Sets the download filter and requests an UI update.
     * @param state whether to display only downloaded episodes or all episodes.
     */
    fun setDownloadedFilter(state: TriState) = Unit

    /**
     * Sets the bookmark filter and requests an UI update.
     * @param state whether to display only bookmarked episodes or all episodes.
     */
    fun setBookmarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_BOOKMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetBookmarkFilter(anime, flag)
        }
    }

    /**
     * Sets the fillermark filter and requests an UI update.
     * @param state whether to display only fillermarked episodes or all episodes.
     */
    fun setFillermarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_FILLERMARKED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_FILLERMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetFillermarkFilter(anime, flag)
        }
    }

    /**
     * Sets the active display mode.
     * @param mode the mode to set.
     */
    fun setDisplayMode(mode: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetDisplayMode(anime, mode)
        }
    }

    /**
     * Sets the sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSorting(sort: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetSortingModeOrFlipOrder(anime, sort)
        }
    }

    /**
     * Sets whether previews are to be shown or not.
     * @param flag to show previews.
     */
    fun showEpisodePreviews(flag: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitShowEpisodePreviews(anime, flag)
        }
    }

    /**
     * Sets whether summaries are to be shown or not.
     * @param flag to show summaries.
     */
    fun showEpisodeSummaries(flag: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitShowEpisodeSummaries(anime, flag)
        }
    }

    fun setCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val anime = successState?.anime ?: return
        screenModelScope.launchNonCancellable {
            libraryPreferences.setEpisodeSettingsDefault(anime)
            if (applyToExisting) {
                setAnimeDefaultEpisodeFlags.awaitAll()
            }
            snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.episode_settings_updated),
            )
        }
    }

    /**
     * Sets the season download filter and requests an UI update.
     * @param state whether to display only downloaded seasons or all seasons.
     */
    fun setSeasonDownloadedFilter(state: TriState) = Unit

    /**
     * Sets the season seen filter and requests an UI update.
     * @param state whether to display only unseen seasons or all seasons.
     */
    fun setSeasonUnseenFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_UNSEEN
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_SEEN
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetUnseenFilter(anime, flag)
        }
    }

    /**
     * Sets the season started filter and requests an UI update.
     * @param state whether to display only started seasons or all seasons.
     */
    fun setSeasonStartedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_STARTED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_STARTED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetStartedFilter(anime, flag)
        }
    }

    /**
     * Sets the season bookmarked filter and requests an UI update.
     * @param state whether to display only bookmarked seasons or all seasons.
     */
    fun setSeasonBookmarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_BOOKMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetBookmarkedFilter(anime, flag)
        }
    }

    /**
     * Sets the season fillermarked filter and requests an UI update.
     * @param state whether to display only fillermarked seasons or all seasons.
     */
    fun setSeasonFillermarkedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_FILLERMARKED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_FILLERMARKED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetFillermarkedFilter(anime, flag)
        }
    }

    /**
     * Sets the season completed filter and requests an UI update.
     * @param state whether to display only completed seasons or all seasons.
     */
    fun setSeasonCompletedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_COMPLETED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_COMPLETED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetCompletedFilter(anime, flag)
        }
    }

    /**
     * Sets the season sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSeasonSorting(sort: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetSortingModeOrFlipOrder(anime, sort)
        }
    }

    /**
     * Sets the season grid display method and requests an UI update.
     * @param mode the display mode.
     */
    fun setSeasonDisplayGridMode(mode: SeasonDisplayMode) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetGridMode(anime, mode)
        }
    }

    /**
     * Sets the season grid size and requests an UI update.
     * @param size the size.
     */
    fun setSeasonDisplayGridSize(size: Int) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetGridSize(anime, size)
        }
    }

    /**
     * Sets the season download overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonDownloadOverlay(visible: Boolean) = Unit

    /**
     * Sets the season unseen overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonUnseenOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetUnseenOverlay(anime, visible)
        }
    }

    /**
     * Sets the season local overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonLocalOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetLocalOverlay(anime, visible)
        }
    }

    /**
     * Sets the season lang overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonLangOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetLangOverlay(anime, visible)
        }
    }

    /**
     * Sets the season continue overlay and requests an UI update.
     * @param visible the visibility.
     */
    fun setSeasonContinueOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetContinueOverlay(anime, visible)
        }
    }

    /**
     * Sets the active season display mode.
     * @param mode the mode to set.
     */
    fun setSeasonDisplayMode(mode: Long) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetDisplayMode(anime, mode)
        }
    }

    fun setSeasonCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            libraryPreferences.setSeasonSettingsDefault(anime)
            if (applyToExisting) {
                setAnimeDefaultSeasonFlags.awaitAll()
            }
            snackbarHostState.showSnackbar(
                message = context.stringResource(AYMR.strings.season_settings_updated),
            )
        }
    }

    fun toggleSelection(
        item: EpisodeList.Item,
        selected: Boolean,
        userSelected: Boolean = false,
        fromLongPress: Boolean = false,
    ) {
        updateSuccessState { successState ->
            val newEpisodes = successState.processedEpisodes.toMutableList().apply {
                val selectedIndex = successState.processedEpisodes.indexOfFirst { it.id == item.episode.id }
                if (selectedIndex < 0) return@apply

                val selectedItem = get(selectedIndex)
                if ((selectedItem.selected && selected) || (!selectedItem.selected && !selected)) return@apply

                val firstSelection = none { it.selected }
                set(selectedIndex, selectedItem.copy(selected = selected))
                selectedEpisodeIds.addOrRemove(item.id, selected)

                if (selected && userSelected && fromLongPress) {
                    if (firstSelection) {
                        selectedPositions[0] = selectedIndex
                        selectedPositions[1] = selectedIndex
                    } else {
                        // Try to select the items in-between when possible
                        val range: IntRange
                        if (selectedIndex < selectedPositions[0]) {
                            range = selectedIndex + 1..<selectedPositions[0]
                            selectedPositions[0] = selectedIndex
                        } else if (selectedIndex > selectedPositions[1]) {
                            range = (selectedPositions[1] + 1)..<selectedIndex
                            selectedPositions[1] = selectedIndex
                        } else {
                            // Just select itself
                            range = IntRange.EMPTY
                        }

                        range.forEach {
                            val inbetweenItem = get(it)
                            if (!inbetweenItem.selected) {
                                selectedEpisodeIds.add(inbetweenItem.id)
                                set(it, inbetweenItem.copy(selected = true))
                            }
                        }
                    }
                } else if (userSelected && !fromLongPress) {
                    if (!selected) {
                        if (selectedIndex == selectedPositions[0]) {
                            selectedPositions[0] = indexOfFirst { it.selected }
                        } else if (selectedIndex == selectedPositions[1]) {
                            selectedPositions[1] = indexOfLast { it.selected }
                        }
                    } else {
                        if (selectedIndex < selectedPositions[0]) {
                            selectedPositions[0] = selectedIndex
                        } else if (selectedIndex > selectedPositions[1]) {
                            selectedPositions[1] = selectedIndex
                        }
                    }
                }
            }
            successState.copy(episodes = newEpisodes)
        }
    }

    fun toggleAllSelection(selected: Boolean) {
        updateSuccessState { successState ->
            val newEpisodes = successState.episodes.map {
                selectedEpisodeIds.addOrRemove(it.id, selected)
                it.copy(selected = selected)
            }
            selectedPositions[0] = -1
            selectedPositions[1] = -1
            successState.copy(episodes = newEpisodes)
        }
    }

    fun invertSelection() {
        updateSuccessState { successState ->
            val newEpisodes = successState.episodes.map {
                selectedEpisodeIds.addOrRemove(it.id, !it.selected)
                it.copy(selected = !it.selected)
            }
            selectedPositions[0] = -1
            selectedPositions[1] = -1
            successState.copy(episodes = newEpisodes)
        }
    }

    // Episodes list - end

    // Related anime - start

    private fun observeRelatedAnime() {
        screenModelScope.launchIO {
            currentAnimeId
                .flatMapLatest { id -> getRelatedAnime.subscribe(id) }
                .flowWithLifecycle(lifecycle)
                .distinctUntilChanged()
                .collectLatest { relations ->
                    updateSuccessState { it.copy(relatedAnime = relations) }
                }
        }
    }

    fun syncRelatedAnime(forceRefresh: Boolean = false) {
        val state = successState ?: return
        if (!state.source.supportsRelatedAnime) return

        screenModelScope.launchIO {
            updateSuccessState { it.copy(isLoadingRelatedAnime = true) }
            try {
                syncRelatedAnimeWithSource.await(state.anime, forceRefresh)
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e) { "Failed to fetch related anime" }
            } finally {
                updateSuccessState { it.copy(isLoadingRelatedAnime = false) }
            }
        }
    }

    // Related anime - end

    // Track sheet - start

    private fun observeTrackers() {
        screenModelScope.launchIO {
            currentAnimeId
                .flatMapLatest { id ->
                    combine(
                        getTracks.subscribe(id).catch { logcat(LogPriority.ERROR, it) },
                        trackerManager.loggedInTrackersFlow(),
                    ) { animeTracks, loggedInTrackers ->
                        // Show only if the service supports this manga's source
                        val supportedTrackers = loggedInTrackers.filter {
                            (it as? EnhancedAnimeTracker)?.accept(source ?: return@filter true) ?: true
                        }
                        val supportedTrackerIds = supportedTrackers.map { it.id }.toHashSet()
                        val supportedTrackerTracks = animeTracks.filter { it.trackerId in supportedTrackerIds }
                        supportedTrackerTracks.size to supportedTrackers.isNotEmpty()
                    }
                }
                .flowWithLifecycle(lifecycle)
                .distinctUntilChanged()
                .collectLatest { (trackingCount, hasLoggedInTrackers) ->
                    updateSuccessState {
                        it.copy(
                            trackingCount = trackingCount,
                            hasLoggedInTrackers = hasLoggedInTrackers,
                        )
                    }
                }
        }

        screenModelScope.launchIO {
            currentAnimeId
                .flatMapLatest { id ->
                    combine(
                        getTracks.subscribe(id).catch { logcat(LogPriority.ERROR, it) },
                        trackerManager.loggedInTrackersFlow(),
                    ) { animeTracks, loggedInTrackers ->
                        loggedInTrackers
                            .map { service -> AnimeTrackItem(animeTracks.find { it.trackerId == service.id }, service) }
                    }
                }
                .distinctUntilChanged()
                .collectLatest { trackItems ->
                    updateSuccessState { it.copy(trackItems = trackItems) }
                    successState?.anime?.let { updateAiringTime(it, trackItems, manualFetch = false) }
                }
        }
    }

    private suspend fun updateAiringTime(
        anime: Anime,
        trackItems: List<AnimeTrackItem>,
        manualFetch: Boolean,
    ) {
        val airingEpisodeData = AniChartApi().loadAiringTime(anime, trackItems, manualFetch)
        setAnimeViewerFlags.awaitSetNextEpisodeAiring(anime.id, airingEpisodeData)
        updateSuccessState { it.copy(nextAiringEpisode = airingEpisodeData) }
    }

    // Track sheet - end

    sealed interface Dialog {
        data class ChangeCategory(
            val anime: Anime,
            val initialSelection: ImmutableList<CheckboxState<Category>>,
        ) : Dialog
        data class DuplicateAnime(val anime: Anime, val duplicate: Anime) : Dialog
        data class Migrate(val newAnime: Anime, val oldAnime: Anime) : Dialog
        data class SetAnimeFetchInterval(val anime: Anime) : Dialog
        data object ChangeAnimeSkipIntro : Dialog
        data object EpisodeSettingsSheet : Dialog
        data object SeasonSettingsSheet : Dialog
        data object TrackSheet : Dialog
        data object FullImages : Dialog
        data class SelectAnilistCandidate(val anime: Anime, val candidates: List<AnilistMedia>) : Dialog
        data class EditAnilistTracking(
            val anime: Anime,
            val anilistId: Int,
            val isTracked: Boolean,
            val status: Long,
            val progress: Double,
            val totalEpisodes: Long,
            val score: Double,
            val isSaving: Boolean = false,
            val errorMessage: String? = null,
            val isRetryableError: Boolean = false,
        ) : Dialog
    }

    fun dismissDialog() {
        updateSuccessState { it.copy(dialog = null) }
    }

    fun showSettingsDialog() {
        updateSuccessState {
            when (it.anime.fetchType) {
                FetchType.Seasons -> it.copy(dialog = Dialog.SeasonSettingsSheet)
                FetchType.Episodes -> it.copy(dialog = Dialog.EpisodeSettingsSheet)
            }
        }
    }

    fun showTrackDialog() {
        updateSuccessState { it.copy(dialog = Dialog.TrackSheet) }
    }

    fun showImagesDialog() {
        updateSuccessState { it.copy(dialog = Dialog.FullImages) }
    }

    fun showMigrateDialog(duplicate: Anime) {
        val anime = successState?.anime ?: return
        updateSuccessState { it.copy(dialog = Dialog.Migrate(newAnime = anime, oldAnime = duplicate)) }
    }

    fun showAnimeSkipIntroDialog() {
        updateSuccessState { it.copy(dialog = Dialog.ChangeAnimeSkipIntro) }
    }

    private var anilistJob: Job? = null
    private var anilistMetadataRequestId: Long = 0L

    fun fetchAnilistMetadata(anime: Anime? = successState?.anime, force: Boolean = false) {
        val targetAnime = anime ?: return
        val requestId = ++anilistMetadataRequestId
        anilistJob?.cancel()
        anilistJob = screenModelScope.launchIO {
            updateSuccessState { currentState ->
                if (currentState.anime.id == targetAnime.id) {
                    currentState.copy(isLoadingAnilist = true)
                } else {
                    currentState
                }
            }
            anilistCoordinator.loadOrMatch(
                anime = targetAnime,
                force = force,
                onExactMatch = { updatedAnime, media ->
                    if (requestId == anilistMetadataRequestId) {
                        updateSuccessState { currentState ->
                            if (currentState.anime.id == targetAnime.id) {
                                currentState.copy(
                                    anime = updatedAnime,
                                    anilistMedia = media,
                                    isLoadingAnilist = false,
                                )
                            } else {
                                currentState
                            }
                        }
                        if (successState?.anime?.id == targetAnime.id) {
                            refreshAnilistTracking(updatedAnime, force = force)
                            loadMoreLikeThisRecommendations(targetAnime.id, media.id)
                        }
                    }
                },
                onAmbiguous = { candidates ->
                    if (requestId == anilistMetadataRequestId) {
                        updateSuccessState { currentState ->
                            if (currentState.anime.id == targetAnime.id) {
                                currentState.copy(
                                    dialog = Dialog.SelectAnilistCandidate(targetAnime, candidates),
                                    isLoadingAnilist = false,
                                )
                            } else {
                                currentState
                            }
                        }
                    }
                },
                onNoMatch = {
                    if (requestId == anilistMetadataRequestId) {
                        updateSuccessState { currentState ->
                            if (currentState.anime.id == targetAnime.id) {
                                currentState.copy(isLoadingAnilist = false)
                            } else {
                                currentState
                            }
                        }
                    }
                },
                onError = {
                    if (requestId == anilistMetadataRequestId) {
                        updateSuccessState { currentState ->
                            if (currentState.anime.id == targetAnime.id) {
                                currentState.copy(isLoadingAnilist = false)
                            } else {
                                currentState
                            }
                        }
                    }
                },
            )
        }
    }

    fun setAnilistCandidate(candidate: AnilistMedia) {
        val current = successState ?: return
        val selection = current.dialog as? Dialog.SelectAnilistCandidate ?: return
        val currentAnime = current.anime
        if (selection.anime.id != currentAnime.id || selection.candidates.none { it.id == candidate.id }) return
        val targetId = currentAnime.id
        dismissDialog()
        anilistJob?.cancel()
        val requestId = ++anilistMetadataRequestId
        anilistJob = screenModelScope.launchIO {
            val updatedAnime = anilistCoordinator.confirmCandidate(currentAnime, candidate)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (requestId != anilistMetadataRequestId) return@launchIO
            updateSuccessState { currentState ->
                if (currentState.anime.id == targetId) {
                    currentState.copy(
                        anime = updatedAnime,
                        anilistMedia = candidate,
                    )
                } else {
                    currentState
                }
            }
            if (successState?.anime?.id == targetId) {
                refreshAnilistTracking(updatedAnime, force = true)
                loadMoreLikeThisRecommendations(targetId, candidate.id)
            }
        }
    }

    private var loadedMoreLikeThisAnilistId: Int? = null

    private fun loadMoreLikeThisRecommendations(targetAnimeId: Long, anilistId: Int) {
        if (anilistId <= 0 || loadedMoreLikeThisAnilistId == anilistId) return
        loadedMoreLikeThisAnilistId = anilistId
        screenModelScope.launch(ioDispatcher) {
            try {
                val rawRecs = anilistMetadataService.getRecommendations(
                    mediaId = anilistId,
                    type = "ANIME",
                    limit = 16,
                )
                if (rawRecs.isEmpty()) return@launch
                val ytieEnabled = runCatching { ytiePreferences?.enabled()?.get() ?: false }.getOrDefault(false)
                val signals = if (ytieEnabled) {
                    MoreLikeThisRanker.loadLocalTasteSignals()
                } else {
                    eu.kanade.tachiyomi.ui.discovery.LocalTasteSignals()
                }
                val ranked = MoreLikeThisRanker.rank(
                    sourceMediaId = anilistId,
                    type = "ANIME",
                    candidates = rawRecs,
                    genreAffinities = signals.genreAffinities,
                    ytieEnabled = ytieEnabled,
                    limit = 12,
                    eraAffinities = signals.eraAffinities,
                )
                updateSuccessState { currentState ->
                    if (currentState.anime.id == targetAnimeId) {
                        currentState.copy(moreLikeThis = ranked)
                    } else {
                        currentState
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadedMoreLikeThisAnilistId = null
                logcat(LogPriority.WARN, e) { "Failed to load anime recommendations for AniList ID $anilistId" }
            }
        }
    }

    suspend fun resolveAnimeForRecommendation(rec: AnilistRecommendation): Long? = withContext(ioDispatcher) {
        try {
            val library = runCatching {
                Injekt.get<tachiyomi.domain.entries.anime.interactor.GetLibraryAnime>().await()
            }.getOrDefault(emptyList())
            val match = library.firstOrNull { entry ->
                entry.anime.getAnilistId() == rec.id ||
                    entry.anime.title.equals(rec.preferredTitle, ignoreCase = true)
            }
            if (match != null) return@withContext match.anime.id

            val sAnime = SAnime.create().apply {
                url = "anilist_${rec.id}"
                title = rec.preferredTitle
                thumbnail_url = rec.coverImageUrl
                genre = rec.genres.joinToString(", ")
            }
            sAnime.withAnilistId(rec.id)
            val created = Injekt.get<tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime>()
                .await(sAnime.toDomainAnime(tachiyomi.source.local.entries.anime.LocalAnimeSource.ID))
            if (created.getAnilistId() != rec.id) {
                val updated = created.withAnilistId(rec.id)
                updateAnime.await(AnimeUpdate(id = created.id, memo = updated.memo))
            }
            created.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Failed to resolve recommendation ${rec.id}: ${rec.preferredTitle}" }
            null
        }
    }

    private var anilistTrackingJob: Job? = null
    private var anilistTrackingRequestId: Long = 0L

    fun refreshAnilistTracking(anime: Anime? = successState?.anime, force: Boolean = false) {
        val targetAnime = anime ?: return
        val anilistId = targetAnime.getAnilistId()

        if (!trackerManager.aniList.isLoggedIn) {
            updateSuccessState { it.copy(anilistTrackingState = AnilistTrackRefreshResult.SignedOut) }
            return
        }

        if (anilistId == null || anilistId <= 0) {
            return
        }

        if (!force && anilistTrackingJob?.isActive == true) {
            return
        }

        val requestId = ++anilistTrackingRequestId
        val previousJob = anilistTrackingJob
        anilistTrackingJob = screenModelScope.launchIO {
            if (force) {
                previousJob?.cancel()
            }
            updateSuccessState { it.copy(anilistTrackingState = AnilistTrackRefreshResult.Loading) }
            val result = trackerManager.aniList.refreshTrackingWithConfirmedAnilistId(
                anime = targetAnime,
                anilistId = anilistId,
                getTracks = getTracks,
                insertTrack = insertTrack,
            )
            if (requestId == anilistTrackingRequestId && successState?.anime?.id == targetAnime.id) {
                updateSuccessState { currentState ->
                    if (result is AnilistTrackRefreshResult.Error &&
                        currentState.anilistTrackingState is AnilistTrackRefreshResult.Tracked
                    ) {
                        currentState
                    } else {
                        currentState.copy(anilistTrackingState = result)
                    }
                }
            }
        }
    }

    fun openAnilistTrackingEditor(anime: Anime? = successState?.anime) {
        val targetAnime = anime ?: return
        val anilistId = targetAnime.getAnilistId() ?: return

        if (!trackerManager.aniList.isLoggedIn) {
            updateSuccessState { it.copy(dialog = Dialog.TrackSheet) }
            return
        }

        val currentTrack = (successState?.anilistTrackingState as? AnilistTrackRefreshResult.Tracked)?.track
            ?: successState?.trackItems?.find { it.tracker.id == TrackerManager.ANILIST }?.track

        val isTracked = currentTrack != null
        val initialStatus = currentTrack?.status ?: Anilist.PLAN_TO_WATCH
        val initialProgress = currentTrack?.lastEpisodeSeen ?: 0.0
        val initialScore = currentTrack?.score ?: 0.0
        val totalEpisodes = if (currentTrack != null && currentTrack.totalEpisodes > 0) {
            currentTrack.totalEpisodes
        } else {
            successState?.anilistMedia?.episodes?.toLong() ?: 0L
        }

        updateSuccessState {
            it.copy(
                dialog = Dialog.EditAnilistTracking(
                    anime = targetAnime,
                    anilistId = anilistId,
                    isTracked = isTracked,
                    status = initialStatus,
                    progress = initialProgress,
                    totalEpisodes = totalEpisodes,
                    score = initialScore,
                    isSaving = false,
                    errorMessage = null,
                    isRetryableError = false,
                ),
            )
        }
    }

    fun updateAnilistTrackingEditor(status: Long, progress: Double, score: Double) {
        val currentDialog = successState?.dialog as? Dialog.EditAnilistTracking ?: return
        updateSuccessState {
            it.copy(
                dialog = currentDialog.copy(
                    status = status,
                    progress = progress,
                    score = score,
                    errorMessage = null,
                ),
            )
        }
    }

    private var anilistMutationJob: Job? = null
    private var anilistMutationRequestId: Long = 0L

    fun saveAnilistTracking(
        status: Long,
        progress: Double,
        score: Double,
    ) {
        val currentDialog = successState?.dialog as? Dialog.EditAnilistTracking ?: return
        val targetAnime = currentDialog.anime
        val anilistId = currentDialog.anilistId
        val totalEpisodes = currentDialog.totalEpisodes

        if (progress < 0) {
            updateSuccessState {
                it.copy(
                    dialog = currentDialog.copy(
                        errorMessage = "Episode progress cannot be negative.",
                        isRetryableError = false,
                    ),
                )
            }
            return
        }
        if (totalEpisodes > 0 && progress > totalEpisodes) {
            updateSuccessState {
                it.copy(
                    dialog = currentDialog.copy(
                        errorMessage = "Progress cannot exceed total episodes ($totalEpisodes).",
                        isRetryableError = false,
                    ),
                )
            }
            return
        }
        if (score < 0.0 || score > 100.0) {
            updateSuccessState {
                it.copy(
                    dialog = currentDialog.copy(
                        errorMessage = "Score must be between 0 and 100.",
                        isRetryableError = false,
                    ),
                )
            }
            return
        }

        if (anilistMutationJob?.isActive == true) {
            return
        }

        updateSuccessState {
            it.copy(
                dialog = currentDialog.copy(
                    status = status,
                    progress = progress,
                    score = score,
                    isSaving = true,
                    errorMessage = null,
                ),
            )
        }

        val currentTrack = (successState?.anilistTrackingState as? AnilistTrackRefreshResult.Tracked)?.track
            ?: successState?.trackItems?.find { it.tracker.id == TrackerManager.ANILIST }?.track

        val requestId = ++anilistMutationRequestId
        anilistMutationJob = screenModelScope.launchIO {
            val result = trackerManager.aniList.saveTrackingWithConfirmedAnilistId(
                anime = targetAnime,
                anilistId = anilistId,
                status = status,
                progress = progress,
                score = score,
                totalEpisodes = totalEpisodes,
                existingTrack = currentTrack,
                getTracks = getTracks,
                insertTrack = insertTrack,
            )

            if (requestId == anilistMutationRequestId && successState?.anime?.id == targetAnime.id) {
                when (result) {
                    is AnilistTrackMutationResult.Success -> {
                        ytieEngine?.recordWatchStatusAndRatingChange(
                            anime = targetAnime,
                            previousStatus = currentTrack?.status?.let(::anilistStatusName),
                            newStatus = anilistStatusName(status),
                            previousScore = currentTrack?.score,
                            newScore = score,
                        )
                        updateSuccessState {
                            it.copy(
                                dialog = null,
                                anilistTrackingState = AnilistTrackRefreshResult.Tracked(result.track),
                            )
                        }
                    }
                    is AnilistTrackMutationResult.Error -> {
                        updateSuccessState { currentState ->
                            val activeDialog = currentState.dialog as? Dialog.EditAnilistTracking
                            if (activeDialog != null) {
                                currentState.copy(
                                    dialog = activeDialog.copy(
                                        isSaving = false,
                                        errorMessage = result.cause.message ?: "Failed to save tracking",
                                        isRetryableError = result.isRetryable,
                                    ),
                                )
                            } else {
                                currentState
                            }
                        }
                    }
                }
            }
        }
    }

    fun onSynopsisToggled(expanded: Boolean) {
        val currentAnime = anime ?: return
        ytieEngine?.markDetailsSynopsisToggled(detailsVisitSessionId, currentAnime, expanded)
    }

    fun onEpisodeListInteracted() {
        val currentAnime = anime ?: return
        ytieEngine?.markDetailsEpisodeListInteracted(detailsVisitSessionId, currentAnime)
    }

    fun onRelatedAnimeSelected(relatedAnime: Anime) {
        val currentAnime = anime ?: return
        ytieEngine?.markDetailsRelatedSelected(detailsVisitSessionId, currentAnime, relatedAnime)
    }

    fun onPlaybackInitiatedFromDetails(episode: Episode, isExternalPlayer: Boolean) {
        val currentAnime = anime ?: return
        ytieEngine?.markDetailsPlaybackConverted(detailsVisitSessionId, currentAnime)
        if (isExternalPlayer) {
            ytieEngine?.onExternalPlayerHandoff(
                anime = currentAnime,
                episode = episode,
                sourceId = source?.id ?: currentAnime.source,
                originScreen = tachiyomi.domain.ytie.model.YtieScreenContext.ANIME_DETAILS,
            )
        }
    }

    private fun anilistStatusName(status: Long): String = when (status) {
        2L -> "COMPLETED"
        3L -> "PAUSED"
        4L -> "DROPPED"
        5L -> "PLANNING"
        else -> "WATCHING"
    }

    override fun onDispose() {
        synchronized(this) {
            sourceOperation++
            observeSourcesJob?.cancel()
            episodeLoadJob?.cancel()
            adaptiveSourceJob?.cancel()
        }
        ytieEngine?.endDetailsVisit(detailsVisitSessionId)
        detailsVisitSessionId = null
        super.onDispose()
    }

    enum class MatchingStatus {
        Idle,
        Searching,
        Comparing,
        Verifying,
        Matched,
        LoadingEpisodes,
        Ambiguous,
        Failed,
    }

    sealed interface State {
        @Immutable
        data object Loading : State

        @Immutable
        data class Success(
            val anime: Anime,
            val source: AnimeSource,
            val isFromSource: Boolean,
            val episodes: List<EpisodeList.Item>,
            val seasons: List<AnimeSeasonItem>,
            val trackingCount: Int = 0,
            val hasLoggedInTrackers: Boolean = false,
            val relatedAnime: List<AnimeRelationGroup> = emptyList(),
            val isLoadingRelatedAnime: Boolean = false,
            val isRefreshingData: Boolean = false,
            val dialog: Dialog? = null,
            val anilistMedia: AnilistMedia? = null,
            val isLoadingAnilist: Boolean = false,
            val moreLikeThis: List<RankedRecommendation> = emptyList(),
            val anilistTrackingState: AnilistTrackRefreshResult? = null,
            val trackItems: List<AnimeTrackItem> = emptyList(),
            val nextAiringEpisode: Pair<Int, Long> = Pair(
                anime.nextEpisodeToAir,
                anime.nextEpisodeAiringAt,
            ),
            val selectedTab: Int = 0,
            val selectedSourceId: Long? = null,
            val isAutoSelectedSource: Boolean = false,
            val availableExtensionSources: List<AnimeSource> = emptyList(),
            val isEpisodesLoading: Boolean = false,
            val episodesError: String? = null,
            val providerCandidates: List<SAnime>? = null,
            val matchingStatus: MatchingStatus = MatchingStatus.Idle,
        ) : State {

            val processedSeasons by lazy {
                seasons.applySeasonFilters(anime).toList()
            }

            val processedEpisodes by lazy {
                episodes.applyFilters(anime).toList()
            }

            val episodeListItems by lazy {
                processedEpisodes.insertSeparators { before, after ->
                    val (lowerEpisode, higherEpisode) = if (anime.sortDescending()) {
                        after to before
                    } else {
                        before to after
                    }
                    if (higherEpisode == null) return@insertSeparators null

                    if (lowerEpisode == null) {
                        floor(higherEpisode.episode.episodeNumber)
                            .toInt()
                            .minus(1)
                            .coerceAtLeast(0)
                    } else {
                        calculateEpisodeGap(higherEpisode.episode, lowerEpisode.episode)
                    }
                        .takeIf { it > 0 }
                        ?.let { missingCount ->
                            EpisodeList.MissingCount(
                                id = "${lowerEpisode?.id}-${higherEpisode.id}",
                                count = missingCount,
                            )
                        }
                }
            }

            val trackingAvailable: Boolean
                get() = trackItems.isNotEmpty()

            val airingEpisodeNumber: Double
                get() = nextAiringEpisode.first.toDouble()

            val airingTime: Long
                get() = nextAiringEpisode.second.times(1000L).minus(
                    Calendar.getInstance().timeInMillis,
                )
            val showPreviews: Boolean
                get() = anime.showPreviews()

            val showSummaries: Boolean
                get() = anime.showSummaries()

            /**
             * Applies the view filters to the list of episodes obtained from the database.
             * @return an observable of the list of episodes filtered and sorted.
             */
            private fun List<EpisodeList.Item>.applyFilters(anime: Anime): Sequence<EpisodeList.Item> {
                val unseenFilter = anime.unseenFilter
                val bookmarkedFilter = anime.bookmarkedFilter
                val fillermarkedFilter = anime.fillermarkedFilter
                return asSequence()
                    .filter { (episode) -> applyFilter(unseenFilter) { !episode.seen } }
                    .filter { (episode) -> applyFilter(bookmarkedFilter) { episode.bookmark } }
                    .filter { (episode) -> applyFilter(fillermarkedFilter) { episode.fillermark } }
                    .sortedWith { (episode1), (episode2) ->
                        getEpisodeSort(anime).invoke(
                            episode1,
                            episode2,
                        )
                    }
            }

            private fun List<AnimeSeasonItem>.applySeasonFilters(anime: Anime): Sequence<AnimeSeasonItem> {
                val unseenFilter = anime.seasonUnseenFilter
                val startedFilter = anime.seasonStartedFilter
                val completedFilter = anime.seasonCompletedFilter
                val bookmarkedFilter = anime.seasonBookmarkedFilter
                val fillermarkedFilter = anime.seasonFillermarkedFilter

                val comparator = getSeasonSortComparator(anime)
                    .let { if (anime.seasonSortDescending()) it.reversed() else it }
                    .thenComparator(seasonSortAlphabetically)

                return asSequence()
                    .filter { (season) -> applyFilter(unseenFilter) { !season.seen } }
                    .filter { (season) -> applyFilter(startedFilter) { season.hasStarted } }
                    .filter { (season) ->
                        applyFilter(completedFilter) { season.anime.status.toInt() == SAnime.COMPLETED }
                    }
                    .filter { (season) -> applyFilter(bookmarkedFilter) { season.hasBookmarks } }
                    .filter { (season) -> applyFilter(fillermarkedFilter) { season.hasFillermarks } }
                    .sortedWith(compareBy(comparator) { it.seasonAnime })
                    .map {
                        val itemAnime = it.seasonAnime.anime
                        AnimeSeasonItem(
                            seasonAnime = it.seasonAnime,
                            downloadCount = -1L,
                            unseenCount = if (anime.seasonUnseenOverlay) it.unseenCount else -1L,
                            isLocal = anime.seasonLocalOverlay && it.isLocal,
                            sourceLanguage = if (anime.seasonLangOverlay) it.sourceLanguage else "",
                            showContinueOverlay =
                            anime.seasonContinueOverlay &&
                                it.unseenCount > 0 &&
                                itemAnime.fetchType == FetchType.Episodes,
                        )
                    }
            }
        }
    }

    companion object {
        private const val MAX_ADAPTIVE_SOURCE_ATTEMPTS = 3
        private const val ADAPTIVE_SEARCH_TIMEOUT_MS = 8_000L
        private const val ADAPTIVE_EPISODE_LOAD_TIMEOUT_MS = 12_000L
    }
}

@Immutable
sealed class EpisodeList {
    @Immutable
    data class MissingCount(
        val id: String,
        val count: Int,
    ) : EpisodeList()

    @Immutable
    data class Item(
        val episode: Episode,
        val isDownloaded: Boolean,
        val selected: Boolean = false,
    ) : EpisodeList() {
        val id = episode.id
    }
}
