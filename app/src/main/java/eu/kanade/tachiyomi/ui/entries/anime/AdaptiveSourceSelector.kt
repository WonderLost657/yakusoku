package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import eu.kanade.tachiyomi.source.anime.isLocalOrStub
import eu.kanade.tachiyomi.ui.entries.AdaptiveSourceRanker
import tachiyomi.domain.ytie.model.SourceUsageStat

/**
 * Ranks installed eligible anime sources using deduplicated successful YTIE playback sessions
 * while keeping extension identity (pkgName) distinct from provider/language source identity.
 */
object AdaptiveSourceSelector {

    data class RankedSourceCandidate(
        val source: AnimeSource,
        val extensionName: String,
        val extensionPkgName: String,
        val directSessionCount: Long,
        val extensionSessionCount: Long,
        val lastLoadedUtcMs: Long,
    ) {
        val effectiveSessionCount: Long
            get() = if (directSessionCount > 0L) directSessionCount else extensionSessionCount
    }

    private fun List<AnimeExtension.Installed>.toEntries() = map { ext ->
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
        installedExtensions: List<AnimeExtension.Installed>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String> = emptySet(),
        showNsfwSource: Boolean = true,
    ): List<AnimeSource> {
        return AdaptiveSourceRanker.eligibleSources(
            installedExtensions = installedExtensions.toEntries(),
            disabledSources = disabledSources,
            enabledLanguages = enabledLanguages,
            showNsfwSource = showNsfwSource,
            supportsLibVersion = AnimeExtensionLoader::supportsLibraryVersion,
            isLocalOrStub = { it.isLocalOrStub() },
        ).distinctBy { it.id }
    }

    fun rankCandidates(
        installedExtensions: List<AnimeExtension.Installed>,
        usageStats: List<SourceUsageStat>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String> = emptySet(),
        showNsfwSource: Boolean = true,
        eligibleOverride: List<AnimeSource>? = null,
        fallbackLastUsedSourceId: Long? = null,
    ): List<RankedSourceCandidate> {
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
            supportsLibVersion = AnimeExtensionLoader::supportsLibraryVersion,
            sourceId = { it.id },
            sourceName = { it.name },
            sourceLang = { it.lang },
            fallbackLastUsedSourceId = fallbackLastUsedSourceId,
        ).map {
            RankedSourceCandidate(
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
