package eu.kanade.presentation.more

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.entries.anime.components.formatEpisodeTime
import eu.kanade.presentation.theme.CinematicArtworkFallback
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.RemoveAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.domain.ytie.repository.YtieEventRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private const val HISTORY_PAGE_SIZE = 50

internal enum class HistoryDateRange(val label: String) {
    ALL("All time"),
    TODAY("Today"),
    WEEK("7 days"),
    MONTH("30 days"),
    QUARTER("90 days"),
    ;

    fun cutoffMs(nowMs: Long, zoneId: ZoneId): Long? {
        return when (this) {
            ALL -> null
            TODAY -> LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli()
            WEEK -> nowMs - 7L * DAY_MS
            MONTH -> nowMs - 30L * DAY_MS
            QUARTER -> nowMs - 90L * DAY_MS
        }
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
    }
}

internal enum class HistoryFilter(val label: String) {
    ALL("All"),
    COMPLETED("Completed"),
    UNFINISHED("Unfinished"),
    REWATCH("Rewatches"),
}

internal enum class HistoryCompletion {
    COMPLETED,
    IN_PROGRESS,
    PARTIAL,
    INTERRUPTED,
    ERROR,
    LEGACY,
    UNKNOWN,
}

internal data class HistoryRecord(
    val id: String,
    val animeKey: String,
    val animeId: Long?,
    val localAnimeId: Long?,
    val episodeKey: String,
    val localEpisodeId: Long?,
    val episodeNumber: Double?,
    val episodeTitle: String?,
    val animeTitle: String,
    val cover: AnimeCover?,
    val timestampMs: Long,
    val activeMs: Long,
    val mediaMs: Long,
    val completion: HistoryCompletion,
    val playbackSessionId: String?,
    val legacy: AnimeHistoryWithRelations?,
    val session: PlaybackSessionRecord?,
)

internal data class HistoryEpisodeGroup(
    val key: String,
    val episodeNumber: Double?,
    val title: String,
    val records: List<HistoryRecord>,
)

internal data class HistoryAnimeGroup(
    val key: String,
    val animeId: Long?,
    val title: String,
    val cover: AnimeCover?,
    val episodes: List<HistoryEpisodeGroup>,
    val lastTimestampMs: Long,
    val totalActiveMs: Long,
    val totalMediaMs: Long,
    val hasLegacy: Boolean,
    val hasYtie: Boolean,
) {
    val episodeCount: Int get() = episodes.size
    val sessionCount: Int get() = episodes.sumOf { ep -> ep.records.count { it.session != null } }
}

object WatchHistoryScreen : Screen {

    @Composable
    override fun Content() = HistoryContent()

