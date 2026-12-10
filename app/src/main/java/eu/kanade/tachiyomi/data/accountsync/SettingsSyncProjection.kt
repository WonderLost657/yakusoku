package eu.kanade.tachiyomi.data.accountsync

import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import tachiyomi.core.common.preference.AndroidPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.mi.data.AnimeDatabase
import java.io.IOException

internal class SettingsSyncProjection(
    private val store: PreferenceStore,
    ui: UiPreferences,
    player: PlayerPreferences,
    audio: AudioPreferences,
    subtitles: SubtitlePreferences,
    recommendation: RecommendationPreferences,
    ytie: YtiePreferences,
) {
    private class Field(
        val key: String,
        val preference: Preference<*>,
        val parse: (JsonPrimitive) -> Any?,
    )

    private val fields = listOf(
        enumField("theme_mode", ui.themeMode()),
        textField("preferred_audio", audio.preferredAudioLanguages()),
        textField("preferred_subtitles", subtitles.preferredSubLanguages()),
        enumField("stream_language", player.preferredStreamLanguage()),
        enumField("stream_quality", player.preferredStreamQuality()),
        booleanField("remember_stream_selection", player.rememberStreamSelection()),
        booleanField("autoplay", player.autoplayEnabled()),
        floatField("player_speed", player.playerSpeed(), 0.25f..5f),
        floatField("completion_threshold", player.progressPreference(), 0f..1f),
        floatField(
            "recommendation_diversity",
            recommendation.diversityLambda(),
            RecommendationPreferences.MIN_DIVERSITY_LAMBDA..RecommendationPreferences.MAX_DIVERSITY_LAMBDA,
        ),
        enumField("recommendation_engine", recommendation.tasteRankEngineMode(), setOf(TasteRankEngineMode.TASTERANK_LEARNED)),
        enumField("unknown_language_policy", recommendation.unknownLanguagePolicy()),
        booleanField("show_personalized_reasons", recommendation.showPersonalizedReasons()),
        booleanField("recording_enabled", ytie.enabled()),
        Field("retention_days", ytie.rawEventRetentionDays()) { it.takeUnless(JsonPrimitive::isString)?.intOrNull?.takeIf { days -> days in 0..3650 } },
    ).associateBy(Field::key)

    fun changes(): Flow<Unit> = merge(*fields.values.map { it.preference.changes().map {} }.toTypedArray())

    fun capture(db: AnimeDatabase, stage: (SyncRecord) -> Unit) {
        for (field in fields.values) {
            val setting = field.preference
            val value = setting.get()
            val primitive = when (value) {
                is String -> JsonPrimitive(value)
                is Boolean -> JsonPrimitive(value)
                is Number -> JsonPrimitive(value)
                is Enum<*> -> JsonPrimitive(value.name)
                else -> continue
            }
            val entity = SyncEntity.SETTING
            if (setting.isSet() && field.parse(primitive) != null) {
                stage(SyncRecord(entity, field.key, payload = buildJsonObject { put("value", primitive) }))
            } else if (!setting.isSet() && db.account_syncQueries.baseline(entity.wire, field.key).executeAsOneOrNull()?.fingerprint?.isNotEmpty() == true) {
                stage(SyncRecord(entity, field.key, intent = "delete"))
            }
        }
    }

    fun apply(change: SyncChange): Boolean {
        val field = fields[change.key] ?: return false
        val payload = change.payload
        val value = if (payload == null) null else field.parse(payload["value"] as? JsonPrimitive ?: return false) ?: return false
        persist(field, value)
        return true
    }

    fun erase(db: AnimeDatabase) {
        for (field in fields.values) {
            if (db.account_syncQueries.baseline(SyncEntity.SETTING.wire, field.key).executeAsOneOrNull() != null) persist(field, null)
        }
    }

    private fun persist(field: Field, value: Any?) {
        val preferences = store as? AndroidPreferenceStore ?: throw AccountSyncProtocolException("Portable settings storage unavailable")
        if (!preferences.persistRestoredValue(field.preference.key(), value)) throw IOException("Could not persist restored setting")
    }

    private fun booleanField(key: String, pref: Preference<Boolean>) =
        Field(key, pref) { it.takeUnless(JsonPrimitive::isString)?.booleanOrNull }

    private fun floatField(key: String, pref: Preference<Float>, range: ClosedFloatingPointRange<Float>) =
        Field(key, pref) { it.takeUnless(JsonPrimitive::isString)?.floatOrNull?.takeIf { value -> value in range } }

    private fun textField(key: String, pref: Preference<String>) = Field(key, pref) {
        it.takeIf(JsonPrimitive::isString)?.content?.takeIf { value ->
            value.isNotBlank() && value.length <= 128 &&
                value.all { char -> char.isLetterOrDigit() || char in " ,_-" }
        }
    }

    private inline fun <reified T : Enum<T>> enumField(key: String, pref: Preference<T>, excluded: Set<T> = emptySet()): Field {
        val names = enumValues<T>().filterNot { it in excluded }.map { it.name }.toSet()
        return Field(key, pref) { it.takeIf(JsonPrimitive::isString)?.content?.takeIf(names::contains) }
    }
}
