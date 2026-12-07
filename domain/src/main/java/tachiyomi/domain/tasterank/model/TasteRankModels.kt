package tachiyomi.domain.tasterank.model

import kotlinx.serialization.Serializable
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.FranchiseRelationSummary
import tachiyomi.domain.contentsense.model.SeasonAdaptationType
import tachiyomi.domain.contentsense.model.TaxonomyDimension

object TasteRankSchema {
    const val ALGORITHM_VERSION: String = "tasterank-stat-v1"
    const val ML_ALGORITHM_VERSION: String = "tasterank-ml-v1"
    const val FEATURE_SCHEMA_VERSION: Int = 1
    const val FEATURE_DIM: Int = 64
}

@Serializable
enum class TasteRankEngineMode {
    ORIGINAL_LEGACY,
    TASTERANK_STATISTICAL,
    SHADOW_EVALUATION,
    TASTERANK_LEARNED,
}

@Serializable
enum class RecommendationContext {
    PERSONALIZED_DISCOVERY,
    SIMILAR_ANIME,
    RECENT_INTERESTS,
    SEASONAL,
    RELATED_FRANCHISE,
    PREVIOUSLY_CONSIDERED,
    PLANNED_LIBRARY,
    REWATCH_SUGGESTIONS,
}

@Serializable
enum class LanguageCompatibilityMode {
    NO_PREFERENCE,
    PREFER_SUB,
    PREFER_DUB,
    STRICT_SUB_ONLY,
    STRICT_DUB_ONLY,
    OTHER_LANGUAGE,
}

@Serializable
enum class UnknownLanguagePolicy {
    ALLOW_WITH_NEUTRAL_SCORE,
    ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH,
    REQUIRE_CONFIRMED_MATCH,
}

@Serializable
enum class LanguageAvailabilityStatus {
    CONFIRMED_COMPATIBLE,
    CONFIRMED_INCOMPATIBLE,
    UNKNOWN,
}

@Serializable
enum class CandidateWatchStatus {
    UNWATCHED,
    IN_LIBRARY_PLANNED,
    WATCHING,
    COMPLETED,
    DROPPED,
    PAUSED,
}

@Serializable
enum class EligibilityDecision {
    ELIGIBLE,
    EXCLUDED_EXPLICIT_ANIME,
    EXCLUDED_DISMISSED,
    EXCLUDED_EXPLICIT_FEATURE,
    EXCLUDED_ADULT_FILTER,
    EXCLUDED_COMPLETED,
    EXCLUDED_LIBRARY,
    EXCLUDED_PREREQUISITE_SEASON,
    EXCLUDED_LANGUAGE_POLICY,
}

@Serializable
enum class RetrievalChannel {
    LONG_TERM_TASTE,
    RECENT_INTEREST,
    EXPLICIT_SEED,
    FAVORITE_AND_REWATCH_SIMILAR,
    CONDITIONAL_MATCH,
    CHARACTER_AFFINITY,
    FRANCHISE_RELATED,
    SEASONAL_FRESH,
    PREVIOUSLY_CONSIDERED,
    PLANNED_LIBRARY,
    REWATCH_CANDIDATE,
    EXPLORATION_NOVEL,
    CATALOG_AND_FALLBACK,
}

@Serializable
data class DeduplicatedFeatureSignal(
    val featureId: String,
    val dimension: TaxonomyDimension,
    val displayName: String,
    val rawWeight: Float,
    val deduplicatedWeight: Float,
    val normalizedWeight: Float,
    val confidence: Float,
    val isSpoilerSensitive: Boolean = false,
    val wasParentAttenuated: Boolean = false,
    val clusterSize: Int = 1,
)

@Serializable
data class CandidateLanguageMetadata(
    val confirmedSubAvailable: Boolean? = null,
    val confirmedDubAvailable: Boolean? = null,
    val knownAudioLanguages: Set<String> = emptySet(),
    val knownSubtitleLanguages: Set<String> = emptySet(),
    val isInferredOnly: Boolean = false,
)

@Serializable
data class CandidateContentRepresentation(
    val candidateId: String,
    val canonicalAnimeKey: String,
    val title: String,
    val anilistId: Int? = null,
    val localAnimeId: Long? = null,
    val sourceId: Long? = null,
    val format: String? = null,
    val seasonAdaptationType: SeasonAdaptationType = SeasonAdaptationType.UNKNOWN,
    val seasonOrdinal: Int? = null,
    val franchiseRoot: String,
    val year: Int? = null,
    val seasonName: String? = null,
    val isAiring: Boolean = false,
    val isAdult: Boolean = false,
    val studios: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val communityScoreNormalized: Float? = null,
    val rawObservations: List<ContentFeatureObservation> = emptyList(),
    val deduplicatedFeatures: List<DeduplicatedFeatureSignal> = emptyList(),
    val sparseL2Vector: Map<String, Float> = emptyMap(),
    val characterIds: List<String> = emptyList(),
    val characterArchetypes: List<String> = emptyList(),
    val franchiseRelations: List<FranchiseRelationSummary> = emptyList(),
    val languageMetadata: CandidateLanguageMetadata = CandidateLanguageMetadata(),
    val hasSynopsis: Boolean = false,
    val hasStructuredTags: Boolean = false,
    val episodeFeatureCount: Int = 0,
    val verifiedSceneCount: Int = 0,
    val metadataCoverage: Float = 0f,
    val meanFeatureConfidence: Float = 0f,
)

