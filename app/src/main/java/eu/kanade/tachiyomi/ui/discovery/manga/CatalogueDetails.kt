package eu.kanade.tachiyomi.ui.discovery.manga

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.entries.manga.interactor.UpdateManga
import eu.kanade.domain.entries.manga.model.toDomainManga
import eu.kanade.domain.entries.manga.model.toSManga
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.items.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.NavigatorAdaptiveSheet
import eu.kanade.presentation.components.relativeDateTimeText
import eu.kanade.presentation.entries.EntryScreenItem
import eu.kanade.presentation.entries.components.EntryToolbar
import eu.kanade.presentation.entries.components.MoreLikeThisShelf
import eu.kanade.presentation.entries.manga.components.ExpandableMangaDescription
import eu.kanade.presentation.entries.manga.components.MangaActionRow
import eu.kanade.presentation.entries.manga.components.MangaChapterListItem
import eu.kanade.presentation.entries.manga.components.MangaChaptersSectionHeader
import eu.kanade.presentation.entries.manga.components.MangaInfoBox
import eu.kanade.presentation.entries.manga.components.MangaPrimaryReadActionRow
import eu.kanade.presentation.entries.manga.components.MangaSourcePicker
import eu.kanade.presentation.feedback.AnimeFeedbackButtons
import eu.kanade.presentation.theme.AdaptiveCoverAccentProvider
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRecommendation
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.GlobalMangaSearchScreen
import eu.kanade.tachiyomi.ui.discovery.MoreLikeThisRanker
import eu.kanade.tachiyomi.ui.discovery.RankedRecommendation
import eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker
import eu.kanade.tachiyomi.ui.entries.manga.CanonicalMangaMatcher
import eu.kanade.tachiyomi.ui.entries.manga.MangaAdaptiveSourceSelector
import eu.kanade.tachiyomi.ui.entries.manga.MangaMatchOutcome
import eu.kanade.tachiyomi.ui.entries.manga.MangaScreen
import eu.kanade.tachiyomi.ui.entries.manga.MangaSourceSearchQueries
import eu.kanade.tachiyomi.ui.entries.manga.extractAuthorAndArtist
import eu.kanade.tachiyomi.ui.entries.manga.toCanonicalIdentity
import eu.kanade.tachiyomi.ui.entries.manga.track.MangaTrackInfoDialogHomeScreen
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import eu.kanade.tachiyomi.ui.setting.SettingsScreen
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import logcat.asLog
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.manga.interactor.GetMangaWithChapters
import tachiyomi.domain.entries.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaUpdate
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.domain.items.chapter.model.NoChaptersException
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.track.manga.interactor.GetMangaTracks
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal class SavedCatalogue : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val saved by remember {
            Injekt.get<SourcePreferences>().savedMangaCatalogue().changes()
        }.collectAsState(emptySet())
        val sortedSaved = remember(saved) { saved.sortedBy { it.substringAfter(':') } }
        Scaffold(topBar = { AppBar(title = "Saved catalogue titles", navigateUp = { navigator.pop() }) }) { padding ->
            LazyColumn(Modifier.padding(padding).padding(horizontal = 16.dp)) {
                item(key = "saved_header", contentType = "saved_header") {
                    Text("Saved on this device · No reading source required")
                }
                items(
                    items = sortedSaved,
                    key = { it },
                    contentType = { "saved_catalogue_row" },
                ) { entry ->
                    val id = entry.substringBefore(':').toIntOrNull() ?: return@items
                    TextButton(onClick = { navigator.push(CatalogueDetails(id)) }) { Text(entry.substringAfter(':')) }
                }
            }
        }
    }
}

internal class CatalogueDetails(private val id: Int) : Screen() {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val repository = MangaCatalogRepository.SHARED_INSTANCE
        var retry by remember { mutableIntStateOf(0) }
        var failed by remember { mutableStateOf(false) }
        var work by remember(id) { mutableStateOf(repository.candidatePool.value.find { it.id == id }) }

        LaunchedEffect(id, retry) {
            if (work != null) return@LaunchedEffect
            failed = false
            try {
                work = withContext(Dispatchers.IO) { repository.getDetails(id) }
                failed = work == null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }

        val media = work
        if (media == null) {
            Scaffold(
                topBar = {
                    AppBar(
                        title = "",
                        backgroundColor = CinematicTokens.Canvas,
                        navigateUp = { navigator.pop() },
                    )
                },
                containerColor = CinematicTokens.Canvas,
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    if (failed) {
                        CinematicTextButton(text = "Metadata unavailable · Retry", onClick = { retry++ })
                    } else {
                        CinematicCircularProgressIndicator()
                    }
                }
            }
            return
        }

        val manager = remember { Injekt.get<MangaExtensionManager>() }
        val prefs = remember { Injekt.get<SourcePreferences>() }
        val basePrefs = remember { Injekt.get<BasePreferences>() }
        val store = remember { Injekt.get<ReadingStore>() }
        val bookmarks = remember { prefs.savedMangaCatalogue() }
        val saved by remember { bookmarks.changes() }.collectAsState(bookmarks.get())
        val installed by manager.installedExtensionsFlow.collectAsState()
        val ready by manager.isInitialized.collectAsState()
        val disabled by remember {
            prefs.disabledMangaSources().changes()
        }.collectAsState(prefs.disabledMangaSources().get())
        val languages by remember { prefs.mangaLanguages().changes() }.collectAsState(prefs.mangaLanguages().get())
        val showNsfw by remember { prefs.showNsfwSource().changes() }.collectAsState(prefs.showNsfwSource().get())
        val automatic by remember {
            prefs.autoSelectPreferredMangaSource().changes()
        }.collectAsState(prefs.autoSelectPreferredMangaSource().get())
        val incognito by remember {
            basePrefs.incognitoMode().changes()
        }.collectAsState(basePrefs.incognitoMode().get())
        val consent by remember { store.prefs.reading().changes() }.collectAsState(store.prefs.reading().get())
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        val hasLoggedInTrackers = remember(trackerManager) { trackerManager.loggedInTrackers().isNotEmpty() }
        val lifecycleOwner = LocalLifecycleOwner.current
        val detailsVisit = rememberSaveable(media.id) { java.util.UUID.randomUUID().toString() }

