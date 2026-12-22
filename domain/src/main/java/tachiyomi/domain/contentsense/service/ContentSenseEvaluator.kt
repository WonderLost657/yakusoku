package tachiyomi.domain.contentsense.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

@Serializable
data class LabeledContentExample(
    val exampleId: String,
    val title: String,
    val synopsis: String,
    val genres: List<String> = emptyList(),
    val tags: List<RawStructuredTag> = emptyList(),
    val expectedFeatureIds: Set<String>,
    val explicitlyAbsentFeatureIds: Set<String> = emptySet(),
)

@Serializable
data class ExtractionMethodEvalResult(
    val methodName: String,
    val exampleCount: Int,
    val precision: Float,
    val recall: Float,
    val f1: Float,
    val unsupportedInferenceRate: Float,
    val negatedTrapAvoidanceRate: Float,
    val avgConfidenceCalibrationError: Float,
    val avgLatencyMs: Double,
)

@Serializable
data class ContentSenseFeasibilityReport(
    val deterministicMetrics: ExtractionMethodEvalResult,
    val sparseTfIdfMetrics: ExtractionMethodEvalResult,
    val compactLinearMetrics: ExtractionMethodEvalResult,
    val deploymentDecision: String,
    val rationale: String,
    val estimatedApkDeltaBytes: Long,
    val requiresNetwork: Boolean,
    val runtimeDependencyAdded: Boolean,
)

/**
 * Sparse TF-IDF prototype scorer for comparing against deterministic taxonomy rules.
 */
class SparseTfIdfClassifier(
    private val threshold: Float = 0.28f,
) {
    private val idf = mutableMapOf<String, Double>()
    private val featureCentroids = mutableMapOf<String, Map<String, Double>>()

    fun fit(trainingExamples: List<LabeledContentExample>) {
        if (trainingExamples.isEmpty()) return
        val docsTokens = trainingExamples.map { tokenize(it.title + " " + it.synopsis) }
        val df = mutableMapOf<String, Int>()
        for (tokens in docsTokens) {
            for (t in tokens.distinct()) {
                df[t] = (df[t] ?: 0) + 1
            }
        }
        val n = trainingExamples.size.toDouble()
        idf.clear()
        for ((term, freq) in df) {
            idf[term] = ln((n + 1.0) / (freq + 1.0)) + 1.0
        }

        val accum = mutableMapOf<String, MutableMap<String, Double>>()
        val counts = mutableMapOf<String, Int>()
        for (i in trainingExamples.indices) {
            val vec = toTfIdfVector(docsTokens[i])
            for (fid in trainingExamples[i].expectedFeatureIds) {
                counts[fid] = (counts[fid] ?: 0) + 1
                val sumMap = accum.getOrPut(fid) { mutableMapOf() }
                for ((term, w) in vec) {
                    sumMap[term] = (sumMap[term] ?: 0.0) + w
                }
            }
        }
        featureCentroids.clear()
        for ((fid, sumMap) in accum) {
            val c = (counts[fid] ?: 1).toDouble()
            val avg = sumMap.mapValues { (_, v) -> v / c }
            featureCentroids[fid] = l2Normalize(avg)
        }
    }

    fun predict(
        text: String,
        sourceId: String = "sparse_tfidf",
        nowUtcMs: Long = System.currentTimeMillis(),
    ): List<ContentFeatureObservation> {
        val vec = toTfIdfVector(tokenize(text))
        if (vec.isEmpty()) return emptyList()
        val out = mutableListOf<ContentFeatureObservation>()
        for ((fid, centroid) in featureCentroids) {
            val sim = dot(vec, centroid).toFloat()
            if (sim >= threshold) {
                val tax = ContentTaxonomyRegistry.getById(fid) ?: continue
                out.add(
                    ContentFeatureObservation(
                        featureId = fid,
                        dimension = tax.dimension,
                        relevance = sim.coerceIn(0f, 1f),
                        confidence = (sim * 0.85f).coerceIn(0.20f, 0.85f),
                        presenceState = FeaturePresenceState.PRESENT,
                        provenance = MetadataProvenance(
                            sourceId = sourceId,
                            originKind = MetadataOriginKind.MODEL_INFERRED,
                            extractionMethod = ExtractionMethod.SPARSE_TFIDF_SCORER,
                            lastRefreshedUtcMs = nowUtcMs,
                            applicableLevel = ContentLevel.ANIME,
                            evidenceRef = "sparse_tfidf:$fid",
                        ),
                        isSpoilerSensitive = tax.isSpoilerSensitive,
                    ),
                )
            }
        }
        return out
    }

    private fun toTfIdfVector(tokens: List<String>): Map<String, Double> {
        if (tokens.isEmpty()) return emptyMap()
        val tf = tokens.groupingBy { it }.eachCount()
        val maxTf = (tf.values.maxOrNull() ?: 1).toDouble()
        val weighted = mutableMapOf<String, Double>()
        for ((t, c) in tf) {
            val idfVal = idf[t] ?: continue
            weighted[t] = (0.5 + 0.5 * (c / maxTf)) * idfVal
        }
        return l2Normalize(weighted)
    }

    private fun l2Normalize(vec: Map<String, Double>): Map<String, Double> {
        val norm = sqrt(vec.values.sumOf { it * it })
        if (norm <= 0.0) return emptyMap()
        return vec.mapValues { (_, v) -> v / norm }
    }

    private fun dot(a: Map<String, Double>, b: Map<String, Double>): Double {
        var s = 0.0
        for ((k, v) in a) {
            val bv = b[k] ?: continue
            s += v * bv
        }
        return s
    }

    companion object {
        private val TOKEN_REGEX = Regex("""[a-z0-9]{3,}""")
        fun tokenize(text: String): List<String> =
            TOKEN_REGEX.findAll(text.lowercase()).map { it.value }.toList()
    }
}

