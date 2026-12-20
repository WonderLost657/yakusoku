package eu.kanade.tachiyomi.ui.entries.manga

import android.content.Context
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.util.fastAny
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.flowWithLifecycle
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import eu.kanade.core.preference.asState
import eu.kanade.core.util.addOrRemove
import eu.kanade.core.util.insertSeparators
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.interactor.GetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.SetExcludedScanlators
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.entries.manga.model.chaptersFiltered
import eu.kanade.domain.entries.manga.model.downloadedFilter
import eu.kanade.domain.entries.manga.model.toSManga
import eu.kanade.domain.items.chapter.model.toSChapter
import eu.kanade.domain.items.chapter.interactor.GetAvailableScanlators
import eu.kanade.domain.items.chapter.interactor.SetReadStatus
import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.track.manga.interactor.AddMangaTracks
import eu.kanade.domain.track.manga.interactor.RefreshMangaTracks
import eu.kanade.domain.track.manga.interactor.TrackChapter
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.entries.DownloadAction
import eu.kanade.presentation.entries.manga.components.ChapterDownloadAction
import eu.kanade.presentation.util.formattedMessage
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadCache
import eu.kanade.tachiyomi.data.download.manga.MangaDownloadManager
import eu.kanade.tachiyomi.data.download.manga.model.MangaDownload
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.track.EnhancedMangaTracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.manga.isLocalOrStub
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.util.chapter.getNextUnread
import eu.kanade.tachiyomi.util.removeCovers
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import mihon.domain.items.chapter.interactor.FilterChaptersForDownload
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.core.common.preference.TriState
import tachiyomi.core.common.preference.mapAsCheckboxState
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.category.manga.interactor.GetMangaCategories
import tachiyomi.domain.category.manga.interactor.SetMangaCategories
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.entries.applyFilter
import tachiyomi.domain.entries.manga.interactor.GetDuplicateLibraryManga
import tachiyomi.domain.entries.manga.interactor.GetMangaByUrlAndSourceId
import tachiyomi.domain.entries.manga.interactor.GetMangaWithChapters
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.interactor.SetMangaChapterFlags
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.repository.MangaRepository
import tachiyomi.domain.items.chapter.interactor.SetMangaDefaultChapterFlags
import tachiyomi.domain.items.chapter.interactor.UpdateChapter
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.ChapterUpdate
import tachiyomi.domain.items.chapter.model.NoChaptersException
import tachiyomi.domain.items.chapter.service.calculateChapterGap
import tachiyomi.domain.items.chapter.service.getChapterSort
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.entries.manga.LocalMangaSource
import tachiyomi.source.local.entries.manga.isLocal
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.floor

