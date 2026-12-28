package eu.kanade.tachiyomi.data.ytie

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import java.util.UUID

class YtiePreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun reading() = preferenceStore.getBoolean(Preference.appStateKey("ytie_reading"), true)
    fun transfer() = preferenceStore.getBoolean(Preference.appStateKey("ytie_transfer"), true)

    fun enabled(): Preference<Boolean> = preferenceStore.getBoolean("ytie_recording_enabled", true)

    /**
     * Raw event retention window in days.
     * 0 means retain indefinitely; defaults to 90 days while preserving aggregates & timelines.
     */
    fun rawEventRetentionDays(): Preference<Int> = preferenceStore.getInt("ytie_raw_event_retention_days", 90)

    /**
     * Privacy-first default: false. Resolved anime IDs are recorded instead of raw typed queries
     * unless the user explicitly enables query text retention.
     */
    fun storeSearchQueryText(): Preference<Boolean> = preferenceStore.getBoolean("ytie_store_search_query_text", false)

    fun legacyImportedVersion(): Preference<Int> = preferenceStore.getInt("ytie_legacy_imported_version", 0)

    fun lastRetentionPruneUtcMs(): Preference<Long> = preferenceStore.getLong("ytie_last_retention_prune_utc", 0L)

    fun useTrackerTaste(): Preference<Boolean> = preferenceStore.getBoolean("ytie_use_tracker_taste", true)

    fun lastTrackerTasteSyncUtcMs(): Preference<Long> = preferenceStore.getLong(
        "ytie_last_tracker_taste_sync_utc_ms",
        0L,
    )

    fun deviceId(): String {
        val pref = preferenceStore.getString("ytie_device_id", "")
        return pref.get().ifBlank {
            UUID.randomUUID().toString().also(pref::set)
        }
    }
}
