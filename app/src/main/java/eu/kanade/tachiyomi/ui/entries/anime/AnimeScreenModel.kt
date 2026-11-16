package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.tachiyomi.ui.entries.anime.model.canonicalId
import eu.kanade.tachiyomi.ui.entries.anime.model.requireSeasonSelection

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
import eu.kanade.domain.items.episode.interactor.SetSeenStatus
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
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadCache
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.torrent.service.TorrentServerService
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.source.anime.isSourceForTorrents
import eu.kanade.tachiyomi.ui.entries.anime.track.AnimeTrackItem
import eu.kanade.tachiyomi.ui.player.settings.GesturePreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackMutationResult
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackRefreshResult
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import eu.kanade.tachiyomi.util.AniChartApi
import eu.kanade.tachiyomi.util.episode.getNextUnseen
import eu.kanade.tachiyomi.util.removeCovers
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.AnimeRelationGroup
import tachiyomi.domain.entries.anime.model.NoSeasonsException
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
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.entries.anime.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Calendar
import kotlin.math.floor
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.tachiyomi.animesource.builtin.animekai.AnimeKaiSource
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesGroup
import eu.kanade.tachiyomi.ui.entries.anime.model.AnimeSeriesInstallment
import kotlinx.coroutines.flow.MutableStateFlow
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.toAnimeUpdate
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphTraverser
import tachiyomi.domain.entries.anime.model.franchise.TitleBasedFranchiseEngine
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.isFranchiseGraphFresh
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import eu.kanade.tachiyomi.ui.entries.anime.model.GroupingConfidence
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.domain.entries.anime.model.toSAnime
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import tachiyomi.domain.entries.anime.model.franchise.seasonProviderMapping
import tachiyomi.domain.entries.anime.model.franchise.SeasonResolutionSession
import tachiyomi.domain.entries.anime.model.franchise.SeasonProviderResolver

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
    val snackbarHostState: SnackbarHostState = SnackbarHostState(),
    val initialSeriesGroup: AnimeSeriesGroup? = null,
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
) : StateScreenModel<AnimeScreenModel.State>(State.Loading) {

    private val franchiseGraphTraverser: FranchiseGraphTraverser = FranchiseGraphTraverser(anilistMetadataService)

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
        screenModelScope.launchIO {
            currentAnimeId
                .flatMapLatest { id ->
                    combine(
                        getAnimeAndEpisodesAndSeasons.subscribe(id).distinctUntilChanged(),
                        downloadCache.changes,
                    ) { animeAndEpisodesAndSeasons, _ -> animeAndEpisodesAndSeasons }
                }
                .flowWithLifecycle(lifecycle)
                .collectLatest { (anime, episodes, seasons) ->
                    updateSuccessState {
                        if (anime.id == currentAnimeId.value && anime.id == it.anime.id && !it.isSwitchingSeason) {
                            it.copy(
                                anime = anime,
                                episodes = episodes.toEpisodeListItems(anime),
                                seasons = seasons.toAnimeSeasonItems(),
                                franchiseGraph = it.franchiseGraph ?: anime.getFranchiseGraph(),
                            )
                        } else {
                            it
                        }
                    }
                }
        }


        screenModelScope.launchIO {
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

            val cachedGraph = anime.getFranchiseGraph()
            val initialGraph = cachedGraph ?: initialSeriesGroup?.franchiseGraph
            var activeAnime = anime
            if (cachedGraph == null && initialGraph != null) {
                activeAnime = anime.withFranchiseGraph(initialGraph)
                screenModelScope.launchIO {
                    try {
                        updateAnime.await(AnimeUpdate(id = activeAnime.id, memo = activeAnime.memo))
                        logcat.logcat("YakusokuSeasonSwitch", LogPriority.DEBUG) {
                            "Hydrated and persisted franchise graph from initialSeriesGroup for anime ${activeAnime.id}: ${initialGraph.franchiseId}"
                        }
                    } catch (e: Exception) {
                        logcat(LogPriority.WARN, e) {
                            "[YakusokuSeasonSwitch] Failed to persist hydrated franchise graph for anime ${activeAnime.id}"
                        }
                    }
                }
            }
            val effectiveSeriesGroup = if (initialGraph != null && (cachedGraph == null || anime.isFranchiseGraphFresh())) {
                initialSeriesGroup?.takeIf { it.franchiseGraph == initialGraph }
                    ?: AnimeSeriesGrouper.buildGroupFromGraph(initialGraph, activeAnime.getAnilistId())
            } else {
                initialSeriesGroup?.takeIf { group ->
                    val confirmed = activeAnime.getAnilistId()
                    confirmed != null && group.installments.any { it.canonicalAnilistId == confirmed }
                }
            }

            val confirmedAnilistId = activeAnime.getAnilistId()
            val anilistIdStr = confirmedAnilistId?.let { "anilist_$it" }
            val initialInstallment = effectiveSeriesGroup?.installments?.firstOrNull { it.canonicalId == confirmedAnilistId }
                ?: effectiveSeriesGroup?.installments?.firstOrNull {
                it.id == "animekai_${activeAnime.url}" ||
                    it.id.removePrefix("animekai_") == activeAnime.url ||
                    it.id == "anidb_${activeAnime.url}" ||
                    it.id.removePrefix("anidb_") == activeAnime.url ||
                    (anilistIdStr != null && it.id == anilistIdStr) ||
                    it.id == activeAnime.url
            } ?: if (anilistIdStr != null) {
                effectiveSeriesGroup?.installments?.firstOrNull { it.id == anilistIdStr }
                    ?: effectiveSeriesGroup?.relatedMedia?.firstOrNull { it.id == anilistIdStr }
            } else {
                null
            }

            // Show what we have earlier
            mutableState.update {
                State.Success(
                    anime = activeAnime,
                    source = source,
                    isFromSource = isFromSource,
                    episodes = episodes,
                    seasons = seasons,
                    isRefreshingData = needRefreshInfo || needRefreshEpisode || needRefreshSeason,
                    dialog = null,
                    seriesGroup = effectiveSeriesGroup,
                    selectedInstallment = initialInstallment,
                    isSwitchingSeason = false,
                    franchiseGraph = initialGraph ?: effectiveSeriesGroup?.franchiseGraph,
                )
            }
            // Start observe tracking since it only needs animeId
            observeTrackers()

            observeRelatedAnime()
            syncRelatedAnime()

            // Immediate franchise discovery and metadata matching initiated at card tap time
            if (confirmedAnilistId != null) {
                discoverFranchiseGraph(activeAnime, confirmedAnilistId)
            } else {
                fetchAnilistMetadata(activeAnime)
            }
            if (initialGraph != null) {
                prewarmFranchiseMappings(activeAnime, initialGraph)
            }

            // Fetch info-episodes when needed
            if ((needRefreshInfo || needRefreshEpisode || needRefreshSeason) && screenModelScope.isActive) {
                fetchAllFromSource(
                    manualFetch = false,
                    fetchDetails = needRefreshInfo,
                    fetchEpisodes = needRefreshEpisode,
                    fetchSeasons = needRefreshSeason,
                )
            }

            // Initial loading finished
            updateSuccessState { it.copy(isRefreshingData = false) }
            if (confirmedAnilistId == null) {
                fetchAnilistMetadata(anime)
            }
        }
    }


    fun fetchAllFromSource(manualFetch: Boolean = true) {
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

    private var seasonSwitchJob: Job? = null
    private var pendingSeasonTarget: Int? = null
    private var seasonSwitchRequestId = 0L

    private data class DeferredSeasonRequest(
        val switchRequestId: Long,
        val animeId: Long,
        val target: AnimeSeriesInstallment,
        val confirmed: tachiyomi.domain.entries.anime.model.franchise.SeasonProviderChoice? = null,
    )
    private var pendingDeferredSeasonTarget: DeferredSeasonRequest? = null

    private fun checkDeferredSeasonSwitch(animeId: Long, graph: tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph) {
        val deferred = pendingDeferredSeasonTarget ?: return
        if (deferred.switchRequestId == seasonSwitchRequestId && deferred.animeId == animeId) {
            pendingDeferredSeasonTarget = null
            pendingSeasonTarget = null
            logcat.logcat("YakusokuSeasonSwitch", LogPriority.INFO) {
                "Completing deferred season switch for target=${deferred.target.id} (canonicalId=${deferred.target.canonicalId}) with verified graph: ${graph.franchiseId}"
            }
            switchSeasonInstallmentInternal(deferred.target, deferred.confirmed)
        }
    }

    private fun failDeferredSeasonSwitch(animeId: Long, errorMessage: String? = null) {
        val deferred = pendingDeferredSeasonTarget ?: return
        if (deferred.animeId == animeId) {
            val requestId = deferred.switchRequestId
            pendingDeferredSeasonTarget = null
            if (seasonSwitchRequestId == requestId) {
                pendingSeasonTarget = null
                updateSuccessState { it.copy(isSwitchingSeason = false) }
                screenModelScope.launch {
                    snackbarHostState.showSnackbar(errorMessage ?: "Season identity could not be verified. Current anime unchanged.")
                }
            }
        }
    }

    fun switchSeasonInstallment(target: AnimeSeriesInstallment) = switchSeasonInstallmentInternal(target)

    fun confirmSeasonProvider(choice: tachiyomi.domain.entries.anime.model.franchise.SeasonProviderChoice) {
        val current = successState ?: return
        val dialog = current.dialog as? Dialog.SelectSeasonProvider ?: return
        if (dialog.originId != current.anime.id || dialog.sourceId != current.source.id || dialog.account != seasonAccount()) {
            dismissDialog()
            screenModelScope.launch { snackbarHostState.showSnackbar("Season request changed. Select the season again.") }
            return
        }
        if (dialog.choices.none { it === choice }) return
        dismissDialog()
        switchSeasonInstallmentInternal(dialog.target, choice)
    }

    private fun seasonAccount(): String = runCatching {
        val preferences = Injekt.get<eu.kanade.domain.auth.service.AuthPreferences>()
        "${preferences.userId().get()}:${preferences.isLoggedIn().get()}:${preferences.isGuestMode().get()}"
    }.getOrDefault("local")

    private val seasonSwitchCoordinator by lazy {
        SeasonSwitchCoordinator(animeRepository, Injekt.get(), networkToLocalAnime, Injekt.get())
    }

    private fun switchSeasonInstallmentInternal(
        target: AnimeSeriesInstallment,
        confirmed: tachiyomi.domain.entries.anime.model.franchise.SeasonProviderChoice? = null,
    ) {
        val current = successState ?: return
        val graph = current.franchiseGraph ?: current.seriesGroup?.franchiseGraph ?: current.anime.getFranchiseGraph()
        val activeId = current.anime.getAnilistId() ?: current.selectedInstallment?.canonicalId ?: graph?.seedAnilistId ?: graph?.primaryAnilistId
        val targetId = target.canonicalId

        if (graph == null || activeId == null) {
            val inGroup = current.seriesGroup == null ||
                current.seriesGroup.installments.any { it.id == target.id || (targetId != null && it.canonicalId == targetId) } ||
                current.seriesGroup.relatedMedia.any { it.id == target.id || (targetId != null && it.canonicalId == targetId) }
            if (targetId == null || !inGroup) {
                logcat.logcat("YakusokuSeasonSwitch", LogPriority.WARN) {
                    "Rejected season mapping: anime=${current.anime.id}, activeId=$activeId, target=${target.id}, targetId=$targetId, franchise=${target.franchiseId}, graphFranchise=${graph?.franchiseId}: Canonical season identity is not ready and target not in displayed group"
                }
                screenModelScope.launch { snackbarHostState.showSnackbar("Season identity could not be verified. Current anime unchanged.") }
                return
            }

            // Defer selection until franchise graph is hydrated / discovered
            val switchRequestId = ++seasonSwitchRequestId
            pendingSeasonTarget = targetId
            pendingDeferredSeasonTarget = DeferredSeasonRequest(
                switchRequestId = switchRequestId,
                animeId = current.anime.id,
                target = target,
                confirmed = confirmed,
            )
            updateSuccessState { it.copy(isSwitchingSeason = true, dialog = null) }
            logcat.logcat("YakusokuSeasonSwitch", LogPriority.INFO) {
                "Deferred season switch for target=${target.id} (canonicalId=$targetId) while franchise graph is resolving: anime=${current.anime.id}, requestId=$switchRequestId"
            }

            val confirmedAnilistId = current.anime.getAnilistId() ?: activeId
            if (confirmedAnilistId != null) {
                discoverFranchiseGraph(current.anime, confirmedAnilistId)
            } else {
                fetchAnilistMetadata(current.anime, force = true)
            }
            return
        }

        val valid = runCatching { requireSeasonSelection(graph, activeId, current.seriesGroup, target) }
        if (valid.isFailure) {
            logcat.logcat("YakusokuSeasonSwitch", LogPriority.WARN) {
                "Rejected season mapping: anime=${current.anime.id}, activeId=$activeId, target=${target.id}, targetId=$targetId, franchise=${target.franchiseId}, graphFranchise=${graph.franchiseId}: ${valid.exceptionOrNull()?.message}"
            }
            screenModelScope.launch { snackbarHostState.showSnackbar("Season identity could not be verified. Current anime unchanged.") }
            if (current.isSwitchingSeason && pendingSeasonTarget == targetId) {
                updateSuccessState { it.copy(isSwitchingSeason = false) }
            }
            return
        }
        if (current.isSwitchingSeason && pendingSeasonTarget == targetId) return
        if (current.selectedInstallment?.id == target.id && current.episodes.isNotEmpty() && !current.isSwitchingSeason) return
        val acknowledgmentStart = System.nanoTime()
        pendingSeasonTarget = targetId
        val switchRequestId = ++seasonSwitchRequestId
        seasonSwitchJob?.cancel()
        anilistJob?.cancel()
        ++anilistMetadataRequestId
        franchiseDiscoveryJob?.cancel()
        ++franchiseDiscoveryRequestId
        anilistTrackingJob?.cancel()
        ++anilistTrackingRequestId
        prewarmJob?.cancel()
        val account = seasonAccount()
        val sourceUrl = (current.source as? AnimeHttpSource)?.baseUrl
        fun isCurrentRequest() = switchRequestId == seasonSwitchRequestId && seasonAccount() == account &&
            successState?.anime?.id == current.anime.id && successState?.source?.id == current.source.id &&
            (successState?.source as? AnimeHttpSource)?.baseUrl == sourceUrl
        updateSuccessState { it.copy(isSwitchingSeason = true, dialog = null, franchiseGraph = graph) }
        logcat.logcat("YakusokuSeasonSwitch", LogPriority.INFO) { "SeasonSwitch stage=ui_acknowledgment durationMs=${(System.nanoTime() - acknowledgmentStart) / 1_000_000}" }
        seasonSwitchJob = screenModelScope.launchIO {
            try {
                val source = current.source as? AnimeHttpSource ?: error("No compatible streaming provider")
                val activeAnime = if (activeId != null && current.anime.getAnilistId() == null) current.anime.withAnilistId(activeId) else current.anime
                val outcome = seasonSwitchCoordinator.switch(activeAnime, requireNotNull(graph), requireNotNull(targetId),
                    source, confirmed, ::isCurrentRequest)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                check(isCurrentRequest()) { "Season request is no longer current" }
                when (outcome) {
                    is SeasonSwitchOutcome.Choose -> updateSuccessState {
                        it.copy(isSwitchingSeason = false, dialog = Dialog.SelectSeasonProvider(current.anime.id,
                            source.id, account, target, outcome.choices), franchiseGraph = graph)
                    }
                    is SeasonSwitchOutcome.Loaded -> {
                        val episodes = outcome.episodes.toEpisodeListItems(outcome.anime)
                        tachiyomi.domain.entries.anime.model.franchise.SeasonSwitchTimings { stage, ms ->
                            logcat.logcat("YakusokuSeasonSwitch", LogPriority.INFO) { "SeasonSwitch stage=$stage durationMs=$ms" }
                        }.measure("ui_publication") {
                            updateSuccessState { it.copy(anime = outcome.anime, source = source, episodes = episodes, seasons = emptyList(),
                                selectedInstallment = target, isSwitchingSeason = false, anilistMedia = null, dialog = null, franchiseGraph = graph) }
                        }
                        currentAnimeId.value = outcome.anime.id
                        fetchAnilistMetadata(outcome.anime, force = false)
                    }
                }
            } catch (e: CancellationException) {
                if (switchRequestId == seasonSwitchRequestId) {
                    updateSuccessState { it.copy(isSwitchingSeason = false) }
                }
                throw e
            } catch (e: Exception) {
                if (e.message?.contains("Season request is no longer current") == true) {
                    if (switchRequestId == seasonSwitchRequestId) updateSuccessState { it.copy(isSwitchingSeason = false) }
                    return@launchIO
                }
                logcat(LogPriority.WARN, e) { "[YakusokuSeasonSwitch] Rejected season destination ${target.id}; preserving anime ${current.anime.id}" }
                if (switchRequestId == seasonSwitchRequestId) updateSuccessState { it.copy(isSwitchingSeason = false) }
                if (isCurrentRequest()) snackbarHostState.showSnackbar(
                    (e as? tachiyomi.domain.entries.anime.model.franchise.SeasonProviderException)?.message
                        ?: "Could not load this season. Current season unchanged. Try again.",
                )
            } finally {
                if (switchRequestId == seasonSwitchRequestId) pendingSeasonTarget = null
            }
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
        toggleFavorite(
            onRemoved = {
                screenModelScope.launch {
                    if (!hasDownloads()) return@launch
                    val result = snackbarHostState.showSnackbar(
                        message = context.stringResource(AYMR.strings.delete_downloads_for_anime),
                        actionLabel = context.stringResource(MR.strings.action_delete),
                        withDismissAction = true,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        deleteDownloads()
                    }
                }
            },
        )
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
                    }

                    // Automatic 'Default' or no categories
                    defaultCategoryId == 0L || categories.isEmpty() -> {
                        val result = updateAnime.awaitUpdateFavorite(anime.id, true)
                        if (!result) return@launchIO
                        moveAnimeToCategory(null)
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

    /**
     * Returns true if the anime has any downloads.
     */
    private fun hasDownloads(): Boolean {
        val anime = successState?.anime ?: return false
        return downloadManager.getDownloadCount(anime) > 0
    }

    /**
     * Deletes all the downloads for the anime.
     */
    private fun deleteDownloads() {
        val state = successState ?: return
        downloadManager.deleteAnime(state.anime, state.source)
    }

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
        if (anime.favorite) return

        screenModelScope.launchIO {
            updateAnime.awaitUpdateFavorite(anime.id, true)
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
            val downloaded = if (isLocal) {
                true
            } else {
                downloadManager.isEpisodeDownloaded(
                    episode.name,
                    episode.scanlator,
                    anime.title,
                    anime.source,
                )
            }
            EpisodeList.Item(
                episode = episode,
                isDownloaded = downloaded,
                selected = episode.id in selectedEpisodeIds,
            )
        }
    }

    private fun List<SeasonAnime>.toAnimeSeasonItems(): List<AnimeSeasonItem> {
        return map { seasonAnime ->
            AnimeSeasonItem(
                seasonAnime = seasonAnime,
                downloadCount = downloadManager.getDownloadCount(seasonAnime.anime).toLong(),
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
        return getEpisodesByAnimeId.await(anime.id).getNextUnseen(anime, downloadManager)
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
    fun setDownloadedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.EPISODE_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Anime.EPISODE_SHOW_NOT_DOWNLOADED
        }

        screenModelScope.launchNonCancellable {
            setAnimeEpisodeFlags.awaitSetDownloadedFilter(anime, flag)
        }
    }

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
    fun setSeasonDownloadedFilter(state: TriState) {
        val anime = successState?.anime ?: return

        val flag = when (state) {
            TriState.DISABLED -> Anime.SHOW_ALL
            TriState.ENABLED_IS -> Anime.SEASON_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Anime.SEASON_SHOW_NOT_DOWNLOADED
        }

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetDownloadedFilter(anime, flag)
        }
    }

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
    fun setSeasonDownloadOverlay(visible: Boolean) {
        val anime = successState?.anime ?: return

        screenModelScope.launchNonCancellable {
            setAnimeSeasonFlags.awaitSetDownloadedOverlay(anime, visible)
        }
    }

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
        data class SelectSeasonProvider(
            val originId: Long, val sourceId: Long, val account: String, val target: AnimeSeriesInstallment,
            val choices: List<tachiyomi.domain.entries.anime.model.franchise.SeasonProviderChoice>,
        ) : Dialog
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
                            discoverFranchiseGraph(updatedAnime, media.id, seedMedia = media, force = force)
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
                        failDeferredSeasonSwitch(targetAnime.id, "Ambiguous franchise match. Select candidate to proceed.")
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
                        failDeferredSeasonSwitch(targetAnime.id, "No Anilist metadata match found for franchise.")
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
                        failDeferredSeasonSwitch(targetAnime.id, "Error fetching metadata for franchise.")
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
        franchiseDiscoveryJob?.cancel()
        ++franchiseDiscoveryRequestId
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
                        seriesGroup = null,
                        selectedInstallment = null,
                    )
                } else {
                    currentState
                }
            }
            if (successState?.anime?.id == targetId) {
                refreshAnilistTracking(updatedAnime, force = true)
                discoverFranchiseGraph(updatedAnime, candidate.id, seedMedia = candidate, force = true)
            }
        }
    }

    private var franchiseDiscoveryJob: Job? = null
    private var franchiseDiscoveryRequestId: Long = 0L
    private var activeDiscoveryAnimeId: Long? = null
    private var activeDiscoveryAnilistId: Int? = null

    fun discoverFranchiseGraph(
        anime: Anime,
        anilistId: Int,
        seedMedia: AnilistMedia? = null,
        force: Boolean = false,
    ) {
        val cachedGraph = anime.getFranchiseGraph()
        if (!force && cachedGraph != null && anime.isFranchiseGraphFresh()) {
            val seriesGroup = AnimeSeriesGrouper.buildGroupFromGraph(cachedGraph, anilistId)
            updateSuccessState { currentState ->
                if (currentState.anime.id == anime.id && currentState.anime.getAnilistId() == anilistId) {
                    val allInstallments = seriesGroup.installments + seriesGroup.relatedMedia
                    val initialInstallment = allInstallments.firstOrNull {
                        it.canonicalId == anilistId ||
                            it.id == "animekai_${anime.url}" ||
                            it.id.removePrefix("animekai_") == anime.url ||
                            it.id == "anidb_${anime.url}" ||
                            it.id.removePrefix("anidb_") == anime.url ||
                            it.id == "anilist_$anilistId" ||
                            it.id == anime.url
                    } ?: seriesGroup.defaultInstallment ?: allInstallments.firstOrNull()

                    val matchingInstallment = allInstallments.firstOrNull { inst ->
                        currentState.selectedInstallment?.let { prev ->
                            (prev.canonicalId != null && inst.canonicalId == prev.canonicalId) || inst.id == prev.id
                        } == true
                    } ?: initialInstallment

                    currentState.copy(
                        seriesGroup = seriesGroup,
                        selectedInstallment = matchingInstallment,
                        franchiseGraph = cachedGraph,
                    )
                } else {
                    currentState
                }
            }
            prewarmFranchiseMappings(anime, cachedGraph)
            checkDeferredSeasonSwitch(anime.id, cachedGraph)
            return
        }

        if (!force && franchiseDiscoveryJob?.isActive == true && activeDiscoveryAnimeId == anime.id && activeDiscoveryAnilistId == anilistId) {
            return
        }

        val requestId = ++franchiseDiscoveryRequestId
        franchiseDiscoveryJob?.cancel()
        activeDiscoveryAnimeId = anime.id
        activeDiscoveryAnilistId = anilistId

        franchiseDiscoveryJob = screenModelScope.launchIO {
            try {
                val graph = TitleBasedFranchiseEngine.discoverFranchiseGraph(
                    seedAnilistId = anilistId,
                    seedMedia = seedMedia,
                    anilistMetadataService = anilistMetadataService,
                )
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (requestId != franchiseDiscoveryRequestId || successState?.anime?.id != anime.id || successState?.anime?.getAnilistId() != anilistId) return@launchIO
                val updatedAnime = (successState?.anime ?: anime).withFranchiseGraph(graph)
                updateAnime.await(
                    AnimeUpdate(
                        id = anime.id,
                        memo = updatedAnime.memo,
                    ),
                )
                val seriesGroup = AnimeSeriesGrouper.buildGroupFromGraph(graph, anilistId)
                updateSuccessState { currentState ->
                    if (currentState.anime.id == anime.id && currentState.anime.getAnilistId() == anilistId && requestId == franchiseDiscoveryRequestId) {
                        val allInstallments = seriesGroup.installments + seriesGroup.relatedMedia
                        val initialInstallment = allInstallments.firstOrNull {
                            it.canonicalId == anilistId ||
                                it.id == "animekai_${updatedAnime.url}" ||
                                it.id.removePrefix("animekai_") == updatedAnime.url ||
                                it.id == "anidb_${updatedAnime.url}" ||
                                it.id.removePrefix("anidb_") == updatedAnime.url ||
                                it.id == "anilist_$anilistId" ||
                                it.id == updatedAnime.url
                        } ?: seriesGroup.defaultInstallment ?: allInstallments.firstOrNull()

                        val matchingInstallment = allInstallments.firstOrNull { inst ->
                            currentState.selectedInstallment?.let { prev ->
                                (prev.canonicalId != null && inst.canonicalId == prev.canonicalId) || inst.id == prev.id
                            } == true
                        } ?: initialInstallment

                        currentState.copy(
                            anime = updatedAnime,
                            seriesGroup = seriesGroup,
                            selectedInstallment = matchingInstallment,
                            franchiseGraph = graph,
                        )
                    } else {
                        currentState
                    }
                }
                prewarmFranchiseMappings(updatedAnime, graph)
                checkDeferredSeasonSwitch(anime.id, graph)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                logcat(LogPriority.WARN, e) { "Failed to discover franchise graph for anime ${anime.id} (anilistId=$anilistId)" }
                failDeferredSeasonSwitch(anime.id, "Failed to discover franchise graph for season switch.")
            } finally {
                if (requestId == franchiseDiscoveryRequestId) {
                    activeDiscoveryAnimeId = null
                    activeDiscoveryAnilistId = null
                }
            }
        }
    }

    private var prewarmJob: Job? = null
    private val inFlightPrewarmKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    private fun prewarmFranchiseMappings(
        activeAnime: Anime,
        graph: tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph,
    ) {
        val source = (successState?.source ?: sourceManager.getOrStub(activeAnime.source)) as? AnimeHttpSource ?: return
        val activeId = activeAnime.getAnilistId() ?: return
        val canon = graph.canonSeasons
        val activeNode = canon.firstOrNull { it.anilistId == activeId }
        val adjacentIds = listOfNotNull(activeNode?.prequels?.firstOrNull(), activeNode?.sequels?.firstOrNull()).toSet()

        // Priority order: selected -> adjacent -> remaining mainline -> movies/specials
        val prioritizedTargets = LinkedHashSet<Int>().apply {
            addAll(adjacentIds)
            addAll(canon.map { it.anilistId })
            addAll(graph.relatedMedia.map { it.anilistId })
        }.filter { it != activeId }

        if (prioritizedTargets.isEmpty()) return

        prewarmJob?.cancel()
        prewarmJob = screenModelScope.launchIO {
            val metadataSemaphore = Semaphore(3)
            val providerSemaphore = Semaphore(2)

            for (targetId in prioritizedTargets) {
                if (!isActive) break
                val key = "${source.id}:${source.baseUrl}:${graph.franchiseId}:$targetId"
                if (!inFlightPrewarmKeys.add(key)) continue

                launch {
                    try {
                        // 1. Prewarm metadata with bounded concurrency
                        metadataSemaphore.withPermit {
                            if (!isActive) return@withPermit
                            try {
                                anilistMetadataService.getAnimeById(targetId)
                            } catch (_: Throwable) {}
                        }

                        // 2. Prewarm source-specific provider mapping with bounded concurrency
                        providerSemaphore.withPermit {
                            if (!isActive) return@withPermit
                            try {
                                val session = SeasonResolutionSession()
                                val resolver = SeasonProviderResolver(
                                    source = source,
                                    knownIdentity = { url -> animeRepository.getAnimeByUrlAndSourceId(url, source.id)?.getAnilistId() },
                                    session = session,
                                )
                                val cached = activeAnime.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId)
                                if (cached == null) {
                                    resolver.resolve(
                                        graph = graph,
                                        activeId = activeId,
                                        targetId = targetId,
                                        cached = null,
                                        confirmed = null,
                                        currentCatalog = activeAnime.toSAnime(),
                                        isCurrent = { isActive },
                                    )
                                }
                            } catch (_: Throwable) {
                                // Silent fallback: background prewarming must never disrupt UI
                            }
                        }
                    } finally {
                        inFlightPrewarmKeys.remove(key)
                    }
                }
            }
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
                    if (result is AnilistTrackRefreshResult.Error && currentState.anilistTrackingState is AnilistTrackRefreshResult.Tracked) {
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
            val anilistTrackingState: AnilistTrackRefreshResult? = null,
            val trackItems: List<AnimeTrackItem> = emptyList(),
            val nextAiringEpisode: Pair<Int, Long> = Pair(
                anime.nextEpisodeToAir,
                anime.nextEpisodeAiringAt,
            ),
            val seriesGroup: AnimeSeriesGroup? = null,
            val selectedInstallment: AnimeSeriesInstallment? = null,
            val isSwitchingSeason: Boolean = false,
            val franchiseGraph: tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph? = null,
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
                val isLocalAnime = anime.isLocal()
                val unseenFilter = anime.unseenFilter
                val downloadedFilter = anime.downloadedFilter
                val bookmarkedFilter = anime.bookmarkedFilter
                val fillermarkedFilter = anime.fillermarkedFilter
                return asSequence()
                    .filter { (episode) -> applyFilter(unseenFilter) { !episode.seen } }
                    .filter { (episode) -> applyFilter(bookmarkedFilter) { episode.bookmark } }
                    .filter { (episode) -> applyFilter(fillermarkedFilter) { episode.fillermark } }
                    .filter { applyFilter(downloadedFilter) { it.isDownloaded || isLocalAnime } }
                    .sortedWith { (episode1), (episode2) ->
                        getEpisodeSort(anime).invoke(
                            episode1,
                            episode2,
                        )
                    }
            }

            private fun List<AnimeSeasonItem>.applySeasonFilters(anime: Anime): Sequence<AnimeSeasonItem> {
                val unseenFilter = anime.seasonUnseenFilter
                val downloadedFilter = anime.seasonDownloadedFilter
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
                    .filter { applyFilter(downloadedFilter) { it.downloadCount > 0 || it.seasonAnime.anime.isLocal() } }
                    .sortedWith(compareBy(comparator) { it.seasonAnime })
                    .map {
                        val itemAnime = it.seasonAnime.anime
                        AnimeSeasonItem(
                            seasonAnime = it.seasonAnime,
                            downloadCount = if (anime.seasonDownloadedOverlay) it.downloadCount else -1L,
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