        LaunchedEffect(manager) { manager.start() }
        LaunchedEffect(media.id, detailsVisit) {
            kotlinx.coroutines.delay(1_500L)
            if (navigator.lastItem == this@CatalogueDetails &&
                lifecycleOwner.lifecycle.currentState == Lifecycle.State.RESUMED
            ) {
                store.recordCatalogueWork(
                    anilistId = media.id,
                    title = media.preferredTitle,
                    genres = media.genres,
                    tags = media.tags
                        .filter { !it.isMediaSpoiler && !it.isGeneralSpoiler && !it.isAdult }
                        .map { it.name },
                    format = media.format,
                    kind = tachiyomi.domain.behavioursense.model.ReadingKind.DETAILS,
                    visit = detailsVisit,
                )
            }
        }

        val manual = remember(media.id) { prefs.catalogueMangaSource(media.id) }
        var choice by remember(media.id) { mutableLongStateOf(manual.get()) }
        var manualBinding by remember(media.id) { mutableStateOf<Pair<Long, SManga>?>(null) }
        val eligible = remember(installed, disabled, languages, showNsfw) {
            MangaAdaptiveSourceSelector.eligibleSources(installed, disabled, languages, showNsfw)
                .filterIsInstance<HttpSource>()
        }
        var attempt by remember(media.id) { mutableIntStateOf(0) }
        var chapterRetry by remember(media.id) { mutableIntStateOf(0) }
        var openSourceSheetRequest by remember(media.id) { mutableIntStateOf(0) }
        var showTrackSheet by remember(media.id) { mutableStateOf(false) }
        var sortDescending by rememberSaveable(media.id) { mutableStateOf(true) }
        var unreadOnly by rememberSaveable(media.id) { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }

        val eligibleIds = remember(eligible) { eligible.map { it.id } }

