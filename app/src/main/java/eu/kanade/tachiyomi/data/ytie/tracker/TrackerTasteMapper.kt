package eu.kanade.tachiyomi.data.ytie.tracker

import tachiyomi.domain.tastefusion.model.ColdStartAnimeRecord
import kotlin.math.max
import kotlin.math.sqrt

data class TrackerExplicitSignals(
    val favoriteKeys: Set<String> = emptySet(),
    val likes: Set<String> = emptySet(),
    val dislikes: Set<String> = emptySet(),
)

data class TrackerExclusionSet(
    val anilistIds: Set<Long> = emptySet(),
    val malIds: Set<Long> = emptySet(),
    val normalizedTitles: Set<String> = emptySet(),
)

/**
 * Pure-JVM mapper calibrating and translating local [TrackerTasteEntry] snapshots
 * into YTIE cold-start records, explicit signals, and recommendation exclusions.
 */
object TrackerTasteMapper {

    const val MIN_RATED_FOR_CALIBRATION = 5
    const val ABSOLUTE_WEIGHT = 0.70
    const val RELATIVE_WEIGHT = 0.30
    const val MIN_STD_DEV = 12.0
    const val MAX_COMBINED_GENRES = 12

    const val FAVORITE_SCORE_THRESHOLD = 0.85
    const val LIKE_SCORE_THRESHOLD = 0.78
    const val DISLIKE_SCORE_THRESHOLD = 0.40

    private val NON_TITLE_CHARACTER = Regex("[^a-z0-9]")

    private val EXCLUDED_STATUSES = setOf(
        TrackerTasteStatus.COMPLETED,
        TrackerTasteStatus.CURRENT,
        TrackerTasteStatus.DROPPED,
        TrackerTasteStatus.REPEATING,
    )

    fun canonicalAnimeKey(entry: TrackerTasteEntry): String = when {
        entry.anilistId != null && entry.anilistId > 0L -> "anilist:${entry.anilistId}"
        entry.malId != null && entry.malId > 0L -> "mal:${entry.malId}"
        else -> "tracker:${entry.trackerId}:${entry.remoteId}"
    }

    fun canonicalMangaKey(entry: TrackerTasteEntry): String = when {
        entry.anilistId != null && entry.anilistId > 0L -> "anilist_manga:${entry.anilistId}"
        entry.malId != null && entry.malId > 0L -> "mal_manga:${entry.malId}"
        else -> "tracker_manga:${entry.trackerId}:${entry.remoteId}"
    }

    fun canonicalKey(entry: TrackerTasteEntry): String = when (entry.mediaType) {
        TrackerMediaType.ANIME -> canonicalAnimeKey(entry)
        TrackerMediaType.MANGA -> canonicalMangaKey(entry)
    }

    fun normalizeTitle(title: String): String =
        title.lowercase().trim().replace(NON_TITLE_CHARACTER, "")

    /**
     * Computes a normalized `0.0..1.0` rating per entry key.
     * Uses raw `score / 100.0` when fewer than 5 rated entries exist; otherwise blends
     * absolute score (70%) with user-relative centered score (30%), clamped to `0.0..1.0`.
     */
    fun calibrateScores(
        entries: List<TrackerTasteEntry>,
        keyOf: (TrackerTasteEntry) -> String = ::canonicalKey,
    ): Map<String, Double> {
        val rated = entries.mapNotNull { entry ->
            val score = entry.normalizedScore
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.coerceIn(0.0, 100.0)
                ?: return@mapNotNull null
            keyOf(entry) to score
        }
        if (rated.isEmpty()) return emptyMap()

        if (rated.size < MIN_RATED_FOR_CALIBRATION) {
            return rated.associate { (key, score) -> key to (score / 100.0).coerceIn(0.0, 1.0) }
        }

        val mean = rated.sumOf { it.second } / rated.size
        val variance = rated.sumOf { (_, score) ->
            val diff = score - mean
            diff * diff
        } /
            rated.size
        val stdDev = sqrt(variance)
        val denominator = 2.0 * max(stdDev, MIN_STD_DEV)

        return rated.associate { (key, score) ->
            val absolute = score / 100.0
            val relative = 0.5 + (score - mean) / denominator
            key to (ABSOLUTE_WEIGHT * absolute + RELATIVE_WEIGHT * relative).coerceIn(0.0, 1.0)
        }
    }

