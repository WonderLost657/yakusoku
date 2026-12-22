package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.AnimeEvidenceSummary
import tachiyomi.domain.behavioursense.model.BehaviourSenseProcessingState
import tachiyomi.domain.behavioursense.model.BehaviourSenseSchema
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.CorrectionStatus
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.FeatureEvidenceAggregate
import tachiyomi.domain.behavioursense.model.InteractionIntentInterpretation
import tachiyomi.domain.behavioursense.model.PersonalBehaviouralBaseline
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.model.ReconstructedBehaviouralSequence
import tachiyomi.domain.behavioursense.model.RecurringInterestAnalysis
import tachiyomi.domain.behavioursense.model.TechnicalConfounderReport
import tachiyomi.domain.behavioursense.model.TemporalPatternKind
import tachiyomi.domain.behavioursense.model.UnresolvedContentObservation
import tachiyomi.domain.behavioursense.model.ViewingContinuityAnalysis
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieReliabilityMetrics

data class AnimeBehaviourSenseInput(
    val canonicalAnimeKey: String,
    val animeFeatures: AnimeBehaviouralFeatures?,
    val events: List<YtieEventEnvelope>,
    val sessions: List<PlaybackSessionRecord>,
    val timelines: List<EpisodeTimeline>,
    val content: HierarchicalAnimeContent? = null,
    val alignmentsByKey: Map<String, EditionTimelineAlignment> = emptyMap(),
    val episodeNumbersByKey: Map<String, Double> = emptyMap(),
    val isCurrentlyAiring: Boolean = false,
    val availableEpisodesCount: Int = 0,
    val corrections: List<PreferenceCorrectionRecord> = emptyList(),
    val reliabilityMetrics: YtieReliabilityMetrics? = null,
)

data class AnimeBehaviourSenseOutput(
    val canonicalAnimeKey: String,
    val sequences: List<ReconstructedBehaviouralSequence>,
    val intent: InteractionIntentInterpretation,
    val continuity: ViewingContinuityAnalysis,
    val recurringInterest: RecurringInterestAnalysis,
    val confounderReport: TechnicalConfounderReport,
    val evidences: List<PreferenceEvidence>,
    val unresolvedObservations: List<UnresolvedContentObservation>,
    val processingState: BehaviourSenseProcessingState,
)

/**
 * Pure deterministic orchestrator for YTIE Phase 1C (BehaviourSense).
 *
 * Transforms Phase 1A behavioural observations and Phase 1B ContentSense representations
 * into traceable, confidence-aware, explainable preference evidence ready for TasteFusion.
 */
