package eu.kanade.tachiyomi.ui.stats

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dataanime.AnimeRows
import dataanime.EpisodeRows
import eu.kanade.presentation.more.PersonalizationSettingsScreen
import eu.kanade.presentation.more.WatchHistoryScreen
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.data.viewing.AnimeViewingReport
import eu.kanade.tachiyomi.data.viewing.ContentWeight
import eu.kanade.tachiyomi.data.viewing.EditionReport
import eu.kanade.tachiyomi.data.viewing.ViewingGroup
import eu.kanade.tachiyomi.data.viewing.ViewingIntelligence
import eu.kanade.tachiyomi.data.viewing.ViewingPanel
import eu.kanade.tachiyomi.data.viewing.ViewingRow
import eu.kanade.tachiyomi.data.viewing.ViewingSection
import eu.kanade.tachiyomi.data.viewing.durationText as duration
import eu.kanade.tachiyomi.data.viewing.humanize
import eu.kanade.tachiyomi.data.viewing.percent
import eu.kanade.tachiyomi.data.viewing.timestamp
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import cafe.adriel.voyager.navigator.Navigator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.viewingintelligence.CoverageKind
import tachiyomi.domain.viewingintelligence.ViewingActivity
import tachiyomi.domain.viewingintelligence.ViewingDateRange
import tachiyomi.domain.viewingintelligence.ViewingPeriod
import tachiyomi.domain.viewingintelligence.ViewingMetric
import tachiyomi.domain.viewingintelligence.ViewingUnit
import tachiyomi.presentation.core.screens.LoadingScreen
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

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
            ViewingDateRange.fromLocalDates(LocalDate.parse(customStart), LocalDate.parse(customEnd), zone)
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
    val memo = remember(revision) { LinkedHashMap<Triple<ViewingSection, ViewingDateRange?, ZoneId>, ViewingPanel>() }
    var panel by remember(section, range, zone, anime, episode, revision) { mutableStateOf<ViewingPanel?>(null) }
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
            }.let { (activity, genres) -> overviewActivity = activity; overviewGenres = genres }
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
                    val stream = context.contentResolver.openOutputStream(uri) ?: error("Cannot open export destination")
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
    val jsonExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { export(it, false) }
    val csvExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { export(it, true) }

    if (dateDialog) {
        CustomDatesDialog(customStart, customEnd, zone, onDismiss = { dateDialog = false }) { start, end ->
            customStart = start
            customEnd = end
            period = ViewingPeriod.CUSTOM
            dateDialog = false
        }
    }
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (section == ViewingSection.OVERVIEW && group == null) navigator.pop() else goBack() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = CinematicTokens.TextPrimary)
            }
            Text(
                "Statistics",
                style = MaterialTheme.typography.headlineMedium,
                color = CinematicTokens.TextPrimary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        val listKey = listOf(group?.name, section.name, anime?.anime_key, episode?.episode_key, episode?.edition_key).joinToString("|")
        listStates.SaveableStateProvider(listKey) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item("filters") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            TextButton(onClick = { showPeriods = true }) { Accent(period.label) }
                            DropdownMenu(expanded = showPeriods, onDismissRequest = { showPeriods = false }) {
                                ViewingPeriod.entries.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option.label) },
                                        onClick = {
                                            showPeriods = false
                                            if (option == ViewingPeriod.CUSTOM) dateDialog = true else period = option
                                        },
                                    )
                                }
                            }
                        }
                        Box {
                            TextButton(onClick = { showExport = true }, enabled = !exporting) { Accent("Export overview") }
                            DropdownMenu(expanded = showExport, onDismissRequest = { showExport = false }) {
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
                    if (period == ViewingPeriod.CUSTOM) Quiet("$customStart to $customEnd")
                    exportStatus?.let { Quiet(it) }
                    if (section != ViewingSection.OVERVIEW) {
                        PanelTitle(episode?.title ?: anime?.title ?: section.title)
                    } else if (group != null) {
                        PanelTitle(requireNotNull(group).title)
                    }
                }
                if (failed && (group == null || section != ViewingSection.OVERVIEW)) {
                    item("error") { TextButton(onClick = { retry++ }) { Accent("Unable to load analytics. Retry") } }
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
                        if (current == null) item("loading") { LoadingScreen() } else {
                            item("coverage") { EditionCoverage(current) }
                            items(current.sessions, key = { it.playback_session_id }) { s ->
                                var expanded by rememberSaveable { mutableStateOf(false) }
                                val contained = s.ended_at_utc?.let { range == null || it < range.endExclusiveUtcMs } == true
                                Column(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 10.dp)) {
                                    PanelTitle(timestamp(s.started_at_utc, zone))
                                    Quiet("${s.completion_state.humanize()} · ${if (contained) duration(s.active_watch_ms) else "Outside duration sample"}")
                                    if (expanded) {
                                        Quiet("Last position ${duration(s.final_position_ms)} · speed ${s.last_speed}×")
                                        if (contained) {
                                            Quiet("Media ${duration(s.media_consumed_ms)} · paused ${duration(s.paused_ms)} · buffering ${duration(s.buffering_ms)}")
                                        }
                                        Quiet("${s.seek_count} seeks · ${s.pause_count} pauses · ${s.buffer_count} buffering events")
                                        if (s.error_category != "NONE") Quiet(s.error_category.humanize())
                                    }
                                }
                                HorizontalDivider(color = CinematicTokens.Divider)
                            }
                        }
                    }
                    anime != null -> {
                        item("animeDetail") {
                            PanelTitle(anime.title ?: "Unknown title")
                            Quiet("${anime.sessions} viewing sessions · ${anime.episodes} episodes · ${anime.completed} marked complete")
                            Quiet("First ${timestamp(anime.first_start, zone)}")
                            Quiet("Latest ${timestamp(anime.last_start, zone)}")
                            Row {
                                anime.anime_id?.let { id ->
                                    TextButton(onClick = { navigator.push(AnimeScreen(id, fromSource = true)) }) { Accent("Anime details") }
                                }
                                TextButton(onClick = { navigator.push(ViewingHistoryLink(requireNotNull(anime.anime_key))) }) { Accent("Watch history") }
                            }
                        }
                        val list = animeDetail?.episodes
                        if (list == null) item("loading") { LoadingScreen() } else {
                            if (list.isEmpty()) item("empty") { Quiet("No episode editions in this range.") }
                            items(list, key = { "${it.episode_key}|${it.edition_key}" }) { row ->
                                val editionNumber = list.count { it.episode_key == row.episode_key }
                                LinkRow(row.title ?: "Episode", "${row.sessions} sessions · ${if (editionNumber > 1) "Edition ${row.edition_key.takeLast(8)}" else "Edition timeline"}") {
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
                                if (current == null) LoadingScreen()
                                else {
                                    OverviewPanel(current)
                                    if (current.metrics[ViewingMetric.SESSIONS] == 0L) {
                                        Quiet("No playback sessions recorded in this range.")
                                    }
                                }
                            }
                            overviewActivity?.let { activity ->
                                item("overviewActivity") { OverviewActivity(activity) { group = StatisticsGroup.HABITS; section = ViewingSection.ACTIVITY } }
                            }
                            overviewGenres?.let { genres ->
                                item("overviewGenres") {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PanelTitle("Most watched genres")
                                        genres.note?.let { Quiet(it) }
                                        genres.rows.take(3).forEach { DataRow(it) }
                                        TextButton(onClick = { group = StatisticsGroup.CONTENT; section = ViewingSection.CONTENT }) { Accent("Explore content breakdown") }
                                    }
                                }
                            }
                            item("detailHeading") { PanelTitle("Explore your statistics") }
                            items(StatisticsGroup.entries, key = { it.name }) { destination ->
                                LinkRow(destination.title, destination.description) {
                                    group = destination
                                    if (destination.sections.size == 1) section = destination.sections.single()
                                }
                            }
                        } else if (current == null) {
                            item("loading") { LoadingScreen() }
                        } else {
                            if (current.metrics.isNotEmpty()) item("metrics") { MetricPanel(current) }
                            current.activity?.let { activity -> item("activity") { ActivityPanel(activity) } }
                            if (current.groups.isNotEmpty()) {
                                items(current.groups, key = { it.title }) { group -> GroupPanel(group) }
                            }
                            if (section == ViewingSection.CONTENT) {
                                item("contentWeights") {
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ContentWeight.entries.forEach { weight ->
                                            FilterChip(contentWeight == weight, onClick = { contentWeight = weight }, label = { Text(weight.label) })
                                        }
                                    }
                                }
                                val weightedGroups = current.contentBreakdowns[contentWeight].orEmpty()
                                if (weightedGroups.isEmpty()) item("noContent") { Quiet("No eligible observations for this measure.") }
                                items(weightedGroups, key = { "${contentWeight.name}:${it.title}" }) { GroupPanel(it) }
                            }
                            if (section == ViewingSection.ANIME) {
                                item("search") {
                                    OutlinedTextField(
                                        value = search, onValueChange = { search = it },
                                        label = { Text("Search watched anime") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                    )
                                    var showSort by remember { mutableStateOf(false) }
                                    var showFacets by remember { mutableStateOf(false) }
                                    Row {
                                        Box {
                                            TextButton(onClick = { showSort = true }) { Accent(sort.label) }
                                            DropdownMenu(expanded = showSort, onDismissRequest = { showSort = false }) {
                                                AnimeSort.entries.forEach { ordering ->
                                                    DropdownMenuItem(text = { Text(ordering.label) }, onClick = { sort = ordering; showSort = false })
                                                }
                                            }
                                        }
                                        Box {
                                            TextButton(onClick = { showFacets = true }) { Accent(facet ?: "Content filter") }
                                            DropdownMenu(expanded = showFacets, onDismissRequest = { showFacets = false }) {
                                                DropdownMenuItem(text = { Text("All titles") }, onClick = { facet = null; showFacets = false })
                                                current.animeFacets.values.flatten().distinct().sorted().forEach { value ->
                                                    DropdownMenuItem(text = { Text(value) }, onClick = { facet = value; showFacets = false })
                                                }
                                            }
                                        }
                                    }
                                }
                                val titles = current.anime.filter {
                                    (search.isBlank() || (it.title ?: "Unknown title").contains(search.trim(), ignoreCase = true)) &&
                                        (facet == null || facet in current.animeFacets[it.anime_key].orEmpty())
                                }.sortedByDescending {
                                    when (sort) {
                                        AnimeSort.ACTIVE -> it.active_ms ?: -1
                                        AnimeSort.SESSIONS -> it.sessions
                                        AnimeSort.EPISODES -> it.episodes
                                        AnimeSort.RECENT -> it.last_start ?: 0
                                    }
                                }
                                if (titles.isEmpty()) item("empty") { Quiet("No watched titles match these filters.") }
                                items(titles, key = { requireNotNull(it.anime_key) }) { row ->
                                    LinkRow(row.title ?: "Unknown title", "${row.sessions} sessions · ${row.episodes} episodes · ${row.active_ms?.let(::duration) ?: "Duration unavailable"}") {
                                        selectedAnime = row
                                    }
                                }
                            }
                            if (section == ViewingSection.TASTE) {
                                item("settings") {
                                    LinkRow("Personalization settings", "Inspect evidence or correct preferences") { navigator.push(PersonalizationSettingsScreen) }
                                }
                            }
                            if (current.groups.isEmpty() && current.metrics.isEmpty() && section == ViewingSection.TASTE) {
                                item("empty") { Quiet("There is no stored taste profile yet.") }
                            }
                        }
                    }
                }
                item("safeBottom") { Box(Modifier.height(WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding())) }
            }
        }
    }
}

