package tachiyomi.domain.tasterank.ml

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.model.LanguageAvailabilityStatus
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankSchema
import tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown
import tachiyomi.domain.ytie.model.YtieContentRef
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tanh

object TasteRankFeatureSchemaV1 {
    const val FEATURE_SCHEMA_VERSION: Int = TasteRankSchema.FEATURE_SCHEMA_VERSION
    const val FEATURE_DIM: Int = TasteRankSchema.FEATURE_DIM

    val FEATURE_NAMES: List<String> = listOf(
        // [0..15] Core statistical & preference signals
        "statistical_score",
        "long_term_affinity",
        "recent_affinity",
        "explicit_effect",
        "narrative_compatibility",
        "storytelling_compatibility",
        "character_compatibility",
        "conditional_contribution",
        "negative_penalty",
        "semantic_similarity",
        "known_preference_coverage",
        "overall_confidence",
        "candidate_mean_confidence",
        "freshness_prior",
        "quality_prior",
        "novelty_score",
        // [16..23] Language & context indicators
        "lang_confirmed_compatible",
        "lang_confirmed_incompatible",
        "lang_unknown",
        "lang_pref_sub_or_dub",
        "ctx_personalized_discovery",
        "ctx_recent_interests",
        "ctx_similar_anime",
        "ctx_seasonal_or_franchise",
        // [24..39] Per-dimension affinity & coverage (8 dimensions x 2)
        "dim_genre_aff", "dim_genre_cov",
        "dim_theme_aff", "dim_theme_cov",
        "dim_char_aff", "dim_char_cov",
        "dim_story_aff", "dim_story_cov",
        "dim_setting_aff", "dim_setting_cov",
        "dim_scene_aff", "dim_scene_cov",
        "dim_tone_aff", "dim_tone_cov",
        "dim_format_aff", "dim_format_cov",
        // [40..51] Profile maturity, candidate structure, & history context
        "profile_is_cold_start",
        "profile_log_evidence",
        "profile_log_anime",
        "candidate_log_features",
        "candidate_is_airing",
        "candidate_is_tv",
        "candidate_is_movie",
        "candidate_is_sequel",
        "candidate_in_library_planned",
        "candidate_previously_considered",
        "candidate_is_favorite",
        "candidate_is_rewatched",
        // [52..63] Missingness indicators (prevent missing == negative conflation)
        "missing_genres",
        "missing_synopsis",
        "missing_structured_tags",
        "missing_characters",
        "missing_scenes",
        "missing_community_score",
        "missing_year",
        "missing_language_meta",
        "low_metadata_coverage",
        "low_preference_coverage",
        "has_explicit_preferred_match",
        "has_explicit_disliked_match",
    )

    val SCHEMA_HASH: String = YtieContentRef.sha256(
        "v$FEATURE_SCHEMA_VERSION|$FEATURE_DIM|${FEATURE_NAMES.joinToString(",")}",
    ).take(16)

    init {
        require(FEATURE_NAMES.size == FEATURE_DIM) {
            "Feature schema mismatch: ${FEATURE_NAMES.size} != $FEATURE_DIM"
        }
    }