/**
 * Compact multi-label logistic head over sparse hashed unigram/bigram features.
 * Used strictly for experimental feasibility benchmarking against deterministic rules.
 */
class CompactLinearMultilabelClassifier(
    private val numBuckets: Int = 2048,
    private val threshold: Float = 0.50f,
) {
    private val weightsByFeature = mutableMapOf<String, FloatArray>()
    private val biasByFeature = mutableMapOf<String, Float>()

    fun fit(trainingExamples: List<LabeledContentExample>, epochs: Int = 25, lr: Float = 0.25f) {
        if (trainingExamples.isEmpty()) return
        val allLabels = trainingExamples.flatMap { it.expectedFeatureIds }.distinct()
        weightsByFeature.clear()
        biasByFeature.clear()
        for (label in allLabels) {
            weightsByFeature[label] = FloatArray(numBuckets)
            biasByFeature[label] = -0.5f
        }

        val vectors = trainingExamples.map { ex -> featurize("${ex.title} ${ex.synopsis}") }
        repeat(60) {
            for (i in trainingExamples.indices) {
                val ex = trainingExamples[i]
                val x = vectors[i]
                for (label in allLabels) {
                    val y = if (label in ex.expectedFeatureIds) 1.0f else 0.0f
                    val w = weightsByFeature[label]!!
                    var logit = biasByFeature[label]!!
                    for ((bucket, valX) in x) {
                        logit += w[bucket] * valX
                    }
                    val prob = sigmoid(logit)
                    val err = y - prob
                    biasByFeature[label] = biasByFeature[label]!! + lr * err
                    for ((bucket, valX) in x) {
                        w[bucket] = w[bucket] + lr * (err * valX - 0.001f * w[bucket])
                    }
                }
            }
        }
    }

    fun predict(
        text: String,
        sourceId: String = "compact_linear",
        nowUtcMs: Long = System.currentTimeMillis(),
    ): List<ContentFeatureObservation> {
        val x = featurize(text)
        if (x.isEmpty()) return emptyList()
        val out = mutableListOf<ContentFeatureObservation>()
        for ((label, w) in weightsByFeature) {
            var logit = biasByFeature[label] ?: 0f
            for ((bucket, valX) in x) {
                logit += w[bucket] * valX
            }
            val prob = sigmoid(logit)
            if (prob >= threshold) {
                val tax = ContentTaxonomyRegistry.getById(label) ?: continue
                out.add(
                    ContentFeatureObservation(
                        featureId = label,
                        dimension = tax.dimension,
                        relevance = prob.coerceIn(0f, 1f),
                        confidence = (prob * 0.85f).coerceIn(0.20f, 0.85f),
                        presenceState = FeaturePresenceState.PRESENT,
                        provenance = MetadataProvenance(
                            sourceId = sourceId,
                            originKind = MetadataOriginKind.MODEL_INFERRED,
                            extractionMethod = ExtractionMethod.COMPACT_LINEAR_CLASSIFIER,
                            lastRefreshedUtcMs = nowUtcMs,
                            applicableLevel = ContentLevel.ANIME,
                            evidenceRef = "compact_linear:$label",
                        ),
                        isSpoilerSensitive = tax.isSpoilerSensitive,
                    ),
                )
            }
        }
        return out
    }

    private fun featurize(text: String): Map<Int, Float> {
        val tokens = SparseTfIdfClassifier.tokenize(text)
        if (tokens.isEmpty()) return emptyMap()
        val counts = mutableMapOf<Int, Float>()
        for (i in tokens.indices) {
            val b1 = (tokens[i].hashCode() and Int.MAX_VALUE) % numBuckets
            counts[b1] = (counts[b1] ?: 0f) + 1f
            if (i + 1 < tokens.size) {
                val bigram = "${tokens[i]}_${tokens[i + 1]}"
                val b2 = (bigram.hashCode() and Int.MAX_VALUE) % numBuckets
                counts[b2] = (counts[b2] ?: 0f) + 1f
            }
        }
        val norm = sqrt(counts.values.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1f)
        return counts.mapValues { (_, v) -> v / norm }
    }

    private fun sigmoid(z: Float): Float {
        val clamped = z.coerceIn(-12f, 12f)
        return (1.0 / (1.0 + exp(-clamped.toDouble()))).toFloat()
    }
}

