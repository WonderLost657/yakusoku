package eu.kanade.tachiyomi.data.ytie

import android.os.SystemClock
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.EpisodeTimelineReconstructor
import tachiyomi.domain.ytie.model.EventOrigin
import tachiyomi.domain.ytie.model.PlaybackEdition
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.SessionTerminationState
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.YtieAppSessionRecord
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieReliabilityMetrics
import tachiyomi.domain.ytie.model.YtieSchema
import tachiyomi.domain.ytie.model.YtieScreenContext
import tachiyomi.domain.ytie.repository.YtieEventRepository
import java.util.ArrayDeque
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Centralized, non-blocking behavioural event engine for YTIE Phase 1A.
 *
 * Responsibilities:
 * - Bounded asynchronous event channel + micro-batched persistence
 * - Windowed deduplication against recomposition / repeated-observer floods
 * - Application foreground/background/PiP session reconstruction
 * - Anime Details dwell & interaction tracking
 * - Search & Recommendation attribution
 * - Comprehensive playback session & timeline reconstruction
 * - Retention enforcement, legacy import, export, and deletion
 */
class YtieBehaviouralEngine(
    private val repository: YtieEventRepository,
    private val preferences: YtiePreferences,
    private val isIncognito: () -> Boolean = { false },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
    private val elapsedMonoMs: () -> Long = SystemClock::elapsedRealtime,
    private val timeZoneProvider: () -> TimeZone = TimeZone::getDefault,
    private val onDataCleared: (suspend () -> Unit)? = null,
    private val onAnimeDataDeleted: ((String) -> Unit)? = null,
    private val onPlaybackEnded: (() -> Unit)? = null,
    internal val ownerCurrent: () -> Boolean = { true },
) {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val flushMutex = Mutex()
    private val playbackPersistMutex = Mutex()
    private val deletionEpoch = AtomicLong(0L)
    internal val recordingGeneration: Long get() = deletionEpoch.get()

    // Reliability metrics
    private val droppedStandardEvents = AtomicLong(0L)
    private val droppedCriticalEvents = AtomicLong(0L)
    private val persistenceFailures = AtomicLong(0L)
    private val playbackPersistenceFailures = AtomicLong(0L)
    private val recoveredUncleanAppSessions = AtomicLong(0L)
    private val recoveredUncleanPlaybackSessions = AtomicLong(0L)

    @Volatile
    private var lastPersistenceError: String? = null

    @Volatile
    private var lastPersistenceFailureUtcMs: Long? = null

    // Dedicated critical-event queue (protected against standard-burst eviction)
    private val criticalLock = Any()
    private val criticalQueue = ArrayDeque<YtieEventEnvelope>()

    // Bounded standard-event channel (measures drops explicitly via onUndeliveredElement)
    private val standardChannel = Channel<YtieEventEnvelope>(
        capacity = CHANNEL_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
        onUndeliveredElement = {
            droppedStandardEvents.incrementAndGet()
        },
    )
    private val flushTriggerChannel = Channel<Unit>(capacity = Channel.CONFLATED)

    // Coalesced playback checkpoint buffer keyed by playbackSessionId (bounded under prolonged DB failure)
    private val pendingCheckpoints = ConcurrentHashMap<String, PlaybackSessionRecord>()
    private val pendingStandardApprox = AtomicInteger(0)

    // Windowed in-memory dedup cache: dedupKey -> monotonic ms
    private val dedupLock = Any()
    private val recentDedupKeys = object : LinkedHashMap<String, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean {
            return size > MAX_IN_MEMORY_DEDUP
        }
    }

    // Application session state
    private val sessionLock = Any()
    private var appSessionId: String = UUID.randomUUID().toString()
    private var appSessionStartedUtcMs: Long = nowUtcMs()
    private var appSessionStartedMonoMs: Long = elapsedMonoMs()
    private var appForegroundSegmentStartMonoMs: Long? = null
    private var appAccumulatedForegroundMs: Long = 0L
    private var appPipStartMonoMs: Long? = null
    private var appAccumulatedPipMs: Long = 0L
    private var appLastActivityMonoMs: Long = elapsedMonoMs()
    private var appAccumulatedInactivityMs: Long = 0L
    private var currentScreen: String = YtieScreenContext.HOME.name
    private val screenTransitions = mutableListOf<String>()
    private var sessionInitialized = false

    // Active details visits keyed by interactionSessionId
    private val detailsVisits = ConcurrentHashMap<String, ActiveDetailsVisit>()
    private val lastAnimeVisitUtcByKey = ConcurrentHashMap<String, Long>()

    // Active search sessions
    private val searchSessions = ConcurrentHashMap<String, ActiveSearchSession>()

    // Recommendation impression deduplication per requestId
    private val recordedImpressions = ConcurrentHashMap<String, MutableSet<String>>()

    // Active playback sessions keyed by playbackSessionId
    private val playbackSessions = ConcurrentHashMap<String, ActivePlaybackSession>()

    init {
        scope.launch {
            while (isActive) {
                withTimeoutOrNull(BATCH_FLUSH_INTERVAL_MS) {
                    flushTriggerChannel.receive()
                }
                persistPendingCheckpoints()
                flushInternal()
            }
        }
    }

    fun getReliabilityMetrics(): YtieReliabilityMetrics {
        val pendingCrit = synchronized(criticalLock) { criticalQueue.size }
        return YtieReliabilityMetrics(
            droppedStandardEvents = droppedStandardEvents.get(),
            droppedCriticalEvents = droppedCriticalEvents.get(),
            persistenceFailures = persistenceFailures.get(),
            playbackPersistenceFailures = playbackPersistenceFailures.get(),
            recoveredUncleanAppSessions = recoveredUncleanAppSessions.get(),
            recoveredUncleanPlaybackSessions = recoveredUncleanPlaybackSessions.get(),
            pendingCriticalEvents = pendingCrit,
            pendingPlaybackCheckpoints = pendingCheckpoints.size,
            lastPersistenceError = lastPersistenceError,
            lastPersistenceFailureUtcMs = lastPersistenceFailureUtcMs,
        )
    }

    fun isRecordingActive(): Boolean {
        return preferences.enabled().get() && !isIncognito() && ownerCurrent()
    }

    fun currentAppSessionId(): String = synchronized(sessionLock) { appSessionId }

    fun currentScreenName(): String = synchronized(sessionLock) { currentScreen }

    fun hasActivePlayback(): Boolean = playbackSessions.isNotEmpty()

    // =========================================================================
    // Application & Navigation Session Lifecycle
    // =========================================================================

    fun onAppStartOrForeground(initialScreen: YtieScreenContext = YtieScreenContext.HOME): Job {
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        var shouldRecoverPrior = false
        var startEvent: YtieEventEnvelope? = null
        var sessionSnapshot: YtieAppSessionRecord? = null

        synchronized(sessionLock) {
            if (!sessionInitialized) {
                sessionInitialized = true
                shouldRecoverPrior = true
                appSessionId = UUID.randomUUID().toString()
                appSessionStartedUtcMs = now
                appSessionStartedMonoMs = mono
                appForegroundSegmentStartMonoMs = mono
                appLastActivityMonoMs = mono
                currentScreen = initialScreen.name
                screenTransitions.clear()
                screenTransitions.add(initialScreen.name)
                if (isRecordingActive()) {
                    startEvent = buildEnvelope(
                        eventType = YtieEventType.APP_SESSION_START,
                        originScreen = currentScreen,
                        origin = EventOrigin.SYSTEM,
                        payload = YtieEventPayload.AppSession(
                            action = "session_start",
                            terminationState = SessionTerminationState.ACTIVE,
                        ),
                        utcMs = now,
                        monoMs = mono,
                    )
                    sessionSnapshot = snapshotAppSessionLocked(
                        endedUtc = null,
                        endedMono = null,
                        terminationState = SessionTerminationState.ACTIVE,
                        utcMs = now,
                    )
                }
            } else {
                // Returning from background
                val gap = (mono - appLastActivityMonoMs).coerceAtLeast(0L)
                if (gap >= INACTIVITY_GAP_THRESHOLD_MS) {
                    appAccumulatedInactivityMs += gap
                }
                if (appForegroundSegmentStartMonoMs == null) {
                    appForegroundSegmentStartMonoMs = mono
                }
                appLastActivityMonoMs = mono
                resumeDetailsVisitsLocked(mono)
                if (isRecordingActive()) {
                    startEvent = buildEnvelope(
                        eventType = YtieEventType.APP_FOREGROUND,
                        originScreen = currentScreen,
                        origin = EventOrigin.SYSTEM,
                        payload = YtieEventPayload.AppSession(
                            action = "foreground",
                            activeForegroundMs = appAccumulatedForegroundMs,
                            pipDurationMs = appAccumulatedPipMs,
                            inactivityMs = appAccumulatedInactivityMs,
                            terminationState = SessionTerminationState.ACTIVE,
                        ),
                        utcMs = now,
                        monoMs = mono,
                    )
                    sessionSnapshot = snapshotAppSessionLocked(
                        endedUtc = null,
                        endedMono = null,
                        terminationState = SessionTerminationState.ACTIVE,
                        utcMs = now,
                    )
                }
            }
        }

        val startup = scope.launch {
            val epoch = deletionEpoch.get()
            if (shouldRecoverPrior) {
                recoverPriorUncleanSession(now)
            }
            if (epoch == deletionEpoch.get() && isRecordingActive()) {
                sessionSnapshot?.let { snap ->
                    runCatching { repository.upsertAppSession(snap) }
                        .onFailure { recordPersistenceFailure(it, isPlayback = false) }
                }
            }
            if (shouldRecoverPrior) {
                runPostStartupMaintenance(now)
            }
        }
        startEvent?.let { enqueue(it) }
        return startup
    }

    fun onAppBackground() {
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        var bgEvent: YtieEventEnvelope? = null
        var sessionSnapshot: YtieAppSessionRecord? = null

        synchronized(sessionLock) {
            appForegroundSegmentStartMonoMs?.let { start ->
                appAccumulatedForegroundMs += (mono - start).coerceAtLeast(0L)
            }
            appForegroundSegmentStartMonoMs = null
            appLastActivityMonoMs = mono
            pauseDetailsVisitsLocked(mono)

            if (isRecordingActive()) {
                bgEvent = buildEnvelope(
                    eventType = YtieEventType.APP_BACKGROUND,
                    originScreen = currentScreen,
                    origin = EventOrigin.SYSTEM,
                    payload = YtieEventPayload.AppSession(
                        action = "background",
                        activeForegroundMs = appAccumulatedForegroundMs,
                        pipDurationMs = appAccumulatedPipMs,
                        inactivityMs = appAccumulatedInactivityMs,
                        terminationState = SessionTerminationState.BACKGROUNDED,
                    ),
                    utcMs = now,
                    monoMs = mono,
                )
                sessionSnapshot = snapshotAppSessionLocked(
                    endedUtc = now,
                    endedMono = mono,
                    terminationState = SessionTerminationState.BACKGROUNDED,
                    utcMs = now,
                )
            }
        }

        bgEvent?.let { enqueue(it) }
        val epoch = deletionEpoch.get()
        scope.launch {
            if (epoch == deletionEpoch.get() && isRecordingActive()) {
                sessionSnapshot?.let {
                    runCatching { repository.upsertAppSession(it) }
                        .onFailure { err -> recordPersistenceFailure(err, isPlayback = false) }
                }
            }
            persistPendingCheckpoints()
            flushInternal()
        }
    }

    fun onScreenTransition(toScreen: YtieScreenContext, trigger: String? = null) {
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        var event: YtieEventEnvelope? = null
        synchronized(sessionLock) {
            markUserActivityLocked(mono)
            val from = currentScreen
            val target = toScreen.name
            if (from == target) return
            currentScreen = target
            if (screenTransitions.size < 100) {
                screenTransitions.add(target)
            }
            if (isRecordingActive()) {
                event = buildEnvelope(
                    eventType = YtieEventType.SCREEN_TRANSITION,
                    originScreen = from,
                    origin = EventOrigin.USER,
                    dedupKey = "screen:$from->$target:${mono / 500L}",
                    payload = YtieEventPayload.ScreenTransition(
                        fromScreen = from,
                        toScreen = target,
                        trigger = trigger,
                    ),
                    utcMs = now,
                    monoMs = mono,
                )
            }
        }
        event?.let { enqueue(it) }
    }

    fun onPipModeChangedGlobal(inPip: Boolean) {
        val mono = elapsedMonoMs()
        synchronized(sessionLock) {
            if (inPip) {
                if (appPipStartMonoMs == null) appPipStartMonoMs = mono
            } else {
                appPipStartMonoMs?.let { start ->
                    appAccumulatedPipMs += (mono - start).coerceAtLeast(0L)
                }
                appPipStartMonoMs = null
            }
        }
    }

    // =========================================================================
    // Anime Details Interaction Intelligence
    // =========================================================================

    fun startDetailsVisit(anime: Anime, navigationOrigin: String): String {
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        val interactionId = UUID.randomUUID().toString()
        val ref = contentRefForAnime(anime)
        val animeKey = ref.canonicalAnimeKey

        val prevVisit = animeKey?.let { lastAnimeVisitUtcByKey.put(it, now) }
        val isRevisit = prevVisit != null
        val timeSincePrev = prevVisit?.let { (now - it).coerceAtLeast(0L) }

        if (detailsVisits.size >= MAX_ACTIVE_UI_SESSIONS) {
            detailsVisits.entries.minByOrNull { it.value.startedMonoMs }?.key?.let { detailsVisits.remove(it) }
        }
        detailsVisits[interactionId] = ActiveDetailsVisit(
            interactionSessionId = interactionId,
            ref = ref,
            navigationOrigin = navigationOrigin,
            startedUtcMs = now,
            startedMonoMs = mono,
            activeSegmentStartMonoMs = mono,
            isRevisit = isRevisit,
            timeSincePreviousVisitMs = timeSincePrev,
        )

        onScreenTransition(YtieScreenContext.ANIME_DETAILS, trigger = navigationOrigin)
        if (isRecordingActive()) {
            enqueue(
                buildEnvelope(
                    eventType = YtieEventType.DETAILS_VISIT_START,
                    originScreen = YtieScreenContext.ANIME_DETAILS.name,
                    origin = EventOrigin.USER,
                    interactionSessionId = interactionId,
                    ref = ref,
                    dedupKey = "details_start:${ref.canonicalAnimeKey ?: anime.id}:${mono / 1000L}",
                    payload = YtieEventPayload.DetailsVisit(
                        action = "visit_start",
                        navigationOrigin = navigationOrigin,
                        isRevisit = isRevisit,
                        timeSincePreviousVisitMs = timeSincePrev,
                    ),
                    utcMs = now,
                    monoMs = mono,
                ),
            )
        }
        return interactionId
    }

    fun markDetailsSynopsisToggled(interactionSessionId: String?, anime: Anime, expanded: Boolean) {
        val visit = interactionSessionId?.let { detailsVisits[it] }
        if (visit != null && expanded) visit.synopsisExpanded = true
        if (!isRecordingActive()) return
        val ref = visit?.ref ?: contentRefForAnime(anime)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.DETAILS_SYNOPSIS_TOGGLED,
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                origin = EventOrigin.USER,
                interactionSessionId = interactionSessionId,
                ref = ref,
                dedupKey = "synopsis:${ref.canonicalAnimeKey ?: anime.id}:$expanded:${elapsedMonoMs() / 400L}",
                payload = YtieEventPayload.DetailsInteraction(
                    interactionKind = "synopsis_toggle",
                    expanded = expanded,
                ),
            ),
        )
    }

    fun markDetailsEpisodeListInteracted(interactionSessionId: String?, anime: Anime) {
        val visit = interactionSessionId?.let { detailsVisits[it] }
        if (visit != null) {
            if (visit.episodeListInteracted) return // Record once per details visit
            visit.episodeListInteracted = true
        }
        if (!isRecordingActive()) return
        val ref = visit?.ref ?: contentRefForAnime(anime)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.DETAILS_EPISODE_LIST_INTERACTED,
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                origin = EventOrigin.USER,
                interactionSessionId = interactionSessionId,
                ref = ref,
                dedupKey = "ep_list:${interactionSessionId ?: anime.id}",
                payload = YtieEventPayload.DetailsInteraction(
                    interactionKind = "episode_list_interacted",
                ),
            ),
        )
    }

    fun markDetailsRelatedSelected(interactionSessionId: String?, parentAnime: Anime, relatedAnime: Anime) {
        val visit = interactionSessionId?.let { detailsVisits[it] }
        if (visit != null) visit.relatedSelected = true
        if (!isRecordingActive()) return
        val parentRef = visit?.ref ?: contentRefForAnime(parentAnime)
        val relatedRef = contentRefForAnime(relatedAnime)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.DETAILS_RELATED_ANIME_SELECTED,
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                origin = EventOrigin.USER,
                interactionSessionId = interactionSessionId,
                ref = parentRef,
                payload = YtieEventPayload.DetailsInteraction(
                    interactionKind = "related_anime_selected",
                    targetAnimeKey = relatedRef.canonicalAnimeKey,
                    targetLocalAnimeId = relatedAnime.id,
                ),
            ),
        )
    }

    fun markDetailsSourceChanged(
        interactionSessionId: String?,
        anime: Anime,
        previousSourceId: Long?,
        newSourceId: Long?,
    ) {
        val visit = interactionSessionId?.let { detailsVisits[it] }
        if (visit != null) visit.sourceChanged = true
        if (!isRecordingActive()) return
        val ref = visit?.ref ?: contentRefForAnime(anime)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.DETAILS_SOURCE_CHANGED,
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                origin = EventOrigin.USER,
                interactionSessionId = interactionSessionId,
                ref = ref,
                payload = YtieEventPayload.DetailsInteraction(
                    interactionKind = "source_changed",
                    previousSourceId = previousSourceId,
                    newSourceId = newSourceId,
                ),
            ),
        )
    }

    fun markDetailsLibraryChanged(interactionSessionId: String?) {
        interactionSessionId?.let { detailsVisits[it]?.libraryChanged = true }
    }

    fun markDetailsPlaybackConverted(interactionSessionId: String?, anime: Anime) {
        val visit = interactionSessionId?.let { detailsVisits[it] }
        if (visit != null) visit.convertedToPlayback = true
        if (!isRecordingActive()) return
        val ref = visit?.ref ?: contentRefForAnime(anime)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.DETAILS_PLAYBACK_CONVERTED,
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                origin = EventOrigin.USER,
                interactionSessionId = interactionSessionId,
                ref = ref,
                dedupKey = "details_pb:${interactionSessionId ?: anime.id}",
                payload = YtieEventPayload.DetailsInteraction(
                    interactionKind = "converted_to_playback",
                ),
            ),
        )
    }

    fun endDetailsVisit(interactionSessionId: String?) {
        val visit = interactionSessionId?.let { detailsVisits.remove(it) } ?: return
        if (!isRecordingActive()) return
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        val activeDwell = synchronized(visit) {
            visit.activeSegmentStartMonoMs?.let { start ->
                visit.accumulatedActiveMs += (mono - start).coerceAtLeast(0L)
                visit.activeSegmentStartMonoMs = null
            }
            visit.accumulatedActiveMs
        }
        val wallDwell = (mono - visit.startedMonoMs).coerceAtLeast(0L)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.DETAILS_VISIT_END,
                originScreen = YtieScreenContext.ANIME_DETAILS.name,
                origin = EventOrigin.USER,
                interactionSessionId = visit.interactionSessionId,
                ref = visit.ref,
                payload = YtieEventPayload.DetailsVisit(
                    action = "visit_end",
                    navigationOrigin = visit.navigationOrigin,
                    dwellActiveMs = activeDwell,
                    dwellWallMs = wallDwell,
                    synopsisExpanded = visit.synopsisExpanded,
                    episodeListInteracted = visit.episodeListInteracted,
                    relatedSelected = visit.relatedSelected,
                    sourceChanged = visit.sourceChanged,
                    libraryChanged = visit.libraryChanged,
                    convertedToPlayback = visit.convertedToPlayback,
                    isRevisit = visit.isRevisit,
                    timeSincePreviousVisitMs = visit.timeSincePreviousVisitMs,
                ),
                utcMs = now,
                monoMs = mono,
            ),
        )
    }

    // =========================================================================
    // Search & Discovery Intelligence
    // =========================================================================

    fun startSearchSession(): String {
        val id = UUID.randomUUID().toString()
        if (searchSessions.size >= MAX_ACTIVE_UI_SESSIONS) {
            searchSessions.keys.firstOrNull()?.let { searchSessions.remove(it) }
        }
        searchSessions[id] = ActiveSearchSession(sessionId = id)
        return id
    }

    fun recordSearchSubmitted(
        searchSessionId: String,
        query: String,
        filtersSummary: List<String>,
        sortMode: String?,
        resultCount: Int,
    ) {
        val trimmed = query.trim()
        val session = searchSessions[searchSessionId]
        if (session != null) {
            session.hadSubmission = true
            session.lastResultCount = resultCount
            session.lastFilters = filtersSummary
            session.lastSort = sortMode
        }
        if (!isRecordingActive()) return
        val storeText = preferences.storeSearchQueryText().get()
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.SEARCH_SUBMITTED,
                originScreen = YtieScreenContext.SEARCH.name,
                origin = EventOrigin.USER,
                interactionSessionId = searchSessionId,
                dedupKey = "search_sub:$searchSessionId:${trimmed.lowercase()}:$resultCount:${elapsedMonoMs() / 1000L}",
                payload = YtieEventPayload.Search(
                    action = "submitted",
                    queryStored = if (storeText &&
                        trimmed.isNotEmpty()
                    ) {
                        trimmed.take(YtieSchema.MAX_STRING_LEN)
                    } else {
                        null
                    },
                    queryPresent = trimmed.isNotEmpty(),
                    queryLength = trimmed.length,
                    resultCount = resultCount,
                    filtersSummary = filtersSummary.take(YtieSchema.MAX_LIST_ITEMS),
                    sortMode = sortMode,
                ),
            ),
        )
    }

    fun recordSearchFilterChanged(
        searchSessionId: String,
        filtersSummary: List<String>,
        sortMode: String?,
    ) {
        searchSessions[searchSessionId]?.let {
            it.lastFilters = filtersSummary
            it.lastSort = sortMode
        }
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.SEARCH_FILTER_CHANGED,
                originScreen = YtieScreenContext.SEARCH.name,
                origin = EventOrigin.USER,
                interactionSessionId = searchSessionId,
                payload = YtieEventPayload.Search(
                    action = "filter_changed",
                    filtersSummary = filtersSummary.take(YtieSchema.MAX_LIST_ITEMS),
                    sortMode = sortMode,
                ),
            ),
        )
    }

    fun recordSearchResultSelected(
        searchSessionId: String,
        item: HomeMediaItem,
        rank: Int,
        transitionedTo: String = YtieScreenContext.ANIME_DETAILS.name,
    ) {
        searchSessions[searchSessionId]?.selectedAnyResult = true
        if (!isRecordingActive()) return
        val ref = contentRefForHomeItem(item)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.SEARCH_RESULT_SELECTED,
                originScreen = YtieScreenContext.SEARCH.name,
                origin = EventOrigin.USER,
                interactionSessionId = searchSessionId,
                ref = ref,
                payload = YtieEventPayload.Search(
                    action = "result_selected",
                    selectedRank = rank,
                    resultCount = searchSessions[searchSessionId]?.lastResultCount ?: 0,
                    filtersSummary = searchSessions[searchSessionId]?.lastFilters.orEmpty(),
                    sortMode = searchSessions[searchSessionId]?.lastSort,
                    transitionedTo = transitionedTo,
                ),
            ),
        )
    }

    fun endSearchSession(searchSessionId: String) {
        val session = searchSessions.remove(searchSessionId) ?: return
        if (!isRecordingActive()) return
        if (session.hadSubmission && !session.selectedAnyResult) {
            enqueue(
                buildEnvelope(
                    eventType = YtieEventType.SEARCH_ABANDONED,
                    originScreen = YtieScreenContext.SEARCH.name,
                    origin = EventOrigin.USER,
                    interactionSessionId = searchSessionId,
                    payload = YtieEventPayload.Search(
                        action = "abandoned",
                        resultCount = session.lastResultCount,
                        filtersSummary = session.lastFilters,
                        sortMode = session.lastSort,
                    ),
                ),
            )
        }
    }

    // =========================================================================
    // Recommendation Tracking
    // =========================================================================

    fun recordRecommendationListGenerated(
        isPersonalized: Boolean,
        itemCount: Int,
        originScreen: YtieScreenContext = YtieScreenContext.HOME,
        algorithmVersion: String? = null,
        profileRevision: Long? = null,
        recommendationContext: String? = null,
    ): String {
        val requestId = UUID.randomUUID().toString()
        recordedImpressions[requestId] = mutableSetOf()
        // Keep bounded map of recommendation requests
        if (recordedImpressions.size > 32) {
            val oldest = recordedImpressions.keys.firstOrNull()
            if (oldest != null && oldest != requestId) recordedImpressions.remove(oldest)
        }
        if (!isRecordingActive()) return requestId
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.RECOMMENDATION_LIST_GENERATED,
                originScreen = originScreen.name,
                origin = EventOrigin.SYSTEM,
                interactionSessionId = requestId,
                payload = YtieEventPayload.Recommendation(
                    action = "list_generated",
                    recommendationRequestId = requestId,
                    itemCount = itemCount,
                    isPersonalized = isPersonalized,
                    algorithmVersion = algorithmVersion,
                    profileRevision = profileRevision,
                    recommendationContext = recommendationContext,
                ),
            ),
        )
        return requestId
    }

    fun recordRecommendationImpression(
        requestId: String,
        item: HomeMediaItem,
        positionIndex: Int,
        originScreen: YtieScreenContext = YtieScreenContext.HOME,
        algorithmVersion: String? = null,
        profileRevision: Long? = null,
        recommendationContext: String? = null,
        isPersonalized: Boolean? = null,
    ) {
        if (!isRecordingActive()) return
        val ref = contentRefForHomeItem(item)
        val itemDedup = ref.canonicalAnimeKey ?: item.id
        val seen = recordedImpressions.getOrPut(requestId) { mutableSetOf() }
        synchronized(seen) {
            if (!seen.add(itemDedup)) return
        }
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.RECOMMENDATION_IMPRESSION,
                originScreen = originScreen.name,
                origin = EventOrigin.SYSTEM,
                interactionSessionId = requestId,
                ref = ref,
                dedupKey = "rec_imp:$requestId:$itemDedup",
                payload = YtieEventPayload.Recommendation(
                    action = "displayed",
                    recommendationRequestId = requestId,
                    positionIndex = positionIndex,
                    isPersonalized = isPersonalized,
                    reasonTag = item.explanation?.take(120),
                    algorithmVersion = algorithmVersion,
                    profileRevision = profileRevision,
                    recommendationContext = recommendationContext,
                    candidateId = item.id,
                ),
            ),
        )
    }

    fun recordRecommendationSelected(
        requestId: String?,
        item: HomeMediaItem,
        positionIndex: Int?,
        originScreen: YtieScreenContext = YtieScreenContext.HOME,
        algorithmVersion: String? = null,
        profileRevision: Long? = null,
        recommendationContext: String? = null,
        isPersonalized: Boolean? = null,
    ) {
        if (!isRecordingActive()) return
        val reqId = requestId ?: "unattributed"
        val ref = contentRefForHomeItem(item)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.RECOMMENDATION_SELECTED,
                originScreen = originScreen.name,
                origin = EventOrigin.USER,
                interactionSessionId = reqId,
                ref = ref,
                payload = YtieEventPayload.Recommendation(
                    action = "selected",
                    recommendationRequestId = reqId,
                    positionIndex = positionIndex,
                    isPersonalized = isPersonalized,
                    reasonTag = item.explanation?.take(120),
                    algorithmVersion = algorithmVersion,
                    profileRevision = profileRevision,
                    recommendationContext = recommendationContext,
                    candidateId = item.id,
                ),
            ),
        )
    }

    fun recordRecommendationDismissed(
        requestId: String?,
        item: HomeMediaItem,
        originScreen: YtieScreenContext = YtieScreenContext.HOME,
        algorithmVersion: String? = null,
        profileRevision: Long? = null,
        recommendationContext: String? = null,
        isPersonalized: Boolean? = null,
    ) {
        if (!isRecordingActive()) return
        val reqId = requestId ?: "unattributed"
        val ref = contentRefForHomeItem(item)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.RECOMMENDATION_DISMISSED,
                originScreen = originScreen.name,
                origin = EventOrigin.USER,
                interactionSessionId = reqId,
                ref = ref,
                payload = YtieEventPayload.Recommendation(
                    action = "not_interested",
                    recommendationRequestId = reqId,
                    isPersonalized = isPersonalized,
                    feedbackReaction = "NOT_INTERESTED",
                    algorithmVersion = algorithmVersion,
                    profileRevision = profileRevision,
                    recommendationContext = recommendationContext,
                    candidateId = item.id,
                ),
            ),
        )
    }

    // =========================================================================
    // Semantic Interactions & Library / Feedback Mutations
    // =========================================================================

    fun recordSemanticInteraction(
        screen: YtieScreenContext,
        action: String,
        anime: Anime? = null,
        episode: Episode? = null,
        category: String? = null,
        previousValue: String? = null,
        newValue: String? = null,
    ) {
        if (!isRecordingActive()) return
        val ref = when {
            anime != null && episode != null -> contentRefForEpisode(anime, episode)
            anime != null -> contentRefForAnime(anime)
            else -> YtieContentRef()
        }
        val eventType = when (action) {
            "filter_changed" -> YtieEventType.FILTER_CHANGED
            "sort_changed" -> YtieEventType.SORT_CHANGED
            "anime_opened" -> YtieEventType.ANIME_OPENED
            "episode_info_opened" -> YtieEventType.EPISODE_INFO_OPENED
            else -> YtieEventType.ANIME_OPENED
        }
        enqueue(
            buildEnvelope(
                eventType = eventType,
                originScreen = screen.name,
                origin = EventOrigin.USER,
                ref = ref,
                payload = YtieEventPayload.SemanticInteraction(
                    action = action,
                    category = category,
                    previousValue = previousValue,
                    newValue = newValue,
                ),
            ),
        )
    }

    fun recordLibraryChange(
        anime: Anime,
        added: Boolean,
        categories: List<String> = emptyList(),
        origin: EventOrigin = EventOrigin.USER,
        originScreen: YtieScreenContext = YtieScreenContext.ANIME_DETAILS,
    ) {
        if (!isRecordingActive() || origin == EventOrigin.SYNC || origin == EventOrigin.IMPORTED) return
        val ref = contentRefForAnime(anime)
        enqueue(
            buildEnvelope(
                eventType = if (added) YtieEventType.LIBRARY_ANIME_ADDED else YtieEventType.LIBRARY_ANIME_REMOVED,
                originScreen = originScreen.name,
                origin = origin,
                ref = ref,
                payload = YtieEventPayload.LibraryFeedback(
                    changeKind = if (added) "added_to_library" else "removed_from_library",
                    previousValue = (!added).toString(),
                    newValue = added.toString(),
                    categories = categories.take(YtieSchema.MAX_LIST_ITEMS),
                ),
            ),
        )
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.FAVORITE_CHANGED,
                originScreen = originScreen.name,
                origin = origin,
                ref = ref,
                payload = YtieEventPayload.LibraryFeedback(
                    changeKind = "favorite_toggled",
                    previousValue = (!added).toString(),
                    newValue = added.toString(),
                ),
            ),
        )
    }

    fun recordCategoryChange(
        anime: Anime,
        categoryNames: List<String>,
        originScreen: YtieScreenContext = YtieScreenContext.ANIME_DETAILS,
    ) {
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.LIBRARY_CATEGORY_CHANGED,
                originScreen = originScreen.name,
                origin = EventOrigin.USER,
                ref = contentRefForAnime(anime),
                payload = YtieEventPayload.LibraryFeedback(
                    changeKind = "categories_updated",
                    categories = categoryNames.take(YtieSchema.MAX_LIST_ITEMS),
                ),
            ),
        )
    }

    fun recordWatchStatusAndRatingChange(
        anime: Anime,
        previousStatus: String?,
        newStatus: String?,
        previousScore: Double?,
        newScore: Double?,
        origin: EventOrigin = EventOrigin.USER,
        originScreen: YtieScreenContext = YtieScreenContext.ANIME_DETAILS,
    ) {
        if (!isRecordingActive() || origin == EventOrigin.SYNC || origin == EventOrigin.IMPORTED) return
        val ref = contentRefForAnime(anime)
        if (newStatus != null && newStatus != previousStatus) {
            enqueue(
                buildEnvelope(
                    eventType = YtieEventType.WATCH_STATUS_CHANGED,
                    originScreen = originScreen.name,
                    origin = origin,
                    ref = ref,
                    payload = YtieEventPayload.LibraryFeedback(
                        changeKind = "watch_status",
                        previousValue = previousStatus,
                        newValue = newStatus,
                    ),
                ),
            )
        }
        if (newScore != null && newScore != previousScore) {
            enqueue(
                buildEnvelope(
                    eventType = YtieEventType.RATING_CHANGED,
                    originScreen = originScreen.name,
                    origin = origin,
                    ref = ref,
                    payload = YtieEventPayload.LibraryFeedback(
                        changeKind = "rating",
                        previousValue = previousScore?.toString(),
                        newValue = newScore.toString(),
                        scoreNormalized = (newScore / 100.0).coerceIn(0.0, 1.0),
                    ),
                ),
            )
        }
    }

    fun recordExplicitFeedback(
        canonicalAnimeKey: String?,
        anilistId: Int?,
        sourceId: Long?,
        episodeKey: String?,
        previousReaction: String?,
        newReaction: String,
        originScreen: YtieScreenContext = YtieScreenContext.ANIME_DETAILS,
    ) {
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.EXPLICIT_FEEDBACK_SET,
                originScreen = originScreen.name,
                origin = EventOrigin.USER,
                ref = YtieContentRef(
                    canonicalAnimeKey = canonicalAnimeKey,
                    anilistId = anilistId,
                    sourceId = sourceId,
                    episodeKey = episodeKey,
                ),
                payload = YtieEventPayload.LibraryFeedback(
                    changeKind = if (episodeKey != null) "episode_reaction" else "anime_reaction",
                    previousValue = previousReaction,
                    newValue = newReaction,
                ),
            ),
        )
    }

    // =========================================================================
    // Playback Pipeline & Timeline Reconstruction
    // =========================================================================

    fun startPlaybackSession(
        anime: Anime,
        episode: Episode,
        sourceId: Long,
        originScreen: YtieScreenContext = YtieScreenContext.PLAYER,
        isExternalPlayer: Boolean = false,
    ): String {
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        val sessionId = UUID.randomUUID().toString()
        val edition = PlaybackEdition(sourceId = sourceId, isExternalPlayer = isExternalPlayer)
        val ref = contentRefForEpisode(anime, episode, edition.editionKey, sourceIdOverride = sourceId)
        val session = ActivePlaybackSession(
            playbackSessionId = sessionId,
            appSessionId = currentAppSessionId(),
            ref = ref,
            edition = edition,
            startedUtcMs = now,
            startedMonoMs = mono,
            initialPositionMs = episode.lastSecondSeen.coerceAtLeast(0L),
            episodeDurationMs = episode.totalSeconds.takeIf { it > 0L },
            reconstructor = EpisodeTimelineReconstructor(editionKey = edition.editionKey),
        )
        playbackSessions[sessionId] = session
        onScreenTransition(YtieScreenContext.PLAYER, trigger = "playback_requested")

        if (isRecordingActive()) {
            enqueue(
                buildEnvelope(
                    eventType = YtieEventType.PLAYBACK_REQUESTED,
                    originScreen = originScreen.name,
                    origin = EventOrigin.USER,
                    playbackSessionId = sessionId,
                    ref = ref,
                    payload = YtieEventPayload.Playback(
                        stage = "requested",
                        positionMs = session.initialPositionMs,
                        episodeDurationMs = session.episodeDurationMs,
                        isExternalPlayer = isExternalPlayer,
                    ),
                    utcMs = now,
                    monoMs = mono,
                ),
            )
        }
        return sessionId
    }

    fun onStreamResolutionStarted(playbackSessionId: String) {
        val s = playbackSessions[playbackSessionId] ?: return
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.STREAM_RESOLUTION_STARTED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(stage = "resolution_started"),
            ),
        )
    }

    fun onStreamResolutionSucceeded(playbackSessionId: String, variantCount: Int) {
        val s = playbackSessions[playbackSessionId] ?: return
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.STREAM_RESOLUTION_SUCCEEDED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = "resolution_succeeded",
                    resolutionHeight = variantCount,
                ),
            ),
        )
    }

    fun onStreamResolutionFailed(
        playbackSessionId: String,
        errorCategory: TechnicalErrorCategory,
        errorCode: String? = null,
    ) {
        val s = playbackSessions[playbackSessionId] ?: return
        s.errorCategory = errorCategory
        s.completionState = "ERROR"
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.STREAM_RESOLUTION_FAILED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = "resolution_failed",
                    errorCategory = errorCategory,
                    errorCode = errorCode?.take(64),
                ),
            ),
        )
    }

    fun onStreamSelected(
        playbackSessionId: String,
        edition: PlaybackEdition,
        origin: EventOrigin = EventOrigin.USER,
    ) {
        val s = playbackSessions[playbackSessionId] ?: return
        val newEditionKey = edition.editionKey
        val changed = s.edition.editionKey != newEditionKey
        s.edition = edition
        s.ref = s.ref.copy(editionKey = newEditionKey, sourceId = edition.sourceId)
        if (changed) {
            s.reconstructor = EpisodeTimelineReconstructor(editionKey = newEditionKey).also { rec ->
                s.episodeDurationMs?.let { rec.onDurationKnown(it) }
            }
        }
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.STREAM_SELECTED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = origin,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = "stream_selected",
                    selectedLanguage = edition.streamLanguage,
                    selectedQuality = edition.variantLabel,
                    resolutionHeight = edition.resolutionHeight,
                    hosterName = edition.hosterName,
                    isExternalPlayer = edition.isExternalPlayer,
                ),
            ),
        )
    }

    fun onMediaLoaded(playbackSessionId: String, durationMs: Long?, positionMs: Long? = null) {
        val s = playbackSessions[playbackSessionId] ?: return
        if (durationMs != null && durationMs > 0L) {
            s.episodeDurationMs = durationMs
            s.reconstructor.onDurationKnown(durationMs)
        }
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.MEDIA_LOADED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "media_loaded:$playbackSessionId",
                payload = YtieEventPayload.Playback(
                    stage = "media_loaded",
                    positionMs = positionMs ?: s.initialPositionMs,
                    episodeDurationMs = s.episodeDurationMs,
                    selectedLanguage = s.edition.streamLanguage,
                    selectedQuality = s.edition.variantLabel,
                    resolutionHeight = s.edition.resolutionHeight,
                ),
            ),
        )
    }

    fun onPlaybackStarted(playbackSessionId: String, positionMs: Long, speed: Float = 1.0f, durationMs: Long? = null) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        if (durationMs != null && durationMs > 0L) {
            s.episodeDurationMs = durationMs
        }
        s.lastSpeed = speed.coerceIn(0.1f, 16f)
        if (!s.startedPlayback) {
            s.startedPlayback = true
            s.initialPositionMs = positionMs.coerceAtLeast(0L)
        }
        s.reconstructor.onPlaybackStarted(positionMs, mono, s.lastSpeed, s.episodeDurationMs)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_STARTED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "pb_started:$playbackSessionId",
                payload = YtieEventPayload.Playback(
                    stage = "playback_started",
                    positionMs = positionMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                    speed = s.lastSpeed,
                    selectedLanguage = s.edition.streamLanguage,
                    selectedQuality = s.edition.variantLabel,
                    resolutionHeight = s.edition.resolutionHeight,
                    hosterName = s.edition.hosterName,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onPositionCheckpoint(playbackSessionId: String, positionMs: Long, durationMs: Long? = null) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        if (durationMs != null && durationMs > 0L) {
            s.episodeDurationMs = durationMs
            s.reconstructor.onDurationKnown(durationMs)
        }
        if (!s.startedPlayback) {
            onPlaybackStarted(playbackSessionId, positionMs, s.lastSpeed, durationMs)
            return
        }
        s.reconstructor.onPositionCheckpoint(positionMs, mono)
        if (isRecordingActive() && (mono - s.lastCheckpointEventMonoMs) >= CHECKPOINT_PERSIST_INTERVAL_MS) {
            s.lastCheckpointEventMonoMs = mono
            // Coalesce periodic intermediate snapshots by playbackSessionId without per-second DB spam
            val snapshot = buildPlaybackSessionRecord(s, mono, endedUtc = null, endedMono = null)
            putBoundedCheckpoint(playbackSessionId, snapshot)
            flushTriggerChannel.trySend(Unit)
        }
    }

    fun onPlaybackPaused(playbackSessionId: String, positionMs: Long, reason: String = "user") {
        val s = playbackSessions[playbackSessionId] ?: return
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        s.reconstructor.onPause(positionMs, mono, now, reason)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_PAUSED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = if (reason == "user") EventOrigin.USER else EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "pb_pause:$playbackSessionId:${mono / 500L}",
                payload = YtieEventPayload.Playback(
                    stage = "paused",
                    positionMs = positionMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                    speed = s.lastSpeed,
                ),
                utcMs = now,
                monoMs = mono,
            ),
        )
    }

    fun onPlaybackResumed(playbackSessionId: String, positionMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        s.reconstructor.onResume(positionMs, mono)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_RESUMED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "pb_resume:$playbackSessionId:${mono / 500L}",
                payload = YtieEventPayload.Playback(
                    stage = "resumed",
                    positionMs = positionMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                    speed = s.lastSpeed,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onPlaybackSeek(playbackSessionId: String, fromMs: Long, toMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        s.reconstructor.onSeek(fromMs, toMs, mono, now)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_SEEK,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = if (toMs >= fromMs) "seek_forward" else "seek_backward",
                    positionMs = toMs.coerceAtLeast(0L),
                    previousPositionMs = fromMs.coerceAtLeast(0L),
                    seekTargetMs = toMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                    speed = s.lastSpeed,
                ),
                utcMs = now,
                monoMs = mono,
            ),
        )
    }

    fun onBufferingChanged(playbackSessionId: String, buffering: Boolean, positionMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        s.reconstructor.onBufferingChanged(buffering, positionMs, mono)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType =
                if (buffering) YtieEventType.PLAYBACK_BUFFERING_START else YtieEventType.PLAYBACK_BUFFERING_END,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "pb_buf:$playbackSessionId:$buffering:${mono / 1000L}",
                payload = YtieEventPayload.Playback(
                    stage = if (buffering) "buffering_start" else "buffering_end",
                    positionMs = positionMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onSpeedChanged(playbackSessionId: String, newSpeed: Float, positionMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        val clamped = newSpeed.coerceIn(0.1f, 16f)
        if (s.lastSpeed == clamped) return
        s.lastSpeed = clamped
        s.reconstructor.onSpeedChanged(clamped, positionMs, mono)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_SPEED_CHANGED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = "speed_changed",
                    positionMs = positionMs.coerceAtLeast(0L),
                    speed = clamped,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onQualityChanged(playbackSessionId: String, edition: PlaybackEdition, positionMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        s.edition = edition
        s.ref = s.ref.copy(editionKey = edition.editionKey, sourceId = edition.sourceId)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_QUALITY_CHANGED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = "quality_changed",
                    positionMs = positionMs.coerceAtLeast(0L),
                    selectedLanguage = edition.streamLanguage,
                    selectedQuality = edition.variantLabel,
                    resolutionHeight = edition.resolutionHeight,
                    hosterName = edition.hosterName,
                ),
            ),
        )
    }

    fun onAudioTrackChanged(playbackSessionId: String, trackId: Int, language: String?) {
        val s = playbackSessions[playbackSessionId] ?: return
        s.edition = s.edition.copy(audioLanguage = language)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_AUDIO_TRACK_CHANGED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "pb_aud:$playbackSessionId:$trackId",
                payload = YtieEventPayload.Playback(
                    stage = "audio_track_changed",
                    audioTrackId = trackId,
                    audioTrackLang = language,
                ),
            ),
        )
    }

    fun onSubtitleTrackChanged(playbackSessionId: String, trackId: Int, language: String?) {
        val s = playbackSessions[playbackSessionId] ?: return
        s.edition = s.edition.copy(subtitleLanguage = language)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_SUBTITLE_TRACK_CHANGED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "pb_sub:$playbackSessionId:$trackId",
                payload = YtieEventPayload.Playback(
                    stage = "subtitle_track_changed",
                    subtitleTrackId = trackId,
                    subtitleTrackLang = language,
                ),
            ),
        )
    }

    fun onPlaybackPipChanged(playbackSessionId: String, inPip: Boolean, positionMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        s.reconstructor.onPipChanged(inPip, mono)
        onPipModeChangedGlobal(inPip)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_PIP_CHANGED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = if (inPip) "pip_entered" else "pip_exited",
                    positionMs = positionMs.coerceAtLeast(0L),
                    isPip = inPip,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onPlaybackBackgrounded(playbackSessionId: String, backgrounded: Boolean, positionMs: Long) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        s.reconstructor.onBackgroundedChanged(backgrounded, positionMs, mono)
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_BACKGROUNDED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = if (backgrounded) "backgrounded" else "foregrounded",
                    positionMs = positionMs.coerceAtLeast(0L),
                    isBackgrounded = backgrounded,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onPlaybackError(
        playbackSessionId: String,
        errorCategory: TechnicalErrorCategory,
        errorCode: String?,
        positionMs: Long,
    ) {
        val s = playbackSessions[playbackSessionId] ?: return
        s.errorCategory = errorCategory
        s.completionState = "ERROR"
        s.interruptionReason = errorCode ?: errorCategory.name
        if (!isRecordingActive()) return
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.PLAYBACK_ERROR,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = "playback_error",
                    positionMs = positionMs.coerceAtLeast(0L),
                    errorCategory = errorCategory,
                    errorCode = errorCode?.take(64),
                ),
            ),
        )
    }

    fun onEpisodeCompleted(playbackSessionId: String, positionMs: Long, durationMs: Long?) {
        val s = playbackSessions[playbackSessionId] ?: return
        val mono = elapsedMonoMs()
        if (durationMs != null && durationMs > 0L) {
            s.episodeDurationMs = durationMs
            s.reconstructor.onDurationKnown(durationMs)
        }
        s.reconstructor.onPositionCheckpoint(positionMs, mono)
        s.completionState = "COMPLETED"
        if (!isRecordingActive()) return
        val ratio = s.episodeDurationMs?.takeIf { it > 0L }?.let {
            (positionMs.toFloat() / it.toFloat()).coerceIn(0f, 1f)
        }
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.EPISODE_COMPLETED,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = EventOrigin.SYSTEM,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                dedupKey = "ep_completed:$playbackSessionId",
                payload = YtieEventPayload.Playback(
                    stage = "completed",
                    positionMs = positionMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                    completionRatio = ratio,
                ),
                monoMs = mono,
            ),
        )
    }

    fun onEpisodeTransition(
        previousSessionId: String?,
        nextAnime: Anime,
        nextEpisode: Episode,
        sourceId: Long,
        previousPositionMs: Long,
    ): String {
        if (previousSessionId != null) {
            val prev = playbackSessions[previousSessionId]
            if (prev != null && isRecordingActive()) {
                enqueue(
                    buildEnvelope(
                        eventType = YtieEventType.EPISODE_TRANSITION,
                        originScreen = YtieScreenContext.PLAYER.name,
                        origin = EventOrigin.USER,
                        playbackSessionId = previousSessionId,
                        ref = prev.ref,
                        payload = YtieEventPayload.Playback(
                            stage = "episode_transition",
                            positionMs = previousPositionMs.coerceAtLeast(0L),
                        ),
                    ),
                )
            }
            endPlaybackSession(
                playbackSessionId = previousSessionId,
                positionMs = previousPositionMs,
                completionStateOverride = null,
            )
        }
        return startPlaybackSession(nextAnime, nextEpisode, sourceId)
    }

    fun onExternalPlayerHandoff(
        anime: Anime,
        episode: Episode,
        sourceId: Long,
        originScreen: YtieScreenContext = YtieScreenContext.ANIME_DETAILS,
    ) {
        if (!isRecordingActive()) return
        val edition = PlaybackEdition(sourceId = sourceId, isExternalPlayer = true)
        val ref = contentRefForEpisode(anime, episode, edition.editionKey, sourceIdOverride = sourceId)
        enqueue(
            buildEnvelope(
                eventType = YtieEventType.EXTERNAL_PLAYER_HANDOFF,
                originScreen = originScreen.name,
                origin = EventOrigin.USER,
                ref = ref,
                payload = YtieEventPayload.Playback(
                    stage = "external_player_handoff",
                    positionMs = episode.lastSecondSeen.coerceAtLeast(0L),
                    episodeDurationMs = episode.totalSeconds.takeIf { it > 0L },
                    isExternalPlayer = true,
                ),
            ),
        )
    }

    fun endPlaybackSession(
        playbackSessionId: String,
        positionMs: Long,
        completionStateOverride: String? = null,
        interruptionReason: String? = null,
    ) {
        val s = playbackSessions.remove(playbackSessionId) ?: return
        val now = nowUtcMs()
        val mono = elapsedMonoMs()
        s.reconstructor.onStopped(positionMs, mono)
        if (completionStateOverride != null) {
            s.completionState = completionStateOverride
        } else if (s.completionState == "IN_PROGRESS") {
            s.completionState = if (interruptionReason != null) "INTERRUPTED" else "PARTIAL"
        }
        if (interruptionReason != null) {
            s.interruptionReason = interruptionReason
        }

        if (!isRecordingActive()) return

        val record = buildPlaybackSessionRecord(s, mono, endedUtc = now, endedMono = mono)
        val eventType = if (s.completionState == "INTERRUPTED") {
            YtieEventType.PLAYBACK_INTERRUPTED
        } else {
            YtieEventType.PLAYBACK_EXITED
        }
        enqueue(
            buildEnvelope(
                eventType = eventType,
                originScreen = YtieScreenContext.PLAYER.name,
                origin = if (s.completionState == "INTERRUPTED") EventOrigin.SYSTEM else EventOrigin.USER,
                playbackSessionId = playbackSessionId,
                ref = s.ref,
                payload = YtieEventPayload.Playback(
                    stage = s.completionState.lowercase(),
                    positionMs = positionMs.coerceAtLeast(0L),
                    episodeDurationMs = s.episodeDurationMs,
                    speed = s.lastSpeed,
                    errorCategory = s.errorCategory,
                ),
                utcMs = now,
                monoMs = mono,
            ),
        )
        putBoundedCheckpoint(playbackSessionId, record)
        flushTriggerChannel.trySend(Unit)
        scope.launch {
            persistPendingCheckpoints()
            flushInternal()
            if (isRecordingActive() && !hasActivePlayback()) {
                onPlaybackEnded?.invoke()
            }
        }
    }

    // =========================================================================
    // Flush, Maintenance, Export & Privacy Controls
    // =========================================================================

    fun onRecordingToggled(enabled: Boolean) {
        if (!enabled) {
            discardPendingInMemoryState()
        }
    }

    suspend fun clearAllData() {
        deletionEpoch.incrementAndGet()
        discardPendingInMemoryState()
        playbackPersistMutex.withLock {
            flushMutex.withLock {
                deletionEpoch.incrementAndGet()
                discardPendingInMemoryState()
                withContext(ioDispatcher) {
                    repository.clearAllBehaviouralData()
                }
                onDataCleared?.invoke()
            }
        }
    }

    suspend fun deleteAnimeData(canonicalAnimeKey: String, localAnimeId: Long?) {
        lastAnimeVisitUtcByKey.remove(canonicalAnimeKey)
        playbackSessions.entries.removeIf { (_, s) ->
            s.ref.canonicalAnimeKey == canonicalAnimeKey || (localAnimeId != null && s.ref.localAnimeId == localAnimeId)
        }
        detailsVisits.entries.removeIf { (_, v) ->
            v.ref.canonicalAnimeKey == canonicalAnimeKey || (localAnimeId != null && v.ref.localAnimeId == localAnimeId)
        }
        pendingCheckpoints.entries.removeIf { (_, r) ->
            r.canonicalAnimeKey == canonicalAnimeKey || (localAnimeId != null && r.localAnimeId == localAnimeId)
        }
        playbackPersistMutex.withLock {
            flushMutex.withLock {
                pendingCheckpoints.entries.removeIf { (_, r) ->
                    r.canonicalAnimeKey == canonicalAnimeKey || (localAnimeId != null && r.localAnimeId == localAnimeId)
                }
                synchronized(criticalLock) {
                    val kept = ArrayDeque<YtieEventEnvelope>(criticalQueue.size)
                    while (criticalQueue.isNotEmpty()) {
                        val ev = criticalQueue.removeFirst()
                        val matches = ev.canonicalAnimeKey == canonicalAnimeKey ||
                            (localAnimeId != null && ev.localAnimeId == localAnimeId)
                        if (!matches) kept.addLast(ev)
                    }
                    criticalQueue.addAll(kept)
                }
                val keptStandard = mutableListOf<YtieEventEnvelope>()
                while (true) {
                    val ev = standardChannel.tryReceive().getOrNull() ?: break
                    val matches = ev.canonicalAnimeKey == canonicalAnimeKey ||
                        (localAnimeId != null && ev.localAnimeId == localAnimeId)
                    if (!matches) keptStandard.add(ev)
                }
                pendingStandardApprox.set(keptStandard.size)
                for (ev in keptStandard) {
                    standardChannel.trySend(ev)
                }
                withContext(ioDispatcher) {
                    repository.deleteBehaviouralDataForAnime(canonicalAnimeKey, localAnimeId)
                }
                onAnimeDataDeleted?.invoke(canonicalAnimeKey)
            }
        }
    }

    /**
     * Removes one playback session from history and raw event storage, rebuilds the affected
     * timeline/aggregate, and notifies consumers (TasteRank caches + BehaviourSense/TasteFusion)
     * exactly as an anime-level deletion would.
     */
    suspend fun deletePlaybackSession(canonicalAnimeKey: String, playbackSessionId: String) {
        playbackSessions.remove(playbackSessionId)
        pendingCheckpoints.remove(playbackSessionId)
        playbackPersistMutex.withLock {
            flushMutex.withLock {
                pendingCheckpoints.remove(playbackSessionId)
                synchronized(criticalLock) {
                    val kept = ArrayDeque<YtieEventEnvelope>(criticalQueue.size)
                    while (criticalQueue.isNotEmpty()) {
                        val ev = criticalQueue.removeFirst()
                        if (ev.playbackSessionId != playbackSessionId) kept.addLast(ev)
                    }
                    criticalQueue.addAll(kept)
                }
                val keptStandard = mutableListOf<YtieEventEnvelope>()
                while (true) {
                    val ev = standardChannel.tryReceive().getOrNull() ?: break
                    if (ev.playbackSessionId != playbackSessionId) keptStandard.add(ev)
                }
                pendingStandardApprox.set(keptStandard.size)
                for (ev in keptStandard) {
                    standardChannel.trySend(ev)
                }
                withContext(ioDispatcher) {
                    repository.deletePlaybackSession(playbackSessionId)
                }
                lastAnimeVisitUtcByKey.remove(canonicalAnimeKey)
                onAnimeDataDeleted?.invoke(canonicalAnimeKey)
            }
        }
    }

    private fun discardPendingInMemoryState() {
        deletionEpoch.incrementAndGet()
        synchronized(criticalLock) {
            criticalQueue.clear()
        }
        while (standardChannel.tryReceive().isSuccess) {
            // Drain standard channel cleanly without counting intentional discard as burst drop
        }
        pendingStandardApprox.set(0)
        pendingCheckpoints.clear()
        playbackSessions.clear()
        detailsVisits.clear()
        lastAnimeVisitUtcByKey.clear()
        searchSessions.clear()
        recordedImpressions.clear()
        synchronized(dedupLock) {
            recentDedupKeys.clear()
        }
    }

    suspend fun flush() {
        persistPendingCheckpoints()
        flushInternal()
    }

    private suspend fun persistPendingCheckpoints() {
        playbackPersistMutex.withLock {
            val epoch = deletionEpoch.get()
            if (!isRecordingActive()) {
                pendingCheckpoints.clear()
                return
            }
            val keys = pendingCheckpoints.keys.toList()
            for (key in keys) {
                if (epoch != deletionEpoch.get() || !isRecordingActive()) {
                    pendingCheckpoints.clear()
                    return
                }
                val record = pendingCheckpoints.remove(key) ?: continue
                withContext(ioDispatcher) {
                    if (epoch != deletionEpoch.get() || !isRecordingActive()) return@withContext
                    runCatching { repository.savePlaybackSessionAndUpdateTimeline(record) }
                        .onFailure { err ->
                            recordPersistenceFailure(err, isPlayback = true)
                            logcat(LogPriority.ERROR, err) { "Failed to persist YTIE playback session" }
                            // Restore only if no newer coalesced snapshot arrived and no deletion happened
                            if (epoch == deletionEpoch.get() && isRecordingActive()) {
                                pendingCheckpoints.putIfAbsent(key, record)
                            }
                        }
                }
            }
        }
    }

    private suspend fun flushInternal() {
        flushMutex.withLock {
            var batchesProcessed = 0
            while (batchesProcessed < MAX_FLUSH_BATCHES_PER_PASS) {
                val epoch = deletionEpoch.get()
                if (!isRecordingActive()) {
                    synchronized(criticalLock) { criticalQueue.clear() }
                    while (standardChannel.tryReceive().isSuccess) {}
                    return
                }
                val batch = mutableListOf<YtieEventEnvelope>()
                synchronized(criticalLock) {
                    while (batch.size < MAX_BATCH_SIZE && criticalQueue.isNotEmpty()) {
                        batch.add(criticalQueue.removeFirst())
                    }
                }
                var standardTaken = 0
                while (batch.size < MAX_BATCH_SIZE) {
                    val next = standardChannel.tryReceive().getOrNull() ?: break
                    batch.add(next)
                    standardTaken++
                }
                if (standardTaken > 0) {
                    pendingStandardApprox.updateAndGet { (it - standardTaken).coerceAtLeast(0) }
                }
                if (batch.isEmpty()) break

                if (epoch != deletionEpoch.get() || !isRecordingActive()) {
                    break
                }

                val result = withContext(ioDispatcher) {
                    // Dispatch may have suspended across a privacy change, even off then on.
                    if (epoch != deletionEpoch.get() || !isRecordingActive()) return@withContext null
                    runCatching { repository.recordEvents(batch) }
                }
                if (result == null) break
                if (result.isFailure) {
                    val err = result.exceptionOrNull()
                    recordPersistenceFailure(err, isPlayback = false)
                    logcat(LogPriority.ERROR, err) { "Failed to persist YTIE event batch" }
                    if (standardTaken > 0) {
                        droppedStandardEvents.addAndGet(standardTaken.toLong())
                    }
                    if (epoch == deletionEpoch.get() && isRecordingActive()) {
                        // Re-queue critical events at the front so transitions survive transient DB failure
                        val criticalToRestore = batch.filter { it.eventType.isCritical }
                        if (criticalToRestore.isNotEmpty()) {
                            synchronized(criticalLock) {
                                if (epoch != deletionEpoch.get()) return@synchronized
                                for (i in criticalToRestore.indices.reversed()) {
                                    if (criticalQueue.size < MAX_CRITICAL_QUEUE) {
                                        criticalQueue.addFirst(criticalToRestore[i])
                                    } else {
                                        droppedCriticalEvents.incrementAndGet()
                                    }
                                }
                            }
                        }
                    }
                    break
                }
                batchesProcessed++
            }
        }
    }

    private fun recordPersistenceFailure(err: Throwable?, isPlayback: Boolean) {
        persistenceFailures.incrementAndGet()
        if (isPlayback) {
            playbackPersistenceFailures.incrementAndGet()
        }
        lastPersistenceError = err?.message ?: err?.javaClass?.simpleName ?: "unknown_error"
        lastPersistenceFailureUtcMs = nowUtcMs()
    }

    suspend fun runRetentionPruneNow(): Long {
        val days = preferences.rawEventRetentionDays().get()
        if (days <= 0) return 0L
        val cutoff = nowUtcMs() - (days.toLong() * 86_400_000L)
        return withContext(ioDispatcher) {
            repository.pruneRawEventsOlderThan(cutoff).also {
                preferences.lastRetentionPruneUtcMs().set(nowUtcMs())
            }
        }
    }

    suspend fun importLegacyIfNeeded(): Int {
        if (!isRecordingActive()) return 0
        if (preferences.legacyImportedVersion().get() >= YtieSchema.CURRENT_VERSION) return 0
        return withContext(ioDispatcher) {
            val count = repository.importLegacyDataIfNeeded(nowUtcMs())
            preferences.legacyImportedVersion().set(YtieSchema.CURRENT_VERSION)
            count
        }
    }

    private suspend fun recoverPriorUncleanSession(nowUtc: Long) {
        runCatching {
            val latest = repository.getLatestAppSession()
            if (latest != null &&
                latest.sessionId != currentAppSessionId() &&
                latest.terminationState == SessionTerminationState.ACTIVE
            ) {
                // Never fabricate endedAtUtcMs for an unobserved crash/process death!
                repository.upsertAppSession(
                    latest.copy(
                        terminationState = SessionTerminationState.UNCLEAN_OR_PROCESS_DEATH,
                        updatedAtUtcMs = nowUtc,
                    ),
                )
                recoveredUncleanAppSessions.incrementAndGet()
                if (isRecordingActive()) {
                    enqueue(
                        buildEnvelope(
                            eventType = YtieEventType.APP_INTERRUPTED,
                            originScreen = latest.lastScreen ?: YtieScreenContext.SYSTEM.name,
                            origin = EventOrigin.SYSTEM,
                            payload = YtieEventPayload.AppSession(
                                action = "unclean_prior_termination",
                                activeForegroundMs = latest.activeForegroundMs,
                                pipDurationMs = latest.backgroundPipMs,
                                terminationState = SessionTerminationState.UNCLEAN_OR_PROCESS_DEATH,
                                priorUncleanSessionId = latest.sessionId,
                            ),
                            utcMs = nowUtc,
                            monoMs = elapsedMonoMs(),
                        ),
                    )
                }
            }
            val recoveredPb = repository.recoverUncleanPlaybackSessions(currentAppSessionId(), nowUtc)
            if (recoveredPb > 0) {
                recoveredUncleanPlaybackSessions.addAndGet(recoveredPb.toLong())
            }
        }.onFailure {
            logcat(LogPriority.WARN, it) { "Failed to inspect prior YTIE app session" }
        }
    }

    private suspend fun runPostStartupMaintenance(nowUtc: Long) {
        runCatching { importLegacyIfNeeded() }
        val lastPrune = preferences.lastRetentionPruneUtcMs().get()
        if (nowUtc - lastPrune >= 86_400_000L) {
            runCatching { runRetentionPruneNow() }
        }
    }

    private fun enqueue(envelope: YtieEventEnvelope) {
        if (!isRecordingActive()) return
        if (envelope.validate().isFailure) return
        val dedup = envelope.dedupKey
        if (dedup != null) {
            val mono = envelope.elapsedRealtimeMs
            synchronized(dedupLock) {
                val prev = recentDedupKeys[dedup]
                if (prev != null && (mono - prev) in 0L..IN_MEMORY_DEDUP_WINDOW_MS) {
                    return
                }
                recentDedupKeys[dedup] = mono
            }
        }
        if (envelope.eventType.isCritical) {
            synchronized(criticalLock) {
                if (criticalQueue.size >= MAX_CRITICAL_QUEUE) {
                    criticalQueue.removeFirst()
                    droppedCriticalEvents.incrementAndGet()
                }
                criticalQueue.addLast(envelope)
            }
            flushTriggerChannel.trySend(Unit)
        } else {
            if (standardChannel.trySend(envelope).isSuccess) {
                if (pendingStandardApprox.incrementAndGet() >= STANDARD_BATCH_WAKEUP_THRESHOLD) {
                    flushTriggerChannel.trySend(Unit)
                }
            }
        }
    }

    private fun putBoundedCheckpoint(playbackSessionId: String, record: PlaybackSessionRecord) {
        if (!pendingCheckpoints.containsKey(playbackSessionId) && pendingCheckpoints.size >= MAX_PENDING_CHECKPOINTS) {
            val evictKey = pendingCheckpoints.entries
                .sortedWith(
                    compareBy<Map.Entry<String, PlaybackSessionRecord>> { it.value.endedAtUtcMs == null }
                        .thenBy { it.value.startedAtUtcMs },
                )
                .firstOrNull()
                ?.key
            if (evictKey != null && pendingCheckpoints.remove(evictKey) != null) {
                playbackPersistenceFailures.incrementAndGet()
            }
        }
        pendingCheckpoints[playbackSessionId] = record
    }

    private fun buildEnvelope(
        eventType: YtieEventType,
        originScreen: String,
        origin: EventOrigin,
        payload: YtieEventPayload,
        interactionSessionId: String? = null,
        playbackSessionId: String? = null,
        ref: YtieContentRef = YtieContentRef(),
        dedupKey: String? = null,
        utcMs: Long = nowUtcMs(),
        monoMs: Long = elapsedMonoMs(),
    ): YtieEventEnvelope {
        val tz = timeZoneProvider()
        return YtieEventEnvelope(
            eventId = UUID.randomUUID().toString(),
            eventType = eventType,
            schemaVersion = YtieSchema.CURRENT_VERSION,
            occurredAtUtcMs = utcMs,
            timezoneOffsetMinutes = tz.getOffset(utcMs) / 60_000,
            timezoneId = tz.id,
            elapsedRealtimeMs = monoMs,
            appSessionId = currentAppSessionId(),
            interactionSessionId = interactionSessionId,
            playbackSessionId = playbackSessionId,
            canonicalAnimeKey = ref.canonicalAnimeKey,
            localAnimeId = ref.localAnimeId,
            anilistId = ref.anilistId,
            episodeKey = ref.episodeKey,
            localEpisodeId = ref.localEpisodeId,
            sourceId = ref.sourceId,
            editionKey = ref.editionKey,
            originScreen = originScreen,
            origin = origin,
            dedupKey = dedupKey,
            payload = payload,
        )
    }

    private fun buildPlaybackSessionRecord(
        s: ActivePlaybackSession,
        mono: Long,
        endedUtc: Long?,
        endedMono: Long?,
    ): PlaybackSessionRecord {
        val rec = s.reconstructor
        val intervals = rec.snapshotIntervals()
        return PlaybackSessionRecord(
            playbackSessionId = s.playbackSessionId,
            appSessionId = s.appSessionId,
            canonicalAnimeKey = s.ref.canonicalAnimeKey,
            localAnimeId = s.ref.localAnimeId,
            anilistId = s.ref.anilistId,
            episodeKey = s.ref.episodeKey ?: "local_episode:${s.ref.localEpisodeId ?: 0L}",
            localEpisodeId = s.ref.localEpisodeId,
            sourceId = s.ref.sourceId,
            editionKey = s.edition.editionKey,
            startedAtUtcMs = s.startedUtcMs,
            endedAtUtcMs = endedUtc,
            startedMonotonicMs = s.startedMonoMs,
            endedMonotonicMs = endedMono,
            initialPositionMs = s.initialPositionMs,
            finalPositionMs = rec.lastObservedPositionMs,
            episodeDurationMs = s.episodeDurationMs ?: rec.episodeDurationMs,
            activeWatchMs = rec.totalActiveWatchMs,
            mediaConsumedMs = rec.totalMediaConsumedMs,
            pausedMs = rec.totalPausedMs,
            bufferingMs = rec.totalBufferingMs,
            pipMs = rec.totalPipMs,
            wallClockMs = (mono - s.startedMonoMs).coerceAtLeast(0L),
            completionState = s.completionState,
            interruptionReason = s.interruptionReason,
            errorCategory = s.errorCategory,
            lastSpeed = s.lastSpeed,
            selectedLanguage = s.edition.streamLanguage,
            selectedQuality = s.edition.variantLabel,
            seekCount = rec.seekCount,
            pauseCount = rec.pauseCount,
            bufferCount = rec.bufferCount,
            intervals = intervals,
            pauses = rec.snapshotPauses(),
            seeks = rec.snapshotSeeks(),
            isImported = false,
            isIncomplete = rec.hasIncompleteObservation,
            incompleteReason = rec.incompleteReason,
            activeViewingWindows =
            if (kotlin.math.abs(nowUtcMs() - (s.startedUtcMs + mono - s.startedMonoMs)) <= 5_000L) {
                rec.snapshotActiveViewingWindows(s.startedUtcMs, s.startedMonoMs)
            } else {
                emptyList()
            },
        )
    }

    private fun snapshotAppSessionLocked(
        endedUtc: Long?,
        endedMono: Long?,
        terminationState: SessionTerminationState,
        utcMs: Long,
    ): YtieAppSessionRecord {
        return YtieAppSessionRecord(
            sessionId = appSessionId,
            startedAtUtcMs = appSessionStartedUtcMs,
            endedAtUtcMs = endedUtc,
            startedMonotonicMs = appSessionStartedMonoMs,
            endedMonotonicMs = endedMono,
            activeForegroundMs = appAccumulatedForegroundMs,
            backgroundPipMs = appAccumulatedPipMs,
            inactivityMs = appAccumulatedInactivityMs,
            terminationState = terminationState,
            lastScreen = currentScreen,
            screenTransitions = screenTransitions.toList(),
            updatedAtUtcMs = utcMs,
        )
    }

    private fun markUserActivityLocked(mono: Long) {
        val gap = (mono - appLastActivityMonoMs).coerceAtLeast(0L)
        if (gap >= INACTIVITY_GAP_THRESHOLD_MS) {
            appAccumulatedInactivityMs += gap
        }
        appLastActivityMonoMs = mono
    }

    private fun pauseDetailsVisitsLocked(mono: Long) {
        detailsVisits.values.forEach { visit ->
            synchronized(visit) {
                visit.activeSegmentStartMonoMs?.let { start ->
                    visit.accumulatedActiveMs += (mono - start).coerceAtLeast(0L)
                    visit.activeSegmentStartMonoMs = null
                }
            }
        }
    }

    private fun resumeDetailsVisitsLocked(mono: Long) {
        detailsVisits.values.forEach { visit ->
            synchronized(visit) {
                if (visit.activeSegmentStartMonoMs == null) {
                    visit.activeSegmentStartMonoMs = mono
                }
            }
        }
    }

    fun contentRefForAnime(anime: Anime): YtieContentRef {
        val anilistId = anime.getAnilistId()
        return YtieContentRef(
            canonicalAnimeKey = YtieContentRef.animeKey(anilistId, anime.source, anime.url, anime.id),
            localAnimeId = anime.id,
            anilistId = anilistId,
            sourceId = anime.source,
        )
    }

    fun contentRefForEpisode(
        anime: Anime,
        episode: Episode,
        editionKey: String? = null,
        sourceIdOverride: Long? = null,
    ): YtieContentRef {
        val anilistId = anime.getAnilistId()
        val effectiveSourceId = sourceIdOverride?.takeIf { it != 0L } ?: anime.source
        return YtieContentRef(
            canonicalAnimeKey = YtieContentRef.animeKey(anilistId, effectiveSourceId, anime.url, anime.id),
            localAnimeId = anime.id,
            anilistId = anilistId,
            sourceId = effectiveSourceId,
            episodeKey = YtieContentRef.episodeKey(effectiveSourceId, anime.url, episode.url, episode.id),
            localEpisodeId = episode.id,
            episodeNumber = episode.episodeNumber.toFloat(),
            editionKey = editionKey,
        )
    }

    fun contentRefForHomeItem(item: HomeMediaItem): YtieContentRef {
        val anilistId = item.anilistId ?: item.id.removePrefix("anilist_").toIntOrNull()
        val rawUrl = item.id.removePrefix("animekai_").removePrefix("anidb_").removePrefix("source_").takeIf {
            !YtieEventEnvelope.containsForbiddenSecretOrRawUrl(it)
        }
        val key = YtieContentRef.animeKey(
            anilistId = anilistId,
            sourceId = item.sourceId,
            animeUrl = rawUrl,
            localAnimeId = item.localAnimeId,
        )
        return YtieContentRef(
            canonicalAnimeKey = key,
            localAnimeId = item.localAnimeId,
            anilistId = anilistId,
            sourceId = item.sourceId,
        )
    }

    private data class ActiveDetailsVisit(
        val interactionSessionId: String,
        val ref: YtieContentRef,
        val navigationOrigin: String,
        val startedUtcMs: Long,
        val startedMonoMs: Long,
        var activeSegmentStartMonoMs: Long?,
        var accumulatedActiveMs: Long = 0L,
        var synopsisExpanded: Boolean = false,
        var episodeListInteracted: Boolean = false,
        var relatedSelected: Boolean = false,
        var sourceChanged: Boolean = false,
        var libraryChanged: Boolean = false,
        var convertedToPlayback: Boolean = false,
        val isRevisit: Boolean = false,
        val timeSincePreviousVisitMs: Long? = null,
    )

    private data class ActiveSearchSession(
        val sessionId: String,
        var hadSubmission: Boolean = false,
        var selectedAnyResult: Boolean = false,
        var lastResultCount: Int = 0,
        var lastFilters: List<String> = emptyList(),
        var lastSort: String? = null,
    )

    private class ActivePlaybackSession(
        val playbackSessionId: String,
        val appSessionId: String,
        var ref: YtieContentRef,
        var edition: PlaybackEdition,
        val startedUtcMs: Long,
        val startedMonoMs: Long,
        var initialPositionMs: Long,
        var episodeDurationMs: Long?,
        var reconstructor: EpisodeTimelineReconstructor,
        var lastSpeed: Float = 1.0f,
        var startedPlayback: Boolean = false,
        var completionState: String = "IN_PROGRESS",
        var interruptionReason: String? = null,
        var errorCategory: TechnicalErrorCategory = TechnicalErrorCategory.NONE,
        var lastCheckpointEventMonoMs: Long = startedMonoMs,
    )

    companion object {
        const val CHANNEL_CAPACITY = 512
        const val MAX_CRITICAL_QUEUE = 4096
        const val MAX_BATCH_SIZE = 128
        const val MAX_FLUSH_BATCHES_PER_PASS = 64
        const val STANDARD_BATCH_WAKEUP_THRESHOLD = 32
        const val MAX_PENDING_CHECKPOINTS = 32
        const val MAX_ACTIVE_UI_SESSIONS = 64
        const val BATCH_FLUSH_INTERVAL_MS = 1_500L
        const val IN_MEMORY_DEDUP_WINDOW_MS = 1_500L
        const val MAX_IN_MEMORY_DEDUP = 512
        const val INACTIVITY_GAP_THRESHOLD_MS = 60_000L
        const val CHECKPOINT_PERSIST_INTERVAL_MS = 15_000L
    }
}
