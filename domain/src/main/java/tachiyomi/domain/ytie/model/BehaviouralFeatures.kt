package tachiyomi.domain.ytie.model

import kotlinx.serialization.Serializable

/**
 * Evidence provenance & reliability classification for YTIE behavioural features.
 * Future BehaviourSense / TasteFusion modules use this to avoid over-interpreting
 * confounded sessions or sparse legacy data.
 */
@Serializable
enum class EvidenceQuality {
    CONFIRMED_RECORDED,
    PARTIAL_RECORDED,
    CONFOUNDED_TECHNICAL,
    LEGACY_IMPORTED,
    NO_EVIDENCE,
}

@Serializable
enum class WatchLifecycleState {
    UNWATCHED,
    IN_PROGRESS,
    COMPLETED,
    EXPLICIT_DROPPED,
    INACTIVE_UNFINISHED,
    ON_HOLD,
    PLAN_TO_WATCH,
}

@Serializable
data class AnimeBehaviouralFeatures(
    val canonicalAnimeKey: String,
    val localAnimeId: Long? = null,
    val anilistId: Int? = null,
    val firstInteractionUtcMs: Long? = null,
    val lastInteractionUtcMs: Long? = null,
    val detailsVisitCount: Int = 0,
    val activeDetailsDwellMs: Long = 0L,
    val avgDetailsDwellMs: Long = 0L,
    val timeSincePreviousVisitMs: Long? = null,
    val visitsWithoutPlayback: Int = 0,
    val detailsToPlaybackConversionRate: Float = 0f,
    val searchRelatedVisitCount: Int = 0,
    val searchRecurrenceSessions: Int = 0,
    val searchToPlaybackCount: Int = 0,
    val recommendationImpressions: Int = 0,
    val recommendationSelections: Int = 0,
    val playbackSessionCount: Int = 0,
    val totalActiveViewingMs: Long = 0L,
    val totalMediaConsumedMs: Long = 0L,
    val episodesStarted: Int = 0,
    val episodesCompleted: Int = 0,
    val rewatchCount: Int = 0,
    val avgInterEpisodeIntervalMs: Long? = null,
    val returnFrequencyPerWeek: Float = 0f,
    val timeFromDiscoveryToPlaybackMs: Long? = null,
    val timeFromLibraryAddToPlaybackMs: Long? = null,
    val lastObservedExitPositionMs: Long? = null,
    val interruptedSessionCount: Int = 0,
    val technicalFailureCount: Int = 0,
    val explicitRatingNormalized: Double? = null,
    val explicitReaction: String? = null,
    val isFavorite: Boolean = false,
    val watchLifecycleState: WatchLifecycleState = WatchLifecycleState.UNWATCHED,
    val hasExplicitDropSignal: Boolean = false,
    val hasLegacyImportedObservations: Boolean = false,
    val incompleteTimelineCount: Int = 0,
    val evidenceQuality: EvidenceQuality = EvidenceQuality.NO_EVIDENCE,
)

@Serializable
data class EpisodeBehaviouralFeatures(
    val canonicalAnimeKey: String?,
    val localAnimeId: Long?,
    val episodeKey: String,
    val localEpisodeId: Long?,
    val editionKeysObserved: List<String> = emptyList(),
    val playbackSessionCount: Int = 0,
    val firstWatchedUtcMs: Long? = null,
    val lastWatchedUtcMs: Long? = null,
    val uniqueCoverageMs: Long = 0L,
    val totalMediaConsumedMs: Long = 0L,
    val activeRealWorldViewingMs: Long = 0L,
    val replayIntervals: List<WatchedInterval> = emptyList(),
    val skipIntervals: List<SkippedInterval> = emptyList(),
    val pauseLocations: List<PauseObservation> = emptyList(),
    val rewindCount: Int = 0,
    val forwardSeekCount: Int = 0,
    val resumeCount: Int = 0,
    val errorRestartCount: Int = 0,
    val rewatchCount: Int = 0,
    val lastObservedPositionMs: Long = 0L,
    val completed: Boolean = false,
    val technicalFailureCount: Int = 0,
    val hasIncompleteTimeline: Boolean = false,
    val evidenceQuality: EvidenceQuality = EvidenceQuality.NO_EVIDENCE,
)