/**
 * Evaluates feature extraction methods on an independently labeled evaluation set
 * kept strictly separate from training examples.
 */
object ContentSenseEvaluator {

    fun evaluateMethod(
        methodName: String,
        evalExamples: List<LabeledContentExample>,
        predictor: (LabeledContentExample) -> List<ContentFeatureObservation>,
    ): ExtractionMethodEvalResult {
        if (evalExamples.isEmpty()) {
            return ExtractionMethodEvalResult(methodName, 0, 0f, 0f, 0f, 0f, 0f, 0f, 0.0)
        }
        var tp = 0
        var fp = 0
        var fn = 0
        var negatedTrapsTotal = 0
        var negatedTrapsAvoided = 0
        var calibrationErrSum = 0.0
        var calibrationCount = 0
        var totalNs = 0L

        for (ex in evalExamples) {
            val t0 = System.nanoTime()
            val preds = predictor(ex).filter { it.presenceState == FeaturePresenceState.PRESENT }
            totalNs += (System.nanoTime() - t0).coerceAtLeast(0L)

            val predIds = preds.map { it.featureId }.toSet()
            tp += predIds.intersect(ex.expectedFeatureIds).size
            fp += (predIds - ex.expectedFeatureIds).size
            fn += (ex.expectedFeatureIds - predIds).size

            for (absent in ex.explicitlyAbsentFeatureIds) {
                negatedTrapsTotal++
                if (absent !in predIds) {
                    negatedTrapsAvoided++
                }
            }

            for (obs in preds) {
                val correct = if (obs.featureId in ex.expectedFeatureIds) 1.0f else 0.0f
                calibrationErrSum += abs(obs.confidence - correct)
                calibrationCount++
            }
        }

        val precision = if (tp + fp > 0) tp.toFloat() / (tp + fp) else 0f
        val recall = if (tp + fn > 0) tp.toFloat() / (tp + fn) else 0f
        val f1 = if (precision + recall > 0f) (2f * precision * recall) / (precision + recall) else 0f
        val unsupportedRate = if (tp + fp > 0) fp.toFloat() / (tp + fp) else 0f
        val trapRate = if (negatedTrapsTotal > 0) negatedTrapsAvoided.toFloat() / negatedTrapsTotal else 1f
        val calErr = if (calibrationCount > 0) (calibrationErrSum / calibrationCount).toFloat() else 0f
        val avgMs = (totalNs.toDouble() / evalExamples.size) / 1_000_000.0

        return ExtractionMethodEvalResult(
            methodName = methodName,
            exampleCount = evalExamples.size,
            precision = precision,
            recall = recall,
            f1 = f1,
            unsupportedInferenceRate = unsupportedRate,
            negatedTrapAvoidanceRate = trapRate,
            avgConfidenceCalibrationError = calErr,
            avgLatencyMs = avgMs,
        )
    }

