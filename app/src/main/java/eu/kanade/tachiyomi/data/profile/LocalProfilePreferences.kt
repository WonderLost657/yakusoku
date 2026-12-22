package eu.kanade.tachiyomi.data.profile

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

/**
 * Local-only profile identity preferences. Never requires a cloud account or sign-in.
 */
class LocalProfilePreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun profileName(): Preference<String> = preferenceStore.getString(KEY_PROFILE_NAME, DEFAULT_PROFILE_NAME)

    fun lastExportedAt(): Preference<Long> = preferenceStore.getLong(KEY_LAST_EXPORTED_AT, 0L)

    fun effectiveProfileName(): String = profileName().get().trim().ifBlank { DEFAULT_PROFILE_NAME }

    fun setProfileName(rawName: String) {
        val cleaned = rawName.trim().ifBlank { DEFAULT_PROFILE_NAME }.take(MAX_PROFILE_NAME_LENGTH)
        profileName().set(cleaned)
    }

    fun recordExport(epochMillis: Long = System.currentTimeMillis()) {
        lastExportedAt().set(epochMillis)
    }

    companion object {
        const val KEY_PROFILE_NAME = "local_profile_name"
        const val KEY_LAST_EXPORTED_AT = "local_profile_last_exported_at"
        const val DEFAULT_PROFILE_NAME = "Yakusoku Profile"
        const val MAX_PROFILE_NAME_LENGTH = 60
    }
}