class MangaScreenModel(
    private val context: Context,
    private val lifecycle: Lifecycle,
    private val mangaId: Long,
    private val isFromSource: Boolean,
    private val libraryPreferences: LibraryPreferences = Injekt.get(),
    private val trackPreferences: TrackPreferences = Injekt.get(),
    readerPreferences: ReaderPreferences = Injekt.get(),
    private val trackerManager: TrackerManager = Injekt.get(),
    private val trackChapter: TrackChapter = Injekt.get(),
    private val downloadManager: MangaDownloadManager = Injekt.get(),
    private val downloadCache: MangaDownloadCache = Injekt.get(),
    private val getMangaAndChapters: GetMangaWithChapters = Injekt.get(),
    private val getDuplicateLibraryManga: GetDuplicateLibraryManga = Injekt.get(),
    private val getAvailableScanlators: GetAvailableScanlators = Injekt.get(),
    private val getExcludedScanlators: GetExcludedScanlators = Injekt.get(),
    private val setExcludedScanlators: SetExcludedScanlators = Injekt.get(),
    private val setMangaChapterFlags: SetMangaChapterFlags = Injekt.get(),
    private val setMangaDefaultChapterFlags: SetMangaDefaultChapterFlags = Injekt.get(),
    private val setReadStatus: SetReadStatus = Injekt.get(),
    private val updateChapter: UpdateChapter = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val syncChaptersWithSource: SyncChaptersWithSource = Injekt.get(),
    private val getCategories: GetMangaCategories = Injekt.get(),
    private val getTracks: GetMangaTracks = Injekt.get(),
    private val addTracks: AddMangaTracks = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val mangaRepository: MangaRepository = Injekt.get(),
    private val filterChaptersForDownload: FilterChaptersForDownload = Injekt.get(),
    val snackbarHostState: SnackbarHostState = SnackbarHostState(),
    private val sourceManager: MangaSourceManager = Injekt.get(),
    private val extensionManager: MangaExtensionManager? = runCatching { Injekt.get<MangaExtensionManager>() }.getOrNull(),
    private val sourcePreferences: SourcePreferences? = runCatching { Injekt.get<SourcePreferences>() }.getOrNull(),
    private val basePreferences: BasePreferences? = runCatching { Injekt.get<BasePreferences>() }.getOrNull(),
    private val readingStore: ReadingStore? = runCatching { Injekt.get<ReadingStore>() }.getOrNull(),
    private val networkToLocalManga: NetworkToLocalManga? = runCatching { Injekt.get<NetworkToLocalManga>() }.getOrNull(),
    private val getMangaByUrlAndSourceId: GetMangaByUrlAndSourceId? = runCatching { Injekt.get<GetMangaByUrlAndSourceId>() }.getOrNull(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : StateScreenModel<MangaScreenModel.State>(State.Loading) {

    private val successState: State.Success?
        get() = state.value as? State.Success

    val manga: Manga?
        get() = successState?.manga

    val activeSourceManga: Manga?
        get() = successState?.activeSourceManga

    val source: MangaSource?
        get() = successState?.source

    private val isFavorited: Boolean
        get() = manga?.favorite ?: false

    private val allChapters: List<ChapterList.Item>?
        get() = successState?.chapters

    private val filteredChapters: List<ChapterList.Item>?
        get() = successState?.processedChapters

    private fun LibraryPreferences.ChapterSwipeAction.onlineOnly() =
        if (this == LibraryPreferences.ChapterSwipeAction.Download) LibraryPreferences.ChapterSwipeAction.Disabled else this

    val chapterSwipeStartAction = libraryPreferences.swipeChapterEndAction().get().onlineOnly()
    val chapterSwipeEndAction = libraryPreferences.swipeChapterStartAction().get().onlineOnly()
    var autoTrackState = trackPreferences.autoUpdateTrackOnMarkRead().get()

    private val skipFiltered by readerPreferences.skipFiltered().asState(screenModelScope)

    val isUpdateIntervalEnabled =
        LibraryPreferences.ENTRY_OUTSIDE_RELEASE_PERIOD in libraryPreferences.autoUpdateItemRestrictions().get()

    private val selectedPositions: Array<Int> = arrayOf(-1, -1) // first and last selected index in list
    private val selectedChapterIds: HashSet<Long> = HashSet()

    internal var isFromChangeCategory: Boolean = false

    private var observeSourcesJob: Job? = null
    private var adaptiveSourceJob: Job? = null
    private var sourceLoadJob: Job? = null
    private var activeSourceChaptersJob: Job? = null
    private var manualSearchJob: Job? = null
    private var sourceOperation = 0L
    @Volatile
    private var disposed = false
    @Volatile
    private var manualSelectionLocked = false
    @Volatile
    private var activeSourceMangaId = mangaId
    @Volatile
    private var lastAdaptiveSelectionKey: Set<Long>? = null
    private val sourceSwitchMutex = Mutex()

    internal val autoOpenTrack: Boolean
        get() = successState?.trackingAvailable == true && trackPreferences.trackOnAddingToLibrary().get()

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

    init {
        screenModelScope.launch(ioDispatcher) {
            combine(
                getMangaAndChapters.subscribe(mangaId, applyScanlatorFilter = true).distinctUntilChanged(),
                downloadCache.changes,
                downloadManager.queueState,
            ) { mangaAndChapters, _, _ -> mangaAndChapters }
                .flowWithLifecycle(lifecycle)
                .collectLatest { (manga, chapters) ->
                    updateSuccessState {
                        if (activeSourceMangaId == mangaId) {
                            it.copy(
                                manga = manga,
                                activeSourceManga = manga,
                                chapters = chapters.toChapterListItems(manga),
                            )
                        } else {
                            it.copy(manga = manga)
                        }
                    }
                }
        }

        screenModelScope.launch(ioDispatcher) {
            getExcludedScanlators.subscribe(mangaId)
                .flowWithLifecycle(lifecycle)
                .distinctUntilChanged()
                .collectLatest { excludedScanlators ->
                    updateSuccessState {
                        it.copy(excludedScanlators = excludedScanlators)
                    }
                }
        }

        screenModelScope.launch(ioDispatcher) {
            getAvailableScanlators.subscribe(mangaId)
                .flowWithLifecycle(lifecycle)
                .distinctUntilChanged()
                .collectLatest { availableScanlators ->
                    updateSuccessState {
                        it.copy(availableScanlators = availableScanlators)
                    }
                }
        }

        observeDownloads()

        screenModelScope.launch(ioDispatcher) {
            val manga = getMangaAndChapters.awaitManga(mangaId)
            val chapters = getMangaAndChapters.awaitChapters(mangaId, applyScanlatorFilter = true)
                .toChapterListItems(manga)

            if (!manga.favorite) {
                setMangaDefaultChapterFlags.await(manga)
            }

            val needRefreshInfo = !manga.initialized
            val needRefreshChapter = chapters.isEmpty()

            // Show what we have immediately so details remain responsive.
            mutableState.update {
                State.Success(
                    manga = manga,
                    activeSourceManga = manga,
                    source = sourceManager.getOrStub(manga.source),
                    selectedSourceId = manga.source.takeIf { id -> id != LocalMangaSource.ID },
                    isFromSource = isFromSource,
                    chapters = chapters,
                    availableScanlators = getAvailableScanlators.await(mangaId),
                    excludedScanlators = getExcludedScanlators.await(mangaId),
                    isRefreshingData = needRefreshInfo || needRefreshChapter,
                    dialog = null,
                )
            }

            // Start observe tracking since it only needs mangaId
            observeTrackers()
            observeAvailableExtensionSources(manga)

            val deferInitialChapterFetch = !manga.isLocal() &&
                !isFromSource &&
                isAdaptiveAutoSelectEnabled() &&
                extensionManager?.installedExtensionsFlow?.value?.isNotEmpty() == true

            // Fetch info-chapters when needed
            if (screenModelScope.isActive) {
                refreshSource(needRefreshInfo, needRefreshChapter && !deferInitialChapterFetch, false)
            }

            // Initial loading finished
            updateSuccessState { it.copy(isRefreshingData = false) }
        }
    }

    override fun onDispose() {
        synchronized(this) { disposed = true }
        observeSourcesJob?.cancel()
        adaptiveSourceJob?.cancel()
        sourceLoadJob?.cancel()
        activeSourceChaptersJob?.cancel()
        manualSearchJob?.cancel()
        super.onDispose()
    }

    private fun isProfileActive(): Boolean = !disposed && readingStore?.hasCurrentOwner() != false

    private fun isAdaptiveAutoSelectEnabled(): Boolean {
        if (!isProfileActive()) return false
        val autoSelect = runCatching { sourcePreferences?.autoSelectPreferredMangaSource()?.get() }.getOrNull() ?: false
        if (!autoSelect) return false
        if (runCatching { basePreferences?.incognitoMode()?.get() == true }.getOrDefault(false)) return false
        return readingStore != null
    }

    @Synchronized
    private fun updateSourceOperation(operation: Long, update: (State.Success) -> State.Success) {
        if (operation == sourceOperation && isProfileActive()) updateSuccessState(update)
    }

    @Synchronized
    private fun isCurrentSourceOperation(operation: Long): Boolean = operation == sourceOperation && isProfileActive()

    private fun observeAvailableExtensionSources(primaryManga: Manga) {
        val extManager = extensionManager ?: return
        val prefs = sourcePreferences ?: return
        observeSourcesJob?.cancel()
        observeSourcesJob = screenModelScope.launch(ioDispatcher) {
            combine(
                extManager.installedExtensionsFlow,
                prefs.disabledMangaSources().changes(),
            ) { installed, disabledSet ->
                val sources = installed.flatMap { ext ->
                    if (!MangaExtensionLoader.supportsLibraryVersion(ext.libVersion)) {
                        emptyList()
                    } else {
                        ext.sources.filter { source ->
                            source.id.toString() !in disabledSet && !source.isLocalOrStub()
                        }
                    }
                }.distinctBy { it.id }
                Triple(installed, disabledSet, sources)
            }.collectLatest { (installed, disabledSet, sources) ->
                if (!isProfileActive()) return@collectLatest
                val latestManga = runCatching { getMangaAndChapters.awaitManga(mangaId) }.getOrDefault(primaryManga)
                val isLocalManga = latestManga.isLocal()
                val savedManualId = prefs.mangaSelectedSourceId(mangaId).get().takeIf { it != -1L }
                val manualOverrideId = savedManualId?.takeIf { id -> sources.any { it.id == id } }
                val existingFallbackId = latestManga.source.takeIf {
                    it != LocalMangaSource.ID && sources.any { src -> src.id == it }
                }

                if (isLocalManga) {
                    adaptiveSourceJob?.cancel()
                    updateSuccessState { success ->
                        success.copy(
                            availableExtensionSources = sources,
                            selectedSourceId = null,
                        )
                    }
                    return@collectLatest
                }

                if (manualOverrideId != null) {
                    adaptiveSourceJob?.cancel()
                    manualSelectionLocked = true
                    val currentState = successState ?: return@collectLatest
                    updateSuccessState { it.copy(availableExtensionSources = sources) }
                    if (currentState.selectedSourceId != manualOverrideId || currentState.chapters.isEmpty()) {
                        applySelectedSource(
                            sourceId = manualOverrideId,
                            persistManualSelection = false,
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
                val autoSelectAllowed = !manualSelectionLocked &&
                    !(isFromSource && existingFallbackId != null) &&
                    isAdaptiveAutoSelectEnabled() &&
                    sources.isNotEmpty()

                if (autoSelectAllowed) {
                    if (lastAdaptiveSelectionKey == sourceIds && currentSelectedStillValid) {
                        updateSuccessState { it.copy(availableExtensionSources = sources) }
                        return@collectLatest
                    }
                    lastAdaptiveSelectionKey = sourceIds
                    updateSuccessState { it.copy(availableExtensionSources = sources) }
                    startAdaptiveSourceSelection(
                        primaryManga = latestManga,
                        installed = installed,
                        disabledSet = disabledSet,
                        eligibleSources = sources,
                        fallbackSourceId = existingFallbackId,
                    )
                } else {
                    updateSuccessState { it.copy(availableExtensionSources = sources) }
                    if (!currentSelectedStillValid || currentState.activeSourceManga.id != mangaId) {
                        revertToPrimarySource(latestManga, existingFallbackId)
                    }
                }
            }
        }
    }

    fun selectSource(sourceId: Long?) {
        manualSelectionLocked = sourceId != null
        adaptiveSourceJob?.cancel()
        applySelectedSource(
            sourceId = sourceId,
            persistManualSelection = true,
        )
    }

    private fun startAdaptiveSourceSelection(
        primaryManga: Manga,
        installed: List<MangaExtension.Installed>,
        disabledSet: Set<String>,
        eligibleSources: List<MangaSource>,
        fallbackSourceId: Long?,
    ) {
        adaptiveSourceJob?.cancel()
        val store = readingStore ?: return
        val prefs = sourcePreferences ?: return
        val operation = synchronized(this) { ++sourceOperation }

        adaptiveSourceJob = screenModelScope.launch(ioDispatcher) {
            try {
                val usageStats = runCatching { store.successfulSourceUsageStats() }.getOrDefault(emptyList())
                coroutineContext.ensureActive()
                if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch

                val enabledLanguages = runCatching { prefs.mangaLanguages().get() }.getOrDefault(emptySet())
                val showNsfw = runCatching { prefs.showNsfwSource().get() }.getOrDefault(true)
                val ranked = MangaAdaptiveSourceSelector.rankCandidates(
                    installedExtensions = installed,
                    usageStats = usageStats,
                    disabledSources = disabledSet,
                    enabledLanguages = enabledLanguages,
                    showNsfwSource = showNsfw,
                )

                val currentPrimary = runCatching { getMangaAndChapters.awaitManga(mangaId) }.getOrDefault(primaryManga)
                val savedManual = prefs.mangaSelectedSourceId(mangaId).get().takeIf { it != -1L }
                if ((savedManual != null && eligibleSources.any { it.id == savedManual }) ||
                    manualSelectionLocked ||
                    !isCurrentSourceOperation(operation)
                ) {
                    return@launch
                }

                if (ranked.isEmpty()) {
                    applyAdaptiveFallback(currentPrimary, fallbackSourceId, operation)
                    return@launch
                }

                val trackTitles = runCatching { getTracks.await(mangaId).map { it.title } }
                    .getOrDefault(emptyList())
                    .filter { it.isNotBlank() }

                for (candidate in ranked.take(MAX_ADAPTIVE_SOURCE_ATTEMPTS)) {
                    coroutineContext.ensureActive()
                    if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch
                    if (eligibleSources.none { it.id == candidate.source.id }) continue

                    if (candidate.source.id == currentPrimary.source) {
                        val existingChapters = getMangaAndChapters.awaitChapters(mangaId, applyScanlatorFilter = true)
                        if (existingChapters.isNotEmpty()) {
                            activatePrimarySource(currentPrimary, candidate.source, existingChapters, operation)
                            return@launch
                        }
                        val fetched = tryLoadChaptersForManga(currentPrimary, candidate.source)
                        coroutineContext.ensureActive()
                        if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch
                        if (!fetched.isNullOrEmpty()) {
                            activatePrimarySource(currentPrimary, candidate.source, fetched, operation)
                            return@launch
                        }
                        continue
                    }

                    val matchedManga = resolveCandidateMangaForAutoSelect(
                        primaryManga = currentPrimary,
                        candidateSource = candidate.source,
                        verifiedAliases = trackTitles,
                        operation = operation,
                    ) ?: continue

                    coroutineContext.ensureActive()
                    if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch

                    val loadedChapters = tryLoadChaptersForManga(matchedManga, candidate.source)
                    coroutineContext.ensureActive()
                    if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return@launch

                    if (!loadedChapters.isNullOrEmpty()) {
                        activateAlternateSource(matchedManga, candidate.source, loadedChapters, operation)
                        return@launch
                    }
                }

                if (!manualSelectionLocked && isCurrentSourceOperation(operation)) {
                    applyAdaptiveFallback(currentPrimary, fallbackSourceId, operation)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logcat(LogPriority.ERROR, e) { "Adaptive manga source selection linkage error; using fallback" }
                if (!manualSelectionLocked && isCurrentSourceOperation(operation)) {
                    applyAdaptiveFallback(primaryManga, fallbackSourceId, operation)
                }
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Adaptive manga source selection failed; using fallback" }
                if (!manualSelectionLocked && isCurrentSourceOperation(operation)) {
                    applyAdaptiveFallback(primaryManga, fallbackSourceId, operation)
                }
            }
        }
    }

    private sealed interface CandidateResolution {
        data class Resolved(val manga: Manga) : CandidateResolution
        data class Unmatched(val outcome: MangaMatchOutcome) : CandidateResolution
    }

    private suspend fun resolveCandidateMangaForAutoSelect(
        primaryManga: Manga,
        candidateSource: MangaSource,
        verifiedAliases: List<String>,
        operation: Long,
    ): Manga? = (
        resolveCandidateManga(
            primaryManga = primaryManga,
            candidateSource = candidateSource,
            verifiedAliases = verifiedAliases,
            operation = operation,
            searchTimeoutMs = ADAPTIVE_SEARCH_TIMEOUT_MS,
            abortOnManualLock = true,
        ) as? CandidateResolution.Resolved
        )?.manga

    private suspend fun resolveCandidateManga(
        primaryManga: Manga,
        candidateSource: MangaSource,
        verifiedAliases: List<String>,
        operation: Long,
        searchTimeoutMs: Long?,
        abortOnManualLock: Boolean,
    ): CandidateResolution {
        val prefs = sourcePreferences
        val cachedUrl = prefs?.mangaProviderUrl(mangaId, candidateSource.id)?.get()?.takeIf { it.isNotBlank() }
        var matchedSManga: SManga? = null
        val resolvedUrl = if (cachedUrl != null) {
            cachedUrl
        } else {
            if (candidateSource !is CatalogueSource) {
                return CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
            }
            val queries = MangaSourceSearchQueries.build(
                primaryTitle = primaryManga.title,
                synonyms = verifiedAliases,
            )
            val outcome = MangaSourceSearchQueries.searchWithCascade(
                source = candidateSource,
                queries = queries,
                target = primaryManga,
                verifiedAliases = verifiedAliases,
                timeoutMs = searchTimeoutMs,
                shouldAbort = { (abortOnManualLock && manualSelectionLocked) || !isCurrentSourceOperation(operation) },
                executeSearch = { src, query ->
                    withContext(ioDispatcher) {
                        src.getSearchManga(1, query, src.getFilterList()).mangas
                    }
                },
            )
            if ((abortOnManualLock && manualSelectionLocked) || !isCurrentSourceOperation(operation)) {
                return CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
            }
            if (outcome !is MangaMatchOutcome.Matched) {
                return CandidateResolution.Unmatched(outcome)
            }
            val matched = outcome.candidate
            matchedSManga = matched
            if (matched.url.isBlank()) {
                return CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
            }
            matched.url
        }

        // Verify details compatibility if creator metadata was absent during search (skip for user-bound URLs)
        val initialMatch = matchedSManga
        if (initialMatch != null && initialMatch.author.isNullOrBlank() && initialMatch.artist.isNullOrBlank()) {
            val details = try {
                if (searchTimeoutMs != null) {
                    withTimeoutOrNull(searchTimeoutMs) {
                        withContext(ioDispatcher) {
                            candidateSource.getMangaUpdate(
                                manga = initialMatch,
                                chapters = emptyList(),
                                fetchDetails = true,
                                fetchChapters = false,
                            ).manga
                        }
                    }
                } else {
                    withContext(ioDispatcher) {
                        candidateSource.getMangaUpdate(
                            manga = initialMatch,
                            chapters = emptyList(),
                            fetchDetails = true,
                            fetchChapters = false,
                        ).manga
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logcat(LogPriority.ERROR, e) { "Extension linkage error fetching details for source ${candidateSource.id}" }
                return CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(listOf(initialMatch)))
            } catch (_: Exception) {
                null
            }
            if (details != null && !CanonicalMangaMatcher.verifyDetailsCompatible(primaryManga, details, verifiedAliases)) {
                return CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(listOf(initialMatch)))
            }
            if (details != null) {
                matchedSManga = details.apply { url = resolvedUrl }
            }
        }

        synchronized(this) {
            if ((abortOnManualLock && manualSelectionLocked) || !isCurrentSourceOperation(operation)) {
                return CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
            }
            if (cachedUrl == null && basePreferences?.incognitoMode()?.get() != true) {
                prefs?.mangaProviderUrl(mangaId, candidateSource.id)?.set(resolvedUrl)
            }
        }

        val resolved = resolveNonDestructiveSourceManga(
            primaryManga = primaryManga,
            sourceId = candidateSource.id,
            url = resolvedUrl,
            sManga = matchedSManga,
        )
        return if (resolved != null) {
            CandidateResolution.Resolved(resolved)
        } else {
            CandidateResolution.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
        }
    }

    private suspend fun resolveNonDestructiveSourceManga(
        primaryManga: Manga,
        sourceId: Long,
        url: String,
        sManga: SManga?,
    ): Manga? {
        if (!isProfileActive()) return null
        val existing = getMangaByUrlAndSourceId?.await(url, sourceId)
            ?: mangaRepository.getMangaByUrlAndSourceId(url, sourceId)
        if (existing != null) return existing
        val toLocal = networkToLocalManga ?: return null
        val candidate = Manga.create().copy(
            source = sourceId,
            url = url,
            title = sManga?.title?.takeIf { it.isNotBlank() } ?: primaryManga.title,
            author = sManga?.author ?: primaryManga.author,
            memo = sManga?.memo ?: kotlinx.serialization.json.JsonObject(emptyMap()),
            artist = sManga?.artist ?: primaryManga.artist,
            description = sManga?.description ?: primaryManga.description,
            genre = sManga?.getGenres() ?: primaryManga.genre,
            status = (sManga?.status ?: primaryManga.status.toInt()).toLong(),
            thumbnailUrl = sManga?.thumbnail_url ?: primaryManga.thumbnailUrl,
            viewerFlags = primaryManga.viewerFlags,
            chapterFlags = primaryManga.chapterFlags,
            initialized = sManga?.initialized ?: false,
            favorite = false,
        )
        return toLocal.await(candidate)
    }

    private suspend fun tryLoadChaptersForManga(
        targetManga: Manga,
        candidateSource: MangaSource,
    ): List<Chapter>? {
        val existing = getMangaAndChapters.awaitChapters(targetManga.id, applyScanlatorFilter = true)
        return try {
            sourceSwitchMutex.withLock {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val remoteChapters = withTimeoutOrNull(ADAPTIVE_CHAPTER_LOAD_TIMEOUT_MS) {
                    withContext(ioDispatcher) {
                        candidateSource.getMangaUpdate(
                            manga = targetManga.toSManga(),
                            chapters = emptyList(),
                            fetchDetails = false,
                            fetchChapters = true,
                        ).chapters
                    }
                }
                if (remoteChapters == null) {
                    return@withLock existing.takeIf { it.isNotEmpty() }
                }
                syncChaptersWithSource.await(remoteChapters, targetManga, candidateSource, manualFetch = false)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                getMangaAndChapters.awaitChapters(targetManga.id, applyScanlatorFilter = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            logcat(LogPriority.ERROR, e) { "Adaptive manga chapter load linkage error for source ${candidateSource.id}" }
            existing.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Adaptive manga chapter load failed for source ${candidateSource.id}" }
            existing.takeIf { it.isNotEmpty() }
        }
    }

    private suspend fun activatePrimarySource(
        primaryManga: Manga,
        source: MangaSource,
        chapters: List<Chapter>,
        operation: Long,
    ) {
        if (!isCurrentSourceOperation(operation)) return
        activeSourceChaptersJob?.cancel()
        activeSourceMangaId = mangaId
        updateSourceOperation(operation) {
            it.copy(
                activeSourceManga = primaryManga,
                source = source,
                selectedSourceId = source.id.takeIf { id -> id != LocalMangaSource.ID },
                chapters = chapters.toChapterListItems(primaryManga),
                isSourceChaptersLoading = false,
                sourceSelectionError = null,
                isRefreshingData = false,
                manualMatchCandidates = emptyList(),
                manualMatchSourceId = null,
                isManualSearching = false,
                manualSearchError = null,
            )
        }
    }

    private suspend fun activateAlternateSource(
        sourceManga: Manga,
        source: MangaSource,
        chapters: List<Chapter>,
        operation: Long,
    ) {
        if (!isCurrentSourceOperation(operation)) return
        activeSourceMangaId = sourceManga.id
        observeActiveSourceChapters(sourceManga.id)
        updateSourceOperation(operation) {
            it.copy(
                activeSourceManga = sourceManga,
                source = source,
                selectedSourceId = source.id,
                chapters = chapters.toChapterListItems(sourceManga),
                isSourceChaptersLoading = false,
                sourceSelectionError = null,
                isRefreshingData = false,
                manualMatchCandidates = emptyList(),
                manualMatchSourceId = null,
                isManualSearching = false,
                manualSearchError = null,
            )
        }
    }

    private fun observeActiveSourceChapters(sourceMangaId: Long) {
        activeSourceChaptersJob?.cancel()
        if (sourceMangaId == mangaId) return
        activeSourceChaptersJob = screenModelScope.launch(ioDispatcher) {
            combine(
                getMangaAndChapters.subscribe(sourceMangaId, applyScanlatorFilter = true).distinctUntilChanged(),
                downloadCache.changes,
                downloadManager.queueState,
            ) { mangaAndChapters, _, _ -> mangaAndChapters }
                .collectLatest { (m2, m2Chapters) ->
                    if (activeSourceMangaId == sourceMangaId && isProfileActive()) {
                        updateSuccessState {
                            it.copy(
                                activeSourceManga = m2,
                                chapters = m2Chapters.toChapterListItems(m2),
                            )
                        }
                    }
                }
        }
    }

    private suspend fun applyAdaptiveFallback(primaryManga: Manga, fallbackSourceId: Long?, operation: Long) {
        if (manualSelectionLocked || !isCurrentSourceOperation(operation)) return
        val existingChapters = getMangaAndChapters.awaitChapters(mangaId, applyScanlatorFilter = true)
        val fallbackSource = fallbackSourceId?.let { sourceManager.getOrStub(it) } ?: sourceManager.getOrStub(primaryManga.source)
        val finalChapters = if (existingChapters.isEmpty() && fallbackSource !is tachiyomi.domain.source.manga.model.StubMangaSource) {
            tryLoadChaptersForManga(primaryManga, fallbackSource).orEmpty()
        } else {
            existingChapters
        }
        activatePrimarySource(primaryManga, fallbackSource, finalChapters, operation)
    }

    private suspend fun revertToPrimarySource(primaryManga: Manga, fallbackSourceId: Long?) {
        val operation = synchronized(this) { ++sourceOperation }
        val chapters = getMangaAndChapters.awaitChapters(mangaId, applyScanlatorFilter = true)
        val fallbackSource = fallbackSourceId?.let { sourceManager.getOrStub(it) } ?: sourceManager.getOrStub(primaryManga.source)
        activatePrimarySource(primaryManga, fallbackSource, chapters, operation)
    }

    @Synchronized
    private fun applySelectedSource(
        sourceId: Long?,
        persistManualSelection: Boolean,
    ) {
        if (!isProfileActive()) return
        val state = successState ?: return
        val operation = ++sourceOperation
        sourceLoadJob?.cancel()

        if (persistManualSelection) {
            sourcePreferences?.mangaSelectedSourceId(mangaId)?.let { pref ->
                if (sourceId == null) pref.delete() else pref.set(sourceId)
            }
        }

        if (sourceId == null || sourceId == state.manga.source) {
            sourceLoadJob = screenModelScope.launch(ioDispatcher) {
                val latestPrimary = runCatching { getMangaAndChapters.awaitManga(mangaId) }.getOrDefault(state.manga)
                val chapters = getMangaAndChapters.awaitChapters(mangaId, applyScanlatorFilter = true)
                val targetSource = sourceManager.getOrStub(latestPrimary.source)
                val finalChapters = if (chapters.isEmpty() && targetSource !is tachiyomi.domain.source.manga.model.StubMangaSource) {
                    tryLoadChaptersForManga(latestPrimary, targetSource).orEmpty()
                } else {
                    chapters
                }
                activatePrimarySource(latestPrimary, targetSource, finalChapters, operation)
            }
            return
        }

        val selectedSource = state.availableExtensionSources.find { it.id == sourceId }
            ?: sourceManager.get(sourceId)
            ?: run {
                updateSourceOperation(operation) {
                    it.copy(
                        isSourceChaptersLoading = false,
                        sourceSelectionError = "Source unavailable.",
                    )
                }
                return
            }

        updateSourceOperation(operation) {
            it.copy(
                selectedSourceId = sourceId,
                isSourceChaptersLoading = true,
                sourceSelectionError = null,
            )
        }

        sourceLoadJob = screenModelScope.launch(ioDispatcher) {
            try {
                val primaryManga = runCatching { getMangaAndChapters.awaitManga(mangaId) }.getOrDefault(state.manga)
                val trackTitles = runCatching { getTracks.await(mangaId).map { it.title } }
                    .getOrDefault(emptyList())
                    .filter { it.isNotBlank() }

                val resolution = resolveCandidateManga(
                    primaryManga = primaryManga,
                    candidateSource = selectedSource,
                    verifiedAliases = trackTitles,
                    operation = operation,
                    searchTimeoutMs = null,
                    abortOnManualLock = false,
                )
                if (resolution !is CandidateResolution.Resolved) {
                    val outcome = (resolution as CandidateResolution.Unmatched).outcome
                    val candidates = when (outcome) {
                        is MangaMatchOutcome.Ambiguous -> outcome.candidates
                        is MangaMatchOutcome.NotFound -> outcome.candidates
                        is MangaMatchOutcome.Matched -> listOf(outcome.candidate)
                    }
                    val message = if (outcome is MangaMatchOutcome.Ambiguous) {
                        "Multiple possible matches found on ${selectedSource.name}."
                    } else {
                        "No unambiguous match found on ${selectedSource.name}. Original chapters preserved."
                    }
                    updateSourceOperation(operation) {
                        it.copy(
                            selectedSourceId = it.source.id.takeIf { id -> id != LocalMangaSource.ID },
                            isSourceChaptersLoading = false,
                            sourceSelectionError = message,
                            manualMatchCandidates = candidates,
                            manualMatchSourceId = selectedSource.id,
                            manualSearchError = null,
                        )
                    }
                    return@launch
                }
                val matchedManga = resolution.manga

                coroutineContext.ensureActive()
                val loadedChapters = tryLoadChaptersForManga(matchedManga, selectedSource).orEmpty()
                coroutineContext.ensureActive()
                activateAlternateSource(matchedManga, selectedSource, loadedChapters, operation)
            } catch (e: CancellationException) {
                updateSourceOperation(operation) { it.copy(isSourceChaptersLoading = false) }
                throw e
            } catch (e: LinkageError) {
                logcat(LogPriority.ERROR, e) { "Linkage error switching manga source to $sourceId" }
                updateSourceOperation(operation) {
                    it.copy(
                        selectedSourceId = it.source.id.takeIf { id -> id != LocalMangaSource.ID },
                        isSourceChaptersLoading = false,
                        sourceSelectionError = "Failed to load chapters: ${e.message ?: "incompatible extension"}",
                    )
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to switch manga source to $sourceId" }
                updateSourceOperation(operation) {
                    it.copy(
                        selectedSourceId = it.source.id.takeIf { id -> id != LocalMangaSource.ID },
                        isSourceChaptersLoading = false,
                        sourceSelectionError = "Failed to load chapters: ${e.message}",
                    )
                }
            }
        }
    }

    fun searchManualCandidates(sourceId: Long, query: String) {
        if (!isProfileActive()) return
        val state = successState ?: return
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val targetSource = (state.availableExtensionSources.find { it.id == sourceId } ?: sourceManager.get(sourceId))
            as? CatalogueSource ?: run {
            updateSuccessState {
                it.copy(
                    manualMatchSourceId = sourceId,
                    manualMatchCandidates = emptyList(),
                    isManualSearching = false,
                    manualSearchError = "Source unavailable for search.",
                )
            }
            return
        }
        manualSearchJob?.cancel()
        updateSuccessState {
            it.copy(
                manualMatchSourceId = sourceId,
                isManualSearching = true,
                manualSearchError = null,
            )
        }
        manualSearchJob = screenModelScope.launch(ioDispatcher) {
            try {
                val page = withTimeoutOrNull(ADAPTIVE_SEARCH_TIMEOUT_MS) {
                    targetSource.getSearchManga(1, trimmed, targetSource.getFilterList())
                }
                if (!isProfileActive()) return@launch
                if (page == null) {
                    updateSuccessState {
                        it.copy(
                            manualMatchCandidates = emptyList(),
                            isManualSearching = false,
                            manualSearchError = "Search timed out. Try another query.",
                        )
                    }
                    return@launch
                }
                val deduped = page.mangas
                    .filter { it.url.isNotBlank() && it.title.isNotBlank() }
                    .distinctBy { it.url }
                updateSuccessState {
                    it.copy(
                        manualMatchSourceId = sourceId,
                        manualMatchCandidates = deduped,
                        isManualSearching = false,
                        manualSearchError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logcat(LogPriority.ERROR, e) { "Manual candidate search linkage error for source $sourceId" }
                if (isProfileActive()) {
                    updateSuccessState {
                        it.copy(
                            manualMatchCandidates = emptyList(),
                            isManualSearching = false,
                            manualSearchError = "Source search failed: incompatible extension.",
                        )
                    }
                }
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "Manual candidate search failed for source $sourceId" }
                if (isProfileActive()) {
                    updateSuccessState {
                        it.copy(
                            manualMatchCandidates = emptyList(),
                            isManualSearching = false,
                            manualSearchError = "Source search failed. Try again.",
                        )
                    }
                }
            }
        }
    }

    @Synchronized
    fun selectManualCandidate(sourceId: Long, candidate: SManga) {
        if (!isProfileActive() || candidate.url.isBlank()) return
        val state = successState ?: return
        val selectedSource = state.availableExtensionSources.find { it.id == sourceId }
            ?: sourceManager.get(sourceId)
            ?: return
        manualSelectionLocked = true
        adaptiveSourceJob?.cancel()
        sourceLoadJob?.cancel()
        manualSearchJob?.cancel()
        val operation = ++sourceOperation

        if (basePreferences?.incognitoMode()?.get() != true) {
            sourcePreferences?.mangaSelectedSourceId(mangaId)?.set(sourceId)
            sourcePreferences?.mangaProviderUrl(mangaId, sourceId)?.set(candidate.url)
        }

        updateSourceOperation(operation) {
            it.copy(
                selectedSourceId = sourceId,
                isSourceChaptersLoading = true,
                sourceSelectionError = null,
                manualMatchCandidates = emptyList(),
                manualMatchSourceId = null,
                isManualSearching = false,
                manualSearchError = null,
            )
        }

        sourceLoadJob = screenModelScope.launch(ioDispatcher) {
            try {
                val primaryManga = runCatching { getMangaAndChapters.awaitManga(mangaId) }.getOrDefault(state.manga)
                val boundManga = resolveNonDestructiveSourceManga(
                    primaryManga = primaryManga,
                    sourceId = sourceId,
                    url = candidate.url,
                    sManga = candidate,
                ) ?: return@launch
                coroutineContext.ensureActive()
                val loadedChapters = tryLoadChaptersForManga(boundManga, selectedSource).orEmpty()
                coroutineContext.ensureActive()
                activateAlternateSource(boundManga, selectedSource, loadedChapters, operation)
            } catch (e: CancellationException) {
                updateSourceOperation(operation) { it.copy(isSourceChaptersLoading = false) }
                throw e
            } catch (e: LinkageError) {
                logcat(LogPriority.ERROR, e) { "Linkage error binding manual candidate on source $sourceId" }
                updateSourceOperation(operation) {
                    it.copy(
                        selectedSourceId = it.source.id.takeIf { id -> id != LocalMangaSource.ID },
                        isSourceChaptersLoading = false,
                        sourceSelectionError = "Failed to load chapters: ${e.message ?: "incompatible extension"}",
                    )
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to bind manual candidate on source $sourceId" }
                updateSourceOperation(operation) {
                    it.copy(
                        selectedSourceId = it.source.id.takeIf { id -> id != LocalMangaSource.ID },
                        isSourceChaptersLoading = false,
                        sourceSelectionError = "Failed to load chapters: ${e.message}",
                    )
                }
            }
        }
    }

    fun fetchAllFromSource(manualFetch: Boolean = true) {
        screenModelScope.launch {
            updateSuccessState { it.copy(isRefreshingData = true) }
            refreshSource(true, true, manualFetch)
            updateSuccessState { it.copy(isRefreshingData = false) }
        }
    }

    private suspend fun refreshSource(details: Boolean, chapters: Boolean, manual: Boolean) {
        if (!details && !chapters) return
        val state = successState ?: return
        val combined = extensionManager?.installedExtensionsFlow?.value.orEmpty().any { extension ->
            extension.libVersion == 1.6 && extension.sources.any { it.id == state.source.id }
        }
        if (combined) {
            fetchChaptersFromSource(manual, details, chapters)
        } else {
            // Legacy providers can still return chapters when the metadata endpoint fails.
            kotlinx.coroutines.coroutineScope {
                listOf(
                    async { if (details) fetchMangaFromSource(manual) },
                    async { if (chapters) fetchChaptersFromSource(manual) },
                ).awaitAll()
            }
        }
    }

    // Manga info - start

    /**
     * Fetch manga information from source.
     */
    private suspend fun fetchMangaFromSource(manualFetch: Boolean = false) {
        val state = successState ?: return
        val targetManga = state.activeSourceManga
        val targetSource = state.source
        try {
            withContext(ioDispatcher) {
                val networkManga = targetSource.getMangaUpdate(
                    manga = targetManga.toSManga(),
                    chapters = emptyList(),
                    fetchDetails = true,
                    fetchChapters = false,
                ).manga
                updateManga.awaitUpdateFromSource(targetManga, networkManga, manualFetch)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            logcat(LogPriority.ERROR, e)
            screenModelScope.launch {
                snackbarHostState.showSnackbar(message = with(context) { e.formattedMessage })
            }
        } catch (e: Exception) {
            // Ignore early hints "errors" that aren't handled by OkHttp
            if (e is HttpException && e.code == 103) return

            logcat(LogPriority.ERROR, e)
            screenModelScope.launch {
                snackbarHostState.showSnackbar(message = with(context) { e.formattedMessage })
            }
        }
    }

    fun toggleFavorite() {
        toggleFavorite(
            onRemoved = {
                screenModelScope.launch {
                    if (!hasDownloads()) return@launch
                    val result = snackbarHostState.showSnackbar(
                        message = context.stringResource(MR.strings.delete_downloads_for_manga),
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
     * Update favorite status of manga, (removes / adds) manga (to / from) library.
     */
    fun toggleFavorite(
        onRemoved: () -> Unit,
        checkDuplicate: Boolean = true,
    ) {
        val state = successState ?: return
        screenModelScope.launchIO {
            val manga = state.manga

            if (isFavorited) {
                // Remove from library
                if (updateManga.awaitUpdateFavorite(manga.id, false)) {
                    // Remove covers and update last modified in db
                    if (manga.removeCovers() != manga) {
                        updateManga.awaitUpdateCoverLastModified(manga.id)
                    }
                    withUIContext { onRemoved() }
                }
            } else {
                // Add to library
                // First, check if duplicate exists if callback is provided
                if (checkDuplicate) {
                    val duplicate = getDuplicateLibraryManga.await(manga).getOrNull(0)

                    if (duplicate != null) {
                        updateSuccessState {
                            it.copy(
                                dialog = Dialog.DuplicateManga(manga, duplicate),
                            )
                        }
                        return@launchIO
                    }
                }

                // Now check if user previously set categories, when available
                val categories = getCategories()
                val defaultCategoryId = libraryPreferences.defaultMangaCategory().get().toLong()
                val defaultCategory = categories.find { it.id == defaultCategoryId }
                when {
                    // Default category set
                    defaultCategory != null -> {
                        val result = addToLibrary(manga)
                        if (!result) return@launchIO
                        moveMangaToCategory(defaultCategory)
                    }

                    // Automatic 'Default' or no categories
                    defaultCategoryId == 0L || categories.isEmpty() -> {
                        val result = addToLibrary(manga)
                        if (!result) return@launchIO
                        moveMangaToCategory(null)
                    }

                    // Choose a category
                    else -> {
                        isFromChangeCategory = true
                        showChangeCategoryDialog()
                    }
                }

                // Finally match with enhanced tracking when available
                addTracks.bindEnhancedTrackers(manga, state.source)
                if (autoOpenTrack) {
                    showTrackDialog()
                }
            }
        }
    }

    fun showChangeCategoryDialog() {
        val manga = successState?.manga ?: return
        screenModelScope.launch {
            val categories = getCategories()
            val selection = getMangaCategoryIds(manga)
            updateSuccessState { successState ->
                successState.copy(
                    dialog = Dialog.ChangeCategory(
                        manga = manga,
                        initialSelection = categories.mapAsCheckboxState { it.id in selection }.toImmutableList(),
                    ),
                )
            }
        }
    }

    fun showSetMangaFetchIntervalDialog() {
        val manga = successState?.manga ?: return
        updateSuccessState {
            it.copy(dialog = Dialog.SetMangaFetchInterval(manga))
        }
    }

    fun setFetchInterval(manga: Manga, interval: Int) {
        screenModelScope.launchIO {
            if (
                updateManga.awaitUpdateFetchInterval(
                    // Custom intervals are negative
                    manga.copy(fetchInterval = -interval),
                )
            ) {
                val updatedManga = mangaRepository.getMangaById(manga.id)
                updateSuccessState { it.copy(manga = updatedManga) }
            }
        }
    }

    /**
     * Returns true if the manga has any downloads.
     */
    private fun hasDownloads(): Boolean {
        val manga = successState?.manga ?: return false
        return downloadManager.getDownloadCount(manga) > 0
    }

    /**
     * Deletes all the downloads for the manga.
     */
    private fun deleteDownloads() {
        val state = successState ?: return
        downloadManager.deleteManga(state.manga, state.source)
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
     * Gets the category id's the manga is in, if the manga is not in a category, returns the default id.
     *
     * @param manga the manga to get categories from.
     * @return Array of category ids the manga is in, if none returns default id
     */
    private suspend fun getMangaCategoryIds(manga: Manga): List<Long> {
        return getCategories.await(manga.id)
            .map { it.id }
    }

    private suspend fun addToLibrary(manga: Manga): Boolean {
        val added = updateManga.awaitUpdateFavorite(manga.id, true)
        if (added) Injekt.get<eu.kanade.tachiyomi.data.reading.ReadingStore>().recordWork(
            manga, tachiyomi.domain.behavioursense.model.ReadingKind.LIBRARY_ADD,
        )
        return added
    }

    fun moveMangaToCategoriesAndAddToLibrary(manga: Manga, categories: List<Long>) {
        moveMangaToCategory(categories)
        if (manga.favorite) return

        screenModelScope.launchIO {
            addToLibrary(manga)
        }
    }

    /**
     * Move the given manga to categories.
     *
     * @param categories the selected categories.
     */
    private fun moveMangaToCategories(categories: List<Category>) {
        val categoryIds = categories.map { it.id }
        moveMangaToCategory(categoryIds)
    }

    private fun moveMangaToCategory(categoryIds: List<Long>) {
        screenModelScope.launchIO {
            setMangaCategories.await(mangaId, categoryIds)
        }
    }

    /**
     * Move the given manga to the category.
     *
     * @param category the selected category, or null for default category.
     */
    private fun moveMangaToCategory(category: Category?) {
        moveMangaToCategories(listOfNotNull(category))
    }

    // Manga info - end

    // Chapters list - start

    private fun observeDownloads() {
        screenModelScope.launchIO {
            downloadManager.statusFlow()
                .filter { it.manga.id == successState?.manga?.id }
                .catch { error -> logcat(LogPriority.ERROR, error) }
                .flowWithLifecycle(lifecycle)
                .collect {
                    withUIContext {
                        updateDownloadState(it)
                    }
                }
        }

        screenModelScope.launchIO {
            downloadManager.progressFlow()
                .filter { it.manga.id == successState?.manga?.id }
                .catch { error -> logcat(LogPriority.ERROR, error) }
                .flowWithLifecycle(lifecycle)
                .collect {
                    withUIContext {
                        updateDownloadState(it)
                    }
                }
        }
    }

    private fun updateDownloadState(download: MangaDownload) {
        updateSuccessState { successState ->
            val modifiedIndex = successState.chapters.indexOfFirst { it.id == download.chapter.id }
            if (modifiedIndex < 0) return@updateSuccessState successState

            val newChapters = successState.chapters.toMutableList().apply {
                val item = removeAt(modifiedIndex)
                    .copy(downloadState = download.status, downloadProgress = download.progress)
                add(modifiedIndex, item)
            }
            successState.copy(chapters = newChapters)
        }
    }

    private fun List<Chapter>.toChapterListItems(manga: Manga): List<ChapterList.Item> {
        val isLocal = manga.isLocal()
        return map { chapter ->
            val activeDownload = if (isLocal) {
                null
            } else {
                downloadManager.getQueuedDownloadOrNull(chapter.id)
            }
            val downloaded = if (isLocal) {
                true
            } else {
                downloadManager.isChapterDownloaded(
                    chapter.name,
                    chapter.scanlator,
                    manga.title,
                    manga.source,
                )
            }
            val downloadState = when {
                activeDownload != null -> activeDownload.status
                downloaded -> MangaDownload.State.DOWNLOADED
                else -> MangaDownload.State.NOT_DOWNLOADED
            }

            ChapterList.Item(
                chapter = chapter,
                downloadState = downloadState,
                downloadProgress = activeDownload?.progress ?: 0,
                selected = chapter.id in selectedChapterIds,
            )
        }
    }

    /**
     * Requests an updated list of chapters from the source.
     */
    private suspend fun fetchChaptersFromSource(
        manualFetch: Boolean,
        fetchDetails: Boolean = false,
        fetchChapters: Boolean = true,
    ) {
        val state = successState ?: return
        val targetManga = state.activeSourceManga
        val targetSource = state.source
        try {
            withContext(ioDispatcher) {
                val update = targetSource.getMangaUpdate(
                    manga = targetManga.toSManga(),
                    chapters = state.chapters.map { it.chapter.toSChapter() },
                    fetchDetails = fetchDetails,
                    fetchChapters = fetchChapters,
                )
                if (fetchDetails) updateManga.awaitUpdateFromSource(targetManga, update.manga, manualFetch)
                if (!fetchChapters) return@withContext
                val newChapters = syncChaptersWithSource.await(
                    update.chapters,
                    targetManga,
                    targetSource,
                    manualFetch,
                )

                if (manualFetch) {
                    downloadNewChapters(newChapters)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: LinkageError) {
            logcat(LogPriority.ERROR, e)
            screenModelScope.launch {
                snackbarHostState.showSnackbar(message = with(context) { e.formattedMessage })
            }
            val newManga = mangaRepository.getMangaById(mangaId)
            updateSuccessState { it.copy(manga = newManga, isRefreshingData = false) }
        } catch (e: Exception) {
            val message = if (e is NoChaptersException) {
                context.stringResource(MR.strings.no_chapters_error)
            } else {
                logcat(LogPriority.ERROR, e)
                with(context) { e.formattedMessage }
            }

            screenModelScope.launch {
                snackbarHostState.showSnackbar(message = message)
            }
            val newManga = mangaRepository.getMangaById(mangaId)
            updateSuccessState { it.copy(manga = newManga, isRefreshingData = false) }
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.ChapterSwipeAction.Disabled]
     */
    fun chapterSwipe(chapterItem: ChapterList.Item, swipeAction: LibraryPreferences.ChapterSwipeAction) {
        screenModelScope.launch {
            executeChapterSwipeAction(chapterItem, swipeAction)
        }
    }

    /**
     * @throws IllegalStateException if the swipe action is [LibraryPreferences.ChapterSwipeAction.Disabled]
     */
    private fun executeChapterSwipeAction(
        chapterItem: ChapterList.Item,
        swipeAction: LibraryPreferences.ChapterSwipeAction,
    ) {
        val chapter = chapterItem.chapter
        when (swipeAction) {
            LibraryPreferences.ChapterSwipeAction.ToggleRead -> {
                markChaptersRead(listOf(chapter), !chapter.read)
            }
            LibraryPreferences.ChapterSwipeAction.ToggleBookmark -> {
                bookmarkChapters(listOf(chapter), !chapter.bookmark)
            }
            LibraryPreferences.ChapterSwipeAction.Download -> {
                val downloadAction: ChapterDownloadAction = when (chapterItem.downloadState) {
                    MangaDownload.State.ERROR,
                    MangaDownload.State.NOT_DOWNLOADED,
                    -> ChapterDownloadAction.START_NOW
                    MangaDownload.State.QUEUE,
                    MangaDownload.State.DOWNLOADING,
                    -> ChapterDownloadAction.CANCEL
                    MangaDownload.State.DOWNLOADED -> ChapterDownloadAction.DELETE
                }
                runChapterDownloadActions(
                    items = listOf(chapterItem),
                    action = downloadAction,
                )
            }
            LibraryPreferences.ChapterSwipeAction.Disabled -> throw IllegalStateException()
        }
    }

    /**
     * Returns the next unread chapter or null if everything is read.
     */
    fun getNextUnreadChapter(): Chapter? {
        val successState = successState ?: return null
        return successState.chapters.getNextUnread(successState.manga)
    }

    private fun getUnreadChapters(): List<Chapter> {
        val chapterItems = if (skipFiltered) filteredChapters.orEmpty() else allChapters.orEmpty()
        return chapterItems
            .filter { (chapter, dlStatus) -> !chapter.read && dlStatus == MangaDownload.State.NOT_DOWNLOADED }
            .map { it.chapter }
    }

    private fun getUnreadChaptersSorted(): List<Chapter> {
        val manga = successState?.manga ?: return emptyList()
        val chaptersSorted = getUnreadChapters().sortedWith(getChapterSort(manga))
        return if (manga.sortDescending()) chaptersSorted.reversed() else chaptersSorted
    }

    private fun startDownload(
        chapters: List<Chapter>,
        startNow: Boolean,
    ) {
        val successState = successState ?: return

        screenModelScope.launchNonCancellable {
            if (startNow) {
                val chapterId = chapters.singleOrNull()?.id ?: return@launchNonCancellable
                downloadManager.startDownloadNow(chapterId)
            } else {
                downloadChapters(chapters)
            }

            if (!isFavorited && !successState.hasPromptedToAddBefore) {
                updateSuccessState { state ->
                    state.copy(hasPromptedToAddBefore = true)
                }
                val result = snackbarHostState.showSnackbar(
                    message = context.stringResource(AYMR.strings.snack_add_to_manga_library),
                    actionLabel = context.stringResource(MR.strings.action_add),
                    withDismissAction = true,
                )
                if (result == SnackbarResult.ActionPerformed && !isFavorited) {
                    toggleFavorite()
                }
            }
        }
    }

    fun runChapterDownloadActions(
        items: List<ChapterList.Item>,
        action: ChapterDownloadAction,
    ) {
        when (action) {
            ChapterDownloadAction.START -> {
                startDownload(items.map { it.chapter }, false)
                if (items.any { it.downloadState == MangaDownload.State.ERROR }) {
                    downloadManager.startDownloads()
                }
            }
            ChapterDownloadAction.START_NOW -> {
                val chapter = items.singleOrNull()?.chapter ?: return
                startDownload(listOf(chapter), true)
            }
            ChapterDownloadAction.CANCEL -> {
                val chapterId = items.singleOrNull()?.id ?: return
                cancelDownload(chapterId)
            }
            ChapterDownloadAction.DELETE -> {
                deleteChapters(items.map { it.chapter })
            }
        }
    }

    fun runDownloadAction(action: DownloadAction) {
        val chaptersToDownload = when (action) {
            DownloadAction.NEXT_1_ITEM -> getUnreadChaptersSorted().take(1)
            DownloadAction.NEXT_5_ITEMS -> getUnreadChaptersSorted().take(5)
            DownloadAction.NEXT_10_ITEMS -> getUnreadChaptersSorted().take(10)
            DownloadAction.NEXT_25_ITEMS -> getUnreadChaptersSorted().take(25)

            DownloadAction.UNVIEWED_ITEMS -> getUnreadChapters()
        }
        if (chaptersToDownload.isNotEmpty()) {
            startDownload(chaptersToDownload, false)
        }
    }

    private fun cancelDownload(chapterId: Long) {
        val activeDownload = downloadManager.getQueuedDownloadOrNull(chapterId) ?: return
        downloadManager.cancelQueuedDownloads(listOf(activeDownload))
        updateDownloadState(activeDownload.apply { status = MangaDownload.State.NOT_DOWNLOADED })
    }

    fun markPreviousChapterRead(pointer: Chapter) {
        val manga = successState?.manga ?: return
        val chapters = filteredChapters.orEmpty().map { it.chapter }
        val prevChapters = if (manga.sortDescending()) chapters.asReversed() else chapters
        val pointerPos = prevChapters.indexOf(pointer)
        if (pointerPos != -1) markChaptersRead(prevChapters.take(pointerPos), true)
    }

    /**
     * Mark the selected chapter list as read/unread.
     * @param chapters the list of selected chapters.
     * @param read whether to mark chapters as read or unread.
     */
    fun markChaptersRead(chapters: List<Chapter>, read: Boolean) {
        toggleAllSelection(false)
        if (chapters.isEmpty()) return
        screenModelScope.launchIO {
            setReadStatus.await(
                read = read,
                chapters = chapters.toTypedArray(),
            )

            if (!read || successState?.hasLoggedInTrackers == false || autoTrackState == AutoTrackState.NEVER) {
                return@launchIO
            }

            refreshTrackers()

            val tracks = getTracks.await(mangaId)
            val maxChapterNumber = chapters.maxOf { it.chapterNumber }
            val shouldPromptTrackingUpdate = tracks.any { track -> maxChapterNumber > track.lastChapterRead }

            if (!shouldPromptTrackingUpdate) return@launchIO

            if (autoTrackState == AutoTrackState.ALWAYS) {
                trackChapter.await(context, mangaId, maxChapterNumber)
                withUIContext {
                    context.toast(
                        context.stringResource(AYMR.strings.trackers_updated_summary_manga, maxChapterNumber.toInt()),
                    )
                }
                return@launchIO
            }

            val result = snackbarHostState.showSnackbar(
                message = context.stringResource(MR.strings.confirm_tracker_update, maxChapterNumber.toInt()),
                actionLabel = context.stringResource(MR.strings.action_ok),
                duration = SnackbarDuration.Short,
                withDismissAction = true,
            )
            if (result == SnackbarResult.ActionPerformed) {
                trackChapter.await(context, mangaId, maxChapterNumber)
            }
        }
    }

    private suspend fun refreshTrackers(
        refreshTracks: RefreshMangaTracks = Injekt.get(),
    ) {
        refreshTracks.await(mangaId)
            .filter { it.first != null }
            .forEach { (track, e) ->
                logcat(LogPriority.ERROR, e) {
                    "Failed to refresh track data mangaId=$mangaId for service ${track!!.id}"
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
     * Downloads the given list of chapters with the manager.
     * @param chapters the list of chapters to download.
     */
    private fun downloadChapters(chapters: List<Chapter>) {
        val manga = successState?.manga ?: return
        downloadManager.downloadChapters(manga, chapters)
        toggleAllSelection(false)
    }

    /**
     * Bookmarks the given list of chapters.
     * @param chapters the list of chapters to bookmark.
     */
    fun bookmarkChapters(chapters: List<Chapter>, bookmarked: Boolean) {
        screenModelScope.launchIO {
            chapters
                .filterNot { it.bookmark == bookmarked }
                .map { ChapterUpdate(id = it.id, bookmark = bookmarked) }
                .let { updateChapter.awaitAll(it) }
        }
        toggleAllSelection(false)
    }

    /**
     * Deletes the given list of chapter.
     *
     * @param chapters the list of chapters to delete.
     */
    fun deleteChapters(chapters: List<Chapter>) {
        screenModelScope.launchNonCancellable {
            try {
                successState?.let { state ->
                    downloadManager.deleteChapters(
                        chapters,
                        state.manga,
                        state.source,
                    )
                }
            } catch (e: Throwable) {
                logcat(LogPriority.ERROR, e)
            }
        }
    }

    private fun downloadNewChapters(chapters: List<Chapter>) {
        screenModelScope.launchNonCancellable {
            val manga = successState?.manga ?: return@launchNonCancellable
            val chaptersToDownload = filterChaptersForDownload.await(manga, chapters)

            if (chaptersToDownload.isNotEmpty()) {
                downloadChapters(chaptersToDownload)
            }
        }
    }

    /**
     * Sets the read filter and requests an UI update.
     * @param state whether to display only unread chapters or all chapters.
     */
    fun setUnreadFilter(state: TriState) {
        val manga = successState?.manga ?: return

        val flag = when (state) {
            TriState.DISABLED -> Manga.SHOW_ALL
            TriState.ENABLED_IS -> Manga.CHAPTER_SHOW_UNREAD
            TriState.ENABLED_NOT -> Manga.CHAPTER_SHOW_READ
        }
        screenModelScope.launchNonCancellable {
            setMangaChapterFlags.awaitSetUnreadFilter(manga, flag)
        }
    }

    /**
     * Sets the download filter and requests an UI update.
     * @param state whether to display only downloaded chapters or all chapters.
     */
    fun setDownloadedFilter(state: TriState) {
        val manga = successState?.manga ?: return

        val flag = when (state) {
            TriState.DISABLED -> Manga.SHOW_ALL
            TriState.ENABLED_IS -> Manga.CHAPTER_SHOW_DOWNLOADED
            TriState.ENABLED_NOT -> Manga.CHAPTER_SHOW_NOT_DOWNLOADED
        }

        screenModelScope.launchNonCancellable {
            setMangaChapterFlags.awaitSetDownloadedFilter(manga, flag)
        }
    }

    /**
     * Sets the bookmark filter and requests an UI update.
     * @param state whether to display only bookmarked chapters or all chapters.
     */
    fun setBookmarkedFilter(state: TriState) {
        val manga = successState?.manga ?: return

        val flag = when (state) {
            TriState.DISABLED -> Manga.SHOW_ALL
            TriState.ENABLED_IS -> Manga.CHAPTER_SHOW_BOOKMARKED
            TriState.ENABLED_NOT -> Manga.CHAPTER_SHOW_NOT_BOOKMARKED
        }

        screenModelScope.launchNonCancellable {
            setMangaChapterFlags.awaitSetBookmarkFilter(manga, flag)
        }
    }

    /**
     * Sets the active display mode.
     * @param mode the mode to set.
     */
    fun setDisplayMode(mode: Long) {
        val manga = successState?.manga ?: return

        screenModelScope.launchNonCancellable {
            setMangaChapterFlags.awaitSetDisplayMode(manga, mode)
        }
    }

    /**
     * Sets the sorting method and requests an UI update.
     * @param sort the sorting mode.
     */
    fun setSorting(sort: Long) {
        val manga = successState?.manga ?: return

        screenModelScope.launchNonCancellable {
            setMangaChapterFlags.awaitSetSortingModeOrFlipOrder(manga, sort)
        }
    }

    fun setCurrentSettingsAsDefault(applyToExisting: Boolean) {
        val manga = successState?.manga ?: return
        screenModelScope.launchNonCancellable {
            libraryPreferences.setChapterSettingsDefault(manga)
            if (applyToExisting) {
                setMangaDefaultChapterFlags.awaitAll()
            }
            snackbarHostState.showSnackbar(
                message = context.stringResource(MR.strings.chapter_settings_updated),
            )
        }
    }

    fun resetToDefaultSettings() {
        val manga = successState?.manga ?: return
        screenModelScope.launchNonCancellable {
            setMangaDefaultChapterFlags.await(manga)
        }
    }

    fun toggleSelection(
        item: ChapterList.Item,
        selected: Boolean,
        userSelected: Boolean = false,
        fromLongPress: Boolean = false,
    ) {
        updateSuccessState { successState ->
            val newChapters = successState.processedChapters.toMutableList().apply {
                val selectedIndex = successState.processedChapters.indexOfFirst { it.id == item.chapter.id }
                if (selectedIndex < 0) return@apply

                val selectedItem = get(selectedIndex)
                if ((selectedItem.selected && selected) || (!selectedItem.selected && !selected)) return@apply

                val firstSelection = none { it.selected }
                set(selectedIndex, selectedItem.copy(selected = selected))
                selectedChapterIds.addOrRemove(item.id, selected)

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
                                selectedChapterIds.add(inbetweenItem.id)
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
            successState.copy(chapters = newChapters)
        }
    }

    fun toggleAllSelection(selected: Boolean) {
        updateSuccessState { successState ->
            val newChapters = successState.chapters.map {
                selectedChapterIds.addOrRemove(it.id, selected)
                it.copy(selected = selected)
            }
            selectedPositions[0] = -1
            selectedPositions[1] = -1
            successState.copy(chapters = newChapters)
        }
    }

    fun invertSelection() {
        updateSuccessState { successState ->
            val newChapters = successState.chapters.map {
                selectedChapterIds.addOrRemove(it.id, !it.selected)
                it.copy(selected = !it.selected)
            }
            selectedPositions[0] = -1
            selectedPositions[1] = -1
            successState.copy(chapters = newChapters)
        }
    }

    // Chapters list - end

    // Track sheet - start

    private fun observeTrackers() {
        val manga = successState?.manga ?: return

        screenModelScope.launchIO {
            combine(
                getTracks.subscribe(manga.id).catch { logcat(LogPriority.ERROR, it) },
                trackerManager.loggedInTrackersFlow(),
            ) { mangaTracks, loggedInTrackers ->
                // Show only if the service supports this manga's source
                val supportedTrackers = loggedInTrackers.filter {
                    (it as? EnhancedMangaTracker)?.accept(source!!) ?: true
                }
                val supportedTrackerIds = supportedTrackers.map { it.id }.toHashSet()
                val supportedTrackerTracks = mangaTracks.filter { it.trackerId in supportedTrackerIds }
                supportedTrackerTracks.size to supportedTrackers.isNotEmpty()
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
    }

    // Track sheet - end

    sealed interface Dialog {
        data class ChangeCategory(
            val manga: Manga,
            val initialSelection: ImmutableList<CheckboxState<Category>>,
        ) : Dialog
        data class DeleteChapters(val chapters: List<Chapter>) : Dialog
        data class DuplicateManga(val manga: Manga, val duplicate: Manga) : Dialog
        data class Migrate(val newManga: Manga, val oldManga: Manga) : Dialog
        data class SetMangaFetchInterval(val manga: Manga) : Dialog
        data object SettingsSheet : Dialog
        data object TrackSheet : Dialog
        data object FullCover : Dialog
    }

    fun dismissDialog() {
        updateSuccessState { it.copy(dialog = null) }
    }

    fun showDeleteChapterDialog(chapters: List<Chapter>) {
        updateSuccessState { it.copy(dialog = Dialog.DeleteChapters(chapters)) }
    }

    fun showSettingsDialog() {
        updateSuccessState { it.copy(dialog = Dialog.SettingsSheet) }
    }

    fun showTrackDialog() {
        updateSuccessState { it.copy(dialog = Dialog.TrackSheet) }
    }

    fun showCoverDialog() {
        updateSuccessState { it.copy(dialog = Dialog.FullCover) }
    }

    fun showMigrateDialog(duplicate: Manga) {
        val manga = successState?.manga ?: return
        updateSuccessState { it.copy(dialog = Dialog.Migrate(newManga = manga, oldManga = duplicate)) }
    }

    fun setExcludedScanlators(excludedScanlators: Set<String>) {
        screenModelScope.launchIO {
            setExcludedScanlators.await(mangaId, excludedScanlators)
        }
    }

    sealed interface State {
        @Immutable
        data object Loading : State

        @Immutable
        data class Success(
            val manga: Manga,
            val source: MangaSource,
            val isFromSource: Boolean,
            val chapters: List<ChapterList.Item>,
            val availableScanlators: Set<String>,
            val excludedScanlators: Set<String>,
            val trackingCount: Int = 0,
            val hasLoggedInTrackers: Boolean = false,
            val isRefreshingData: Boolean = false,
            val dialog: Dialog? = null,
            val hasPromptedToAddBefore: Boolean = false,
            val activeSourceManga: Manga = manga,
            val availableExtensionSources: List<MangaSource> = emptyList(),
            val selectedSourceId: Long? = null,
            val isSourceChaptersLoading: Boolean = false,
            val sourceSelectionError: String? = null,
            val manualMatchCandidates: List<SManga> = emptyList(),
            val manualMatchSourceId: Long? = null,
            val isManualSearching: Boolean = false,
            val manualSearchError: String? = null,
        ) : State {
            val processedChapters by lazy {
                chapters.applyFilters(manga).toList()
            }

            val isAnySelected by lazy {
                chapters.fastAny { it.selected }
            }

            val chapterListItems by lazy {
                processedChapters.insertSeparators { before, after ->
                    val (lowerChapter, higherChapter) = if (manga.sortDescending()) {
                        after to before
                    } else {
                        before to after
                    }
                    if (higherChapter == null) return@insertSeparators null

                    if (lowerChapter == null) {
                        floor(higherChapter.chapter.chapterNumber)
                            .toInt()
                            .minus(1)
                            .coerceAtLeast(0)
                    } else {
                        calculateChapterGap(higherChapter.chapter, lowerChapter.chapter)
                    }
                        .takeIf { it > 0 }
                        ?.let { missingCount ->
                            ChapterList.MissingCount(
                                id = "${lowerChapter?.id}-${higherChapter.id}",
                                count = missingCount,
                            )
                        }
                }
            }

            val scanlatorFilterActive: Boolean
                get() = excludedScanlators.intersect(availableScanlators).isNotEmpty()

            val filterActive: Boolean
                get() = scanlatorFilterActive || manga.chaptersFiltered()

            val trackingAvailable: Boolean
                get() = trackingCount > 0

            /**
             * Applies the view filters to the list of chapters obtained from the database.
             * @return an observable of the list of chapters filtered and sorted.
             */
            private fun List<ChapterList.Item>.applyFilters(manga: Manga): Sequence<ChapterList.Item> {
                val isLocalManga = manga.isLocal()
                val unreadFilter = manga.unreadFilter
                val bookmarkedFilter = manga.bookmarkedFilter
                return asSequence()
                    .filter { (chapter) -> applyFilter(unreadFilter) { !chapter.read } }
                    .filter { (chapter) -> applyFilter(bookmarkedFilter) { chapter.bookmark } }
                    .sortedWith { (chapter1), (chapter2) ->
                        getChapterSort(manga).invoke(
                            chapter1,
                            chapter2,
                        )
                    }
            }
        }
    }

    companion object {
        private const val MAX_ADAPTIVE_SOURCE_ATTEMPTS = 3
        private const val ADAPTIVE_SEARCH_TIMEOUT_MS = 8_000L
        private const val ADAPTIVE_CHAPTER_LOAD_TIMEOUT_MS = 10_000L
    }
}

@Immutable
sealed class ChapterList {
    @Immutable
    data class MissingCount(
        val id: String,
        val count: Int,
    ) : ChapterList()

    @Immutable
    data class Item(
        val chapter: Chapter,
        val downloadState: MangaDownload.State,
        val downloadProgress: Int,
        val selected: Boolean = false,
    ) : ChapterList() {
        val id = chapter.id
        val isDownloaded = downloadState == MangaDownload.State.DOWNLOADED
    }
}