    fun extract(
        candidate: TasteRankCandidateInput,
        breakdown: TasteRankScoreBreakdown,
        profile: TasteFusionProfile,
        request: TasteRankRequest,
    ): FloatArray {
        val v = FloatArray(FEATURE_DIM)
        val c = candidate.content

        v[0] = breakdown.statisticalScore.sanitize01()
        v[1] = breakdown.longTermAffinity.sanitizeSigned()
        v[2] = breakdown.recentAffinity.sanitizeSigned()
        v[3] = breakdown.explicitEffect.sanitizeSigned()
        v[4] = breakdown.narrativeCompatibility.sanitizeSigned()
        v[5] = breakdown.storytellingCompatibility.sanitizeSigned()
        v[6] = breakdown.characterCompatibility.sanitizeSigned()
        v[7] = (breakdown.conditionalContribution / 0.22f).sanitizeSigned()
        v[8] = breakdown.negativePenalty.sanitize01()
        v[9] = breakdown.semanticSimilarity.sanitize01()
        v[10] = breakdown.knownPreferenceCoverage.sanitize01()
        v[11] = breakdown.overallConfidence.sanitize01()
        v[12] = c.meanFeatureConfidence.sanitize01()
        v[13] = breakdown.freshnessPrior.sanitize01()
        v[14] = breakdown.qualityPrior.sanitize01()
        v[15] = breakdown.noveltyScore.sanitize01()

        v[16] = if (breakdown.languageStatus == LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE) 1f else 0f
        v[17] = if (breakdown.languageStatus == LanguageAvailabilityStatus.CONFIRMED_INCOMPATIBLE) 1f else 0f
        v[18] = if (breakdown.languageStatus == LanguageAvailabilityStatus.UNKNOWN) 1f else 0f
        v[19] = if (request.languageMode != LanguageCompatibilityMode.NO_PREFERENCE) 1f else 0f
        v[20] = if (request.context == RecommendationContext.PERSONALIZED_DISCOVERY) 1f else 0f
        v[21] = if (request.context == RecommendationContext.RECENT_INTERESTS) 1f else 0f
        v[22] = if (request.context == RecommendationContext.SIMILAR_ANIME) 1f else 0f
        v[23] = if (request.context == RecommendationContext.SEASONAL ||
            request.context == RecommendationContext.RELATED_FRANCHISE
        ) {
            1f
        } else {
            0f
        }

        val dims = TaxonomyDimension.entries
        for ((idx, dim) in dims.withIndex()) {
            val dimFeats = c.deduplicatedFeatures.filter { it.dimension == dim }
            if (dimFeats.isNotEmpty()) {
                var wSum = 0.0
                var affSum = 0.0
                var known = 0
                for (sig in dimFeats) {
                    val fp = profile.featurePreferences[sig.featureId]
                    if (fp != null && fp.status != PreferenceStatus.UNKNOWN) {
                        known++
                        val w = sig.normalizedWeight * sig.confidence * (0.3 + 0.7 * fp.confidence)
                        wSum += w
                        affSum += fp.affinity * w
                    }
                }
                v[24 + idx * 2] = if (wSum > 0.0) (affSum / (wSum + 0.25)).toFloat().sanitizeSigned() else 0f
                v[24 + idx * 2 + 1] = (known.toFloat() / dimFeats.size.toFloat()).sanitize01()
            }
        }

        v[40] = if (profile.isColdStart) 1f else 0f
        v[41] = (ln(1.0 + profile.stats.totalActiveEvidenceCount) / 6.0).toFloat().sanitize01()
        v[42] = (ln(1.0 + profile.stats.supportingAnimeCount) / 5.0).toFloat().sanitize01()
        v[43] = (ln(1.0 + c.deduplicatedFeatures.size) / 3.5).toFloat().sanitize01()
        v[44] = if (c.isAiring) 1f else 0f
        v[45] = if (c.format.equals("TV", ignoreCase = true)) 1f else 0f
        v[46] = if (c.format.equals("MOVIE", ignoreCase = true)) 1f else 0f
        v[47] = if ((c.seasonOrdinal ?: 1) > 1) 1f else 0f
        v[48] =
            if (candidate.watchStatus == tachiyomi.domain.tasterank.model.CandidateWatchStatus
                    .IN_LIBRARY_PLANNED
            ) {
                1f
            } else {
                0f
            }
        v[49] = if (candidate.isPreviouslyConsidered) 1f else 0f
        v[50] = if (candidate.isFavorite) 1f else 0f
        v[51] = if (candidate.isRewatched) 1f else 0f

        v[52] = if (c.genres.isEmpty()) 1f else 0f
        v[53] = if (!c.hasSynopsis) 1f else 0f
        v[54] = if (!c.hasStructuredTags) 1f else 0f
        v[55] = if (c.characterIds.isEmpty()) 1f else 0f
        v[56] = if (c.verifiedSceneCount == 0) 1f else 0f
        v[57] = if (c.communityScoreNormalized == null) 1f else 0f
        v[58] = if (c.year == null) 1f else 0f
        v[59] = if (c.languageMetadata.confirmedDubAvailable == null &&
            c.languageMetadata.confirmedSubAvailable == null
        ) {
            1f
        } else {
            0f
        }
        v[60] = if (c.metadataCoverage < 0.35f) 1f else 0f
        v[61] = if (breakdown.knownPreferenceCoverage < 0.35f) 1f else 0f
        v[62] = if (breakdown.explicitEffect > 0.05f) 1f else 0f
        v[63] = if (breakdown.explicitEffect < -0.05f) 1f else 0f

        return v
    }