    @Composable
    internal fun HistoryContent(
        initialAnimeKey: String? = null,
        embedded: Boolean = false,
        externalSearchOpen: Boolean = false,
        reloadTrigger: Int = 0,
        exportTrigger: Int = 0,
        clearAllTrigger: Int = 0,
        onHasAnyHistoryChange: ((Boolean) -> Unit)? = null,
    ) {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val ytieEngine = remember { Injekt.get<YtieBehaviouralEngine>() }
        val ytieRepository = remember { Injekt.get<YtieEventRepository>() }
        val ytiePreferences = remember { Injekt.get<YtiePreferences>() }
        val getAnime = remember { Injekt.get<GetAnime>() }
        val getEpisode = remember { Injekt.get<GetEpisode>() }
        val getAnimeHistory = remember { Injekt.get<GetAnimeHistory>() }
        val removeAnimeHistory = remember { Injekt.get<RemoveAnimeHistory>() }
        val playerPreferences = remember { Injekt.get<PlayerPreferences>() }

        var sessions by remember { mutableStateOf<List<PlaybackSessionRecord>>(emptyList()) }
        var offset by remember { mutableStateOf(0) }
        var hasMore by remember { mutableStateOf(true) }
        var loading by remember { mutableStateOf(false) }
        var loadedOnce by remember { mutableStateOf(false) }
        var loadError by remember { mutableStateOf<String?>(null) }

        val animeTitles = remember { mutableStateMapOf<Long, String>() }
        val animeCovers = remember { mutableStateMapOf<Long, AnimeCover>() }
        val episodeMeta = remember { mutableStateMapOf<Long, Episode>() }
        val animeAttempted = remember { mutableSetOf<Long>() }

        var searchOpen by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        var sortAscending by remember { mutableStateOf(false) }
        var dateRange by remember { mutableStateOf(HistoryDateRange.ALL) }
        var filter by remember { mutableStateOf(HistoryFilter.ALL) }
        var expandedAnime by remember { mutableStateOf(setOfNotNull(initialAnimeKey)) }
        var expandedEpisodes by remember { mutableStateOf<Set<String>>(emptySet()) }
        var expandedSessions by remember { mutableStateOf<Set<String>>(emptySet()) }
        var pendingSessionDelete by remember { mutableStateOf<HistoryRecord?>(null) }
        var pendingGroupDelete by remember { mutableStateOf<HistoryAnimeGroup?>(null) }
        var showClearAll by remember { mutableStateOf(false) }
        var clearLegacyToo by remember { mutableStateOf(true) }

        val legacyHistory by remember { getAnimeHistory.subscribe("") }.collectAsState(initial = emptyList())

        suspend fun loadNextPage() {
            if (loading || !hasMore) return
            loading = true
            loadError = null
            runCatching {
                val rows = withContext(Dispatchers.IO) {
                    if (initialAnimeKey == null) {
                        ytieRepository.getPlaybackSessionPage(HISTORY_PAGE_SIZE, offset)
                    } else {
                        ytieRepository.getPlaybackSessionPageForAnime(initialAnimeKey, HISTORY_PAGE_SIZE, offset)
                    }
                }
                val missingAnimeIds = rows.mapNotNull { it.localAnimeId }
                    .distinct()
                    .filter { it !in animeTitles && it !in animeAttempted }
                val resolvedTitles = mutableMapOf<Long, String>()
                val resolvedCovers = mutableMapOf<Long, AnimeCover>()
                val resolvedEpisodes = mutableMapOf<Long, Episode>()
                withContext(Dispatchers.IO) {
                    missingAnimeIds.forEach { id ->
                        animeAttempted += id
                        val anime = runCatching { getAnime.await(id) }.getOrNull() ?: return@forEach
                        resolvedTitles[id] = anime.title
                        resolvedCovers[id] = anime.asAnimeCover()
                    }
                    rows.mapNotNull { it.localEpisodeId }
                        .distinct()
                        .filter { it !in episodeMeta }
                        .forEach { id -> getEpisode.await(id)?.let { resolvedEpisodes[id] = it } }
                }
                resolvedTitles.forEach { (id, title) -> animeTitles[id] = title }
                resolvedCovers.forEach { (id, cover) -> animeCovers[id] = cover }
                resolvedEpisodes.forEach { (id, episode) -> episodeMeta[id] = episode }
                sessions = (sessions + rows).distinctBy { it.playbackSessionId }
                offset += rows.size
                hasMore = rows.size == HISTORY_PAGE_SIZE
            }.onFailure { loadError = it.message ?: "Unable to load watch history" }
            loading = false
            loadedOnce = true
        }

        LaunchedEffect(Unit) { loadNextPage() }

        val records = remember(
            sessions,
            legacyHistory,
            animeTitles.size,
            animeCovers.size,
            episodeMeta.size,
        ) {
            toHistoryRecords(
                sessions = sessions,
                legacy = legacyHistory,
                animeTitles = animeTitles.toMap(),
                covers = animeCovers.toMap(),
                episodes = episodeMeta.toMap(),
            )
        }
        val nowMs = remember(records, dateRange) { System.currentTimeMillis() }
        val groups = remember(records, searchQuery, filter, dateRange, sortAscending, nowMs) {
            groupHistory(
                records = records,
                search = searchQuery,
                filter = filter,
                range = dateRange,
                nowMs = nowMs,
                ascending = sortAscending,
                zoneId = ZoneId.systemDefault(),
            ).filter { initialAnimeKey == null || initialAnimeKey == it.key }
        }
        val hasAnyHistory = sessions.isNotEmpty() || legacyHistory.isNotEmpty()
        LaunchedEffect(hasAnyHistory, onHasAnyHistoryChange) {
            onHasAnyHistoryChange?.invoke(hasAnyHistory)
        }
        LaunchedEffect(embedded, externalSearchOpen) {
            if (embedded) {
                searchOpen = externalSearchOpen
                if (!externalSearchOpen) searchQuery = ""
            }
        }

        fun toggleAnime(key: String) {
            expandedAnime = if (key in expandedAnime) expandedAnime - key else expandedAnime + key
        }

        fun toggleEpisode(key: String) {
            expandedEpisodes = if (key in expandedEpisodes) expandedEpisodes - key else expandedEpisodes + key
        }

        fun toggleSession(key: String) {
            expandedSessions = if (key in expandedSessions) expandedSessions - key else expandedSessions + key
        }

        fun deleteRecord(record: HistoryRecord) {
            val sessionId = record.playbackSessionId
            if (sessionId != null && record.session != null) {
                scope.launch {
                    runCatching {
                        ytieEngine.deletePlaybackSession(record.animeKey, sessionId)
                        sessions = sessions.filterNot { it.playbackSessionId == sessionId }
                    }.onSuccess {
                        context.toast("Playback session removed")
                    }.onFailure {
                        context.toast("Failed to remove playback session")
                    }
                }
            } else {
                val legacy = record.legacy ?: return
                scope.launch {
                    runCatching { removeAnimeHistory.await(legacy) }
                        .onSuccess { context.toast("History entry reset") }
                        .onFailure { context.toast("Failed to reset history entry") }
                }
            }
        }

        fun deleteGroup(group: HistoryAnimeGroup) {
            val groupRecords = records.filter { it.animeKey == group.key }
            val ytieTargets = groupRecords.filter { it.session != null }
                .mapNotNull { record -> record.animeKey to record.localAnimeId }
                .distinct()
            val legacyTargets = groupRecords.mapNotNull { it.legacy }.distinctBy { it.id }
            val legacyAnimeIds = legacyTargets.map { it.animeId }.distinct()
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        ytieTargets.forEach { (key, localAnimeId) ->
                            ytieEngine.deleteAnimeData(key, localAnimeId)
                        }
                        legacyAnimeIds.forEach { animeId -> removeAnimeHistory.await(animeId) }
                    }
                    sessions = sessions.filterNot { it.canonicalAnimeKey == group.key }
                    expandedAnime = expandedAnime - group.key
                }.onSuccess {
                    context.toast("History removed for ${group.title}")
                }.onFailure {
                    context.toast("Failed to remove history")
                }
            }
        }

        fun clearAllHistory() {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        ytieEngine.clearAllData()
                        if (clearLegacyToo) removeAnimeHistory.awaitAll()
                    }
                    sessions = emptyList()
                    offset = 0
                    hasMore = false
                    expandedAnime = emptySet()
                    expandedEpisodes = emptySet()
                    expandedSessions = emptySet()
                }.onSuccess {
                    context.toast("Watch history cleared")
                }.onFailure {
                    context.toast("Failed to clear watch history")
                }
            }
        }

        val exportLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                runCatching {
                    ytieEngine.flush()
                    val doc = withContext(Dispatchers.IO) {
                        ytieRepository.buildExportDocument(ytiePreferences.deviceId())
                    }
                    val encoded = withContext(Dispatchers.Default) {
                        Json {
                            prettyPrint = true
                            encodeDefaults = true
                        }.encodeToString(doc)
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(encoded.toByteArray(Charsets.UTF_8))
                        } ?: error("Unable to open output stream")
                    }
                }.onSuccess {
                    context.toast("Watch history exported")
                }.onFailure {
                    context.toast("Failed to export watch history")
                }
            }
        }

        LaunchedEffect(embedded, reloadTrigger) {
            if (embedded && reloadTrigger > 0) {
                sessions = emptyList()
                offset = 0
                hasMore = true
                loadedOnce = false
                loadNextPage()
            }
        }
        LaunchedEffect(embedded, exportTrigger) {
            if (embedded && exportTrigger > 0 && hasAnyHistory) {
                exportLauncher.launch("yakusoku-watch-history.json")
            }
        }
        LaunchedEffect(embedded, clearAllTrigger) {
            if (embedded && clearAllTrigger > 0 && hasAnyHistory) {
                showClearAll = true
            }
        }

        val maxWidth = recommendedContentMaxWidth()
        val motion = cinematicMotionEnabled()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(eu.kanade.presentation.theme.CinematicTheme.colors.canvas)
                .then(
                    if (embedded) {
                        Modifier
                    } else {
                        Modifier.windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                        )
                    },
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                if (!embedded) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = navigator::pop) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                tint = CinematicTokens.TextPrimary,
                            )
                        }
                        Text(
                            text = "Watch history",
                            style = CinematicTokens.ScreenHeadingStyle.copy(
                                color = CinematicTokens.TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.weight(1f).padding(start = 4.dp),
                        )
                        IconButton(
                            onClick = {
                                sessions = emptyList()
                                offset = 0
                                hasMore = true
                                loadedOnce = false
                                scope.launch { loadNextPage() }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Reload watch history",
                                tint = CinematicTokens.TextSecondary,
                            )
                        }
                        IconButton(
                            onClick = { exportLauncher.launch("yakusoku-watch-history.json") },
                            enabled = hasAnyHistory,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = "Export watch history",
                                tint = if (hasAnyHistory) CinematicTokens.TextSecondary else CinematicTokens.Divider,
                            )
                        }
                        IconButton(
                            onClick = { showClearAll = true },
                            enabled = hasAnyHistory,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Clear watch history",
                                tint = if (hasAnyHistory) CinematicTokens.TextSecondary else CinematicTokens.Divider,
                            )
                        }
                        IconButton(
                            onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) searchQuery = ""
                            },
                        ) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                                contentDescription = "Search watch history",
                                tint = CinematicTokens.TextSecondary,
                            )
                        }
                    }
                    HorizontalDivider(color = eu.kanade.presentation.theme.CinematicTheme.colors.divider)
                }

                AnimatedVisibility(visible = searchOpen) {
                    Column {
                        eu.kanade.presentation.theme.CinematicSearchField(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            label = "Search watch history",
                            placeholder = "Titles and episodes",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                        HorizontalDivider(color = CinematicTokens.Divider)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CinematicFilterChip(
                        selected = !sortAscending,
                        onClick = { sortAscending = false },
                        label = "Newest",
                    )
                    CinematicFilterChip(
                        selected = sortAscending,
                        onClick = { sortAscending = true },
                        label = "Oldest",
                    )
                    HistoryFilter.values().forEach { option ->
                        CinematicFilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = option.label,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryDateRange.values().forEach { option ->
                        CinematicFilterChip(
                            selected = dateRange == option,
                            onClick = { dateRange = option },
                            label = option.label,
                        )
                    }
                }
                HorizontalDivider(color = CinematicTokens.Divider)

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    if (!loadedOnce && loading) {
                        item(key = "initial-loading") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(40.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = CinematicTokens.AccentGold)
                            }
                        }
                    }

                    loadError?.let { message ->
                        item(key = "error") {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.Error),
                                )
                                Spacer(Modifier.height(8.dp))
                                CinematicTextButton(
                                    text = "Retry",
                                    onClick = { scope.launch { loadNextPage() } },
                                )
                            }
                        }
                    }

                    if (loadedOnce && groups.isEmpty() && loadError == null) {
                        item(key = "empty") {
                            val hasFilters = searchQuery.isNotBlank() ||
                                filter != HistoryFilter.ALL ||
                                dateRange != HistoryDateRange.ALL
                            CinematicEmptyState(
                                title = if (hasFilters || hasAnyHistory) "No matching records" else "No watch history",
                                subtitle = if (hasFilters) {
                                    "Try another search, filter, or date range."
                                } else {
                                    "Episodes you stream will appear here, grouped by anime."
                                },
                                actionText = if (hasFilters) "Clear filters" else null,
                                onActionClick = if (hasFilters) {
                                    {
                                        searchQuery = ""
                                        filter = HistoryFilter.ALL
                                        dateRange = HistoryDateRange.ALL
                                    }
                                } else {
                                    null
                                },
                                icon = Icons.Outlined.History,
                                modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                            )
                        }
                    }

                    val zoneId = ZoneId.systemDefault()
                    val today = LocalDate.now(zoneId)
                    var previousDateLabel: String? = null
                    groups.forEach { group ->
                        val dateLabel = historyDateLabel(group.lastTimestampMs, today, zoneId)
                        if (dateLabel != previousDateLabel) {
                            previousDateLabel = dateLabel
                            item(key = "date-$dateLabel-${group.key}") {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = dateLabel.uppercase(Locale.getDefault()),
                                        style = CinematicTokens.OverlineStyle,
                                        color = CinematicTokens.AccentGold,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    )
                                    HorizontalDivider(color = CinematicTokens.Divider)
                                }
                            }
                        }
                        item(key = "group-${group.key}") {
                            AnimeGroupRow(
                                group = group,
                                expanded = group.key in expandedAnime,
                                onToggle = { toggleAnime(group.key) },
                                onDelete = { pendingGroupDelete = group },
                            )
                        }
                        if (group.key in expandedAnime) {
                            group.episodes.forEach { episodeGroup ->
                                val episodeExpansionKey = "${group.key}|${episodeGroup.key}"
                                item(key = "episode-$episodeExpansionKey") {
                                    EpisodeGroupRow(
                                        episode = episodeGroup,
                                        expanded = episodeExpansionKey in expandedEpisodes,
                                        onToggle = { toggleEpisode(episodeExpansionKey) },
                                        onResume = {
                                            val target = episodeGroup.records.firstOrNull { it.session != null }
                                                ?: episodeGroup.records.firstOrNull()
                                            val animeId = target?.animeId ?: group.animeId
                                            val episodeId = target?.localEpisodeId
                                            if (animeId != null && episodeId != null) {
                                                val extPlayer = playerPreferences.alwaysUseExternalPlayer().get()
                                                scope.launch {
                                                    MainActivity.startPlayerActivity(
                                                        context,
                                                        animeId,
                                                        episodeId,
                                                        extPlayer,
                                                    )
                                                }
                                            }
                                        },
                                    )
                                }
                                if (episodeExpansionKey in expandedEpisodes) {
                                    items(episodeGroup.records, key = { "record-${it.id}" }) { record ->
                                        val resumeAction: (() -> Unit)? = run {
                                            val animeId = record.animeId
                                            val episodeId = record.localEpisodeId
                                            if (animeId != null && episodeId != null) {
                                                {
                                                    val extPlayer = playerPreferences
                                                        .alwaysUseExternalPlayer().get()
                                                    scope.launch {
                                                        MainActivity.startPlayerActivity(
                                                            context,
                                                            animeId,
                                                            episodeId,
                                                            extPlayer,
                                                        )
                                                    }
                                                }
                                            } else {
                                                null
                                            }
                                        }
                                        SessionRecordCard(
                                            record = record,
                                            expanded = record.id in expandedSessions,
                                            motionEnabled = motion,
                                            onToggleDetails = { toggleSession(record.id) },
                                            onDelete = { pendingSessionDelete = record },
                                            onResume = resumeAction,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (groups.any { it.hasLegacy }) {
                        item(key = "legacy-note") {
                            Text(
                                text = "Legacy entries come from the previous history system. They have no " +
                                    "recorded durations, replays or session details, and are shown one row per episode.",
                                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }

                    if (hasMore) {
                        item(key = "load-more") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CinematicTextButton(
                                    text = if (loading) "Loading..." else "Load older records",
                                    onClick = { scope.launch { loadNextPage() } },
                                    enabled = !loading,
                                )
                            }
                        }
                    }
                }
            }

            pendingSessionDelete?.let { record ->
                KineticDialog(
                    onDismissRequest = { pendingSessionDelete = null },
                    title = "Remove this record?",
                    icon = Icons.Outlined.DeleteOutline,
                    message = if (record.session != null) {
                        "This playback session and its raw events are deleted. The affected timeline is " +
                            "rebuilt and behavioural evidence is refreshed. Your library and watch progress are untouched."
                    } else {
                        "This legacy history entry is reset. Your library and watch progress are untouched."
                    },
                    confirmText = "Remove",
                    onConfirm = {
                        deleteRecord(record)
                        pendingSessionDelete = null
                    },
                    isDestructive = true,
                )
            }

            pendingGroupDelete?.let { group ->
                KineticDialog(
                    onDismissRequest = { pendingGroupDelete = null },
                    title = "Delete history for ${group.title}?",
                    icon = Icons.Outlined.DeleteOutline,
                    message = "All playback sessions and legacy entries for this anime are removed, and " +
                        "behavioural evidence is refreshed. Your library and progress are untouched.",
                    confirmText = "Delete",
                    onConfirm = {
                        deleteGroup(group)
                        pendingGroupDelete = null
                    },
                    isDestructive = true,
                )
            }

            if (showClearAll) {
                KineticDialog(
                    onDismissRequest = { showClearAll = false },
                    title = "Clear all watch history?",
                    icon = Icons.Outlined.DeleteOutline,
                    message = "Deletes all locally recorded playback sessions, events, timelines and aggregates. " +
                        "Your anime library, watch progress and backups remain untouched.",
                    confirmText = "Clear history",
                    onConfirm = {
                        showClearAll = false
                        clearAllHistory()
                    },
                    isDestructive = true,
                    content = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { clearLegacyToo = !clearLegacyToo }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = clearLegacyToo,
                                onCheckedChange = { clearLegacyToo = it },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = CinematicTokens.AccentGold,
                                    uncheckedColor = CinematicTokens.TextSecondary,
                                    checkmarkColor = CinematicTokens.Canvas,
                                ),
                            )
                            Text(
                                text = "Also clear legacy history entries",
                                style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun AnimeGroupRow(
    group: HistoryAnimeGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CoverThumbnail(
                cover = group.cover,
                title = group.title,
                modifier = Modifier.width(96.dp).aspectRatio(16f / 9f),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = group.title,
                    style = CinematicTokens.BodyLargeStyle.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.TextPrimary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(group.episodeCount)
                        append(if (group.episodeCount == 1) " episode" else " episodes")
                        append(" · ")
                        append(group.sessionCount)
                        append(if (group.sessionCount == 1) " session" else " sessions")
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                )
                if (group.totalActiveMs > 0L) {
                    Text(
                        text = "Recorded active time ${formatEpisodeTime(group.totalActiveMs)}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CinematicTokens.TextSecondary,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (group.hasLegacy) HistoryBadge("Legacy", CinematicTokens.TextSecondary)
                    if (group.hasYtie) HistoryBadge("Sessions", CinematicTokens.AccentGold)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete history for ${group.title}",
                    tint = CinematicTokens.TextSecondary,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = CinematicTokens.TextSecondary,
            )
        }
        HorizontalDivider(color = CinematicTokens.Divider)
    }
}

@Composable
private fun EpisodeGroupRow(
    episode: HistoryEpisodeGroup,
    expanded: Boolean,
    onToggle: () -> Unit,
    onResume: () -> Unit,
) {
    val canResume = episode.records.any { it.animeId != null && it.localEpisodeId != null }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable(onClick = onToggle)
            .padding(start = 28.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    color = CinematicTokens.TextPrimary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sessionCount = episode.records.count { it.session != null }
            val activeMs = episode.records.sumOf { it.activeMs }
            Text(
                text = buildString {
                    if (sessionCount > 0) {
                        append(sessionCount)
                        append(if (sessionCount == 1) " session" else " sessions")
                        if (activeMs > 0) {
                            append(" · ")
                            append(formatEpisodeTime(activeMs))
                        }
                    }
                    if (episode.records.any { it.legacy != null }) {
                        if (isNotEmpty()) append(" · ")
                        append("legacy")
                    }
                },
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
            )
        }
        if (canResume) {
            IconButton(onClick = onResume) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Resume ${episode.title}",
                    tint = CinematicTokens.AccentGold,
                )
            }
        }
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = if (expanded) "Collapse episode" else "Expand episode",
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SessionRecordCard(
    record: HistoryRecord,
    expanded: Boolean,
    motionEnabled: Boolean,
    onToggleDetails: () -> Unit,
    onDelete: () -> Unit,
    onResume: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeGroupedSurface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatHistoryTimestamp(record.timestampMs),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CinematicTokens.TextPrimary,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                    Text(
                        text = buildString {
                            append("Active ")
                            append(formatEpisodeTime(record.activeMs))
                            if (record.mediaMs > 0) {
                                append(" · Media ")
                                append(formatEpisodeTime(record.mediaMs))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CinematicTokens.TextSecondary,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
                HistoryBadge(
                    text = completionLabel(record.completion),
                    color = completionColor(record.completion),
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove record",
                        tint = CinematicTokens.TextSecondary,
                    )
                }
            }

            val session = record.session
            if (session != null) {
                SessionTimeline(record = session)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = buildString {
                            append(formatEpisodeTime(session.initialPositionMs))
                            append(" → ")
                            append(formatEpisodeTime(session.finalPositionMs))
                            val sessionDuration = session.episodeDurationMs
                            if (sessionDuration != null && sessionDuration > 0) {
                                append(" / ")
                                append(formatEpisodeTime(sessionDuration))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CinematicTokens.TextSecondary,
                            fontFeatureSettings = "tnum",
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    if (onResume != null) {
                        IconButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Resume episode",
                                tint = CinematicTokens.AccentGold,
                            )
                        }
                    }
                    CinematicTextButton(
                        text = if (expanded) "Hide details" else "Details",
                        onClick = onToggleDetails,
                        contentColor = CinematicTokens.TextSecondary,
                        modifier = Modifier.semantics {
                            stateDescription = if (expanded) "Expanded" else "Collapsed"
                        },
                    )
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = if (motionEnabled) {
                        fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                            expandVertically(tween(CinematicTokens.DurationExpandCollapseMs))
                    } else {
                        EnterTransition.None
                    },
                    exit = if (motionEnabled) {
                        fadeOut(tween(CinematicTokens.DurationFastMs)) +
                            shrinkVertically(tween(CinematicTokens.DurationExpandCollapseMs))
                    } else {
                        ExitTransition.None
                    },
                ) {
                    SessionDetails(record = session)
                }
            } else {
                Text(
                    text = "Legacy history entry · no session metadata recorded",
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                )
                if (onResume != null) {
                    CinematicTextButton(text = "Resume", onClick = onResume)
                }
            }
        }
    }
}

