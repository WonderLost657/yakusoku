package tachiyomi.domain.tasterank.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.ml.LinearRankerModel
import tachiyomi.domain.tasterank.model.RankedTasteCandidate
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankRequest
import kotlin.math.ln
import kotlin.system.measureNanoTime

@Serializable
data class TasteRankEvalMetrics(
    val methodName: String,
    val precisionAtK: Float,
    val recallAtK: Float,
    val ndcgAtK: Float,
    val mrr: Float,
    val pairwiseAccuracy: Float,
    val intraListDiversity: Float,
    val noveltyRate: Float,
    val franchiseRepetitionRate: Float,
    val explicitComplianceRate: Float,
    val stabilityJaccard: Float,
    val explanationGroundingRate: Float,
    val avgLatencyMs: Double,
)

@Serializable
data class TasteRankEvaluationSuiteReport(
    val k: Int,
    val scenarioCount: Int,
    val baselineComparisons: List<TasteRankEvalMetrics>,
    val ablationComparisons: List<TasteRankEvalMetrics>,
)

/**
 * Reproducible offline evaluation scenario with explicit positive and negative judgments.
 * Never treats unobserved candidates as negative labels.
 */
data class TasteRankEvalScenario(
    val id: String,
    val profile: TasteFusionProfile,
    val candidates: List<TasteRankCandidateInput>,
    val request: TasteRankRequest = TasteRankRequest(limit = 10),
    val relevantPositiveKeys: Set<String>,
    val judgedNegativeKeys: Set<String> = emptySet(),
    val legacyOrderKeys: List<String>? = null, // Optional LocalAnimeRecommendationEngine comparison order
)

/**
 * Evaluates TasteRank against baselines and component ablations on identical catalogue & profile snapshots.
 */
