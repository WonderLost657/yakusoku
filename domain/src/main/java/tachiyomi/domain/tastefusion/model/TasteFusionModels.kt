package tachiyomi.domain.tastefusion.model

import kotlinx.serialization.Serializable
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.CorrectionStatus
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomySchema
import tachiyomi.domain.contentsense.model.TaxonomyDimension

object TasteFusionSchema {
    const val CURRENT_VERSION: Int = 1
    const val ALGORITHM_VERSION: String = "tastefusion-eb-v1"
    const val TAXONOMY_VERSION: Int = ContentTaxonomySchema.TAXONOMY_VERSION
    const val DEFAULT_PROFILE_ID: String = "default"
}

/**
 * Interpretable preference status distinguishing unknown from neutrality,
 * weak/strong positive/negative, conflict, and explicit user override.
 * An unknown preference must NEVER be treated as a dislike or established neutrality.
 */
@Serializable
enum class PreferenceStatus {
    UNKNOWN,
    WEAK_POSITIVE,
    STRONG_POSITIVE,
    WEAK_NEGATIVE,
    STRONG_NEGATIVE,
    CONFLICTED,
    EXPLICIT,
}

/**
 * Heuristic confidence categories for UI and downstream consumers.
 * Heuristic confidence scores are NOT empirically calibrated probabilities.
 */
@Serializable
enum class ConfidenceCategory {
    INSUFFICIENT,
    LOW,
    MODERATE,
    HIGH,
    EXPLICIT_CONFIRMED,
}

@Serializable
enum class ExplicitPreferencePolarity {
    PREFERRED,
    DISLIKED,
    HARD_EXCLUDED,
}

@Serializable
enum class PlaybackLanguagePreference {
    SUB,
    DUB,
    NO_PREFERENCE,
}

@Serializable
enum class FeatureOriginKind {
    INFERRED,
    EXPLICIT,
    HYBRID,
}

/**
 * Documented initial defaults for temporal decay, regularization, and hierarchical sharing.
 * Not claimed to be globally optimal; configurable for future calibration.
 */
@Serializable
data class TemporalHorizonConfig(
    val recentHalfLifeDays: Double = 21.0,
    val longTermHalfLifeDays: Double = 365.0,
    val longTermDecayFloor: Double = 0.25,
    val regularizationPriorWeight: Double = 2.5,
    val hierarchicalChildToParentShare: Float = 0.25f,
    val maxSingleAnimeEffectiveWeight: Double = 1.6,
    val conditionalMinDistinctAnime: Int = 2,
    val conditionalMaxPairs: Int = 32,
    val conditionalShrinkagePrior: Double = 3.0,
)

@Serializable
data class EvidenceQualitySummary(
    val meanBehaviouralCompleteness: Float = 0f,
    val meanContentConfidence: Float = 0f,
    val meanAlignmentConfidence: Float = 0f,
    val confoundedFraction: Float = 0f,
    val legacyOnlyFraction: Float = 0f,
    val worstCompleteness: BehaviouralDataCompleteness = BehaviouralDataCompleteness.COMPLETE,
)

@Serializable
data class TastePreferenceExplanation(
    val featureId: String,
    val contentLevel: ContentLevel,
    val summary: String,
    val supportingObservations: List<String> = emptyList(),
    val distinctSupportingAnime: List<String> = emptyList(),
    val contradictoryObservations: List<String> = emptyList(),
    val limitations: List<String> = emptyList(),
    val isExplicit: Boolean = false,
    val hasExplicitInferredDisagreement: Boolean = false,
    val lastMeaningfulUpdateUtcMs: Long = 0L,
    val containsSpoilers: Boolean = false,
)