    private fun Float.sanitize01(): Float = if (isNaN() || isInfinite()) 0f else coerceIn(0f, 1f)
    private fun Float.sanitizeSigned(): Float = if (isNaN() || isInfinite()) 0f else coerceIn(-1f, 1f)
}

interface TasteRankLearnedRanker {
    val modelId: String
    val schemaVersion: Int
    val schemaHash: String
    fun predictResidual(features: FloatArray): Float
}

class LinearRankerModel(
    override val modelId: String,
    val weights: FloatArray,
    val bias: Float,
    override val schemaVersion: Int = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
    override val schemaHash: String = TasteRankFeatureSchemaV1.SCHEMA_HASH,
) : TasteRankLearnedRanker {
    init {
        require(weights.size == TasteRankFeatureSchemaV1.FEATURE_DIM) {
            "Expected ${TasteRankFeatureSchemaV1.FEATURE_DIM} weights, got ${weights.size}"
        }
    }

    override fun predictResidual(features: FloatArray): Float {
        if (features.size != weights.size) return 0f
        var acc = bias.toDouble()
        for (i in weights.indices) {
            val f = features[i]
            if (f.isNaN() || f.isInfinite()) return 0f
            acc += weights[i].toDouble() * f.toDouble()
        }
        return tanh(acc).toFloat().coerceIn(-1f, 1f)
    }
}

class CompactMlpRankerModel(
    override val modelId: String,
    val inputDim: Int,
    val hiddenDim: Int,
    val w1: FloatArray,
    val b1: FloatArray,
    val w2: FloatArray,
    val b2: Float,
    override val schemaVersion: Int = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
    override val schemaHash: String = TasteRankFeatureSchemaV1.SCHEMA_HASH,
) : TasteRankLearnedRanker {
    init {
        require(inputDim == TasteRankFeatureSchemaV1.FEATURE_DIM)
        require(hiddenDim > 0)
        require(w1.size == inputDim * hiddenDim)
        require(b1.size == hiddenDim)
        require(w2.size == hiddenDim)
    }

    override fun predictResidual(features: FloatArray): Float {
        if (features.size != inputDim) return 0f
        for (f in features) {
            if (f.isNaN() || f.isInfinite()) return 0f
        }
        var out = b2.toDouble()
        for (h in 0 until hiddenDim) {
            var z = b1[h].toDouble()
            val offset = h * inputDim
            for (i in 0 until inputDim) {
                z += w1[offset + i].toDouble() * features[i].toDouble()
            }
            val act = if (z > 0.0) z else 0.0 // ReLU
            out += w2[h].toDouble() * act
        }
        return tanh(out).toFloat().coerceIn(-1f, 1f)
    }
}

@Serializable
data class SerializedModelArtifact(
    val magic: String = ARTIFACT_MAGIC,
    val modelKind: String, // "LINEAR" or "MLP"
    val modelId: String,
    val schemaVersion: Int,
    val schemaHash: String,
    val inputDim: Int,
    val hiddenDim: Int = 0,
    val weights: List<Float>,
    val biases: List<Float>,
    val checksumSha256: String,
    val genuineLabelCount: Int = 0,
    val holdoutNdcgGain: Float = 0f,
    val holdoutPairwiseGain: Float = 0f,
    val isValidatedForProduction: Boolean = false,
    val trainedAtUtcMs: Long = 0L,
) {
    companion object {
        const val ARTIFACT_MAGIC: String = "TASTERANK_ML_V1"

        fun computeChecksum(
            modelKind: String,
            modelId: String,
            schemaVersion: Int,
            schemaHash: String,
            inputDim: Int,
            hiddenDim: Int,
            weights: List<Float>,
            biases: List<Float>,
        ): String {
            val payload = buildString {
                append(ARTIFACT_MAGIC).append('|')
                append(modelKind).append('|')
                append(modelId).append('|')
                append(schemaVersion).append('|')
                append(schemaHash).append('|')
                append(inputDim).append('|')
                append(hiddenDim).append('|')
                weights.forEach { append("%.6f".format(it)).append(',') }
                append('|')
                biases.forEach { append("%.6f".format(it)).append(',') }
            }
            return YtieContentRef.sha256(payload)
        }
    }
}

sealed interface ArtifactValidationResult {
    data class Valid(
        val model: TasteRankLearnedRanker,
        val artifact: SerializedModelArtifact,
    ) : ArtifactValidationResult
    data class Invalid(val reason: String) : ArtifactValidationResult
}

