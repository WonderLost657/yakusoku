package tachiyomi.domain.behavioursense.model

import kotlinx.serialization.Serializable

@Serializable
enum class ReconstructedSequencePattern {
    SEARCH_DETAILS_PLAYBACK,
    RECOMMENDATION_DETAILS_LIBRARY,
    DETAILS_EXIT_REVISIT,
    DETAILS_PLAYBACK_COMPLETION,
    PLAYBACK_FAILURE_RETRY,
    PLAYBACK_EXIT_RETURN,
    PLAYBACK_BACKWARD_SEEK_REPEAT,
    EPISODE_COMPLETION_LATER_REWATCH,
    STARTED_EXTENDED_GAP_RESUMPTION,
    STARTED_EXPLICIT_DROPPED,
    FREQUENTLY_SEARCHED_NEVER_WATCHED,
    AUTOMATIC_ADVANCE_OR_IMPORT,
}

@Serializable
enum class InteractionIntentKind {
    INITIAL_CURIOSITY,
    ACTIVE_CONSIDERATION,
    SUSTAINED_DISCOVERY_INTEREST,
    DELIBERATE_VIEWING,
    RETURNING_INTEREST,
    CONTENT_COMPARISON,
    LIBRARY_ORGANIZATION,
    TECHNICAL_RETRY,
    GENUINE_REWATCH,
    AMBIGUOUS_INTERACTION,
}

@Serializable
data class ReconstructedBehaviouralSequence(
    val sequenceId: String,
    val canonicalAnimeKey: String,
    val pattern: ReconstructedSequencePattern,
    val eventIds: List<String>,
    val playbackSessionIds: List<String> = emptyList(),
    val appSessionIds: List<String>,
    val originScreen: String?,
    val isCrossSession: Boolean,
    val isUserInitiated: Boolean,
    val startedAtUtcMs: Long,
    val endedAtUtcMs: Long,
    val confidence: Float,
    val summary: String,
)

@Serializable
data class InteractionIntentInterpretation(
    val canonicalAnimeKey: String,
    val primaryIntent: InteractionIntentKind,
    val intentProbabilities: Map<InteractionIntentKind, Float>,
    val confidence: Float,
    val refinedBySubsequentInteraction: Boolean,
    val supportingSequenceIds: List<String>,
    val explanation: String,
)

@Serializable
data class RobustDistributionSummary(
    val sampleCount: Int,
    val median: Double,
    val q25: Double,
    val q75: Double,
    val p90: Double,
    val confidence: Float,
) {
    val iqr: Double get() = (q75 - q25).coerceAtLeast(0.0)
}

@Serializable
data class FormatSpecificBaseline(
    val format: String,
    val sampleAnimeCount: Int,
    val episodeCompletionRatio: RobustDistributionSummary,
    val watchSessionDurationMs: RobustDistributionSummary,
    val interEpisodeIntervalMs: RobustDistributionSummary,
)

@Serializable
data class PersonalBehaviouralBaseline(
    val version: Int = BehaviourSenseSchema.CURRENT_VERSION,
    val updatedAtUtcMs: Long,
    val sampleAnimeCount: Int,
    val sampleSessionCount: Int,
    val baselineConfidence: Float,
    val detailsDwellMs: RobustDistributionSummary,
    val searchRecurrenceSessions: RobustDistributionSummary,
    val searchToPlaybackConversionRate: RobustDistributionSummary,
    val episodeCompletionRatio: RobustDistributionSummary,
    val watchSessionDurationMs: RobustDistributionSummary,
    val interEpisodeIntervalMs: RobustDistributionSummary,
    val revisitIntervalMs: RobustDistributionSummary,
    val forwardSeekCountPerSession: RobustDistributionSummary,
    val backwardSeekCountPerSession: RobustDistributionSummary,
    val pauseDurationMs: RobustDistributionSummary,
    val rewatchRate: RobustDistributionSummary,
    val resumptionRate: RobustDistributionSummary,
    val formatBaselines: Map<String, FormatSpecificBaseline> = emptyMap(),
)

@Serializable
data class ViewingContinuityAnalysis(
    val canonicalAnimeKey: String,
    val availableEpisodes: Int,
    val isCurrentlyAiring: Boolean,
    val episodesStarted: Int,
    val episodesCompleted: Int,
    val completionFractionOfAvailable: Float,
    val sequentialOrderRatio: Float,
    val medianInterEpisodeMs: Long?,
    val maxGapMs: Long?,
    val resumptionCount: Int,
    val returnedAfterProlongedInactivity: Boolean,
    val paceRatioVsPersonalBaseline: Float?,
    val continuityConfidence: Float,
    val temporalPattern: TemporalPatternKind,
)

