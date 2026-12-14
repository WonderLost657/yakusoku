package eu.kanade.tachiyomi.source

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

interface ConfigurableSource : MangaSource {

    /**
     * Gets instance of [SharedPreferences] scoped to the specific source.
     *
     * @since extensions-lib 1.5
     */
    fun getSourcePreferences(): SharedPreferences =
        sourcePreferences(preferenceKey())

    fun setupPreferenceScreen(screen: PreferenceScreen)
}

fun ConfigurableSource.preferenceKey(): String = "manga_source_$id"

// TODO: use getSourcePreferences once all extensions are on ext-lib 1.5
fun ConfigurableSource.sourcePreferences(): SharedPreferences =
    sourcePreferences(preferenceKey())

// Keep backup keys portable. Resolve the active profile only at the storage boundary.
class MangaSourcePreferenceScope(private val slot: String) {
    fun file(key: String): String = "${slot}_$key"
}

fun sourcePreferences(key: String): SharedPreferences {
    val file = if (key.startsWith("manga_source_")) Injekt.get<MangaSourcePreferenceScope>().file(key) else key
    return Injekt.get<Application>().getSharedPreferences(file, Context.MODE_PRIVATE)
}