    fun toAnimeColdStartRecords(entries: List<TrackerTasteEntry>): List<ColdStartAnimeRecord> =
        toColdStartRecords(entries, ::canonicalAnimeKey)

    fun toMangaColdStartRecords(entries: List<TrackerTasteEntry>): List<ColdStartAnimeRecord> =
        toColdStartRecords(entries, ::canonicalMangaKey)

    private fun toColdStartRecords(
        entries: List<TrackerTasteEntry>,
        keyOf: (TrackerTasteEntry) -> String,
    ): List<ColdStartAnimeRecord> {
        if (entries.isEmpty()) return emptyList()
        val calibrated = calibrateScores(entries, keyOf)
        return entries.map { entry ->
            val key = keyOf(entry)
            val score = calibrated[key]
            val isUnratedPlanning = entry.status == TrackerTasteStatus.PLANNING && score == null
            val combinedGenres = (entry.genres + entry.tags)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .take(MAX_COMBINED_GENRES)
            val isRepeating = entry.status == TrackerTasteStatus.REPEATING
            val isCompleted = entry.status == TrackerTasteStatus.COMPLETED || isRepeating
            val isDropped = entry.status == TrackerTasteStatus.DROPPED
            val isFavorite = isRepeating || (score != null && score >= FAVORITE_SCORE_THRESHOLD)

            ColdStartAnimeRecord(
                canonicalAnimeKey = key,
                genres = combinedGenres,
                format = entry.format?.trim()?.takeIf { it.isNotBlank() },
                isFavorite = isFavorite,
                isCompleted = isCompleted,
                isDropped = isDropped,
                explicitRatingNormalized = score,
                seenEpisodesCount = if (isUnratedPlanning) 0 else entry.progress.coerceAtLeast(0),
                observedAtUtcMs = entry.updatedAtUtcMs,
            )
        }
    }

    fun extractExplicitSignals(
        entries: List<TrackerTasteEntry>,
        keyOf: (TrackerTasteEntry) -> String,
    ): TrackerExplicitSignals {
        if (entries.isEmpty()) return TrackerExplicitSignals()
        val calibrated = calibrateScores(entries, keyOf)
        val favoriteKeys = mutableSetOf<String>()
        val likes = mutableSetOf<String>()
        val dislikes = mutableSetOf<String>()

        for (entry in entries) {
            val key = keyOf(entry)
            val score = calibrated[key]
            val isRepeating = entry.status == TrackerTasteStatus.REPEATING
            val isDropped = entry.status == TrackerTasteStatus.DROPPED

            if (isRepeating || (score != null && score >= FAVORITE_SCORE_THRESHOLD)) {
                favoriteKeys += key
            }
            if (isRepeating || (score != null && score >= LIKE_SCORE_THRESHOLD)) {
                likes += key
            }
            if (isDropped || (score != null && score <= DISLIKE_SCORE_THRESHOLD)) {
                dislikes += key
            }
        }

        return TrackerExplicitSignals(
            favoriteKeys = favoriteKeys,
            likes = likes,
            dislikes = dislikes,
        )
    }

    /**
     * Collects IDs and normalized titles for `COMPLETED`, `CURRENT`, `DROPPED`, and `REPEATING`
     * entries only; intentionally keeps `PLANNING` and `PAUSED` eligible for recommendation.
     */
    fun buildExclusionSet(entries: List<TrackerTasteEntry>): TrackerExclusionSet {
        if (entries.isEmpty()) return TrackerExclusionSet()
        val anilistIds = mutableSetOf<Long>()
        val malIds = mutableSetOf<Long>()
        val normalizedTitles = mutableSetOf<String>()

        for (entry in entries) {
            if (entry.status !in EXCLUDED_STATUSES) continue
            entry.anilistId?.takeIf { it > 0L }?.let(anilistIds::add)
            entry.malId?.takeIf { it > 0L }?.let(malIds::add)
            normalizeTitle(entry.title).takeIf { it.isNotEmpty() }?.let(normalizedTitles::add)
        }

        return TrackerExclusionSet(
            anilistIds = anilistIds,
            malIds = malIds,
            normalizedTitles = normalizedTitles,
        )
    }
}
