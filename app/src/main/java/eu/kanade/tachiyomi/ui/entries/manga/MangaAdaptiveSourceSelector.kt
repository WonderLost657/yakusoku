package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.extension.manga.model.MangaExtension
import eu.kanade.tachiyomi.extension.manga.util.MangaExtensionLoader
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.manga.isLocalOrStub
import eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker
import tachiyomi.domain.ytie.model.SourceUsageStat

/**
 * Ranks installed eligible manga sources using deduplicated qualifying YTIE reading sessions
 * while keeping extension identity (pkgName) distinct from provider/language source identity.
 */
object MangaAdaptiveSourceSelector {

    data class RankedMangaSourceCandidate(
        val source: MangaSource,
        val extensionName: String,
        val extensionPkgName: String,
        val directSessionCount: Long,
        val extensionSessionCount: Long,
        val lastLoadedUtcMs: Long,
    ) {
        val effectiveSessionCount: Long
            get() = if (directSessionCount > 0L) directSessionCount else extensionSessionCount
    }

    private fun List<MangaExtension.Installed>.toEntries() = map { ext ->
        AdaptiveSourceRanker.ExtensionEntry(
            pkgName = ext.pkgName,
            name = ext.name,
            libVersion = ext.libVersion,
            isNsfw = ext.isNsfw,
            sources = ext.sources.map { src ->
                AdaptiveSourceRanker.SourceEntry(src.id, src.name, src.lang, src)
            },
        )
    }

    fun eligibleSources(
        installedExtensions: List<MangaExtension.Installed>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String> = emptySet(),
        showNsfwSource: Boolean = true,
    ): List<MangaSource> {
        return AdaptiveSourceRanker.eligibleSources(
            installedExtensions = installedExtensions.toEntries(),
            disabledSources = disabledSources,
            enabledLanguages = enabledLanguages,
            showNsfwSource = showNsfwSource,
            supportsLibVersion = MangaExtensionLoader::supportsLibraryVersion,
            isLocalOrStub = { it.isLocalOrStub() },
        ).distinctBy { it.id }
    }

    fun rankCandidates(
        installedExtensions: List<MangaExtension.Installed>,
        usageStats: List<SourceUsageStat>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String> = emptySet(),
        showNsfwSource: Boolean = true,
        eligibleOverride: List<MangaSource>? = null,
        fallbackLastUsedSourceId: Long? = null,
    ): List<RankedMangaSourceCandidate> {
        val eligible = eligibleOverride ?: eligibleSources(
            installedExtensions = installedExtensions,
            disabledSources = disabledSources,
            enabledLanguages = enabledLanguages,
            showNsfwSource = showNsfwSource,
        )
        return AdaptiveSourceRanker.rankCandidates(
            installedExtensions = installedExtensions.toEntries(),
            usageStats = usageStats,
            eligibleSources = eligible,
            enabledLanguages = enabledLanguages,
            showNsfwSource = showNsfwSource,
            supportsLibVersion = MangaExtensionLoader::supportsLibraryVersion,
            sourceId = { it.id },
            sourceName = { it.name },
            sourceLang = { it.lang },
            fallbackLastUsedSourceId = fallbackLastUsedSourceId,
        ).map {
            RankedMangaSourceCandidate(
                source = it.source,
                extensionName = it.extensionName,
                extensionPkgName = it.extensionPkgName,
                directSessionCount = it.directSessionCount,
                extensionSessionCount = it.extensionSessionCount,
                lastLoadedUtcMs = it.lastLoadedUtcMs,
            )
        }
    }
}