        key(media.id) {
            var matched by remember { mutableStateOf<Pair<CatalogueSource, SManga>?>(null) }
            var matchedIsPersistedBound by remember { mutableStateOf(false) }
            var isAutoSelectedSource by remember { mutableStateOf(false) }
            var lastSyncedKey by remember { mutableStateOf<Pair<Long, String>?>(null) }
            var lastSyncedRetry by remember { mutableIntStateOf(-1) }
            var localManga by remember { mutableStateOf<Manga?>(null) }
            var chaptersLoading by remember { mutableStateOf(false) }
            var chaptersError by remember { mutableStateOf<String?>(null) }
            var message by remember { mutableStateOf("Choose a reading source") }
            var busy by remember { mutableStateOf(false) }
            var manualCandidates by remember { mutableStateOf<List<SManga>>(emptyList()) }
            var manualSourceId by remember { mutableStateOf<Long?>(null) }
            var isManualSearching by remember { mutableStateOf(false) }
            var manualSearchError by remember { mutableStateOf<String?>(null) }
            var manualSearchJob by remember { mutableStateOf<Job?>(null) }

            LaunchedEffect(media.id, eligibleIds, choice, automatic, incognito, consent, showNsfw, attempt) {
                if (eligible.isEmpty() || !store.hasCurrentOwner()) {
                    busy = false
                    return@LaunchedEffect
                }
                val activeManual = manualBinding?.takeIf { it.first == choice }
                if (activeManual != null) {
                    val src = eligible.find { it.id == activeManual.first }
                    if (src != null) {
                        matched = src to activeManual.second
                        matchedIsPersistedBound = false
                        isAutoSelectedSource = false
                        busy = false
                        return@LaunchedEffect
                    }
                }
                busy = true
                try {
                    val candidates = when {
                        choice != -1L -> eligible.filter { it.id == choice }
                        !automatic || incognito -> {
                            isAutoSelectedSource = false
                            return@LaunchedEffect
                        }
                        else -> {
                            val sessionStats = if (consent) {
                                runCatching { store.successfulSourceUsageStats() }.getOrDefault(emptyList())
                            } else {
                                emptyList()
                            }
                            val manualStats = runCatching { prefs.getMangaSourceSelectionStats() }
                                .getOrDefault(emptyMap())
                            val mergedStats = AdaptiveSourceRanker.mergeUsageStats(sessionStats, manualStats)
                            val fallbackLastUsed = runCatching {
                                prefs.lastUsedMangaSource().get().takeIf { it != -1L }
                            }.getOrNull()
                            MangaAdaptiveSourceSelector.rankCandidates(
                                installedExtensions = installed,
                                usageStats = mergedStats,
                                disabledSources = disabled,
                                enabledLanguages = languages,
                                showNsfwSource = showNsfw,
                                eligibleOverride = eligible,
                                fallbackLastUsedSourceId = fallbackLastUsed,
                            ).mapNotNull { it.source as? CatalogueSource }.take(3)
                        }
                    }
                    message = when {
                        candidates.isEmpty() && choice == -1L -> "Choose a reading source"
                        candidates.isEmpty() -> "Selected source unavailable"
                        else -> "No unambiguous match"
                    }
                    for (source in candidates) {
                        try {
                            val savedUrl = prefs.catalogueMangaProviderUrl(media.id, source.id).get().takeIf {
                                it.isNotBlank()
                            }
                            val outcome = withContext(Dispatchers.IO) {
                                withTimeoutOrNull(15_000) { matchCatalogueWorkOutcome(media, source, savedUrl) }
                            }
                            when (outcome) {
                                is CatalogueMatchResult.Matched -> {
                                    matched = source to outcome.manga
                                    matchedIsPersistedBound = outcome.usedBoundUrl
                                    isAutoSelectedSource = choice == -1L
                                    if (!incognito &&
                                        savedUrl != null &&
                                        outcome.manga.url.isNotBlank() &&
                                        outcome.manga.url != savedUrl
                                    ) {
                                        prefs.catalogueMangaProviderUrl(media.id, source.id).set(outcome.manga.url)
                                    }
                                    manualCandidates = emptyList()
                                    manualSourceId = null
                                    manualSearchError = null
                                    break
                                }
                                is CatalogueMatchResult.Unmatched -> {
                                    if (choice != -1L) {
                                        manualSourceId = source.id
                                        manualCandidates = when (val inner = outcome.outcome) {
                                            is MangaMatchOutcome.Ambiguous -> inner.candidates
                                            is MangaMatchOutcome.NotFound -> inner.candidates
                                            is MangaMatchOutcome.Matched -> listOf(inner.candidate)
                                        }
                                        message = if (outcome.outcome is MangaMatchOutcome.Ambiguous) {
                                            "Multiple possible matches found"
                                        } else {
                                            "No unambiguous match"
                                        }
                                    }
                                }
                                null -> {
                                    if (choice != -1L) {
                                        manualSourceId = source.id
                                        manualCandidates = emptyList()
                                        message = "Search timed out"
                                    }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: LinkageError) {
                            logcat(LogPriority.ERROR, e) {
                                "Catalogue source linkage error on ${source.name} (${source.id})"
                            }
                            message = "${source.name} is incompatible with this app build. Switch source or retry."
                            if (choice != -1L) {
                                manualSourceId = source.id
                            }
                        } catch (e: Exception) {
                            logcat(LogPriority.WARN, e) {
                                "Catalogue source lookup failed on ${source.name} (${source.id})"
                            }
                            message = if (MangaSourceSearchQueries.isRateLimitOrBlockError(e)) {
                                "${source.name} blocked the request. Switch source or retry."
                            } else {
                                "Source lookup failed"
                            }
                            if (choice != -1L) {
                                manualSourceId = source.id
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.WARN, e) { "Automatic catalogue source selection failed" }
                    message = "Automatic selection unavailable. Choose a source."
                } finally {
                    busy = false
                }
            }

            // When a source matches, persist the local manga record and sync chapters inline.
            LaunchedEffect(matched?.first?.id, matched?.second?.url, chapterRetry) {
                val active = matched ?: return@LaunchedEffect
                val (source, remoteManga) = active
                val currentKey = source.id to remoteManga.url
                if (lastSyncedKey == currentKey && lastSyncedRetry == chapterRetry) {
                    return@LaunchedEffect
                }
                val usedPersistedUrl = matchedIsPersistedBound
                if (!store.hasCurrentOwner() ||
                    manager.getExtensionPackage(source.id) == null ||
                    source.id.toString() in prefs.disabledMangaSources().get()
                ) {
                    return@LaunchedEffect
                }
                chaptersLoading = true
                chaptersError = null
                try {
                    val result = withContext(Dispatchers.IO) {
                        loadAndSyncCatalogueChapters(
                            media = media,
                            source = source,
                            remoteManga = remoteManga,
                            usedPersistedBoundUrl = usedPersistedUrl,
                            networkToLocal = { candidate -> Injekt.get<NetworkToLocalManga>().await(candidate) },
                            updateMemo = { id, nextMemo ->
                                Injekt.get<UpdateManga>().await(MangaUpdate(id = id, memo = nextMemo))
                            },
                            syncChapters = { raw, linked, src ->
                                Injekt.get<SyncChaptersWithSource>().await(raw, linked, src)
                            },
                            persistProviderUrl = { localId, url ->
                                if (!incognito && url.isNotBlank()) {
                                    prefs.mangaProviderUrl(localId, source.id).set(url)
                                    prefs.catalogueMangaProviderUrl(media.id, source.id).set(url)
                                }
                            },
                            recoverStaleMatch = {
                                (
                                    matchCatalogueWorkOutcome(
                                        media,
                                        source,
                                        boundUrl = null,
                                    ) as? CatalogueMatchResult.Matched
                                    )?.manga
                            },
                        )
                    }
                    when (result) {
                        is CatalogueChaptersLoadResult.Loaded -> {
                            localManga = result.localManga
                            lastSyncedKey = source.id to result.resolvedRemoteManga.url
                            lastSyncedRetry = chapterRetry
                            if (choice != -1L && !incognito && source.id != 0L && source.id != -1L) {
                                prefs.lastUsedMangaSource().set(source.id)
                                prefs.recordMangaSourceSelection(source.id)
                            }
                            if (result.resolvedRemoteManga.url != remoteManga.url || result.recoveredFromStaleUrl) {
                                matchedIsPersistedBound = false
                                matched = source to result.resolvedRemoteManga
                            }
                        }
                        is CatalogueChaptersLoadResult.Failed -> {
                            chaptersError = result.message
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } finally {
                    chaptersLoading = false
                }
            }

            val observedLocalId = localManga?.id
            val mangaAndChapters by produceState<Pair<Manga, List<Chapter>>?>(
                initialValue = localManga?.let { it to emptyList() },
                observedLocalId,
            ) {
                if (observedLocalId == null) {
                    value = null
                    return@produceState
                }
                Injekt.get<GetMangaWithChapters>()
                    .subscribe(observedLocalId, applyScanlatorFilter = true)
                    .collect { value = it }
            }
            val liveLocalManga = mangaAndChapters?.first
            val liveChapters = mangaAndChapters?.second.orEmpty()
            val liveTracks by remember(observedLocalId) {
                if (observedLocalId != null) {
                    Injekt.get<GetMangaTracks>().subscribe(observedLocalId)
                } else {
                    kotlinx.coroutines.flow.flowOf(emptyList())
                }
            }.collectAsState(initial = emptyList())

            val activeLocal = liveLocalManga ?: localManga
            val displayManga = remember(media, activeLocal) {
                activeLocal ?: media.toSyntheticDomainManga()
            }
            val savedBookmark = saved.find { it.startsWith("${media.id}:") }
            val isFavorite = activeLocal?.favorite ?: (savedBookmark != null)
            val sortedChapters = remember(liveChapters, sortDescending, unreadOnly) {
                liveChapters
                    .filter { if (unreadOnly) !it.read else true }
                    .sortedWith(
                        if (sortDescending) {
                            compareByDescending<Chapter> { it.chapterNumber }.thenByDescending { it.sourceOrder }
                        } else {
                            compareBy<Chapter> { it.chapterNumber }.thenBy { it.sourceOrder }
                        },
                    )
            }
            val nextUnreadChapter = remember(liveChapters) {
                liveChapters
                    .sortedWith(compareBy<Chapter> { it.chapterNumber }.thenBy { it.sourceOrder })
                    .firstOrNull { !it.read }
            }
            val hasAnyReadProgress = remember(liveChapters) {
                liveChapters.any { it.read || it.lastPageRead > 0L }
            }
            val matchedSource = matched?.first
            val matchedHttpSource = matchedSource as? HttpSource
            val sourceName = matchedSource?.name ?: "AniList"
            val sourceStatusMessage = when {
                !ready -> "Loading installed sources..."
                eligible.isEmpty() -> "No eligible source installed."
                !busy && matched == null -> message
                else -> null
            }

            val feedbackTarget = remember(media) { FeedbackTarget.manga(media) }
            val moreLikeThis by produceState<List<RankedRecommendation>>(emptyList(), media.id) {
                value = try {
                    val rawRecs = withContext(Dispatchers.IO) {
                        Injekt.get<AnilistMetadataService>().getRecommendations(
                            mediaId = media.id,
                            type = "MANGA",
                            limit = 16,
                        )
                    }
                    if (rawRecs.isEmpty()) {
                        emptyList()
                    } else {
                        val ytieEnabled = runCatching {
                            Injekt.get<YtiePreferences>().enabled().get()
                        }.getOrDefault(false)
                        val signals = if (ytieEnabled) {
                            MoreLikeThisRanker.loadLocalTasteSignals()
                        } else {
                            eu.kanade.tachiyomi.ui.discovery.LocalTasteSignals()
                        }
                        MoreLikeThisRanker.rank(
                            sourceMediaId = media.id,
                            type = "MANGA",
                            candidates = rawRecs,
                            genreAffinities = signals.genreAffinities,
                            ytieEnabled = ytieEnabled,
                            limit = 12,
                            eraAffinities = signals.eraAffinities,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
            }
            val coverCacheKey = remember(media.id, media.coverImageUrl) {
                "catalogue:${media.id}:${media.coverImageUrl.orEmpty()}"
            }

            AdaptiveCoverAccentProvider(coverModel = media.coverImageUrl, coverCacheKey = coverCacheKey) {
                UnifiedCatalogueDetailsContent(
                    media = media,
                    displayManga = displayManga,
                    sourceName = sourceName,
                    isFavorite = isFavorite,
                    trackingCount = liveTracks.size,
                    isTabletUi = isTabletUi(),
                    snackbarHostState = snackbarHostState,
                    chapters = sortedChapters,
                    totalChapterCount = liveChapters.size,
                    nextUnreadChapter = nextUnreadChapter,
                    hasAnyReadProgress = hasAnyReadProgress,
                    isSourceResolving = busy || !ready,
                    isChaptersLoading = chaptersLoading,
                    chaptersError = chaptersError,
                    sourceStatusMessage = sourceStatusMessage,
                    hasEligibleSources = eligible.isNotEmpty(),
                    hasFilterActive = unreadOnly,
                    moreLikeThis = moreLikeThis,
                    onNavigateUp = navigator::pop,
                    onCoverClick = {
                        if (activeLocal != null) {
                            navigator.push(MangaScreen(activeLocal.id, fromSource = true))
                        }
                    },
                    onSearch = { query, global ->
                        if (global) navigator.push(GlobalMangaSearchScreen(query))
                    },
                    onTagSearch = { tag -> navigator.push(GlobalMangaSearchScreen(tag)) },
                    onCopyTagToClipboard = { tag ->
                        if (tag.isNotEmpty()) context.copyToClipboard(tag, tag)
                    },
                    onShareClicked = {
                        val shareUrl = if (matchedHttpSource != null && matched != null) {
                            runCatching { matchedHttpSource.getMangaUrl(matched!!.second) }.getOrNull()
                        } else {
                            null
                        } ?: "https://anilist.co/manga/${media.id}"
                        runCatching {
                            val intent = shareUrl.toUri().toShareIntent(context, type = "text/plain")
                            context.startActivity(
                                Intent.createChooser(intent, context.stringResource(MR.strings.action_share)),
                            )
                        }.onFailure { context.toast(it.message) }
                    },
                    onRefresh = {
                        if (matched != null) {
                            chapterRetry++
                        } else {
                            attempt++
                        }
                    },
                    onToggleSort = { sortDescending = !sortDescending },
                    onToggleFilter = { unreadOnly = !unreadOnly },
                    onPrimaryAction = {
                        when {
                            nextUnreadChapter != null -> {
                                context.startActivity(
                                    ReaderActivity.newIntent(context, nextUnreadChapter.mangaId, nextUnreadChapter.id),
                                )
                            }
                            matched == null && eligible.isEmpty() -> {
                                navigator.push(ExtensionHubScreen(true))
                            }
                            matched == null -> {
                                openSourceSheetRequest++
                            }
                            chaptersError != null -> {
                                chapterRetry++
                            }
                            else -> {
                                openSourceSheetRequest++
                            }
                        }
                    },
                    onAddToLibraryClicked = {
                        if (!store.hasCurrentOwner()) return@UnifiedCatalogueDetailsContent
                        val currentLocal = activeLocal
                        if (currentLocal != null) {
                            val nextFav = !currentLocal.favorite
                            scope.launch(Dispatchers.IO) {
                                Injekt.get<UpdateManga>().await(
                                    MangaUpdate(
                                        id = currentLocal.id,
                                        favorite = nextFav,
                                    ),
                                )
                            }
                        }
                        bookmarks.set(
                            if (savedBookmark ==
                                null
                            ) {
                                saved + "${media.id}:${media.preferredTitle}"
                            } else {
                                saved - savedBookmark
                            },
                        )
                    },
                    onTrackingClicked = {
                        val currentLocal = activeLocal
                        when {
                            currentLocal == null -> {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Select a reading source to enable tracking.")
                                }
                            }
                            !hasLoggedInTrackers -> navigator.push(SettingsScreen(SettingsScreen.Destination.Tracking))
                            else -> showTrackSheet = true
                        }
                    },
                    onOpenExtensionHub = { navigator.push(ExtensionHubScreen(true)) },
                    onRetryChapters = { chapterRetry++ },
                    onSwitchSource = { openSourceSheetRequest++ },
                    onChapterClicked = { chapter ->
                        context.startActivity(ReaderActivity.newIntent(context, chapter.mangaId, chapter.id))
                    },
                    onRelationClicked = { relationId -> navigator.push(CatalogueDetails(relationId)) },
                    onMoreLikeThisClicked = { rec -> navigator.push(CatalogueDetails(rec.id)) },
                    feedback = { AnimeFeedbackButtons(feedbackTarget) },
                    sourcePickerSlot = {
                        if (eligible.isNotEmpty()) {
                            MangaSourcePicker(
                                selectedSourceId = choice.takeIf { it != -1L } ?: matchedSource?.id,
                                availableSources = eligible,
                                mangaTitle = media.preferredTitle,
                                fallbackSourceName = matchedSource?.name ?: "None selected",
                                resetLabel = "Clear manual choice",
                                isAutoSelected = isAutoSelectedSource,
                                isLoading = busy,
                                errorText = if (!busy && matched == null && manualSourceId != null) message else null,
                                manualCandidates = manualCandidates,
                                manualSourceId = manualSourceId,
                                isManualSearching = isManualSearching,
                                manualSearchError = manualSearchError,
                                openRequestKey = openSourceSheetRequest,
                                onSourceSelected = { selectedId ->
                                    if (store.hasCurrentOwner()) {
                                        manualBinding = null
                                        matched = null
                                        matchedIsPersistedBound = false
                                        isAutoSelectedSource = false
                                        localManga = null
                                        chaptersError = null
                                        choice = selectedId ?: -1L
                                        attempt++
                                        if (!incognito) {
                                            if (selectedId == null) manual.delete() else manual.set(selectedId)
                                        }
                                    }
                                },
                                onSearchManualCandidates = { srcId, query ->
                                    val source = eligible.find { it.id == srcId } ?: return@MangaSourcePicker
                                    val trimmed = query.trim()
                                    if (trimmed.isEmpty()) return@MangaSourcePicker
                                    manualSearchJob?.cancel()
                                    manualSourceId = srcId
                                    isManualSearching = true
                                    manualSearchError = null
                                    manualSearchJob = scope.launch {
                                        try {
                                            val page = withContext(Dispatchers.IO) {
                                                withTimeoutOrNull(8_000) {
                                                    source.getSearchManga(1, trimmed, source.getFilterList())
                                                }
                                            }
                                            if (page == null) {
                                                manualCandidates = emptyList()
                                                manualSearchError = "Search timed out. Try another query."
                                            } else {
                                                manualCandidates = page.mangas
                                                    .filter { it.url.isNotBlank() && it.title.isNotBlank() }
                                                    .distinctBy { it.url }
                                            }
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: LinkageError) {
                                            logcat(LogPriority.ERROR, e) {
                                                "Manual source search linkage error on ${source.name} (${source.id})"
                                            }
                                            manualCandidates = emptyList()
                                            manualSearchError = "${source.name} is incompatible with this app build."
                                        } catch (_: Exception) {
                                            manualCandidates = emptyList()
                                            manualSearchError = "Source search failed. Try again."
                                        } finally {
                                            isManualSearching = false
                                        }
                                    }
                                },
                                onSelectManualCandidate = { srcId, candidate ->
                                    if (!store.hasCurrentOwner()) return@MangaSourcePicker
                                    val source = eligible.find { it.id == srcId } ?: return@MangaSourcePicker
                                    manualBinding = srcId to candidate
                                    localManga = null
                                    chaptersError = null
                                    choice = srcId
                                    isAutoSelectedSource = false
                                    matchedIsPersistedBound = false
                                    matched = source to candidate
                                    manualCandidates = emptyList()
                                    manualSourceId = null
                                    manualSearchError = null
                                    if (!incognito) {
                                        manual.set(srcId)
                                        prefs.catalogueMangaProviderUrl(media.id, srcId).set(candidate.url)
                                    }
                                },
                            )
                        }
                    },
                )
            }

            if (showTrackSheet && activeLocal != null) {
                NavigatorAdaptiveSheet(
                    screen = MangaTrackInfoDialogHomeScreen(
                        mangaId = activeLocal.id,
                        mangaTitle = activeLocal.title,
                        sourceId = activeLocal.source,
                    ),
                    enableSwipeDismiss = { it.lastItem is MangaTrackInfoDialogHomeScreen },
                    onDismissRequest = { showTrackSheet = false },
                )
            }
        }
    }
}

@Composable
internal fun UnifiedCatalogueDetailsContent(
    media: AnilistMedia,
    displayManga: Manga,
    sourceName: String,
    isFavorite: Boolean,
    trackingCount: Int,
    isTabletUi: Boolean,
    snackbarHostState: SnackbarHostState,
    chapters: List<Chapter>,
    totalChapterCount: Int,
    nextUnreadChapter: Chapter?,
    hasAnyReadProgress: Boolean,
    isSourceResolving: Boolean,
    isChaptersLoading: Boolean,
    chaptersError: String?,
    sourceStatusMessage: String?,
    hasEligibleSources: Boolean,
    hasFilterActive: Boolean,
    onNavigateUp: () -> Unit,
    onCoverClick: () -> Unit,
    onSearch: (query: String, global: Boolean) -> Unit,
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (String) -> Unit,
    onShareClicked: () -> Unit,
    onRefresh: () -> Unit,
    onToggleSort: () -> Unit,
    onToggleFilter: () -> Unit,
    onPrimaryAction: () -> Unit,
    onAddToLibraryClicked: () -> Unit,
    onTrackingClicked: () -> Unit,
    onOpenExtensionHub: () -> Unit,
    onRetryChapters: () -> Unit,
    onChapterClicked: (Chapter) -> Unit,
    onRelationClicked: (Int) -> Unit,
    feedback: @Composable () -> Unit,
    sourcePickerSlot: @Composable () -> Unit,
    onSwitchSource: () -> Unit = onPrimaryAction,
    moreLikeThis: List<RankedRecommendation> = emptyList(),
    onMoreLikeThisClicked: (AnilistRecommendation) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current
    val isFirstItemVisible by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val isFirstItemScrolled by remember { derivedStateOf { listState.firstVisibleItemScrollOffset > 0 } }
    val titleAlpha = animateFloatAsState(if (!isFirstItemVisible) 1f else 0f, label = "Catalogue Title")
    val backgroundAlpha = animateFloatAsState(
        if (!isFirstItemVisible || isFirstItemScrolled) 1f else 0f,
        label = "Catalogue Top Bar",
    )
    val mangaRelations = remember(media.relations) {
        media.relations.filter { it.type == "MANGA" && it.format != "NOVEL" }
    }

    Scaffold(
        containerColor = CinematicTokens.Canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            EntryToolbar(
                title = media.preferredTitle,
                hasFilters = hasFilterActive,
                navigateUp = onNavigateUp,
                onClickFilter = onToggleFilter,
                onClickShare = onShareClicked,
                onClickEditCategory = null,
                onClickRefresh = onRefresh,
                onClickMigrate = null,
                onClickSettings = null,
                changeAnimeSkipIntro = null,
                actionModeCounter = 0,
                onCancelActionMode = {},
                onSelectAll = {},
                onInvertSelection = {},
                titleAlphaProvider = { titleAlpha.value },
                backgroundAlphaProvider = { backgroundAlpha.value },
                isManga = true,
            )
        },
    ) { contentPadding ->
        val topPadding = contentPadding.calculateTopPadding()
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
            state = listState,
            contentPadding = PaddingValues(
                start = contentPadding.calculateStartPadding(layoutDirection),
                end = contentPadding.calculateEndPadding(layoutDirection),
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item(key = EntryScreenItem.INFO_BOX, contentType = EntryScreenItem.INFO_BOX) {
                MangaInfoBox(
                    isTabletUi = isTabletUi,
                    appBarPadding = topPadding,
                    manga = displayManga,
                    sourceName = sourceName,
                    isStubSource = false,
                    onCoverClick = onCoverClick,
                    doSearch = onSearch,
                    anilistMedia = media,
                )
            }

            item(key = EntryScreenItem.DESCRIPTION_WITH_TAG, contentType = EntryScreenItem.DESCRIPTION_WITH_TAG) {
                ExpandableMangaDescription(
                    defaultExpandState = false,
                    description = media.description,
                    tagsProvider = { media.genres },
                    onTagSearch = onTagSearch,
                    onCopyTagToClipboard = onCopyTagToClipboard,
                    anilistMedia = media,
                )
            }

            item(key = "catalogue_primary_cta", contentType = "catalogue_primary_cta") {
                val unmatchedCta = if (nextUnreadChapter == null && !(totalChapterCount > 0 && hasAnyReadProgress)) {
                    "Select reading source"
                } else {
                    null
                }
                MangaPrimaryReadActionRow(
                    nextUnreadChapter = nextUnreadChapter,
                    hasAnyReadProgress = hasAnyReadProgress,
                    totalChapters = totalChapterCount,
                    onContinueReading = onPrimaryAction,
                    customActionText = unmatchedCta,
                    onCustomAction = unmatchedCta?.let { { onPrimaryAction() } },
                )
            }

            item(key = EntryScreenItem.ACTION_ROW, contentType = EntryScreenItem.ACTION_ROW) {
                MangaActionRow(
                    favorite = isFavorite,
                    trackingCount = trackingCount,
                    onAddToLibraryClicked = onAddToLibraryClicked,
                    onTrackingClicked = onTrackingClicked,
                    onEditCategory = null,
                    feedback = feedback,
                )
            }

            item(key = "catalogue_source_picker", contentType = "catalogue_source_picker") {
                sourcePickerSlot()
            }

            item(key = EntryScreenItem.ITEM_HEADER, contentType = EntryScreenItem.ITEM_HEADER) {
                MangaChaptersSectionHeader(
                    enabled = totalChapterCount > 0,
                    hasFilters = hasFilterActive,
                    onFilterClick = onToggleFilter,
                    onSortClick = onToggleSort,
                )
            }

            when {
                isChaptersLoading || (isSourceResolving && chapters.isEmpty()) -> {
                    item(key = "chapters_loading", contentType = "chapters_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CinematicCircularProgressIndicator()
                        }
                    }
                }
                chaptersError != null -> {
                    item(key = "chapters_error", contentType = "chapters_error") {
                        @OptIn(ExperimentalLayoutApi::class)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = chaptersError,
                                style = CinematicTokens.BodySmallStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                CinematicTextButton(text = "Retry", onClick = onRetryChapters)
                                if (hasEligibleSources) {
                                    CinematicTextButton(text = "Switch source", onClick = onSwitchSource)
                                }
                            }
                        }
                    }
                }
                chapters.isNotEmpty() -> {
                    items(
                        items = chapters,
                        key = { "chapter-${it.id}" },
                        contentType = { "catalogue_chapter_item" },
                    ) { chapter ->
                        MangaChapterListItem(
                            title = chapter.name,
                            date = relativeDateTimeText(chapter.dateUpload),
                            readProgress = chapter.lastPageRead
                                .takeIf { !chapter.read && it > 0L }
                                ?.let { "Page ${it + 1}" },
                            scanlator = chapter.scanlator.takeIf { !it.isNullOrBlank() },
                            read = chapter.read,
                            bookmark = chapter.bookmark,
                            selected = false,
                            chapterSwipeStartAction = LibraryPreferences.ChapterSwipeAction.Disabled,
                            chapterSwipeEndAction = LibraryPreferences.ChapterSwipeAction.Disabled,
                            onLongClick = {},
                            onClick = { onChapterClicked(chapter) },
                            onChapterSwipe = {},
                        )
                    }
                }
                !hasEligibleSources -> {
                    item(key = "chapters_no_sources", contentType = "chapters_no_sources") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Install a manga extension to load chapters.",
                                style = CinematicTokens.BodySmallStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            CinematicTextButton(text = "Open Extension Hub", onClick = onOpenExtensionHub)
                        }
                    }
                }
                else -> {
                    item(key = "chapters_empty_prompt", contentType = "chapters_empty_prompt") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = sourceStatusMessage ?: "Select a reading source above to load chapters.",
                                style = CinematicTokens.BodySmallStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                        }
                    }
                }
            }

            if (mangaRelations.isNotEmpty()) {
                item(key = "catalogue_relations_header", contentType = "catalogue_relations_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp, bottom = 6.dp),
                    ) {
                        Text(
                            text = "Related",
                            style = CinematicTokens.SectionHeadingStyle,
                            color = CinematicTokens.TextPrimary,
                            modifier = Modifier.padding(horizontal = CinematicTokens.OuterMarginPhone),
                        )
                        HorizontalDivider(
                            color = CinematicTokens.Divider,
                            modifier = Modifier.padding(
                                horizontal = CinematicTokens.OuterMarginPhone,
                                vertical = 8.dp,
                            ),
                        )
                    }
                }
                items(
                    items = mangaRelations,
                    key = { "rel-${it.id}-${it.relationType}" },
                    contentType = { "catalogue_relation_item" },
                ) { relation ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRelationClicked(relation.id) }
                            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = relation.title,
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = relation.relationType.replace('_', ' '),
                            style = CinematicTokens.LabelTagStyle,
                            color = CinematicTokens.AccentGold,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }

