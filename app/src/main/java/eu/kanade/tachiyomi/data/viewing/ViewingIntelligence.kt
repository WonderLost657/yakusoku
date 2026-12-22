package eu.kanade.tachiyomi.data.viewing

import dataanime.AnimeRows
import dataanime.EpisodeRows
import dataanime.Ytie_playback_sessions
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.tachiyomi.data.tasterank.RecommendationQualityReporter
import eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.json.Json
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.behavioursense.repository.BehaviourSenseRepository
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.tastefusion.repository.TasteFusionRepository
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator
import tachiyomi.domain.viewingintelligence.CoverageSpan
import tachiyomi.domain.viewingintelligence.ViewingActivity
import tachiyomi.domain.viewingintelligence.ViewingDateRange
import tachiyomi.domain.viewingintelligence.ViewingMetric
import tachiyomi.domain.viewingintelligence.editionCoverage
import tachiyomi.domain.viewingintelligence.median
import tachiyomi.domain.viewingintelligence.observedRatio
import tachiyomi.domain.ytie.model.ActiveViewingWindow
import tachiyomi.domain.ytie.model.PauseObservation
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.repository.YtieEventRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

internal enum class ViewingSection(val title: String, val description: String) {
    OVERVIEW("Overview", "Recorded viewing and current library"),
    ACTIVITY("Viewing habits", "Activity, calendar and viewing patterns"),
    ANIME("Anime & episodes", "Search titles and inspect edition timelines"),
    CONTENT("Content breakdown", "Metadata across watched titles"),
    BEHAVIOUR("Recorded activity", "Visits, searches and other actions"),
    PREFERENCES("Playback experience", "Observed stream choices and speed"),
    RELIABILITY("Playback reliability", "Outcomes, errors and buffering"),
    TASTE("Your taste", "Current interests and how they change"),
    RECOMMENDATIONS("Recommendations", "Selections, feedback and viewing outcomes"),
    HEALTH("Advanced diagnostics", "Recording, data health and learned recommendation readiness"),
}

internal enum class ContentWeight(val label: String) {
    TITLES("Titles"),
    EPISODES("Episodes"),
    ACTIVE_TIME("Active time"),
    ;

    fun value(row: AnimeRows): Long? = when (this) {
        TITLES -> 1
        EPISODES -> row.episodes
        ACTIVE_TIME -> row.active_ms
    }

    fun format(value: Long): String = if (this == ACTIVE_TIME) durationText(value) else value.toString()
}

internal data class ViewingRow(val label: String, val value: String, val count: Long? = null)
internal data class ViewingGroup(val title: String, val rows: List<ViewingRow>, val note: String? = null)
internal data class ViewingPanel(
    val groups: List<ViewingGroup> = emptyList(),
    val metrics: Map<ViewingMetric, Number?> = emptyMap(),
    val activity: ViewingActivity? = null,
    val anime: List<AnimeRows> = emptyList(),
    val animeFacets: Map<String, Set<String>> = emptyMap(),
    val contentBreakdowns: Map<ContentWeight, List<ViewingGroup>> = emptyMap(),
)

internal data class AnimeViewingReport(val episodes: List<EpisodeRows>, val interactions: ViewingGroup)

internal data class EditionReport(
    val sessions: List<Ytie_playback_sessions>,
    val coverage: List<CoverageSpan>,
    val pauses: List<PauseObservation>,
    val duration: Long?,
    val limited: Boolean,
)

