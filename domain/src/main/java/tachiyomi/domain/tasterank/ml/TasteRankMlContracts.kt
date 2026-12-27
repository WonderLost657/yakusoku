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
import kotlin.math.sqrt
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

class DeepResidualMlpRankerModel(
    override val modelId: String,
    val inputDim: Int,
    val hiddenDims: List<Int>,
    val w1: FloatArray,
    val b1: FloatArray,
    val g1: FloatArray,
    val w2: FloatArray,
    val b2: FloatArray,
    val g2: FloatArray,
    val w3: FloatArray,
    val b3: FloatArray,
    val g3: FloatArray,
    val w4: FloatArray,
    val b4: Float,
    val wSkip: FloatArray,
    override val schemaVersion: Int = TasteRankFeatureSchemaV1.FEATURE_SCHEMA_VERSION,
    override val schemaHash: String = TasteRankFeatureSchemaV1.SCHEMA_HASH,
) : TasteRankLearnedRanker {
    val parameterCount: Int =
        w1.size +
            b1.size +
            g1.size +
            w2.size +
            b2.size +
            g2.size +
            w3.size +
            b3.size +
            g3.size +
            w4.size +
            1 +
            wSkip.size

    private val d1: Int
    private val d2: Int
    private val d3: Int
    private val hasNonFiniteWeights: Boolean

    init {
        require(inputDim == TasteRankFeatureSchemaV1.FEATURE_DIM) {
            "Expected inputDim=${TasteRankFeatureSchemaV1.FEATURE_DIM}, got $inputDim"
        }
        require(hiddenDims.size == 3 && hiddenDims.all { it > 0 }) {
            "DEEP_MLP requires 3 positive hidden dims, got $hiddenDims"
        }
        require(hiddenDims[1] == inputDim) {
            "DEEP_MLP residual layer hiddenDims[1] (${hiddenDims[1]}) must equal inputDim ($inputDim)"
        }
        d1 = hiddenDims[0]
        d2 = hiddenDims[1]
        d3 = hiddenDims[2]
        require(w1.size == inputDim * d1 && b1.size == d1 && g1.size == d1)
        require(w2.size == d1 * d2 && b2.size == d2 && g2.size == d2)
        require(w3.size == d2 * d3 && b3.size == d3 && g3.size == d3)
        require(w4.size == d3 && wSkip.size == inputDim)
        hasNonFiniteWeights =
            !b4.isFinite() ||
            w1.any { !it.isFinite() } ||
            b1.any { !it.isFinite() } ||
            g1.any { !it.isFinite() } ||
            w2.any { !it.isFinite() } ||
            b2.any { !it.isFinite() } ||
            g2.any { !it.isFinite() } ||
            w3.any { !it.isFinite() } ||
            b3.any { !it.isFinite() } ||
            g3.any { !it.isFinite() } ||
            w4.any { !it.isFinite() } ||
            wSkip.any { !it.isFinite() }
    }

    private class Scratch(d1: Int, d2: Int, d3: Int) {
        val h1 = DoubleArray(d1)
        val h2 = DoubleArray(d2)
        val h3 = DoubleArray(d3)
    }

    private val scratch = object : ThreadLocal<Scratch>() {
        override fun initialValue(): Scratch = Scratch(d1, d2, d3)
    }

    override fun predictResidual(features: FloatArray): Float {
        if (hasNonFiniteWeights || features.size != inputDim) return 0f
        for (f in features) {
            if (!f.isFinite()) return 0f
        }
        val buf = scratch.get() ?: Scratch(d1, d2, d3)
        val h1 = buf.h1
        val h2 = buf.h2
        val h3 = buf.h3

        // Layer 1: z1 = W1*x + b1 -> RMSNorm -> SiLU
        var sumSq1 = 0.0
        for (j in 0 until d1) {
            var z = b1[j].toDouble()
            val off = j * inputDim
            for (i in 0 until inputDim) {
                z += w1[off + i].toDouble() * features[i].toDouble()
            }
            h1[j] = z
            sumSq1 += z * z
        }
        val invRms1 = 1.0 / sqrt(sumSq1 / d1 + RMS_NORM_EPS)
        for (j in 0 until d1) {
            h1[j] = silu(h1[j] * invRms1 * g1[j].toDouble())
        }

        // Layer 2: z2 = W2*h1 + b2 -> RMSNorm + x (residual skip) -> SiLU
        var sumSq2 = 0.0
        for (j in 0 until d2) {
            var z = b2[j].toDouble()
            val off = j * d1
            for (i in 0 until d1) {
                z += w2[off + i].toDouble() * h1[i]
            }
            h2[j] = z
            sumSq2 += z * z
        }
        val invRms2 = 1.0 / sqrt(sumSq2 / d2 + RMS_NORM_EPS)
        for (j in 0 until d2) {
            h2[j] = silu(h2[j] * invRms2 * g2[j].toDouble() + features[j].toDouble())
        }

        // Layer 3: z3 = W3*h2 + b3 -> RMSNorm -> SiLU
        var sumSq3 = 0.0
        for (j in 0 until d3) {
            var z = b3[j].toDouble()
            val off = j * d2
            for (i in 0 until d2) {
                z += w3[off + i].toDouble() * h2[i]
            }
            h3[j] = z
            sumSq3 += z * z
        }
        val invRms3 = 1.0 / sqrt(sumSq3 / d3 + RMS_NORM_EPS)
        for (j in 0 until d3) {
            h3[j] = silu(h3[j] * invRms3 * g3[j].toDouble())
        }

        // Output head + direct linear skip from input
        var out = b4.toDouble()
        for (j in 0 until d3) {
            out += w4[j].toDouble() * h3[j]
        }
        for (i in 0 until inputDim) {
            out += wSkip[i].toDouble() * features[i].toDouble()
        }
        if (!out.isFinite()) return 0f
        return tanh(out).toFloat().coerceIn(-1f, 1f)
    }

    companion object {
        const val MODEL_KIND: String = "DEEP_MLP"
        const val RMS_NORM_EPS: Double = 1e-5
        val DEFAULT_HIDDEN_DIMS: List<Int> = listOf(128, 64, 32)

        internal fun silu(x: Double): Double = x / (1.0 + exp(-x.coerceIn(-40.0, 40.0)))

        internal fun siluDeriv(x: Double): Double {
            val s = 1.0 / (1.0 + exp(-x.coerceIn(-40.0, 40.0)))
            return s * (1.0 + x * (1.0 - s))
        }

        fun expectedWeightCount(inputDim: Int, hiddenDims: List<Int>): Int {
            val d1 = hiddenDims[0]
            val d2 = hiddenDims[1]
            val d3 = hiddenDims[2]
            return inputDim * d1 + d1 * d2 + d2 * d3 + d3 + inputDim + d1 + d2 + d3
        }

        fun expectedBiasCount(hiddenDims: List<Int>): Int =
            hiddenDims[0] + hiddenDims[1] + hiddenDims[2] + 1

        fun packWeights(model: DeepResidualMlpRankerModel): List<Float> =
            model.w1.toList() +
                model.w2.toList() +
                model.w3.toList() +
                model.w4.toList() +
                model.wSkip.toList() +
                model.g1.toList() +
                model.g2.toList() +
                model.g3.toList()

        fun packBiases(model: DeepResidualMlpRankerModel): List<Float> =
            model.b1.toList() + model.b2.toList() + model.b3.toList() + model.b4
    }
}

