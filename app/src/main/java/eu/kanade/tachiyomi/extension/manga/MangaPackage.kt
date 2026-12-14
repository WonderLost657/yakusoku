package eu.kanade.tachiyomi.extension.manga

import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.online.HttpSource

internal const val FIXTURE = "org.yakusoku.fixture.manga"
internal const val ENTRY = "$FIXTURE.Catalogue"
internal const val FIXTURE_ID = 77992001503001L

internal data class MangaPackage(
    val name: String,
    val version: String,
    val code: Long,
    val signer: String?,
    val updated: Long,
    val enabled: Boolean,
    val feature: Boolean,
    val entry: String?,
    val restriction: Any?,
) {
    val identity get() = "$name:$code:$signer:$updated"

    fun problem(debug: Boolean, hostSigner: String?): String? = when {
        !debug || name != FIXTURE -> "No approved provider"
        signer == null || signer != hostSigner -> "Unknown or changed signing certificate"
        !enabled -> "Disabled by Android"
        !feature || entry != ENTRY || restriction != 0 -> "Invalid or restricted extension metadata"
        code <= 0 || version != "1.5.$code" -> "Requires Yakusoku manga API 1.5"
        else -> null
    }
}

internal fun validateSources(sources: List<MangaSource>): List<HttpSource> {
    require(sources.size == 1)
    return sources.map {
        require(it is HttpSource && it.id == FIXTURE_ID && it.lang == "en" && it.name.isNotBlank())
        it
    }
}