object ModelArtifactValidator {

    private val json = Json { ignoreUnknownKeys = true }

    const val MIN_GENUINE_SAMPLES_LINEAR: Int = 120
    const val MIN_GENUINE_SAMPLES_MLP: Int = 500

    fun decodeAndValidate(
        rawJson: String,
        requireProductionGate: Boolean = true,
    ): ArtifactValidationResult {
        val artifact = runCatching { json.decodeFromString<SerializedModelArtifact>(rawJson) }
            .getOrElse { return ArtifactValidationResult.Invalid("corrupt_json:${it.message}") }
        return validate(artifact, requireProductionGate)
    }

    fun validate(
        artifact: SerializedModelArtifact,
        requireProductionGate: Boolean = true,
    ): ArtifactValidationResult {
        if (artifact.magic != SerializedModelArtifact.ARTIFACT_MAGIC) {
            return ArtifactValidationResult.Invalid("invalid_magic")
        }
        if (artifact.schemaVersion != TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION) {
            return ArtifactValidationResult.Invalid("incompatible_schema_version:${artifact.schemaVersion}")
        }
        if (artifact.schemaHash != TasteRankFeatureSchemaV1.SCHEMA_HASH) {
            return ArtifactValidationResult.Invalid("incompatible_schema_hash")
        }
        if (artifact.inputDim != TasteRankFeatureSchemaV1.FEATURE_DIM) {
            return ArtifactValidationResult.Invalid("incompatible_input_dim:${artifact.inputDim}")
        }
        if (artifact.weights.any { it.isNaN() || it.isInfinite() } ||
            artifact.biases.any { it.isNaN() || it.isInfinite() }
        ) {
            return ArtifactValidationResult.Invalid("non_finite_parameters")
        }
        val expectedChecksum = SerializedModelArtifact.computeChecksum(
            modelKind = artifact.modelKind,
            modelId = artifact.modelId,
            schemaVersion = artifact.schemaVersion,
            schemaHash = artifact.schemaHash,
            inputDim = artifact.inputDim,
            hiddenDim = artifact.hiddenDim,
            weights = artifact.weights,
            biases = artifact.biases,
        )
        if (artifact.checksumSha256 != expectedChecksum) {
            return ArtifactValidationResult.Invalid("checksum_mismatch")
        }

        if (requireProductionGate) {
            val minSamples = if (artifact.modelKind == "MLP") MIN_GENUINE_SAMPLES_MLP else MIN_GENUINE_SAMPLES_LINEAR
            if (!artifact.isValidatedForProduction) {
                return ArtifactValidationResult.Invalid("not_validated_for_production")
            }
            if (artifact.genuineLabelCount < minSamples) {
                return ArtifactValidationResult
                    .Invalid("insufficient_genuine_samples:${artifact.genuineLabelCount}<$minSamples")
            }
            if (artifact.holdoutNdcgGain <= 0f || artifact.holdoutPairwiseGain <= 0f) {
                return ArtifactValidationResult.Invalid("no_holdout_improvement")
            }
        }

        return when (artifact.modelKind) {
            "LINEAR" -> {
                if (artifact.weights.size != artifact.inputDim || artifact.biases.size != 1) {
                    ArtifactValidationResult.Invalid("invalid_linear_dimensions")
                } else {
                    ArtifactValidationResult.Valid(
                        model = LinearRankerModel(
                            modelId = artifact.modelId,
                            weights = artifact.weights.toFloatArray(),
                            bias = artifact.biases[0],
                            schemaVersion = artifact.schemaVersion,
                            schemaHash = artifact.schemaHash,
                        ),
                        artifact = artifact,
                    )
                }
            }
            "MLP" -> {
                val h = artifact.hiddenDim
                val expectedW = artifact.inputDim * h + h
                val expectedB = h + 1
                if (h <= 0 || artifact.weights.size != expectedW || artifact.biases.size != expectedB) {
                    ArtifactValidationResult.Invalid("invalid_mlp_dimensions")
                } else {
                    val w1 = artifact.weights.subList(0, artifact.inputDim * h).toFloatArray()
                    val w2 = artifact.weights.subList(artifact.inputDim * h, expectedW).toFloatArray()
                    val b1 = artifact.biases.subList(0, h).toFloatArray()
                    val b2 = artifact.biases[h]
                    ArtifactValidationResult.Valid(
                        model = CompactMlpRankerModel(
                            modelId = artifact.modelId,
                            inputDim = artifact.inputDim,
                            hiddenDim = h,
                            w1 = w1,
                            b1 = b1,
                            w2 = w2,
                            b2 = b2,
                            schemaVersion = artifact.schemaVersion,
                            schemaHash = artifact.schemaHash,
                        ),
                        artifact = artifact,
                    )
                }
            }
            else -> ArtifactValidationResult.Invalid("unknown_model_kind:${artifact.modelKind}")
        }
    }