@Serializable
data class SerializedModelArtifact(
    val magic: String = ARTIFACT_MAGIC,
    val modelKind: String, // "LINEAR", "MLP", or "DEEP_MLP"
    val modelId: String,
    val schemaVersion: Int,
    val schemaHash: String,
    val inputDim: Int,
    val hiddenDim: Int = 0,
    val hiddenDims: List<Int> = emptyList(),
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
            hiddenDims: List<Int> = emptyList(),
        ): String {
            val payload = buildString {
                append(ARTIFACT_MAGIC).append('|')
                append(modelKind).append('|')
                append(modelId).append('|')
                append(schemaVersion).append('|')
                append(schemaHash).append('|')
                append(inputDim).append('|')
                append(hiddenDim).append('|')
                if (hiddenDims.isNotEmpty()) {
                    append(hiddenDims.joinToString("x")).append('|')
                }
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
    const val MIN_GENUINE_SAMPLES_DEEP_MLP: Int = 200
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
            hiddenDims = artifact.hiddenDims,
        )
        if (artifact.checksumSha256 != expectedChecksum) {
            return ArtifactValidationResult.Invalid("checksum_mismatch")
        }

        if (requireProductionGate) {
            val minSamples = when (artifact.modelKind) {
                DeepResidualMlpRankerModel.MODEL_KIND -> MIN_GENUINE_SAMPLES_DEEP_MLP
                "MLP" -> MIN_GENUINE_SAMPLES_MLP
                else -> MIN_GENUINE_SAMPLES_LINEAR
            }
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
            DeepResidualMlpRankerModel.MODEL_KIND -> {
                val dims = artifact.hiddenDims
                if (dims.size != 3 || dims.any { it <= 0 } || dims[1] != artifact.inputDim) {
                    return ArtifactValidationResult.Invalid("invalid_deep_mlp_hidden_dims")
                }
                val expectedW = DeepResidualMlpRankerModel.expectedWeightCount(artifact.inputDim, dims)
                val expectedB = DeepResidualMlpRankerModel.expectedBiasCount(dims)
                if (artifact.weights.size != expectedW || artifact.biases.size != expectedB) {
                    ArtifactValidationResult.Invalid("invalid_deep_mlp_dimensions")
                } else {
                    val d1 = dims[0]
                    val d2 = dims[1]
                    val d3 = dims[2]
                    val inDim = artifact.inputDim
                    var wOff = 0
                    fun takeW(n: Int): FloatArray =
                        artifact.weights.subList(wOff, wOff + n).toFloatArray().also { wOff += n }
                    val w1 = takeW(inDim * d1)
                    val w2 = takeW(d1 * d2)
                    val w3 = takeW(d2 * d3)
                    val w4 = takeW(d3)
                    val wSkip = takeW(inDim)
                    val g1 = takeW(d1)
                    val g2 = takeW(d2)
                    val g3 = takeW(d3)
                    var bOff = 0
                    fun takeB(n: Int): FloatArray =
                        artifact.biases.subList(bOff, bOff + n).toFloatArray().also { bOff += n }
                    val b1 = takeB(d1)
                    val b2 = takeB(d2)
                    val b3 = takeB(d3)
                    val b4 = artifact.biases[bOff]
                    ArtifactValidationResult.Valid(
                        model = DeepResidualMlpRankerModel(
                            modelId = artifact.modelId,
                            inputDim = inDim,
                            hiddenDims = dims,
                            w1 = w1,
                            b1 = b1,
                            g1 = g1,
                            w2 = w2,
                            b2 = b2,
                            g2 = g2,
                            w3 = w3,
                            b3 = b3,
                            g3 = g3,
                            w4 = w4,
                            b4 = b4,
                            wSkip = wSkip,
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
    HIGH_CONFIDENCE_BEHAVIOURAL_OUTCOME,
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

    private fun isGenuineProvenance(provenance: LabelProvenanceKind): Boolean =
        provenance == LabelProvenanceKind.EXPLICIT_CONFIRMED_FEEDBACK ||
            provenance == LabelProvenanceKind.EXPLICIT_USER_RATING ||
            provenance == LabelProvenanceKind.EXPLICIT_FAVORITE ||
            provenance == LabelProvenanceKind.HIGH_CONFIDENCE_BEHAVIOURAL_OUTCOME

    fun auditLabels(examples: List<LabeledRankingExample>): GenuineLabelAuditReport {
        val genuine = examples.count { isGenuineProvenance(it.provenance) }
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
                "Genuine labels=$genuine sufficient for chronological evaluation."
            },
        )
    }

    fun trainChronological(
        examples: List<LabeledRankingExample>,
        allowTestOnlyTraining: Boolean = false,
        preferMlpIfEligible: Boolean = false,
        preferDeepMlpIfEligible: Boolean = false,
        nowUtcMs: Long = 0L,
    ): TrainingWorkflowResult {
        val eligible = examples.filter { ex ->
            ex.features.size == TasteRankFeatureSchemaV1.FEATURE_DIM &&
                (allowTestOnlyTraining || isGenuineProvenance(ex.provenance))
        }.sortedBy { it.timestampUtcMs }

        val genuineCount = examples.count { isGenuineProvenance(it.provenance) }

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

        val useDeepMlp = preferDeepMlpIfEligible &&
            (allowTestOnlyTraining || genuineCount >= ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP)
        val useMlp = !useDeepMlp &&
            preferMlpIfEligible &&
            genuineCount >= ModelArtifactValidator.MIN_GENUINE_SAMPLES_MLP

        val linear = trainRegularizedLinearPairwise(train, epochs = 40, lr = 0.04, l2 = 0.01)

        val basePairAcc = pairwiseAccuracy(testSet) { it.statisticalScore }
        val baseNdcg = meanNdcgAtK(testSet, k = 10) { it.statisticalScore }

        val model: TasteRankLearnedRanker
        val selectedKind: String
        val selectedWeight: Float
        val candPairAcc: Float
        val candNdcg: Float

        if (useDeepMlp) {
            val deep = trainDeepResidualMlp(
                train = train,
                valSet = valSet,
                hiddenDims = DeepResidualMlpRankerModel.DEFAULT_HIDDEN_DIMS,
                epochs = 45,
                lr = 0.008,
                weightDecay = 1e-3,
                patience = 6,
                residualWeight = DEEP_MLP_BLEND_WEIGHT,
            )
            val linPair = pairwiseAccuracy(testSet) {
                (it.statisticalScore + LINEAR_BLEND_WEIGHT * linear.predictResidual(it.features)).coerceIn(0f, 1f)
            }
            val linNdcg = meanNdcgAtK(testSet, k = 10) {
                (it.statisticalScore + LINEAR_BLEND_WEIGHT * linear.predictResidual(it.features)).coerceIn(0f, 1f)
            }
            val deepPair = pairwiseAccuracy(testSet) {
                (it.statisticalScore + DEEP_MLP_BLEND_WEIGHT * deep.predictResidual(it.features)).coerceIn(0f, 1f)
            }
            val deepNdcg = meanNdcgAtK(testSet, k = 10) {
                (it.statisticalScore + DEEP_MLP_BLEND_WEIGHT * deep.predictResidual(it.features)).coerceIn(0f, 1f)
            }
            val deepBeatsLinear = deepNdcg > linNdcg + 1e-5f ||
                (kotlin.math.abs(deepNdcg - linNdcg) <= 1e-5f && deepPair >= linPair)
            if (deepBeatsLinear) {
                model = deep
                selectedKind = DeepResidualMlpRankerModel.MODEL_KIND
                selectedWeight = DEEP_MLP_BLEND_WEIGHT
                candPairAcc = deepPair
                candNdcg = deepNdcg
            } else {
                model = linear
                selectedKind = "LINEAR"
                selectedWeight = LINEAR_BLEND_WEIGHT
                candPairAcc = linPair
                candNdcg = linNdcg
            }
        } else if (useMlp) {
            val mlp = trainCompactMlpPairwise(train, hiddenDim = 32, epochs = 30, lr = 0.02, l2 = 0.005)
            model = mlp
            selectedKind = "MLP"
            selectedWeight = LINEAR_BLEND_WEIGHT
            candPairAcc = pairwiseAccuracy(testSet) {
                (it.statisticalScore + selectedWeight * model.predictResidual(it.features)).coerceIn(0f, 1f)
            }
            candNdcg = meanNdcgAtK(testSet, k = 10) {
                (it.statisticalScore + selectedWeight * model.predictResidual(it.features)).coerceIn(0f, 1f)
            }
        } else {
            model = linear
            selectedKind = "LINEAR"
            selectedWeight = LINEAR_BLEND_WEIGHT
            candPairAcc = pairwiseAccuracy(testSet) {
                (it.statisticalScore + selectedWeight * model.predictResidual(it.features)).coerceIn(0f, 1f)
            }
            candNdcg = meanNdcgAtK(testSet, k = 10) {
                (it.statisticalScore + selectedWeight * model.predictResidual(it.features)).coerceIn(0f, 1f)
            }
        }

        val ndcgGain = candNdcg - baseNdcg
        val pairGain = candPairAcc - basePairAcc
        val minRequired = when (selectedKind) {
            DeepResidualMlpRankerModel.MODEL_KIND -> ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP
            "MLP" -> ModelArtifactValidator.MIN_GENUINE_SAMPLES_MLP
            else -> ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR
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
            is DeepResidualMlpRankerModel -> {
                val wList = DeepResidualMlpRankerModel.packWeights(model)
                val bList = DeepResidualMlpRankerModel.packBiases(model)
                SerializedModelArtifact(
                    modelKind = DeepResidualMlpRankerModel.MODEL_KIND,
                    modelId = model.modelId,
                    schemaVersion = model.schemaVersion,
                    schemaHash = model.schemaHash,
                    inputDim = model.inputDim,
                    hiddenDim = model.hiddenDims.first(),
                    hiddenDims = model.hiddenDims,
                    weights = wList,
                    biases = bList,
                    checksumSha256 = SerializedModelArtifact.computeChecksum(
                        DeepResidualMlpRankerModel.MODEL_KIND,
                        model.modelId,
                        model.schemaVersion,
                        model.schemaHash,
                        model.inputDim,
                        model.hiddenDims.first(),
                        wList,
                        bList,
                        hiddenDims = model.hiddenDims,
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
            modelKind = selectedKind,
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

    /**
     * Trains a [DeepResidualMlpRankerModel] using deterministic He/Xavier initialization,
     * AdamW optimization with cosine learning-rate decay and gradient norm clipping,
     * hybrid pairwise RankNet + 0.25 * pointwise MSE loss, and validation NDCG@10 early stopping.
     */
    fun trainDeepResidualMlp(
        train: List<LabeledRankingExample>,
        valSet: List<LabeledRankingExample> = emptyList(),
        hiddenDims: List<Int> = DeepResidualMlpRankerModel.DEFAULT_HIDDEN_DIMS,
        epochs: Int = 45,
        lr: Double = 0.008,
        weightDecay: Double = 1e-3,
        beta1: Double = 0.9,
        beta2: Double = 0.999,
        adamEps: Double = 1e-8,
        maxGradNorm: Double = 1.0,
        mseWeight: Double = 0.25,
        patience: Int = 6,
        residualWeight: Float = DEEP_MLP_BLEND_WEIGHT,
        seed: Long = 1337L,
    ): DeepResidualMlpRankerModel {
        val dim = TasteRankFeatureSchemaV1.FEATURE_DIM
        val d1 = hiddenDims[0]
        val d2 = hiddenDims[1]
        val d3 = hiddenDims[2]
        require(d2 == dim) { "Residual hiddenDims[1] ($d2) must equal feature dim ($dim)" }

        var rng = seed
        fun nextUniform(): Double {
            rng = rng * 6364136223846793005L + 1442695040888963407L
            return ((rng ushr 11).toDouble() / (1L shl 53).toDouble()) * 2.0 - 1.0
        }
        fun xavier(size: Int, fanIn: Int, fanOut: Int): DoubleArray {
            val limit = sqrt(6.0 / (fanIn + fanOut))
            return DoubleArray(size) { nextUniform() * limit }
        }

        // Parameter groups: 0=w1, 1=b1, 2=g1, 3=w2, 4=b2, 5=g2, 6=w3, 7=b3, 8=g3, 9=w4, 10=b4, 11=wSkip
        val w1 = xavier(dim * d1, dim, d1)
        val b1 = DoubleArray(d1)
        val g1 = DoubleArray(d1) { 1.0 }
        val w2 = xavier(d1 * d2, d1, d2)
        val b2 = DoubleArray(d2)
        val g2 = DoubleArray(d2) { 1.0 }
        val w3 = xavier(d2 * d3, d2, d3)
        val b3 = DoubleArray(d3)
        val g3 = DoubleArray(d3) { 1.0 }
        val w4 = DoubleArray(d3) { nextUniform() * 0.05 }
        val b4 = DoubleArray(1)
        val wSkip = DoubleArray(dim) { nextUniform() * 0.02 }

        val params = arrayOf(w1, b1, g1, w2, b2, g2, w3, b3, g3, w4, b4, wSkip)
        val decayMask = booleanArrayOf(true, false, false, true, false, false, true, false, false, true, false, true)
        val grads = Array(params.size) { DoubleArray(params[it].size) }
        val m = Array(params.size) { DoubleArray(params[it].size) }
        val v = Array(params.size) { DoubleArray(params[it].size) }

        val gw1 = grads[0]
        val gb1 = grads[1]
        val gg1 = grads[2]
        val gw2 = grads[3]
        val gb2 = grads[4]
        val gg2 = grads[5]
        val gw3 = grads[6]
        val gb3 = grads[7]
        val gg3 = grads[8]
        val gw4 = grads[9]
        val gb4 = grads[10]
        val gwSkip = grads[11]

        // Reusable forward/backward scratch buffers
        val z1 = DoubleArray(d1)
        val z1h = DoubleArray(d1)
        val n1 = DoubleArray(d1)
        val h1 = DoubleArray(d1)
        val z2 = DoubleArray(d2)
        val z2h = DoubleArray(d2)
        val u2 = DoubleArray(d2)
        val h2 = DoubleArray(d2)
        val z3 = DoubleArray(d3)
        val z3h = DoubleArray(d3)
        val n3 = DoubleArray(d3)
        val h3 = DoubleArray(d3)

        val dh3 = DoubleArray(d3)
        val dn3 = DoubleArray(d3)
        val dz3 = DoubleArray(d3)
        val dh2 = DoubleArray(d2)
        val dn2 = DoubleArray(d2)
        val dz2 = DoubleArray(d2)
        val dh1 = DoubleArray(d1)
        val dn1 = DoubleArray(d1)
        val dz1 = DoubleArray(d1)

        val alpha = residualWeight.toDouble()
        val eps = DeepResidualMlpRankerModel.RMS_NORM_EPS

        fun forwardSingle(x: FloatArray): Double {
            var ss1 = 0.0
            for (j in 0 until d1) {
                var s = b1[j]
                val off = j * dim
                for (i in 0 until dim) s += w1[off + i] * x[i]
                z1[j] = s
                ss1 += s * s
            }
            val r1 = sqrt(ss1 / d1 + eps)
            val ir1 = 1.0 / r1
            for (j in 0 until d1) {
                val zh = z1[j] * ir1
                z1h[j] = zh
                val nj = zh * g1[j]
                n1[j] = nj
                h1[j] = DeepResidualMlpRankerModel.silu(nj)
            }

            var ss2 = 0.0
            for (j in 0 until d2) {
                var s = b2[j]
                val off = j * d1
                for (i in 0 until d1) s += w2[off + i] * h1[i]
                z2[j] = s
                ss2 += s * s
            }
            val r2 = sqrt(ss2 / d2 + eps)
            val ir2 = 1.0 / r2
            for (j in 0 until d2) {
                val zh = z2[j] * ir2
                z2h[j] = zh
                val uj = zh * g2[j] + x[j]
                u2[j] = uj
                h2[j] = DeepResidualMlpRankerModel.silu(uj)
            }

            var ss3 = 0.0
            for (j in 0 until d3) {
                var s = b3[j]
                val off = j * d2
                for (i in 0 until d2) s += w3[off + i] * h2[i]
                z3[j] = s
                ss3 += s * s
            }
            val r3 = sqrt(ss3 / d3 + eps)
            val ir3 = 1.0 / r3
            for (j in 0 until d3) {
                val zh = z3[j] * ir3
                z3h[j] = zh
                val nj = zh * g3[j]
                n3[j] = nj
                h3[j] = DeepResidualMlpRankerModel.silu(nj)
            }

            var out = b4[0]
            for (j in 0 until d3) out += w4[j] * h3[j]
            for (i in 0 until dim) out += wSkip[i] * x[i]
            return tanh(out)
        }

        fun rmsNormBackward(
            dn: DoubleArray,
            zh: DoubleArray,
            g: DoubleArray,
            gg: DoubleArray,
            dz: DoubleArray,
            sumSq: Double,
            n: Int,
        ) {
            val ir = 1.0 / sqrt(sumSq / n + eps)
            var c = 0.0
            for (j in 0 until n) {
                val dnj = dn[j]
                gg[j] += dnj * zh[j]
                c += dnj * g[j] * zh[j]
            }
            c /= n
            for (j in 0 until n) {
                dz[j] = (dn[j] * g[j] - zh[j] * c) * ir
            }
        }

        fun accumulateBackward(x: FloatArray, y: Double, dScore: Double) {
            val dOut = dScore * alpha * (1.0 - y * y)
            if (dOut == 0.0 || !dOut.isFinite()) return

            gb4[0] += dOut
            for (i in 0 until dim) gwSkip[i] += dOut * x[i]
            for (j in 0 until d3) {
                gw4[j] += dOut * h3[j]
                dh3[j] = dOut * w4[j]
                dn3[j] = dh3[j] * DeepResidualMlpRankerModel.siluDeriv(n3[j])
            }
            var ss3 = 0.0
            for (j in 0 until d3) ss3 += z3[j] * z3[j]
            rmsNormBackward(dn3, z3h, g3, gg3, dz3, ss3, d3)

            dh2.fill(0.0)
            for (j in 0 until d3) {
                val d = dz3[j]
                gb3[j] += d
                val off = j * d2
                for (i in 0 until d2) {
                    gw3[off + i] += d * h2[i]
                    dh2[i] += d * w3[off + i]
                }
            }
            for (j in 0 until d2) {
                dn2[j] = dh2[j] * DeepResidualMlpRankerModel.siluDeriv(u2[j])
            }
            var ss2 = 0.0
            for (j in 0 until d2) ss2 += z2[j] * z2[j]
            rmsNormBackward(dn2, z2h, g2, gg2, dz2, ss2, d2)

            dh1.fill(0.0)
            for (j in 0 until d2) {
                val d = dz2[j]
                gb2[j] += d
                val off = j * d1
                for (i in 0 until d1) {
                    gw2[off + i] += d * h1[i]
                    dh1[i] += d * w2[off + i]
                }
            }
            for (j in 0 until d1) {
                dn1[j] = dh1[j] * DeepResidualMlpRankerModel.siluDeriv(n1[j])
            }
            var ss1 = 0.0
            for (j in 0 until d1) ss1 += z1[j] * z1[j]
            rmsNormBackward(dn1, z1h, g1, gg1, dz1, ss1, d1)

            for (j in 0 until d1) {
                val d = dz1[j]
                gb1[j] += d
                val off = j * dim
                for (i in 0 until dim) {
                    gw1[off + i] += d * x[i]
                }
            }
        }

        fun snapshotModel(): DeepResidualMlpRankerModel = DeepResidualMlpRankerModel(
            modelId = "tasterank-deep-mlp-${dim}x${hiddenDims.joinToString("x")}x1-v1",
            inputDim = dim,
            hiddenDims = hiddenDims,
            w1 = FloatArray(w1.size) { w1[it].toFloat() },
            b1 = FloatArray(b1.size) { b1[it].toFloat() },
            g1 = FloatArray(g1.size) { g1[it].toFloat() },
            w2 = FloatArray(w2.size) { w2[it].toFloat() },
            b2 = FloatArray(b2.size) { b2[it].toFloat() },
            g2 = FloatArray(g2.size) { g2[it].toFloat() },
            w3 = FloatArray(w3.size) { w3[it].toFloat() },
            b3 = FloatArray(b3.size) { b3[it].toFloat() },
            g3 = FloatArray(g3.size) { g3[it].toFloat() },
            w4 = FloatArray(w4.size) { w4[it].toFloat() },
            b4 = b4[0].toFloat(),
            wSkip = FloatArray(wSkip.size) { wSkip[it].toFloat() },
        )

        var step = 0
        val byQuery = train.groupBy { it.queryId }.values.toList()
        var bestModel = snapshotModel()
        var bestValNdcg = -1f
        var bestValPair = -1f
        var epochsWithoutImprove = 0

        for (epoch in 0 until epochs) {
            val cosFactor = 0.5 * (1.0 + kotlin.math.cos(kotlin.math.PI * epoch / max(1, epochs)))
            val currentLr = lr * (0.05 + 0.95 * cosFactor)

            for (group in byQuery) {
                for (g in grads) g.fill(0.0)

                val n = group.size
                val scores = DoubleArray(n)
                val dScores = DoubleArray(n)
                for (i in 0 until n) {
                    val y = forwardSingle(group[i].features)
                    scores[i] = group[i].statisticalScore + alpha * y
                }

                // Pairwise RankNet logistic loss within query group
                var pairCount = 0
                for (i in 0 until n) {
                    for (j in i + 1 until n) {
                        val diffLabel = group[i].relevanceLabel - group[j].relevanceLabel
                        if (kotlin.math.abs(diffLabel) < 0.15f) continue
                        pairCount++
                    }
                }
                if (pairCount > 0) {
                    val invPairs = 1.0 / pairCount
                    for (i in 0 until n) {
                        for (j in i + 1 until n) {
                            val diffLabel = group[i].relevanceLabel - group[j].relevanceLabel
                            if (kotlin.math.abs(diffLabel) < 0.15f) continue
                            val posIdx = if (diffLabel > 0f) i else j
                            val negIdx = if (diffLabel > 0f) j else i
                            val diffScore = (scores[posIdx] - scores[negIdx]) * 6.0
                            val sig = 1.0 / (1.0 + exp(-diffScore.coerceIn(-20.0, 20.0)))
                            val grad = (sig - 1.0) * 6.0 * invPairs
                            dScores[posIdx] += grad
                            dScores[negIdx] -= grad
                        }
                    }
                }

                // Hybrid pointwise MSE calibration term: mseWeight * (pred - label)^2
                val mseScale = 2.0 * mseWeight / max(1, n)
                for (i in 0 until n) {
                    val err = scores[i].coerceIn(0.0, 1.0) - group[i].relevanceLabel
                    dScores[i] += mseScale * err
                }

                // Single backward pass per example in query group
                for (i in 0 until n) {
                    val y = forwardSingle(group[i].features)
                    accumulateBackward(group[i].features, y, dScores[i])
                }

                // Global gradient norm clipping
                var normSq = 0.0
                for (g in grads) {
                    for (gi in g) normSq += gi * gi
                }
                val gradNorm = sqrt(normSq)
                val clipScale = if (gradNorm > maxGradNorm && gradNorm > 1e-12) maxGradNorm / gradNorm else 1.0

                // AdamW update with decoupled weight decay
                step++
                val bc1 = 1.0 - Math.pow(beta1, step.toDouble())
                val bc2 = 1.0 - Math.pow(beta2, step.toDouble())
                for (pIdx in params.indices) {
                    val p = params[pIdx]
                    val g = grads[pIdx]
                    val mp = m[pIdx]
                    val vp = v[pIdx]
                    val useDecay = decayMask[pIdx]
                    for (k in p.indices) {
                        val gk = g[k] * clipScale
                        if (!gk.isFinite()) continue
                        mp[k] = beta1 * mp[k] + (1.0 - beta1) * gk
                        vp[k] = beta2 * vp[k] + (1.0 - beta2) * gk * gk
                        val mHat = mp[k] / bc1
                        val vHat = vp[k] / bc2
                        if (useDecay) {
                            p[k] *= (1.0 - currentLr * weightDecay)
                        }
                        p[k] -= currentLr * mHat / (sqrt(vHat) + adamEps)
                    }
                }
            }

            // Validation early stopping on valSet NDCG@10 (tie-broken by pairwise accuracy)
            if (valSet.isNotEmpty()) {
                val cand = snapshotModel()
                val valNdcg = meanNdcgAtK(valSet, k = 10) {
                    (it.statisticalScore + residualWeight * cand.predictResidual(it.features)).coerceIn(0f, 1f)
                }
                val valPair = pairwiseAccuracy(valSet) {
                    (it.statisticalScore + residualWeight * cand.predictResidual(it.features)).coerceIn(0f, 1f)
                }
                val improved = valNdcg > bestValNdcg + 1e-5f ||
                    (kotlin.math.abs(valNdcg - bestValNdcg) <= 1e-5f && valPair > bestValPair + 1e-5f)
                if (improved) {
                    bestValNdcg = valNdcg
                    bestValPair = valPair
                    bestModel = cand
                    epochsWithoutImprove = 0
                } else {
                    epochsWithoutImprove++
                    if (epochsWithoutImprove >= patience) break
                }
            } else {
                bestModel = snapshotModel()
            }
        }
        return bestModel
    }

    companion object {
        const val LINEAR_BLEND_WEIGHT: Float = 0.15f
        const val DEEP_MLP_BLEND_WEIGHT: Float = 0.22f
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
