package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.extension.anime.model.AnimeExtension
import eu.kanade.tachiyomi.extension.anime.util.AnimeExtensionLoader
import eu.kanade.tachiyomi.source.anime.isLocalOrStub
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

    fun eligibleSources(
        installedExtensions: List<AnimeExtension.Installed>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String> = emptySet(),
        showNsfwSource: Boolean = true,
    ): List<AnimeSource> {
        val filterByLang = enabledLanguages.isNotEmpty() && "all" !in enabledLanguages
        return installedExtensions.flatMap { ext ->
            if (!AnimeExtensionLoader.supportsLibraryVersion(ext.libVersion)) {
                emptyList()
            } else if (!showNsfwSource && ext.isNsfw) {
                emptyList()
            } else {
                ext.sources.filter { source ->
                    source.id.toString() !in disabledSources &&
                        !source.isLocalOrStub() &&
                        (!filterByLang || source.lang in enabledLanguages)
                }
            }
        }.distinctBy { it.id }
    }

    fun rankCandidates(
        installedExtensions: List<AnimeExtension.Installed>,
        usageStats: List<SourceUsageStat>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String> = emptySet(),
        showNsfwSource: Boolean = true,
        eligibleOverride: List<AnimeSource>? = null,
    ): List<RankedSourceCandidate> {
        val validStats = usageStats.filter { it.sessionCount > 0L && it.sourceId != 0L && it.sourceId != -1L }
        if (validStats.isEmpty()) return emptyList()

        val eligible = eligibleOverride ?: eligibleSources(
            installedExtensions = installedExtensions,
            disabledSources = disabledSources,
            enabledLanguages = enabledLanguages,
            showNsfwSource = showNsfwSource,
        )
        if (eligible.isEmpty()) return emptyList()

        val eligibleById = eligible.associateBy { it.id }
        val statsBySourceId = validStats.associateBy { it.sourceId }

        val sourceToExt = HashMap<Long, AnimeExtension.Installed>()
        val extUsage = HashMap<String, Pair<Long, Long>>() // pkgName -> (sessionSum, maxLastLoadedUtc)
        val usedLanguages = HashSet<String>()

        for (ext in installedExtensions) {
            if (!AnimeExtensionLoader.supportsLibraryVersion(ext.libVersion)) continue
            if (!showNsfwSource && ext.isNsfw) continue
            var sessionSum = 0L
            var maxLastLoaded = 0L
            for (src in ext.sources) {
                sourceToExt[src.id] = ext
                val stat = statsBySourceId[src.id] ?: continue
                sessionSum += stat.sessionCount
                if (stat.lastLoadedUtcMs > maxLastLoaded) {
                    maxLastLoaded = stat.lastLoadedUtcMs
                }
                if (src.lang.isNotBlank()) {
                    usedLanguages += src.lang
                }
            }
            if (sessionSum > 0L) {
                extUsage[ext.pkgName] = sessionSum to maxLastLoaded
            }
        }

        // Identify extensions that already have at least one eligible directly-used source.
        val extHasEligibleDirectSource = HashSet<String>()
        for (src in eligible) {
            if ((statsBySourceId[src.id]?.sessionCount ?: 0L) > 0L) {
                sourceToExt[src.id]?.pkgName?.let { extHasEligibleDirectSource += it }
            }
        }

        val candidates = ArrayList<RankedSourceCandidate>()
        for (src in eligible) {
            val ext = sourceToExt[src.id]
            val pkgName = ext?.pkgName.orEmpty()
            val direct = statsBySourceId[src.id]
            val extStat = extUsage[pkgName]

            if (direct != null) {
                candidates += RankedSourceCandidate(
                    source = src,
                    extensionName = ext?.name ?: src.name,
                    extensionPkgName = pkgName,
                    directSessionCount = direct.sessionCount,
                    extensionSessionCount = extStat?.first ?: direct.sessionCount,
                    lastLoadedUtcMs = direct.lastLoadedUtcMs,
                )
            } else if (extStat != null && isLanguageCompatibleFallback(src, enabledLanguages, usedLanguages)) {
                candidates += RankedSourceCandidate(
                    source = src,
                    extensionName = ext?.name ?: src.name,
                    extensionPkgName = pkgName,
                    directSessionCount = 0L,
                    extensionSessionCount = extStat.first,
                    lastLoadedUtcMs = extStat.second,
                )
            }
        }

        return candidates.sortedWith { a, b ->
            // Directly-used sources sort ahead of 0-direct-usage siblings unless the sibling is
            // standing in for an extension whose own used source is disabled/incompatible.
            val aTierScore = if (a.directSessionCount > 0L) {
                a.directSessionCount
            } else if (a.extensionPkgName !in extHasEligibleDirectSource) {
                a.extensionSessionCount
            } else {
                0L
            }
            val bTierScore = if (b.directSessionCount > 0L) {
                b.directSessionCount
            } else if (b.extensionPkgName !in extHasEligibleDirectSource) {
                b.extensionSessionCount
            } else {
                0L
            }
            val scoreCmp = bTierScore.compareTo(aTierScore)
            if (scoreCmp != 0) return@sortedWith scoreCmp

            val extCmp = b.extensionSessionCount.compareTo(a.extensionSessionCount)
            if (extCmp != 0) return@sortedWith extCmp

            val timeCmp = b.lastLoadedUtcMs.compareTo(a.lastLoadedUtcMs)
            if (timeCmp != 0) return@sortedWith timeCmp

            val directCmp = b.directSessionCount.compareTo(a.directSessionCount)
            if (directCmp != 0) return@sortedWith directCmp

            a.source.id.compareTo(b.source.id)
        }
    }

    private fun isLanguageCompatibleFallback(
        source: AnimeSource,
        enabledLanguages: Set<String>,
        usedLanguages: Set<String>,
    ): Boolean {
        val filterByEnabled = enabledLanguages.isNotEmpty() && "all" !in enabledLanguages
        if (filterByEnabled && source.lang !in enabledLanguages) return false
        if (usedLanguages.isNotEmpty() && source.lang.isNotBlank() && source.lang !in usedLanguages) {
            // Do not blindly cross into an unused language when "all" is enabled unless no specific
            // language preference can be inferred.
            return false
        }
        return true
    }
}