    fun encode(artifact: SerializedModelArtifact): String = json.encodeToString(artifact)
}

@Serializable
enum class LabelProvenanceKind {
    EXPLICIT_CONFIRMED_FEEDBACK,
    EXPLICIT_USER_RATING,
    EXPLICIT_FAVORITE,
    NOISY_IMPLICIT_OBSERVATION,
    IMPORTED_EXTERNAL,
    HEURISTIC_OR_SYNTHETIC,
}

data class LabeledRankingExample(
    val queryId: String,
    val canonicalAnimeKey: String,
    val features: FloatArray,
    val statisticalScore: Float,
    val relevanceLabel: Float, // [0, 1] where 1 = strongly preferred, 0 = disliked/rejected
    val timestampUtcMs: Long,
    val provenance: LabelProvenanceKind,
)

@Serializable
data class GenuineLabelAuditReport(
    val totalObserved: Int,
    val genuineUsableCount: Int,
    val noisyImplicitCount: Int,
    val heuristicOrSyntheticCount: Int,
    val sufficientForLinear: Boolean,
    val sufficientForMlp: Boolean,
    val summary: String,
)

@Serializable
data class TrainingWorkflowResult(
    val trained: Boolean,
    val modelKind: String,
    val genuineSampleCount: Int,
    val trainCount: Int,
    val validationCount: Int,
    val testCount: Int,
    val baselineHoldoutPairwiseAcc: Float,
    val candidateHoldoutPairwiseAcc: Float,
    val baselineHoldoutNdcg: Float,
    val candidateHoldoutNdcg: Float,
    val activatedForProduction: Boolean,
    val artifact: SerializedModelArtifact? = null,
    val reason: String,
)

/**
 * Reproducible chronological offline trainer for optional TasteRank learned models.
 *
 * Refuses to train production models on heuristic/synthetic labels or insufficient sample counts.
 */
class TasteRankOfflineTrainer {

    fun auditLabels(examples: List<LabeledRankingExample>): GenuineLabelAuditReport {
        val genuine = examples.count {
            it.provenance == LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK ||
                it.provenance == LabelProvenanceKind.EXPLICIT_USER_RATING ||
                it.provenance == LabelProvenanceKind.EXPLICIT_FAVORITE
        }
        val noisy = examples.count { it.provenance == LabelProvenanceKind.NOISY_IMPLICIT_OBSERVATION }
        val synthetic = examples.count { it.provenance == LabelProvenanceKind.HEURISTIC_OR_SYNTHETIC }
        return GenuineLabelAuditReport(
            totalObserved = examples.size,
            genuineUsableCount = genuine,
            noisyImplicitCount = noisy,
            heuristicOrSyntheticCount = synthetic,
            sufficientForLinear = genuine >= ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR,
            sufficientForMlp = genuine >= ModelArtifactValidator.MIN_GENUINE_SAMPLES_MLP,
            summary = if (genuine < ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR) {
                "Insufficient genuine labels ($genuine < ${ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR}); " +
                    "deferring learned model training."
            } else {
                "Genuine labels=$genuine sufficient for chronological linear evaluation."
            },
        )
    }