class BehaviourSenseEngine(
    private val sequenceReconstructor: BehaviouralSequenceReconstructor = BehaviouralSequenceReconstructor(),
    private val baselineEstimator: PersonalBaselineEstimator = PersonalBaselineEstimator(),
    private val confounderAnalyzer: TechnicalConfounderAnalyzer = TechnicalConfounderAnalyzer(),
    private val continuityAnalyzer: ContinuityAndInterestAnalyzer = ContinuityAndInterestAnalyzer(),
    private val playbackInterpreter: PlaybackInteractionInterpreter = PlaybackInteractionInterpreter(),
    private val scoringEngine: EvidenceScoringAndDeduplicationEngine = EvidenceScoringAndDeduplicationEngine(),
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {

    fun computeBaseline(
        inputs: List<AnimeBehaviourSenseInput>,
        nowUtc: Long = nowUtcMs(),
    ): PersonalBehaviouralBaseline {
        return baselineEstimator.estimateBaseline(
            animeFeatures = inputs.mapNotNull { it.animeFeatures },
            allEvents = inputs.flatMap { it.events },
            allSessions = inputs.flatMap { it.sessions },
            allTimelines = inputs.flatMap { it.timelines },
            contentProfiles = inputs.mapNotNull { inp ->
                inp.content?.anime?.let { inp.canonicalAnimeKey to it }
            }.toMap(),
            updatedAtUtcMs = nowUtc,
        )
    }

    fun analyzeAnime(
        input: AnimeBehaviourSenseInput,
        baseline: PersonalBehaviouralBaseline,
        includeSpoilers: Boolean = false,
        nowUtc: Long = nowUtcMs(),
    ): AnimeBehaviourSenseOutput {
        val sequences = sequenceReconstructor.reconstructSequences(
            canonicalAnimeKey = input.canonicalAnimeKey,
            events = input.events,
            sessions = input.sessions,
            timelines = input.timelines,
        )
        val intent = sequenceReconstructor.interpretIntent(
            canonicalAnimeKey = input.canonicalAnimeKey,
            sequences = sequences,
            events = input.events,
            sessions = input.sessions,
            timelines = input.timelines,
        )
        val confounderReport = confounderAnalyzer.analyze(
            canonicalAnimeKey = input.canonicalAnimeKey,
            events = input.events,
            sessions = input.sessions,
            timelines = input.timelines,
            reliabilityMetrics = input.reliabilityMetrics,
        )
        val hasCorrection = input.corrections.any { it.isActive && it.canonicalAnimeKey == input.canonicalAnimeKey }
        val continuity = continuityAnalyzer.analyzeContinuity(
            canonicalAnimeKey = input.canonicalAnimeKey,
            animeFeatures = input.animeFeatures,
            sessions = input.sessions,
            timelines = input.timelines,
            contentProfile = input.content?.anime,
            episodeNumbersByKey = input.episodeNumbersByKey,
            isCurrentlyAiring = input.isCurrentlyAiring,
            availableEpisodesCount = input.availableEpisodesCount,
            baseline = baseline,
            hasUserCorrection = hasCorrection,
        )
        val recurring = continuityAnalyzer.analyzeRecurringInterest(
            canonicalAnimeKey = input.canonicalAnimeKey,
            events = input.events,
            sessions = input.sessions,
        )
        val replays = playbackInterpreter.interpretReplays(
            timelines = input.timelines,
            sessions = input.sessions,
            content = input.content,
            alignmentsByKey = input.alignmentsByKey,
            includeSpoilers = includeSpoilers,
        )
        val skips = playbackInterpreter.interpretSkips(
            timelines = input.timelines,
            sessions = input.sessions,
            content = input.content,
            alignmentsByKey = input.alignmentsByKey,
            includeSpoilers = includeSpoilers,
        )

        val generated = scoringEngine.generateForAnime(
            canonicalAnimeKey = input.canonicalAnimeKey,
            animeFeatures = input.animeFeatures,
            events = input.events,
            sessions = input.sessions,
            timelines = input.timelines,
            sequences = sequences,
            intent = intent,
            continuity = continuity,
            recurring = recurring,
            replays = replays,
            skips = skips,
            confounderReport = confounderReport,
            baseline = baseline,
            content = input.content,
            alignmentsByKey = input.alignmentsByKey,
            corrections = input.corrections,
            includeSpoilers = includeSpoilers,
            nowUtcMs = nowUtc,
        )

        val lastEventTs = input.events.maxOfOrNull { it.occurredAtUtcMs } ?: 0L
        val lastTlTs = input.timelines.mapNotNull { it.lastWatchedUtcMs }.maxOrNull() ?: 0L
        val lastContentTs = input.content?.anime?.lastRefreshedUtcMs ?: 0L
        val lastCorrTs = input.corrections.filter { it.canonicalAnimeKey == input.canonicalAnimeKey }
            .maxOfOrNull { it.createdAtUtcMs } ?: 0L
        val hashRaw = generated.evidences.joinToString("|") {
            "${it.evidenceId}:${it.direction}:${it.confidence}:${it.lifecycleState}"
        }

        return AnimeBehaviourSenseOutput(
            canonicalAnimeKey = input.canonicalAnimeKey,
            sequences = sequences,
            intent = intent,
            continuity = continuity,
            recurringInterest = recurring,
            confounderReport = confounderReport,
            evidences = generated.evidences,
            unresolvedObservations = generated.unresolvedObservations,
            processingState = BehaviourSenseProcessingState(
                canonicalAnimeKey = input.canonicalAnimeKey,
                lastProcessedEventUtcMs = lastEventTs,
                lastProcessedTimelineUtcMs = lastTlTs,
                lastContentRefreshUtcMs = lastContentTs,
                lastCorrectionUtcMs = lastCorrTs,
                inferenceVersion = BehaviourSenseSchema.CURRENT_VERSION,
                evidenceHash = YtieContentRef.sha256(hashRaw).take(24),
            ),
        )
    }

    /**
     * Builds the complete, deduplicated [PreferenceEvidenceLedger] across all exposed anime,
     * including cross-anime contrastive and bounded conditional feature evidence.
     */
    fun buildEvidenceLedger(
        inputs: List<AnimeBehaviourSenseInput>,
        includeSpoilers: Boolean = false,
        nowUtc: Long = nowUtcMs(),
    ): PreferenceEvidenceLedger {
        val baseline = computeBaseline(inputs, nowUtc)
        val perAnimeOutputs = inputs.map { analyzeAnime(it, baseline, includeSpoilers, nowUtc) }
        val perAnimeEvidences = perAnimeOutputs.flatMap { it.evidences }
        val unresolved = perAnimeOutputs.flatMap { it.unresolvedObservations }.distinctBy { it.observationId }

        val contentByAnime = inputs.mapNotNull { inp -> inp.content?.let { inp.canonicalAnimeKey to it } }.toMap()
        val crossEvidences = scoringEngine.generateCrossAnimeEvidence(
            animeEvidences = perAnimeEvidences,
            contentByAnime = contentByAnime,
            includeSpoilers = includeSpoilers,
            nowUtcMs = nowUtc,
        )

        val allEvidences = (perAnimeEvidences + crossEvidences).distinctBy { it.evidenceId }
        return assembleLedger(
            evidences = allEvidences,
            unresolved = unresolved,
            baseline = baseline,
            nowUtc = nowUtc,
        )
    }

    fun assembleLedger(
        evidences: List<PreferenceEvidence>,
        unresolved: List<UnresolvedContentObservation>,
        baseline: PersonalBehaviouralBaseline,
        nowUtc: Long = nowUtcMs(),
    ): PreferenceEvidenceLedger {
        val active = evidences.filter { it.lifecycleState == EvidenceLifecycleState.ACTIVE }

        val featureSummaries = active
            .filter { it.contentFeatureId != null && it.granularity != EvidenceGranularity.PLAYBACK_SOURCE }
            .groupBy { it.contentFeatureId!! to it.secondaryFeatureIds.sorted() }
            .entries
            .associate { (key, group) ->
                val (fid, secondary) = key
                val summaryKey = if (secondary.isEmpty()) fid else "$fid+${secondary.joinToString("+")}"
                val pos = group.filter { it.direction == EvidenceDirection.POSITIVE }
                val neg = group.filter { it.direction == EvidenceDirection.NEGATIVE }
                // Deduplicate by dedupGroupId so correlated emissions from one anime don't inflate score
                val posScore = pos.groupBy { it.dedupGroupId }.values
                    .sumOf { g -> g.maxOf { (it.magnitude * it.confidence).toDouble() } }.toFloat()
                val negScore = neg.groupBy { it.dedupGroupId }.values
                    .sumOf { g -> g.maxOf { (it.magnitude * it.confidence).toDouble() } }.toFloat()
                val netDir = when {
                    posScore > 0f &&
                        negScore > 0f &&
                        kotlin.math.abs(
                            posScore - negScore,
                        ) < 0.20f -> EvidenceDirection.AMBIGUOUS
                    posScore > negScore -> EvidenceDirection.POSITIVE
                    negScore > posScore -> EvidenceDirection.NEGATIVE
                    else -> EvidenceDirection.NEUTRAL_CURIOSITY
                }
                val avgConf = group.map { it.confidence }.average().toFloat().coerceIn(0f, 1f)
                val dominantPattern = group.groupingBy { it.temporalPattern }.eachCount()
                    .maxByOrNull { it.value }?.key ?: TemporalPatternKind.RECENT_INTEREST
                summaryKey to FeatureEvidenceAggregate(
                    featureId = fid,
                    secondaryFeatureIds = secondary,
                    positiveScore = posScore,
                    negativeScore = negScore,
                    netDirection = netDir,
                    aggregateConfidence = avgConf,
                    distinctAnimeCount = group.map { it.canonicalAnimeKey }.distinct().size,
                    independentGroupCount = group.map { it.dedupGroupId }.distinct().size,
                    explicitSupportCount = group.count { it.isExplicit },
                    conflictingEvidenceCount = if (pos.isNotEmpty() &&
                        neg.isNotEmpty()
                    ) {
                        minOf(pos.size, neg.size)
                    } else {
                        0
                    },
                    dominantTemporalPattern = dominantPattern,
                )
            }

        val animeSummaries = active
            .groupBy { it.canonicalAnimeKey }
            .mapValues { (animeKey, group) ->
                val pos = group.filter {
                    it.direction == EvidenceDirection.POSITIVE &&
                        it.granularity != EvidenceGranularity.PLAYBACK_SOURCE
                }
                val neg = group.filter {
                    it.direction == EvidenceDirection.NEGATIVE &&
                        it.granularity != EvidenceGranularity.PLAYBACK_SOURCE
                }
                val amb = group.count {
                    it.direction == EvidenceDirection.AMBIGUOUS ||
                        it.direction == EvidenceDirection.INSUFFICIENT
                }
                val explicit = group.any { it.isExplicit }
                val corrected = group.any { it.correctionStatus != CorrectionStatus.NONE }
                val netDir = when {
                    pos.any { it.isExplicit } && !neg.any { it.isExplicit } -> EvidenceDirection.POSITIVE
                    neg.any { it.isExplicit } && !pos.any { it.isExplicit } -> EvidenceDirection.NEGATIVE
                    pos.isNotEmpty() && neg.isNotEmpty() -> EvidenceDirection.AMBIGUOUS
                    pos.isNotEmpty() -> EvidenceDirection.POSITIVE
                    neg.isNotEmpty() -> EvidenceDirection.NEGATIVE
                    group.any {
                        it.direction == EvidenceDirection.NEUTRAL_CURIOSITY
                    } -> EvidenceDirection.NEUTRAL_CURIOSITY
                    else -> EvidenceDirection.INSUFFICIENT
                }
                val completeness =
                    group.minByOrNull { it.behaviouralDataCompleteness.ordinal }?.behaviouralDataCompleteness
                        ?: BehaviouralDataCompleteness.COMPLETE
                val primary = group.maxByOrNull { (if (it.isExplicit) 2f else 1f) * it.confidence }
                AnimeEvidenceSummary(
                    canonicalAnimeKey = animeKey,
                    netDirection = netDir,
                    positiveEvidenceCount = pos.size,
                    negativeEvidenceCount = neg.size,
                    ambiguityCount = amb,
                    maxConfidence = group.maxOfOrNull { it.confidence } ?: 0f,
                    hasExplicitFeedback = explicit,
                    hasUserCorrection = corrected,
                    completeness = completeness,
                    temporalPattern = primary?.temporalPattern ?: TemporalPatternKind.RECENT_INTEREST,
                    primarySummary = primary?.explanation?.summary ?: "No active evidence.",
                )
            }

        return PreferenceEvidenceLedger(
            ledgerVersion = BehaviourSenseSchema.CURRENT_VERSION,
            generatedAtUtcMs = nowUtc,
            evidences = evidences,
            unresolvedContentObservations = unresolved,
            featureSummaries = featureSummaries,
            animeSummaries = animeSummaries,
            personalBaseline = baseline,
        )
    }

    /**
     * Checks whether an anime's evidence needs incremental recomputation given
     * latest observation, content-refresh, or correction timestamps.
     */
    fun needsReprocessing(
        state: BehaviourSenseProcessingState?,
        latestEventUtcMs: Long,
        latestTimelineUtcMs: Long,
        latestContentRefreshUtcMs: Long,
        latestCorrectionUtcMs: Long,
    ): Boolean {
        if (state == null) return true
        if (state.inferenceVersion != BehaviourSenseSchema.CURRENT_VERSION) return true
        return latestEventUtcMs > state.lastProcessedEventUtcMs ||
            latestTimelineUtcMs > state.lastProcessedTimelineUtcMs ||
            latestContentRefreshUtcMs > state.lastContentRefreshUtcMs ||
            latestCorrectionUtcMs > state.lastCorrectionUtcMs
    }
}
