package tachiyomi.data.behavioursense

import dataanime.Bs_preference_evidence
import dataanime.Bs_processing_state
import dataanime.Bs_unresolved_observations
import dataanime.Bs_user_corrections
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.behavioursense.model.BehaviourSenseProcessingState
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
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReconstructedBehaviouralSequence
import tachiyomi.domain.behavioursense.model.TechnicalConfounderReport
import tachiyomi.domain.behavioursense.model.TemporalPatternKind
import tachiyomi.domain.behavioursense.model.UnresolvedContentObservation
import tachiyomi.domain.behavioursense.model.ViewingContinuityAnalysis
import tachiyomi.domain.behavioursense.repository.BehaviourSenseRepository
import tachiyomi.domain.behavioursense.service.AnimeBehaviourSenseOutput
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.PersonalBaselineEstimator

class BehaviourSenseRepositoryImpl(
    private val handler: AnimeDatabaseHandler,
    private val engine: BehaviourSenseEngine = BehaviourSenseEngine(),
    private val baselineEstimator: PersonalBaselineEstimator = PersonalBaselineEstimator(),
) : BehaviourSenseRepository {

    private val generation by lazy {
        val counter = java.util.concurrent.atomic.AtomicLong()
        handler.observeTables(
            "anime_sync", "ytie_events", "ytie_anime_aggregates", "ytie_episode_timelines", "ytie_playback_sessions",
            "bs_user_corrections", "bs_processing_state", "bs_preference_evidence", "bs_unresolved_observations",
            "cs_anime_profiles", "cs_content_features", "cs_anime_identities", "cs_characters",
            "cs_story_arcs", "cs_episodes", "cs_scenes", "cs_timeline_alignments", "animes", "episodes",
        ) { counter.incrementAndGet() }
        counter
    }

    override val inputGeneration: Long get() = generation.get()

    override suspend fun commitAnalysis(block: suspend () -> Unit) {
        handler.await(inTransaction = true) { block() }
    }

    override suspend fun activeEvidenceCount() = handler.awaitOne { ytie_behavioursenseQueries.countActiveEvidences() }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun saveAnimeAnalysis(output: AnimeBehaviourSenseOutput) {
        saveAnimeAnalyses(listOf(output))
    }

    override suspend fun saveAnimeAnalyses(outputs: List<AnimeBehaviourSenseOutput>) {
        if (outputs.isEmpty()) return
        handler.await(inTransaction = true) {
            val q = ytie_behavioursenseQueries
            val hasAnyUnresolved = outputs.any { it.unresolvedObservations.isNotEmpty() }
            val existingByObsId = if (hasAnyUnresolved) {
                q.getAllUnresolved().executeAsList().associateBy { it.observation_id }
            } else {
                emptyMap()
            }

            for (output in outputs) {
                val animeKey = output.canonicalAnimeKey

                q.deleteAnimeEvidence(animeKey)
                for (ev in output.evidences) {
                    upsertEvidenceInternal(q, ev, isCrossAnime = false)
                }

                q.upsertInterpretation(
                    canonicalAnimeKey = animeKey,
                    sequencesJson = json.encodeToString(output.sequences),
                    intentJson = json.encodeToString(output.intent),
                    continuityJson = json.encodeToString(output.continuity),
                    recurringJson = json.encodeToString(output.recurringInterest),
                    confounderJson = json.encodeToString(output.confounderReport),
                    updatedAtUtc = output.processingState.lastProcessedEventUtcMs.coerceAtLeast(
                        output.processingState.lastProcessedTimelineUtcMs,
                    ),
                )

                for (obs in output.unresolvedObservations) {
                    val prev = existingByObsId[obs.observationId]
                    if (prev == null) {
                        q.upsertUnresolvedObservation(
                            observationId = obs.observationId,
                            canonicalAnimeKey = obs.canonicalAnimeKey,
                            episodeKey = obs.episodeKey,
                            editionKey = obs.editionKey,
                            observedInteraction = obs.observedInteraction,
                            intervalStartMs = obs.intervalStartMs,
                            intervalEndMs = obs.intervalEndMs,
                            positionMs = obs.positionMs,
                            repeatCount = obs.repeatCount.toLong(),
                            behaviouralConfidence = obs.behaviouralConfidence.toDouble(),
                            reason = obs.reason,
                            occurredAtUtc = obs.occurredAtUtcMs,
                            backfilled = if (obs.backfilled) 1L else 0L,
                            backfilledAtUtc = obs.backfilledAtUtcMs,
                        )
                    }
                }

                val st = output.processingState
                q.upsertProcessingState(
                    canonicalAnimeKey = st.canonicalAnimeKey,
                    lastProcessedEventUtc = st.lastProcessedEventUtcMs,
                    lastProcessedTimelineUtc = st.lastProcessedTimelineUtcMs,
                    lastContentRefreshUtc = st.lastContentRefreshUtcMs,
                    lastCorrectionUtc = st.lastCorrectionUtcMs,
                    inferenceVersion = st.inferenceVersion.toLong(),
                    evidenceHash = st.evidenceHash,
                )
            }
        }
    }

    override suspend fun saveCrossAnimeEvidence(evidences: List<PreferenceEvidence>) {
        handler.await(inTransaction = true) {
            val q = ytie_behavioursenseQueries
            q.deleteCrossAnimeEvidence()
            for (ev in evidences) {
                upsertEvidenceInternal(q, ev, isCrossAnime = true)
            }
        }
    }

    override suspend fun savePersonalBaseline(baseline: PersonalBehaviouralBaseline) {
        handler.await {
            ytie_behavioursenseQueries.upsertPersonalBaseline(
                baselineId = DEFAULT_BASELINE_ID,
                version = baseline.version.toLong(),
                updatedAtUtc = baseline.updatedAtUtcMs,
                baselineJson = json.encodeToString(baseline),
            )
        }
    }

    override suspend fun getPersonalBaseline(): PersonalBehaviouralBaseline? {
        val row = handler.awaitOneOrNull {
            ytie_behavioursenseQueries.getPersonalBaseline(DEFAULT_BASELINE_ID)
        } ?: return null
        return runCatching { json.decodeFromString<PersonalBehaviouralBaseline>(row.baseline_json) }.getOrNull()
    }

    override suspend fun getEvidencesForAnime(canonicalAnimeKey: String): List<PreferenceEvidence> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getEvidencesForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getAllActiveEvidences(): List<PreferenceEvidence> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getAllActiveEvidences()
        }.map { it.toDomain() }
    }

    override suspend fun getEvidencesForFeature(featureId: String): List<PreferenceEvidence> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getEvidencesForFeature(featureId)
        }.map { it.toDomain() }
    }

    override suspend fun getSequencesForAnime(canonicalAnimeKey: String): List<ReconstructedBehaviouralSequence> {
        val row = handler.awaitOneOrNull {
            ytie_behavioursenseQueries.getInterpretationForAnime(canonicalAnimeKey)
        } ?: return emptyList()
        return decodeOr(row.sequences_json, emptyList())
    }

    override suspend fun getIntentForAnime(canonicalAnimeKey: String): InteractionIntentInterpretation? {
        val row = handler.awaitOneOrNull {
            ytie_behavioursenseQueries.getInterpretationForAnime(canonicalAnimeKey)
        } ?: return null
        return runCatching { json.decodeFromString<InteractionIntentInterpretation>(row.intent_json) }.getOrNull()
    }

    override suspend fun getContinuityForAnime(canonicalAnimeKey: String): ViewingContinuityAnalysis? {
        val row = handler.awaitOneOrNull {
            ytie_behavioursenseQueries.getInterpretationForAnime(canonicalAnimeKey)
        } ?: return null
        return runCatching { json.decodeFromString<ViewingContinuityAnalysis>(row.continuity_json) }.getOrNull()
    }

    override suspend fun getConfounderReportForAnime(canonicalAnimeKey: String): TechnicalConfounderReport? {
        val row = handler.awaitOneOrNull {
            ytie_behavioursenseQueries.getInterpretationForAnime(canonicalAnimeKey)
        } ?: return null
        return runCatching { json.decodeFromString<TechnicalConfounderReport>(row.confounder_json) }.getOrNull()
    }

    override suspend fun getUnresolvedObservationsForEpisode(episodeKey: String): List<UnresolvedContentObservation> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getUnresolvedForEpisode(episodeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getPendingUnresolvedObservations(): List<UnresolvedContentObservation> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getPendingUnresolved()
        }.map { it.toDomain() }
    }

    override suspend fun markObservationsBackfilled(observationIds: List<String>, backfilledAtUtcMs: Long) {
        if (observationIds.isEmpty()) return
        handler.await(inTransaction = true) {
            observationIds.distinct().chunked(200).forEach { chunk ->
                ytie_behavioursenseQueries.markObservationsBackfilled(backfilledAtUtcMs, chunk)
            }
        }
    }

    override suspend fun getProcessingState(canonicalAnimeKey: String): BehaviourSenseProcessingState? {
        return handler.awaitOneOrNull {
            ytie_behavioursenseQueries.getProcessingState(canonicalAnimeKey)
        }?.toDomain()
    }

    override suspend fun getAllProcessingStates(): Map<String, BehaviourSenseProcessingState> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getAllProcessingStates()
        }.associate { it.canonical_anime_key to it.toDomain() }
    }

    override suspend fun saveCorrection(correction: PreferenceCorrectionRecord) {
        handler.await {
            ytie_behavioursenseQueries.upsertCorrection(
                correctionId = correction.correctionId,
                kind = correction.kind.name,
                canonicalAnimeKey = correction.canonicalAnimeKey,
                episodeKey = correction.episodeKey,
                targetEvidenceId = correction.targetEvidenceId,
                contentFeatureId = correction.contentFeatureId,
                characterId = correction.characterId,
                noteCode = correction.noteCode,
                createdAtUtc = correction.createdAtUtcMs,
                isActive = if (correction.isActive) 1L else 0L,
            )
        }
    }

    override suspend fun getCorrectionsForAnime(canonicalAnimeKey: String): List<PreferenceCorrectionRecord> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getCorrectionsForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getAllActiveCorrections(): List<PreferenceCorrectionRecord> {
        return handler.awaitList {
            ytie_behavioursenseQueries.getAllActiveCorrections()
        }.map { it.toDomain() }
    }

    override suspend fun deactivateCorrection(correctionId: String) {
        handler.await {
            ytie_behavioursenseQueries.deactivateCorrection(correctionId)
        }
    }

    override suspend fun deleteBehaviourSenseForAnime(canonicalAnimeKey: String) {
        handler.await(inTransaction = true) {
            val q = ytie_behavioursenseQueries
            q.deleteAllEvidenceForAnime(canonicalAnimeKey)
            q.deleteInterpretationForAnime(canonicalAnimeKey)
            q.deleteUnresolvedForAnime(canonicalAnimeKey)
            q.deleteProcessingStateForAnime(canonicalAnimeKey)
            q.deleteCorrectionsForAnime(canonicalAnimeKey)
        }
    }

    override suspend fun clearAllBehaviourSense() {
        handler.await(inTransaction = true) {
            val q = ytie_behavioursenseQueries
            q.clearAllEvidence()
            q.clearPersonalBaselines()
            q.clearAllInterpretations()
            q.clearAllUnresolved()
            q.clearAllProcessingStates()
            q.clearAllCorrections()
        }
    }

    override fun subscribeActiveEvidenceCount(): Flow<Long> {
        return handler.subscribeToOne { ytie_behavioursenseQueries.countActiveEvidences() }
    }

    override suspend fun getEvidenceLedgerSnapshot(nowUtcMs: Long): PreferenceEvidenceLedger {
        val evidences = getAllActiveEvidences()
        val unresolved = handler.awaitList { ytie_behavioursenseQueries.getAllUnresolved() }.map { it.toDomain() }
        val baseline = getPersonalBaseline() ?: baselineEstimator.estimateBaseline(
            animeFeatures = emptyList(),
            allEvents = emptyList(),
            allSessions = emptyList(),
            allTimelines = emptyList(),
            updatedAtUtcMs = nowUtcMs,
        )
        return engine.assembleLedger(
            evidences = evidences,
            unresolved = unresolved,
            baseline = baseline,
            nowUtc = nowUtcMs,
        )
    }

    private fun upsertEvidenceInternal(
        q: dataanime.Ytie_behavioursenseQueries,
        ev: PreferenceEvidence,
        isCrossAnime: Boolean,
    ) {
        q.upsertPreferenceEvidence(
            evidenceId = ev.evidenceId,
            schemaVersion = ev.schemaVersion.toLong(),
            dedupGroupId = ev.dedupGroupId,
            canonicalAnimeKey = ev.canonicalAnimeKey,
            episodeKey = ev.episodeKey,
            characterId = ev.characterId,
            storyArcId = ev.storyArcId,
            sceneId = ev.sceneId,
            contentFeatureId = ev.contentFeatureId,
            secondaryFeatureIdsJson = json.encodeToString(ev.secondaryFeatureIds),
            granularity = ev.granularity.name,
            evidenceType = ev.evidenceType.name,
            direction = ev.direction.name,
            magnitude = ev.magnitude.toDouble(),
            confidence = ev.confidence.toDouble(),
            contentConfidence = ev.contentAnnotationConfidence.toDouble(),
            alignmentConfidence = ev.timelineAlignmentConfidence.toDouble(),
            completeness = ev.behaviouralDataCompleteness.name,
            confoundersJson = json.encodeToString(ev.confoundingFactors),
            sourceObservationIdsJson = json.encodeToString(ev.sourceObservationIds),
            supportingCount = ev.supportingObservationCount.toLong(),
            contradictoryCount = ev.contradictoryObservationCount.toLong(),
            supportingObsJson = json.encodeToString(ev.supportingObservations),
            contradictoryObsJson = json.encodeToString(ev.contradictoryObservations),
            temporalPattern = ev.temporalPattern.name,
            inferenceMethod = ev.inferenceMethod,
            inferenceVersion = ev.inferenceVersion.toLong(),
            firstObservedUtc = ev.firstObservedUtcMs,
            latestObservedUtc = ev.latestObservedUtcMs,
            correctionStatus = ev.correctionStatus.name,
            lifecycleState = ev.lifecycleState.name,
            isExplicit = if (ev.isExplicit) 1L else 0L,
            isSpoilerSensitive = if (ev.isSpoilerSensitive) 1L else 0L,
            needsContentBackfill = if (ev.needsContentBackfill) 1L else 0L,
            explanationJson = json.encodeToString(ev.explanation),
            isCrossAnime = if (isCrossAnime) 1L else 0L,
        )
    }

    private fun Bs_preference_evidence.toDomain() = PreferenceEvidence(
        evidenceId = evidence_id,
        schemaVersion = schema_version.toInt(),
        sourceObservationIds = decodeOr(source_observation_ids_json, emptyList()),
        dedupGroupId = dedup_group_id,
        canonicalAnimeKey = canonical_anime_key,
        episodeKey = episode_key,
        characterId = character_id,
        storyArcId = story_arc_id,
        sceneId = scene_id,
        contentFeatureId = content_feature_id,
        secondaryFeatureIds = decodeOr(secondary_feature_ids_json, emptyList()),
        granularity = runCatching { EvidenceGranularity.valueOf(granularity) }.getOrDefault(EvidenceGranularity.ANIME),
        evidenceType = runCatching {
            PreferenceEvidenceType.valueOf(evidence_type)
        }.getOrDefault(PreferenceEvidenceType.AMBIGUOUS_SIGNAL),
        direction = runCatching { EvidenceDirection.valueOf(direction) }.getOrDefault(EvidenceDirection.AMBIGUOUS),
        magnitude = magnitude.toFloat().coerceIn(0f, 1f),
        confidence = confidence.toFloat().coerceIn(0f, 1f),
        contentAnnotationConfidence = content_confidence.toFloat().coerceIn(0f, 1f),
        timelineAlignmentConfidence = alignment_confidence.toFloat().coerceIn(0f, 1f),
        behaviouralDataCompleteness = runCatching {
            BehaviouralDataCompleteness.valueOf(completeness)
        }.getOrDefault(BehaviouralDataCompleteness.PARTIAL),
        confoundingFactors = decodeOr<List<ConfoundingFactor>>(confounders_json, emptyList()),
        supportingObservationCount = supporting_count.toInt(),
        contradictoryObservationCount = contradictory_count.toInt(),
        supportingObservations = decodeOr(supporting_obs_json, emptyList()),
        contradictoryObservations = decodeOr(contradictory_obs_json, emptyList()),
        temporalPattern = runCatching {
            TemporalPatternKind.valueOf(temporal_pattern)
        }.getOrDefault(TemporalPatternKind.RECENT_INTEREST),
        inferenceMethod = inference_method,
        inferenceVersion = inference_version.toInt(),
        firstObservedUtcMs = first_observed_utc,
        latestObservedUtcMs = latest_observed_utc,
        correctionStatus = runCatching {
            CorrectionStatus.valueOf(correction_status)
        }.getOrDefault(CorrectionStatus.NONE),
        lifecycleState = runCatching {
            EvidenceLifecycleState.valueOf(lifecycle_state)
        }.getOrDefault(EvidenceLifecycleState.ACTIVE),
        isExplicit = is_explicit != 0L,
        isSpoilerSensitive = is_spoiler_sensitive != 0L,
        needsContentBackfill = needs_content_backfill != 0L,
        explanation = decodeOr(
            explanation_json,
            EvidenceExplanation(
                summary = "",
                confidenceLabel = "low",
                isExplicit = is_explicit != 0L,
            ),
        ),
    )

    private fun Bs_unresolved_observations.toDomain() = UnresolvedContentObservation(
        observationId = observation_id,
        canonicalAnimeKey = canonical_anime_key,
        episodeKey = episode_key,
        editionKey = edition_key,
        observedInteraction = observed_interaction,
        intervalStartMs = interval_start_ms,
        intervalEndMs = interval_end_ms,
        positionMs = position_ms,
        repeatCount = repeat_count.toInt(),
        behaviouralConfidence = behavioural_confidence.toFloat().coerceIn(0f, 1f),
        reason = reason,
        occurredAtUtcMs = occurred_at_utc,
        backfilled = backfilled != 0L,
        backfilledAtUtcMs = backfilled_at_utc,
    )

    private fun Bs_processing_state.toDomain() = BehaviourSenseProcessingState(
        canonicalAnimeKey = canonical_anime_key,
        lastProcessedEventUtcMs = last_processed_event_utc,
        lastProcessedTimelineUtcMs = last_processed_timeline_utc,
        lastContentRefreshUtcMs = last_content_refresh_utc,
        lastCorrectionUtcMs = last_correction_utc,
        inferenceVersion = inference_version.toInt(),
        evidenceHash = evidence_hash,
    )

    private fun Bs_user_corrections.toDomain() = PreferenceCorrectionRecord(
        correctionId = correction_id,
        kind = runCatching {
            PreferenceCorrectionKind.valueOf(kind)
        }.getOrDefault(PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT),
        canonicalAnimeKey = canonical_anime_key,
        episodeKey = episode_key,
        targetEvidenceId = target_evidence_id,
        contentFeatureId = content_feature_id,
        characterId = character_id,
        noteCode = note_code,
        createdAtUtcMs = created_at_utc,
        isActive = is_active != 0L,
    )

    private inline fun <reified T> decodeOr(raw: String, fallback: T): T {
        return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(fallback)
    }

    companion object {
        const val DEFAULT_BASELINE_ID = "default"
    }
}
