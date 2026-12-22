package tachiyomi.domain.behavioursense.model

import kotlinx.serialization.Serializable

object BehaviourSenseSchema {
    const val CURRENT_VERSION: Int = 1
    const val INFERENCE_METHOD_VERSION: String = "behavioursense-det-v1"
}

@Serializable
enum class EvidenceGranularity {
    ANIME,
    EPISODE,
    STORY_ARC,
    CHARACTER,
    SCENE,
    CONTENT_FEATURE,
    FEATURE_COMBINATION,
    PLAYBACK_SOURCE,
}

@Serializable
enum class PreferenceEvidenceType {
    POSITIVE_EXPLICIT_FEEDBACK,
    NEGATIVE_EXPLICIT_FEEDBACK,
    POSITIVE_BEHAVIOURAL,
    NEGATIVE_BEHAVIOURAL,
    CURIOSITY_WITHOUT_PREFERENCE,
    REWATCH_AFFINITY,
    REPLAY_CANDIDATE_INTEREST,
    SELECTIVE_SKIP_DISLIKE,
    CONTINUITY_ENGAGEMENT,
    RECURRING_INTEREST,
    CONTRASTIVE_FEATURE_SIGNAL,
    CONDITIONAL_FEATURE_COMBINATION,
    TECHNICAL_CONFOUNDER,
    PLAYBACK_SOURCE_PREFERENCE,
    UNRESOLVED_OBSERVATION,
    AMBIGUOUS_SIGNAL,
    INSUFFICIENT_EVIDENCE,
}

@Serializable
enum class EvidenceDirection {
    POSITIVE,
    NEGATIVE,
    NEUTRAL_CURIOSITY,
    AMBIGUOUS,
    INSUFFICIENT,
}

@Serializable
enum class EvidenceLifecycleState {
    ACTIVE,
    SUPERSEDED,
    CORRECTED_BY_USER,
    INVALIDATED_BY_DELETION,
    PENDING_BACKFILL,
    ARCHIVED_HISTORICAL,
}

@Serializable
enum class TemporalPatternKind {
    RECENT_INTEREST,
    LONG_TERM_RECURRING,
    TEMPORARY_EXPLORATION,
    RETURNING_INTEREST,
    HISTORICAL_PREFERENCE,
    EXPLICIT_ENDURING,
    CHANGED_PREFERENCE,
}

@Serializable
enum class BehaviouralDataCompleteness {
    COMPLETE,
    PARTIAL,
    INCOMPLETE_PROCESS_DEATH,
    LEGACY_ONLY,
    LOST_OR_UNCERTAIN,
}

@Serializable
enum class CorrectionStatus {
    NONE,
    USER_CONFIRMED,
    USER_CORRECTED,
    USER_REJECTED,
}

@Serializable
enum class ConfoundingFactor {
    STREAM_RESOLUTION_FAILED,
    SOURCE_UNAVAILABLE,
    REPEATED_BUFFERING,
    DECODER_ERROR,
    SOURCE_SWITCHING,
    PROCESS_INTERRUPTION,
    INCOMPLETE_RECORDING,
    UNCERTAIN_EDITION,
    EXTERNAL_PLAYER_HANDOFF,
    MISSING_SCENE_METADATA,
    LOW_CONTENT_CONFIDENCE,
    SUSPECTED_INACTIVITY_DWELL,
    IMPORTED_LEGACY_ONLY,
    DROPPED_EVENTS_DETECTED,
}

@Serializable
data class EvidenceExplanation(
    val summary: String,
    val observedFacts: List<String> = emptyList(),
    val implicatedFeatureIds: List<String> = emptyList(),
    val supportingSignals: List<String> = emptyList(),
    val limitationsAndConflicts: List<String> = emptyList(),
    val confidenceLabel: String,
    val isExplicit: Boolean,
    val containsSpoilers: Boolean = false,
)

/**
 * Strongly typed, versioned preference-evidence unit produced by BehaviourSense.
 *
 * Strictly separates [magnitude] (apparent behavioural strength) from [confidence]
 * (heuristic certainty given completeness, confounders, metadata quality, and alignment).
 * Heuristic confidence values are NOT claimed to be calibrated probabilities.
 */
