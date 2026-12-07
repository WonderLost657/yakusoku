package tachiyomi.domain.tastefusion.service

import kotlinx.serialization.Serializable
import tachiyomi.domain.tastefusion.model.AnimePreferenceSummary
import tachiyomi.domain.tastefusion.model.CharacterPreference
import tachiyomi.domain.tastefusion.model.ConditionalPreference
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TastePreferenceExplanation
import kotlin.math.abs

@Serializable
data class TasteVectorScore(
    val netAffinityScore: Float,
    val longTermScore: Float,
    val recentScore: Float,
    val conditionalLiftBonus: Float,
    val characterScore: Float,
    val confidence: Float,
    val isHardExcluded: Boolean,
    val knownFeatureCoverage: Float,
    val unknownFeatureCount: Int,
    val topPositiveContributors: List<String> = emptyList(),
    val topNegativeContributors: List<String> = emptyList(),
    val explanatoryNotes: List<TastePreferenceExplanation> = emptyList(),
)

/**
 * Stable profile-consumption contract for Phase 1E (TasteRank).
 *
 * Exposes long-term, recent, explicit, conditional, negative, character-specific,
 * anime-specific, and unknown preferences along with revision metadata and
 * explanatory evidence. Keeps candidate retrieval/ranking separate from learning.
 */
interface TasteRankConsumer {
    val profileRevision: Long
    val isColdStart: Boolean
    val longTermAffinities: Map<String, Float>
    val recentAffinities: Map<String, Float>
    val featureConfidences: Map<String, Float>
    val negativePreferences: Map<String, FeaturePreference>
    val conditionalPreferences: Map<String, ConditionalPreference>
    val characterPreferences: Map<String, CharacterPreference>
    val animePreferences: Map<String, AnimePreferenceSummary>
    val explicitPreferences: ExplicitTastePreferences
    val unknownFeatureIds: Set<String>

    fun scoreContentVector(
        featureWeights: Map<String, Float>,
        characterIds: List<String> = emptyList(),
        canonicalAnimeKey: String? = null,
        recentBlendWeight: Float = 0.30f,
    ): TasteVectorScore
}