@Serializable
data class TasteRankCandidateInput(
    val content: CandidateContentRepresentation,
    val watchStatus: CandidateWatchStatus = CandidateWatchStatus.UNWATCHED,
    val isInLibrary: Boolean = false,
    val isCompleted: Boolean = false,
    val isFavorite: Boolean = false,
    val isRewatched: Boolean = false,
    val isDismissed: Boolean = false,
    val isPreviouslyConsidered: Boolean = false,
    val hasRecentTechnicalFailureOnly: Boolean = false,
    val userRatingNormalized: Float? = null,
    val channels: Set<RetrievalChannel> = emptySet(),
    val seedSimilarityScore: Float = 0f,
)

@Serializable
data class TasteRankScoreBreakdown(
    val candidateId: String,
    val canonicalAnimeKey: String,
    val eligibility: EligibilityDecision = EligibilityDecision.ELIGIBLE,
    val longTermAffinity: Float = 0f,
    val recentAffinity: Float = 0f,
    val explicitEffect: Float = 0f,
    val narrativeCompatibility: Float = 0f,
    val storytellingCompatibility: Float = 0f,
    val characterCompatibility: Float = 0f,
    val conditionalContribution: Float = 0f,
    val negativePenalty: Float = 0f,
    val languageCompatibility: Float = 0f,
    val languageStatus: LanguageAvailabilityStatus = LanguageAvailabilityStatus.UNKNOWN,
    val semanticSimilarity: Float = 0f,
    val qualityPrior: Float = 0f,
    val freshnessPrior: Float = 0f,
    val noveltyScore: Float = 0f,
    val contextBonus: Float = 0f,
    val statisticalScore: Float = 0f,
    val rerankDiversityAdjustment: Float = 0f,
    val learnedResidual: Float = 0f,
    val finalScore: Float = 0f,
    val overallConfidence: Float = 0f,
    val metadataCoverage: Float = 0f,
    val knownPreferenceCoverage: Float = 0f,
    val positiveMatches: List<String> = emptyList(),
    val negativeMatches: List<String> = emptyList(),
    val conditionalMatches: List<String> = emptyList(),
    val explicitEffectsApplied: List<String> = emptyList(),
    val confidenceLimitations: List<String> = emptyList(),
    val metadataLimitations: List<String> = emptyList(),
    val profileRevision: Long = 0L,
    val algorithmVersion: String = TasteRankSchema.ALGORITHM_VERSION,
)

@Serializable
data class TasteRankExplanation(
    val summary: String,
    val primaryReasonTag: String,
    val supportingFeatures: List<String> = emptyList(),
    val conditionalNotes: List<String> = emptyList(),
    val limitations: List<String> = emptyList(),
    val isSpoilerSafe: Boolean = true,
)

@Serializable
data class RankedTasteCandidate(
    val candidate: TasteRankCandidateInput,
    val breakdown: TasteRankScoreBreakdown,
    val explanation: TasteRankExplanation,
    val rank: Int,
)

@Serializable
data class CandidatePoolStats(
    val rawInputCount: Int = 0,
    val channelRetrievedCount: Int = 0,
    val canonicalDeduplicatedCount: Int = 0,
    val eligibleCount: Int = 0,
    val returnedCount: Int = 0,
    val channelCounts: Map<RetrievalChannel, Int> = emptyMap(),
)

@Serializable
data class TasteRankRequest(
    val context: RecommendationContext = RecommendationContext.PERSONALIZED_DISCOVERY,
    val limit: Int = 15,
    val maxPerFranchise: Int = 1,
    val excludeCompleted: Boolean = true,
    val excludeLibrary: Boolean = true,
    val allowAdultContent: Boolean = false,
    val includeSpoilersInExplanations: Boolean = false,
    val languageMode: LanguageCompatibilityMode = LanguageCompatibilityMode.NO_PREFERENCE,
    val unknownLanguagePolicy: UnknownLanguagePolicy = UnknownLanguagePolicy.ALLOW_WITH_NEUTRAL_SCORE,
    val diversityLambda: Float = 0.78f,
    val minRelevanceFloor: Float = 0.32f,
    val referenceYear: Int = 2026,
    val currentSeasonName: String? = null,
    val seedAnimeKey: String? = null,
    val maxRetrievedPoolSize: Int = 600,
)

@Serializable
data class TasteRankResult(
    val ranked: List<RankedTasteCandidate>,
    val isPersonalized: Boolean,
    val engineMode: TasteRankEngineMode,
    val algorithmVersion: String,
    val profileRevision: Long,
    val poolStats: CandidatePoolStats,
    val mlModelActive: Boolean = false,
    val fallbackReason: String? = null,
)