    fun trainChronological(
        examples: List<LabeledRankingExample>,
        allowTestOnlyTraining: Boolean = false,
        preferMlpIfEligible: Boolean = false,
        nowUtcMs: Long = 0L,
    ): TrainingWorkflowResult {
        val eligible = examples.filter { ex ->
            ex.features.size == TasteRankFeatureSchemaV1.FEATURE_DIM &&
                (
                    allowTestOnlyTraining ||
                        (
                            ex.provenance == LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK ||
                                ex.provenance == LabelProvenanceKind.EXPLICIT_USER_RATING ||
                                ex.provenance == LabelProvenanceKind.EXPLICIT_FAVORITE
                            )
                    )
        }.sortedBy { it.timestampUtcMs }

        val genuineCount = examples.count {
            it.provenance == LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK ||
                it.provenance == LabelProvenanceKind.EXPLICIT_USER_RATING ||
                it.provenance == LabelProvenanceKind.EXPLICIT_FAVORITE
        }

        if (!allowTestOnlyTraining && genuineCount < ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR) {
            return TrainingWorkflowResult(
                trained = false,
                modelKind = "NONE",
                genuineSampleCount = genuineCount,
                trainCount = 0,
                validationCount = 0,
                testCount = 0,
                baselineHoldoutPairwiseAcc = 0f,
                candidateHoldoutPairwiseAcc = 0f,
                baselineHoldoutNdcg = 0f,
                candidateHoldoutNdcg = 0f,
                activatedForProduction = false,
                reason =
                "Deferred: genuine labels ($genuineCount) below minimum " +
                    "(${ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR}).",
            )
        }

        if (eligible.size < 20) {
            return TrainingWorkflowResult(
                trained = false,
                modelKind = "NONE",
                genuineSampleCount = genuineCount,
                trainCount = 0,
                validationCount = 0,
                testCount = 0,
                baselineHoldoutPairwiseAcc = 0f,
                candidateHoldoutPairwiseAcc = 0f,
                baselineHoldoutNdcg = 0f,
                candidateHoldoutNdcg = 0f,
                activatedForProduction = false,
                reason = "Too few examples (${eligible.size}) for chronological split.",
            )
        }

        // Strict chronological split: 70% train, 15% val, 15% untouched test
        val trainEnd = (eligible.size * 0.70).toInt().coerceIn(10, eligible.size - 4)
        val valEnd = (eligible.size * 0.85).toInt().coerceIn(trainEnd + 2, eligible.size - 2)
        val train = eligible.subList(0, trainEnd)
        val valSet = eligible.subList(trainEnd, valEnd)
        val testSet = eligible.subList(valEnd, eligible.size)

        val useMlp = preferMlpIfEligible && genuineCount >= ModelArtifactValidator.MIN_GENUINE_SAMPLES_MLP
        val linear = trainRegularizedLinearPairwise(train, epochs = 40, lr = 0.04, l2 = 0.01)
        val model: TasteRankLearnedRanker = if (useMlp) {
            trainCompactMlpPairwise(train, hiddenDim = 32, epochs = 30, lr = 0.02, l2 = 0.005)
        } else {
            linear
        }

        // Evaluate holdout test set using residual blend: stat + 0.15 * mlResidual
        val basePairAcc = pairwiseAccuracy(testSet) { it.statisticalScore }
        val candPairAcc = pairwiseAccuracy(testSet) {
            (it.statisticalScore + 0.15f * model.predictResidual(it.features)).coerceIn(0f, 1f)
        }
        val baseNdcg = meanNdcgAtK(testSet, k = 10) { it.statisticalScore }
        val candNdcg = meanNdcgAtK(testSet, k = 10) {
            (it.statisticalScore + 0.15f * model.predictResidual(it.features)).coerceIn(0f, 1f)
        }

        val ndcgGain = candNdcg - baseNdcg
        val pairGain = candPairAcc - basePairAcc
        val minRequired =
            if (useMlp) {
                ModelArtifactValidator.MIN_GENUINE_SAMPLES_MLP
            } else {
                ModelArtifactValidator
                    .MIN_GENUINE_SAMPLES_LINEAR
            }
        val productionValid = !allowTestOnlyTraining &&
            genuineCount >= minRequired &&
            ndcgGain > 0.005f &&
            pairGain > 0.005f

        val artifact = when (model) {
            is LinearRankerModel -> {
                val wList = model.weights.toList()
                val bList = listOf(model.bias)
                SerializedModelArtifact(
                    modelKind = "LINEAR",
                    modelId = model.modelId,
                    schemaVersion = model.schemaVersion,
                    schemaHash = model.schemaHash,
                    inputDim = TasteRankFeatureSchemaV1.FEATURE_DIM,
                    hiddenDim = 0,
                    weights = wList,
                    biases = bList,
                    checksumSha256 = SerializedModelArtifact.computeChecksum(
                        "LINEAR",
                        model.modelId,
                        model.schemaVersion,
                        model.schemaHash,
                        TasteRankFeatureSchemaV1.FEATURE_DIM,
                        0,
                        wList,
                        bList,
                    ),
                    genuineLabelCount = genuineCount,
                    holdoutNdcgGain = ndcgGain,
                    holdoutPairwiseGain = pairGain,
                    isValidatedForProduction = productionValid,
                    trainedAtUtcMs = nowUtcMs,
                )
            }
            is CompactMlpRankerModel -> {
                val wList = model.w1.toList() + model.w2.toList()
                val bList = model.b1.toList() + model.b2
                SerializedModelArtifact(
                    modelKind = "MLP",
                    modelId = model.modelId,
                    schemaVersion = model.schemaVersion,
                    schemaHash = model.schemaHash,
                    inputDim = model.inputDim,
                    hiddenDim = model.hiddenDim,
                    weights = wList,
                    biases = bList,
                    checksumSha256 = SerializedModelArtifact.computeChecksum(
                        "MLP",
                        model.modelId,
                        model.schemaVersion,
                        model.schemaHash,
                        model.inputDim,
                        model.hiddenDim,
                        wList,
                        bList,
                    ),
                    genuineLabelCount = genuineCount,
                    holdoutNdcgGain = ndcgGain,
                    holdoutPairwiseGain = pairGain,
                    isValidatedForProduction = productionValid,
                    trainedAtUtcMs = nowUtcMs,
                )
            }
            else -> null
        }

        return TrainingWorkflowResult(
            trained = true,
            modelKind = if (useMlp) "MLP" else "LINEAR",
            genuineSampleCount = genuineCount,
            trainCount = train.size,
            validationCount = valSet.size,
            testCount = testSet.size,
            baselineHoldoutPairwiseAcc = basePairAcc,
            candidateHoldoutPairwiseAcc = candPairAcc,
            baselineHoldoutNdcg = baseNdcg,
            candidateHoldoutNdcg = candNdcg,
            activatedForProduction = productionValid,
            artifact = artifact,
            reason = if (productionValid) {
                "Validated chronological holdout improvement (NDCG +${"%.4f".format(ndcgGain)}, PairAcc " +
                    "+${"%.4f".format(pairGain)})."
            } else {
                "Trained offline artifact only; production gate not met (genuine=$genuineCount, ndcgGain=$ndcgGain, " +
                    "pairGain=$pairGain)."
            },
        )
    }

