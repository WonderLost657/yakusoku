package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.tastefusion.model.ConditionalPreference
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import kotlin.math.abs
import kotlin.math.min

data class RefinedConditionalMatch(
    val conditionId: String,
    val displayName: String,
    val residualContribution: Float,
    val refinedConfidence: Float,
    val distinctAnimeCount: Int,
    val isLowSampleHypothesis: Boolean,
)

data class ConditionalEvaluationSummary(
    val totalResidualBonus: Float,
    val matches: List<RefinedConditionalMatch>,
)

/**
 * Refines conditional feature interactions beyond TasteFusion's provisional `interactionLift`
 * heuristic (`conditionalAffinity - 0.5 * (affA + affB)`).
 *
 * Safeguards:
 * - Evaluates residual lift strictly relative to the candidate's constituent feature baselines
 *   so conditional terms do not duplicate already-counted main feature affinities.
 * - Applies sparse-data shrinkage (`n_eff / (n_eff + 4.0)`) and caps confidence for
 *   `distinctAnimeCount <= 2` at `0.35` ("hypothesis", never high confidence).
 * - Discounts correlated or same-dimension feature pairs to prevent spurious synergy inflation.
 * - Bounds total conditional residual contribution to `[-0.22, +0.22]`.
 * - Never claims causal relationships from observational co-occurrence.
 */
class ConditionalPreferenceRefiner {

    fun evaluateCandidateConditionals(
        candidateFeatureWeights: Map<String, Float>,
        conditionalPreferences: Map<String, ConditionalPreference>,
        individualPreferences: Map<String, FeaturePreference>,
        totalExposedAnimeCount: Int,
    ): ConditionalEvaluationSummary {
        if (candidateFeatureWeights.size < 2 || conditionalPreferences.isEmpty()) {
            return ConditionalEvaluationSummary(0f, emptyList())
        }

        val matches = mutableListOf<RefinedConditionalMatch>()
        var totalBonus = 0.0

        for (cp in conditionalPreferences.values) {
            if (cp.distinctAnimeCount < 2) continue
            if (!cp.featureIds.all { (candidateFeatureWeights[it] ?: 0f) >= MIN_CONSTITUENT_WEIGHT }) continue

            val f1 = cp.featureIds[0]
            val f2 = cp.featureIds[1]
            val wMin = min(candidateFeatureWeights[f1] ?: 0f, candidateFeatureWeights[f2] ?: 0f)

            val pref1 = individualPreferences[f1]
            val pref2 = individualPreferences[f2]
            val aff1 = if (pref1 != null && pref1.status != PreferenceStatus.UNKNOWN) {
                pref1.affinity * pref1.confidence
            } else {
                0f
            }
            val aff2 = if (pref2 != null && pref2.status != PreferenceStatus.UNKNOWN) {
                pref2.affinity * pref2.confidence
            } else {
                0f
            }

            // Constituent baseline weighted by constituent confidence
            val constituentBaseline = (0.5f * (aff1 + aff2)).coerceIn(-1f, 1f)
            val residualLift = (cp.affinity - constituentBaseline).coerceIn(-0.8f, 0.8f)

            // Require non-trivial residual beyond constituent baseline
            if (abs(residualLift) < MIN_RESIDUAL_LIFT) continue

            // Sparse-sample Bayesian shrinkage
            val effN = cp.effectiveIndependentEvidenceCount.coerceAtLeast(cp.distinctAnimeCount.toFloat())
            val shrinkage = (effN / (effN + SHRINKAGE_PRIOR)).coerceIn(0f, 1f)

            // Comparable exposed-anime support scaling: 2 anime = tentative hypothesis only
            val exposureRatio = if (totalExposedAnimeCount > 0) {
                (cp.distinctAnimeCount.toFloat() / totalExposedAnimeCount.toFloat()).coerceIn(0.05f, 1f)
            } else {
                0.5f
            }
            val exposureFactor = (0.65f + 0.35f * min(1f, exposureRatio * 3f))

            // Correlated / same-dimension discount
            val tax1 = ContentTaxonomyRegistry.getById(f1)
            val tax2 = ContentTaxonomyRegistry.getById(f2)
            val isCorrelated = tax1 != null &&
                tax2 != null &&
                (
                    tax1.dimension == tax2.dimension ||
                        tax1.parentId == f2 ||
                        tax2.parentId == f1 ||
                        f2 in tax1.relatedIds ||
                        f1 in tax2.relatedIds
                    )
            val correlationControl = if (isCorrelated) 0.45f else 1.0f

            val sampleCap = if (cp.distinctAnimeCount <= 2) MAX_TWO_ANIME_CONFIDENCE else MAX_MULTI_ANIME_CONFIDENCE
            val refinedConfidence = (
                cp.confidence *
                    shrinkage *
                    exposureFactor *
                    (1f - 0.50f * cp.contradictionLevel)
                ).coerceIn(0.05f, sampleCap)

            val contribution = (residualLift * refinedConfidence * wMin * correlationControl * SCALE_FACTOR)
                .coerceIn(-MAX_SINGLE_CONTRIBUTION, MAX_SINGLE_CONTRIBUTION)

            if (abs(contribution) < 0.005f) continue

            totalBonus += contribution
            matches.add(
                RefinedConditionalMatch(
                    conditionId = cp.conditionId,
                    displayName = cp.displayName,
                    residualContribution = contribution,
                    refinedConfidence = refinedConfidence,
                    distinctAnimeCount = cp.distinctAnimeCount,
                    isLowSampleHypothesis = cp.distinctAnimeCount <= 2,
                ),
            )
        }

        val boundedTotal = totalBonus.toFloat().coerceIn(-MAX_TOTAL_CONDITIONAL_BONUS, MAX_TOTAL_CONDITIONAL_BONUS)
        return ConditionalEvaluationSummary(
            totalResidualBonus = boundedTotal,
            matches = matches.sortedByDescending { abs(it.residualContribution) }.take(4),
        )
    }

    companion object {
        const val MIN_CONSTITUENT_WEIGHT: Float = 0.30f
        const val MIN_RESIDUAL_LIFT: Float = 0.08f
        const val SHRINKAGE_PRIOR: Float = 4.0f
        const val MAX_TWO_ANIME_CONFIDENCE: Float = 0.35f
        const val MAX_MULTI_ANIME_CONFIDENCE: Float = 0.80f
        const val SCALE_FACTOR: Float = 0.28f
        const val MAX_SINGLE_CONTRIBUTION: Float = 0.14f
        const val MAX_TOTAL_CONDITIONAL_BONUS: Float = 0.22f
    }
}
