package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.SeasonAdaptationType
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.model.CandidatePoolStats
import tachiyomi.domain.tasterank.model.CandidateWatchStatus
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.RetrievalChannel
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import kotlin.math.min

data class RetrievedCandidatePool(
    val candidates: List<TasteRankCandidateInput>,
    val stats: CandidatePoolStats,
)

/**
 * Bounded multi-channel candidate retriever and installment-preserving canonical deduplicator.
 *
 * - Retrieves from 13 complementary preference, similarity, franchise, seasonal,
 *   library/considered, exploration, and catalog channels without full-catalogue re-scans per channel.
 * - Deduplicates identical provider clones by canonical key and `(normalizedTitle, adaptationType, seasonOrdinal)`
 *   while strictly preserving distinct seasons, movies, OVAs, remakes, adaptations, and specials.
 */
class MultiChannelCandidateRetriever {

    fun retrieve(
        pool: List<TasteRankCandidateInput>,
        profile: TasteFusionProfile,
        request: TasteRankRequest,
    ): RetrievedCandidatePool {
        if (pool.isEmpty()) {
            return RetrievedCandidatePool(
                candidates = emptyList(),
                stats = CandidatePoolStats(),
            )
        }

        // 1. Installment-preserving canonical deduplication
        val dedupedPool = deduplicatePreservingInstallments(pool)
        val totalCap = request.maxRetrievedPoolSize.coerceAtLeast(request.limit * 2)

        // Precompute user feature sets for fast single-pass channel tagging
        val topLongTerm = profile.featurePreferences.values
            .asSequence()
            .filter { it.status != PreferenceStatus.UNKNOWN && it.longTermAffinity > 0.12f && it.confidence >= 0.18f }
            .sortedByDescending { it.longTermAffinity * it.confidence }
            .take(12)
            .mapTo(HashSet()) { it.featureId }

        val topRecent = profile.featurePreferences.values
            .asSequence()
            .filter {
                it.status != PreferenceStatus.UNKNOWN && it.recentAffinity > 0.15f && it.recentConfidence >= 0.20f
            }
            .sortedByDescending { it.recentAffinity * it.recentConfidence }
            .take(10)
            .mapTo(HashSet()) { it.featureId }

        val explicitPreferred = profile.explicitPreferences.preferredFeatureIds
        val positiveSeedVectors = buildSeedFeatureMap(dedupedPool, profile, request.seedAnimeKey)
        val franchiseSeeds = buildFranchiseRoots(dedupedPool, profile, request.seedAnimeKey)
        val conditionalPairs = profile.conditionalPreferences.values.map { it.featureIds.toSet() }
        val preferredChars = profile.characterPreferences.values
            .filter { it.affinity > 0.15f && it.confidence >= 0.25f }
            .mapTo(HashSet()) { it.characterId }
        val preferredArchetypes = profile.explicitPreferences.preferredCharacterArchetypes
            .mapTo(HashSet()) { it.lowercase() }
        val knownPositiveFeatures = profile.featurePreferences.values
            .filter { it.affinity > 0.10f }
            .mapTo(HashSet()) { it.featureId }

        // Channel buckets (bounded per channel)
        val channelLists = RetrievalChannel.entries.associateWith {
            mutableListOf<Pair<TasteRankCandidateInput, Double>>()
        }

        for (candidate in dedupedPool) {
            val content = candidate.content
            if (!request.allowAdultContent && content.isAdult) continue
            if (candidate.isDismissed) continue
            if (content.canonicalAnimeKey in profile.explicitPreferences.notInterestedAnimeKeys) continue
            if (profile.explicitPreferences.explicitAnimeReactions[content.canonicalAnimeKey] == "DISLIKE") continue

            val fids = content.deduplicatedFeatures.mapTo(HashSet()) { it.featureId }
            val hasHardExclude = content.deduplicatedFeatures.any {
                it.normalizedWeight >= 0.25f &&
                    profile.explicitPreferences.polarityForFeature(it.featureId) ==
                    ExplicitPreferencePolarity.HARD_EXCLUDED
            }
            if (hasHardExclude) continue

            // Channel 1: Long-term taste
            val longOverlap = fids.count { it in topLongTerm }
            if (longOverlap > 0) {
                channelLists[RetrievalChannel.LONG_TERM_TASTE]!!.add(candidate to longOverlap.toDouble())
            }

            // Channel 2: Recent interests
            val recentOverlap = fids.count { it in topRecent }
            if (recentOverlap > 0) {
                channelLists[RetrievalChannel.RECENT_INTEREST]!!.add(candidate to recentOverlap.toDouble())
            }

            // Channel 3: Explicit seeds
            val explicitOverlap = fids.count { it in explicitPreferred }
            if (explicitOverlap > 0) {
                channelLists[RetrievalChannel.EXPLICIT_SEED]!!.add(candidate to explicitOverlap.toDouble() * 1.5)
            }

            // Channel 4: Favorites / high-rated / deliberately rewatched / seed anime similarity
            val simScore = cosineWithSparse(content.sparseL2Vector, positiveSeedVectors)
            if (simScore >= 0.18 || candidate.seedSimilarityScore >= 0.20f) {
                channelLists[RetrievalChannel.FAVORITE_AND_REWATCH_SIMILAR]!!.add(
                    candidate to maxOf(simScore, candidate.seedSimilarityScore.toDouble()),
                )
            }

            // Channel 5: Conditional matches
            if (conditionalPairs.any { pair -> pair.all { it in fids } }) {
                channelLists[RetrievalChannel.CONDITIONAL_MATCH]!!.add(candidate to 1.0)
            }

            // Channel 6: Character affinity
            val charMatches = content.characterIds.count { it in preferredChars } +
                content.characterArchetypes.count { it in preferredArchetypes }
            if (charMatches > 0) {
                channelLists[RetrievalChannel.CHARACTER_AFFINITY]!!.add(candidate to charMatches.toDouble())
            }

            // Channel 7: Franchise relations
            val franchiseMatch = content.franchiseRoot in franchiseSeeds ||
                content.franchiseRelations.any { it.targetAnimeKey in franchiseSeeds }
            if (franchiseMatch) {
                channelLists[RetrievalChannel.FRANCHISE_RELATED]!!.add(candidate to 1.0)
            }

            // Channel 8: Seasonal / fresh
            if (content.isAiring || (content.year != null && content.year >= request.referenceYear - 1)) {
                val yrBoost = if (content.isAiring) 1.2 else 1.0
                channelLists[RetrievalChannel.SEASONAL_FRESH]!!.add(candidate to yrBoost)
            }

            // Channel 9: Previously considered & Planned library & Rewatch candidates
            if (candidate.isPreviouslyConsidered && !candidate.isCompleted) {
                channelLists[RetrievalChannel.PREVIOUSLY_CONSIDERED]!!.add(candidate to 1.0)
            }
            if (candidate.watchStatus == CandidateWatchStatus.IN_LIBRARY_PLANNED) {
                channelLists[RetrievalChannel.PLANNED_LIBRARY]!!.add(candidate to 1.0)
            }
            if (candidate.isCompleted &&
                (candidate.isFavorite || candidate.isRewatched || (candidate.userRatingNormalized ?: 0f) >= 0.75f)
            ) {
                channelLists[RetrievalChannel.REWATCH_CANDIDATE]!!.add(
                    candidate to (if (candidate.isRewatched) 1.5 else 1.0),
                )
            }

            // Channel 10: Exploration (unfamiliar high-confidence features + quality prior)
            val unfamiliarHighConf = content.deduplicatedFeatures.count {
                it.featureId !in knownPositiveFeatures &&
                    it.dimension != TaxonomyDimension.FORMAT_STRUCTURE &&
                    it.confidence >= 0.65f
            }
            val quality = content.communityScoreNormalized ?: 0.5f
            if (unfamiliarHighConf > 0 && quality >= 0.65f) {
                channelLists[RetrievalChannel.EXPLORATION_NOVEL]!!.add(
                    candidate to (quality + 0.1 * unfamiliarHighConf),
                )
            }

            // Channel 11: General catalog / fallback
            channelLists[RetrievalChannel.CATALOG_AND_FALLBACK]!!.add(candidate to quality.toDouble())
        }

        // Merge with context-aware per-channel caps
        val channelMerged = LinkedHashMap<String, MutableSet<RetrievalChannel>>()
        val candidateByKey = HashMap<String, TasteRankCandidateInput>(dedupedPool.size)
        val channelCounts = HashMap<RetrievalChannel, Int>()

        val channelBudget = defaultChannelBudget(request.context)
        for ((channel, list) in channelLists) {
            val budget = channelBudget[channel] ?: 40
            if (budget <= 0 || list.isEmpty()) continue
            val top = list.sortedByDescending { it.second }.take(budget)
            channelCounts[channel] = top.size
            for ((cand, _) in top) {
                val key = installKey(cand)
                candidateByKey.putIfAbsent(key, cand)
                channelMerged.getOrPut(key) { linkedSetOf() }.add(channel)
            }
        }

        // Context-first ordering before slicing to totalCap
        val prioritizedKeys = channelMerged.entries
            .sortedByDescending { (_, chans) -> contextChannelPriority(request.context, chans) }
            .take(totalCap)

        val retrieved = prioritizedKeys.mapNotNull { (key, chans) ->
            candidateByKey[key]?.copy(channels = chans)
        }

        return RetrievedCandidatePool(
            candidates = retrieved,
            stats = CandidatePoolStats(
                rawInputCount = pool.size,
                channelRetrievedCount = retrieved.size,
                canonicalDeduplicatedCount = dedupedPool.size,
                channelCounts = channelCounts,
            ),
        )
    }