@Serializable
data class FeaturePreference(
    val featureId: String,
    val dimension: TaxonomyDimension,
    val displayName: String,
    val status: PreferenceStatus,
    val originKind: FeatureOriginKind,
    val affinity: Float,
    val confidence: Float,
    val confidenceCategory: ConfidenceCategory,
    val positiveEvidenceMass: Float,
    val negativeEvidenceMass: Float,
    val effectiveIndependentEvidenceCount: Float,
    val distinctAnimeCount: Int,
    val distinctEpisodeOrSceneCount: Int = 0,
    val latestObservedUtcMs: Long,
    val longTermAffinity: Float,
    val longTermConfidence: Float,
    val recentAffinity: Float,
    val recentConfidence: Float,
    val contradictionLevel: Float,
    val evidenceQualitySummary: EvidenceQualitySummary,
    val correctionStatus: CorrectionStatus = CorrectionStatus.NONE,
    val explicitPolarity: ExplicitPreferencePolarity? = null,
    val hasExplicitDisagreement: Boolean = false,
    val relevantEvidenceIds: List<String> = emptyList(),
    val isSpoilerSensitive: Boolean = false,
    val explanation: TastePreferenceExplanation,
) {
    init {
        require(affinity in -1f..1f) { "affinity out of [-1,1]: $affinity" }
        require(confidence in 0f..1f) { "confidence out of [0,1]: $confidence" }
        require(longTermAffinity in -1f..1f) { "longTermAffinity out of [-1,1]: $longTermAffinity" }
        require(recentAffinity in -1f..1f) { "recentAffinity out of [-1,1]: $recentAffinity" }
        require(contradictionLevel in 0f..1f) { "contradictionLevel out of [0,1]: $contradictionLevel" }
    }
}

@Serializable
data class ConditionalPreference(
    val conditionId: String,
    val featureIds: List<String>,
    val displayName: String,
    val affinity: Float,
    val interactionLift: Float,
    val confidence: Float,
    val confidenceCategory: ConfidenceCategory,
    val positiveEvidenceMass: Float,
    val negativeEvidenceMass: Float,
    val effectiveIndependentEvidenceCount: Float,
    val distinctAnimeCount: Int,
    val contradictionLevel: Float,
    val latestObservedUtcMs: Long,
    val relevantEvidenceIds: List<String> = emptyList(),
    val explanation: TastePreferenceExplanation,
) {
    init {
        require(featureIds.size >= 2) { "Conditional preference requires at least 2 features" }
        require(affinity in -1f..1f) { "affinity out of [-1,1]: $affinity" }
        require(confidence in 0f..1f) { "confidence out of [0,1]: $confidence" }
    }
}

@Serializable
data class CharacterPreference(
    val characterId: String,
    val canonicalAnimeKey: String,
    val characterName: String,
    val role: CharacterRole = CharacterRole.UNKNOWN,
    val archetypes: List<String> = emptyList(),
    val status: PreferenceStatus,
    val affinity: Float,
    val confidence: Float,
    val confidenceCategory: ConfidenceCategory,
    val positiveEvidenceMass: Float,
    val negativeEvidenceMass: Float,
    val contradictionLevel: Float,
    val isExplicit: Boolean = false,
    val correctionStatus: CorrectionStatus = CorrectionStatus.NONE,
    val latestObservedUtcMs: Long = 0L,
    val relevantEvidenceIds: List<String> = emptyList(),
    val explanation: TastePreferenceExplanation,
) {
    init {
        require(affinity in -1f..1f) { "affinity out of [-1,1]: $affinity" }
        require(confidence in 0f..1f) { "confidence out of [0,1]: $confidence" }
    }
}

@Serializable
data class AnimePreferenceSummary(
    val canonicalAnimeKey: String,
    val status: PreferenceStatus,
    val affinity: Float,
    val confidence: Float,
    val confidenceCategory: ConfidenceCategory,
    val longTermAffinity: Float,
    val recentAffinity: Float,
    val contradictionLevel: Float,
    val isExplicitlyLiked: Boolean = false,
    val isExplicitlyDisliked: Boolean = false,
    val isNotInterested: Boolean = false,
    val explicitRatingNormalized: Double? = null,
    val hasCharacterConflict: Boolean = false,
    val hasSceneConflict: Boolean = false,
    val latestObservedUtcMs: Long = 0L,
    val relevantEvidenceIds: List<String> = emptyList(),
    val explanation: TastePreferenceExplanation,
) {
    init {
        require(affinity in -1f..1f) { "affinity out of [-1,1]: $affinity" }
        require(confidence in 0f..1f) { "confidence out of [0,1]: $confidence" }
    }
}

