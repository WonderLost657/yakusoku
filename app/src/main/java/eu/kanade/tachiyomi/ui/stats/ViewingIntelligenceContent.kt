package eu.kanade.tachiyomi.ui.stats

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.Navigator
import dataanime.AnimeRows
import dataanime.EpisodeRows
import eu.kanade.presentation.more.PersonalizationSettingsScreen
import eu.kanade.presentation.more.WatchHistoryScreen
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicSearchField
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.tachiyomi.data.viewing.AnimeViewingReport
import eu.kanade.tachiyomi.data.viewing.ContentWeight
import eu.kanade.tachiyomi.data.viewing.EditionReport
import eu.kanade.tachiyomi.data.viewing.ViewingGroup
import eu.kanade.tachiyomi.data.viewing.ViewingIntelligence
import eu.kanade.tachiyomi.data.viewing.ViewingPanel
import eu.kanade.tachiyomi.data.viewing.ViewingRow
import eu.kanade.tachiyomi.data.viewing.ViewingSection
import eu.kanade.tachiyomi.data.viewing.humanize
import eu.kanade.tachiyomi.data.viewing.percent
import eu.kanade.tachiyomi.data.viewing.timestamp
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.viewingintelligence.CoverageKind
import tachiyomi.domain.viewingintelligence.ViewingActivity
import tachiyomi.domain.viewingintelligence.ViewingDateRange
import tachiyomi.domain.viewingintelligence.ViewingMetric
import tachiyomi.domain.viewingintelligence.ViewingPeriod
import tachiyomi.domain.viewingintelligence.ViewingUnit
import tachiyomi.presentation.core.screens.LoadingScreen
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import eu.kanade.tachiyomi.data.viewing.durationText as duration

