package tachiyomi.domain.behavioursense.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import kotlin.math.abs
import kotlin.math.exp
import kotlin.system.measureNanoTime

@Serializable
enum class ScenarioGroundTruthPolarity {
    POSITIVE_PREFERENCE,
    NEGATIVE_PREFERENCE,
    AMBIGUOUS_OR_CONFOUNDED,
    CURIOSITY_ONLY,
}

data class LabeledBehaviouralScenario(
    val scenarioId: String,
    val description: String,
    val input: AnimeBehaviourSenseInput,
    val expectedPolarity: ScenarioGroundTruthPolarity,
    val expectedIsTechnicalConfounder: Boolean = false,
    val expectedRequiresMissingMetadataPreservation: Boolean = false,
    val timestampUtcMs: Long,
)

@Serializable
data class InterpretationMethodMetrics(
    val methodName: String,
    val scenarioCount: Int,
    val accuracy: Float,
    val falsePositivePreferenceRate: Float,
    val falseNegativePreferenceRate: Float,
    val ambiguityPreservationRate: Float,
    val confounderSeparationRate: Float,
    val avgLatencyMs: Double,
)

@Serializable
data class LearnedClassifierEvalResult(
    val trainCount: Int,
    val evalCount: Int,
    val accuracy: Float,
    val macroF1: Float,
    val genuineLabelCount: Int,
    val retentionDecision: String,
    val rationale: String,
)

@Serializable
data class BehaviourSenseBenchmarkReport(
    val fixedWeightMetrics: InterpretationMethodMetrics,
    val isolatedHeuristicMetrics: InterpretationMethodMetrics,
    val sequenceAwareMetrics: InterpretationMethodMetrics,
    val baselineAwareMetrics: InterpretationMethodMetrics,
    val classifierFeasibility: LearnedClassifierEvalResult,
)

/**
 * Lightweight regularized logistic regression prototype evaluated on behavioural
 * feature vectors strictly to test whether learned classification adds value over
 * deterministic confidence-aware BehaviourSense rules.
 */
class BehaviourSenseLinearClassifier(
    private val l2Lambda: Double = 0.05,
) {
    private val weights = DoubleArray(FEATURE_DIM)
    private var bias = 0.0
    private var trained = false

    fun fit(examples: List<Pair<DoubleArray, Boolean>>, epochs: Int = 60, lr: Double = 0.15) {
        if (examples.isEmpty()) return
        weights.fill(0.0)
        bias = 0.0
        repeat(epochs) {
            for ((x, yBool) in examples) {
                val y = if (yBool) 1.0 else 0.0
                val p = predictProb(x)
                val err = y - p
                bias += lr * err
                for (i in 0 until FEATURE_DIM) {
                    weights[i] += lr * (err * x[i] - l2Lambda * weights[i])
                }
            }
        }
        trained = true
    }

    fun predictProb(x: DoubleArray): Double {
        var z = bias
        for (i in 0 until minOf(x.size, FEATURE_DIM)) {
            z += weights[i] * x[i]
        }
        return 1.0 / (1.0 + exp(-z.coerceIn(-20.0, 20.0)))
    }

    fun isTrained(): Boolean = trained

    companion object {
        const val FEATURE_DIM = 8

        fun extractVector(input: AnimeBehaviourSenseInput): DoubleArray {
            val f = input.animeFeatures
            val visits = (f?.detailsVisitCount ?: 0).coerceAtMost(20) / 20.0
            val epStarted = (f?.episodesStarted ?: 0).coerceAtMost(24) / 24.0
            val epCompleted = (f?.episodesCompleted ?: 0).coerceAtMost(24) / 24.0
            val rewatch = (f?.rewatchCount ?: 0).coerceAtMost(10) / 10.0
            val techFail = (f?.technicalFailureCount ?: 0).coerceAtMost(10) / 10.0
            val rating = f?.explicitRatingNormalized ?: 0.5
            val drop = if (f?.hasExplicitDropSignal == true) 1.0 else 0.0
            val searchOnly = if ((f?.searchRecurrenceSessions ?: 0) >= 2 &&
                (f?.playbackSessionCount ?: 0) == 0
            ) {
                1.0
            } else {
                0.0
            }
            return doubleArrayOf(visits, epStarted, epCompleted, rewatch, techFail, rating, drop, searchOnly)
        }
    }
}

/**
 * Evaluates and compares BehaviourSense against simpler baselines (fixed event weights
 * and isolated interaction heuristics) plus optional learned-classifier feasibility
 * using chronological split without leakage.
 */