    /**
     * Deduplicates provider clones while strictly preserving distinct seasons, movies,
     * OVAs, specials, and remakes.
     */
    fun deduplicatePreservingInstallments(pool: List<TasteRankCandidateInput>): List<TasteRankCandidateInput> {
        val byKey = LinkedHashMap<String, TasteRankCandidateInput>(pool.size)
        for (item in pool) {
            val k = installKey(item)
            val prev = byKey[k]
            if (prev == null) {
                byKey[k] = item
            } else {
                // Keep richer representation
                val prevRichness = prev.content.deduplicatedFeatures.size + (if (prev.content.hasSynopsis) 1 else 0)
                val curRichness = item.content.deduplicatedFeatures.size + (if (item.content.hasSynopsis) 1 else 0)
                if (curRichness > prevRichness || (item.isInLibrary && !prev.isInLibrary)) {
                    byKey[k] = item
                }
            }
        }
        return byKey.values.toList()
    }

    private fun installKey(candidate: TasteRankCandidateInput): String {
        if (candidate.content.canonicalAnimeKey.startsWith("manga:")) return candidate.content.canonicalAnimeKey
        val c = candidate.content
        if (c.anilistId != null) return "anilist:${c.anilistId}"
        val normTitle = normalizeTitle(c.title)
        val adapt = if (c.seasonAdaptationType == SeasonAdaptationType.UNKNOWN) {
            c.format?.uppercase()?.trim().orEmpty()
        } else {
            c.seasonAdaptationType.name
        }
        val ord = c.seasonOrdinal?.toString().orEmpty()
        return "title:$normTitle|$adapt|$ord"
    }