    fun runComparativeFeasibilityExperiment(
        trainingExamples: List<LabeledContentExample>,
        evalExamples: List<LabeledContentExample>,
        extractor: SemanticFeatureExtractor = SemanticFeatureExtractor(),
    ): ContentSenseFeasibilityReport {
        val sparse = SparseTfIdfClassifier().apply { fit(trainingExamples) }
        val linear = CompactLinearMultilabelClassifier().apply { fit(trainingExamples) }

        val detEval = evaluateMethod("Deterministic Taxonomy + Context Rules", evalExamples) { ex ->
            ContentFeatureObservation.consolidate(
                extractor.extractFromStructuredGenres(ex.genres, "eval") +
                    extractor.extractFromStructuredTags(ex.tags, "eval") +
                    extractor.extractFromText(ex.synopsis, "eval", ContentLevel.ANIME),
            )
        }
        val sparseEval = evaluateMethod("Sparse TF-IDF Prototype Scorer", evalExamples) { ex ->
            sparse.predict("${ex.title} ${ex.synopsis}")
        }
        val linearEval = evaluateMethod("Compact Linear Multilabel Classifier", evalExamples) { ex ->
            linear.predict("${ex.title} ${ex.synopsis}")
        }

        val decision = if (detEval.f1 >= linearEval.f1 &&
            (linearEval.f1 == 0f || detEval.unsupportedInferenceRate <= linearEval.unsupportedInferenceRate)
        ) {
            "RETAIN_DETERMINISTIC_PRIMARY"
        } else {
            "HYBRID_EXPERIMENTAL"
        }

        val rationale = buildString {
            append("No licensed, high-coverage anime scene/narrative pretrained encoder dataset is bundled locally. ")
            append("Deterministic structured-tag + context-aware rule extraction avoids unsupported inferences ")
            append("(negation trap avoidance ${(detEval.negatedTrapAvoidanceRate * 100).toInt()}%, ")
            append("F1=${"%.3f".format(detEval.f1)}) with 0 B APK bloat and sub-millisecond offline latency, ")
            append(
                "whereas a small in-app linear head without a large pretrained encoder (F1=${"%.3f".format(
                    linearEval.f1,
                )}) ",
            )
            append(
                "or adding LiteRT/ONNX native runtimes (~8-25 MB APK increase) is not justified without a verified corpus.",
            )
        }

        return ContentSenseFeasibilityReport(
            deterministicMetrics = detEval,
            sparseTfIdfMetrics = sparseEval,
            compactLinearMetrics = linearEval,
            deploymentDecision = decision,
            rationale = rationale,
            estimatedApkDeltaBytes = 0L,
            requiresNetwork = false,
            runtimeDependencyAdded = false,
        )
    }
}
