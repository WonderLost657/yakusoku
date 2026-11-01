package eu.kanade.domain.sync

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import java.util.UUID

class SyncPreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun deviceId(): Preference<String> = preferenceStore.getString("sync_device_id", "")

    fun lastSyncVersion(): Preference<Long> = preferenceStore.getLong("sync_last_version", 0L)

    fun lastSyncTimestamp(): Preference<Long> = preferenceStore.getLong("sync_last_timestamp", 0L)

    fun isSyncEnabled(): Preference<Boolean> = preferenceStore.getBoolean("sync_is_enabled", true)

    fun lastSyncStatus(): Preference<String> = preferenceStore.getString("sync_last_status", "IDLE")

    fun lastSyncError(): Preference<String> = preferenceStore.getString("sync_last_error", "")

    fun getOrCreateDeviceId(): String {
        val pref = deviceId()
        val current = pref.get()
        if (current.isNotBlank()) return current
        val newId = UUID.randomUUID().toString()
        pref.set(newId)
        return newId
    }

    fun clear() {
        lastSyncVersion().delete()
        lastSyncTimestamp().delete()
        lastSyncStatus().delete()
        lastSyncError().delete()
    }
}