class BehaviourSenseEvaluator(
    private val engine: BehaviourSenseEngine = BehaviourSenseEngine(),
) {

    fun evaluate(
        scenarios: List<LabeledBehaviouralScenario>,
        genuineExplicitLabelCount: Int = 0,
    ): BehaviourSenseBenchmarkReport {
        val sorted = scenarios.sortedBy { it.timestampUtcMs }
        val fixedMetrics = evaluateMethod("fixed_event_weights", sorted) { s ->
            classifyFixedEventWeights(s.input)
        }
        val isolatedMetrics = evaluateMethod("isolated_heuristics", sorted) { s ->
            classifyIsolatedHeuristics(s.input)
        }

        val defaultBaseline = engine.computeBaseline(emptyList())
        val seqMetrics = evaluateMethod("sequence_aware_behavioursense", sorted) { s ->
            val out = engine.analyzeAnime(s.input, defaultBaseline)
            mapOutputToPolarity(out.evidences) to out.confounderReport.shouldWithholdNegativeContentInference
        }

        val learnedBaseline = engine.computeBaseline(sorted.map { it.input })
        val baselineMetrics = evaluateMethod("baseline_aware_behavioursense", sorted) { s ->
            val out = engine.analyzeAnime(s.input, learnedBaseline)
            mapOutputToPolarity(out.evidences) to out.confounderReport.shouldWithholdNegativeContentInference
        }

        val classifierFeasibility = evaluateClassifierFeasibility(sorted, genuineExplicitLabelCount)

        return BehaviourSenseBenchmarkReport(
            fixedWeightMetrics = fixedMetrics,
            isolatedHeuristicMetrics = isolatedMetrics,
            sequenceAwareMetrics = seqMetrics,
            baselineAwareMetrics = baselineMetrics,
            classifierFeasibility = classifierFeasibility,
        )
    }

    private fun evaluateMethod(
        name: String,
        scenarios: List<LabeledBehaviouralScenario>,
        classifier: (LabeledBehaviouralScenario) -> Pair<ScenarioGroundTruthPolarity, Boolean>,
    ): InterpretationMethodMetrics {
        if (scenarios.isEmpty()) {
            return InterpretationMethodMetrics(name, 0, 0f, 0f, 0f, 0f, 0f, 0.0)
        }
        var correct = 0
        var fpPos = 0
        var nonPosCount = 0
        var fnNeg = 0
        var nonNegCount = 0
        var ambigTotal = 0
        var ambigCorrect = 0
        var confTotal = 0
        var confCorrect = 0

        val totalNs = measureNanoTime {
            for (sc in scenarios) {
                val (pred, withheldConfounder) = classifier(sc)
                if (pred == sc.expectedPolarity) correct++
                if (sc.expectedPolarity != ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE) {
                    nonPosCount++
                    if (pred == ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE) fpPos++
                }
                if (sc.expectedPolarity != ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE) {
                    nonNegCount++
                    if (pred == ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE) fnNeg++
                }
                if (sc.expectedPolarity == ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED ||
                    sc.expectedPolarity == ScenarioGroundTruthPolarity.CURIOSITY_ONLY
                ) {
                    ambigTotal++
                    if (pred == ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED ||
                        pred == ScenarioGroundTruthPolarity.CURIOSITY_ONLY
                    ) {
                        ambigCorrect++
                    }
                }
                if (sc.expectedIsTechnicalConfounder) {
                    confTotal++
                    if (withheldConfounder || pred == ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED) {
                        confCorrect++
                    }
                }
            }
        }

        val n = scenarios.size.toFloat()
        return InterpretationMethodMetrics(
            methodName = name,
            scenarioCount = scenarios.size,
            accuracy = correct / n,
            falsePositivePreferenceRate = if (nonPosCount > 0) fpPos.toFloat() / nonPosCount else 0f,
            falseNegativePreferenceRate = if (nonNegCount > 0) fnNeg.toFloat() / nonNegCount else 0f,
            ambiguityPreservationRate = if (ambigTotal > 0) ambigCorrect.toFloat() / ambigTotal else 1f,
            confounderSeparationRate = if (confTotal > 0) confCorrect.toFloat() / confTotal else 1f,
            avgLatencyMs = (totalNs / scenarios.size.toDouble()) / 1_000_000.0,
        )
    }

    private fun evaluateClassifierFeasibility(
        chronologicalScenarios: List<LabeledBehaviouralScenario>,
        genuineExplicitLabelCount: Int,
    ): LearnedClassifierEvalResult {
        // Chronological split (first 70% train, last 30% untouched holdout)
        val splitIdx = ((chronologicalScenarios.size * 0.7).toInt()).coerceIn(
            1,
            (chronologicalScenarios.size - 1).coerceAtLeast(1),
        )
        val trainSet = chronologicalScenarios.take(splitIdx)
        val evalSet = chronologicalScenarios.drop(splitIdx)

        val clf = BehaviourSenseLinearClassifier()
        val trainPairs = trainSet.map {
            BehaviourSenseLinearClassifier.extractVector(it.input) to
                (it.expectedPolarity == ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE)
        }
        clf.fit(trainPairs)

        var tp = 0
        var fp = 0
        var fn = 0
        var correct = 0
        for (item in evalSet) {
            val prob = clf.predictProb(BehaviourSenseLinearClassifier.extractVector(item.input))
            val predPos = prob >= 0.5
            val truePos = item.expectedPolarity == ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE
            if (predPos == truePos) correct++
            if (predPos && truePos) tp++
            if (predPos && !truePos) fp++
            if (!predPos && truePos) fn++
        }
        val acc = if (evalSet.isNotEmpty()) correct.toFloat() / evalSet.size else 0f
        val prec = if (tp + fp > 0) tp.toFloat() / (tp + fp) else 0f
        val rec = if (tp + fn > 0) tp.toFloat() / (tp + fn) else 0f
        val f1 = if (prec + rec > 0f) 2 * prec * rec / (prec + rec) else 0f

        val decision = if (genuineExplicitLabelCount < MIN_GENUINE_LABELS_FOR_ML) {
            "RETAIN_DETERMINISTIC_CONFIDENCE_AWARE"
        } else {
            "ELIGIBLE_FOR_OPTIONAL_HYBRID_EVAL"
        }

        val rationale = if (genuineExplicitLabelCount < MIN_GENUINE_LABELS_FOR_ML) {
            "Insufficient genuine user-confirmed labels ($genuineExplicitLabelCount < $MIN_GENUINE_LABELS_FOR_ML). " +
                "Synthetic scenario fixtures verify correctness only and must not justify learned preference " +
                "accuracy. " +
                "Retaining deterministic confidence-aware BehaviourSense with optional classifier contract."
        } else {
            "Chronological evaluation completed with genuine labels."
        }

        return LearnedClassifierEvalResult(
            trainCount = trainSet.size,
            evalCount = evalSet.size,
            accuracy = acc,
            macroF1 = f1,
            genuineLabelCount = genuineExplicitLabelCount,
            retentionDecision = decision,
            rationale = rationale,
        )
    }

    /**
     * Naive baseline 1: Fixed event counts/weights (mistakes repeated searches & AFK dwells for enjoyment,
     * and mistakes technical failures/inactivity for dislike).
     */
    private fun classifyFixedEventWeights(input: AnimeBehaviourSenseInput): Pair<ScenarioGroundTruthPolarity, Boolean> {
        val f = input.animeFeatures
        val score = (f?.detailsVisitCount ?: 0) *
            1.0 +
            (f?.searchRelatedVisitCount ?: 0) *
            1.0 +
            (f?.episodesCompleted ?: 0) *
            2.0 +
            (f?.rewatchCount ?: 0) *
            2.0 -
            (f?.technicalFailureCount ?: 0) *
            1.5 -
            (if (f?.hasExplicitDropSignal == true) 4.0 else 0.0)
        val pol = when {
            score >= 2.0 -> ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE
            score < 0.0 -> ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE
            else -> ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED
        }
        return pol to false
    }

    /**
     * Naive baseline 2: Isolated heuristics (checks completion vs drop without sequence/confounder context).
     */
    private fun classifyIsolatedHeuristics(
        input: AnimeBehaviourSenseInput,
    ): Pair<ScenarioGroundTruthPolarity, Boolean> {
        val f = input.animeFeatures
        if (f?.explicitReaction == "DISLIKE" || (f?.explicitRatingNormalized ?: 1.0) <= 0.4) {
            return ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE to false
        }
        if (f?.hasExplicitDropSignal == true) {
            return ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE to false
        }
        if ((f?.episodesCompleted ?: 0) >= 2 || (f?.rewatchCount ?: 0) > 0) {
            return ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE to false
        }
        if ((f?.episodesStarted ?: 0) > 0 && (f?.episodesCompleted ?: 0) == 0) {
            return ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE to false // Mistakes partial watch for dislike!
        }
        return ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED to false
    }

    private fun mapOutputToPolarity(evidences: List<PreferenceEvidence>): ScenarioGroundTruthPolarity {
        val explicit = evidences.firstOrNull { it.isExplicit }
        if (explicit != null) {
            return when (explicit.direction) {
                EvidenceDirection.POSITIVE -> ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE
                EvidenceDirection.NEGATIVE -> ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE
                else -> ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED
            }
        }
        val animeLevel = evidences.filter {
            it.granularity.name == "ANIME" || it.evidenceType == PreferenceEvidenceType.REWATCH_AFFINITY
        }
        val pos = animeLevel.any { it.direction == EvidenceDirection.POSITIVE }
        val neg = animeLevel.any { it.direction == EvidenceDirection.NEGATIVE }
        val curiosity = animeLevel.any { it.direction == EvidenceDirection.NEUTRAL_CURIOSITY }
        return when {
            pos && !neg -> ScenarioGroundTruthPolarity.POSITIVE_PREFERENCE
            neg && !pos -> ScenarioGroundTruthPolarity.NEGATIVE_PREFERENCE
            curiosity && !pos && !neg -> ScenarioGroundTruthPolarity.CURIOSITY_ONLY
            else -> ScenarioGroundTruthPolarity.AMBIGUOUS_OR_CONFOUNDED
        }
    }

    companion object {
        const val MIN_GENUINE_LABELS_FOR_ML = 30
    }
}
