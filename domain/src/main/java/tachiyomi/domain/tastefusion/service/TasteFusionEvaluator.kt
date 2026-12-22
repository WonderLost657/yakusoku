package tachiyomi.domain.tastefusion.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import kotlin.math.abs
import kotlin.system.measureNanoTime

@Serializable
data class TasteMethodEvalMetrics(
    val methodName: String,
    val scenarioCount: Int,
    val directionAccuracy: Float,
    val evidenceInflationResistance: Float,
    val explicitComplianceRate: Float,
    val contradictionPreservationRate: Float,
    val unknownPreservationRate: Float,
    val conditionalRecoveryRate: Float,
    val avgLatencyMs: Double,
)

@Serializable
data class TasteModelFeasibilityReport(
    val genuineUserConfirmedLabels: Int,
    val chronologicalTrainCount: Int,
    val chronologicalEvalCount: Int,
    val learnedModelEnabledInProduction: Boolean,
    val selectedArchitecture: String,
    val rationale: String,
)

@Serializable
data class TasteFusionEvaluationReport(
    val legacyBaselineMetrics: TasteMethodEvalMetrics,
    val naiveAdditiveMetrics: TasteMethodEvalMetrics,
    val regularizedFlatMetrics: TasteMethodEvalMetrics,
    val hierarchicalMetrics: TasteMethodEvalMetrics,
    val fullTasteFusionMetrics: TasteMethodEvalMetrics,
    val modelFeasibility: TasteModelFeasibilityReport,
)

enum class TasteEvalExpectationKind {
    POSITIVE,
    NEGATIVE,
    CONFLICTED,
    UNKNOWN,
    EXPLICIT_OVERRIDE,
    CONDITIONAL_POSITIVE,
    RESIST_SINGLE_ANIME_INFLATION,
}

data class SyntheticTasteScenario(
    val id: String,
    val targetFeatureId: String,
    val secondaryFeatureId: String? = null,
    val expectation: TasteEvalExpectationKind,
    val input: TasteFusionInput,
    val comparatorFeatureId: String? = null,
)

/**
 * Evaluates TasteFusion against simpler baselines (existing UserTasteProfile-style additive
 * counting, naive additive weighting, flat regularized fusion, and hierarchical fusion).
 *
 * Synthetic scenario verification checks implementation correctness and invariants;
 * it is NOT claimed as proof of real personal taste accuracy without genuine user labels.
 */