            if (moreLikeThis.isNotEmpty()) {
                item(key = "catalogue_more_like_this", contentType = "catalogue_more_like_this") {
                    MoreLikeThisShelf(
                        items = moreLikeThis,
                        onItemClick = onMoreLikeThisClicked,
                    )
                }
            }
        }
    }
}

private fun AnilistMedia.toSyntheticDomainManga(): Manga {
    val storyAuthor = staff.filter { it.role?.contains("Story", ignoreCase = true) == true }
        .joinToString { it.name }
        .takeIf { it.isNotBlank() }
        ?: staff.firstOrNull()?.name
    return Manga.create().copy(
        id = -id.toLong(),
        title = preferredTitle,
        author = storyAuthor,
        description = description,
        genre = genres,
        thumbnailUrl = coverImageUrl,
        status = status.toLong(),
        memo = Manga.create().memo.withAnilistId(id),
    )
}

internal sealed interface CatalogueChaptersLoadResult {
    data class Loaded(
        val localManga: Manga,
        val resolvedRemoteManga: SManga,
        val recoveredFromStaleUrl: Boolean = false,
    ) : CatalogueChaptersLoadResult

    data class Failed(
        val message: String,
        val cause: Throwable,
    ) : CatalogueChaptersLoadResult
}

internal suspend fun loadAndSyncCatalogueChapters(
    media: AnilistMedia,
    source: CatalogueSource,
    remoteManga: SManga,
    usedPersistedBoundUrl: Boolean,
    networkToLocal: suspend (Manga) -> Manga,
    updateMemo: suspend (Long, kotlinx.serialization.json.JsonObject) -> Unit,
    syncChapters: suspend (List<eu.kanade.tachiyomi.source.model.SChapter>, Manga, CatalogueSource) -> Unit,
    persistProviderUrl: (localId: Long, url: String) -> Unit,
    recoverStaleMatch: suspend () -> SManga?,
): CatalogueChaptersLoadResult {
    suspend fun attemptLoad(candidate: SManga): Pair<Manga, SManga> {
        var effectiveRemote = candidate
        if (!effectiveRemote.initialized) {
            try {
                val hydrated = source.getMangaUpdate(
                    manga = effectiveRemote,
                    chapters = emptyList(),
                    fetchDetails = true,
                    fetchChapters = false,
                ).manga
                if (hydrated.url.isBlank()) hydrated.url = effectiveRemote.url
                effectiveRemote = hydrated
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logcat.logcat("CatalogueDetails", LogPriority.ERROR) {
                    "Catalogue details linkage error on ${source.name} (${source.id}) for ${media.preferredTitle}; continuing to chapters\n${e.asLog()}"
                }
            } catch (e: Exception) {
                logcat.logcat("CatalogueDetails", LogPriority.WARN) {
                    "Catalogue details hydration failed on ${source.name} (${source.id}) for ${media.preferredTitle}; continuing to chapters\n${e.asLog()}"
                }
            }
        }
        val local = networkToLocal(effectiveRemote.toDomainManga(source.id))
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        check(local.id > 0)
        val linked = if (local.memo.getAnilistId() != media.id) {
            val nextMemo = local.memo.withAnilistId(media.id)
            updateMemo(local.id, nextMemo)
            local.copy(memo = nextMemo)
        } else {
            local
        }
        persistProviderUrl(linked.id, effectiveRemote.url)
        val rawChapters = source.getMangaUpdate(
            manga = linked.toSManga(),
            chapters = emptyList(),
            fetchDetails = false,
            fetchChapters = true,
        ).chapters
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        syncChapters(rawChapters, linked, source)
        return linked to effectiveRemote
    }

    return try {
        val (linked, effectiveRemote) = attemptLoad(remoteManga)
        CatalogueChaptersLoadResult.Loaded(linked, effectiveRemote, recoveredFromStaleUrl = false)
    } catch (e: CancellationException) {
        throw e
    } catch (e: LinkageError) {
        logcat.logcat("CatalogueDetails", LogPriority.ERROR) {
            "Extension linkage error loading chapters from ${source.name} (${source.id}) for ${media.preferredTitle} url=${remoteManga.url}\n${e.asLog()}"
        }
        formatCatalogueChaptersFailure(source.name, e)
    } catch (firstError: Exception) {
        logcat.logcat("CatalogueDetails", LogPriority.WARN) {
            "Failed to load chapters from ${source.name} (${source.id}) for ${media.preferredTitle} url=${remoteManga.url}\n${firstError.asLog()}"
        }
        if (usedPersistedBoundUrl && !MangaSourceSearchQueries.isRateLimitOrBlockError(firstError)) {
            val recovered = try {
                recoverStaleMatch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: LinkageError) {
                logcat.logcat("CatalogueDetails", LogPriority.ERROR) {
                    "Stale provider URL re-search linkage error on ${source.name} (${source.id})\n${e.asLog()}"
                }
                return formatCatalogueChaptersFailure(source.name, e)
            } catch (recoveryLookupError: Exception) {
                logcat.logcat("CatalogueDetails", LogPriority.WARN) {
                    "Stale provider URL re-search failed on ${source.name} (${source.id})\n${recoveryLookupError.asLog()}"
                }
                null
            }
            if (recovered != null && recovered.url.isNotBlank() && recovered.url != remoteManga.url) {
                try {
                    val (linked, effectiveRemote) = attemptLoad(recovered)
                    return CatalogueChaptersLoadResult.Loaded(linked, effectiveRemote, recoveredFromStaleUrl = true)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: LinkageError) {
                    logcat.logcat("CatalogueDetails", LogPriority.ERROR) {
                        "Chapter load retry linkage error after stale URL recovery on ${source.name} (${source.id})\n${e.asLog()}"
                    }
                    return formatCatalogueChaptersFailure(source.name, e)
                } catch (retryError: Exception) {
                    logcat.logcat("CatalogueDetails", LogPriority.WARN) {
                        "Chapter load retry after stale URL recovery failed on ${source.name} (${source.id})\n${retryError.asLog()}"
                    }
                    return formatCatalogueChaptersFailure(source.name, retryError)
                }
            }
        }
        formatCatalogueChaptersFailure(source.name, firstError)
    }
}