@Serializable
data class PreferenceEvidence(
    val evidenceId: String,
    val schemaVersion: Int = BehaviourSenseSchema.CURRENT_VERSION,
    val sourceObservationIds: List<String> = emptyList(),
    val dedupGroupId: String,
    val canonicalAnimeKey: String,
    val episodeKey: String? = null,
    val characterId: String? = null,
    val storyArcId: String? = null,
    val sceneId: String? = null,
    val contentFeatureId: String? = null,
    val secondaryFeatureIds: List<String> = emptyList(),
    val granularity: EvidenceGranularity,
    val evidenceType: PreferenceEvidenceType,
    val direction: EvidenceDirection,
    val magnitude: Float,
    val confidence: Float,
    val contentAnnotationConfidence: Float,
    val timelineAlignmentConfidence: Float,
    val behaviouralDataCompleteness: BehaviouralDataCompleteness,
    val confoundingFactors: List<ConfoundingFactor> = emptyList(),
    val supportingObservationCount: Int = 1,
    val contradictoryObservationCount: Int = 0,
    val supportingObservations: List<String> = emptyList(),
    val contradictoryObservations: List<String> = emptyList(),
    val temporalPattern: TemporalPatternKind = TemporalPatternKind.RECENT_INTEREST,
    val inferenceMethod: String = BehaviourSenseSchema.INFERENCE_METHOD_VERSION,
    val inferenceVersion: Int = BehaviourSenseSchema.CURRENT_VERSION,
    val firstObservedUtcMs: Long,
    val latestObservedUtcMs: Long,
    val correctionStatus: CorrectionStatus = CorrectionStatus.NONE,
    val lifecycleState: EvidenceLifecycleState = EvidenceLifecycleState.ACTIVE,
    val isExplicit: Boolean = false,
    val isSpoilerSensitive: Boolean = false,
    val needsContentBackfill: Boolean = false,
    val explanation: EvidenceExplanation,
) {
    init {
        require(magnitude in 0f..1f) { "magnitude out of [0,1]: $magnitude" }
        require(confidence in 0f..1f) { "confidence out of [0,1]: $confidence" }
        require(contentAnnotationConfidence in 0f..1f) {
            "contentAnnotationConfidence out of [0,1]: $contentAnnotationConfidence"
        }
        require(timelineAlignmentConfidence in 0f..1f) {
            "timelineAlignmentConfidence out of [0,1]: $timelineAlignmentConfidence"
        }
    }
}

/**
 * Preserved content-linked observation whose scene or alignment metadata was unavailable
 * at observation time. Stored without fabricating semantic tags so future ContentSense
 * annotations can trigger non-duplicating incremental backfill.
 */
@Serializable
data class UnresolvedContentObservation(
    val observationId: String,
    val canonicalAnimeKey: String,
    val episodeKey: String,
    val editionKey: String,
    val observedInteraction: String,
    val intervalStartMs: Long,
    val intervalEndMs: Long,
    val positionMs: Long? = null,
    val repeatCount: Int = 1,
    val behaviouralConfidence: Float,
    val reason: String,
    val occurredAtUtcMs: Long,
    val backfilled: Boolean = false,
    val backfilledAtUtcMs: Long? = null,
)

@Serializable
data class FeatureEvidenceAggregate(
    val featureId: String,
    val secondaryFeatureIds: List<String> = emptyList(),
    val positiveScore: Float,
    val negativeScore: Float,
    val netDirection: EvidenceDirection,
    val aggregateConfidence: Float,
    val distinctAnimeCount: Int,
    val independentGroupCount: Int,
    val explicitSupportCount: Int,
    val conflictingEvidenceCount: Int,
    val dominantTemporalPattern: TemporalPatternKind,
)

@Serializable
data class AnimeEvidenceSummary(
    val canonicalAnimeKey: String,
    val netDirection: EvidenceDirection,
    val positiveEvidenceCount: Int,
    val negativeEvidenceCount: Int,
    val ambiguityCount: Int,
    val maxConfidence: Float,
    val hasExplicitFeedback: Boolean,
    val hasUserCorrection: Boolean,
    val completeness: BehaviouralDataCompleteness,
    val temporalPattern: TemporalPatternKind,
    val primarySummary: String,
)

/**
 * Complete, deduplicated evidence ledger ready for consumption by TasteFusion (Phase 1D).
 */
@Serializable
data class PreferenceEvidenceLedger(
    val ledgerVersion: Int = BehaviourSenseSchema.CURRENT_VERSION,
    val generatedAtUtcMs: Long,
    val evidences: List<PreferenceEvidence>,
    val unresolvedContentObservations: List<UnresolvedContentObservation>,
    val featureSummaries: Map<String, FeatureEvidenceAggregate>,
    val animeSummaries: Map<String, AnimeEvidenceSummary>,
    val personalBaseline: PersonalBehaviouralBaseline,
)
