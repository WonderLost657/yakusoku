package tachiyomi.domain.tasterank.service

import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.ml.ArtifactValidationResult
import tachiyomi.domain.tasterank.ml.DeepResidualMlpRankerModel
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.ml.TasteRankFeatureSchemaV1
import tachiyomi.domain.tasterank.ml.TasteRankLearnedRanker
import tachiyomi.domain.tasterank.model.CandidatePoolStats
import tachiyomi.domain.tasterank.model.EligibilityDecision
import tachiyomi.domain.tasterank.model.RankedTasteCandidate
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankResult
import tachiyomi.domain.tasterank.model.TasteRankSchema
import kotlin.math.sqrt

/**
 * Top-level deterministic TasteRank recommendation engine (Phase 1E).
 *
 * Unites:
 * 1. Multi-channel candidate retrieval & installment-preserving canonical deduplication.
 * 2. Confidence-aware statistical ranking with TasteFusion & ContentSense signals.
 * 3. Conditional preference refinement & negative/explicit preference enforcement.
 * 4. Optional bounded learned-ranker residual (`final = clamp(stat + 0.15 * mlResidual)`),
 *    strictly gated by artifact validation and never overriding safety/exclusions.
 * 5. Deterministic MMR relevance-diversity re-ranking.
 * 6. Evidence-backed, spoiler-safe explanation generation.
 */