internal enum class StatisticsGroup(val title: String, val description: String, val sections: List<ViewingSection>) {
    HABITS("Viewing habits", "Activity, sessions and recorded actions", listOf(ViewingSection.ACTIVITY, ViewingSection.BEHAVIOUR)),
    ANIME("Anime and episodes", "Titles, interactions and episode timelines", listOf(ViewingSection.ANIME)),
    CONTENT("Content breakdown", "Genres and other watched characteristics", listOf(ViewingSection.CONTENT)),
    TASTE("Your taste", "Interests, evidence and changes", listOf(ViewingSection.TASTE)),
    PLAYBACK("Playback experience", "Stream choices and reliability", listOf(ViewingSection.PREFERENCES, ViewingSection.RELIABILITY)),
    RECOMMENDATIONS("Recommendations", "Selections, feedback and viewing outcomes", listOf(ViewingSection.RECOMMENDATIONS)),
    ADVANCED("Advanced diagnostics", "Recording, data health and model readiness", listOf(ViewingSection.HEALTH)),
}

private enum class AnimeSort(val label: String) {
    ACTIVE("Active time"), SESSIONS("Sessions"), EPISODES("Episodes"), RECENT("Most recent"),
}

@Composable
private fun CustomDatesDialog(start: String, end: String, zone: ZoneId, onDismiss: () -> Unit, onApply: (String, String) -> Unit) {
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom dates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(from, { from = it }, label = { Text("Start · YYYY-MM-DD") }, singleLine = true)
                OutlinedTextField(to, { to = it }, label = { Text("End · YYYY-MM-DD") }, singleLine = true)
                if (!valid) Quiet("Enter valid dates with the start on or before the end.")
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(from.trim(), to.trim()) }, enabled = valid) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun OverviewPanel(panel: ViewingPanel) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val summary = setOf(ViewingMetric.ACTIVE, ViewingMetric.ANIME, ViewingMetric.EPISODES, ViewingMetric.REWATCH)
    Column(
        Modifier.fillMaxWidth().background(CinematicTokens.Surface, RoundedCornerShape(12.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Quiet("Time spent watching")
        Text(
            panel.metrics[ViewingMetric.ACTIVE]?.toLong()?.let(::duration) ?: "Unavailable",
            style = MaterialTheme.typography.headlineMedium,
            color = CinematicTokens.TextPrimary,
        )
        Quiet("Recorded active time excludes pauses and buffering.")
        listOf(ViewingMetric.ANIME, ViewingMetric.EPISODES, ViewingMetric.REWATCH).forEach { metric ->
            var details by rememberSaveable(metric.name) { mutableStateOf(false) }
            DataRow(ViewingRow(metric.label, panel.metrics[metric]?.toString() ?: "Unavailable"), onClick = { details = !details })
            if (details) Quiet("${metric.calculation}. ${metric.coverage}. ${metric.missingTreatment}.")
        }
    }
    TextButton(onClick = { expanded = !expanded }) { Accent(if (expanded) "Fewer metrics" else "All overview metrics") }
    if (expanded) {
        MetricPanel(panel.copy(metrics = panel.metrics.filterKeys { it !in summary || it == ViewingMetric.ACTIVE }))
    }
}

internal fun activityPreviewDates(recordedDates: Set<LocalDate>): List<LocalDate> {
    val last = recordedDates.maxOrNull() ?: return emptyList()
    val first = maxOf(recordedDates.minOrNull() ?: last, last.minusDays(27))
    return (0..java.time.temporal.ChronoUnit.DAYS.between(first, last).toInt()).map { first.plusDays(it.toLong()) }
}

@Composable
private fun OverviewActivity(activity: ViewingActivity, onOpen: () -> Unit) {
    val dates = activityPreviewDates(activity.days.keys)
    val points = dates.map { it to (activity.days[it] ?: 0L) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelTitle("Viewing activity")
        if (points.isEmpty()) {
            Quiet("No viewing sessions recorded in this range.")
        } else {
            val max = points.maxOf { it.second }.coerceAtLeast(1)
            Canvas(
                Modifier.fillMaxWidth().height(64.dp).semantics {
                    contentDescription = "Session starts from ${points.first().first} to ${points.last().first}. Open viewing patterns for daily totals."
                },
            ) {
                val step = size.width / points.size
                points.forEachIndexed { index, point ->
                    val height = size.height * point.second.toFloat() / max
                    drawRect(CinematicTokens.AccentGold, Offset(index * step, size.height - height), Size(step * 0.7f, height))
                }
            }
            Quiet("Session starts · ${points.first().first} to ${points.last().first} · daily totals")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { day ->
                    Text(day, Modifier.weight(1f), color = CinematicTokens.TextSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }
            val cells = List(dates.first().dayOfWeek.ordinal) { null } + dates
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { day ->
                        if (day == null) {
                            Box(Modifier.weight(1f).height(24.dp))
                        } else {
                            val starts = activity.days[day] ?: 0L
                            Box(
                                Modifier.weight(1f).height(24.dp)
                                    .background(CinematicTokens.AccentGold.copy(alpha = 0.08f + 0.65f * starts.toFloat() / max))
                                    .semantics { contentDescription = "$day, $starts session starts" },
                            )
                        }
                    }
                    repeat(7 - week.size) { Box(Modifier.weight(1f).height(24.dp)) }
                }
            }
            Quiet("Calendar · session starts, ${dates.first()} to ${dates.last()}")
        }
        TextButton(onClick = onOpen) { Accent("View calendar and patterns") }
    }
}

