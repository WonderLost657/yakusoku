package eu.kanade.domain.base

import android.content.Context
import android.content.pm.PackageManager
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.util.system.GLUtil
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.MR

class BasePreferences(
    val context: Context,
    private val preferenceStore: PreferenceStore,
) {

    fun downloadedOnly() = preferenceStore.getBoolean(
        Preference.appStateKey("pref_downloaded_only"),
        false,
    )

    fun incognitoMode() = preferenceStore.getBoolean(Preference.appStateKey("incognito_mode"), false)

    fun extensionInstaller() = ExtensionInstallerPreference(context, preferenceStore)

    fun deviceHasPip() = context.packageManager.hasSystemFeature(
        PackageManager.FEATURE_PICTURE_IN_PICTURE,
    )

    fun shownOnboardingFlow() = preferenceStore.getBoolean(Preference.appStateKey("onboarding_complete"), false)

    fun onboardingState() = preferenceStore.getInt(Preference.appStateKey("onboarding_state"), 0)

    fun accountInvitationSeen() = preferenceStore.getBoolean(Preference.appStateKey("account_invitation_seen"), false)

    fun autoCheckAppUpdates() = preferenceStore.getBoolean("pref_auto_check_app_updates", true)

    enum class ExtensionInstaller(val titleRes: StringResource, val requiresSystemPermission: Boolean) {
        LEGACY(MR.strings.ext_installer_legacy, true),
        PACKAGEINSTALLER(MR.strings.ext_installer_packageinstaller, true),
        SHIZUKU(MR.strings.ext_installer_shizuku, false),
        PRIVATE(MR.strings.ext_installer_private, false),
    }

    fun displayProfile() = preferenceStore.getString("pref_display_profile_key", "")

    fun hardwareBitmapThreshold() = preferenceStore.getInt("pref_hardware_bitmap_threshold", GLUtil.SAFE_TEXTURE_LIMIT)

    fun alwaysDecodeLongStripWithSSIV() = preferenceStore.getBoolean("pref_always_decode_long_strip_with_ssiv", false)

    fun dismissedContinueWatching(): Preference<String> = preferenceStore.getString(
        Preference.appStateKey("dismissed_continue_watching"),
        "{}",
    )

    fun dismissedContinueReading(): Preference<String> = preferenceStore.getString(
        Preference.appStateKey("dismissed_continue_reading"),
        "{}",
    )

    companion object {
        const val MAX_DISMISSED_CONTINUE_ENTRIES = 200

        fun decodeDismissedTimestamps(raw: String): Map<Long, Long> {
            if (raw.isBlank() || raw == "{}") return emptyMap()
            return runCatching {
                Json.parseToJsonElement(raw).jsonObject.entries.mapNotNull { (key, value) ->
                    val id = key.toLongOrNull() ?: return@mapNotNull null
                    val ts = (value as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
                    if (ts < 0L) null else id to ts
                }.toMap()
            }.getOrDefault(emptyMap())
        }

        fun encodeDismissedTimestamps(map: Map<Long, Long>): String {
            val capped = map.entries
                .filter { it.value >= 0L }
                .sortedWith(
                    compareByDescending<Map.Entry<Long, Long>> { it.value }
                        .thenBy { it.key },
                )
                .take(MAX_DISMISSED_CONTINUE_ENTRIES)
            return JsonObject(
                capped.associate { (id, ts) -> id.toString() to JsonPrimitive(ts) },
            ).toString()
        }

        fun recordDismissedTimestamp(pref: Preference<String>, id: Long, dismissedAtUtcMs: Long) {
            val updated = decodeDismissedTimestamps(pref.get()).toMutableMap()
            val prev = updated[id] ?: -1L
            updated[id] = maxOf(prev, dismissedAtUtcMs.coerceAtLeast(0L))
            pref.set(encodeDismissedTimestamps(updated))
        }
    }
}