@Serializable
data class RecurringInterestAnalysis(
    val canonicalAnimeKey: String,
    val distinctVisitDays: Int,
    val revisitCount: Int,
    val searchRecurrenceCount: Int,
    val spanDays: Double,
    val isSustainedRecurringInterest: Boolean,
    val convertedToPlayback: Boolean,
    val confidence: Float,
)

@Serializable
enum class RepeatViewingClassification {
    DELIBERATE_ANIME_REWATCH,
    DELIBERATE_EPISODE_REWATCH,
    DELIBERATE_SCENE_REPLAY,
    UNFINISHED_RESUMPTION,
    TECHNICAL_ERROR_RESTART,
    DUPLICATE_OR_JITTER,
    REPEATED_PLAYER_LOADING,
    ACCIDENTAL_SEEK,
    DIALOGUE_RECOVERY_REWIND,
    AMBIGUOUS_REPEAT,
}

@Serializable
data class ReplayIntervalInterpretation(
    val episodeKey: String,
    val editionKey: String,
    val startMs: Long,
    val endMs: Long,
    val repeatCount: Int,
    val classification: RepeatViewingClassification,
    val confidence: Float,
    val crossSessionConsistent: Boolean,
    val isConfounded: Boolean,
    val recoveredDialogueCandidate: Boolean,
    val matchedSceneId: String? = null,
    val matchedFeatureIds: List<String> = emptyList(),
)

@Serializable
data class SkipIntervalInterpretation(
    val episodeKey: String,
    val editionKey: String,
    val startMs: Long,
    val endMs: Long,
    val skipCount: Int,
    val isKnownOpEdRecap: Boolean,
    val isSuspectedOpEdHeuristic: Boolean,
    val isRepeatedSelectiveSkip: Boolean,
    val isAutomaticSkip: Boolean,
    val isConfounded: Boolean,
    val confidence: Float,
    val matchedSceneId: String? = null,
    val matchedFeatureIds: List<String> = emptyList(),
)

@Serializable
data class PauseInterpretation(
    val episodeKey: String,
    val editionKey: String,
    val positionMs: Long,
    val durationMs: Long,
    val repeatedCount: Int,
    val likelyInactivity: Boolean,
    val isConfounded: Boolean,
    val confidence: Float,
    val matchedSceneId: String? = null,
)

@Serializable
data class TechnicalConfounderReport(
    val canonicalAnimeKey: String,
    val confounders: List<ConfoundingFactor>,
    val failedStreamCount: Int,
    val bufferingRatio: Float,
    val decoderErrorCount: Int,
    val sourceSwitchCount: Int,
    val uncleanSessionCount: Int,
    val externalPlayerHandoffCount: Int,
    val editionUncertaintyCount: Int,
    val suspectedInactivityDwellCount: Int,
    val severityScore: Float,
    val shouldWithholdNegativeContentInference: Boolean,
    val sourcePreferenceSignals: List<SourcePreferenceSignal> = emptyList(),
)

@Serializable
data class SourcePreferenceSignal(
    val sourceId: Long,
    val hosterName: String?,
    val successCount: Int,
    val failureCount: Int,
    val bufferingRatio: Float,
    val direction: EvidenceDirection,
    val confidence: Float,
)

@Serializable
enum class PreferenceCorrectionKind {
    ENJOYED_ANIME,
    DISLIKED_ANIME,
    RECOMMENDATION_RELEVANT,
    RECOMMENDATION_IRRELEVANT,
    LIKED_FEATURE_OR_CHARACTER,
    DISLIKED_FEATURE_OR_CHARACTER,
    REPLAYED_FOR_DIFFERENT_REASON,
    INFERRED_PREFERENCE_INCORRECT,
}

@Serializable
data class PreferenceCorrectionRecord(
    val correctionId: String,
    val kind: PreferenceCorrectionKind,
    val canonicalAnimeKey: String,
    val episodeKey: String? = null,
    val targetEvidenceId: String? = null,
    val contentFeatureId: String? = null,
    val characterId: String? = null,
    val noteCode: String? = null,
    val createdAtUtcMs: Long,
    val isActive: Boolean = true,
)

@Serializable
data class BehaviourSenseProcessingState(
    val canonicalAnimeKey: String,
    val lastProcessedEventUtcMs: Long,
    val lastProcessedTimelineUtcMs: Long,
    val lastContentRefreshUtcMs: Long,
    val lastCorrectionUtcMs: Long,
    val inferenceVersion: Int = BehaviourSenseSchema.CURRENT_VERSION,
    val evidenceHash: String,
)