class TasteFusionRankAdapter(
    private val profile: TasteFusionProfile,
) : TasteRankConsumer {

    override val profileRevision: Long get() = profile.profileRevision
    override val isColdStart: Boolean get() = profile.isColdStart
    override val longTermAffinities: Map<String, Float> =
        profile.featurePreferences.mapValues { it.value.longTermAffinity }
    override val recentAffinities: Map<String, Float> =
        profile.featurePreferences.mapValues { it.value.recentAffinity }
    override val featureConfidences: Map<String, Float> =
        profile.featurePreferences.mapValues { it.value.confidence }
    override val negativePreferences: Map<String, FeaturePreference> =
        profile.featurePreferences.filterValues {
            it.status == PreferenceStatus.WEAK_NEGATIVE ||
                it.status == PreferenceStatus.STRONG_NEGATIVE ||
                (it.status == PreferenceStatus.EXPLICIT && it.affinity < 0f)
        }
    override val conditionalPreferences: Map<String, ConditionalPreference>
        get() = profile.conditionalPreferences
    override val characterPreferences: Map<String, CharacterPreference>
        get() = profile.characterPreferences
    override val animePreferences: Map<String, AnimePreferenceSummary>
        get() = profile.animePreferences
    override val explicitPreferences: ExplicitTastePreferences
        get() = profile.explicitPreferences
    override val unknownFeatureIds: Set<String>
        get() = profile.unknownFeatureIds

    override fun scoreContentVector(
        featureWeights: Map<String, Float>,
        characterIds: List<String>,
        canonicalAnimeKey: String?,
        recentBlendWeight: Float,
    ): TasteVectorScore {
        if (canonicalAnimeKey != null && canonicalAnimeKey in profile.explicitPreferences.notInterestedAnimeKeys) {
            return TasteVectorScore(
                netAffinityScore = -1f,
                longTermScore = -1f,
                recentScore = -1f,
                conditionalLiftBonus = 0f,
                characterScore = 0f,
                confidence = 1f,
                isHardExcluded = true,
                knownFeatureCoverage = 1f,
                unknownFeatureCount = 0,
            )
        }

        val blend = recentBlendWeight.coerceIn(0f, 1f)
        var longSum = 0.0
        var recentSum = 0.0
        var weightNorm = 0.0
        var confSum = 0.0
        var knownCount = 0
        var unknownCount = 0
        var hardExcluded = false

        val posContrib = mutableListOf<Pair<String, Float>>()
        val negContrib = mutableListOf<Pair<String, Float>>()
        val notes = mutableListOf<TastePreferenceExplanation>()

        for ((fid, wRaw) in featureWeights) {
            val w = wRaw.coerceIn(0f, 1f)
            if (w <= 0f) continue

            val expPol = profile.explicitPreferences.polarityForFeature(fid)
            if (expPol == ExplicitPreferencePolarity.HARD_EXCLUDED) {
                hardExcluded = true
            }

            val fp = profile.featurePreferences[fid]
            if (fp == null || fp.status == PreferenceStatus.UNKNOWN) {
                unknownCount++
                continue
            }

            knownCount++
            weightNorm += w
            val effWeight = w * (0.35 + 0.65 * fp.confidence)
            longSum += fp.longTermAffinity * effWeight
            val recVal = if (fp.recentConfidence >= 0.20f) fp.recentAffinity else fp.longTermAffinity
            recentSum += recVal * effWeight
            confSum += fp.confidence * w

            val netFeatureContrib = ((1f - blend) * fp.longTermAffinity + blend * recVal) * fp.confidence * w
            if (netFeatureContrib > 0.04f) {
                posContrib.add(fid to netFeatureContrib)
                notes.add(fp.explanation)
            } else if (netFeatureContrib < -0.04f) {
                negContrib.add(fid to netFeatureContrib)
                notes.add(fp.explanation)
            }
        }

        // Conditional interaction bonus when candidate contains both features of a learned pair
        var condBonus = 0.0
        if (featureWeights.size >= 2 && profile.conditionalPreferences.isNotEmpty()) {
            for (cp in profile.conditionalPreferences.values) {
                if (cp.featureIds.all { (featureWeights[it] ?: 0f) >= 0.30f }) {
                    val minW = cp.featureIds.minOf { featureWeights[it] ?: 0f }
                    condBonus += cp.interactionLift * cp.confidence * minW * 0.35
                }
            }
        }

        // Character-specific contribution (if character metadata is available)
        var charSum = 0.0
        var charNorm = 0.0
        for (cid in characterIds) {
            val cp = profile.characterPreferences[cid] ?: continue
            if (cp.status == PreferenceStatus.UNKNOWN) continue
            charSum += cp.affinity * cp.confidence
            charNorm += 1.0
        }
        val charScore = if (charNorm > 0.0) (charSum / charNorm).toFloat().coerceIn(-1f, 1f) else 0f

        val longScore = if (weightNorm > 0.0) (longSum / weightNorm).toFloat().coerceIn(-1f, 1f) else 0f
        val recScore = if (weightNorm > 0.0) (recentSum / weightNorm).toFloat().coerceIn(-1f, 1f) else 0f
        val condFloat = condBonus.toFloat().coerceIn(-0.4f, 0.4f)
        val combined = if (hardExcluded) {
            -1f
        } else {
            ((1f - blend) * longScore + blend * recScore + condFloat + 0.15f * charScore).coerceIn(-1f, 1f)
        }
        val totalFeatures = knownCount + unknownCount
        val coverage = if (totalFeatures > 0) knownCount.toFloat() / totalFeatures else 0f
        val avgConf = if (weightNorm > 0.0) (confSum / weightNorm).toFloat().coerceIn(0f, 1f) else 0f

        return TasteVectorScore(
            netAffinityScore = combined,
            longTermScore = longScore,
            recentScore = recScore,
            conditionalLiftBonus = condFloat,
            characterScore = charScore,
            confidence = if (hardExcluded) 1f else (avgConf * (0.4f + 0.6f * coverage)).coerceIn(0f, 1f),
            isHardExcluded = hardExcluded,
            knownFeatureCoverage = coverage,
            unknownFeatureCount = unknownCount,
            topPositiveContributors = posContrib.sortedByDescending { it.second }.take(4).map { it.first },
            topNegativeContributors = negContrib.sortedBy { abs(it.second) }.take(4).map { it.first },
            explanatoryNotes = notes.distinctBy { it.featureId }.take(5),
        )
    }

    companion object {
        fun empty(): TasteRankConsumer = TasteFusionRankAdapter(TasteFusionProfile())
    }
}