    private fun trainRegularizedLinearPairwise(
        train: List<LabeledRankingExample>,
        epochs: Int,
        lr: Double,
        l2: Double,
    ): LinearRankerModel {
        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        val w = DoubleArray(dim)
        var b = 0.0

        val byQuery = train.groupBy { it.queryId }.values.toList()
        repeat(epochs) {
            for (group in byQuery) {
                val positives = group.filter { it.relevanceLabel >= 0.65f }
                val negatives = group.filter { it.relevanceLabel <= 0.45f }
                if (positives.isEmpty() || negatives.isEmpty()) {
                    // Pointwise residual fit when no pairs exist in group
                    for (ex in group) {
                        val pred = 0.5 + 0.5 * tanh(dot(w, ex.features) + b)
                        val err = pred - ex.relevanceLabel
                        for (i in 0 until dim) {
                            w[i] -= lr * (err * ex.features[i] + l2 * w[i])
                        }
                        b -= lr * err
                    }
                    continue
                }
                for (pos in positives) {
                    for (neg in negatives) {
                        val sPos = pos.statisticalScore + 0.15 * tanh(dot(w, pos.features) + b)
                        val sNeg = neg.statisticalScore + 0.15 * tanh(dot(w, neg.features) + b)
                        val diff = (sPos - sNeg) * 6.0
                        val sig = 1.0 / (1.0 + exp(-diff.coerceIn(-20.0, 20.0)))
                        val grad = sig - 1.0 // logistic pairwise loss gradient
                        for (i in 0 until dim) {
                            val dFeat = pos.features[i] - neg.features[i]
                            w[i] -= lr * (grad * dFeat + l2 * w[i])
                        }
                    }
                }
            }
        }
        return LinearRankerModel(
            modelId = "tasterank-linear-v1",
            weights = FloatArray(dim) { w[it].toFloat() },
            bias = b.toFloat(),
        )
    }