@Composable
private fun SessionDetails(record: PlaybackSessionRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        StatRow("Started", formatHistoryTimestamp(record.startedAtUtcMs))
        StatRow("Ended", record.endedAtUtcMs?.let { formatHistoryTimestamp(it) } ?: "Not recorded")
        StatRow("Active watch", formatEpisodeTime(record.activeWatchMs))
        StatRow("Media consumed", formatEpisodeTime(record.mediaConsumedMs))
        StatRow("Elapsed", formatEpisodeTime(record.wallClockMs))
        StatRow("Paused", formatEpisodeTime(record.pausedMs))
        StatRow("Buffering", formatEpisodeTime(record.bufferingMs))
        if (record.pipMs > 0) StatRow("Picture-in-picture", formatEpisodeTime(record.pipMs))
        val coverage = record.episodeDurationMs?.takeIf { it > 0 }?.let {
            val covered = mergedCoverageMs(record.intervals)
            (covered.toDouble() / it.toDouble()).coerceIn(0.0, 1.0)
        }
        StatRow("Coverage", coverage?.let { "${(it * 100).roundToInt()}%" } ?: "Unknown")
        val durationMs = record.episodeDurationMs
        if (durationMs != null && durationMs > 0) {
            val unobserved = (durationMs - mergedCoverageMs(record.intervals)).coerceAtLeast(0)
            StatRow("Unobserved", formatEpisodeTime(unobserved))
        }
        StatRow("Seeks / pauses / buffers", "${record.seekCount} / ${record.pauseCount} / ${record.bufferCount}")
        StatRow("Speed", "${record.lastSpeed}x")
        StatRow("Completion", completionLabel(record.completionState.toHistoryCompletion()))
        val interruption = record.interruptionReason
        if (interruption != null) {
            StatRow("Interruption", interruption.replace('_', ' '))
        }
        if (record.errorCategory.name != "NONE") {
            StatRow("Technical error", record.errorCategory.name.replace('_', ' '))
        }
        val stream = listOfNotNull(
            record.selectedLanguage?.takeIf { it.isNotBlank() },
            record.selectedQuality?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        if (stream.isNotEmpty()) StatRow("Stream", stream)
        if (durationMs != null && record.finalPositionMs < durationMs) {
            StatRow("Resume at", formatEpisodeTime(record.finalPositionMs))
        }
        if (record.isImported) {
            StatRow("Origin", "Imported")
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = CinematicTokens.BodySmallStyle.copy(
                color = CinematicTokens.TextPrimary,
                fontFeatureSettings = "tnum",
            ),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SessionTimeline(record: PlaybackSessionRecord) {
    val spans = remember(record.playbackSessionId) { buildTimelineSpans(record) }
    val duration = record.episodeDurationMs?.takeIf { it > 0 }
    if (spans.isEmpty() || duration == null) {
        Text(
            text = "Timeline unavailable · episode duration was not recorded",
            style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CinematicTokens.ShapePill)
                .background(CinematicTokens.Divider)
                .semantics {
                    contentDescription = "Session timeline from 0:00 to ${formatEpisodeTime(duration)}. " +
                        "Active ${formatEpisodeTime(record.activeWatchMs)}, media " +
                        "${formatEpisodeTime(record.mediaConsumedMs)}."
                },
        ) {
            spans.forEach { span ->
                Box(
                    modifier = Modifier
                        .weight(span.durationMs.toFloat())
                        .fillMaxHeight()
                        .background(
                            when (span.kind) {
                                TimelineSpanKind.GAP -> CinematicTokens.Divider
                                TimelineSpanKind.WATCHED -> CinematicTokens.AccentGold
                                TimelineSpanKind.REPLAY -> CinematicTokens.Success
                            },
                        ),
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "0:00",
                style = CinematicTokens.MetadataStyle.copy(
                    color = CinematicTokens.TextSecondary,
                    fontFeatureSettings = "tnum",
                ),
            )
            Text(
                text = formatEpisodeTime(duration),
                style = CinematicTokens.MetadataStyle.copy(
                    color = CinematicTokens.TextSecondary,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TimelineLegend(color = CinematicTokens.AccentGold, label = "Watched")
            TimelineLegend(color = CinematicTokens.Success, label = "Replayed")
            TimelineLegend(color = CinematicTokens.Divider, label = "Not observed")
        }
    }
}

@Composable
private fun TimelineLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(6.dp).clip(CinematicTokens.ShapePill).background(color))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = CinematicTokens.TextSecondary),
        )
    }
}

