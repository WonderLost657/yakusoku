package eu.kanade.domain.source.service

import eu.kanade.domain.source.interactor.SetMigrateSorting
import eu.kanade.tachiyomi.util.system.LocaleHelper
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.domain.library.model.LibraryDisplayMode

class SourcePreferences(
    private val preferenceStore: PreferenceStore,
) {

    // Common options

    fun sourceDisplayMode() = preferenceStore.getObject(
        "pref_display_mode_catalogue",
        LibraryDisplayMode.default,
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    fun mangaSourceDisplayMode() = preferenceStore.getObject(
        "pref_display_mode_manga_catalogue",
        LibraryDisplayMode.default,
        LibraryDisplayMode.Serializer::serialize,
        LibraryDisplayMode.Serializer::deserialize,
    )

    fun mangaSearchFilterState() = preferenceStore.getBoolean(Preference.appStateKey("manga_has_results"), false)

    fun mangaApprovals() = preferenceStore.getStringSet(Preference.appStateKey("manga_apk_approvals"), emptySet())

    fun approvedMangaRepos() = preferenceStore.getStringSet(Preference.appStateKey("approved_manga_repos"), emptySet())

    fun disabledMangaExtensions() = preferenceStore.getStringSet("disabled_manga_extensions", emptySet())

    fun mangaLanguages() = preferenceStore.getStringSet("manga_languages", LocaleHelper.getDefaultEnabledLanguages())

    fun enabledLanguages() = preferenceStore.getStringSet(
        "source_languages",
        LocaleHelper.getDefaultEnabledLanguages(),
    )

    fun showNsfwSource() = preferenceStore.getBoolean("show_nsfw_source", true)

    fun migrationSortingMode() = preferenceStore.getEnum(
        "pref_migration_sorting",
        SetMigrateSorting.Mode.ALPHABETICAL,
    )

    fun migrationSortingDirection() = preferenceStore.getEnum(
        "pref_migration_direction",
        SetMigrateSorting.Direction.ASCENDING,
    )

    fun animeExtensionRepos() = preferenceStore.getStringSet("anime_extension_repos", emptySet())

    fun mangaExtensionRepos() = preferenceStore.getStringSet("extension_repos", emptySet())

    fun trustedExtensions() = preferenceStore.getStringSet(
        Preference.appStateKey("trusted_extensions"),
        emptySet(),
    )

    fun globalSearchFilterState() = preferenceStore.getBoolean(
        Preference.appStateKey("has_filters_toggle_state"),
        false,
    )

    // Mixture Sources

    fun disabledAnimeSources() = preferenceStore.getStringSet("hidden_anime_catalogues", emptySet())
    fun disabledMangaSources() = preferenceStore.getStringSet("hidden_catalogues", emptySet())

    fun incognitoAnimeExtensions() = preferenceStore.getStringSet("incognito_anime_extensions", emptySet())
    fun incognitoMangaExtensions() = preferenceStore.getStringSet("incognito_manga_extensions", emptySet())

    fun pinnedAnimeSources() = preferenceStore.getStringSet("pinned_anime_catalogues", emptySet())
    fun pinnedMangaSources() = preferenceStore.getStringSet("pinned_catalogues", emptySet())

    fun lastUsedAnimeSource() = preferenceStore.getLong(
        Preference.appStateKey("last_anime_catalogue_source"),
        -1,
    )
    fun lastUsedMangaSource() = preferenceStore.getLong(
        Preference.appStateKey("last_catalogue_source"),
        -1,
    )

    fun animeSourceSelectionStats() = preferenceStore.getString(
        Preference.appStateKey("anime_source_selection_stats"),
        "{}",
    )

    fun mangaSourceSelectionStats() = preferenceStore.getString(
        Preference.appStateKey("manga_source_selection_stats"),
        "{}",
    )

    fun getAnimeSourceSelectionStats(): Map<Long, Pair<Long, Long>> =
        decodeSelectionStats(animeSourceSelectionStats().get())

    fun getMangaSourceSelectionStats(): Map<Long, Pair<Long, Long>> =
        decodeSelectionStats(mangaSourceSelectionStats().get())

    fun recordAnimeSourceSelection(sourceId: Long, nowUtcMs: Long = System.currentTimeMillis()) {
        incrementSelectionStat(animeSourceSelectionStats(), sourceId, nowUtcMs)
    }

    fun recordMangaSourceSelection(sourceId: Long, nowUtcMs: Long = System.currentTimeMillis()) {
        incrementSelectionStat(mangaSourceSelectionStats(), sourceId, nowUtcMs)
    }

    fun clearSourceSelectionStats() {
        animeSourceSelectionStats().delete()
        mangaSourceSelectionStats().delete()
    }

    fun animeExtensionUpdatesCount() = preferenceStore.getInt("animeext_updates_count", 0)
    fun mangaExtensionUpdatesCount() = preferenceStore.getInt("ext_updates_count", 0)

    fun hideInAnimeLibraryItems() = preferenceStore.getBoolean(
        "browse_hide_in_anime_library_items",
        false,
    )

    fun hideInMangaLibraryItems() = preferenceStore.getBoolean(
        "browse_hide_in_library_items",
        false,
    )

    fun autoSelectPreferredAnimeSource() = preferenceStore.getBoolean(
        "auto_select_preferred_anime_source",
        true,
    )

    fun autoSelectPreferredMangaSource() = preferenceStore.getBoolean(
        "auto_select_preferred_manga_source",
        true,
    )

    fun savedMangaCatalogue() = preferenceStore.getStringSet("saved_manga_catalogue", emptySet())

    fun catalogueMangaSource(id: Int) = preferenceStore.getLong(
        Preference.appStateKey("catalogue_manga_source_$id"),
        -1L,
    )

    fun catalogueMangaProviderUrl(id: Int, sourceId: Long) = preferenceStore.getString(
        Preference.appStateKey("catalogue_manga_url_${id}_$sourceId"),
        "",
    )

    fun mangaSelectedSourceId(mangaId: Long) = preferenceStore.getLong(
        Preference.appStateKey("manga_selected_source_$mangaId"),
        -1L,
    )

    fun mangaProviderUrl(mangaId: Long, sourceId: Long) = preferenceStore.getString(
        Preference.appStateKey("manga_provider_url_${mangaId}_$sourceId"),
        "",
    )

    // SY -->

    // fun enableSourceBlacklist() = preferenceStore.getBoolean("eh_enable_source_blacklist", true)

    // fun sourcesTabCategories() = preferenceStore.getStringSet("sources_tab_categories", mutableSetOf())

    // fun sourcesTabCategoriesFilter() = preferenceStore.getBoolean("sources_tab_categories_filter", false)

    // fun sourcesTabSourcesInCategories() = preferenceStore.getStringSet("sources_tab_source_categories", mutableSetOf())

    fun dataSaver() = preferenceStore.getEnum("data_saver", DataSaver.NONE)

    fun dataSaverIgnoreJpeg() = preferenceStore.getBoolean("ignore_jpeg", false)

    fun dataSaverIgnoreGif() = preferenceStore.getBoolean("ignore_gif", true)

    fun dataSaverImageQuality() = preferenceStore.getInt("data_saver_image_quality", 80)

    fun dataSaverImageFormatJpeg() = preferenceStore.getBoolean(
        "data_saver_image_format_jpeg",
        false,
    )

    fun dataSaverServer() = preferenceStore.getString("data_saver_server", "")

    fun dataSaverColorBW() = preferenceStore.getBoolean("data_saver_color_bw", false)

    fun dataSaverExcludedSources() = preferenceStore.getStringSet("data_saver_excluded", emptySet())

    fun dataSaverDownloader() = preferenceStore.getBoolean("data_saver_downloader", true)

    enum class DataSaver {
        NONE,
        BANDWIDTH_HERO,
        WSRV_NL,
        RESMUSH_IT,
    }
    // SY <--

    companion object {
        const val MAX_SOURCE_SELECTION_STATS = 64

        fun decodeSelectionStats(raw: String): Map<Long, Pair<Long, Long>> {
            if (raw.isBlank() || raw == "{}") return emptyMap()
            return runCatching {
                Json.parseToJsonElement(raw).jsonObject.entries.mapNotNull { (key, value) ->
                    val id = key.toLongOrNull()?.takeIf { it != 0L && it != -1L } ?: return@mapNotNull null
                    val arr = value.jsonArray
                    val count = arr.getOrNull(0)?.let { (it as? JsonPrimitive)?.longOrNull } ?: return@mapNotNull null
                    val lastUsed = arr.getOrNull(1)?.let { (it as? JsonPrimitive)?.longOrNull } ?: 0L
                    if (count <= 0L) null else id to (count to lastUsed)
                }.toMap()
            }.getOrDefault(emptyMap())
        }

        fun encodeSelectionStats(stats: Map<Long, Pair<Long, Long>>): String {
            val capped = stats.entries
                .filter { (id, v) -> id != 0L && id != -1L && v.first > 0L }
                .sortedWith(
                    compareByDescending<Map.Entry<Long, Pair<Long, Long>>> { it.value.first }
                        .thenByDescending { it.value.second }
                        .thenBy { it.key },
                )
                .take(MAX_SOURCE_SELECTION_STATS)
            val obj = JsonObject(
                capped.associate { (id, pair) ->
                    id.toString() to JsonArray(
                        listOf(JsonPrimitive(pair.first), JsonPrimitive(pair.second)),
                    )
                },
            )
            return obj.toString()
        }

        private fun incrementSelectionStat(
            pref: Preference<String>,
            sourceId: Long,
            nowUtcMs: Long,
        ) {
            if (sourceId == 0L || sourceId == -1L) return
            val updated = decodeSelectionStats(pref.get()).toMutableMap()
            val prev = updated[sourceId]
            val nextCount = (prev?.first ?: 0L) + 1L
            val nextTime = maxOf(prev?.second ?: 0L, nowUtcMs)
            updated[sourceId] = nextCount to nextTime
            pref.set(encodeSelectionStats(updated))
        }
    }
}
