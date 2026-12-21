package eu.kanade.tachiyomi.ui.stats

import eu.kanade.presentation.more.stats.data.StatsData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.text.NumberFormat
import java.util.Locale

internal object StatsCalculator {

    private const val MS_PER_MINUTE = 60_000L
    private const val MINUTES_PER_HOUR = 60L
    private const val MINUTES_PER_DAY = 24L * 60L

    fun formatDuration(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalMinutes = millis / MS_PER_MINUTE
        if (totalMinutes == 0L) return "<1m"

        val days = totalMinutes / MINUTES_PER_DAY
        val hours = (totalMinutes % MINUTES_PER_DAY) / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR

        return when {
            days > 0 && hours > 0 -> "${days}d ${hours}h"
            days > 0 -> "${days}d"
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatCount(count: Int): String {
        return NumberFormat.getIntegerInstance(Locale.ENGLISH).format(count.coerceAtLeast(0))
    }

    fun formatMeanScore(meanScore: Double, trackedTitleCount: Int): String {
        return if (trackedTitleCount > 0 && !meanScore.isNaN() && meanScore > 0.0) {
            "%.2f".format(Locale.ENGLISH, meanScore)
        } else {
            "—"
        }
    }

    fun computeCompletion(completedCount: Int, totalCount: Int): Pair<Float, Int> {
        if (totalCount <= 0) return 0f to 0
        val clamped = completedCount.coerceIn(0, totalCount)
        val fraction = clamped.toFloat() / totalCount.toFloat()
        val percent = ((clamped.toDouble() / totalCount.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        return fraction to percent
    }

    fun computeBreakdown(
        completed: Int,
        inProgress: Int,
        notStarted: Int,
    ): ImmutableList<StatsData.BreakdownBucket> {
        val safeCompleted = completed.coerceAtLeast(0)
        val safeInProgress = inProgress.coerceAtLeast(0)
        val safeNotStarted = notStarted.coerceAtLeast(0)
        val total = safeCompleted + safeInProgress + safeNotStarted
        if (total == 0) return persistentListOf()

        return listOf(
            StatsData.BreakdownBucket(
                label = "Completed",
                count = safeCompleted,
                fraction = safeCompleted.toFloat() / total.toFloat(),
                kind = StatsData.BreakdownKind.COMPLETED,
            ),
            StatsData.BreakdownBucket(
                label = "In Progress",
                count = safeInProgress,
                fraction = safeInProgress.toFloat() / total.toFloat(),
                kind = StatsData.BreakdownKind.IN_PROGRESS,
            ),
            StatsData.BreakdownBucket(
                label = "Not Started",
                count = safeNotStarted,
                fraction = safeNotStarted.toFloat() / total.toFloat(),
                kind = StatsData.BreakdownKind.NOT_STARTED,
            ),
        ).toImmutableList()
    }

    fun computeTopGenres(
        genreLists: List<List<String>?>,
        limit: Int = 6,
    ): ImmutableList<StatsData.GenreStat> {
        if (genreLists.isEmpty() || limit <= 0) return persistentListOf()

        val displayNames = LinkedHashMap<String, String>()
        val counts = LinkedHashMap<String, Int>()

        for (genres in genreLists) {
            if (genres.isNullOrEmpty()) continue
            val seenInTitle = HashSet<String>()
            for (raw in genres) {
                val trimmed = raw.trim()
                if (trimmed.isEmpty()) continue
                val key = trimmed.lowercase(Locale.ENGLISH)
                if (!seenInTitle.add(key)) continue
                displayNames.putIfAbsent(key, trimmed)
                counts[key] = (counts[key] ?: 0) + 1
            }
        }

        if (counts.isEmpty()) return persistentListOf()

        val ranked = counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { displayNames[it.key] })
            .take(limit)

        val maxCount = ranked.first().value.toFloat().coerceAtLeast(1f)
        return ranked.map { (key, count) ->
            StatsData.GenreStat(
                name = displayNames.getValue(key),
                count = count,
                fraction = count.toFloat() / maxCount,
            )
        }.toImmutableList()
    }
}