@Composable
private fun CoverThumbnail(cover: AnimeCover?, title: String, modifier: Modifier = Modifier) {
    eu.kanade.presentation.theme.CinematicAsyncArtwork(
        transitionKey = eu.kanade.presentation.theme.canonicalAnimeTransitionKey(
            localAnimeId = cover?.animeId,
            fallbackKey = title,
        ),
        model = cover,
        title = title,
        aspectRatio = 16f / 9f,
        shape = CinematicTokens.ShapePosterV2,
        contentDescription = title,
        modifier = modifier,
    )
}

@Composable
private fun HistoryBadge(text: String, color: Color) {
    Surface(shape = CinematicTokens.ShapePill, color = color.copy(alpha = 0.16f)) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.Medium,
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}

private enum class TimelineSpanKind { GAP, WATCHED, REPLAY }

private data class TimelineSpan(val durationMs: Long, val kind: TimelineSpanKind)

private fun buildTimelineSpans(record: PlaybackSessionRecord): List<TimelineSpan> {
    val duration = record.episodeDurationMs?.takeIf { it > 0 } ?: return emptyList()
    val spans = mutableListOf<TimelineSpan>()
    var cursor = 0L
    record.intervals.sortedBy { it.startMs }.forEach { interval ->
        val start = interval.startMs.coerceIn(0L, duration)
        val end = interval.endMs.coerceIn(0L, duration)
        if (end <= start) return@forEach
        if (start > cursor) {
            spans += TimelineSpan(start - cursor, TimelineSpanKind.GAP)
        }
        val visibleStart = max(start, cursor)
        if (end > visibleStart) {
            spans += TimelineSpan(
                durationMs = end - visibleStart,
                kind = if (interval.visitCount > 1) TimelineSpanKind.REPLAY else TimelineSpanKind.WATCHED,
            )
        }
        cursor = max(cursor, end)
    }
    if (cursor < duration) {
        spans += TimelineSpan(duration - cursor, TimelineSpanKind.GAP)
    }
    return spans.filter { it.durationMs > 0 }
}

