package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.BehaviourSenseSchema
import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.ConfoundingFactor
import tachiyomi.domain.behavioursense.model.CorrectionStatus
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceExplanation
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.InteractionIntentInterpretation
import tachiyomi.domain.behavioursense.model.PersonalBehaviouralBaseline
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReconstructedBehaviouralSequence
import tachiyomi.domain.behavioursense.model.ReconstructedSequencePattern
import tachiyomi.domain.behavioursense.model.RecurringInterestAnalysis
import tachiyomi.domain.behavioursense.model.RepeatViewingClassification
import tachiyomi.domain.behavioursense.model.ReplayIntervalInterpretation
import tachiyomi.domain.behavioursense.model.SkipIntervalInterpretation
import tachiyomi.domain.behavioursense.model.TechnicalConfounderReport
import tachiyomi.domain.behavioursense.model.TemporalPatternKind
import tachiyomi.domain.behavioursense.model.UnresolvedContentObservation
import tachiyomi.domain.behavioursense.model.ViewingContinuityAnalysis
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.TimelineAlignmentEngine
import tachiyomi.domain.ytie.model.AnimeBehaviouralFeatures
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.WatchLifecycleState
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import kotlin.math.min

data class AnimeEvidenceGenerationResult(
    val evidences: List<PreferenceEvidence>,
    val unresolvedObservations: List<UnresolvedContentObservation>,
)

/**
 * Generates confidence-aware, deduplicated, explainable [PreferenceEvidence] records
 * from behavioural observations, sequence interpretations, baselines, confounders,
 * ContentSense representations, and explicit user corrections.
 *
 * Initial scoring defaults:
 * - Explicit ratings/reactions: high confidence (0.90–0.96), magnitude scaled to rating/reaction.
 * - Rewatch / full completion of available episodes: moderate-to-high confidence (0.55–0.85).
 * - Repeated searches/details visits without playback: curiosity only (NEUTRAL_CURIOSITY).
 * - Incomplete process-death / legacy-only / confounded observations: capped confidence (<= 0.45 / 0.55).
 * - Correlated content features share a dedupGroupId so long series or dense tags cannot inflate taste.
 */
class EvidenceScoringAndDeduplicationEngine {