private fun formatCatalogueChaptersFailure(
    sourceName: String,
    error: Throwable,
): CatalogueChaptersLoadResult.Failed {
    val isBlocked = MangaSourceSearchQueries.isRateLimitOrBlockError(error)
    val message = when {
        error is LinkageError -> "$sourceName is incompatible with this app build. Switch source or retry."
        error is NoChaptersException -> "No chapters found on $sourceName."
        isBlocked -> "$sourceName blocked the request. Switch source or retry."
        error is HttpException && error.code == 404 -> "This title moved on $sourceName. Switch source or retry."
        else -> "Couldn't load chapters from $sourceName."
    }
    return CatalogueChaptersLoadResult.Failed(
        message = message,
        cause = error,
    )
}

internal sealed interface CatalogueMatchResult {
    data class Matched(val manga: SManga, val usedBoundUrl: Boolean = false) : CatalogueMatchResult
    data class Unmatched(val outcome: MangaMatchOutcome) : CatalogueMatchResult
}

internal suspend fun matchCatalogueWork(media: AnilistMedia, source: CatalogueSource): SManga? {
    return (matchCatalogueWorkOutcome(media, source) as? CatalogueMatchResult.Matched)?.manga
}

internal suspend fun matchCatalogueWorkOutcome(
    media: AnilistMedia,
    source: CatalogueSource,
    boundUrl: String? = null,
): CatalogueMatchResult {
    val cleanBound = boundUrl?.takeIf { it.isNotBlank() }
    if (cleanBound != null) {
        val seed = SManga.create().apply {
            url = cleanBound
            title = media.preferredTitle
        }
        try {
            val details = source.getMangaUpdate(seed, emptyList(), fetchDetails = true, fetchChapters = false).manga
            if (details.url.isBlank()) details.url = cleanBound
            return CatalogueMatchResult.Matched(details, usedBoundUrl = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (MangaSourceSearchQueries.isRateLimitOrBlockError(e)) throw e
            logcat.logcat("CatalogueDetails", LogPriority.WARN) {
                "Persisted catalogue URL failed on ${source.name} (${source.id}); falling back to search\n${e.asLog()}"
            }
        }
    }

    val (targetAuthor, targetArtist) = media.extractAuthorAndArtist()
    val target = Manga.create().copy(
        title = media.preferredTitle,
        author = targetAuthor,
        artist = targetArtist,
    )
    val identity = media.toCanonicalIdentity()
    val allAliases = media.allTitles()
    val queries = MangaSourceSearchQueries.build(
        primaryTitle = media.preferredTitle,
        englishTitle = media.englishTitle,
        romajiTitle = media.romajiTitle,
        synonyms = media.synonyms,
        nativeTitle = media.nativeTitle,
    )
    var searchInterrupted = false
    var outcome = MangaSourceSearchQueries.searchWithCascade(
        source = source,
        queries = queries,
        target = target,
        verifiedAliases = allAliases,
        identity = identity,
        onInterrupted = { searchInterrupted = true },
    )
    var hydratedUrls: Set<String> = emptySet()
    if (MangaSourceSearchQueries.shouldHydrateFallback(outcome, target, identity, searchInterrupted)) {
        val (rescored, hydrated) = MangaSourceSearchQueries.hydrateTopCandidates(
            source = source,
            candidates = MangaSourceSearchQueries.fallbackCandidates(outcome),
            target = target,
            verifiedAliases = allAliases,
            identity = identity,
        )
        outcome = rescored
        hydratedUrls = hydrated
    }
    if (outcome !is MangaMatchOutcome.Matched) {
        return CatalogueMatchResult.Unmatched(outcome)
    }
    val match = outcome.candidate
    val url = match.url.takeIf { it.isNotBlank() }
        ?: return CatalogueMatchResult.Unmatched(MangaMatchOutcome.NotFound(emptyList()))
    val details = if (url in hydratedUrls) {
        match
    } else {
        source.getMangaUpdate(match, emptyList(), fetchDetails = true, fetchChapters = false).manga
    }
    if (details.url.isBlank()) details.url = url
    if (details.title.isBlank()) details.title = match.title
    if (!CanonicalMangaMatcher.verifyDetailsCompatible(target, details, allAliases, identity)) {
        return CatalogueMatchResult.Unmatched(MangaMatchOutcome.NotFound(listOf(match)))
    }
    return CatalogueMatchResult.Matched(details, usedBoundUrl = false)
}