private fun mergedCoverageMs(intervals: List<WatchedInterval>): Long {
    if (intervals.isEmpty()) return 0L
    val sorted = intervals.sortedBy { it.startMs }
    var total = 0L
    var currentStart = sorted.first().startMs
    var currentEnd = sorted.first().endMs
    for (index in 1 until sorted.size) {
        val interval = sorted[index]
        if (interval.startMs <= currentEnd) {
            currentEnd = max(currentEnd, interval.endMs)
        } else {
            total += (currentEnd - currentStart).coerceAtLeast(0L)
            currentStart = interval.startMs
            currentEnd = interval.endMs
        }
    }
    return total + (currentEnd - currentStart).coerceAtLeast(0L)
}

internal fun toHistoryRecords(
    sessions: List<PlaybackSessionRecord>,
    legacy: List<AnimeHistoryWithRelations>,
    animeTitles: Map<Long, String>,
    covers: Map<Long, AnimeCover>,
    episodes: Map<Long, Episode>,
): List<HistoryRecord> {
    val ytieEpisodeIds = sessions.mapNotNull { it.localEpisodeId }.toHashSet()
    val sessionRecords = sessions.map { session ->
        val episode = session.localEpisodeId?.let(episodes::get)
        val animeKey = session.canonicalAnimeKey
            ?: session.localAnimeId?.let { "local_anime:$it" }
            ?: "unknown"
        HistoryRecord(
            id = "session:${session.playbackSessionId}",
            animeKey = animeKey,
            animeId = session.localAnimeId,
            localAnimeId = session.localAnimeId,
            episodeKey = session.episodeKey,
            localEpisodeId = session.localEpisodeId,
            episodeNumber = episode?.episodeNumber?.takeIf { it >= 0 },
            episodeTitle = episode?.name,
            animeTitle = session.localAnimeId?.let(animeTitles::get) ?: friendlyAnimeKey(animeKey),
            cover = session.localAnimeId?.let(covers::get),
            timestampMs = session.startedAtUtcMs,
            activeMs = session.activeWatchMs,
            mediaMs = session.mediaConsumedMs,
            completion = session.completionState.toHistoryCompletion(),
            playbackSessionId = session.playbackSessionId,
            legacy = null,
            session = session,
        )
    }
    val legacyRecords = legacy
        .filter { it.episodeId !in ytieEpisodeIds }
        .map { row ->
            val episode = episodes[row.episodeId]
            HistoryRecord(
                id = "legacy:${row.id}",
                animeKey = "local_anime:${row.animeId}",
                animeId = row.animeId,
                localAnimeId = row.animeId,
                episodeKey = "legacy:${row.episodeId}",
                localEpisodeId = row.episodeId,
                episodeNumber = row.episodeNumber.takeIf { it >= 0 }
                    ?: episode?.episodeNumber?.takeIf { it >= 0 },
                episodeTitle = episode?.name,
                animeTitle = row.title,
                cover = row.coverData,
                timestampMs = row.seenAt?.time ?: 0L,
                activeMs = 0L,
                mediaMs = 0L,
                completion = HistoryCompletion.LEGACY,
                playbackSessionId = null,
                legacy = row,
                session = null,
            )
        }
    return sessionRecords + legacyRecords
}

