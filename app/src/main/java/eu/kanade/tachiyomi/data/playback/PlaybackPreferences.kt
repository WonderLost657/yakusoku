package eu.kanade.tachiyomi.data.playback

import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore

class PlaybackPreferences(
    private val preferenceStore: PreferenceStore,
) {
    fun activePlaybackProvider(): Preference<String> =
        preferenceStore.getString("playback_active_provider", PlaybackManager.PROVIDER_DEFAULT)

    fun jellyfinServerUrl(): Preference<String> =
        preferenceStore.getString("playback_jellyfin_server_url", "")

    fun jellyfinUserId(): Preference<String> =
        preferenceStore.getString("playback_jellyfin_user_id", "")

    fun jellyfinUsername(): Preference<String> =
        preferenceStore.getString("playback_jellyfin_username", "")

    fun jellyfinDirectStream(): Preference<Boolean> =
        preferenceStore.getBoolean("playback_jellyfin_direct_stream", true)

    fun jellyfinManualMappings(): Preference<String> =
        preferenceStore.getString("playback_jellyfin_mappings", "{}")
}