class TasteRankEvaluator(
    private val engine: TasteRankEngine = TasteRankEngine(),
) {

    fun evaluateSuite(
        scenarios: List<TasteRankEvalScenario>,
        k: Int = 5,
        optionalLearnedModel: LinearRankerModel? = null,
    ): TasteRankEvaluationSuiteReport {
        val baselines = mutableListOf<TasteRankEvalMetrics>()
        baselines.add(evalMethod("popularity_baseline", scenarios, k) { sc -> rankByPopularity(sc) })
        if (scenarios.any { it.legacyOrderKeys != null }) {
            baselines.add(evalMethod("legacy_local_recommendation_engine", scenarios, k) { sc -> rankByLegacyKeys(sc) })
        }
        baselines.add(evalMethod("basic_genre_similarity", scenarios, k) { sc -> rankByBasicGenreSimilarity(sc) })
        baselines.add(
            evalMethod("contentsense_similarity_only", scenarios, k) { sc ->
                rankByContentSenseSimilarity(sc)
            },
        )
        baselines.add(
            evalMethod("tastefusion_raw_adapter_only", scenarios, k) { sc ->
                rankByRawTasteFusionAdapter(sc)
            },
        )
        baselines.add(
            evalMethod("tasterank_statistical_full", scenarios, k) { sc ->
                engine.rank(sc.candidates, sc.profile, sc.request).ranked
            },
        )
        if (optionalLearnedModel != null) {
            baselines.add(
                evalMethod("tasterank_learned_residual", scenarios, k) { sc ->
                    engine.rank(
                        candidates = sc.candidates,
                        profile = sc.profile,
                        request = sc.request,
                        engineMode = TasteRankEngineMode.TASTERANK_LEARNED,
                        learnedRanker = optionalLearnedModel,
                        requireProductionMlGate = false,
                    ).ranked
                },
            )
        }

        // Ablation studies
        val noMmrEngine = TasteRankEngine(
            reranker = TasteRankReranker(),
        )
        fun engineWith(config: ScoringCalibrationConfig) = TasteRankEngine(
            scorer = TasteRankStatisticalScorer(calibration = config),
        )
        val ablations = listOf(
            evalMethod("ablation_no_long_term_preferences", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useLongTermPreferences = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_recent_interest", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useRecentPreferences = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_character_preferences", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useCharacterPreferences = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_narrative_features", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useNarrativeFeatures = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_conditional_refinement", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useConditionalPreferences = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_negative_penalties", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useNegativePenalties = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_hierarchical_dedup", scenarios, k) { sc ->
                val rawCandidates = sc.candidates.map { c ->
                    val rawSignals = c.content.rawObservations.map { obs ->
                        tachiyomi.domain.tasterank.model.DeduplicatedFeatureSignal(
                            featureId = obs.featureId,
                            dimension = obs.dimension,
                            displayName = obs.featureId.substringAfter('.').replace('_', ' '),
                            rawWeight = obs.relevance,
                            deduplicatedWeight = obs.relevance,
                            normalizedWeight = obs.relevance,
                            confidence = obs.confidence,
                            isSpoilerSensitive = obs.isSpoilerSensitive,
                        )
                    }
                    if (rawSignals.isEmpty()) c else c.copy(content = c.content.copy(deduplicatedFeatures = rawSignals))
                }
                engine.rank(rawCandidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_confidence_weighting", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useConfidenceWeighting = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_quality_priors", scenarios, k) { sc ->
                engineWith(
                    ScoringCalibrationConfig(useQualityPriors = false),
                ).rank(sc.candidates, sc.profile, sc.request).ranked
            },
            evalMethod("ablation_no_mmr_diversity", scenarios, k) { sc ->
                noMmrEngine.rank(sc.candidates, sc.profile, sc.request.copy(diversityLambda = 0.95f)).ranked
            },
        )

        return TasteRankEvaluationSuiteReport(
            k = k,
            scenarioCount = scenarios.size,
            baselineComparisons = baselines,
            ablationComparisons = ablations,
        )
    }

    private fun evalMethod(
        name: String,
        scenarios: List<TasteRankEvalScenario>,
        k: Int,
        runner: (TasteRankEvalScenario) -> List<RankedTasteCandidate>,
    ): TasteRankEvalMetrics {
        if (scenarios.isEmpty()) {
            return TasteRankEvalMetrics(name, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 0f, 0.0)
        }

        var precSum = 0.0
        var recSum = 0.0
        var ndcgSum = 0.0
        var mrrSum = 0.0
        var pairOk = 0
        var pairTot = 0
        var divSum = 0.0
        var novSum = 0.0
        var repSum = 0.0
        var expOk = 0
        var expTot = 0
        var stabSum = 0.0
        var groundOk = 0
        var groundTot = 0
        var totalNs = 0L

        for (sc in scenarios) {
            lateinit var ranked: List<RankedTasteCandidate>
            totalNs += measureNanoTime { ranked = runner(sc) }
            val secondRun = runner(sc)

            val topK = ranked.take(k)
            val topKeys = topK.map { it.candidate.content.canonicalAnimeKey }
            val secondKeys = secondRun.take(k).map { it.candidate.content.canonicalAnimeKey }

            // Stability (deterministic)
            val unionSize = (topKeys.toSet() + secondKeys.toSet()).size
            stabSum +=
                if (unionSize > 0) topKeys.toSet().intersect(secondKeys.toSet()).size.toDouble() / unionSize else 1.0

            // Precision / Recall / MRR / NDCG using explicit positive judgments (NOT treating unobserved as negative)
            val hits = topKeys.count { it in sc.relevantPositiveKeys }
            precSum += hits.toDouble() / k.coerceAtLeast(1)
            recSum += if (sc.relevantPositiveKeys.isNotEmpty()) hits.toDouble() / sc.relevantPositiveKeys.size else 0.0

            val firstHitIdx = topKeys.indexOfFirst { it in sc.relevantPositiveKeys }
            mrrSum += if (firstHitIdx >= 0) 1.0 / (firstHitIdx + 1) else 0.0

            var dcg = 0.0
            for ((idx, key) in topKeys.withIndex()) {
                if (key in sc.relevantPositiveKeys) {
                    dcg += 1.0 / (ln(idx + 2.0) / ln(2.0))
                }
            }
            var idcg = 0.0
            val idealCount = minOf(k, sc.relevantPositiveKeys.size)
            for (idx in 0 until idealCount) {
                idcg += 1.0 / (ln(idx + 2.0) / ln(2.0))
            }
            ndcgSum += if (idcg > 0.0) dcg / idcg else 0.0

            // Pairwise accuracy between judged positives & judged negatives only
            val posMap = ranked.mapIndexed { idx, r -> r.candidate.content.canonicalAnimeKey to idx }.toMap()
            for (posKey in sc.relevantPositiveKeys) {
                for (negKey in sc.judgedNegativeKeys) {
                    pairTot++
                    val pIdx = posMap[posKey] ?: Int.MAX_VALUE
                    val nIdx = posMap[negKey] ?: Int.MAX_VALUE
                    if (pIdx < nIdx) pairOk++
                }
            }

            // Intra-list diversity (1 - avg pairwise cosine)
            if (topK.size >= 2) {
                var simSum = 0.0
                var pairs = 0
                for (i in topK.indices) {
                    for (j in i + 1 until topK.size) {
                        pairs++
                        simSum +=
                            cosine(topK[i].candidate.content.sparseL2Vector, topK[j].candidate.content.sparseL2Vector)
                    }
                }
                divSum += 1.0 - (simSum / pairs)
            } else {
                divSum += 1.0
            }

            // Franchise repetition
            val roots = topK.map { it.candidate.content.franchiseRoot }
            repSum += if (roots.isNotEmpty()) 1.0 - (roots.distinct().size.toDouble() / roots.size) else 0.0

            // Novelty
            novSum += if (topK.isNotEmpty()) topK.map { it.breakdown.noveltyScore.toDouble() }.average() else 0.0

            // Explicit exclusion compliance
            expTot++
            val violated = ranked.any { item ->
                val kId = item.candidate.content.canonicalAnimeKey
                kId in sc.profile.explicitPreferences.notInterestedAnimeKeys ||
                    item.candidate.content.deduplicatedFeatures.any {
                        it.normalizedWeight >= 0.25f &&
                            sc.profile.explicitPreferences.polarityForFeature(it.featureId) ==
                            ExplicitPreferencePolarity.HARD_EXCLUDED
                    }
            }
            if (!violated) expOk++

            // Explanation grounding check (verifies non-empty, spoiler-safe, and evidence-backed claims)
            for (item in topK) {
                groundTot++
                val exp = item.explanation
                val evidenceBacked = when (exp.primaryReasonTag) {
                    "explicit_match" -> exp.supportingFeatures.isNotEmpty() &&
                        item.breakdown.explicitEffectsApplied.any { it.startsWith("Preferred:") }
                    "conditional_combination" -> exp.conditionalNotes.isNotEmpty()
                    "multi_feature_match", "single_feature_match" -> exp.supportingFeatures.isNotEmpty()
                    else -> true
                }
                if (exp.summary.isNotBlank() && exp.isSpoilerSafe && evidenceBacked) {
                    groundOk++
                }
            }
        }

        val n = scenarios.size.toDouble()
        return TasteRankEvalMetrics(
            methodName = name,
            precisionAtK = (precSum / n).toFloat(),
            recallAtK = (recSum / n).toFloat(),
            ndcgAtK = (ndcgSum / n).toFloat(),
            mrr = (mrrSum / n).toFloat(),
            pairwiseAccuracy = if (pairTot > 0) pairOk.toFloat() / pairTot else 1f,
            intraListDiversity = (divSum / n).toFloat(),
            noveltyRate = (novSum / n).toFloat(),
            franchiseRepetitionRate = (repSum / n).toFloat(),
            explicitComplianceRate = if (expTot > 0) expOk.toFloat() / expTot else 1f,
            stabilityJaccard = (stabSum / n).toFloat(),
            explanationGroundingRate = if (groundTot > 0) groundOk.toFloat() / groundTot else 1f,
            avgLatencyMs = (totalNs / 1_000_000.0) / n,
        )
    }

    private fun rankByPopularity(sc: TasteRankEvalScenario): List<RankedTasteCandidate> {
        return sc.candidates
            .sortedByDescending { it.content.communityScoreNormalized ?: 0.5f }
            .take(sc.request.limit)
            .mapIndexed { idx, c ->
                wrapSimple(c, sc.profile, c.content.communityScoreNormalized ?: 0.5f, idx, "popularity")
            }
    }

    private fun rankByLegacyKeys(sc: TasteRankEvalScenario): List<RankedTasteCandidate> {
        val byKey = sc.candidates.associateBy { it.content.canonicalAnimeKey }
        val ordered = sc.legacyOrderKeys.orEmpty().mapNotNull { byKey[it] }
        return ordered.take(sc.request.limit).mapIndexed { idx, c ->
            wrapSimple(c, sc.profile, 1f / (idx + 1), idx, "legacy")
        }
    }

    private fun rankByBasicGenreSimilarity(sc: TasteRankEvalScenario): List<RankedTasteCandidate> {
        val posGenres = sc.profile.featurePreferences.values
            .filter { it.dimension == TaxonomyDimension.GENRE && it.affinity > 0f }
            .associate { it.featureId to it.affinity }
        return sc.candidates.sortedByDescending { c ->
            c.content.deduplicatedFeatures
                .filter { it.dimension == TaxonomyDimension.GENRE }
                .sumOf { ((posGenres[it.featureId] ?: 0f) * it.normalizedWeight).toDouble() }
        }.take(sc.request.limit).mapIndexed { idx, c -> wrapSimple(c, sc.profile, 0.5f, idx, "basic_genre") }
    }

    private fun rankByContentSenseSimilarity(sc: TasteRankEvalScenario): List<RankedTasteCandidate> {
        val posAll = sc.profile.featurePreferences.values
            .filter { it.affinity > 0f }
            .associate { it.featureId to it.affinity }
        return sc.candidates.sortedByDescending { c ->
            cosine(c.content.sparseL2Vector, posAll)
        }.take(sc.request.limit).mapIndexed { idx, c -> wrapSimple(c, sc.profile, 0.5f, idx, "contentsense_sim") }
    }

    private fun rankByRawTasteFusionAdapter(sc: TasteRankEvalScenario): List<RankedTasteCandidate> {
        val adapter = tachiyomi.domain.tastefusion.service.TasteFusionRankAdapter(sc.profile)
        return sc.candidates.sortedByDescending { c ->
            val vec = c.content.deduplicatedFeatures.associate { it.featureId to it.normalizedWeight }
            val score = adapter.scoreContentVector(vec, c.content.characterIds, c.content.canonicalAnimeKey)
            if (score.isHardExcluded) -10f else score.netAffinityScore
        }.take(sc.request.limit).mapIndexed { idx, c -> wrapSimple(c, sc.profile, 0.5f, idx, "tastefusion_adapter") }
    }

    private fun wrapSimple(
        c: TasteRankCandidateInput,
        profile: TasteFusionProfile,
        score: Float,
        rank: Int,
        algo: String,
    ): RankedTasteCandidate {
        return RankedTasteCandidate(
            candidate = c,
            breakdown = tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown(
                candidateId = c.content.candidateId,
                canonicalAnimeKey = c.content.canonicalAnimeKey,
                finalScore = score,
                statisticalScore = score,
                profileRevision = profile.profileRevision,
                algorithmVersion = algo,
            ),
            explanation = tachiyomi.domain.tasterank.model.TasteRankExplanation(
                summary = "Baseline recommendation.",
                primaryReasonTag = algo,
                isSpoilerSafe = true,
            ),
            rank = rank,
        )
    }

    private fun cosine(a: Map<String, Float>, b: Map<String, Float>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for ((k, v) in a) {
            na += v * v
            val bv = b[k] ?: continue
            dot += v * bv
        }
        for (v in b.values) nb += v * v
        val d = kotlin.math.sqrt(na) * kotlin.math.sqrt(nb)
        return if (d > 1e-8) (dot / d).coerceIn(0.0, 1.0) else 0.0
    }
}
