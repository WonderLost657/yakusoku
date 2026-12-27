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

    /**
     * Combines primary watch/read session stats with local manual-selection stats.
     * Primary sessions carry 2x weight over manual loads so engaged usage wins while
     * manual selections still teach the ranker immediately.
     */
    fun mergeUsageStats(
        sessionStats: List<SourceUsageStat>,
        manualStats: Map<Long, Pair<Long, Long>>,
    ): List<SourceUsageStat> {
        val merged = LinkedHashMap<Long, Pair<Long, Long>>()
        for (stat in sessionStats) {
            if (stat.sourceId == 0L || stat.sourceId == -1L || stat.sessionCount <= 0L) continue
            val prev = merged[stat.sourceId]
            val score = (prev?.first ?: 0L) + stat.sessionCount * 2L
            val lastLoaded = maxOf(prev?.second ?: 0L, stat.lastLoadedUtcMs)
            merged[stat.sourceId] = score to lastLoaded
        }
        for ((sourceId, pair) in manualStats) {
            if (sourceId == 0L || sourceId == -1L || pair.first <= 0L) continue
            val prev = merged[sourceId]
            val score = (prev?.first ?: 0L) + pair.first
            val lastLoaded = maxOf(prev?.second ?: 0L, pair.second)
            merged[sourceId] = score to lastLoaded
        }
        return merged.entries.map { (id, pair) ->
            SourceUsageStat(
                sourceId = id,
                sessionCount = pair.first,
                lastLoadedUtcMs = pair.second,
            )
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
        fallbackLastUsedSourceId: Long? = null,
    ): List<RankedCandidate<S>> {
        if (eligibleSources.isEmpty()) return emptyList()
        val validStats = usageStats.filter { it.sessionCount > 0L && it.sourceId != 0L && it.sourceId != -1L }
        val effectiveStats = if (validStats.isNotEmpty()) {
            validStats
        } else {
            val fallbackId = fallbackLastUsedSourceId?.takeIf { it != 0L && it != -1L } ?: return emptyList()
            listOf(SourceUsageStat(sourceId = fallbackId, sessionCount = 1L, lastLoadedUtcMs = 0L))
        }

        val statsBySourceId = effectiveStats.associateBy { it.sourceId }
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