@Composable
internal fun ViewingIntelligenceContent(navigator: Navigator) {
    val intelligence = remember { ViewingIntelligence() }
    val zone = ZoneId.systemDefault()
    var today by remember(zone) { mutableStateOf(LocalDate.now(zone)) }
    LaunchedEffect(zone) {
        while (true) {
            val date = LocalDate.now(zone)
            today = date
            val nextDay = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            delay((nextDay - System.currentTimeMillis()).coerceAtLeast(1000))
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listStates = rememberSaveableStateHolder()

    var section by rememberSaveable { mutableStateOf(ViewingSection.OVERVIEW) }
    var group by rememberSaveable { mutableStateOf<StatisticsGroup?>(null) }
    var period by rememberSaveable { mutableStateOf(ViewingPeriod.MONTH) }
    var customStart by rememberSaveable { mutableStateOf(today.minusDays(29).toString()) }
    var customEnd by rememberSaveable { mutableStateOf(today.toString()) }
    var dateDialog by rememberSaveable { mutableStateOf(false) }
    var showPeriods by remember { mutableStateOf(false) }
    var showExport by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var facet by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(AnimeSort.ACTIVE) }
    var contentWeight by rememberSaveable { mutableStateOf(ContentWeight.TITLES) }
    var selectedAnime by remember { mutableStateOf<AnimeRows?>(null) }
    var selectedEpisode by remember { mutableStateOf<EpisodeRows?>(null) }
    val anime = selectedAnime
    val episode = selectedEpisode
    val range = remember(period, customStart, customEnd, today, zone) {
        val custom = if (period == ViewingPeriod.CUSTOM) {
            ViewingDateRange.fromLocalDates(
                LocalDate.parse(customStart),
                LocalDate.parse(customEnd),
                zone,
            )
        } else {
            null
        }
        period.range(today, zone, custom)
    }

    fun goBack() {
        when {
            selectedEpisode != null -> selectedEpisode = null
            selectedAnime != null -> selectedAnime = null
            section != ViewingSection.OVERVIEW -> {
                section = ViewingSection.OVERVIEW
                if (group?.sections?.size == 1) group = null
            }
            else -> group = null
        }
    }
    BackHandler(section != ViewingSection.OVERVIEW || group != null, ::goBack)

    var revision by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(intelligence) {
        intelligence.changes.collect { revision = (revision ?: 0) + 1 }
    }
    // Reports are scoped to one screen visit and one database observation revision.
    val memo =
        remember(revision) {
            LinkedHashMap<Triple<ViewingSection, ViewingDateRange?, ZoneId>, ViewingPanel>()
        }
    var panel by remember(
        section,
        range,
        zone,
        anime,
        episode,
        revision,
    ) { mutableStateOf<ViewingPanel?>(null) }
    var overviewActivity by remember(range, revision) { mutableStateOf<ViewingActivity?>(null) }
    var overviewGenres by remember(range, revision) { mutableStateOf<ViewingGroup?>(null) }
    LaunchedEffect(section, range, zone, revision) {
        if (section != ViewingSection.OVERVIEW || revision == null) return@LaunchedEffect
        try {
            withContext(Dispatchers.Default) {
                val activity = intelligence.read(ViewingSection.ACTIVITY, range, zone).activity
                val genres = intelligence.read(ViewingSection.CONTENT, range, zone)
                    .contentBreakdowns[ContentWeight.TITLES]?.firstOrNull { it.title == "Genres" }
                activity to genres
            }.let { (activity, genres) ->
                overviewActivity = activity
                overviewGenres = genres
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Individual detailed screens retain their own retry controls.
        }
    }
    var animeDetail by remember(range, anime, revision) { mutableStateOf<AnimeViewingReport?>(null) }
    var edition by remember(range, anime, episode, revision) { mutableStateOf<EditionReport?>(null) }
    var failed by remember(section, range, zone, anime, episode, revision) { mutableStateOf(false) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(section, range, zone, anime, episode, retry, revision) {
        if (revision == null) return@LaunchedEffect
        failed = false
        val cacheKey = Triple(section, range, zone)
        try {
            val animeKey = anime?.anime_key
            when {
                animeKey != null && episode != null -> edition = withContext(Dispatchers.Default) {
                    intelligence.edition(animeKey, episode, range)
                }
                animeKey != null -> animeDetail = withContext(Dispatchers.Default) {
                    intelligence.animeDetail(animeKey, range, zone)
                }.also {
                    if (it.episodes.isEmpty()) {
                        selectedEpisode = null
                        selectedAnime = null
                    }
                }
                else -> panel = memo[cacheKey] ?: withContext(Dispatchers.Default) {
                    intelligence.read(section, range, zone)
                }.also {
                    if (memo.size >= 6) memo.keys.firstOrNull()?.let(memo::remove)
                    memo[cacheKey] = it
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }

    fun export(uri: android.net.Uri?, csv: Boolean) {
        if (uri == null) return
        exporting = true
        scope.launch {
            exportStatus = try {
                withContext(Dispatchers.IO) {
                    val report = intelligence.read(ViewingSection.OVERVIEW, range, zone)
                    val document = viewingExport(report, range, zone, csv)
                    val stream = context.contentResolver.openOutputStream(uri)
                        ?: error("Cannot open export destination")
                    stream.bufferedWriter().use { it.write(document) }
                }
                "Aggregate export saved"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                "Unable to save export"
            } finally {
                exporting = false
            }
        }
    }
    val jsonExport =
        rememberLauncherForActivityResult(
            ActivityResultContracts
                .CreateDocument("application/json"),
        ) {
            export(
                it,
                false,
            )
        }
    val csvExport =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
            export(
                it,
                true,
            )
        }

    if (dateDialog) {
        CustomDatesDialog(
            customStart,
            customEnd,
            zone,
            onDismiss = { dateDialog = false },
        ) { start, end ->
            customStart = start
            customEnd = end
            period = ViewingPeriod.CUSTOM
            dateDialog = false
        }
    }
    val maxWidth = recommendedContentMaxWidth()
    val headerTitle = when {
        episode != null -> episode.title ?: "Episode"
        anime != null -> anime.title ?: "Unknown title"
        section != ViewingSection.OVERVIEW -> section.title
        group != null -> requireNotNull(group).title
        else -> "Statistics"
    }
    val inSubDestination = section != ViewingSection.OVERVIEW ||
        group != null ||
        anime != null ||
        episode != null

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(
                    horizontal = 4.dp,
                    vertical = 4.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (!inSubDestination) navigator.pop() else goBack() }) {
                    Icon(
                        Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = CinematicTokens.TextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    if (inSubDestination) {
                        Text(
                            text = if (group != null &&
                                section != ViewingSection.OVERVIEW &&
                                group?.title != section.title
                            ) {
                                "STATISTICS · ${requireNotNull(group).title.uppercase()}"
                            } else {
                                "STATISTICS"
                            },
                            style = CinematicTokens.OverlineStyle,
                            color = CinematicTokens.AccentGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = headerTitle,
                        style =
                        if (inSubDestination) {
                            CinematicTokens.HeadlineMediumStyle
                        } else {
                            CinematicTokens
                                .ScreenHeadingStyle
                        },
                        color = CinematicTokens.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(color = CinematicTokens.Divider)
            val listKey = listOf(
                group?.name,
                section.name,
                anime?.anime_key,
                episode?.episode_key,
                episode?.edition_key,
            ).joinToString("|")
            listStates.SaveableStateProvider(listKey) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    item("filters") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box {
                                    CinematicFilterChip(
                                        selected = period != ViewingPeriod.ALL,
                                        onClick = { showPeriods = true },
                                        label = "Range · ${period.label}",
                                    )
                                    DropdownMenu(
                                        expanded = showPeriods,
                                        onDismissRequest = { showPeriods = false },
                                    ) {
                                        ViewingPeriod.entries.forEach { option ->
                                            DropdownMenuItem(
                                                text = { Text(option.label) },
                                                onClick = {
                                                    showPeriods = false
                                                    if (option == ViewingPeriod.CUSTOM) {
                                                        dateDialog =
                                                            true
                                                    } else {
                                                        period =
                                                            option
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                                Box {
                                    CinematicOutlinedButton(
                                        text = if (exporting) "Exporting…" else "Export overview",
                                        onClick = { showExport = true },
                                        enabled = !exporting,
                                        icon = Icons.Outlined.Download,
                                    )
                                    DropdownMenu(
                                        expanded = showExport,
                                        onDismissRequest = { showExport = false },
                                    ) {
                                        DropdownMenuItem(text = { Text("JSON") }, onClick = {
                                            showExport = false
                                            jsonExport.launch("yakusoku-viewing.json")
                                        })
                                        DropdownMenuItem(text = { Text("CSV") }, onClick = {
                                            showExport = false
                                            csvExport.launch("yakusoku-viewing.csv")
                                        })
                                    }
                                }
                            }
                            if (period == ViewingPeriod
                                    .CUSTOM
                            ) {
                                Quiet("Custom window · $customStart to $customEnd")
                            }
                            exportStatus?.let { Quiet(it) }
                        }
                    }
                    if (failed && (group == null || section != ViewingSection.OVERVIEW)) {
                        item("error") {
                            CinematicOutlinedButton(
                                text = "Unable to load analytics · Retry",
                                onClick = { retry++ },
                            )
                        }
                        return@LazyColumn
                    }

                    when {
                        section == ViewingSection.OVERVIEW && group != null -> {
                            items(requireNotNull(group).sections, key = { it.name }) { destination ->
                                LinkRow(destination.title, destination.description) { section = destination }
                            }
                        }
                        anime != null && episode != null -> {
                            val current = edition
                            if (current == null) {
                                item("loading") { LoadingScreen() }
                            } else {
                                item("coverage") { EditionCoverage(current) }
                                items(current.sessions, key = { it.playback_session_id }) { s ->
                                    var expanded by rememberSaveable { mutableStateOf(false) }
                                    val motion = cinematicMotionEnabled()
                                    val contained = s.ended_at_utc?.let {
                                        range == null ||
                                            it < range.endExclusiveUtcMs
                                    } == true
                                    Column(
                                        Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .semantics {
                                                stateDescription =
                                                    if (expanded) "Expanded" else "Collapsed"
                                            }
                                            .clickable { expanded = !expanded }
                                            .padding(vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    timestamp(s.started_at_utc, zone),
                                                    color = CinematicTokens.TextPrimary,
                                                    style =
                                                    CinematicTokens.AnimeTitleSmallStyle
                                                        .copy(
                                                            fontFeatureSettings =
                                                            "tnum",
                                                        ),
                                                )
                                                Quiet(
                                                    "${s.completion_state.humanize()} · " +
                                                        if (contained) {
                                                            duration(s.active_watch_ms)
                                                        } else {
                                                            "Outside duration sample"
                                                        },
                                                )
                                            }
                                            Icon(
                                                imageVector =
                                                if (expanded) {
                                                    Icons.Outlined.ExpandLess
                                                } else {
                                                    Icons
                                                        .Outlined.ExpandMore
                                                },
                                                contentDescription = null,
                                                tint = CinematicTokens.TextSecondary,
                                            )
                                        }
                                        AnimatedVisibility(
                                            visible = expanded,
                                            enter =
                                            if (motion) {
                                                fadeIn(
                                                    tween(
                                                        CinematicTokens
                                                            .DurationExpandCollapseMs,
                                                    ),
                                                ) +
                                                    expandVertically(
                                                        tween(
                                                            CinematicTokens
                                                                .DurationExpandCollapseMs,
                                                        ),
                                                    )
                                            } else {
                                                EnterTransition.None
                                            },
                                            exit =
                                            if (motion) {
                                                fadeOut(tween(CinematicTokens.DurationFastMs)) +
                                                    shrinkVertically(
                                                        tween(
                                                            CinematicTokens
                                                                .DurationExpandCollapseMs,
                                                        ),
                                                    )
                                            } else {
                                                ExitTransition.None
                                            },
                                        ) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(top = 4.dp),
                                            ) {
                                                Quiet(
                                                    "Last position ${duration(s.final_position_ms)} · " +
                                                        "speed " +
                                                        "${s.last_speed}×",
                                                )
                                                if (contained) {
                                                    Quiet(
                                                        "Media ${duration(s.media_consumed_ms)} · paused " +
                                                            "${duration(s.paused_ms)} · buffering " +
                                                            "${duration(s.buffering_ms)}",
                                                    )
                                                }
                                                Quiet(
                                                    "${s.seek_count} seeks · ${s.pause_count} pauses · " +
                                                        "${s.buffer_count} " +
                                                        "buffering events",
                                                )
                                                if (s.error_category != "NONE") {
                                                    Quiet(
                                                        s.error_category
                                                            .humanize(),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    HorizontalDivider(color = CinematicTokens.Divider)
                                }
                            }
                        }
                        anime != null -> {
                            item("animeDetail") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Quiet(
                                        "${anime.sessions} viewing sessions · ${anime.episodes} episodes · " +
                                            "${anime.completed} marked complete",
                                    )
                                    Quiet(
                                        "First ${timestamp(anime.first_start, zone)} · Latest " +
                                            "${timestamp(anime.last_start, zone)}",
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(top = 4.dp),
                                    ) {
                                        anime.anime_id?.let { id ->
                                            CinematicOutlinedButton(
                                                text = "Anime details",
                                                onClick = {
                                                    navigator.push(
                                                        AnimeScreen(
                                                            id,
                                                            fromSource = true,
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                        CinematicOutlinedButton(
                                            text = "Watch history",
                                            onClick =
                                            {
                                                navigator
                                                    .push(
                                                        ViewingHistoryLink(
                                                            requireNotNull(
                                                                anime
                                                                    .anime_key,
                                                            ),
                                                        ),
                                                    )
                                            },
                                        )
                                    }
                                }
                            }
                            val list = animeDetail?.episodes
                            if (list == null) {
                                item("loading") { LoadingScreen() }
                            } else {
                                if (list
                                        .isEmpty()
                                ) {
                                    item("empty") { Quiet("No episode editions in this range.") }
                                }
                                items(list, key = { "${it.episode_key}|${it.edition_key}" }) { row ->
                                    val editionNumber = list.count { it.episode_key == row.episode_key }
                                    LinkRow(
                                        row.title ?: "Episode",
                                        "${row.sessions} sessions · " +
                                            if (editionNumber > 1) {
                                                "Edition ${row.edition_key.takeLast(8)}"
                                            } else {
                                                "Edition timeline"
                                            },
                                    ) {
                                        selectedEpisode = row
                                    }
                                }
                                animeDetail?.interactions?.let { details ->
                                    item("animeInteractions") { GroupPanel(details) }
                                }
                            }
                        }
                        else -> {
                            val current = panel
                            if (section == ViewingSection.OVERVIEW) {
                                item("overview") {
                                    if (current == null) {
                                        LoadingScreen()
                                    } else {
                                        OverviewPanel(current)
                                        if (current.metrics[ViewingMetric.SESSIONS] == 0L) {
                                            Quiet("No playback sessions recorded in this range.")
                                        }
                                    }
                                }
                                overviewActivity?.let { activity ->
                                    item("overviewActivity") {
                                        OverviewActivity(activity) {
                                            group =
                                                StatisticsGroup.HABITS
                                            section = ViewingSection.ACTIVITY
                                        }
                                    }
                                }
                                overviewGenres?.let { genres ->
                                    item("overviewGenres") {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            PanelTitle("Most watched genres")
                                            genres.note?.let { Quiet(it) }
                                            val topRows = genres.rows.take(3)
                                            val genreMax = topRows.maxOfOrNull {
                                                it.count
                                                    ?: 0L
                                            }?.coerceAtLeast(1L) ?: 1L
                                            topRows.forEachIndexed { idx, row ->
                                                DataRow(row)
                                                if (row.count != null && row.count > 0) {
                                                    TrackBar(
                                                        row.count.toFloat() / genreMax,
                                                        emphasized = idx == 0,
                                                    )
                                                }
                                            }
                                            CinematicTextButton(
                                                text = "Explore content breakdown",
                                                onClick =
                                                {
                                                    group = StatisticsGroup.CONTENT
                                                    section =
                                                        ViewingSection.CONTENT
                                                },
                                                contentColor = CinematicTokens.AccentGoldText,
                                            )
                                        }
                                    }
                                }
                                item("detailHeading") {
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "ALL 7 ANALYTICAL GROUPS",
                                            style = CinematicTokens.OverlineStyle,
                                            color = CinematicTokens.AccentGold,
                                        )
                                        PanelTitle("Explore your statistics")
                                    }
                                }
                                items(StatisticsGroup.entries, key = { it.name }) { destination ->
                                    LinkRow(destination.title, destination.description) {
                                        group = destination
                                        if (destination.sections.size == 1) {
                                            section =
                                                destination.sections.single()
                                        }
                                    }
                                }
                            } else if (current == null) {
                                item("loading") { LoadingScreen() }
                            } else {
                                if (current.metrics.isNotEmpty()) item("metrics") { MetricPanel(current) }
                                current.activity?.let { activity ->
                                    item("activity") { ActivityPanel(activity) }
                                }
                                if (current.groups.isNotEmpty()) {
                                    items(current.groups, key = { it.title }) { group -> GroupPanel(group) }
                                }
                                if (section == ViewingSection.CONTENT) {
                                    item("contentWeights") {
                                        Row(
                                            Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            ContentWeight.entries.forEach { weight ->
                                                CinematicFilterChip(
                                                    selected = contentWeight == weight,
                                                    onClick = { contentWeight = weight },
                                                    label = weight.label,
                                                )
                                            }
                                        }
                                    }
                                    val weightedGroups = current.contentBreakdowns[contentWeight].orEmpty()
                                    if (weightedGroups
                                            .isEmpty()
                                    ) {
                                        item("noContent") {
                                            Quiet("No eligible observations for this measure.")
                                        }
                                    }
                                    items(
                                        weightedGroups,
                                        key = { "${contentWeight.name}:${it.title}" },
                                    ) { GroupPanel(it) }
                                }
                                if (section == ViewingSection.ANIME) {
                                    item("search") {
                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            CinematicSearchField(
                                                query = search,
                                                onQueryChange = { search = it },
                                                label = "Search watched anime",
                                                placeholder = "Title",
                                                clearLabel = "Clear anime search",
                                            )
                                            var showSort by remember { mutableStateOf(false) }
                                            var showFacets by remember { mutableStateOf(false) }
                                            Row(
                                                Modifier.horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box {
                                                    CinematicFilterChip(
                                                        selected = true,
                                                        onClick = { showSort = true },
                                                        label = "Sort · ${sort.label}",
                                                    )
                                                    DropdownMenu(
                                                        expanded = showSort,
                                                        onDismissRequest = { showSort = false },
                                                    ) {
                                                        AnimeSort.entries.forEach { ordering ->
                                                            DropdownMenuItem(
                                                                text = { Text(ordering.label) },
                                                                onClick =
                                                                {
                                                                    sort = ordering
                                                                    showSort = false
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                                Box {
                                                    CinematicFilterChip(
                                                        selected = facet != null,
                                                        onClick = { showFacets = true },
                                                        label = facet ?: "Content filter",
                                                    )
                                                    DropdownMenu(
                                                        expanded = showFacets,
                                                        onDismissRequest = { showFacets = false },
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = { Text("All titles") },
                                                            onClick = {
                                                                facet = null
                                                                showFacets = false
                                                            },
                                                        )
                                                        current.animeFacets.values.flatten().distinct()
                                                            .sorted()
                                                            .forEach { value ->
                                                                DropdownMenuItem(
                                                                    text = { Text(value) },
                                                                    onClick =
                                                                    {
                                                                        facet = value
                                                                        showFacets = false
                                                                    },
                                                                )
                                                            }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    val titles = current.anime.filter {
                                        (
                                            search.isBlank() ||
                                                (it.title ?: "Unknown title").contains(
                                                    search.trim(),
                                                    ignoreCase = true,
                                                )
                                            ) &&
                                            (
                                                facet == null ||
                                                    facet in current.animeFacets[it.anime_key].orEmpty()
                                                )
                                    }.sortedByDescending {
                                        when (sort) {
                                            AnimeSort.ACTIVE -> it.active_ms ?: -1
                                            AnimeSort.SESSIONS -> it.sessions
                                            AnimeSort.EPISODES -> it.episodes
                                            AnimeSort.RECENT -> it.last_start ?: 0
                                        }
                                    }
                                    if (titles
                                            .isEmpty()
                                    ) {
                                        item("empty") {
                                            Quiet("No watched titles match these filters.")
                                        }
                                    }
                                    items(titles, key = { requireNotNull(it.anime_key) }) { row ->
                                        LinkRow(
                                            row.title ?: "Unknown title",
                                            "${row.sessions} sessions · ${row.episodes} episodes · " +
                                                "${row.active_ms?.let(::duration) ?: "Duration unavailable"}",
                                        ) {
                                            selectedAnime = row
                                        }
                                    }
                                }
                                if (section == ViewingSection.TASTE) {
                                    item("settings") {
                                        LinkRow(
                                            "Personalization settings",
                                            "Inspect evidence or correct preferences",
                                        ) {
                                            navigator
                                                .push(PersonalizationSettingsScreen)
                                        }
                                    }
                                }
                                if (current.groups.isEmpty() &&
                                    current.metrics.isEmpty() &&
                                    section == ViewingSection.TASTE
                                ) {
                                    item("empty") { Quiet("There is no stored taste profile yet.") }
                                }
                            }
                        }
                    }
                    item("safeBottom") {
                        Box(
                            Modifier
                                .height(WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()),
                        )
                    }
                }
            }
        }
    }
}

internal enum class StatisticsGroup(
    val title: String,
    val description: String,
    val sections: List<ViewingSection>,
) {
    HABITS(
        "Viewing habits",
        "Activity, sessions and recorded actions",
        listOf(ViewingSection.ACTIVITY, ViewingSection.BEHAVIOUR),
    ),
    ANIME(
        "Anime and episodes",
        "Titles, interactions and episode timelines",
        listOf(ViewingSection.ANIME),
    ),
    CONTENT(
        "Content breakdown",
        "Genres and other watched characteristics",
        listOf(ViewingSection.CONTENT),
    ),
    TASTE("Your taste", "Interests, evidence and changes", listOf(ViewingSection.TASTE)),
    PLAYBACK(
        "Playback experience",
        "Stream choices and reliability",
        listOf(ViewingSection.PREFERENCES, ViewingSection.RELIABILITY),
    ),
    RECOMMENDATIONS(
        "Recommendations",
        "Selections, feedback and viewing outcomes",
        listOf(ViewingSection.RECOMMENDATIONS),
    ),
    ADVANCED(
        "Advanced diagnostics",
        "Recording, data health and model readiness",
        listOf(ViewingSection.HEALTH),
    ),
}

private enum class AnimeSort(val label: String) {
    ACTIVE("Active time"),
    SESSIONS("Sessions"),
    EPISODES("Episodes"),
    RECENT("Most recent"),
}

@Composable
private fun CustomDatesDialog(
    start: String,
    end: String,
    zone: ZoneId,
    onDismiss: () -> Unit,
    onApply: (String, String) -> Unit,
) {
    var from by rememberSaveable { mutableStateOf(start) }
    var to by rememberSaveable { mutableStateOf(end) }
    val valid = remember(from, to, zone) {
        runCatching {
            val first = LocalDate.parse(from.trim())
            val last = LocalDate.parse(to.trim())
            require(first.year in 1900..9999 && last.year in 1900..9999)
            ViewingDateRange.fromLocalDates(first, last, zone)
        }.isSuccess
    }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KineticDialogSurface(
            shape = CinematicTokens.ShapeDialog,
            modifier = Modifier.fillMaxWidth(0.92f).padding(vertical = 16.dp),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Custom dates",
                    style = CinematicTokens.HeadlineMediumStyle,
                    color = CinematicTokens.TextPrimary,
                )
                OutlinedTextField(
                    from,
                    { from = it },
                    label = { Text("Start · YYYY-MM-DD") },
                    singleLine = true,
                    colors = cinematicOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    to,
                    { to = it },
                    label = { Text("End · YYYY-MM-DD") },
                    singleLine = true,
                    colors = cinematicOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!valid) {
                    Text(
                        "Enter valid dates with the start on or before the end.",
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.Error,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(
                        8.dp,
                        Alignment.End,
                    ),
                ) {
                    CinematicTextButton(
                        text = "Cancel",
                        onClick = onDismiss,
                        contentColor = CinematicTokens.TextSecondary,
                    )
                    eu.kanade.presentation.theme.CinematicPrimaryButton(
                        text = "Apply",
                        onClick = { onApply(from.trim(), to.trim()) },
                        enabled = valid,
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberChartRevealProgress(key: Any): Float {
    val motion = cinematicMotionEnabled()
    val reveal = remember(key) { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(key, motion) {
        if (!motion) {
            reveal.snapTo(1f)
        } else if (reveal.value < 1f) {
            reveal.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = CinematicTokens.DurationChartAppearanceMs,
                    easing = CinematicTokens.EasingStandard,
                ),
            )
        }
    }
    return reveal.value
}

@Composable
private fun OverviewPanel(panel: ViewingPanel) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val motion = cinematicMotionEnabled()
    val summary = setOf(
        ViewingMetric.ACTIVE,
        ViewingMetric.ANIME,
        ViewingMetric.EPISODES,
        ViewingMetric.REWATCH,
    )
    val sessions = panel.metrics[ViewingMetric.SESSIONS]?.toLong()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "RECORDED ACTIVE VIEWING",
                style = CinematicTokens.OverlineStyle,
                color = CinematicTokens.AccentGold,
            )
            Text(
                text = panel.metrics[ViewingMetric.ACTIVE]?.toLong()?.let(::duration) ?: "Unavailable",
                style = CinematicTokens.DisplayHeroStyle.copy(fontFeatureSettings = "tnum"),
                color = CinematicTokens.TextPrimary,
            )
            Quiet(
                buildString {
                    append("Excludes pauses and buffering")
                    if (sessions != null) {
                        append(" · ")
                        append(sessions)
                        append(if (sessions == 1L) " session" else " sessions")
                    }
                },
            )
            HorizontalDivider(
                color = CinematicTokens.Divider,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            listOf(ViewingMetric.ANIME, ViewingMetric.EPISODES, ViewingMetric.REWATCH).forEach { metric ->
                var details by rememberSaveable(metric.name) { mutableStateOf(false) }
                DataRow(
                    ViewingRow(metric.label, panel.metrics[metric]?.toString() ?: "Unavailable"),
                    expanded = details,
                    onClick = { details = !details },
                )
                AnimatedVisibility(
                    visible = details,
                    enter =
                    if (motion) {
                        fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                            expandVertically(
                                tween(
                                    CinematicTokens
                                        .DurationExpandCollapseMs,
                                ),
                            )
                    } else {
                        EnterTransition.None
                    },
                    exit =
                    if (motion) {
                        fadeOut(tween(CinematicTokens.DurationFastMs)) +
                            shrinkVertically(
                                tween(
                                    CinematicTokens
                                        .DurationExpandCollapseMs,
                                ),
                            )
                    } else {
                        ExitTransition.None
                    },
                ) {
                    Quiet("${metric.calculation}. ${metric.coverage}. ${metric.missingTreatment}.")
                }
            }
        }
    }
    CinematicTextButton(
        text = if (expanded) "Fewer metrics" else "All overview metrics",
        onClick = { expanded = !expanded },
        contentColor = CinematicTokens.AccentGoldText,
    )
    AnimatedVisibility(
        visible = expanded,
        enter =
        if (motion) {
            fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                expandVertically(tween(CinematicTokens.DurationExpandCollapseMs))
        } else {
            EnterTransition
                .None
        },
        exit =
        if (motion) {
            fadeOut(tween(CinematicTokens.DurationFastMs)) +
                shrinkVertically(tween(CinematicTokens.DurationExpandCollapseMs))
        } else {
            ExitTransition
                .None
        },
    ) {
        MetricPanel(
            panel.copy(
                metrics = panel.metrics.filterKeys {
                    it !in summary ||
                        it == ViewingMetric.ACTIVE
                },
            ),
        )
    }
}

internal fun activityPreviewDates(recordedDates: Set<LocalDate>): List<LocalDate> {
    val last = recordedDates.maxOrNull() ?: return emptyList()
    val first = maxOf(recordedDates.minOrNull() ?: last, last.minusDays(27))
    return (
        0..java.time.temporal.ChronoUnit.DAYS.between(
            first,
            last,
        ).toInt()
        ).map { first.plusDays(it.toLong()) }
}

@Composable
private fun CalendarIntensityLegend(lowLabel: String = "0", highLabel: String = "Peak") {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Quiet(lowLabel)
        Box(
            Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                .background(CinematicTokens.Surface)
                .border(1.dp, CinematicTokens.Divider, RoundedCornerShape(3.dp)),
        )
        Box(
            Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                .background(
                    CinematicTokens.AccentGold.copy(
                        alpha =
                        0.30f,
                    ),
                ),
        )
        Box(
            Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                .background(
                    CinematicTokens.AccentGold.copy(
                        alpha =
                        0.60f,
                    ),
                ),
        )
        Box(
            Modifier.size(12.dp).clip(RoundedCornerShape(3.dp))
                .background(
                    CinematicTokens.AccentGold.copy(
                        alpha =
                        0.90f,
                    ),
                ),
        )
        Quiet(highLabel)
    }
}

@Composable
private fun OverviewActivity(activity: ViewingActivity, onOpen: () -> Unit) {
    val dates = activityPreviewDates(activity.days.keys)
    val points = dates.map { it to (activity.days[it] ?: 0L) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PanelTitle("Viewing activity")
        if (points.isEmpty()) {
            Quiet("No viewing sessions recorded in this range.")
        } else {
            val max = activityChartMaximum(points.map { it.second })
            val reveal = rememberChartRevealProgress(points.first().first to points.last().first)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Quiet("Daily session starts")
                Quiet("Peak $max starts")
            }
            Canvas(
                Modifier.fillMaxWidth().height(80.dp).semantics {
                    contentDescription =
                        "Session starts from ${points.first().first} to ${points.last().first}. Peak " +
                        "$max starts. " +
                        "Open viewing patterns for daily totals."
                },
            ) {
                val baselineY = size.height - 1.dp.toPx()
                drawLine(
                    CinematicTokens.Divider,
                    Offset(0f, baselineY),
                    Offset(size.width, baselineY),
                    strokeWidth = 1.dp.toPx(),
                )
                val step = size.width / points.size
                val barWidth = (step * 0.68f).coerceAtLeast(2.dp.toPx())
                val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                points.forEachIndexed { index, point ->
                    val rawHeight = (baselineY * point.second.toFloat() / max) * reveal
                    if (point.second > 0L) {
                        val h = rawHeight.coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color =
                            if (point.second == max) {
                                CinematicTokens
                                    .AccentGoldText
                            } else {
                                CinematicTokens.AccentGold
                            },
                            topLeft = Offset(index * step, baselineY - h),
                            size = Size(barWidth, h),
                            cornerRadius = corner,
                        )
                    } else {
                        drawRect(
                            color = CinematicTokens.Divider,
                            topLeft = Offset(index * step, baselineY - 2.dp.toPx()),
                            size = Size(barWidth, 2.dp.toPx()),
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Quiet(points.first().first.toString())
                Quiet(points.last().first.toString())
            }
            HorizontalDivider(color = CinematicTokens.Divider)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Quiet("Recorded days · ${dates.first()} to ${dates.last()}")
                CalendarIntensityLegend()
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.forEach { day ->
                    Text(
                        text = day.name.take(3).humanize(),
                        modifier = Modifier.weight(1f),
                        color = CinematicTokens.TextSecondary,
                        style = CinematicTokens.MetadataStyle,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            val cells = List(dates.first().dayOfWeek.ordinal) { null } + dates
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { day ->
                        if (day == null) {
                            Box(Modifier.weight(1f).height(28.dp))
                        } else {
                            val starts = activity.days[day] ?: 0L
                            val shape = RoundedCornerShape(6.dp)
                            val fill = if (starts == 0L) {
                                CinematicTokens.Surface
                            } else {
                                CinematicTokens.AccentGold.copy(
                                    alpha =
                                    0.22f + 0.68f * starts.toFloat() / max,
                                )
                            }
                            val borderColor =
                                if (starts == 0L) {
                                    CinematicTokens.Divider
                                } else {
                                    CinematicTokens.AccentGold
                                        .copy(
                                            alpha =
                                            0.35f,
                                        )
                                }
                            Box(
                                Modifier.weight(1f).height(28.dp)
                                    .clip(shape)
                                    .background(fill)
                                    .border(1.dp, borderColor, shape)
                                    .semantics { contentDescription = "$day, $starts session starts" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = day.dayOfMonth.toString(),
                                    style = CinematicTokens.MetadataStyle.copy(
                                        fontFeatureSettings =
                                        "tnum",
                                    ),
                                    color =
                                    if (starts > max * 0.6f) {
                                        CinematicTokens.Ink
                                    } else {
                                        CinematicTokens
                                            .TextSecondary
                                    },
                                )
                            }
                        }
                    }
                    repeat(7 - week.size) { Box(Modifier.weight(1f).height(28.dp)) }
                }
            }
        }
        CinematicTextButton(
            text = "View calendar and patterns",
            onClick = onOpen,
            contentColor = CinematicTokens.AccentGoldText,
        )
    }
}

@Composable
private fun MetricPanel(panel: ViewingPanel) {
    val motion = cinematicMotionEnabled()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            panel.metrics.entries.forEachIndexed { idx, (metric, value) ->
                var details by rememberSaveable(metric.name) { mutableStateOf(false) }
                if (idx > 0) HorizontalDivider(color = CinematicTokens.Divider)
                DataRow(
                    ViewingRow(
                        metric.label,
                        when (metric.unit) {
                            ViewingUnit.COUNT -> value?.toString()
                            ViewingUnit.MILLISECONDS -> value?.toLong()?.let(::duration)
                            ViewingUnit.PERCENT -> value?.toDouble()?.let(::percent)
                        } ?: "Unavailable",
                    ),
                    expanded = details,
                    onClick = { details = !details },
                )
                AnimatedVisibility(
                    visible = details,
                    enter =
                    if (motion) {
                        fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                            expandVertically(
                                tween(
                                    CinematicTokens
                                        .DurationExpandCollapseMs,
                                ),
                            )
                    } else {
                        EnterTransition.None
                    },
                    exit =
                    if (motion) {
                        fadeOut(tween(CinematicTokens.DurationFastMs)) +
                            shrinkVertically(
                                tween(
                                    CinematicTokens
                                        .DurationExpandCollapseMs,
                                ),
                            )
                    } else {
                        ExitTransition.None
                    },
                ) {
                    Quiet("${metric.calculation}. ${metric.coverage}. ${metric.missingTreatment}.")
                }
            }
        }
    }
}

@Composable
private fun GroupPanel(group: ViewingGroup) {
    var limit by rememberSaveable(group.title) { mutableStateOf(8) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelTitle(group.title)
        group.note?.let { Quiet(it) }
        if (group.rows.isEmpty()) Quiet("No recorded observations.")
        val rows = group.rows.take(limit)
        val max = group.rows.maxOfOrNull { it.count ?: 0 }?.coerceAtLeast(1) ?: 1
        rows.forEachIndexed { idx, row ->
            DataRow(row)
            if (row.count != null && row.count > 0) {
                TrackBar(row.count.toFloat() / max, emphasized = idx == 0)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (group.rows.size > limit) {
                CinematicTextButton(
                    text = "Show more · ${group.rows.size - limit} remaining",
                    onClick = { limit += 24 },
                    contentColor = CinematicTokens.AccentGoldText,
                )
            }
            if (limit > 8) {
                CinematicTextButton(
                    text = "Show fewer",
                    onClick = { limit = 8 },
                    contentColor = CinematicTokens.TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun ActivityPanel(activity: ViewingActivity) {
    if (activity.days.isEmpty() && activity.timedActiveDays.isEmpty()) {
        Quiet("No sessions with active viewing in this range.")
        return
    }
    var timed by rememberSaveable { mutableStateOf(false) }
    val useTimed = (timed && activity.timedActiveDays.isNotEmpty()) || activity.days.isEmpty()
    val days = if (useTimed) activity.timedActiveDays else activity.days
    fun amount(value: Long) = if (useTimed) duration(value) else "$value starts"
    var bucket by rememberSaveable { mutableStateOf("Week") }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedBarKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCalendarDate by rememberSaveable { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CinematicFilterChip(
                selected = !useTimed,
                onClick = {
                    timed = false
                    selected = null
                    selectedBarKey = null
                    selectedCalendarDate =
                        null
                },
                enabled = activity.days.isNotEmpty(),
                label = "Session starts",
            )
            CinematicFilterChip(
                selected = useTimed,
                onClick = {
                    timed = true
                    selected = null
                    selectedBarKey = null
                    selectedCalendarDate =
                        null
                },
                enabled = activity.timedActiveDays.isNotEmpty(),
                label = "Timed viewing",
            )
        }
        Quiet(
            if (useTimed) {
                "Active time from supported checkpoints, split at local midnight. Earlier " +
                    "sessions may " +
                    "lack timed coverage."
            } else {
                "Grouped by local clock. The hour marks when each session began."
            },
        )
        if (activity.timedActiveDays
                .isEmpty()
        ) {
            Quiet("No timestamped active viewing intervals recorded yet.")
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("Day", "Week", "Month", "Year").forEach { option ->
                CinematicFilterChip(
                    selected = bucket == option,
                    onClick = {
                        bucket = option
                        selected = null
                        selectedBarKey = null
                    },
                    label = option,
                )
            }
        }
        val points = remember(days, bucket) {
            days.entries.groupingBy {
                when (bucket) {
                    "Day" -> it.key.toString()
                    "Week" -> it.key.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
                    "Month" -> java.time.YearMonth.from(it.key).toString()
                    else -> it.key.year.toString()
                }
            }.fold(0L) { acc, point -> acc + point.value }.entries.toList()
        }
        val visible = points.takeLast(120)
        val max = activityChartMaximum(visible.map { it.value })
        val reveal = rememberChartRevealProgress(Triple(useTimed, bucket, visible.size))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Quiet(if (useTimed) "Active duration by $bucket" else "Session starts by $bucket")
            Quiet("Peak ${amount(max)}")
        }
        Canvas(
            Modifier.fillMaxWidth().height(112.dp)
                .semantics {
                    contentDescription =
                        "$bucket chart. ${visible.size} periods with observations. Peak ${amount(max)}. " +
                        "Period values " +
                        "listed below."
                }
                .pointerInput(visible) {
                    detectTapGestures { pos ->
                        val point =
                            visible[(pos.x / size.width * visible.size).toInt().coerceIn(visible.indices)]
                        selectedBarKey = point.key
                        selected = "${point.key} · ${amount(point.value)}"
                    }
                },
        ) {
            val baselineY = size.height - 1.dp.toPx()
            drawLine(
                CinematicTokens.Divider,
                Offset(0f, baselineY),
                Offset(size.width, baselineY),
                strokeWidth = 1.dp.toPx(),
            )
            val step = size.width / visible.size
            val barWidth = (step * 0.78f).coerceAtLeast(2.dp.toPx())
            val corner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            visible.forEachIndexed { index, point ->
                val isBarSelected = selectedBarKey == point.key
                val barColor = when {
                    isBarSelected -> CinematicTokens.AccentGoldText
                    selectedBarKey != null -> CinematicTokens.Info.copy(alpha = 0.55f)
                    else -> CinematicTokens.AccentGold
                }
                if (point.value > 0L) {
                    val h =
                        ((point.value.toFloat() / max) * baselineY * reveal).coerceAtLeast(3.dp.toPx())
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(index * step, baselineY - h),
                        size = Size(barWidth, h),
                        cornerRadius = corner,
                    )
                } else {
                    drawRect(
                        CinematicTokens.Divider,
                        Offset(index * step, baselineY - 2.dp.toPx()),
                        Size(barWidth, 2.dp.toPx()),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Quiet(visible.first().key)
            Quiet(visible.last().key)
        }
        Quiet(selected ?: "Tap a bar to inspect its bucket total.")
        GroupPanel(
            ViewingGroup(
                "$bucket totals",
                points.asReversed().map { ViewingRow(it.key, amount(it.value)) },
            ),
        )
        PanelTitle("Calendar activity")
        val firstMonth = java.time.YearMonth.from(days.firstKey())
        val lastMonth = java.time.YearMonth.from(days.lastKey())
        var monthOffset by rememberSaveable(useTimed) { mutableStateOf(0L) }
        val month = lastMonth.plusMonths(monthOffset).coerceIn(firstMonth, lastMonth)
        val monthStart = month.atDay(1)
        val dates = (1..month.lengthOfMonth()).map(month::atDay)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CinematicOutlinedButton(
                    text = "Previous",
                    enabled = month > firstMonth,
                    onClick = {
                        monthOffset--
                        selected = null
                        selectedCalendarDate = null
                    },
                )
                CinematicOutlinedButton(
                    text = "Next",
                    enabled = month < lastMonth,
                    onClick = {
                        monthOffset++
                        selected = null
                        selectedCalendarDate = null
                    },
                )
            }
            Text(
                month.toString(),
                style = CinematicTokens.AnimeTitleSmallStyle,
                color = CinematicTokens.TextPrimary,
            )
        }
        CalendarIntensityLegend(
            lowLabel = if (useTimed) "0m" else "0",
            highLabel = amount(dates.maxOf { days[it] ?: 0L }),
        )
        val calendarMax = activityChartMaximum(dates.map { days[it] ?: 0L })
        Column(
            Modifier.horizontalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DayOfWeek.entries.forEach { day ->
                    Text(
                        day.name.take(3).humanize(),
                        Modifier.width(48.dp),
                        color = CinematicTokens.TextSecondary,
                        style = CinematicTokens.LabelMediumStyle,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            (List(monthStart.dayOfWeek.ordinal) { null } + dates).chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { date ->
                        val count = date?.let(days::get) ?: 0L
                        if (date == null) {
                            Box(Modifier.width(48.dp).height(48.dp))
                        } else {
                            val dateKey = date.toString()
                            val isDateSelected = selectedCalendarDate == dateKey
                            val shape = RoundedCornerShape(8.dp)
                            val fill = if (count == 0L) {
                                CinematicTokens.Surface
                            } else {
                                CinematicTokens.AccentGold.copy(
                                    alpha =
                                    0.20f + 0.70f * count.toFloat() / calendarMax,
                                )
                            }
                            val borderColor = when {
                                isDateSelected -> CinematicTokens.TextPrimary
                                count > 0L -> CinematicTokens.AccentGold.copy(alpha = 0.45f)
                                else -> CinematicTokens.Divider
                            }
                            Box(
                                Modifier.width(48.dp).height(48.dp)
                                    .clip(shape)
                                    .background(fill)
                                    .border(if (isDateSelected) 2.dp else 1.dp, borderColor, shape)
                                    .semantics {
                                        contentDescription = "$date, ${amount(count)}"
                                        this.selected = isDateSelected
                                    }
                                    .clickable {
                                        selectedCalendarDate = dateKey
                                        selected = "$date · ${amount(count)}"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = date.dayOfMonth.toString(),
                                    style = CinematicTokens.BodyMediumStyle.copy(
                                        fontFeatureSettings =
                                        "tnum",
                                    ),
                                    color =
                                    if (count > calendarMax * 0.6f) {
                                        CinematicTokens
                                            .Ink
                                    } else {
                                        CinematicTokens
                                            .TextPrimary
                                    },
                                )
                            }
                        }
                    }
                    repeat(7 - week.size) { Box(Modifier.width(48.dp).height(48.dp)) }
                }
            }
        }
        Quiet(selected ?: "Select a date to inspect its total.")
        if (!useTimed) HourDayHeatmap(activity)
        GroupPanel(
            ViewingGroup(
                "Hour of day",
                activity.hours.mapIndexed { index, value ->
                    ViewingRow("${index.toString().padStart(2, '0')}:00", "$value starts", value)
                },
            ),
        )
        GroupPanel(
            ViewingGroup(
                "Day of week",
                activity.weekdays.mapIndexed { index, value ->
                    ViewingRow(DayOfWeek.entries[index].name.humanize(), "$value starts", value)
                },
            ),
        )
    }
}

internal fun activityChartMaximum(values: Collection<Long>): Long = (
    values.maxOrNull()
        ?: 0L
    ).coerceAtLeast(1L)

@Composable
private fun HourDayHeatmap(activity: ViewingActivity) {
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    val max = activity.hourByDay.maxOf { it.max() }.coerceAtLeast(1)
    PanelTitle("Hour by day")
    Quiet("Scroll across hours 00–23. Select a cell to inspect session starts.")
    Column(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(42.dp))
            (0..23).forEach { hour ->
                Text(
                    text = hour.toString().padStart(2, '0'),
                    modifier = Modifier.width(48.dp),
                    color = CinematicTokens.TextSecondary,
                    style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.Center,
                )
            }
        }
        DayOfWeek.entries.forEach { day ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    day.name.take(3).humanize(),
                    Modifier.width(42.dp),
                    color = CinematicTokens.TextSecondary,
                    style = CinematicTokens.MetadataStyle,
                )
                activity.hourByDay[day.ordinal].forEachIndexed { hour, starts ->
                    val label =
                        "${day.name.humanize()}, ${hour.toString().padStart(2, '0')}:00 · $starts starts"
                    val isSelected = selection == label
                    val shape = RoundedCornerShape(6.dp)
                    val fill = if (starts == 0L) {
                        CinematicTokens.Surface
                    } else {
                        CinematicTokens.AccentGold.copy(alpha = 0.20f + 0.70f * starts.toFloat() / max)
                    }
                    val borderColor = when {
                        isSelected -> CinematicTokens.TextPrimary
                        starts > 0L -> CinematicTokens.AccentGold.copy(alpha = 0.4f)
                        else -> CinematicTokens.Divider
                    }
                    Box(
                        Modifier.width(48.dp).height(48.dp)
                            .clip(shape)
                            .background(fill)
                            .border(if (isSelected) 2.dp else 1.dp, borderColor, shape)
                            .semantics {
                                contentDescription = label
                                this.selected = isSelected
                            }
                            .clickable { selection = label },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = starts.toString(),
                            color =
                            if (starts > max * 0.6f) {
                                CinematicTokens.Ink
                            } else {
                                CinematicTokens
                                    .TextPrimary
                            },
                            style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
    }
    selection?.let { Quiet(it) }
}

@Composable
private fun EditionCoverage(report: EditionReport) {
    val end = report.duration ?: report.coverage.lastOrNull()?.endMs
    var selected by rememberSaveable(report.duration) { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelTitle("Episode coverage")
        val covered = report.coverage.filter { it.visits > 0 }.sumOf { it.endMs - it.startMs }
        val repeated =
            report.coverage.filter { it.visits > 1 }.sumOf { (it.endMs - it.startMs) * (it.visits - 1) }
        Quiet("${duration(covered)} covered · ${duration(repeated)} repeated in stored intervals")
        report
            .duration?.takeIf { it > 0 }?.let {
                Quiet("${percent((covered.toDouble() / it).coerceAtMost(1.0))} recorded media coverage")
            }
        if (end == null ||
            end <= 0 ||
            report.coverage.isEmpty()
        ) {
            Quiet("No interval observations for this edition.")
        } else {
            Canvas(
                Modifier.fillMaxWidth().height(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .semantics {
                        contentDescription =
                            "Edition coverage timeline from 0:00 to ${duration(end)}. Gold watched, sage " +
                            "replayed, muted " +
                            "skipped by seek, dark unobserved."
                    }
                    .pointerInput(report.coverage, end) {
                        detectTapGestures { point ->
                            val position = (point.x / size.width * end).toLong().coerceIn(0, end - 1)
                            report.coverage.firstOrNull {
                                position >= it.startMs &&
                                    position < it.endMs
                            }?.let {
                                selected =
                                    "${duration(it.startMs)} to ${duration(it.endMs)} · " +
                                    "${it.kind.name.humanize()} · " +
                                    "${it.visits} recorded visits"
                            }
                        }
                    },
            ) {
                report.coverage.forEach { span ->
                    val color = when (span.kind) {
                        CoverageKind.WATCHED -> CinematicTokens.AccentGold
                        CoverageKind.REPLAYED -> CinematicTokens.Success
                        CoverageKind.SEEKED -> CinematicTokens.TextSecondary
                        CoverageKind.UNOBSERVED -> CinematicTokens.Divider
                    }
                    drawRect(
                        color,
                        Offset(span.startMs.toFloat() / end * size.width, 0f),
                        Size((span.endMs - span.startMs).toFloat() / end * size.width, size.height),
                    )
                }
                report.pauses.forEach { pause ->
                    val x = pause.positionMs.coerceIn(0, end).toFloat() / end * size.width
                    drawLine(
                        CinematicTokens.Canvas,
                        Offset(x, 0f),
                        Offset(x, size.height / 3),
                        strokeWidth = 3.dp.toPx(),
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Quiet("0:00")
                Quiet(duration(end))
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendSwatch(CinematicTokens.AccentGold, "Watched")
                LegendSwatch(CinematicTokens.Success, "Replayed")
                LegendSwatch(CinematicTokens.TextSecondary, "Seeked")
                LegendSwatch(CinematicTokens.Divider, "Unobserved")
            }
            selected?.let { Quiet(it) }
            Quiet(
                "${report.pauses.size} recorded pause markers · " +
                    "${report.duration?.let { "Duration ${duration(it)}" } ?: "Full duration unavailable"}",
            )
            GroupPanel(
                ViewingGroup(
                    "Media intervals",
                    report.coverage.map {
                        ViewingRow(
                            "${duration(it.startMs)} to ${duration(it.endMs)}",
                            "${it.kind.name.humanize()} · ${it.visits} visits",
                        )
                    },
                ),
            )
        }
        if (report.pauses.isNotEmpty()) {
            GroupPanel(
                ViewingGroup(
                    "Recorded pauses",
                    report.pauses.map {
                        ViewingRow(
                            "At ${duration(it.positionMs)}",
                            "${duration(it.durationMs)} · ${it.reason.humanize()}",
                        )
                    },
                ),
            )
        }
        if (report.limited) Quiet("Showing the 500 most recent session records for this edition.")
        Quiet("Includes observed intervals from ended sessions wholly within the selected dates.")
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(label, style = CinematicTokens.MetadataStyle, color = CinematicTokens.TextSecondary)
    }
}

@Composable
private fun TrackBar(fraction: Float, emphasized: Boolean = true) {
    Canvas(Modifier.fillMaxWidth().height(4.dp)) {
        val corner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
        drawRoundRect(CinematicTokens.Divider, cornerRadius = corner)
        drawRoundRect(
            color = if (emphasized) CinematicTokens.AccentGold else CinematicTokens.Info,
            size = Size(size.width * fraction.coerceIn(0f, 1f), size.height),
            cornerRadius = corner,
        )
    }
}

@Composable
internal fun DataRow(row: ViewingRow, expanded: Boolean? = null, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().then(
            if (onClick == null) {
                Modifier
            } else {
                Modifier
                    .heightIn(min = 48.dp)
                    .semantics { stateDescription = if (expanded == true) "Expanded" else "Collapsed" }
                    .clickable(onClick = onClick)
            },
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            row.label,
            Modifier.weight(1f),
            color = CinematicTokens.TextSecondary,
            style = CinematicTokens.BodyMediumStyle,
        )
        Text(
            text = row.value,
            modifier = Modifier.weight(1f),
            color = CinematicTokens.TextPrimary,
            style = CinematicTokens.BodyMediumStyle.copy(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                color = CinematicTokens.TextPrimary,
                style = CinematicTokens.AnimeTitleMediumStyle,
            )
            Quiet(subtitle)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = CinematicTokens.TextSecondary)
    }
    HorizontalDivider(color = CinematicTokens.Divider)
}

@Composable
private fun PanelTitle(value: String) = Text(
    value,
    color = CinematicTokens.TextPrimary,
    style = CinematicTokens.SectionHeadingStyle,
)

@Composable
private fun Quiet(value: String) = Text(
    value,
    color = CinematicTokens.TextSecondary,
    style = CinematicTokens.BodySmallStyle,
)

@Composable
private fun Accent(value: String) = Text(value, color = CinematicTokens.AccentGoldText)

@androidx.compose.ui.tooling.preview.Preview(name = "Statistics overview", widthDp = 360, heightDp = 640)
@androidx.compose.ui.tooling.preview.Preview(
    name = "Statistics overview large text",
    widthDp = 360,
    heightDp = 640,
    fontScale = 1.6f,
)
@Composable
private fun StatisticsOverviewPreview() {
    MaterialTheme {
        Column(
            Modifier.fillMaxSize().background(CinematicTokens.Canvas).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PanelTitle("Statistics · sample data")
            OverviewPanel(
                ViewingPanel(
                    metrics = mapOf(
                        ViewingMetric.ACTIVE to 7_200_000L,
                        ViewingMetric.SESSIONS to 12L,
                        ViewingMetric.ANIME to 3L,
                        ViewingMetric.EPISODES to 4L,
                        ViewingMetric.REWATCH to 1L,
                    ),
                ),
            )
            LinkRow("Viewing habits", "Activity, sessions and recorded actions") {}
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Statistics activity chart", widthDp = 360, heightDp = 640)
@Composable
private fun StatisticsActivityChartPreview() {
    val today = LocalDate.of(2026, 12, 13)
    val sampleDays = sortedMapOf(
        today.minusDays(6) to 2L,
        today.minusDays(4) to 5L,
        today.minusDays(2) to 1L,
        today to 3L,
    )
    val activity = ViewingActivity(ZoneId.of("UTC")).apply { days.putAll(sampleDays) }
    MaterialTheme {
        Column(
            Modifier.fillMaxSize().background(CinematicTokens.Canvas).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OverviewActivity(activity) {}
        }
    }
}

private data class ViewingHistoryLink(val animeKey: String) : cafe.adriel.voyager.core.screen.Screen {
    @Composable
    override fun Content() = WatchHistoryScreen.HistoryContent(initialAnimeKey = animeKey)
}