internal class ViewingIntelligence(
    private val db: AnimeDatabaseHandler = Injekt.get(),
    private val content: ContentSenseRepository = Injekt.get(),
    private val taste: TasteFusionRepository = Injekt.get(),
    private val behaviour: BehaviourSenseRepository = Injekt.get(),
    private val ytie: YtieBehaviouralEngine = Injekt.get(),
    private val recording: YtiePreferences = Injekt.get(),
    private val recommendationPrefs: RecommendationPreferences = Injekt.get(),
    private val quality: RecommendationQualityReporter = Injekt.get(),
    private val ranking: TasteRankCoordinator = Injekt.get(),
    private val observations: YtieEventRepository = Injekt.get(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    val changes = combine(
        db.subscribeToOne { viewing_intelligenceQueries.changes() },
        behaviour.subscribeActiveEvidenceCount(),
        recording.enabled().changes(),
        recording.rawEventRetentionDays().changes(),
        recommendationPrefs.tasteRankEngineMode().changes(),
    ) { _, _, _, _, _ -> Unit }

    suspend fun read(section: ViewingSection, range: ViewingDateRange?, zone: ZoneId): ViewingPanel {
        val start = range?.startUtcMs ?: 0L
        val end = range?.endExclusiveUtcMs ?: Long.MAX_VALUE
        return when (section) {
            ViewingSection.OVERVIEW -> overview(start, end)
            ViewingSection.ACTIVITY -> activity(start, end, zone)
            ViewingSection.ANIME -> {
                val titles = anime(start, end)
                ViewingPanel(anime = titles, animeFacets = facets(titles))
            }
            ViewingSection.CONTENT -> content(start, end)
            ViewingSection.BEHAVIOUR -> behavioural(start, end)
            ViewingSection.PREFERENCES -> playbackPreferences(start, end)
            ViewingSection.RELIABILITY -> reliability(start, end)
            ViewingSection.TASTE -> taste(range, zone)
            ViewingSection.RECOMMENDATIONS -> recommendations(start, end)
            ViewingSection.HEALTH -> health(zone)
        }
    }

    private suspend fun overview(start: Long, end: Long): ViewingPanel = db.await(inTransaction = true) {
        val queries = viewing_intelligenceQueries
        val row = queries.overview(end, start).executeAsOne()
        var crossingActiveMs = 0L
        var crossingSamples = 0L
        val crossingDurations = mutableListOf<Long>()
        var afterUtc = Long.MIN_VALUE
        var afterId = ""
        val range = ViewingDateRange(start, end)
        while (true) {
            val page = queries.crossingActiveWindowsPage(start, end, afterUtc, afterId, 256).executeAsList()
            if (page.isEmpty()) break
            page.forEach { session ->
                val activeMs = json.decodeFromString<List<ActiveViewingWindow>>(session.active_windows_json)
                    .sumOf { range.intersectionDuration(it.startUtcMs, it.endUtcMs) }
                if (activeMs > 0) {
                    crossingActiveMs += activeMs
                    crossingSamples++
                    crossingDurations.add(activeMs)
                }
            }
            afterUtc = page.last().started_at_utc
            afterId = page.last().playback_session_id
        }
        val n = row.duration_samples + crossingSamples
        val activeMs = row.active_ms?.plus(crossingActiveMs) ?: crossingActiveMs.takeIf { it > 0 }
        val median = if (crossingSamples == 0L) {
            if (row.duration_samples == 0L) {
                null
            } else {
                queries.medianActive(
                    start,
                    end,
                    2 - row.duration_samples % 2,
                    (row.duration_samples - 1) / 2,
                ).executeAsOne().avg
            }
        } else {
            median(queries.containedActiveSamples(start, end).executeAsList() + crossingDurations)
        }
        ViewingPanel(
            metrics = linkedMapOf(
                ViewingMetric.ACTIVE to activeMs,
                ViewingMetric.MEDIA to row.media_ms,
                ViewingMetric.SESSIONS to row.sessions,
                ViewingMetric.ANIME to row.anime_watched,
                ViewingMetric.EPISODES to row.episodes_watched,
                ViewingMetric.COMPLETED to row.episodes_completed,
                ViewingMetric.REWATCH to queries.episodeRewatches(startUtc = start, endUtc = end).executeAsOne(),
                ViewingMetric.PARTIAL to row.partial_sessions,
                ViewingMetric.INCOMPLETE to row.incomplete_sessions,
                ViewingMetric.PAUSE to row.paused_total,
                ViewingMetric.BUFFER to row.buffering_total,
                ViewingMetric.WALL to row.wall_total,
                ViewingMetric.DURATION_SAMPLES to n,
                ViewingMetric.MEAN to activeMs?.takeIf { n > 0 }?.let { it.toDouble() / n },
                ViewingMetric.MEDIAN to median,
                ViewingMetric.LEGACY to queries.legacyOnly().executeAsOne(),
                ViewingMetric.LIBRARY to queries.currentLibrary().executeAsOne(),
            ) +
                if (start == 0L && end == Long.MAX_VALUE) {
                    val coverage = queries.storedEditionCoverage().executeAsOne()
                    mapOf(
                        ViewingMetric.STORED_COVERAGE to coverage.coverage_ms,
                        ViewingMetric.MEAN_COVERAGE to coverage.mean_coverage,
                        ViewingMetric.COVERAGE_SAMPLES to coverage.duration_samples,
                    )
                } else {
                    emptyMap()
                },
        )
    }

    private suspend fun activity(start: Long, end: Long, zone: ZoneId): ViewingPanel {
        val activity = ViewingActivity(zone)
        var cursor = start
        var sessionCursor = ""
        while (cursor < end) {
            currentCoroutineContext().ensureActive()
            val page = db.awaitList {
                viewing_intelligenceQueries.sessionStartsPage(
                    afterUtc = cursor,
                    afterId = sessionCursor,
                    endUtc = end,
                    pageSize = 512,
                )
            }
            if (page.isEmpty()) break
            page.forEach { activity.addStart(it.started_at_utc) }
            cursor = page.last().started_at_utc
            sessionCursor = page.last().playback_session_id
        }
        val range = ViewingDateRange(start, end)
        var afterUtc = Long.MIN_VALUE
        var afterId = ""
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = db.awaitList {
                viewing_intelligenceQueries.timedSessionPage(
                    startUtc = start,
                    endUtc = end,
                    afterUtc = afterUtc,
                    afterId = afterId,
                    pageSize = 256,
                )
            }
            if (page.isEmpty()) break
            page.forEach { row ->
                val windows = json.decodeFromString<List<ActiveViewingWindow>>(row.active_windows_json)
                windows.forEach { activity.addTimedWindow(it.startUtcMs, it.endUtcMs, range) }
            }
            afterUtc = page.last().started_at_utc
            afterId = page.last().playback_session_id
        }
        return ViewingPanel(activity = activity)
    }

    private suspend fun anime(start: Long, end: Long) = db.awaitList {
        viewing_intelligenceQueries.animeRows(
            end,
            start,
        )
    }

    suspend fun animeDetail(animeKey: String, range: ViewingDateRange?, zone: ZoneId): AnimeViewingReport {
        val episodes = db.awaitList {
            viewing_intelligenceQueries.episodeRows(
                range?.startUtcMs ?: 0L,
                range?.endExclusiveUtcMs ?: Long.MAX_VALUE,
                animeKey,
            )
        }
        val localId = animeKey.takeIf { it.startsWith("local_anime:") }?.substringAfter(':')?.toLongOrNull()
        val retained = if (localId == null) {
            observations.getEventsForAnime(animeKey, limit = 2_000)
        } else {
            observations.getEventsForLocalAnime(localId, limit = 2_000)
        }
        val events = retained.filter { !it.isImported && range?.contains(it.occurredAtUtcMs) != false }
        val visitStarts = events.filter { it.eventType == YtieEventType.DETAILS_VISIT_START }
            .map { it.occurredAtUtcMs }.sorted()
        val gaps = visitStarts.zipWithNext { first, second -> second - first }
        val medianGap = median(gaps)
        val visitEnds = events.filter { it.eventType == YtieEventType.DETAILS_VISIT_END }
            .mapNotNull { it.payload as? YtieEventPayload.DetailsVisit }
        val rating = events.filter { it.eventType == YtieEventType.RATING_CHANGED }
            .maxByOrNull { it.occurredAtUtcMs }?.payload as? YtieEventPayload.LibraryFeedback
        val counts = events.groupingBy { it.eventType }.eachCount()
        return AnimeViewingReport(
            episodes,
            ViewingGroup(
                "Recorded interactions",
                listOf(
                    ViewingRow(
                        "First retained interaction",
                        timestamp(events.minOfOrNull { it.occurredAtUtcMs }, zone),
                    ),
                    ViewingRow(
                        "Latest retained interaction",
                        timestamp(events.maxOfOrNull { it.occurredAtUtcMs }, zone),
                    ),
                    countRow("Details visits", visitStarts.size.toLong()),
                    countRow(
                        "Details visits from search",
                        visitEnds.count {
                            it.navigationOrigin.equals("search", ignoreCase = true)
                        }.toLong(),
                    ),
                    ViewingRow(
                        "Active details dwell",
                        visitEnds.takeIf { it.isNotEmpty() }
                            ?.sumOf { it.dwellActiveMs }
                            ?.let(::durationText) ?: "Unavailable",
                    ),
                    ViewingRow(
                        "Median time between details visits",
                        medianGap?.let(::durationText) ?: "Unavailable",
                    ),
                    countRow(
                        "Details-to-playback events",
                        (counts[YtieEventType.DETAILS_PLAYBACK_CONVERTED] ?: 0).toLong(),
                    ),
                    countRow(
                        "Playback errors",
                        (counts[YtieEventType.PLAYBACK_ERROR] ?: 0).toLong(),
                    ),
                    ViewingRow(
                        "Latest recorded rating",
                        rating?.scoreNormalized?.let(::percent) ?: "Unavailable",
                    ),
                ),
                "Selected dates across up to 2,000 most recent retained events for this title.",
            ),
        )
    }

    suspend fun edition(animeKey: String, episode: EpisodeRows, range: ViewingDateRange?): EditionReport {
        val records = db.awaitList {
            viewing_intelligenceQueries.episodeSessions(
                episode.episode_key,
                episode.edition_key,
                range?.startUtcMs ?: 0L,
                range?.endExclusiveUtcMs ?: Long.MAX_VALUE,
                animeKey,
                501,
                0,
            )
        }
        val sessions = records.take(500)
        val durations = sessions.mapNotNull { it.episode_duration_ms?.takeIf { duration -> duration > 0 } }
        val duration = durations.maxOrNull()
        val contained = sessions.filter {
            it.ended_at_utc?.let { end ->
                end < (
                    range?.endExclusiveUtcMs
                        ?: Long.MAX_VALUE
                    )
            } == true
        }
        val intervals = contained.flatMap { json.decodeFromString<List<WatchedInterval>>(it.intervals_json) }
        val seeks = contained.flatMap { json.decodeFromString<List<SeekObservation>>(it.seeks_json) }
        val pauses = contained.flatMap { json.decodeFromString<List<PauseObservation>>(it.pauses_json) }
        return EditionReport(
            sessions,
            editionCoverage(duration, intervals, seeks),
            pauses,
            duration,
            records.size > 500,
        )
    }

    private suspend fun facets(titles: List<AnimeRows>): Map<String, Set<String>> = buildMap {
        for (profile in content.getAnimeProfiles(titles.mapNotNull { it.anime_key })) {
            currentCoroutineContext().ensureActive()
            val key = profile.canonicalAnimeKey
            put(
                key,
                buildSet {
                    addAll(profile.genres.map { "Genre · $it" })
                    profile.format?.let { add("Format · $it") }
                    profile.visibleFeatures().forEach {
                        ContentTaxonomyRegistry.getById(it.featureId)?.let { feature ->
                            add("${feature.dimension.name.humanize()} · ${feature.displayName}")
                        }
                    }
                },
            )
        }
    }

    private suspend fun content(start: Long, end: Long): ViewingPanel {
        val titles = anime(start, end)
        val rowsByKey = titles.associateBy { it.anime_key }
        val weights = ContentWeight.entries
        val groupSums = weights.associateWith { linkedMapOf<String, MutableMap<String, Long>>() }
        val denominators = weights.associateWith { mutableMapOf<String, Long>() }
        val annotated = mutableMapOf<String, Int>()
        val measured = mutableMapOf<String, Int>()
        var profiles = 0
        for (profile in content.getAnimeProfiles(titles.mapNotNull { it.anime_key })) {
            currentCoroutineContext().ensureActive()
            val row = rowsByKey.getValue(profile.canonicalAnimeKey)
            profiles++
            val labels = mutableMapOf(
                "Genres" to profile.genres,
                "Formats" to listOfNotNull(profile.format),
                "Studios" to profile.studios,
                "Source material" to listOfNotNull(profile.sourceMaterial),
                "Release years" to listOfNotNull(profile.seasonYear?.toString()),
                "Release decades" to listOfNotNull(profile.seasonYear?.let { "${it / 10 * 10}s" }),
                "Seasons" to listOfNotNull(profile.seasonName),
                "Franchise relationships" to profile.franchiseRelations.map { it.relationType.humanize() },
            )
            profile.visibleFeatures().groupBy { it.dimension }.forEach { (dimension, features) ->
                labels[dimension.name.humanize()] = features.mapNotNull {
                    ContentTaxonomyRegistry.getById(it.featureId)?.displayName
                }
            }
            labels.forEach { (group, values) ->
                val unique = values.filter { it.isNotBlank() }.toSet()
                if (unique.isNotEmpty()) {
                    annotated.merge(group, 1, Int::plus)
                    if (row.active_ms != null) measured.merge(group, 1, Int::plus)
                    for (weight in weights) {
                        val amount = weight.value(row) ?: continue
                        denominators.getValue(weight).merge(group, amount, Long::plus)
                        val labelsForGroup = groupSums.getValue(weight).getOrPut(group, ::mutableMapOf)
                        unique.forEach { labelsForGroup.merge(it, amount, Long::plus) }
                    }
                }
            }
        }
        return ViewingPanel(
            groups = listOf(
                ViewingGroup(
                    "Metadata coverage",
                    listOf(ViewingRow("Known anime with ContentSense profiles", "$profiles / ${titles.size}")),
                ),
            ),
            contentBreakdowns = weights.associateWith { weight ->
                groupSums.getValue(weight).map { (name, labels) ->
                    val denominator = denominators.getValue(weight).getValue(name)
                    val coverage = "${annotated.getValue(name)} / ${titles.size} watched titles annotated."
                    val sample =
                        if (weight == ContentWeight
                                .ACTIVE_TIME
                        ) {
                            " ${measured[name] ?: 0} annotated titles have measured time."
                        } else {
                            ""
                        }
                    ViewingGroup(
                        name,
                        labels.entries.sortedByDescending { it.value }.map {
                            val share = observedRatio(it.value, denominator)?.let(::percent) ?: "Unavailable"
                            ViewingRow(it.key, "${weight.format(it.value)} · $share", it.value)
                        },
                        "$coverage$sample Denominator: ${weight.format(denominator)} across eligible annotated " +
                            "titles. Labels can overlap.",
                    )
                }
            },
        )
    }

    private suspend fun eventCounts(start: Long, end: Long) = db.awaitList {
        viewing_intelligenceQueries.eventCounts(start, end)
    }.associate { it.event_type to it.observations }

    private suspend fun behavioural(start: Long, end: Long): ViewingPanel {
        val counts = eventCounts(start, end)
        val types = mapOf(
            "Details visits" to "DETAILS_VISIT_START",
            "Details-to-playback events" to "DETAILS_PLAYBACK_CONVERTED",
            "Submitted searches" to "SEARCH_SUBMITTED",
            "Search result selections" to "SEARCH_RESULT_SELECTED",
            "Library additions" to "LIBRARY_ANIME_ADDED",
            "Library removals" to "LIBRARY_ANIME_REMOVED",
            "Feedback changes" to "EXPLICIT_FEEDBACK_SET",
            "Playback resumes" to "PLAYBACK_RESUMED",
        )
        val details = detailsDwell(start, end)
        return ViewingPanel(
            metrics =
            mapOf(
                ViewingMetric.APP_SESSIONS to db.awaitOne {
                    viewing_intelligenceQueries.appSessionStarts(
                        start,
                        end,
                    )
                },
            ),
            groups = listOf(
                ViewingGroup(
                    "Recorded activity",
                    types.map { (label, type) -> countRow(label, counts[type] ?: 0) },
                    RETAINED,
                ),
                ViewingGroup(
                    "Observed details visits",
                    listOf(
                        countRow("Recorded revisit visits", details.revisits),
                        countRow("Visits from search", details.fromSearch),
                        ViewingRow(
                            "Recorded active dwell",
                            details.total.takeIf { details.samples > 0 }?.let(::durationText) ?: "Unavailable",
                        ),
                        countRow("Dwell samples", details.samples),
                    ),
                    "Dwell covers visits that ended in the selected dates.",
                ),
            ),
        )
    }

    private data class DetailsDwell(
        var samples: Long = 0,
        var total: Long = 0,
        var revisits: Long = 0,
        var fromSearch: Long = 0,
    )

    private suspend fun detailsDwell(start: Long, end: Long): DetailsDwell {
        val result = DetailsDwell()
        var afterId = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val page = db.awaitList { viewing_intelligenceQueries.detailEventsPage(start, end, afterId, 256) }
            if (page.isEmpty()) return result
            for (row in page) {
                val payload = runCatching { json.decodeFromString<YtieEventPayload>(row.payload_json) }.getOrNull()
                    as? YtieEventPayload.DetailsVisit ?: continue
                result.samples++
                result.total += payload.dwellActiveMs.coerceAtLeast(0)
                if (payload.isRevisit) result.revisits++
                if (payload.navigationOrigin.equals("search", ignoreCase = true)) result.fromSearch++
            }
            afterId = page.last()._id
        }
    }

    private suspend fun playbackPreferences(start: Long, end: Long): ViewingPanel {
        val records = db.awaitList { viewing_intelligenceQueries.streamCounts(start, end) }
        fun distribution(name: String, category: (dataanime.StreamCounts) -> String?) = ViewingGroup(
            name,
            records.groupingBy { category(it)?.takeIf(String::isNotBlank) ?: "Unknown" }
                .fold(0L) { total, row -> total + row.sessions }
                .entries.sortedByDescending { it.value }.map { countRow(it.key, it.value) },
            "One final recorded value per session with active viewing.",
        )
        val changes = eventCounts(start, end)
        return ViewingPanel(
            groups = listOf(
                distribution("Stream language") { it.selected_language },
                distribution("Selected quality label") { it.selected_quality },
                distribution("Last recorded speed") { "${it.last_speed}×" },
                distribution("Source") { it.source_id?.let { id -> "Source $id" } },
                ViewingGroup(
                    "Recorded changes",
                    listOf(
                        countRow("Quality", changes["PLAYBACK_QUALITY_CHANGED"] ?: 0),
                        countRow("Audio track", changes["PLAYBACK_AUDIO_TRACK_CHANGED"] ?: 0),
                        countRow("Subtitle track", changes["PLAYBACK_SUBTITLE_TRACK_CHANGED"] ?: 0),
                        countRow("Speed", changes["PLAYBACK_SPEED_CHANGED"] ?: 0),
                        countRow("Stream selections", changes["STREAM_SELECTED"] ?: 0),
                    ),
                    RETAINED,
                ),
            ),
        )
    }

    private suspend fun reliability(start: Long, end: Long): ViewingPanel {
        val rows = db.awaitList { viewing_intelligenceQueries.sourceOutcomes(start, end) }
        val events = eventCounts(start, end)
        val overview = db.awaitOne { viewing_intelligenceQueries.overview(end, start) }
        val buffer = overview.viewed_buffering_ms ?: 0
        suspend fun latency(label: String, from: String, to: String): ViewingGroup {
            val matched = db.awaitList {
                viewing_intelligenceQueries.timedOutcomes(
                    startType = from,
                    endType = to,
                    startUtc = start,
                    endUtc = end,
                )
            }
            val samples = matched.take(10_000).mapNotNull { row ->
                val fromMs = row.from_ms ?: return@mapNotNull null
                val toMs = row.to_ms ?: return@mapNotNull null
                (toMs - fromMs).takeIf { it >= 0L }
            }.sorted()
            val n = samples.size
            val middle = median(samples)
            val p95 = if (n >= 10) samples[(kotlin.math.ceil(n * .95).toInt() - 1)] else null
            return ViewingGroup(
                label,
                listOf(
                    countRow("Matched observations", n.toLong()),
                    ViewingRow("Median", middle?.let(::durationText) ?: "Unavailable"),
                    ViewingRow("p95", p95?.let(::durationText) ?: "Insufficient observations"),
                ),
                "Exactly one start and one success of the corresponding kind within the range. " +
                    "${if (matched.size > 10_000) "Latest 10,000 pairs." else ""}",
            )
        }
        return ViewingPanel(
            metrics = mapOf(ViewingMetric.BUFFER_RATIO to observedRatio(buffer, buffer + (overview.active_ms ?: 0))),
            groups = listOf(
                latency("Time to confirmed playback start", "PLAYBACK_REQUESTED", "PLAYBACK_STARTED"),
                latency(
                    "Time to successful stream resolution",
                    "STREAM_RESOLUTION_STARTED",
                    "STREAM_RESOLUTION_SUCCEEDED",
                ),
                ViewingGroup(
                    "Recorded technical events",
                    listOf(
                        "PLAYBACK_REQUESTED",
                        "STREAM_RESOLUTION_STARTED",
                        "STREAM_RESOLUTION_SUCCEEDED",
                        "STREAM_RESOLUTION_FAILED",
                        "PLAYBACK_STARTED",
                        "PLAYBACK_ERROR",
                        "PLAYBACK_INTERRUPTED",
                    ).map { countRow(it.humanize(), events[it] ?: 0) },
                    RETAINED,
                ),
                ViewingGroup(
                    "Resolution outcomes by source",
                    rows.groupBy { it.source_id }.map { (id, outcomes) ->
                        val good = outcomes
                            .firstOrNull { it.event_type == "STREAM_RESOLUTION_SUCCEEDED" }
                            ?.observations
                            ?: 0
                        val total = outcomes.sumOf { it.observations }
                        ViewingRow(
                            id?.let { "Source $it" } ?: "Unknown source",
                            "$good / $total · ${observedRatio(good, total, 10)?.let(::percent) ?: "Small sample"}",
                        )
                    },
                    "Share of recorded terminal results. Unresolved attempts and cancellations are outside this " +
                        "denominator.",
                ),
            ),
        )
    }

    private suspend fun taste(range: ViewingDateRange?, zone: ZoneId): ViewingPanel {
        val profile = taste.getProfile() ?: return ViewingPanel()
        val visible = profile.featurePreferences.values.filter { !it.isSpoilerSensitive }
        fun top(
            name: String,
            values: List<tachiyomi.domain.tastefusion.model.FeaturePreference>,
            score: (tachiyomi.domain.tastefusion.model.FeaturePreference) -> Float,
        ) =
            ViewingGroup(
                name,
                values.take(12).map {
                    val label = ContentTaxonomyRegistry.getById(it.featureId)?.displayName ?: it.featureId
                    ViewingRow(
                        label,
                        "${decimal(score(it).toDouble())} affinity · ${it.confidenceCategory.name.humanize()} · " +
                            "${it.distinctAnimeCount} anime",
                    )
                },
                "Current profile. Confidence is an evidence category.",
            )
        return ViewingPanel(
            groups = listOf(
                ViewingGroup(
                    "Current profile",
                    listOf(
                        countRow("Revision", profile.profileRevision),
                        countRow("Explicit preferences", profile.stats.explicitPreferenceCount.toLong()),
                        countRow("Conflicted features", profile.stats.conflictedFeatureCount.toLong()),
                        countRow("Conditional preferences", profile.stats.conditionalPreferenceCount.toLong()),
                        countRow("Character preferences", profile.stats.characterPreferenceCount.toLong()),
                        countRow("Supporting anime", profile.stats.supportingAnimeCount.toLong()),
                    ),
                ),
                top(
                    "Long-term affinities",
                    visible.filter { it.longTermAffinity > 0 }
                        .sortedByDescending { it.longTermAffinity },
                ) { it.longTermAffinity },
                top(
                    "Recent increases",
                    visible.filter { it.recentAffinity > it.longTermAffinity }
                        .sortedByDescending { it.recentAffinity - it.longTermAffinity },
                ) {
                    it.recentAffinity -
                        it
                            .longTermAffinity
                },
                top("Negative affinities", visible.filter { it.affinity < 0 }.sortedBy { it.affinity }) { it.affinity },
                ViewingGroup(
                    "Saved profile snapshots",
                    profile.historicalSnapshots.asReversed().filter {
                        range?.contains(it.capturedAtUtcMs) != false
                    }.map {
                        ViewingRow(
                            timestamp(it.capturedAtUtcMs, zone),
                            "Revision ${it.profileRevision} · ${it.activeAnimeCount} anime · " +
                                "${it.activeEvidenceCount} evidence",
                        )
                    },
                ),
            ),
        )
    }

    private suspend fun recommendations(start: Long, end: Long): ViewingPanel {
        val events = eventCounts(start, end)
        val lastMatureExposure = minOf(
            end - 1,
            System.currentTimeMillis() - RecommendationQualityEvaluator.DEFAULT_ATTRIBUTION_WINDOW_MS,
        )
        val snapshots = if (lastMatureExposure >= start) {
            quality.report(
                start,
                lastMatureExposure,
            ).snapshots
        } else {
            emptyList()
        }
        val rows = snapshots.map { snapshot ->
            val adequateSelections = snapshot.selections >= snapshot.minCellSamples
            ViewingGroup(
                "Mature exposure outcomes",
                listOf(
                    countRow("Attributed impressions", snapshot.impressions.toLong()),
                    countRow("Unique exposed anime", snapshot.uniqueItems.toLong()),
                    countRow("Repeated item exposures", (snapshot.impressions - snapshot.uniqueItems).toLong()),
                    countRow("Selections", snapshot.selections.toLong()),
                    countRow("Dismissals", snapshot.dismissals.toLong()),
                    ViewingRow(
                        "Selection rate",
                        snapshot.selectionRate?.takeIf { snapshot.isInterpretable }
                            ?.toDouble()?.let(::percent) ?: "Insufficient observations",
                    ),
                    ViewingRow(
                        "Selection followed by playback",
                        snapshot.selectedPlaybackRate?.takeIf { adequateSelections }
                            ?.toDouble()?.let(::percent) ?: "Insufficient observations",
                    ),
                    ViewingRow(
                        "Selection followed by completion",
                        snapshot.selectedCompletionRate?.takeIf { adequateSelections }
                            ?.toDouble()?.let(::percent) ?: "Insufficient observations",
                    ),
                    ViewingRow(
                        "Selection attribution coverage",
                        snapshot.attributionCoverage?.toDouble()?.let(::percent) ?: "Unavailable",
                    ),
                ),
                "Retained impressions with a full 24-hour follow-up window. The evaluator reads up to 2,000 recent " +
                    "events of each type.",
            )
        }
        return ViewingPanel(
            groups = listOf(
                ViewingGroup(
                    "Recorded exposure",
                    listOf(
                        countRow(
                            "Recommendation lists generated",
                            events["RECOMMENDATION_LIST_GENERATED"] ?: 0,
                        ),
                        countRow("Impression events", events["RECOMMENDATION_IMPRESSION"] ?: 0),
                        countRow("Selection events", events["RECOMMENDATION_SELECTED"] ?: 0),
                        countRow("Feedback events", events["RECOMMENDATION_FEEDBACK"] ?: 0),
                    ),
                    RETAINED,
                ),
            ) +
                rows.ifEmpty {
                    listOf(
                        ViewingGroup(
                            "Mature exposure outcomes",
                            emptyList(),
                            "No exposure in this date range has a full follow-up window.",
                        ),
                    )
                } +
                ViewingGroup(
                    "Label coverage",
                    listOf(
                        ViewingRow(
                            "Relevance evaluation",
                            "Independent exposure and relevance labels unavailable",
                        ),
                    ),
                ),
        )
    }

    private suspend fun health(zone: ZoneId): ViewingPanel {
        val events = db.awaitOne { viewing_intelligenceQueries.eventWindow() }
        val coverage = content.getCoverageStats()
        val sessions = db.awaitOne { viewing_intelligenceQueries.storedSessionCounts() }
        val reliability = ytie.getReliabilityMetrics()
        val profile = taste.getProfile()
        val retention = recording.rawEventRetentionDays().get()
        val (artifactStatus, labels) = ranking.learnedRankingStatus()
        return ViewingPanel(
            metrics = mapOf(
                ViewingMetric.STORED_EVENTS to events.events,
                ViewingMetric.TIMELINES to db.awaitOne { viewing_intelligenceQueries.timelineCount() },
            ),
            groups = listOf(
                ViewingGroup(
                    "Recording and storage",
                    listOf(
                        ViewingRow("Recording active", if (ytie.isRecordingActive()) "Yes" else "No"),
                        ViewingRow("Raw event retention", if (retention == 0) "Indefinite" else "$retention days"),
                        ViewingRow("Oldest retained event", timestamp(events.first_event, zone)),
                        ViewingRow("Newest retained event", timestamp(events.last_event, zone)),
                        ViewingRow(
                            "Active profile evidence",
                            profile?.stats?.totalActiveEvidenceCount?.toString() ?: "Unavailable",
                        ),
                        countRow("Stored playback sessions", sessions.all_sessions),
                        countRow("Incomplete stored sessions", sessions.incomplete_sessions),
                        countRow(
                            "Dropped events",
                            reliability.droppedStandardEvents + reliability.droppedCriticalEvents,
                        ),
                        countRow(
                            "Persistence failures",
                            reliability.persistenceFailures + reliability.playbackPersistenceFailures,
                        ),
                        countRow("Pending playback checkpoints", reliability.pendingPlaybackCheckpoints.toLong()),
                    ),
                    "Recorder counters cover the current app process. Storage counts are current.",
                ),
                ViewingGroup(
                    "ContentSense coverage",
                    listOf(
                        countRow("Anime profiles", coverage.animeProfileCount),
                        countRow(
                            "Characters",
                            coverage.characterCount,
                        ),
                        countRow("Story arcs", coverage.storyArcCount),
                        countRow("Episodes", coverage.episodeCount),
                        countRow("Enriched episodes", coverage.enrichedEpisodeCount),
                        countRow(
                            "Scene annotations",
                            coverage.sceneCount,
                        ),
                        countRow("Episodes with scene annotations", coverage.annotatedSceneEpisodeCount),
                        countRow("Edition alignments", coverage.alignmentCount),
                    ),
                ),
                ViewingGroup(
                    "Learned ranking diagnostics",
                    listOf(
                        ViewingRow(
                            "Configured engine mode",
                            recommendationPrefs.tasteRankEngineMode().get().name.humanize(),
                        ),
                        ViewingRow("Architectures", "Linear ranker · compact MLP"),
                        ViewingRow(
                            "Feature schema",
                            "v${TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION} · " +
                                "${TasteRankFeatureSchemaV1.FEATURE_DIM} inputs",
                        ),
                        ViewingRow(
                            "Minimum genuine examples",
                            "${ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR} linear · " +
                                "${ModelArtifactValidator.MIN_GENUINE_SAMPLES_MLP} MLP",
                        ),
                        ViewingRow("Model artifact", artifactStatus),
                        ViewingRow("Artifact genuine examples", labels?.toString() ?: "Unavailable"),
                    ),
                    "Deployment also requires chronological holdout gains and a validated compatible artifact.",
                ),
            ),
        )
    }

    private companion object {
        const val RETAINED = "Counts cover retained semantic events in the selected dates."
    }
}

internal fun countRow(label: String, value: Long) = ViewingRow(label, value.toString())
internal fun percent(value: Double): String = String.format(Locale.getDefault(), "%.1f%%", value * 100)
internal fun decimal(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)
internal fun timestamp(time: Long?, zone: ZoneId): String = time?.let {
    Instant.ofEpochMilli(it).atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern("MMM d, uuuu · HH:mm"))
} ?: "Unavailable"
internal fun String.humanize(): String = lowercase().replace('_', ' ').replaceFirstChar { it.titlecase() }

internal fun durationText(ms: Long): String {
    if (ms in 1..999) return "$ms ms"
    val seconds = ms / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    return when {
        hours > 0 -> "$hours h ${minutes % 60} min"
        minutes > 0 -> "$minutes min ${seconds % 60} s"
        else -> "$seconds s"
    }
}