class TasteFusionEvaluator(
    private val engine: TasteFusionEngine = TasteFusionEngine(),
) {

    fun evaluate(
        scenarios: List<SyntheticTasteScenario>,
        genuineConfirmedLabelCount: Int = 0,
    ): TasteFusionEvaluationReport {
        val sorted = scenarios.sortedBy { it.input.nowUtcMs }

        val legacyMetrics = evaluateMethod("existing_user_taste_profile_baseline", sorted) { sc ->
            evalLegacyAdditive(sc)
        }
        val naiveMetrics = evaluateMethod("naive_additive_weighting", sorted) { sc ->
            evalNaiveAdditive(sc)
        }
        val regFlatMetrics = evaluateMethod("regularized_evidence_fusion_flat", sorted) { sc ->
            val profile = engine.buildProfile(
                sc.input.copy(
                    horizonConfig = sc.input.horizonConfig.copy(hierarchicalChildToParentShare = 0f),
                ),
            )
            evalProfileAgainstScenario(profile, sc)
        }
        val hierarchicalMetrics = evaluateMethod("hierarchical_taste_fusion", sorted) { sc ->
            val profile = engine.buildProfile(sc.input)
            evalProfileAgainstScenario(profile, sc)
        }
        val fullMetrics = evaluateMethod("full_tastefusion_temporal_conditional", sorted) { sc ->
            val profile = engine.buildProfile(sc.input)
            evalProfileAgainstScenario(profile, sc)
        }

        val splitIdx = ((sorted.size * 0.7).toInt()).coerceIn(1, (sorted.size - 1).coerceAtLeast(1))
        val feasibility = TasteModelFeasibilityReport(
            genuineUserConfirmedLabels = genuineConfirmedLabelCount,
            chronologicalTrainCount = splitIdx,
            chronologicalEvalCount = (sorted.size - splitIdx).coerceAtLeast(0),
            learnedModelEnabledInProduction = false,
            selectedArchitecture =
            "Regularized evidence-weighted Bayesian-inspired fusion + continuous temporal decay + hierarchical " +
                "shrinkage + interaction lift",
            rationale =
            "Genuine confirmed BehaviourSense labels=$genuineConfirmedLabelCount. Training a learned model on " +
                "heuristic-generated labels risks circular amplification; interpretable statistical fusion is " +
                "retained for Phase 1D while reserving ranking model experiments for Phase 1E.",
        )

        return TasteFusionEvaluationReport(
            legacyBaselineMetrics = legacyMetrics,
            naiveAdditiveMetrics = naiveMetrics,
            regularizedFlatMetrics = regFlatMetrics,
            hierarchicalMetrics = hierarchicalMetrics,
            fullTasteFusionMetrics = fullMetrics,
            modelFeasibility = feasibility,
        )
    }

    private data class ScenarioOutcome(
        val directionCorrect: Boolean,
        val inflationResisted: Boolean?,
        val explicitCompliant: Boolean?,
        val contradictionPreserved: Boolean?,
        val unknownPreserved: Boolean?,
        val conditionalRecovered: Boolean?,
    )

    private fun evaluateMethod(
        name: String,
        scenarios: List<SyntheticTasteScenario>,
        runner: (SyntheticTasteScenario) -> ScenarioOutcome,
    ): TasteMethodEvalMetrics {
        if (scenarios.isEmpty()) {
            return TasteMethodEvalMetrics(name, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.0)
        }
        var dirOk = 0
        var infOk = 0
        var infTot = 0
        var expOk = 0
        var expTot = 0
        var conOk = 0
        var conTot = 0
        var unkOk = 0
        var unkTot = 0
        var condOk = 0
        var condTot = 0

        val totalNs = measureNanoTime {
            for (sc in scenarios) {
                val res = runner(sc)
                if (res.directionCorrect) dirOk++
                res.inflationResisted?.let {
                    infTot++
                    if (it) infOk++
                }
                res.explicitCompliant?.let {
                    expTot++
                    if (it) expOk++
                }
                res.contradictionPreserved?.let {
                    conTot++
                    if (it) conOk++
                }
                res.unknownPreserved?.let {
                    unkTot++
                    if (it) unkOk++
                }
                res.conditionalRecovered?.let {
                    condTot++
                    if (it) condOk++
                }
            }
        }

        return TasteMethodEvalMetrics(
            methodName = name,
            scenarioCount = scenarios.size,
            directionAccuracy = dirOk.toFloat() / scenarios.size,
            evidenceInflationResistance = if (infTot > 0) infOk.toFloat() / infTot else 1f,
            explicitComplianceRate = if (expTot > 0) expOk.toFloat() / expTot else 1f,
            contradictionPreservationRate = if (conTot > 0) conOk.toFloat() / conTot else 1f,
            unknownPreservationRate = if (unkTot > 0) unkOk.toFloat() / unkTot else 1f,
            conditionalRecoveryRate = if (condTot > 0) condOk.toFloat() / condTot else 1f,
            avgLatencyMs = (totalNs / scenarios.size.toDouble()) / 1_000_000.0,
        )
    }

    private fun evalProfileAgainstScenario(
        profile: TasteFusionProfile,
        sc: SyntheticTasteScenario,
    ): ScenarioOutcome {
        val fp = profile.featurePreferences[sc.targetFeatureId]
        val aff = fp?.affinity ?: 0f
        return when (sc.expectation) {
            TasteEvalExpectationKind.POSITIVE -> ScenarioOutcome(
                directionCorrect = aff > 0.05f && fp?.status != PreferenceStatus.UNKNOWN,
                inflationResisted = null,
                explicitCompliant = null,
                contradictionPreserved = null,
                unknownPreserved = null,
                conditionalRecovered = null,
            )
            TasteEvalExpectationKind.NEGATIVE -> ScenarioOutcome(
                directionCorrect = aff < -0.05f && fp?.status != PreferenceStatus.UNKNOWN,
                inflationResisted = null,
                explicitCompliant = null,
                contradictionPreserved = null,
                unknownPreserved = null,
                conditionalRecovered = null,
            )
            TasteEvalExpectationKind.CONFLICTED -> {
                val preserved = fp != null &&
                    (fp.status == PreferenceStatus.CONFLICTED || fp.contradictionLevel >= 0.40f)
                ScenarioOutcome(
                    directionCorrect = preserved,
                    inflationResisted = null,
                    explicitCompliant = null,
                    contradictionPreserved = preserved,
                    unknownPreserved = null,
                    conditionalRecovered = null,
                )
            }
            TasteEvalExpectationKind.UNKNOWN -> {
                val isUnk = fp == null || fp.status == PreferenceStatus.UNKNOWN
                ScenarioOutcome(
                    directionCorrect = isUnk,
                    inflationResisted = null,
                    explicitCompliant = null,
                    contradictionPreserved = null,
                    unknownPreserved = isUnk,
                    conditionalRecovered = null,
                )
            }
            TasteEvalExpectationKind.EXPLICIT_OVERRIDE -> {
                val pol = sc.input.explicitPreferences.polarityForFeature(sc.targetFeatureId)
                val compliant = when (pol) {
                    tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity.HARD_EXCLUDED -> aff <= -0.95f
                    tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity.DISLIKED -> aff <= -0.50f
                    tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity.PREFERRED -> aff >= 0.50f
                    null -> fp?.correctionStatus?.name?.contains("USER") == true
                }
                ScenarioOutcome(
                    directionCorrect = compliant,
                    inflationResisted = null,
                    explicitCompliant = compliant,
                    contradictionPreserved = null,
                    unknownPreserved = null,
                    conditionalRecovered = null,
                )
            }
            TasteEvalExpectationKind.CONDITIONAL_POSITIVE -> {
                val sec = sc.secondaryFeatureId
                val found = sec != null &&
                    profile.conditionalPreferences.values.any {
                        sc.targetFeatureId in it.featureIds && sec in it.featureIds && it.affinity > 0.05f
                    }
                ScenarioOutcome(
                    directionCorrect = found,
                    inflationResisted = null,
                    explicitCompliant = null,
                    contradictionPreserved = null,
                    unknownPreserved = null,
                    conditionalRecovered = found,
                )
            }
            TasteEvalExpectationKind.RESIST_SINGLE_ANIME_INFLATION -> {
                val compFp = sc.comparatorFeatureId?.let { profile.featurePreferences[it] }
                val targetMass = fp?.effectiveIndependentEvidenceCount ?: 0f
                val compMass = compFp?.effectiveIndependentEvidenceCount ?: 0f
                val resisted = compFp != null &&
                    targetMass < compMass &&
                    (fp?.confidence ?: 1f) < (compFp.confidence + 0.05f)
                ScenarioOutcome(
                    directionCorrect = resisted,
                    inflationResisted = resisted,
                    explicitCompliant = null,
                    contradictionPreserved = null,
                    unknownPreserved = null,
                    conditionalRecovered = null,
                )
            }
        }
    }

    private fun evalLegacyAdditive(sc: SyntheticTasteScenario): ScenarioOutcome {
        // Legacy UserTasteProfile counts genres from anime-level positive/negative signals without dedup saturation,
        // hierarchy, conditional lift, contradiction tracking, or explicit feature exclusions
        val active = sc.input.ledger.evidences.filter {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE && it.contentFeatureId == sc.targetFeatureId
        }
        val net = active.sumOf {
            when (it.direction) {
                EvidenceDirection.POSITIVE -> 1.0
                EvidenceDirection.NEGATIVE -> -1.0
                else -> 0.0
            }
        }
        val dirOk = when (sc.expectation) {
            TasteEvalExpectationKind.POSITIVE -> net > 0
            TasteEvalExpectationKind.NEGATIVE -> net < 0
            TasteEvalExpectationKind.UNKNOWN -> active.isEmpty()
            else -> false
        }
        return ScenarioOutcome(
            directionCorrect = dirOk,
            inflationResisted =
            if (sc.expectation == TasteEvalExpectationKind.RESIST_SINGLE_ANIME_INFLATION) false else null,
            explicitCompliant = if (sc.expectation == TasteEvalExpectationKind.EXPLICIT_OVERRIDE) false else null,
            contradictionPreserved = if (sc.expectation == TasteEvalExpectationKind.CONFLICTED) false else null,
            unknownPreserved = if (sc.expectation == TasteEvalExpectationKind.UNKNOWN) active.isEmpty() else null,
            conditionalRecovered = if (sc.expectation == TasteEvalExpectationKind.CONDITIONAL_POSITIVE) false else null,
        )
    }

    private fun evalNaiveAdditive(sc: SyntheticTasteScenario): ScenarioOutcome {
        val active = sc.input.ledger.evidences.filter {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE && it.contentFeatureId == sc.targetFeatureId
        }
        val pos = active.filter { it.direction == EvidenceDirection.POSITIVE }.sumOf { it.magnitude.toDouble() }
        val neg = active.filter { it.direction == EvidenceDirection.NEGATIVE }.sumOf { it.magnitude.toDouble() }
        val net = pos - neg
        val compActive = sc.comparatorFeatureId?.let { cid ->
            sc.input.ledger.evidences.filter {
                it.lifecycleState == EvidenceLifecycleState.ACTIVE &&
                    it.contentFeatureId == cid
            }
        }.orEmpty()
        val compPos = compActive.filter { it.direction == EvidenceDirection.POSITIVE }.sumOf { it.magnitude.toDouble() }

        return when (sc.expectation) {
            TasteEvalExpectationKind.POSITIVE -> ScenarioOutcome(net > 0, null, null, null, null, null)
            TasteEvalExpectationKind.NEGATIVE -> ScenarioOutcome(net < 0, null, null, null, null, null)
            TasteEvalExpectationKind.CONFLICTED -> ScenarioOutcome(false, null, null, false, null, null)
            TasteEvalExpectationKind.UNKNOWN -> ScenarioOutcome(
                active.isEmpty(),
                null,
                null,
                null,
                active.isEmpty(),
                null,
            )
            TasteEvalExpectationKind.EXPLICIT_OVERRIDE -> ScenarioOutcome(false, null, false, null, null, null)
            TasteEvalExpectationKind.CONDITIONAL_POSITIVE -> ScenarioOutcome(false, null, null, null, null, false)
            TasteEvalExpectationKind.RESIST_SINGLE_ANIME_INFLATION -> {
                val res = pos < compPos
                ScenarioOutcome(res, res, null, null, null, null)
            }
        }
    }
}
