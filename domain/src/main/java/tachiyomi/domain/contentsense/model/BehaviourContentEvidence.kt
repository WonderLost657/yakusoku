package tachiyomi.domain.contentsense.model

import kotlinx.serialization.Serializable
import tachiyomi.domain.ytie.model.EvidenceQuality

@Serializable
enum class ObservedInteractionKind {
    ACTIVE_WATCH,
    REPLAYED_INTERVAL,
    PAUSED,
    SEEK_BACKWARD,
    SEEK_FORWARD,
    SKIPPED_INTERVAL,
    COMPLETED_EPISODE,
    REWATCHED_EPISODE,
    DETAILS_DWELL,
    EXPLICIT_REACTION,
}

@Serializable
enum class UnanalyzableReason {
    MISSING_SCENE_METADATA,
    UNKNOWN_ALIGNMENT,
    INCOMPATIBLE_EDITION,
    MISSING_EPISODE_METADATA,
    NO_CONTENT_FEATURES,
}

/**
 * Neutral attachment linking a Phase 1A behavioural observation to a ContentSense feature
 * at the most granular level supported by trustworthy metadata and verified alignment.
 *
 * Strictly neutral: never concludes whether an interaction implies enjoyment or dislike.
 */
@Serializable
data class BehaviourContentEvidenceAttachment(
    val attachmentId: String,
    val canonicalAnimeKey: String,
    val episodeKey: String? = null,
    val sceneId: String? = null,
    val behaviouralEvidenceId: String,
    val contentLevel: ContentLevel,
    val contentFeatureId: String,
    val observedInteraction: ObservedInteractionKind,
    val mediaIntervalStartMs: Long? = null,
    val mediaIntervalEndMs: Long? = null,
    val alignmentStrategy: AlignmentStrategy = AlignmentStrategy.UNKNOWN_ALIGNMENT,
    val contentConfidence: Float,
    val alignmentConfidence: Float,
    val behaviouralEvidenceQuality: EvidenceQuality,
    val createdAtUtcMs: Long,
)

@Serializable
data class UnanalyzableIntervalReport(
    val canonicalAnimeKey: String,
    val episodeKey: String,
    val editionKey: String,
    val intervalStartMs: Long,
    val intervalEndMs: Long,
    val observedInteraction: ObservedInteractionKind,
    val reason: UnanalyzableReason,
)

@Serializable
data class FeatureAttachmentSummary(
    val featureId: String,
    val displayName: String,
    val dimension: TaxonomyDimension,
    val attachmentCount: Int,
    val distinctAnimeCount: Int,
    val distinctEpisodeCount: Int,
    val avgContentConfidence: Float,
    val avgAlignmentConfidence: Float,
    val isSpoilerSensitive: Boolean,
)

@Serializable
data class AttachmentAnalysisResult(
    val attachments: List<BehaviourContentEvidenceAttachment>,
    val unanalyzableIntervals: List<UnanalyzableIntervalReport>,
)
