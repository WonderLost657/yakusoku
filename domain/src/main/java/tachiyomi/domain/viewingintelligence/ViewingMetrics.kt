package tachiyomi.domain.viewingintelligence

import tachiyomi.domain.ytie.model.SeekDirection
import tachiyomi.domain.ytie.model.SeekObservation
import tachiyomi.domain.ytie.model.WatchedInterval
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class ViewingUnit { COUNT, MILLISECONDS, PERCENT }

enum class ViewingMetric(
    val label: String,
    val calculation: String,
    val unit: ViewingUnit = ViewingUnit.COUNT,
    val source: String = "YTIE playback sessions",
    val scope: String = "Recorded sessions started within the selected dates",
    val missing: String = "Zero means no matching recorded observations",
) {
    SESSIONS(
        "Recorded playback sessions",
        "Count distinct stored session IDs, including attempts without active viewing",
    ),
    ANIME(
        "Anime watched",
        "Count distinct known canonical anime identities with active viewing, falling back to local IDs",
    ),
    EPISODES("Episodes watched", "Count distinct episode identities with active viewing across editions"),
    COMPLETED(
        "Episodes marked complete",
        "Count distinct episode identities with an ended session marked complete by the player and active viewing",
    ),
    REWATCH(
        "Episode rewatch sessions",
        "Count ended sessions after a recorded completion of the same edition, with at least 60 seconds or 20% of media consumed",
    ),
    PARTIAL("Partial sessions", "Count sessions whose recorded outcome is partial"),
    INCOMPLETE("Incomplete observations", "Count sessions flagged incomplete by the recorder"),
    DURATION_SAMPLES(
        "Sessions with measured active time",
        "Count ended sessions with positive active time and both boundaries within the selected dates",
    ),
    ACTIVE(
        "Active viewing",
        "Sum recorded real-world active time, excluding pauses and buffering",
        ViewingUnit.MILLISECONDS,
    ),
    MEDIA(
        "Media consumed",
        "Sum observed media progress including repeat viewing, excluding seeks",
        ViewingUnit.MILLISECONDS,
    ),
    PAUSE("Paused time", "Sum recorded pause duration", ViewingUnit.MILLISECONDS),
    BUFFER("Buffering time", "Sum recorded buffering duration", ViewingUnit.MILLISECONDS),
    WALL(
        "Wall-clock session time",
        "Sum elapsed monotonic time from the session request to the end",
        ViewingUnit.MILLISECONDS,
    ),
    MEAN(
        "Mean active session",
        "Active time divided by ended sessions with positive active time within the range",
        ViewingUnit.MILLISECONDS,
    ),
    MEDIAN(
        "Median active session",
        "Middle active duration of eligible sessions, averaging the middle pair for even counts",
        ViewingUnit.MILLISECONDS,
    ),
    BUFFER_RATIO(
        "Observed buffering share",
        "Buffering / (active viewing + buffering) for ended sessions with positive active viewing",
        ViewingUnit.PERCENT,
    ),
    STORED_COVERAGE(
        "Stored edition coverage",
        "Sum edition timeline unique coverage. Legacy consolidation can join gaps of up to two seconds",
        ViewingUnit.MILLISECONDS,
        "YTIE episode timelines",
        "All time",
    ),
    MEAN_COVERAGE(
        "Mean stored edition coverage",
        "Unweighted mean of coverage divided by known duration across stored editions",
        ViewingUnit.PERCENT,
        "YTIE episode timelines",
        "All time",
    ),
    COVERAGE_SAMPLES(
        "Editions with known duration",
        "Count observed editions with a known duration",
        source = "YTIE episode timelines",
        scope = "All time",
    ),
    LEGACY(
        "Legacy-only history rows",
        "Count non-reset history rows with no matching recorded local episode ID",
        source = "Anime history and YTIE playback sessions",
        scope = "Current stored history, all dates",
    ),
    LIBRARY(
        "Anime currently in library",
        "Count favorited anime rows",
        source = "Anime library",
        scope = "Current library",
    ),
    APP_SESSIONS(
        "App sessions started",
        "Count stored app session IDs by start timestamp",
        source = "YTIE app sessions",
        scope = "Selected dates",
    ),
    STORED_EVENTS("Stored events", "Count retained YTIE event IDs", source = "YTIE events", scope = "Current storage"),
    TIMELINES(
        "Stored edition timelines",
        "Count stored episode-edition pairs",
        source = "YTIE episode timelines",
        scope = "Current storage",
    ),
    ;

    val coverage: String
        get() = if (unit == ViewingUnit.COUNT || scope == "All time") {
            scope
        } else {
            "Ended sessions wholly within the selected dates. Historical activity lacks UTC interval endpoints."
        }

    val missingTreatment: String
        get() = if (unit == ViewingUnit.COUNT) missing else "Unavailable without eligible measurements"
}