    private fun normalizeTitle(title: String): String {
        return title.lowercase().trim().replace(Regex("[^a-z0-9]"), "")
    }

    private fun buildSeedFeatureMap(
        pool: List<TasteRankCandidateInput>,
        profile: TasteFusionProfile,
        seedAnimeKey: String?,
    ): Map<String, Float> {
        val accum = HashMap<String, Double>()
        for (cand in pool) {
            val c = cand.content
            val isExplicitSeed = seedAnimeKey != null && c.canonicalAnimeKey == seedAnimeKey
            val isFavOrRewatch = cand.isFavorite || cand.isRewatched || (cand.userRatingNormalized ?: 0f) >= 0.75f
            val animeSummary = profile.animePreferences[c.canonicalAnimeKey]
            val isPosSummary =
                animeSummary != null && (animeSummary.isExplicitlyLiked || animeSummary.affinity >= 0.35f)
            if (!isExplicitSeed && !isFavOrRewatch && !isPosSummary) continue

            val weight = when {
                isExplicitSeed -> 2.0
                cand.isRewatched -> 1.4
                cand.isFavorite -> 1.2
                else -> 1.0
            }
            for ((fid, v) in c.sparseL2Vector) {
                accum[fid] = (accum[fid] ?: 0.0) + v * weight
            }
        }
        if (accum.isEmpty()) return emptyMap()
        val maxV = accum.values.maxOrNull() ?: 1.0
        return accum.mapValues { (it.value / maxV).toFloat() }
    }

    private fun buildFranchiseRoots(
        pool: List<TasteRankCandidateInput>,
        profile: TasteFusionProfile,
        seedAnimeKey: String?,
    ): Set<String> {
        val roots = HashSet<String>()
        for (cand in pool) {
            val isSeed = seedAnimeKey != null && cand.content.canonicalAnimeKey == seedAnimeKey
            if (isSeed || cand.isInLibrary || cand.isCompleted || cand.isFavorite) {
                roots.add(cand.content.franchiseRoot)
                roots.add(cand.content.canonicalAnimeKey)
            }
        }
        for (key in profile.animePreferences.keys) {
            roots.add(key)
        }
        return roots
    }

    private fun cosineWithSparse(a: Map<String, Float>, b: Map<String, Float>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        for ((k, v) in a) {
            val bv = b[k] ?: continue
            dot += v * bv
        }
        return dot.coerceIn(0.0, 1.0)
    }