@Serializable
data class YtieReliabilityMetrics(
    val droppedStandardEvents: Long = 0L,
    val droppedCriticalEvents: Long = 0L,
    val persistenceFailures: Long = 0L,
    val playbackPersistenceFailures: Long = 0L,
    val recoveredUncleanAppSessions: Long = 0L,
    val recoveredUncleanPlaybackSessions: Long = 0L,
    val pendingCriticalEvents: Int = 0,
    val pendingPlaybackCheckpoints: Int = 0,
    val lastPersistenceError: String? = null,
    val lastPersistenceFailureUtcMs: Long? = null,
)

@Serializable
data class SessionBehaviouralFeatures(
    val appSessionId: String,
    val startedAtUtcMs: Long,
    val endedAtUtcMs: Long?,
    val sessionDurationMs: Long?,
    val activeInteractionMs: Long,
    val pipDurationMs: Long,
    val inactivityMs: Long,
    val playbackDurationMs: Long,
    val technicalInterruptions: Int,
    val terminationState: SessionTerminationState,
    val navigationOrigins: List<String> = emptyList(),
    val interactionSequence: List<String> = emptyList(),
)

/**
 * Neutral binding contract for future ContentSense, BehaviourSense, and TasteFusion modules.
 * Associates behavioural observations and timeline intervals with canonical anime/episode/edition
 * identities without performing speculative AI/content extraction in Phase 1A.
 */
@Serializable
data class ContentSenseAttachment(
    val canonicalAnimeKey: String,
    val episodeKey: String? = null,
    val editionKey: String? = null,
    val anilistId: Int? = null,
    val observedIntervals: List<WatchedInterval> = emptyList(),
    val replayIntervals: List<WatchedInterval> = emptyList(),
    val pausePositionsMs: List<Long> = emptyList(),
    val genres: List<String> = emptyList(),
    val evidenceQuality: EvidenceQuality = EvidenceQuality.NO_EVIDENCE,
)

@Serializable
data class YtieAppSessionRecord(
    val sessionId: String,
    val startedAtUtcMs: Long,
    val endedAtUtcMs: Long?,
    val startedMonotonicMs: Long,
    val endedMonotonicMs: Long?,
    val activeForegroundMs: Long,
    val backgroundPipMs: Long,
    val inactivityMs: Long,
    val terminationState: SessionTerminationState,
    val lastScreen: String?,
    val screenTransitions: List<String> = emptyList(),
    val updatedAtUtcMs: Long,
)

@Serializable
data class YtieAnimeAggregateRecord(
    val canonicalAnimeKey: String,
    val localAnimeId: Long?,
    val anilistId: Int?,
    val firstInteractionUtcMs: Long?,
    val lastInteractionUtcMs: Long?,
    val detailsVisitCount: Int,
    val detailsDwellMs: Long,
    val detailsVisitsWithoutPlayback: Int,
    val searchVisitCount: Int,
    val recommendationImpressions: Int,
    val recommendationSelections: Int,
    val playbackSessionCount: Int,
    val activeWatchMs: Long,
    val mediaConsumedMs: Long,
    val episodesStarted: Int,
    val episodesCompleted: Int,
    val rewatchCount: Int,
    val technicalFailureCount: Int,
    val lastUpdatedUtcMs: Long,
)

@Serializable
data class YtieStorageStats(
    val eventCount: Long,
    val appSessionCount: Long,
    val playbackSessionCount: Long,
    val episodeTimelineCount: Long,
    val animeAggregateCount: Long,
    val approxSizeBytes: Long,
    val oldestEventUtcMs: Long?,
    val newestEventUtcMs: Long?,
)

@Serializable
data class YtieExportDocument(
    val exportSchemaVersion: Int = YtieSchema.CURRENT_VERSION,
    val exportedAtUtcMs: Long,
    val deviceId: String,
    val stats: YtieStorageStats,
    val appSessions: List<YtieAppSessionRecord>,
    val animeAggregates: List<YtieAnimeAggregateRecord>,
    val playbackSessions: List<PlaybackSessionRecord>,
    val episodeTimelines: List<EpisodeTimeline>,
    val events: List<YtieEventEnvelope>,
)