internal fun groupHistory(
    records: List<HistoryRecord>,
    search: String,
    filter: HistoryFilter,
    range: HistoryDateRange,
    nowMs: Long,
    ascending: Boolean,
    zoneId: ZoneId,
): List<HistoryAnimeGroup> {
    val cutoff = range.cutoffMs(nowMs, zoneId)
    val query = search.trim().lowercase(Locale.ROOT)
    val visible = records.filter { record ->
        (cutoff == null || record.timestampMs >= cutoff) && matchesSearch(record, query)
    }
    val grouped = visible.groupBy { it.animeKey }.map { (animeKey, rows) ->
        val episodes = rows.groupBy { it.episodeKey }.map { (episodeKey, episodeRows) ->
            val sorted = episodeRows.sortedByDescending { it.timestampMs }
            val first = sorted.first()
            HistoryEpisodeGroup(
                key = episodeKey,
                episodeNumber = first.episodeNumber,
                title = episodeLabel(first),
                records = sorted,
            )
        }.sortedWith(
            compareBy<HistoryEpisodeGroup> { it.episodeNumber ?: Double.MAX_VALUE }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
        HistoryAnimeGroup(
            key = animeKey,
            animeId = rows.firstNotNullOfOrNull { it.animeId },
            title = rows.first().animeTitle,
            cover = rows.firstNotNullOfOrNull { it.cover },
            episodes = episodes,
            lastTimestampMs = rows.maxOf { it.timestampMs },
            totalActiveMs = rows.sumOf { it.activeMs },
            totalMediaMs = rows.sumOf { it.mediaMs },
            hasLegacy = rows.any { it.session == null },
            hasYtie = rows.any { it.session != null },
        )
    }
    val filtered = when (filter) {
        HistoryFilter.ALL -> grouped
        HistoryFilter.COMPLETED -> grouped.filter { group ->
            group.episodes.any { episode -> episode.records.any { it.completion == HistoryCompletion.COMPLETED } }
        }
        HistoryFilter.UNFINISHED -> grouped.filter { group ->
            group.episodes.any { episode ->
                episode.records.any {
                    it.completion == HistoryCompletion.IN_PROGRESS ||
                        it.completion == HistoryCompletion.PARTIAL ||
                        it.completion == HistoryCompletion.INTERRUPTED ||
                        it.completion == HistoryCompletion.ERROR
                }
            }
        }
        HistoryFilter.REWATCH -> grouped.filter { group ->
            group.episodes.any { episode -> episode.records.count { it.session != null } > 1 }
        }
    }
    return if (ascending) {
        filtered.sortedBy { it.lastTimestampMs }
    } else {
        filtered.sortedByDescending { it.lastTimestampMs }
    }
}

private fun matchesSearch(record: HistoryRecord, query: String): Boolean {
    if (query.isEmpty()) return true
    if (record.animeTitle.lowercase(Locale.ROOT).contains(query)) return true
    if (record.episodeTitle?.lowercase(Locale.ROOT)?.contains(query) == true) return true
    val number = record.episodeNumber ?: return false
    val label = formatEpisodeNumber(number)
    return "ep $label" == query || "episode $label" == query || label == query
}

private fun episodeLabel(record: HistoryRecord): String {
    val number = record.episodeNumber
    val base = when {
        number != null && number >= 0 -> "Episode ${formatEpisodeNumber(number)}"
        else -> "Episode"
    }
    val title = record.episodeTitle?.takeIf { it.isNotBlank() }
    return if (title != null && !title.equals(base, ignoreCase = true)) "$base · $title" else base
}

private fun formatEpisodeNumber(number: Double): String {
    return if (number == number.toLong().toDouble()) number.toLong().toString() else "%.1f".format(Locale.ROOT, number)
}

private fun friendlyAnimeKey(key: String): String {
    return when {
        key.startsWith("anilist:") -> "AniList #${key.removePrefix("anilist:")}"
        key.startsWith("local_anime:") -> "Anime #${key.removePrefix("local_anime:")}"
        key.startsWith("provider:") -> "Streaming title"
        else -> key
    }
}

private fun String.toHistoryCompletion(): HistoryCompletion {
    return when (this) {
        "COMPLETED" -> HistoryCompletion.COMPLETED
        "IN_PROGRESS" -> HistoryCompletion.IN_PROGRESS
        "PARTIAL" -> HistoryCompletion.PARTIAL
        "INTERRUPTED" -> HistoryCompletion.INTERRUPTED
        "ERROR" -> HistoryCompletion.ERROR
        else -> HistoryCompletion.UNKNOWN
    }
}

private fun completionLabel(completion: HistoryCompletion): String {
    return when (completion) {
        HistoryCompletion.COMPLETED -> "Completed"
        HistoryCompletion.IN_PROGRESS -> "In progress"
        HistoryCompletion.PARTIAL -> "Partial"
        HistoryCompletion.INTERRUPTED -> "Interrupted"
        HistoryCompletion.ERROR -> "Error"
        HistoryCompletion.LEGACY -> "Legacy"
        HistoryCompletion.UNKNOWN -> "Unknown"
    }
}

private fun completionColor(completion: HistoryCompletion): Color {
    return when (completion) {
        HistoryCompletion.COMPLETED -> CinematicTokens.AccentGold
        HistoryCompletion.IN_PROGRESS, HistoryCompletion.PARTIAL -> CinematicTokens.TextSecondary
        HistoryCompletion.INTERRUPTED, HistoryCompletion.ERROR -> CinematicTokens.Error
        HistoryCompletion.LEGACY, HistoryCompletion.UNKNOWN -> CinematicTokens.TextSecondary
    }
}

private val historyTimestampFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.getDefault())
private val historyDateHeaderFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

internal fun historyDateLabel(epochMs: Long, today: LocalDate, zoneId: ZoneId): String {
    if (epochMs <= 0L) return "Unknown date"
    val date = Instant.ofEpochMilli(epochMs).atZone(zoneId).toLocalDate()
    return when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(historyDateHeaderFormatter)
    }
}

private fun formatHistoryTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown"
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(historyTimestampFormatter)
}