    private fun trainCompactMlpPairwise(
        train: List<LabeledRankingExample>,
        hiddenDim: Int,
        epochs: Int,
        lr: Double,
        l2: Double,
    ): CompactMlpRankerModel {
        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        // Deterministic pseudo-random initialization (fixed seed, small scale)
        var seed = 42L
        fun nextInit(): Double {
            seed = (seed * 6364136223846793005L + 1442695040888963407L)
            val norm = ((seed ushr 16) and 0xFFFF).toDouble() / 65535.0 - 0.5
            return norm * 0.1
        }
        val w1 = DoubleArray(dim * hiddenDim) { nextInit() }
        val b1 = DoubleArray(hiddenDim)
        val w2 = DoubleArray(hiddenDim) { nextInit() }
        var b2 = 0.0

        val hAct = DoubleArray(hiddenDim)
        repeat(epochs) {
            for (ex in train) {
                for (h in 0 until hiddenDim) {
                    var z = b1[h]
                    val off = h * dim
                    for (i in 0 until dim) z += w1[off + i] * ex.features[i]
                    hAct[h] = if (z > 0.0) z else 0.0
                }
                var outRaw = b2
                for (h in 0 until hiddenDim) outRaw += w2[h] * hAct[h]
                val res = tanh(outRaw)
                val pred = (ex.statisticalScore + 0.15 * res).coerceIn(0.0, 1.0)
                val dLoss = (pred - ex.relevanceLabel) * 0.15 * (1.0 - res * res)

                for (h in 0 until hiddenDim) {
                    val dh = dLoss * w2[h]
                    w2[h] -= lr * (dLoss * hAct[h] + l2 * w2[h])
                    if (hAct[h] > 0.0) {
                        val off = h * dim
                        for (i in 0 until dim) {
                            w1[off + i] -= lr * (dh * ex.features[i] + l2 * w1[off + i])
                        }
                        b1[h] -= lr * dh
                    }
                }
                b2 -= lr * dLoss
            }
        }
        return CompactMlpRankerModel(
            modelId = "tasterank-mlp-${dim}x${hiddenDim}x1-v1",
            inputDim = dim,
            hiddenDim = hiddenDim,
            w1 = FloatArray(w1.size) { w1[it].toFloat() },
            b1 = FloatArray(b1.size) { b1[it].toFloat() },
            w2 = FloatArray(w2.size) { w2[it].toFloat() },
            b2 = b2.toFloat(),
        )
    }

    private fun dot(w: DoubleArray, x: FloatArray): Double {
        var s = 0.0
        for (i in w.indices) s += w[i] * x[i]
        return s
    }

    private fun pairwiseAccuracy(
        items: List<LabeledRankingExample>,
        scorer: (LabeledRankingExample) -> Float,
    ): Float {
        var correct = 0
        var total = 0
        for (group in items.groupBy { it.queryId }.values) {
            for (i in group.indices) {
                for (j in i + 1 until group.size) {
                    val a = group[i]
                    val b = group[j]
                    if (kotlin.math.abs(a.relevanceLabel - b.relevanceLabel) < 0.15f) continue
                    total++
                    val sa = scorer(a)
                    val sb = scorer(b)
                    if ((a.relevanceLabel > b.relevanceLabel && sa > sb) ||
                        (b.relevanceLabel > a.relevanceLabel && sb > sa)
                    ) {
                        correct++
                    }
                }
            }
        }
        return if (total > 0) correct.toFloat() / total.toFloat() else 0.5f
    }

    private fun meanNdcgAtK(
        items: List<LabeledRankingExample>,
        k: Int,
        scorer: (LabeledRankingExample) -> Float,
    ): Float {
        val groups = items.groupBy { it.queryId }.values
        if (groups.isEmpty()) return 0f
        var sum = 0.0
        var count = 0
        for (group in groups) {
            val ranked = group.sortedByDescending { scorer(it) }.take(k)
            val ideal = group.sortedByDescending { it.relevanceLabel }.take(k)
            var dcg = 0.0
            var idcg = 0.0
            for (idx in ranked.indices) {
                dcg += ranked[idx].relevanceLabel / (ln(idx + 2.0) / ln(2.0))
            }
            for (idx in ideal.indices) {
                idcg += ideal[idx].relevanceLabel / (ln(idx + 2.0) / ln(2.0))
            }
            if (idcg > 1e-8) {
                sum += dcg / idcg
                count++
            }
        }
        return if (count > 0) (sum / count).toFloat() else 0f
    }
}