@Serializable
data class PlaybackQualityAndLanguagePreference(
    val explicitLanguageMode: PlaybackLanguagePreference? = null,
    val inferredLanguageMode: PlaybackLanguagePreference = PlaybackLanguagePreference.NO_PREFERENCE,
    val strictExcludedAudioLanguages: Set<String> = emptySet(),
    val strictExcludedSubtitleLanguages: Set<String> = emptySet(),
    val preferredAudioLanguages: List<String> = emptyList(),
    val preferredSubtitleLanguages: List<String> = emptyList(),
    val preferredQuality: String? = null,
    val languageConfidence: Float = 0f,
    val sampleCount: Int = 0,
)

@Serializable
data class RejectedInferenceWatermark(
    val targetId: String,
    val rejectedAtUtcMs: Long,
    val rejectedEvidenceIds: Set<String> = emptySet(),
)

/**
 * Explicit user preferences maintained independently from behavioural inferences.
 * Hard exclusions must NEVER be overridden by behavioural inference.
 */
@Serializable
data class ExplicitTastePreferences(
    val preferredFeatureIds: Set<String> = emptySet(),
    val dislikedFeatureIds: Set<String> = emptySet(),
    val hardExcludedFeatureIds: Set<String> = emptySet(),
    val preferredCharacterArchetypes: Set<String> = emptySet(),
    val dislikedCharacterArchetypes: Set<String> = emptySet(),
    val preferredCharacterIds: Set<String> = emptySet(),
    val dislikedCharacterIds: Set<String> = emptySet(),
    val favoriteAnimeKeys: Set<String> = emptySet(),
    val notInterestedAnimeKeys: Set<String> = emptySet(),
    val explicitAnimeRatings: Map<String, Double> = emptyMap(),
    val explicitAnimeReactions: Map<String, String> = emptyMap(),
    val playbackLanguageOverride: PlaybackLanguagePreference? = null,
    val strictExcludedLanguages: Set<String> = emptySet(),
    val confirmedInferredFeatureIds: Set<String> = emptySet(),
    val rejectedInferredFeatures: Map<String, RejectedInferenceWatermark> = emptyMap(),
    val updatedAtUtcMs: Long = 0L,
) {
    fun polarityForFeature(featureId: String): ExplicitPreferencePolarity? = when {
        featureId in hardExcludedFeatureIds -> ExplicitPreferencePolarity.HARD_EXCLUDED
        featureId in dislikedFeatureIds -> ExplicitPreferencePolarity.DISLIKED
        featureId in preferredFeatureIds -> ExplicitPreferencePolarity.PREFERRED
        else -> null
    }
}

@Serializable
data class TemporalProfileSnapshot(
    val snapshotId: String,
    val profileRevision: Long,
    val capturedAtUtcMs: Long,
    val topLongTermFeatureIds: List<String> = emptyList(),
    val topRecentFeatureIds: List<String> = emptyList(),
    val negativeFeatureIds: List<String> = emptyList(),
    val activeAnimeCount: Int = 0,
    val activeEvidenceCount: Int = 0,
)

@Serializable
data class TasteProfileStats(
    val totalFeatureCount: Int = 0,
    val positiveFeatureCount: Int = 0,
    val negativeFeatureCount: Int = 0,
    val conflictedFeatureCount: Int = 0,
    val unknownFeatureCount: Int = 0,
    val conditionalPreferenceCount: Int = 0,
    val characterPreferenceCount: Int = 0,
    val explicitPreferenceCount: Int = 0,
    val supportingAnimeCount: Int = 0,
    val totalActiveEvidenceCount: Int = 0,
    val sceneAnnotatedEvidenceCount: Int = 0,
)