@Composable
private fun MetricPanel(panel: ViewingPanel) {
    Column(
        Modifier.fillMaxWidth().background(CinematicTokens.Surface, RoundedCornerShape(12.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        panel.metrics.forEach { (metric, value) ->
            var details by rememberSaveable(metric.name) { mutableStateOf(false) }
            DataRow(
                ViewingRow(metric.label, when (metric.unit) {
                    ViewingUnit.COUNT -> value?.toString()
                    ViewingUnit.MILLISECONDS -> value?.toLong()?.let(::duration)
                    ViewingUnit.PERCENT -> value?.toDouble()?.let(::percent)
                } ?: "Unavailable"),
                onClick = { details = !details },
            )
            if (details) Quiet("${metric.calculation}. ${metric.coverage}. ${metric.missingTreatment}.")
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
        rows.forEach { row ->
            DataRow(row)
            if (row.count != null && row.count > 0) TrackBar(row.count.toFloat() / max)
        }
        if (group.rows.size > limit) TextButton(onClick = { limit += 24 }) {
            Accent("Show more · ${group.rows.size - limit} remaining")
        }
        if (limit > 8) TextButton(onClick = { limit = 8 }) { Accent("Show fewer") }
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(!useTimed, onClick = { timed = false; selected = null }, enabled = activity.days.isNotEmpty(), label = { Text("Session starts") })
            FilterChip(useTimed, onClick = { timed = true; selected = null }, enabled = activity.timedActiveDays.isNotEmpty(), label = { Text("Timed viewing") })
        }
        Quiet(if (useTimed) "Active time from supported checkpoints, split at local midnight. Earlier sessions may lack timed coverage." else
            "Grouped by local clock. The hour marks when each session began.")
        if (activity.timedActiveDays.isEmpty()) Quiet("No timestamped active viewing intervals recorded yet.")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Day", "Week", "Month", "Year").forEach { option ->
                FilterChip(bucket == option, onClick = { bucket = option; selected = null }, label = { Text(option) })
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
        val max = visible.maxOf { it.value }
        Canvas(
            Modifier.fillMaxWidth().height(100.dp)
                .semantics { contentDescription = "$bucket chart. ${visible.size} periods with observations. Period values listed below." }
                .pointerInput(visible) {
                    detectTapGestures { pos ->
                        val point = visible[(pos.x / size.width * visible.size).toInt().coerceIn(visible.indices)]
                        selected = "${point.key} · ${amount(point.value)}"
                    }
                },
        ) {
            val step = size.width / visible.size
            visible.forEachIndexed { index, point ->
                val height = (point.value.toFloat() / max) * size.height
                drawRect(CinematicTokens.AccentGold, Offset(index * step, size.height - height), Size(step * 0.8f, height))
            }
        }
        Quiet(selected ?: "${visible.first().key} to ${visible.last().key} · Tap a bar to inspect")
        GroupPanel(ViewingGroup("$bucket totals", points.asReversed().map { ViewingRow(it.key, amount(it.value)) }))
        PanelTitle("Calendar activity")
        val firstMonth = java.time.YearMonth.from(days.firstKey())
        val lastMonth = java.time.YearMonth.from(days.lastKey())
        var monthOffset by rememberSaveable(useTimed) { mutableStateOf(0L) }
        val month = lastMonth.plusMonths(monthOffset).coerceIn(firstMonth, lastMonth)
        val monthStart = month.atDay(1)
        val dates = (1..month.lengthOfMonth()).map(month::atDay)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(enabled = month > firstMonth, onClick = { monthOffset--; selected = null }) { Accent("Previous") }
            TextButton(enabled = month < lastMonth, onClick = { monthOffset++; selected = null }) { Accent("Next") }
        }
        Quiet(month.toString())
        val calendarMax = dates.maxOf { days[it] ?: 0L }.coerceAtLeast(1)
        (List(monthStart.dayOfWeek.ordinal) { null } + dates).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { date ->
                    val count = date?.let(days::get) ?: 0L
                    if (date == null) Box(Modifier.weight(1f).height(40.dp))
                    else Box(
                        Modifier.weight(1f).height(40.dp)
                            .background(CinematicTokens.AccentGold.copy(alpha = 0.08f + 0.67f * count.toFloat() / calendarMax))
                            .semantics { contentDescription = "$date, ${amount(count)}" }
                            .clickable { selected = "$date · ${amount(count)}" },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { Text(date.dayOfMonth.toString(), color = CinematicTokens.TextPrimary) }
                }
                repeat(7 - week.size) { Box(Modifier.weight(1f)) }
            }
        }
        Quiet(selected ?: "Select a date to inspect its total.")
        if (!useTimed) HourDayHeatmap(activity)
        GroupPanel(ViewingGroup("Hour of day", activity.hours.mapIndexed { index, value ->
            ViewingRow("${index.toString().padStart(2, '0')}:00", "$value starts", value)
        }))
        GroupPanel(ViewingGroup("Day of week", activity.weekdays.mapIndexed { index, value ->
            ViewingRow(DayOfWeek.entries[index].name.humanize(), "$value starts", value)
        }))
    }
}