    fun generateForAnime(
        canonicalAnimeKey: String,
        animeFeatures: AnimeBehaviouralFeatures?,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
        sequences: List<ReconstructedBehaviouralSequence>,
        intent: InteractionIntentInterpretation,
        continuity: ViewingContinuityAnalysis,
        recurring: RecurringInterestAnalysis,
        replays: List<ReplayIntervalInterpretation>,
        skips: List<SkipIntervalInterpretation>,
        confounderReport: TechnicalConfounderReport,
        baseline: PersonalBehaviouralBaseline,
        content: HierarchicalAnimeContent? = null,
        alignmentsByKey: Map<String, EditionTimelineAlignment> = emptyMap(),
        corrections: List<PreferenceCorrectionRecord> = emptyList(),
        includeSpoilers: Boolean = false,
        nowUtcMs: Long = System.currentTimeMillis(),
    ): AnimeEvidenceGenerationResult {
        val evidences = mutableListOf<PreferenceEvidence>()
        val unresolved = mutableListOf<UnresolvedContentObservation>()

        val activeCorrections = corrections.filter { it.isActive && it.canonicalAnimeKey == canonicalAnimeKey }
        val completeness = deriveCompleteness(animeFeatures, sessions, timelines, confounderReport)
        val completenessFactor = when (completeness) {
            BehaviouralDataCompleteness.COMPLETE -> 1.0f
            BehaviouralDataCompleteness.PARTIAL -> 0.78f
            BehaviouralDataCompleteness.INCOMPLETE_PROCESS_DEATH -> 0.62f
            BehaviouralDataCompleteness.LEGACY_ONLY -> 0.58f
            BehaviouralDataCompleteness.LOST_OR_UNCERTAIN -> 0.45f
        }
        val firstObs = listOfNotNull(
            animeFeatures?.firstInteractionUtcMs,
            events.minOfOrNull { it.occurredAtUtcMs },
            sessions.minOfOrNull { it.startedAtUtcMs },
        ).minOrNull() ?: nowUtcMs
        val latestObs = listOfNotNull(
            animeFeatures?.lastInteractionUtcMs,
            events.maxOfOrNull { it.occurredAtUtcMs },
            sessions.maxOfOrNull { it.endedAtUtcMs ?: it.startedAtUtcMs },
        ).maxOrNull() ?: firstObs

        val animeObsIds =
            (events.take(20).map { it.eventId } + sessions.take(10).map { it.playbackSessionId }).distinct()

        // 1. Explicit user ratings, reactions, favorites, and recommendation feedback
        val explicitRating = animeFeatures?.explicitRatingNormalized
        val explicitReaction = animeFeatures?.explicitReaction
        val isFavorite = animeFeatures?.isFavorite == true
        val recDismissed = events.any { it.eventType == YtieEventType.RECOMMENDATION_DISMISSED }

        if (explicitRating != null) {
            val isPos = explicitRating >= 0.65
            val isNeg = explicitRating <= 0.40
            val dir = when {
                isPos -> EvidenceDirection.POSITIVE
                isNeg -> EvidenceDirection.NEGATIVE
                else -> EvidenceDirection.AMBIGUOUS
            }
            val mag = when {
                isPos -> ((explicitRating - 0.5) * 2.0).toFloat().coerceIn(0.30f, 1.0f)
                isNeg -> ((0.5 - explicitRating) * 2.0).toFloat().coerceIn(0.35f, 1.0f)
                else -> 0.35f
            }
            val conf = (if (completeness == BehaviouralDataCompleteness.LEGACY_ONLY) 0.72f else 0.94f)
            evidences.add(
                buildEvidence(
                    dedupGroupId = "explicit_rating:$canonicalAnimeKey",
                    canonicalAnimeKey = canonicalAnimeKey,
                    granularity = EvidenceGranularity.ANIME,
                    evidenceType =
                    if (isNeg) {
                        PreferenceEvidenceType.NEGATIVE_EXPLICIT_FEEDBACK
                    } else {
                        PreferenceEvidenceType
                            .POSITIVE_EXPLICIT_FEEDBACK
                    },
                    direction = dir,
                    magnitude = mag,
                    confidence = conf,
                    contentConfidence = 1.0f,
                    alignmentConfidence = 1.0f,
                    completeness = completeness,
                    sourceObservationIds = animeObsIds,
                    temporalPattern = TemporalPatternKind.EXPLICIT_ENDURING,
                    firstObservedUtcMs = firstObs,
                    latestObservedUtcMs = latestObs,
                    isExplicit = true,
                    summary = "Explicit score ${(explicitRating * 100).toInt()}% recorded for this anime.",
                    observedFacts = listOf("Explicit normalized score=${"%.2f".format(explicitRating)}"),
                    supportingSignals = listOf("User-entered score"),
                    limitations =
                    if (completeness == BehaviouralDataCompleteness
                            .LEGACY_ONLY
                    ) {
                        listOf("Imported from legacy tracker record")
                    } else {
                        emptyList()
                    },
                ),
            )
        }

        if (explicitReaction == "LIKE" || explicitReaction == "DISLIKE" || isFavorite || recDismissed) {
            val isNeg = explicitReaction == "DISLIKE" || recDismissed
            val isPos = explicitReaction == "LIKE" || (isFavorite && !isNeg)
            val conflict = (isFavorite || explicitReaction == "LIKE") && isNeg
            val dir = when {
                conflict -> EvidenceDirection.AMBIGUOUS
                isNeg -> EvidenceDirection.NEGATIVE
                isPos -> EvidenceDirection.POSITIVE
                else -> EvidenceDirection.AMBIGUOUS
            }
            val type = when {
                conflict -> PreferenceEvidenceType.AMBIGUOUS_SIGNAL
                isNeg -> PreferenceEvidenceType.NEGATIVE_EXPLICIT_FEEDBACK
                else -> PreferenceEvidenceType.POSITIVE_EXPLICIT_FEEDBACK
            }
            evidences.add(
                buildEvidence(
                    dedupGroupId = "explicit_reaction:$canonicalAnimeKey",
                    canonicalAnimeKey = canonicalAnimeKey,
                    granularity = EvidenceGranularity.ANIME,
                    evidenceType = type,
                    direction = dir,
                    magnitude = if (conflict) 0.50f else 0.85f,
                    confidence = if (conflict) 0.45f else 0.92f,
                    contentConfidence = 1.0f,
                    alignmentConfidence = 1.0f,
                    completeness = completeness,
                    sourceObservationIds = animeObsIds,
                    temporalPattern = TemporalPatternKind.EXPLICIT_ENDURING,
                    firstObservedUtcMs = firstObs,
                    latestObservedUtcMs = latestObs,
                    isExplicit = true,
                    contradictoryCount = if (conflict) 1 else 0,
                    contradictoryObs =
                    if (conflict) {
                        listOf("Conflicting positive favorite/like and negative reaction/dismissal")
                    } else {
                        emptyList()
                    },
                    summary = when {
                        conflict -> "Explicit signals conflict between positive interest and dismissal/dislike."
                        isNeg -> "Explicit negative feedback or dismissal recorded."
                        else -> "Explicit positive preference (like/favorite) recorded."
                    },
                    observedFacts = listOfNotNull(
                        explicitReaction?.let { "Explicit reaction: $it" },
                        if (isFavorite) "Marked favorite in library" else null,
                        if (recDismissed) "Dismissed recommendation as not interested" else null,
                    ),
                    supportingSignals = listOf("Explicit user action"),
                ),
            )
        }

        // 2. Curiosity / recurring discovery without playback (NEVER counted as enjoyment!)
        val hasPlayback = sessions.any { !it.isImported && it.activeWatchMs >= 15_000L }
        val nonInactivityVisits = (
            animeFeatures?.detailsVisitCount
                ?: 0
            ) -
            confounderReport.suspectedInactivityDwellCount
        if (!hasPlayback &&
            (
                recurring.isSustainedRecurringInterest ||
                    nonInactivityVisits >= 2 ||
                    sequences.any { it.pattern == ReconstructedSequencePattern.FREQUENTLY_SEARCHED_NEVER_WATCHED }
                )
        ) {
            val mag = (0.35f + recurring.revisitCount * 0.12f + recurring.searchRecurrenceCount * 0.12f).coerceIn(
                0.30f,
                0.85f,
            )
            val conf = (recurring.confidence * completenessFactor).coerceIn(0.20f, 0.78f)
            evidences.add(
                buildEvidence(
                    dedupGroupId = "curiosity_no_playback:$canonicalAnimeKey",
                    canonicalAnimeKey = canonicalAnimeKey,
                    granularity = EvidenceGranularity.ANIME,
                    evidenceType = if (recurring.isSustainedRecurringInterest) {
                        PreferenceEvidenceType.RECURRING_INTEREST
                    } else {
                        PreferenceEvidenceType.CURIOSITY_WITHOUT_PREFERENCE
                    },
                    direction = EvidenceDirection.NEUTRAL_CURIOSITY,
                    magnitude = mag,
                    confidence = conf,
                    contentConfidence = 1.0f,
                    alignmentConfidence = 1.0f,
                    completeness = completeness,
                    confounders = confounderReport.confounders,
                    sourceObservationIds = animeObsIds,
                    supportingCount = maxOf(1, recurring.revisitCount + recurring.searchRecurrenceCount),
                    temporalPattern = continuity.temporalPattern,
                    firstObservedUtcMs = firstObs,
                    latestObservedUtcMs = latestObs,
                    isExplicit = false,
                    summary =
                    "Recurring interest or curiosity observed without playback; enjoyment is not established.",
                    observedFacts = listOf(
                        "Details visits: ${animeFeatures?.detailsVisitCount ?: 0}",
                        "Search recurrence sessions: ${recurring.searchRecurrenceCount}",
                        "Playback initiated: false",
                    ),
                    supportingSignals = listOf(intent.explanation),
                    limitations = listOf("No playback completed; cannot confirm positive or negative taste"),
                ),
            )
        }

        // 3. Viewing continuity & completion evidence (respecting currently airing shows and confounders!)
        if (hasPlayback && continuity.episodesStarted > 0) {
            val isSubstantial = continuity.episodesCompleted >= 2 ||
                (continuity.episodesCompleted >= 1 && continuity.completionFractionOfAvailable >= 0.65f)
            val isExplicitDropped = animeFeatures?.watchLifecycleState == WatchLifecycleState.EXPLICIT_DROPPED ||
                sequences.any { it.pattern == ReconstructedSequencePattern.STARTED_EXPLICIT_DROPPED }

            when {
                isExplicitDropped && confounderReport.shouldWithholdNegativeContentInference -> {
                    // Technical confounders explain drop -> withhold negative content attribution!
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "confounded_drop:$canonicalAnimeKey",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.TECHNICAL_CONFOUNDER,
                            direction = EvidenceDirection.AMBIGUOUS,
                            magnitude = 0.50f,
                            confidence = 0.40f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            confounders = confounderReport.confounders,
                            sourceObservationIds = animeObsIds,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary =
                            "Negative content inference withheld because technical playback failures occurred.",
                            observedFacts = listOf(
                                "Technical failures: " +
                                    "${confounderReport.failedStreamCount + confounderReport.decoderErrorCount}",
                                "Buffering ratio: ${(confounderReport.bufferingRatio * 100).toInt()}%",
                            ),
                            supportingSignals = listOf("Watch status changed to dropped"),
                            limitations =
                            listOf("Technical confounders prevent attributing abandonment to content dislike"),
                        ),
                    )
                }

                isExplicitDropped -> {
                    val returnedAfterDrop = continuity.returnedAfterProlongedInactivity &&
                        sessions.lastOrNull()?.let { !it.isImported && it.activeWatchMs >= 60_000L } == true
                    val dir = if (returnedAfterDrop) EvidenceDirection.AMBIGUOUS else EvidenceDirection.NEGATIVE
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "explicit_drop:$canonicalAnimeKey",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = if (returnedAfterDrop) {
                                PreferenceEvidenceType.AMBIGUOUS_SIGNAL
                            } else {
                                PreferenceEvidenceType.NEGATIVE_BEHAVIOURAL
                            },
                            direction = dir,
                            magnitude = if (returnedAfterDrop) 0.45f else 0.72f,
                            confidence = (if (returnedAfterDrop) 0.42f else 0.76f) * completenessFactor,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            confounders = confounderReport.confounders,
                            sourceObservationIds = animeObsIds,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            contradictoryCount = if (returnedAfterDrop) 1 else 0,
                            contradictoryObs =
                            if (returnedAfterDrop) {
                                listOf("Later viewing session resumed after earlier drop")
                            } else {
                                emptyList()
                            },
                            summary = if (returnedAfterDrop) {
                                "Earlier dropped status conflicts with subsequent viewing resumption."
                            } else {
                                "Anime was explicitly marked dropped after exposure without major technical failures."
                            },
                            observedFacts =
                            listOf(
                                "Episodes started: ${continuity.episodesStarted}, completed: " +
                                    "${continuity.episodesCompleted}",
                            ),
                            supportingSignals = listOf("Explicit dropped status"),
                        ),
                    )
                }

                isSubstantial -> {
                    val mag = (0.45f + continuity.completionFractionOfAvailable * 0.45f).coerceIn(0.45f, 0.90f)
                    val conf =
                        (
                            continuity.continuityConfidence *
                                completenessFactor *
                                (
                                    1f -
                                        confounderReport
                                            .severityScore *
                                        0.4f
                                    )
                            )
                            .coerceIn(0.20f, 0.86f)
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "continuity:$canonicalAnimeKey",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.CONTINUITY_ENGAGEMENT,
                            direction = EvidenceDirection.POSITIVE,
                            magnitude = mag,
                            confidence = conf,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            confounders = confounderReport.confounders,
                            sourceObservationIds = animeObsIds,
                            supportingCount = continuity.episodesCompleted,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary = if (continuity.returnedAfterProlongedInactivity) {
                                "Returning interest supported by resuming and completing " +
                                    "${continuity.episodesCompleted}/${continuity.availableEpisodes} available " +
                                    "episodes."
                            } else {
                                "Consistent viewing continuity across " +
                                    "${continuity.episodesCompleted}/${continuity.availableEpisodes} available " +
                                    "episodes."
                            },
                            observedFacts = listOf(
                                "Completed ${continuity.episodesCompleted} of ${continuity.availableEpisodes} " +
                                    "available episodes",
                                "Currently airing: ${continuity.isCurrentlyAiring}",
                            ),
                            supportingSignals = listOf("Multi-episode viewing continuity"),
                            limitations = if (continuity.isCurrentlyAiring) {
                                listOf(
                                    "Currently airing; future unreleased episodes excluded from completion denominator",
                                )
                            } else {
                                emptyList()
                            },
                        ),
                    )
                }

                confounderReport.shouldWithholdNegativeContentInference -> {
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "confounded_abandon:$canonicalAnimeKey",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.TECHNICAL_CONFOUNDER,
                            direction = EvidenceDirection.AMBIGUOUS,
                            magnitude = 0.40f,
                            confidence = 0.35f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            confounders = confounderReport.confounders,
                            sourceObservationIds = animeObsIds,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary =
                            "Short/incomplete viewing occurred alongside technical issues; negative preference " +
                                "withheld.",
                            observedFacts =
                            listOf(
                                "Technical confounders: ${confounderReport.confounders.joinToString {
                                    it.name
                                }}",
                            ),
                            supportingSignals = listOf("Incomplete playback with technical errors"),
                            limitations = listOf("Cannot separate content preference from stream/decoder failure"),
                        ),
                    )
                }

                else -> {
                    // Partial or inactive without explicit drop -> INSUFFICIENT / AMBIGUOUS (never negative!)
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "partial_exposure:$canonicalAnimeKey",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.INSUFFICIENT_EVIDENCE,
                            direction = EvidenceDirection.INSUFFICIENT,
                            magnitude = 0.25f,
                            confidence = (0.30f * completenessFactor).coerceIn(0.10f, 0.50f),
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            confounders = confounderReport.confounders,
                            sourceObservationIds = animeObsIds,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary =
                            "Incomplete or paused viewing without explicit drop is treated as insufficient " +
                                "evidence, not dislike.",
                            observedFacts =
                            listOf(
                                "Started ${continuity.episodesStarted}, completed ${continuity.episodesCompleted}",
                            ),
                            supportingSignals = listOf("Partial playback exposure"),
                            limitations = listOf("Inactivity or partial progress does not imply negative preference"),
                        ),
                    )
                }
            }
        }

        // 4. Rewatch & Replay interpretations + Unknown Scene Preservation (Section 14)
        for (replay in replays) {
            when (replay.classification) {
                RepeatViewingClassification.DELIBERATE_ANIME_REWATCH,
                RepeatViewingClassification.DELIBERATE_EPISODE_REWATCH,
                -> {
                    val epProfile = content?.episodeByKey(replay.episodeKey)
                    val isEpisodeLevel = replay.classification == RepeatViewingClassification.DELIBERATE_EPISODE_REWATCH
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "rewatch:${replay.episodeKey}:${replay.editionKey}",
                            canonicalAnimeKey = canonicalAnimeKey,
                            episodeKey = replay.episodeKey,
                            granularity =
                            if (isEpisodeLevel) EvidenceGranularity.EPISODE else EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.REWATCH_AFFINITY,
                            direction = EvidenceDirection.POSITIVE,
                            magnitude = (0.65f + (replay.repeatCount - 2).coerceAtLeast(0) * 0.12f).coerceIn(
                                0.65f,
                                0.95f,
                            ),
                            confidence = (replay.confidence * completenessFactor).coerceIn(0.25f, 0.88f),
                            contentConfidence = epProfile?.confidence ?: 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            confounders = confounderReport.confounders,
                            sourceObservationIds =
                            listOf("replay:${replay.episodeKey}:${replay.startMs}-${replay.endMs}"),
                            supportingCount = replay.repeatCount,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary =
                            if (replay.classification == RepeatViewingClassification.DELIBERATE_ANIME_REWATCH) {
                                "Potential affinity supported by deliberate multi-episode rewatching."
                            } else {
                                "Deliberate episode rewatch (${replay.repeatCount}x) observed across clean sessions."
                            },
                            observedFacts =
                            listOf(
                                "Episode rewatch count=${replay.repeatCount}, " +
                                    "crossSession=${replay.crossSessionConsistent}",
                            ),
                            supportingSignals = listOf("Non-error voluntary rewatch"),
                        ),
                    )
                    // Attach to grounded episode-level features ONLY (never blindly copied from parent anime!)
                    if (epProfile != null) {
                        for (epFeat in epProfile.features.filter {
                            it.presenceState == FeaturePresenceState.PRESENT &&
                                (includeSpoilers || !it.isSpoilerSensitive)
                        }.take(5)) {
                            evidences.add(
                                buildEvidence(
                                    dedupGroupId = "ep_rewatch_feat:$canonicalAnimeKey:${epFeat.featureId}",
                                    canonicalAnimeKey = canonicalAnimeKey,
                                    episodeKey = replay.episodeKey,
                                    contentFeatureId = epFeat.featureId,
                                    granularity = EvidenceGranularity.EPISODE,
                                    evidenceType = PreferenceEvidenceType.REWATCH_AFFINITY,
                                    direction = EvidenceDirection.POSITIVE,
                                    magnitude = (0.55f * epFeat.relevance).coerceIn(0.20f, 0.85f),
                                    confidence =
                                    (replay.confidence * epFeat.confidence * completenessFactor).coerceIn(
                                        0.20f,
                                        0.80f,
                                    ),
                                    contentConfidence = epFeat.confidence,
                                    alignmentConfidence = 1.0f,
                                    completeness = completeness,
                                    sourceObservationIds =
                                    listOf("ep_rewatch:${replay.episodeKey}:${epFeat.featureId}"),
                                    temporalPattern = continuity.temporalPattern,
                                    firstObservedUtcMs = firstObs,
                                    latestObservedUtcMs = latestObs,
                                    isExplicit = false,
                                    isSpoilerSensitive = epFeat.isSpoilerSensitive,
                                    summary =
                                    "Episode-level characteristic '${epFeat.featureId}' present in deliberately " +
                                        "rewatched episode.",
                                    observedFacts = listOf("Grounded in episode-level metadata"),
                                    implicatedFeatures = listOf(epFeat.featureId),
                                    supportingSignals = listOf("Deliberate episode rewatch"),
                                ),
                            )
                        }
                    }
                }

                RepeatViewingClassification.DELIBERATE_SCENE_REPLAY -> {
                    val hasScene = replay.matchedSceneId != null && replay.matchedFeatureIds.isNotEmpty()
                    if (hasScene) {
                        for (fid in replay.matchedFeatureIds.take(4)) {
                            evidences.add(
                                buildEvidence(
                                    dedupGroupId =
                                    "scene_replay:$canonicalAnimeKey:${replay.episodeKey}:" +
                                        "${replay.matchedSceneId}:$fid",
                                    canonicalAnimeKey = canonicalAnimeKey,
                                    episodeKey = replay.episodeKey,
                                    sceneId = replay.matchedSceneId,
                                    contentFeatureId = fid,
                                    granularity = EvidenceGranularity.SCENE,
                                    evidenceType = PreferenceEvidenceType.REPLAY_CANDIDATE_INTEREST,
                                    // Candidate interest (positive only if corroborated cross-session or explicit, else
                                    // NEUTRAL_CURIOSITY)
                                    direction = if (replay.crossSessionConsistent || explicitReaction == "LIKE") {
                                        EvidenceDirection.POSITIVE
                                    } else {
                                        EvidenceDirection.NEUTRAL_CURIOSITY
                                    },
                                    magnitude =
                                    (0.45f + (replay.repeatCount - 2).coerceAtLeast(0) * 0.12f).coerceIn(
                                        0.40f,
                                        0.85f,
                                    ),
                                    confidence = (replay.confidence * 0.80f * completenessFactor).coerceIn(
                                        0.25f,
                                        0.78f,
                                    ),
                                    contentConfidence = 0.85f,
                                    alignmentConfidence = 0.90f,
                                    completeness = completeness,
                                    sourceObservationIds =
                                    listOf("scene_replay:${replay.episodeKey}:${replay.startMs}-${replay.endMs}"),
                                    supportingCount = replay.repeatCount,
                                    temporalPattern = continuity.temporalPattern,
                                    firstObservedUtcMs = firstObs,
                                    latestObservedUtcMs = latestObs,
                                    isExplicit = false,
                                    summary =
                                    "Repeatedly replayed scene aligns with '$fid' (candidate interest signal).",
                                    observedFacts =
                                    listOf(
                                        "Interval [${replay.startMs}..${replay.endMs}ms] replayed " +
                                            "${replay.repeatCount}x",
                                    ),
                                    implicatedFeatures = listOf(fid),
                                    supportingSignals = listOf("Aligned scene replay"),
                                    limitations =
                                    listOf(
                                        "Scene replay is a candidate interest signal, not standalone proof of " +
                                            "enjoyment",
                                    ),
                                ),
                            )
                        }
                    } else {
                        // Section 14: Preserve unknown scene replay for future backfill without fabricating scene
                        // meaning!
                        val obsId =
                            "unres:${YtieContentRef.sha256(
                                "${replay.episodeKey}|${replay.editionKey}|REPLAY|${replay.startMs}|${replay.endMs}",
                            ).take(24)}"
                        unresolved.add(
                            UnresolvedContentObservation(
                                observationId = obsId,
                                canonicalAnimeKey = canonicalAnimeKey,
                                episodeKey = replay.episodeKey,
                                editionKey = replay.editionKey,
                                observedInteraction = "REPLAYED_INTERVAL",
                                intervalStartMs = replay.startMs,
                                intervalEndMs = replay.endMs,
                                repeatCount = replay.repeatCount,
                                behaviouralConfidence = replay.confidence,
                                reason = if (content?.scenesForEpisode(replay.episodeKey).isNullOrEmpty()) {
                                    "MISSING_SCENE_METADATA"
                                } else {
                                    "UNKNOWN_ALIGNMENT"
                                },
                                occurredAtUtcMs = latestObs,
                            ),
                        )
                        evidences.add(
                            buildEvidence(
                                dedupGroupId = "unres_replay:${replay.episodeKey}:${replay.startMs}-${replay.endMs}",
                                canonicalAnimeKey = canonicalAnimeKey,
                                episodeKey = replay.episodeKey,
                                granularity = EvidenceGranularity.EPISODE,
                                evidenceType = PreferenceEvidenceType.UNRESOLVED_OBSERVATION,
                                direction = EvidenceDirection.NEUTRAL_CURIOSITY,
                                magnitude = 0.45f,
                                confidence = 0.30f,
                                contentConfidence = 0.0f,
                                alignmentConfidence = 0.0f,
                                completeness = completeness,
                                confounders = listOf(ConfoundingFactor.MISSING_SCENE_METADATA),
                                sourceObservationIds = listOf(obsId),
                                supportingCount = replay.repeatCount,
                                temporalPattern = continuity.temporalPattern,
                                firstObservedUtcMs = firstObs,
                                latestObservedUtcMs = latestObs,
                                isExplicit = false,
                                needsContentBackfill = true,
                                summary =
                                "Scene replay preserved at episode level because scene annotations or alignment " +
                                    "are missing.",
                                observedFacts =
                                listOf(
                                    "Interval [${replay.startMs}..${replay.endMs}ms] replayed " +
                                        "${replay.repeatCount}x",
                                ),
                                supportingSignals = listOf("Precise replay timestamp preserved for backfill"),
                                limitations =
                                listOf("Scene interpretation unavailable because content annotations are missing"),
                            ),
                        )
                    }
                }

                RepeatViewingClassification.DIALOGUE_RECOVERY_REWIND,
                RepeatViewingClassification.TECHNICAL_ERROR_RESTART,
                -> {
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "non_taste_repeat:${replay.episodeKey}:${replay.startMs}",
                            canonicalAnimeKey = canonicalAnimeKey,
                            episodeKey = replay.episodeKey,
                            granularity = EvidenceGranularity.EPISODE,
                            evidenceType = PreferenceEvidenceType.AMBIGUOUS_SIGNAL,
                            direction = EvidenceDirection.AMBIGUOUS,
                            magnitude = 0.20f,
                            confidence = 0.35f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            sourceObservationIds = listOf("repeat:${replay.episodeKey}:${replay.startMs}"),
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary =
                            if (replay.classification == RepeatViewingClassification.DIALOGUE_RECOVERY_REWIND) {
                                "Short backward seek interpreted as dialogue recovery rather than preference signal."
                            } else {
                                "Playback restart followed a technical failure rather than deliberate rewatching."
                            },
                            observedFacts =
                            listOf(
                                "Classification=${replay.classification.name}, " +
                                    "span=${replay.endMs - replay.startMs}ms",
                            ),
                            supportingSignals = listOf("Short rewind or post-error restart"),
                        ),
                    )
                }

                else -> Unit
            }
        }

        // 5. Selective non-OP/ED skips -> conservative negative evidence only when reliably annotated
        for (skip in skips) {
            if (skip.isRepeatedSelectiveSkip &&
                !skip.isKnownOpEdRecap &&
                !skip.isSuspectedOpEdHeuristic &&
                !skip.isAutomaticSkip &&
                !skip.isConfounded &&
                skip.matchedFeatureIds.isNotEmpty()
            ) {
                for (fid in skip.matchedFeatureIds.take(3)) {
                    evidences.add(
                        buildEvidence(
                            dedupGroupId = "selective_skip:$canonicalAnimeKey:${skip.matchedSceneId}:$fid",
                            canonicalAnimeKey = canonicalAnimeKey,
                            episodeKey = skip.episodeKey,
                            sceneId = skip.matchedSceneId,
                            contentFeatureId = fid,
                            granularity = EvidenceGranularity.SCENE,
                            evidenceType = PreferenceEvidenceType.SELECTIVE_SKIP_DISLIKE,
                            direction = EvidenceDirection.NEGATIVE,
                            magnitude = 0.48f,
                            confidence = (skip.confidence * completenessFactor * 0.75f).coerceIn(0.20f, 0.65f),
                            contentConfidence = 0.80f,
                            alignmentConfidence = 0.85f,
                            completeness = completeness,
                            sourceObservationIds = listOf("skip:${skip.episodeKey}:${skip.startMs}-${skip.endMs}"),
                            supportingCount = skip.skipCount,
                            temporalPattern = continuity.temporalPattern,
                            firstObservedUtcMs = firstObs,
                            latestObservedUtcMs = latestObs,
                            isExplicit = false,
                            summary =
                            "Repeated selective skipping of annotated '$fid' scene (conservative negative signal).",
                            observedFacts =
                            listOf(
                                "Skipped [${skip.startMs}..${skip.endMs}ms] ${skip.skipCount}x outside OP/ED " +
                                    "window",
                            ),
                            implicatedFeatures = listOf(fid),
                            supportingSignals = listOf("Repeated deliberate forward seek across annotated scene"),
                        ),
                    )
                }
            } else if (!skip.isKnownOpEdRecap &&
                !skip.isSuspectedOpEdHeuristic &&
                !skip.isAutomaticSkip &&
                !skip.isConfounded &&
                skip.matchedSceneId == null
            ) {
                val obsId =
                    "unres:${YtieContentRef.sha256(
                        "${skip.episodeKey}|${skip.editionKey}|SKIP|${skip.startMs}|${skip.endMs}",
                    ).take(24)}"
                unresolved.add(
                    UnresolvedContentObservation(
                        observationId = obsId,
                        canonicalAnimeKey = canonicalAnimeKey,
                        episodeKey = skip.episodeKey,
                        editionKey = skip.editionKey,
                        observedInteraction = "SKIPPED_INTERVAL",
                        intervalStartMs = skip.startMs,
                        intervalEndMs = skip.endMs,
                        repeatCount = skip.skipCount,
                        behaviouralConfidence = skip.confidence,
                        reason = if (content?.scenesForEpisode(skip.episodeKey).isNullOrEmpty()) {
                            "MISSING_SCENE_METADATA"
                        } else {
                            "UNKNOWN_ALIGNMENT"
                        },
                        occurredAtUtcMs = latestObs,
                    ),
                )
            }
        }

        // 6. Playback source reliability signals (kept strictly separate from anime content taste!)
        for (srcSig in confounderReport.sourcePreferenceSignals) {
            if (srcSig.direction == EvidenceDirection.AMBIGUOUS) continue
            evidences.add(
                buildEvidence(
                    dedupGroupId = "source_pref:${srcSig.sourceId}:$canonicalAnimeKey",
                    canonicalAnimeKey = canonicalAnimeKey,
                    granularity = EvidenceGranularity.PLAYBACK_SOURCE,
                    evidenceType = PreferenceEvidenceType.PLAYBACK_SOURCE_PREFERENCE,
                    direction = srcSig.direction,
                    magnitude = if (srcSig.direction == EvidenceDirection.NEGATIVE) 0.65f else 0.55f,
                    confidence = srcSig.confidence,
                    contentConfidence = 1.0f,
                    alignmentConfidence = 1.0f,
                    completeness = completeness,
                    sourceObservationIds = listOf("source:${srcSig.sourceId}"),
                    supportingCount = srcSig.successCount + srcSig.failureCount,
                    temporalPattern = TemporalPatternKind.RECENT_INTEREST,
                    firstObservedUtcMs = firstObs,
                    latestObservedUtcMs = latestObs,
                    isExplicit = false,
                    summary =
                    "Playback source ${srcSig.sourceId} reliability signal (${srcSig.successCount} ok, " +
                        "${srcSig.failureCount} failed), kept separate from content taste.",
                    observedFacts = listOf("Buffering ratio=${(srcSig.bufferingRatio * 100).toInt()}%"),
                    supportingSignals = listOf("Stream resolution and buffering telemetry"),
                ),
            )
        }

        // 7. Anime-level content feature projection (avoiding equal blind weight & single-anime inflation!)
        val animeAnchor = evidences.firstOrNull {
            it.granularity == EvidenceGranularity.ANIME &&
                (it.direction == EvidenceDirection.POSITIVE || it.direction == EvidenceDirection.NEGATIVE)
        }
        val visibleAnimeFeatures = content?.anime?.visibleFeatures(includeSpoilers = includeSpoilers).orEmpty()
        if (animeAnchor != null && visibleAnimeFeatures.isNotEmpty()) {
            // Rank by relevance * taxonomy specificity, keep bounded top features per anime
            val rankedFeatures = visibleAnimeFeatures
                .sortedByDescending { feat ->
                    val spec = ContentTaxonomyRegistry.getById(feat.featureId)?.specificity ?: 0.5f
                    feat.relevance * feat.confidence * (0.5f + spec)
                }
                .take(MAX_FEATURES_PROJECTED_PER_ANIME)

            val sharedGroup = "anime_proj:$canonicalAnimeKey:${animeAnchor.direction.name}"
            for (feat in rankedFeatures) {
                val spec = ContentTaxonomyRegistry.getById(feat.featureId)?.specificity ?: 0.5f
                val scaledMag = (animeAnchor.magnitude * feat.relevance * (0.45f + 0.55f * spec))
                    .coerceIn(0.15f, 0.90f)
                val scaledConf = (animeAnchor.confidence * feat.confidence * 0.85f).coerceIn(0.10f, 0.85f)
                evidences.add(
                    buildEvidence(
                        dedupGroupId = sharedGroup,
                        canonicalAnimeKey = canonicalAnimeKey,
                        contentFeatureId = feat.featureId,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType = if (animeAnchor.direction == EvidenceDirection.POSITIVE) {
                            PreferenceEvidenceType.POSITIVE_BEHAVIOURAL
                        } else {
                            PreferenceEvidenceType.NEGATIVE_BEHAVIOURAL
                        },
                        direction = animeAnchor.direction,
                        magnitude = scaledMag,
                        confidence = scaledConf,
                        contentConfidence = feat.confidence,
                        alignmentConfidence = 1.0f,
                        completeness = completeness,
                        confounders = animeAnchor.confoundingFactors,
                        sourceObservationIds = animeAnchor.sourceObservationIds,
                        temporalPattern = animeAnchor.temporalPattern,
                        firstObservedUtcMs = firstObs,
                        latestObservedUtcMs = latestObs,
                        isExplicit = false,
                        isSpoilerSensitive = feat.isSpoilerSensitive,
                        summary =
                        "Content feature '${feat.featureId}' observed via " +
                            "${animeAnchor.evidenceType.name.lowercase()}.",
                        observedFacts =
                        listOf(
                            "Feature relevance=${"%.2f".format(feat.relevance)}, " +
                                "contentConf=${"%.2f".format(feat.confidence)}",
                        ),
                        implicatedFeatures = listOf(feat.featureId),
                        supportingSignals = listOf(animeAnchor.explanation.summary),
                    ),
                )
            }
        }

        // 8. Within-anime contrastive check (Section 18: liked/completed anime with selective negative scene evidence)
        val hasPositiveAnimeAnchor = evidences.any {
            it.granularity == EvidenceGranularity.ANIME && it.direction == EvidenceDirection.POSITIVE
        }
        val selectiveNegScenes = evidences.filter {
            it.evidenceType == PreferenceEvidenceType.SELECTIVE_SKIP_DISLIKE && it.contentFeatureId != null
        }
        if (hasPositiveAnimeAnchor && selectiveNegScenes.isNotEmpty()) {
            for (negScene in selectiveNegScenes) {
                val fid = negScene.contentFeatureId ?: continue
                evidences.add(
                    buildEvidence(
                        dedupGroupId = "contrast_within:$canonicalAnimeKey:$fid",
                        canonicalAnimeKey = canonicalAnimeKey,
                        episodeKey = negScene.episodeKey,
                        sceneId = negScene.sceneId,
                        contentFeatureId = fid,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType = PreferenceEvidenceType.CONTRASTIVE_FEATURE_SIGNAL,
                        direction = EvidenceDirection.NEGATIVE,
                        magnitude = 0.62f,
                        confidence = (negScene.confidence * 0.90f).coerceIn(0.20f, 0.72f),
                        contentConfidence = negScene.contentAnnotationConfidence,
                        alignmentConfidence = negScene.timelineAlignmentConfidence,
                        completeness = completeness,
                        sourceObservationIds = negScene.sourceObservationIds,
                        temporalPattern = continuity.temporalPattern,
                        firstObservedUtcMs = firstObs,
                        latestObservedUtcMs = latestObs,
                        isExplicit = false,
                        summary =
                        "Within-anime contrast: anime engaged positively overall, while '$fid' scenes were " +
                            "selectively skipped.",
                        observedFacts = negScene.explanation.observedFacts,
                        implicatedFeatures = listOf(fid),
                        supportingSignals = listOf("Within-anime selective skip contrast"),
                    ),
                )
            }
        }

        // 9. Apply explicit user corrections (Section 23) — overrides contradictory inferred evidence!
        val correctedEvidences = applyCorrections(
            canonicalAnimeKey,
            evidences,
            activeCorrections,
            completeness,
            nowUtcMs,
        )
        return AnimeEvidenceGenerationResult(
            evidences = correctedEvidences.distinctBy { it.evidenceId },
            unresolvedObservations = unresolved.distinctBy { it.observationId },
        )
    }

    /**
     * Generates cross-anime contrastive and bounded conditional feature-combination
     * evidence across exposed anime only (never treating unobserved catalogue items as negative).
     */
    fun generateCrossAnimeEvidence(
        animeEvidences: List<PreferenceEvidence>,
        contentByAnime: Map<String, HierarchicalAnimeContent>,
        includeSpoilers: Boolean = false,
        nowUtcMs: Long = System.currentTimeMillis(),
    ): List<PreferenceEvidence> {
        val out = mutableListOf<PreferenceEvidence>()

        // Identify exposed anime with clear positive or negative anchor
        val positiveAnime = animeEvidences.filter {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE &&
                it.granularity == EvidenceGranularity.ANIME &&
                it.direction == EvidenceDirection.POSITIVE
        }.map { it.canonicalAnimeKey }.toSet()

        val negativeAnime = animeEvidences.filter {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE &&
                it.granularity == EvidenceGranularity.ANIME &&
                it.direction == EvidenceDirection.NEGATIVE
        }.map { it.canonicalAnimeKey }.toSet()

        if (positiveAnime.size + negativeAnime.size < 2) return emptyList()

        // Cross-anime contrastive feature signals (compare positive vs negative exposed anime)
        val featurePosAnime = mutableMapOf<String, MutableSet<String>>()
        val featureNegAnime = mutableMapOf<String, MutableSet<String>>()
        for (animeKey in positiveAnime + negativeAnime) {
            val feats = contentByAnime[animeKey]?.anime?.visibleFeatures(includeSpoilers).orEmpty()
                .filter { it.relevance >= 0.40f && it.confidence >= 0.50f }
            for (f in feats) {
                if (animeKey in positiveAnime) featurePosAnime.getOrPut(f.featureId) { mutableSetOf() }.add(animeKey)
                if (animeKey in negativeAnime) featureNegAnime.getOrPut(f.featureId) { mutableSetOf() }.add(animeKey)
            }
        }

        val allObservedFeatures = (featurePosAnime.keys + featureNegAnime.keys).distinct()
        for (fid in allObservedFeatures) {
            val posCount = featurePosAnime[fid]?.size ?: 0
            val negCount = featureNegAnime[fid]?.size ?: 0
            if (posCount >= 2 && negCount == 0 && negativeAnime.isNotEmpty()) {
                val supportKeys = featurePosAnime[fid]!!.toList().sorted()
                out.add(
                    buildEvidence(
                        dedupGroupId = "cross_contrast_pos:$fid",
                        canonicalAnimeKey = supportKeys.first(),
                        contentFeatureId = fid,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType = PreferenceEvidenceType.CONTRASTIVE_FEATURE_SIGNAL,
                        direction = EvidenceDirection.POSITIVE,
                        magnitude = (0.50f + min(posCount, 5) * 0.08f).coerceIn(0.50f, 0.90f),
                        confidence = (0.45f + min(posCount, 5) * 0.08f).coerceIn(0.40f, 0.82f),
                        contentConfidence = 0.78f,
                        alignmentConfidence = 1.0f,
                        completeness = BehaviouralDataCompleteness.COMPLETE,
                        sourceObservationIds = supportKeys.map { "anime:$it" },
                        supportingCount = posCount,
                        temporalPattern = TemporalPatternKind.LONG_TERM_RECURRING,
                        firstObservedUtcMs = nowUtcMs,
                        latestObservedUtcMs = nowUtcMs,
                        isExplicit = false,
                        summary =
                        "Contrastive pattern: '$fid' recurs across $posCount positively engaged anime and 0 " +
                            "negatively engaged anime.",
                        observedFacts = listOf("Positive exposed anime=$posCount, Negative exposed anime=$negCount"),
                        implicatedFeatures = listOf(fid),
                        supportingSignals = supportKeys,
                    ),
                )
            } else if (negCount >= 2 && posCount == 0 && positiveAnime.isNotEmpty()) {
                val supportKeys = featureNegAnime[fid]!!.toList().sorted()
                out.add(
                    buildEvidence(
                        dedupGroupId = "cross_contrast_neg:$fid",
                        canonicalAnimeKey = supportKeys.first(),
                        contentFeatureId = fid,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType = PreferenceEvidenceType.CONTRASTIVE_FEATURE_SIGNAL,
                        direction = EvidenceDirection.NEGATIVE,
                        magnitude = (0.48f + min(negCount, 5) * 0.08f).coerceIn(0.45f, 0.85f),
                        confidence = (0.42f + min(negCount, 5) * 0.07f).coerceIn(0.35f, 0.78f),
                        contentConfidence = 0.78f,
                        alignmentConfidence = 1.0f,
                        completeness = BehaviouralDataCompleteness.COMPLETE,
                        sourceObservationIds = supportKeys.map { "anime:$it" },
                        supportingCount = negCount,
                        temporalPattern = TemporalPatternKind.LONG_TERM_RECURRING,
                        firstObservedUtcMs = nowUtcMs,
                        latestObservedUtcMs = nowUtcMs,
                        isExplicit = false,
                        summary =
                        "Contrastive pattern: '$fid' recurs across $negCount negatively engaged anime and 0 " +
                            "positively engaged anime.",
                        observedFacts = listOf("Negative exposed anime=$negCount, Positive exposed anime=$posCount"),
                        implicatedFeatures = listOf(fid),
                        supportingSignals = supportKeys,
                    ),
                )
            }
        }

        // Bounded Conditional Feature Combinations (Section 19): pairs only, min 2 distinct anime, capped output
        val pairSupportPos = mutableMapOf<Pair<String, String>, MutableSet<String>>()
        for (animeKey in positiveAnime) {
            val topFeats = contentByAnime[animeKey]?.anime?.visibleFeatures(includeSpoilers).orEmpty()
                .filter { it.relevance >= 0.45f && it.confidence >= 0.55f }
                .sortedByDescending { feat ->
                    val spec = ContentTaxonomyRegistry.getById(feat.featureId)?.specificity ?: 0.5f
                    feat.relevance * spec
                }
                .take(5)
                .map { it.featureId }
                .distinct()
                .sorted()
            for (i in topFeats.indices) {
                for (j in i + 1 until topFeats.size) {
                    val f1 = topFeats[i]
                    val f2 = topFeats[j]
                    val dim1 = ContentTaxonomyRegistry.getById(f1)?.dimension
                    val dim2 = ContentTaxonomyRegistry.getById(f2)?.dimension
                    if (dim1 != null && dim1 != dim2) {
                        pairSupportPos.getOrPut(f1 to f2) { mutableSetOf() }.add(animeKey)
                    }
                }
            }
        }

        pairSupportPos.entries
            .filter { (_, animeSet) -> animeSet.size >= MIN_CONDITIONAL_SUPPORT_ANIME }
            .sortedByDescending { it.value.size }
            .take(MAX_CONDITIONAL_COMBINATIONS)
            .forEach { (pair, animeSet) ->
                val supportKeys = animeSet.toList().sorted()
                out.add(
                    buildEvidence(
                        dedupGroupId = "cond:${pair.first}+${pair.second}",
                        canonicalAnimeKey = supportKeys.first(),
                        contentFeatureId = pair.first,
                        secondaryFeatureIds = listOf(pair.second),
                        granularity = EvidenceGranularity.FEATURE_COMBINATION,
                        evidenceType = PreferenceEvidenceType.CONDITIONAL_FEATURE_COMBINATION,
                        direction = EvidenceDirection.POSITIVE,
                        magnitude = (0.45f + min(animeSet.size, 5) * 0.08f).coerceIn(0.45f, 0.85f),
                        confidence = (0.38f + min(animeSet.size, 5) * 0.07f).coerceIn(0.35f, 0.72f),
                        contentConfidence = 0.75f,
                        alignmentConfidence = 1.0f,
                        completeness = BehaviouralDataCompleteness.COMPLETE,
                        sourceObservationIds = supportKeys.map { "anime:$it" },
                        supportingCount = animeSet.size,
                        temporalPattern = TemporalPatternKind.LONG_TERM_RECURRING,
                        firstObservedUtcMs = nowUtcMs,
                        latestObservedUtcMs = nowUtcMs,
                        isExplicit = false,
                        summary =
                        "Conditional pattern: '${pair.first}' paired with '${pair.second}' across " +
                            "${animeSet.size} engaged anime.",
                        observedFacts = listOf("Co-occurred across ${animeSet.size} independently engaged anime"),
                        implicatedFeatures = listOf(pair.first, pair.second),
                        supportingSignals = supportKeys,
                        limitations =
                        listOf("Observational co-occurrence; causal taste link requires TasteFusion validation"),
                    ),
                )
            }

        return out
    }

    private fun applyCorrections(
        canonicalAnimeKey: String,
        evidences: List<PreferenceEvidence>,
        corrections: List<PreferenceCorrectionRecord>,
        completeness: BehaviouralDataCompleteness,
        nowUtcMs: Long,
    ): List<PreferenceEvidence> {
        if (corrections.isEmpty()) return evidences
        val mutable = evidences.toMutableList()
        for (corr in corrections.sortedBy { it.createdAtUtcMs }) {
            when (corr.kind) {
                PreferenceCorrectionKind.ENJOYED_ANIME -> {
                    for (idx in mutable.indices) {
                        val ev = mutable[idx]
                        if (ev.direction == EvidenceDirection.NEGATIVE && !ev.isExplicit) {
                            mutable[idx] = ev.copy(
                                lifecycleState = EvidenceLifecycleState.SUPERSEDED,
                                correctionStatus = CorrectionStatus.USER_REJECTED,
                            )
                        }
                    }
                    mutable.add(
                        buildEvidence(
                            dedupGroupId = "corr_enjoy:$canonicalAnimeKey:${corr.correctionId}",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.POSITIVE_EXPLICIT_FEEDBACK,
                            direction = EvidenceDirection.POSITIVE,
                            magnitude = 0.90f,
                            confidence = 0.96f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            sourceObservationIds = listOf(corr.correctionId),
                            temporalPattern = TemporalPatternKind.EXPLICIT_ENDURING,
                            firstObservedUtcMs = corr.createdAtUtcMs,
                            latestObservedUtcMs = corr.createdAtUtcMs,
                            correctionStatus = CorrectionStatus.USER_CORRECTED,
                            isExplicit = true,
                            summary = "User explicitly confirmed enjoying this anime.",
                            observedFacts = listOf("User correction: ${corr.kind.name}"),
                            supportingSignals = listOf("Voluntary explicit user correction"),
                        ),
                    )
                }

                PreferenceCorrectionKind.DISLIKED_ANIME -> {
                    for (idx in mutable.indices) {
                        val ev = mutable[idx]
                        if (ev.direction == EvidenceDirection.POSITIVE && !ev.isExplicit) {
                            mutable[idx] = ev.copy(
                                lifecycleState = EvidenceLifecycleState.SUPERSEDED,
                                correctionStatus = CorrectionStatus.USER_REJECTED,
                            )
                        }
                    }
                    mutable.add(
                        buildEvidence(
                            dedupGroupId = "corr_dislike:$canonicalAnimeKey:${corr.correctionId}",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = PreferenceEvidenceType.NEGATIVE_EXPLICIT_FEEDBACK,
                            direction = EvidenceDirection.NEGATIVE,
                            magnitude = 0.90f,
                            confidence = 0.96f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            sourceObservationIds = listOf(corr.correctionId),
                            temporalPattern = TemporalPatternKind.EXPLICIT_ENDURING,
                            firstObservedUtcMs = corr.createdAtUtcMs,
                            latestObservedUtcMs = corr.createdAtUtcMs,
                            correctionStatus = CorrectionStatus.USER_CORRECTED,
                            isExplicit = true,
                            summary = "User explicitly confirmed disliking this anime.",
                            observedFacts = listOf("User correction: ${corr.kind.name}"),
                            supportingSignals = listOf("Voluntary explicit user correction"),
                        ),
                    )
                }

                PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT,
                PreferenceCorrectionKind.REPLAYED_FOR_DIFFERENT_REASON,
                -> {
                    for (idx in mutable.indices) {
                        val ev = mutable[idx]
                        val matchesTarget = (corr.targetEvidenceId != null && ev.evidenceId == corr.targetEvidenceId) ||
                            (corr.contentFeatureId != null && ev.contentFeatureId == corr.contentFeatureId) ||
                            (corr.targetEvidenceId == null && corr.contentFeatureId == null && !ev.isExplicit)
                        if (matchesTarget) {
                            mutable[idx] = ev.copy(
                                lifecycleState = EvidenceLifecycleState.CORRECTED_BY_USER,
                                correctionStatus = CorrectionStatus.USER_REJECTED,
                            )
                        }
                    }
                }

                PreferenceCorrectionKind.LIKED_FEATURE_OR_CHARACTER,
                PreferenceCorrectionKind.DISLIKED_FEATURE_OR_CHARACTER,
                -> {
                    val isPos = corr.kind == PreferenceCorrectionKind.LIKED_FEATURE_OR_CHARACTER
                    val gran =
                        if (corr.characterId != null) {
                            EvidenceGranularity.CHARACTER
                        } else {
                            EvidenceGranularity
                                .CONTENT_FEATURE
                        }
                    mutable.add(
                        buildEvidence(
                            dedupGroupId = "corr_feat:${corr.correctionId}",
                            canonicalAnimeKey = canonicalAnimeKey,
                            characterId = corr.characterId,
                            contentFeatureId = corr.contentFeatureId,
                            granularity = gran,
                            evidenceType = if (isPos) {
                                PreferenceEvidenceType.POSITIVE_EXPLICIT_FEEDBACK
                            } else {
                                PreferenceEvidenceType.NEGATIVE_EXPLICIT_FEEDBACK
                            },
                            direction = if (isPos) EvidenceDirection.POSITIVE else EvidenceDirection.NEGATIVE,
                            magnitude = 0.88f,
                            confidence = 0.95f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            sourceObservationIds = listOf(corr.correctionId),
                            temporalPattern = TemporalPatternKind.EXPLICIT_ENDURING,
                            firstObservedUtcMs = corr.createdAtUtcMs,
                            latestObservedUtcMs = corr.createdAtUtcMs,
                            correctionStatus = CorrectionStatus.USER_CORRECTED,
                            isExplicit = true,
                            summary =
                            "Explicit user feedback on " +
                                "${corr.contentFeatureId ?: corr.characterId ?: "characteristic"}.",
                            observedFacts = listOf("User correction: ${corr.kind.name}"),
                            implicatedFeatures = listOfNotNull(corr.contentFeatureId),
                            supportingSignals = listOf("Voluntary explicit user correction"),
                        ),
                    )
                }

                PreferenceCorrectionKind.RECOMMENDATION_RELEVANT,
                PreferenceCorrectionKind.RECOMMENDATION_IRRELEVANT,
                -> {
                    val isPos = corr.kind == PreferenceCorrectionKind.RECOMMENDATION_RELEVANT
                    mutable.add(
                        buildEvidence(
                            dedupGroupId = "corr_rec:$canonicalAnimeKey:${corr.correctionId}",
                            canonicalAnimeKey = canonicalAnimeKey,
                            granularity = EvidenceGranularity.ANIME,
                            evidenceType = if (isPos) {
                                PreferenceEvidenceType.POSITIVE_EXPLICIT_FEEDBACK
                            } else {
                                PreferenceEvidenceType.NEGATIVE_EXPLICIT_FEEDBACK
                            },
                            direction = if (isPos) EvidenceDirection.POSITIVE else EvidenceDirection.NEGATIVE,
                            magnitude = 0.70f,
                            confidence = 0.90f,
                            contentConfidence = 1.0f,
                            alignmentConfidence = 1.0f,
                            completeness = completeness,
                            sourceObservationIds = listOf(corr.correctionId),
                            temporalPattern = TemporalPatternKind.RECENT_INTEREST,
                            firstObservedUtcMs = corr.createdAtUtcMs,
                            latestObservedUtcMs = corr.createdAtUtcMs,
                            correctionStatus = CorrectionStatus.USER_CORRECTED,
                            isExplicit = true,
                            summary =
                            if (isPos) {
                                "User marked recommendation " +
                                    "relevant."
                            } else {
                                "User marked recommendation irrelevant."
                            },
                            observedFacts = listOf("Recommendation feedback: ${corr.kind.name}"),
                            supportingSignals = listOf("Voluntary recommendation correction"),
                        ),
                    )
                }
            }
        }
        return mutable
    }

    private fun deriveCompleteness(
        animeFeatures: AnimeBehaviouralFeatures?,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
        confounderReport: TechnicalConfounderReport,
    ): BehaviouralDataCompleteness {
        if (ConfoundingFactor.DROPPED_EVENTS_DETECTED in confounderReport.confounders) {
            return BehaviouralDataCompleteness.LOST_OR_UNCERTAIN
        }
        if (sessions.any { it.isIncomplete } ||
            timelines.any { it.isIncomplete } ||
            (animeFeatures?.incompleteTimelineCount ?: 0) > 0
        ) {
            return BehaviouralDataCompleteness.INCOMPLETE_PROCESS_DEATH
        }
        if (animeFeatures?.evidenceQuality == EvidenceQuality.LEGACY_IMPORTED ||
            (sessions.isNotEmpty() && sessions.all { it.isImported })
        ) {
            return BehaviouralDataCompleteness.LEGACY_ONLY
        }
        if (animeFeatures?.evidenceQuality == EvidenceQuality.PARTIAL_RECORDED ||
            animeFeatures?.evidenceQuality == EvidenceQuality.CONFOUNDED_TECHNICAL
        ) {
            return BehaviouralDataCompleteness.PARTIAL
        }
        return BehaviouralDataCompleteness.COMPLETE
    }

    private fun buildEvidence(
        dedupGroupId: String,
        canonicalAnimeKey: String,
        episodeKey: String? = null,
        characterId: String? = null,
        storyArcId: String? = null,
        sceneId: String? = null,
        contentFeatureId: String? = null,
        secondaryFeatureIds: List<String> = emptyList(),
        granularity: EvidenceGranularity,
        evidenceType: PreferenceEvidenceType,
        direction: EvidenceDirection,
        magnitude: Float,
        confidence: Float,
        contentConfidence: Float,
        alignmentConfidence: Float,
        completeness: BehaviouralDataCompleteness,
        confounders: List<ConfoundingFactor> = emptyList(),
        sourceObservationIds: List<String> = emptyList(),
        supportingCount: Int = 1,
        contradictoryCount: Int = 0,
        supportingSignals: List<String> = emptyList(),
        contradictoryObs: List<String> = emptyList(),
        temporalPattern: TemporalPatternKind,
        firstObservedUtcMs: Long,
        latestObservedUtcMs: Long,
        correctionStatus: CorrectionStatus = CorrectionStatus.NONE,
        isExplicit: Boolean,
        isSpoilerSensitive: Boolean = false,
        needsContentBackfill: Boolean = false,
        summary: String,
        observedFacts: List<String> = emptyList(),
        implicatedFeatures: List<String> = emptyList(),
        limitations: List<String> = emptyList(),
    ): PreferenceEvidence {
        val rawId = "$canonicalAnimeKey|${episodeKey.orEmpty()}|${sceneId.orEmpty()}|${characterId.orEmpty()}|" +
            "${contentFeatureId.orEmpty()}|${secondaryFeatureIds.joinToString(",")}|${granularity.name}|" +
            "${evidenceType.name}|${direction.name}|$dedupGroupId"
        val id = "ev:${YtieContentRef.sha256(rawId).take(24)}"
        val confLabel = when {
            isExplicit -> "explicit"
            confidence >= 0.75f -> "high"
            confidence >= 0.45f -> "moderate"
            else -> "low"
        }
        return PreferenceEvidence(
            evidenceId = id,
            schemaVersion = BehaviourSenseSchema.CURRENT_VERSION,
            sourceObservationIds = sourceObservationIds,
            dedupGroupId = dedupGroupId,
            canonicalAnimeKey = canonicalAnimeKey,
            episodeKey = episodeKey,
            characterId = characterId,
            storyArcId = storyArcId,
            sceneId = sceneId,
            contentFeatureId = contentFeatureId,
            secondaryFeatureIds = secondaryFeatureIds,
            granularity = granularity,
            evidenceType = evidenceType,
            direction = direction,
            magnitude = magnitude.coerceIn(0f, 1f),
            confidence = confidence.coerceIn(0f, 1f),
            contentAnnotationConfidence = contentConfidence.coerceIn(0f, 1f),
            timelineAlignmentConfidence = alignmentConfidence.coerceIn(0f, 1f),
            behaviouralDataCompleteness = completeness,
            confoundingFactors = confounders.distinct(),
            supportingObservationCount = supportingCount,
            contradictoryObservationCount = contradictoryCount,
            supportingObservations = supportingSignals,
            contradictoryObservations = contradictoryObs,
            temporalPattern = temporalPattern,
            inferenceMethod = BehaviourSenseSchema.INFERENCE_METHOD_VERSION,
            inferenceVersion = BehaviourSenseSchema.CURRENT_VERSION,
            firstObservedUtcMs = firstObservedUtcMs,
            latestObservedUtcMs = maxOf(firstObservedUtcMs, latestObservedUtcMs),
            correctionStatus = correctionStatus,
            lifecycleState = EvidenceLifecycleState.ACTIVE,
            isExplicit = isExplicit,
            isSpoilerSensitive = isSpoilerSensitive,
            needsContentBackfill = needsContentBackfill,
            explanation = EvidenceExplanation(
                summary = summary,
                observedFacts = observedFacts,
                implicatedFeatureIds = implicatedFeatures,
                supportingSignals = supportingSignals,
                limitationsAndConflicts = limitations + contradictoryObs,
                confidenceLabel = confLabel,
                isExplicit = isExplicit,
                containsSpoilers = isSpoilerSensitive,
            ),
        )
    }

    companion object {
        const val MAX_FEATURES_PROJECTED_PER_ANIME = 10
        const val MIN_CONDITIONAL_SUPPORT_ANIME = 2
        const val MAX_CONDITIONAL_COMBINATIONS = 24
    }
}
