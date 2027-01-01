package eu.kanade.tachiyomi.data.ytie.tracker

import kotlinx.serialization.Serializable

@Serializable
enum class TrackerMediaType {
    ANIME,
    MANGA,
}

@Serializable
enum class TrackerTasteStatus {
    CURRENT,
    COMPLETED,
    PAUSED,
    DROPPED,
    PLANNING,
    REPEATING,
}

@Serializable
data class TrackerTasteEntry(
    val trackerId: Long,
    val trackerName: String,
    val mediaType: TrackerMediaType,
    val remoteId: Long,
    val anilistId: Long? = null,
    val malId: Long? = null,
    val title: String,
    val status: TrackerTasteStatus,
    val normalizedScore: Double? = null,
    val progress: Int = 0,
    val totalUnits: Int = 0,
    val repeatCount: Int = 0,
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val studiosOrAuthors: List<String> = emptyList(),
    val format: String? = null,
    val updatedAtUtcMs: Long? = null,
    val releaseYear: Int? = null,
    val countryOfOrigin: String? = null,
)

@Serializable
data class TrackerTasteSnapshot(
    val syncedAtUtcMs: Long,
    val connectedTrackerIds: List<Long>,
    val animeEntries: List<TrackerTasteEntry>,
    val mangaEntries: List<TrackerTasteEntry>,
)