class TasteRankEngine(
    private val retriever: MultiChannelCandidateRetriever = MultiChannelCandidateRetriever(),
    private val scorer: TasteRankStatisticalScorer = TasteRankStatisticalScorer(),
    private val reranker: TasteRankReranker = TasteRankReranker(),
    private val explainer: TasteRankExplainer = TasteRankExplainer(),
) {

    fun rank(
        candidates: List<TasteRankCandidateInput>,
        profile: TasteFusionProfile,
        request: TasteRankRequest = TasteRankRequest(),
        engineMode: TasteRankEngineMode = TasteRankEngineMode.TASTERANK_STATISTICAL,
        modelArtifact: SerializedModelArtifact? = null,
        learnedRanker: TasteRankLearnedRanker? = null,
        recentShownKeys: Set<String> = emptySet(),
        requireProductionMlGate: Boolean = true,
        recentShownCounts: Map<String, Int> = emptyMap(),
        studioAffinities: Map<String, Float> = emptyMap(),
    ): TasteRankResult {
        if (candidates.isEmpty() || request.limit <= 0) {
            return TasteRankResult(
                ranked = emptyList(),
                isPersonalized = false,
                engineMode = engineMode,
                algorithmVersion = TasteRankSchema.ALGORITHM_VERSION,
                profileRevision = profile.profileRevision,
                poolStats = CandidatePoolStats(rawInputCount = candidates.size),
            )
        }

        // 1. Validate optional ML model if TASTERANK_LEARNED requested
        var activeMlModel: TasteRankLearnedRanker? = null
        var fallbackReason: String? = null
        if (engineMode == TasteRankEngineMode.TASTERANK_LEARNED) {
            if (modelArtifact != null) {
                when (
                    val res = ModelArtifactValidator.validate(
                        modelArtifact,
                        requireProductionGate = requireProductionMlGate,
                    )
                ) {
                    is ArtifactValidationResult.Valid -> activeMlModel = res.model
                    is ArtifactValidationResult.Invalid -> fallbackReason = "ml_artifact_rejected:${res.reason}"
                }
            } else if (learnedRanker != null) {
                if (learnedRanker.schemaVersion == TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION &&
                    learnedRanker.schemaHash == TasteRankFeatureSchemaV1.SCHEMA_HASH &&
                    !requireProductionMlGate
                ) {
                    activeMlModel = learnedRanker
                } else {
                    fallbackReason = "ml_unvalidated_or_schema_mismatch"
                }
            } else {
                fallbackReason = "ml_artifact_missing"
            }
        }

        // 2. Multi-channel retrieval & canonical installment-preserving deduplication
        val retrieved = retriever.retrieve(candidates, profile, request)

        // Build positive profile L2 vector, library franchise roots & studio affinities once per rank call
        val positiveL2 = buildPositiveProfileL2(profile, request)
        val libraryFranchiseRoots = buildLibraryFranchiseRoots(candidates, profile)
        val resolvedStudioAffinities = TasteRankStatisticalScorer.buildStudioAffinities(
            candidates = candidates,
            profile = profile,
            extra = studioAffinities,
        )

        // 3. Statistical scoring (+ optional bounded ML residual on eligible candidates)
        val scoredEligible =
            ArrayList<Pair<TasteRankCandidateInput, tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown>>(
                retrieved.candidates.size,
            )

        for (cand in retrieved.candidates) {
            var bd = scorer.score(
                candidate = cand,
                profile = profile,
                request = request,
                positiveProfileL2 = positiveL2,
                libraryFranchiseRoots = libraryFranchiseRoots,
                recentShownKeys = recentShownKeys,
                recentShownCounts = recentShownCounts,
                studioAffinities = resolvedStudioAffinities,
            )
            if (bd.eligibility != EligibilityDecision.ELIGIBLE) continue

            if (activeMlModel != null) {
                val featVec = TasteRankFeatureSchemaV1.extract(cand, bd, profile, request)
                val rawRes = activeMlModel.predictResidual(featVec)
                val blendWeight = if (activeMlModel is DeepResidualMlpRankerModel) {
                    DEEP_MLP_RESIDUAL_WEIGHT
                } else {
                    ML_RESIDUAL_WEIGHT
                }
                val residual = if (rawRes.isNaN() || rawRes.isInfinite()) {
                    0f
                } else {
                    (blendWeight * rawRes).coerceIn(-blendWeight, blendWeight)
                }
                val finalScore = (bd.statisticalScore + residual).coerceIn(0f, 1f)
                bd = bd.copy(
                    learnedResidual = residual,
                    finalScore = finalScore,
                    algorithmVersion = TasteRankSchema.ML_ALGORITHM_VERSION,
                )
            }
            scoredEligible.add(cand to bd)
        }

        if (scoredEligible.isEmpty()) {
            return TasteRankResult(
                ranked = emptyList(),
                isPersonalized = false,
                engineMode = engineMode,
                algorithmVersion = if (activeMlModel !=
                    null
                ) {
                    TasteRankSchema.ML_ALGORITHM_VERSION
                } else {
                    TasteRankSchema.ALGORITHM_VERSION
                },
                profileRevision = profile.profileRevision,
                poolStats = retrieved.stats.copy(eligibleCount = 0, returnedCount = 0),
                mlModelActive = activeMlModel != null,
                fallbackReason = fallbackReason,
            )
        }

        // 4. Deterministic MMR re-ranking
        val reranked = reranker.rerank(scoredEligible, request)

        val isColdStart = profile.isColdStart &&
            profile.featurePreferences.isEmpty() &&
            profile.explicitPreferences.preferredFeatureIds.isEmpty() &&
            profile.explicitPreferences.favoriteAnimeKeys.isEmpty()

        // 5. Evidence-grounded explanations
        val rankedItems = reranked.mapIndexed { idx, item ->
            val explanation = explainer.explain(
                candidate = item.candidate,
                breakdown = item.breakdown,
                request = request,
                libraryFranchiseRoots = libraryFranchiseRoots,
                isColdStart = isColdStart,
            )
            RankedTasteCandidate(
                candidate = item.candidate,
                breakdown = item.breakdown,
                explanation = explanation,
                rank = idx,
            )
        }

        val hasPersonalization = !isColdStart &&
            rankedItems.any {
                it.breakdown.positiveMatches.isNotEmpty() ||
                    it.breakdown.explicitEffectsApplied.isNotEmpty() ||
                    it.breakdown.semanticSimilarity >= 0.25f
            }

        return TasteRankResult(
            ranked = rankedItems,
            isPersonalized = hasPersonalization,
            engineMode = engineMode,
            algorithmVersion = if (activeMlModel !=
                null
            ) {
                TasteRankSchema.ML_ALGORITHM_VERSION
            } else {
                TasteRankSchema.ALGORITHM_VERSION
            },
            profileRevision = profile.profileRevision,
            poolStats = retrieved.stats.copy(
                eligibleCount = scoredEligible.size,
                returnedCount = rankedItems.size,
            ),
            mlModelActive = activeMlModel != null,
            fallbackReason = fallbackReason,
        )
    }

    private fun buildPositiveProfileL2(
        profile: TasteFusionProfile,
        request: TasteRankRequest,
    ): Map<String, Float> {
        val recentBlend = when (request.context) {
            RecommendationContext.RECENT_INTERESTS -> 0.75f
            RecommendationContext.REWATCH_SUGGESTIONS -> 0.15f
            else -> 0.30f
        }
        val raw = HashMap<String, Double>()
        for ((fid, fp) in profile.featurePreferences) {
            if (fp.status == PreferenceStatus.UNKNOWN) continue
            val recAff = if (fp.recentConfidence >= 0.20f) fp.recentAffinity else fp.longTermAffinity
            val effAff = (1f - recentBlend) * fp.longTermAffinity + recentBlend * recAff
            if (effAff <= 0f) continue
            raw[fid] = (effAff * fp.confidence).toDouble()
        }
        for (fid in profile.explicitPreferences.preferredFeatureIds) {
            raw[fid] = maxOf(raw[fid] ?: 0.0, 0.85)
        }
        if (raw.isEmpty()) return emptyMap()
        var normSq = 0.0
        for (v in raw.values) normSq += v * v
        val norm = sqrt(normSq)
        if (norm <= 1e-8) return emptyMap()
        return raw.mapValues { (it.value / norm).toFloat() }
    }

    private fun buildLibraryFranchiseRoots(
        candidates: List<TasteRankCandidateInput>,
        profile: TasteFusionProfile,
    ): Set<String> {
        val roots = HashSet<String>()
        for (c in candidates) {
            if (c.isInLibrary || c.isCompleted || c.isFavorite) {
                roots.add(c.content.franchiseRoot)
            }
        }
        return roots
    }

    companion object {
        const val ML_RESIDUAL_WEIGHT: Float = 0.15f
        const val DEEP_MLP_RESIDUAL_WEIGHT: Float = 0.22f
    }
}