@Serializable
data class TasteFusionProfile(
    val profileId: String = TasteFusionSchema.DEFAULT_PROFILE_ID,
    val schemaVersion: Int = TasteFusionSchema.CURRENT_VERSION,
    val algorithmVersion: String = TasteFusionSchema.ALGORITHM_VERSION,
    val taxonomyVersion: Int = TasteFusionSchema.TAXONOMY_VERSION,
    val profileRevision: Long = 0L,
    val generatedAtUtcMs: Long = 0L,
    val lastMeaningfulUpdateUtcMs: Long = 0L,
    val explicitPreferences: ExplicitTastePreferences = ExplicitTastePreferences(),
    val featurePreferences: Map<String, FeaturePreference> = emptyMap(),
    val conditionalPreferences: Map<String, ConditionalPreference> = emptyMap(),
    val characterPreferences: Map<String, CharacterPreference> = emptyMap(),
    val archetypePreferences: Map<String, FeaturePreference> = emptyMap(),
    val animePreferences: Map<String, AnimePreferenceSummary> = emptyMap(),
    val playbackPreferences: PlaybackQualityAndLanguagePreference = PlaybackQualityAndLanguagePreference(),
    val unknownFeatureIds: Set<String> = emptySet(),
    val stats: TasteProfileStats = TasteProfileStats(),
    val historicalSnapshots: List<TemporalProfileSnapshot> = emptyList(),
    val horizonConfig: TemporalHorizonConfig = TemporalHorizonConfig(),
    val isColdStart: Boolean = true,
    val coldStartLegacyUsed: Boolean = false,
) {
    fun featureAffinity(featureId: String): Float = featurePreferences[featureId]?.affinity ?: 0f

    fun longTermFeatureAffinity(featureId: String): Float = featurePreferences[featureId]?.longTermAffinity ?: 0f

    fun recentFeatureAffinity(featureId: String): Float = featurePreferences[featureId]?.recentAffinity ?: 0f

    fun isFeatureUnknown(featureId: String): Boolean {
        val pref = featurePreferences[featureId]
        return pref == null || pref.status == PreferenceStatus.UNKNOWN
    }
}

@Serializable
data class TasteFusionProcessingState(
    val profileId: String = TasteFusionSchema.DEFAULT_PROFILE_ID,
    val profileRevision: Long = 0L,
    val lastProcessedLedgerUtcMs: Long = 0L,
    val lastExplicitUpdateUtcMs: Long = 0L,
    val lastCorrectionUtcMs: Long = 0L,
    val lastContentRefreshUtcMs: Long = 0L,
    val algorithmVersion: String = TasteFusionSchema.ALGORITHM_VERSION,
    val taxonomyVersion: Int = TasteFusionSchema.TAXONOMY_VERSION,
    val inputFingerprint: String = "",
)

/**
 * Cold-start library & legacy profile input contract (used only when genuine YTIE
 * observations are sparse or absent; never fabricates timestamps or viewing durations).
 */
@Serializable
data class ColdStartAnimeRecord(
    val canonicalAnimeKey: String,
    val genres: List<String> = emptyList(),
    val format: String? = null,
    val isFavorite: Boolean = false,
    val isCompleted: Boolean = false,
    val isDropped: Boolean = false,
    val explicitRatingNormalized: Double? = null,
    val seenEpisodesCount: Int = 0,
    val observedAtUtcMs: Long? = null,
)

@Serializable
data class LegacyTasteCompatibilityInput(
    val positiveGenreWeights: Map<String, Double> = emptyMap(),
    val negativeGenreWeights: Map<String, Double> = emptyMap(),
    val preferredFormats: Map<String, Double> = emptyMap(),
    val dislikedAnimeKeys: Set<String> = emptySet(),
    val snapshotVersion: Long = 0L,
)

/**
 * Versioned data contract compatible with future Firebase Synchronization 2.0.
 * Kept strictly local in Phase 1D; not uploaded automatically.
 */
@Serializable
data class TasteFusionSyncEnvelope(
    val syncSchemaVersion: Int = 2,
    val profileRevision: Long,
    val algorithmVersion: String,
    val taxonomyVersion: Int,
    val updatedAtUtcMs: Long,
    val explicitPreferences: ExplicitTastePreferences,
    val compressedFeatureAffinities: Map<String, Float>,
    val compressedLongTermAffinities: Map<String, Float>,
    val compressedConfidence: Map<String, Float>,
    val legacyPositiveGenres: Map<String, Double> = emptyMap(),
    val legacyNegativeGenres: Map<String, Double> = emptyMap(),
    val legacyFormats: Map<String, Double> = emptyMap(),
)