    private fun defaultChannelBudget(context: RecommendationContext): Map<RetrievalChannel, Int> {
        return when (context) {
            RecommendationContext.SIMILAR_ANIME -> mapOf(
                RetrievalChannel.FAVORITE_AND_REWATCH_SIMILAR to 120,
                RetrievalChannel.FRANCHISE_RELATED to 60,
                RetrievalChannel.LONG_TERM_TASTE to 60,
                RetrievalChannel.CONDITIONAL_MATCH to 40,
                RetrievalChannel.CATALOG_AND_FALLBACK to 60,
            )
            RecommendationContext.RECENT_INTERESTS -> mapOf(
                RetrievalChannel.RECENT_INTEREST to 140,
                RetrievalChannel.CONDITIONAL_MATCH to 50,
                RetrievalChannel.SEASONAL_FRESH to 60,
                RetrievalChannel.LONG_TERM_TASTE to 50,
                RetrievalChannel.CATALOG_AND_FALLBACK to 50,
            )
            RecommendationContext.SEASONAL -> mapOf(
                RetrievalChannel.SEASONAL_FRESH to 180,
                RetrievalChannel.LONG_TERM_TASTE to 60,
                RetrievalChannel.RECENT_INTEREST to 60,
                RetrievalChannel.CATALOG_AND_FALLBACK to 40,
            )
            RecommendationContext.RELATED_FRANCHISE -> mapOf(
                RetrievalChannel.FRANCHISE_RELATED to 160,
                RetrievalChannel.FAVORITE_AND_REWATCH_SIMILAR to 60,
                RetrievalChannel.CATALOG_AND_FALLBACK to 40,
            )
            RecommendationContext.PREVIOUSLY_CONSIDERED -> mapOf(
                RetrievalChannel.PREVIOUSLY_CONSIDERED to 160,
                RetrievalChannel.PLANNED_LIBRARY to 60,
                RetrievalChannel.CATALOG_AND_FALLBACK to 40,
            )
            RecommendationContext.PLANNED_LIBRARY -> mapOf(
                RetrievalChannel.PLANNED_LIBRARY to 200,
                RetrievalChannel.LONG_TERM_TASTE to 40,
            )
            RecommendationContext.REWATCH_SUGGESTIONS -> mapOf(
                RetrievalChannel.REWATCH_CANDIDATE to 200,
                RetrievalChannel.FAVORITE_AND_REWATCH_SIMILAR to 40,
            )
            RecommendationContext.PERSONALIZED_DISCOVERY -> mapOf(
                RetrievalChannel.LONG_TERM_TASTE to 110,
                RetrievalChannel.RECENT_INTEREST to 80,
                RetrievalChannel.EXPLICIT_SEED to 70,
                RetrievalChannel.FAVORITE_AND_REWATCH_SIMILAR to 70,
                RetrievalChannel.CONDITIONAL_MATCH to 50,
                RetrievalChannel.CHARACTER_AFFINITY to 40,
                RetrievalChannel.FRANCHISE_RELATED to 40,
                RetrievalChannel.SEASONAL_FRESH to 60,
                RetrievalChannel.PREVIOUSLY_CONSIDERED to 30,
                RetrievalChannel.PLANNED_LIBRARY to 30,
                RetrievalChannel.EXPLORATION_NOVEL to 45,
                RetrievalChannel.CATALOG_AND_FALLBACK to 80,
            )
        }
    }

    private fun contextChannelPriority(
        context: RecommendationContext,
        channels: Set<RetrievalChannel>,
    ): Int {
        var score = min(channels.size, 5)
        when (context) {
            RecommendationContext.RECENT_INTERESTS -> if (RetrievalChannel.RECENT_INTEREST in channels) score += 10
            RecommendationContext.SIMILAR_ANIME -> if (RetrievalChannel.FAVORITE_AND_REWATCH_SIMILAR in
                channels
            ) {
                score += 10
            }
            RecommendationContext.SEASONAL -> if (RetrievalChannel.SEASONAL_FRESH in channels) score += 10
            RecommendationContext.RELATED_FRANCHISE -> if (RetrievalChannel.FRANCHISE_RELATED in channels) score += 10
            RecommendationContext.PREVIOUSLY_CONSIDERED -> if (RetrievalChannel.PREVIOUSLY_CONSIDERED in
                channels
            ) {
                score += 10
            }
            RecommendationContext.PLANNED_LIBRARY -> if (RetrievalChannel.PLANNED_LIBRARY in channels) score += 10
            RecommendationContext.REWATCH_SUGGESTIONS -> if (RetrievalChannel.REWATCH_CANDIDATE in channels) score += 10
            RecommendationContext.PERSONALIZED_DISCOVERY -> {
                if (RetrievalChannel.EXPLICIT_SEED in channels) score += 4
                if (RetrievalChannel.LONG_TERM_TASTE in channels) score += 3
                if (RetrievalChannel.RECENT_INTEREST in channels) score += 3
            }
        }
        return score
    }
}