enum class ViewingPeriod(val label: String) {
    TODAY("Today"),
    WEEK("Last 7 days"),
    MONTH("Last 30 days"),
    CALENDAR_MONTH("This month"),
    QUARTER("Last 90 days"),
    YEAR("This year"),
    ALL("All time"),
    CUSTOM("Custom"),
    ;

    fun range(today: LocalDate, zone: ZoneId, custom: ViewingDateRange?): ViewingDateRange? {
        val start = when (this) {
            TODAY -> today
            WEEK -> today.minusDays(6)
            MONTH -> today.minusDays(29)
            CALENDAR_MONTH -> today.withDayOfMonth(1)
            QUARTER -> today.minusDays(89)
            YEAR -> today.withDayOfYear(1)
            ALL -> return null
            CUSTOM -> return custom
        }
        return ViewingDateRange.fromLocalDates(start, today, zone)
    }
}

fun observedRatio(numerator: Long, denominator: Long, minimumSamples: Long = 1): Double? =
    if (denominator >= minimumSamples && denominator > 0) numerator.toDouble() / denominator else null

/** Middle sample; averages the middle pair for even counts. Null for an empty sample. */
fun median(samples: List<Long>): Long? {
    if (samples.isEmpty()) return null
    val sorted = samples.sorted()
    return (sorted[(sorted.size - 1) / 2] + sorted[sorted.size / 2]) / 2
}

class ViewingActivity(private val zone: ZoneId) {
    val days = sortedMapOf<LocalDate, Long>()
    val timedActiveDays = sortedMapOf<LocalDate, Long>()
    val hours = LongArray(24)
    val weekdays = LongArray(7)
    val hourByDay = Array(7) { LongArray(24) }

    fun addTimedWindow(startUtcMs: Long, endUtcMs: Long, range: ViewingDateRange) {
        var cursor = maxOf(startUtcMs, range.startUtcMs)
        val end = minOf(endUtcMs, range.endExclusiveUtcMs)
        while (cursor < end) {
            val day = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
            val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val next = minOf(midnight, end)
            timedActiveDays.merge(day, next - cursor, Long::plus)
            cursor = next
        }
    }

    fun addStart(startUtcMs: Long) {
        val time = Instant.ofEpochMilli(startUtcMs).atZone(zone)
        val date = time.toLocalDate()
        val weekday = time.dayOfWeek.ordinal
        days.merge(date, 1L, Long::plus)
        hours[time.hour]++
        weekdays[weekday]++
        hourByDay[weekday][time.hour]++
    }
}

enum class CoverageKind { WATCHED, REPLAYED, SEEKED, UNOBSERVED }

data class CoverageSpan(val startMs: Long, val endMs: Long, val visits: Int, val kind: CoverageKind)

/** Half-open media ranges. Observed playback takes precedence over forward seeks. */
fun editionCoverage(
    durationMs: Long?,
    intervals: List<WatchedInterval>,
    seeks: List<SeekObservation>,
): List<CoverageSpan> {
    val points = sortedMapOf<Long, Pair<Int, Int>>(0L to (0 to 0))
    val endBound = durationMs?.takeIf { it > 0 }
    endBound?.let { points[it] = 0 to 0 }

    fun add(startMs: Long, endMs: Long, watches: Int, skips: Int) {
        val start = startMs.coerceAtLeast(0)
        val end = endMs.coerceAtMost(endBound ?: Long.MAX_VALUE)
        if (end <= start) return
        points.merge(start, watches to skips) { a, b -> a.first + b.first to a.second + b.second }
        points.merge(end, -watches to -skips) { a, b -> a.first + b.first to a.second + b.second }
    }

    intervals.forEach { add(it.startMs, it.endMs, it.visitCount.coerceAtLeast(1), 0) }
    seeks.filter { it.direction == SeekDirection.FORWARD }.forEach { add(it.fromMs, it.toMs, 0, 1) }

    var previous = 0L
    var watches = 0
    var skips = 0
    return buildList {
        for ((position, change) in points) {
            val kind = when {
                watches > 1 -> CoverageKind.REPLAYED
                watches == 1 -> CoverageKind.WATCHED
                skips > 0 -> CoverageKind.SEEKED
                else -> CoverageKind.UNOBSERVED
            }
            if (position > previous) add(CoverageSpan(previous, position, watches, kind))
            watches += change.first
            skips += change.second
            previous = position
        }
    }
}
