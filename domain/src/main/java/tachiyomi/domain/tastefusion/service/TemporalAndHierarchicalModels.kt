package tachiyomi.domain.tastefusion.service

import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.tastefusion.model.TemporalHorizonConfig
import kotlin.math.exp
import kotlin.math.ln

data class TemporalWeightResult(
    val longTermWeight: Double,
    val recentWeight: Double,
)

/**
 * Continuous-time exponential decay model for long-term and recent taste horizons.
 *
 * Properties:
 * - Calculations depend solely on elapsed wall-clock time `(nowUtcMs - observedAtUtcMs)`,
 *   never on how frequently background workers execute.
 * - Absence of recent activity decays recent confidence smoothly toward unknown/dormant
 *   without ever generating negative evidence mass or erasing long-term preferences.
 */
class TemporalPreferenceModel(
    private val config: TemporalHorizonConfig = TemporalHorizonConfig(),
) {

    fun computeWeights(
        observedAtUtcMs: Long,
        nowUtcMs: Long,
        isExplicit: Boolean,
    ): TemporalWeightResult {
        val dtMs = (nowUtcMs - observedAtUtcMs).coerceAtLeast(0L)
        val dtDays = dtMs.toDouble() / MILLIS_PER_DAY

        val recentLambda = LN2 / config.recentHalfLifeDays.coerceAtLeast(1.0)
        val longLambda = LN2 / config.longTermHalfLifeDays.coerceAtLeast(7.0)

        val rawRecent = exp(-recentLambda * dtDays)
        val rawLong = exp(-longLambda * dtDays)

        val longTerm = if (isExplicit) {
            maxOf(rawLong, 0.75)
        } else {
            maxOf(rawLong, config.longTermDecayFloor)
        }

        val recent = if (isExplicit && dtDays <= config.recentHalfLifeDays) {
            maxOf(rawRecent, 0.85)
        } else {
            rawRecent
        }

        return TemporalWeightResult(
            longTermWeight = longTerm.coerceIn(0.0, 1.0),
            recentWeight = recent.coerceIn(0.0, 1.0),
        )
    }

    fun isRecentlyEmerging(
        longTermAffinity: Float,
        recentAffinity: Float,
        recentConfidence: Float,
        longTermConfidence: Float,
    ): Boolean {
        if (recentConfidence < 0.30f) return false
        return (recentAffinity - longTermAffinity >= 0.22f && recentAffinity > 0.25f) ||
            (longTermConfidence < 0.25f && recentConfidence >= 0.35f && kotlin.math.abs(recentAffinity) >= 0.25f)
    }

    companion object {
        private const val MILLIS_PER_DAY = 86_400_000.0
        private val LN2 = ln(2.0)
    }
}

/**
 * Propagates evidence strictly upward (child -> parent) across [ContentTaxonomyRegistry]
 * with bounded sharing and strict anti-double-counting per anime.
 *
 * Rules:
 * - A specific child feature (e.g. `theme.kingdom_building`) supplies bounded partial
 *   evidence (`hierarchicalChildToParentShare`) to its parent (`theme.political_intrigue`)
 *   ONLY for anime where the parent was NOT already directly observed in the same direction.
 * - Broad parent affinity NEVER propagates downward to specific child features.
 */
class HierarchicalFeatureLearner(
    private val config: TemporalHorizonConfig = TemporalHorizonConfig(),
) {

    fun propagateChildToParent(
        directAggregates: List<AnimeFeatureAggregate>,
    ): List<AnimeFeatureAggregate> {
        if (directAggregates.isEmpty()) return emptyList()

        val existingKeys = directAggregates
            .mapTo(HashSet(directAggregates.size)) {
                Triple(it.canonicalAnimeKey, it.featureId, it.direction)
            }

        val propagated = mutableMapOf<Triple<String, String, EvidenceDirection>, AnimeFeatureAggregate>()
        val share = config.hierarchicalChildToParentShare.toDouble().coerceIn(0.0, 0.5)
        if (share <= 0.0) return directAggregates

        for (agg in directAggregates) {
            val ancestors = ContentTaxonomyRegistry.ancestorsOf(agg.featureId)
            if (ancestors.isEmpty()) continue

            var hopShare = share
            for (ancestor in ancestors) {
                val key = Triple(agg.canonicalAnimeKey, ancestor.id, agg.direction)
                // Prevent double-counting when the parent feature is already directly observed on this anime
                if (key in existingKeys) {
                    hopShare *= share
                    continue
                }
                val scaledMass = agg.effectiveMass * hopShare
                val scaledIndep = (agg.effectiveIndependentCount * hopShare).coerceAtMost(0.45)
                val prev = propagated[key]
                if (prev == null || scaledMass > prev.effectiveMass) {
                    propagated[key] = AnimeFeatureAggregate(
                        canonicalAnimeKey = agg.canonicalAnimeKey,
                        featureId = ancestor.id,
                        direction = agg.direction,
                        effectiveMass = scaledMass,
                        effectiveIndependentCount = scaledIndep,
                        meanConfidence = (agg.meanConfidence * 0.75f).coerceIn(0.05f, 0.75f),
                        distinctEpisodeOrSceneCount = 0,
                        latestObservedUtcMs = agg.latestObservedUtcMs,
                        hasExplicit = false,
                        isSpoilerSensitive = agg.isSpoilerSensitive || ancestor.isSpoilerSensitive,
                        units = emptyList(),
                    )
                }
                hopShare *= share
            }
        }

        return directAggregates + propagated.values
    }
}
