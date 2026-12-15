package eu.kanade.tachiyomi.ui.entries

import tachiyomi.domain.ytie.model.SourceUsageStat

/**
 * Media-independent source-ranking engine backed by deduplicated successful YTIE usage stats.
 * Keeps extension package identity distinct from individual provider/language source IDs.
 */
internal object AdaptiveSourceRanker {

    data class SourceEntry<S>(
        val id: Long,
        val name: String,
        val lang: String,
        val source: S,
    )

    data class ExtensionEntry<S>(
        val pkgName: String,
        val name: String,
        val libVersion: Double,
        val isNsfw: Boolean,
        val sources: List<SourceEntry<S>>,
    )

    data class RankedCandidate<S>(
        val source: S,
        val extensionName: String,
        val extensionPkgName: String,
        val directSessionCount: Long,
        val extensionSessionCount: Long,
        val lastLoadedUtcMs: Long,
    )

    fun <S> eligibleSources(
        installedExtensions: List<ExtensionEntry<S>>,
        disabledSources: Set<String>,
        enabledLanguages: Set<String>,
        showNsfwSource: Boolean,
        supportsLibVersion: (Double) -> Boolean,
        isLocalOrStub: (S) -> Boolean,
    ): List<S> {
        val filterByLang = enabledLanguages.isNotEmpty() && "all" !in enabledLanguages
        return installedExtensions.flatMap { ext ->
            if (!supportsLibVersion(ext.libVersion)) {
                emptyList()
            } else if (!showNsfwSource && ext.isNsfw) {
                emptyList()
            } else {
                ext.sources.filter { entry ->
                    entry.id.toString() !in disabledSources &&
                        !isLocalOrStub(entry.source) &&
                        (!filterByLang || entry.lang in enabledLanguages)
                }.map { it.source }
            }
        }
    }

    fun <S> rankCandidates(
        installedExtensions: List<ExtensionEntry<S>>,
        usageStats: List<SourceUsageStat>,
        eligibleSources: List<S>,
        enabledLanguages: Set<String>,
        showNsfwSource: Boolean,
        supportsLibVersion: (Double) -> Boolean,
        sourceId: (S) -> Long,
        sourceName: (S) -> String,
        sourceLang: (S) -> String,
    ): List<RankedCandidate<S>> {
        val validStats = usageStats.filter { it.sessionCount > 0L && it.sourceId != 0L && it.sourceId != -1L }
        if (validStats.isEmpty() || eligibleSources.isEmpty()) return emptyList()

        val statsBySourceId = validStats.associateBy { it.sourceId }
        val sourceToExt = HashMap<Long, ExtensionEntry<S>>()
        val extUsage = HashMap<String, Pair<Long, Long>>()
        val usedLanguages = HashSet<String>()

        for (ext in installedExtensions) {
            if (!supportsLibVersion(ext.libVersion)) continue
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

        val extHasEligibleDirectSource = HashSet<String>()
        for (src in eligibleSources) {
            val id = sourceId(src)
            if ((statsBySourceId[id]?.sessionCount ?: 0L) > 0L) {
                sourceToExt[id]?.pkgName?.let { extHasEligibleDirectSource += it }
            }
        }

        val candidates = ArrayList<RankedCandidate<S>>()
        for (src in eligibleSources) {
            val id = sourceId(src)
            val ext = sourceToExt[id]
            val pkgName = ext?.pkgName.orEmpty()
            val direct = statsBySourceId[id]
            val extStat = extUsage[pkgName]

            if (direct != null) {
                candidates += RankedCandidate(
                    source = src,
                    extensionName = ext?.name ?: sourceName(src),
                    extensionPkgName = pkgName,
                    directSessionCount = direct.sessionCount,
                    extensionSessionCount = extStat?.first ?: direct.sessionCount,
                    lastLoadedUtcMs = direct.lastLoadedUtcMs,
                )
            } else if (
                extStat != null &&
                isLanguageCompatibleFallback(sourceLang(src), enabledLanguages, usedLanguages)
            ) {
                candidates += RankedCandidate(
                    source = src,
                    extensionName = ext?.name ?: sourceName(src),
                    extensionPkgName = pkgName,
                    directSessionCount = 0L,
                    extensionSessionCount = extStat.first,
                    lastLoadedUtcMs = extStat.second,
                )
            }
        }

        return candidates.sortedWith { a, b ->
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

            sourceId(a.source).compareTo(sourceId(b.source))
        }
    }

    private fun isLanguageCompatibleFallback(
        lang: String,
        enabledLanguages: Set<String>,
        usedLanguages: Set<String>,
    ): Boolean {
        val filterByEnabled = enabledLanguages.isNotEmpty() && "all" !in enabledLanguages
        if (filterByEnabled && lang !in enabledLanguages) return false
        if (usedLanguages.isNotEmpty() && lang.isNotBlank() && lang !in usedLanguages) {
            return false
        }
        return true
    }
}
