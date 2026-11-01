package eu.kanade.tachiyomi.data.sync

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AnimeLibrarySyncItem(
    @SerialName("anime_key") val animeKey: String,
    val status: String = "planned",
    @SerialName("is_favorite") val isFavorite: Boolean = false,
    @SerialName("personal_rating") val personalRating: Float? = null,
    val notes: String? = null,
    @SerialName("client_version") val clientVersion: Long = 1L,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("client_updated_at") val clientUpdatedAt: String? = null,
)

@Serializable
data class WatchProgressSyncItem(
    @SerialName("anime_key") val animeKey: String,
    @SerialName("episode_key") val episodeKey: String,
    @SerialName("progress_seconds") val progressSeconds: Double = 0.0,
    @SerialName("duration_seconds") val durationSeconds: Double? = null,
    val completed: Boolean = false,
    @SerialName("client_version") val clientVersion: Long = 1L,
    @SerialName("is_deleted") val isDeleted: Boolean = false,
    @SerialName("last_watched_at") val lastWatchedAt: String? = null,
)

@Serializable
data class UserPreferencesSyncItem(
    val theme: String? = null,
    @SerialName("preferred_language") val preferredLanguage: String? = null,
    @SerialName("preferred_audio") val preferredAudio: String? = null,
    val autoplay: Boolean? = null,
    @SerialName("client_version") val clientVersion: Long = 1L,
    @SerialName("client_updated_at") val clientUpdatedAt: String? = null,
)

@Serializable
data class SyncConflictItem(
    @SerialName("entity_type") val entityType: String,
    val key: String,
    val reason: String,
)

@Serializable
data class SyncPushRequest(
    @SerialName("device_id") val deviceId: String,
    @SerialName("sync_id") val syncId: String,
    @SerialName("device_name") val deviceName: String? = null,
    @SerialName("client_timestamp") val clientTimestamp: String,
    @SerialName("library_updates") val libraryUpdates: List<AnimeLibrarySyncItem> = emptyList(),
    @SerialName("progress_updates") val progressUpdates: List<WatchProgressSyncItem> = emptyList(),
    @SerialName("preference_updates") val preferenceUpdates: UserPreferencesSyncItem? = null,
)

@Serializable
data class SyncPushResponse(
    @SerialName("sync_id") val syncId: String,
    @SerialName("server_version") val serverVersion: Long,
    @SerialName("server_timestamp") val serverTimestamp: String,
    @SerialName("accepted_library_count") val acceptedLibraryCount: Int,
    @SerialName("accepted_progress_count") val acceptedProgressCount: Int,
    @SerialName("accepted_preferences") val acceptedPreferences: Boolean,
    val conflicts: List<SyncConflictItem> = emptyList(),
)

@Serializable
data class SyncPullResponse(
    @SerialName("server_version") val serverVersion: Long,
    @SerialName("server_timestamp") val serverTimestamp: String,
    @SerialName("has_more") val hasMore: Boolean,
    @SerialName("library_changes") val libraryChanges: List<AnimeLibrarySyncItem> = emptyList(),
    @SerialName("progress_changes") val progressChanges: List<WatchProgressSyncItem> = emptyList(),
    @SerialName("preference_changes") val preferenceChanges: UserPreferencesSyncItem? = null,
)

@Serializable
data class SyncStateResponse(
    @SerialName("user_id") val userId: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("server_version") val serverVersion: Long,
    @SerialName("last_synced_at") val lastSyncedAt: String? = null,
    @SerialName("total_library_items") val totalLibraryItems: Int = 0,
    @SerialName("total_progress_items") val totalProgressItems: Int = 0,
)