@Composable
private fun HourDayHeatmap(activity: ViewingActivity) {
    var selection by rememberSaveable { mutableStateOf<String?>(null) }
    val max = activity.hourByDay.maxOf { it.max() }.coerceAtLeast(1)
    PanelTitle("Hour by day")
    Quiet("Scroll across hours. Select a cell to inspect session starts.")
    Column(
        Modifier.horizontalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        DayOfWeek.entries.forEach { day ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(day.name.take(3).humanize(), Modifier.width(42.dp), color = CinematicTokens.TextSecondary, style = MaterialTheme.typography.labelSmall)
                activity.hourByDay[day.ordinal].forEachIndexed { hour, starts ->
                    val label = "${day.name.humanize()}, ${hour.toString().padStart(2, '0')}:00 · $starts starts"
                    Box(
                        Modifier.width(44.dp).height(44.dp)
                            .background(CinematicTokens.AccentGold.copy(alpha = 0.08f + 0.65f * starts.toFloat() / max))
                            .semantics { contentDescription = label }
                            .clickable { selection = label },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { Text(hour.toString(), color = CinematicTokens.TextPrimary, style = MaterialTheme.typography.labelSmall) }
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
        val repeated = report.coverage.filter { it.visits > 1 }.sumOf { (it.endMs - it.startMs) * (it.visits - 1) }
        Quiet("${duration(covered)} covered · ${duration(repeated)} repeated in stored intervals")
        report.duration?.takeIf { it > 0 }?.let { Quiet("${percent((covered.toDouble() / it).coerceAtMost(1.0))} recorded media coverage") }
        if (end == null || end <= 0 || report.coverage.isEmpty()) Quiet("No interval observations for this edition.")
        else {
            Canvas(
                Modifier.fillMaxWidth().height(30.dp)
                    .semantics { contentDescription = "Edition coverage timeline. Gold watched, bright gold replayed, muted skipped by seek, dark unobserved." }
                    .pointerInput(report.coverage, end) {
                        detectTapGestures { point ->
                            val position = (point.x / size.width * end).toLong().coerceIn(0, end - 1)
                            report.coverage.firstOrNull { position >= it.startMs && position < it.endMs }?.let {
                                selected = "${duration(it.startMs)} to ${duration(it.endMs)} · ${it.kind.name.humanize()} · ${it.visits} recorded visits"
                            }
                        }
                    },
            ) {
                report.coverage.forEach { span ->
                    val color = when (span.kind) {
                        CoverageKind.WATCHED -> CinematicTokens.AccentGold
                        CoverageKind.REPLAYED -> CinematicTokens.AccentGoldText
                        CoverageKind.SEEKED -> CinematicTokens.TextSecondary
                        CoverageKind.UNOBSERVED -> CinematicTokens.Divider
                    }
                    drawRect(color, Offset(span.startMs.toFloat() / end * size.width, 0f), Size((span.endMs - span.startMs).toFloat() / end * size.width, size.height))
                }
                report.pauses.forEach { pause ->
                    val x = pause.positionMs.coerceIn(0, end).toFloat() / end * size.width
                    drawLine(CinematicTokens.Canvas, Offset(x, 0f), Offset(x, size.height / 3), strokeWidth = 3.dp.toPx())
                }
            }
            Quiet(selected ?: "Watched · replayed · seeked · unobserved")
            Quiet("${report.pauses.size} recorded pause markers · ${report.duration?.let { "Duration ${duration(it)}" } ?: "Full duration unavailable"}")
            GroupPanel(ViewingGroup("Media intervals", report.coverage.map {
                ViewingRow("${duration(it.startMs)} to ${duration(it.endMs)}", "${it.kind.name.humanize()} · ${it.visits} visits")
            }))
        }
        if (report.pauses.isNotEmpty()) GroupPanel(ViewingGroup("Recorded pauses", report.pauses.map {
            ViewingRow("At ${duration(it.positionMs)}", "${duration(it.durationMs)} · ${it.reason.humanize()}")
        }))
        if (report.limited) Quiet("Showing the 500 most recent session records for this edition.")
        Quiet("Includes observed intervals from ended sessions wholly within the selected dates.")
    }
}

@Composable
private fun TrackBar(fraction: Float) {
    Canvas(Modifier.fillMaxWidth().height(3.dp)) {
        drawRect(CinematicTokens.Divider)
        drawRect(CinematicTokens.AccentGold, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height))
    }
}

@Composable
private fun DataRow(row: ViewingRow, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(row.label, Modifier.weight(1f), color = CinematicTokens.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        Text(row.value, Modifier.weight(1f), color = CinematicTokens.TextPrimary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) {
        PanelTitle(title)
        Quiet(subtitle)
    }
    HorizontalDivider(color = CinematicTokens.Divider)
}

@Composable
private fun PanelTitle(value: String) = Text(value, color = CinematicTokens.TextPrimary, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Quiet(value: String) = Text(value, color = CinematicTokens.TextSecondary, style = MaterialTheme.typography.bodySmall)

@Composable
private fun Accent(value: String) = Text(value, color = CinematicTokens.AccentGoldText)

private data class ViewingHistoryLink(val animeKey: String) : cafe.adriel.voyager.core.screen.Screen {
    @Composable
    override fun Content() = WatchHistoryScreen.HistoryContent(initialAnimeKey = animeKey)
}
