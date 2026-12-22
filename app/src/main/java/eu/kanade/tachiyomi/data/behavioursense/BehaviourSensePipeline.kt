package eu.kanade.tachiyomi.data.behavioursense

import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.Reaction
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.repository.BehaviourSenseRepository
import tachiyomi.domain.behavioursense.service.AnimeBehaviourSenseInput
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.EvidenceScoringAndDeduplicationEngine
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.TimelineAlignmentEngine
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.ytie.repository.YtieEventRepository
import java.util.UUID
import kotlin.system.measureNanoTime

data class BehaviourSenseUpdateReport(
    val evaluatedAnimeCount: Int,
    val updatedAnimeCount: Int,
    val skippedUnchangedCount: Int,
    val backfilledObservationCount: Int,
    val activeEvidenceCount: Int,
    val elapsedMs: Long,
)

/**
 * Incremental processing & backfill coordinator for BehaviourSense (Phase 1C).
 *
 * Guarantees:
 * - Local-first only: never uploads private behavioural interpretations externally.
 * - Respects YTIE recording preferences and defers during active video playback.
 * - Reprocesses only affected anime when events, timelines, metadata, alignments,
 *   or explicit user corrections change; supports full deterministic rebuild.
 */
class BehaviourSensePipeline(
    private val ytieRepository: YtieEventRepository,
    private val contentSenseRepository: ContentSenseRepository,
    private val behaviourSenseRepository: BehaviourSenseRepository,
    private val animeRepository: AnimeRepository,
    private val episodeRepository: EpisodeRepository,
    private val ytiePreferences: YtiePreferences,
    private val ytieEngine: YtieBehaviouralEngine? = null,
    private val feedbackRepository: FeedbackRepository? = null,
    private val engine: BehaviourSenseEngine = BehaviourSenseEngine(),
    private val scoringEngine: EvidenceScoringAndDeduplicationEngine = EvidenceScoringAndDeduplicationEngine(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
) {
    private val runMutex = Mutex()

    suspend fun runIncrementalUpdate(
        forceRebuild: Boolean = false,
        includeSpoilers: Boolean = false,
    ): BehaviourSenseUpdateReport = withContext(ioDispatcher) {
        if (!ytiePreferences.enabled().get() || ytieEngine?.isRecordingActive() == false) {
            return@withContext BehaviourSenseUpdateReport(0, 0, 0, 0, 0, 0L)
        }
        runMutex.withLock {
            val context = currentCoroutineContext()
            val generation = behaviourSenseRepository.inputGeneration
            val recordingGeneration = ytieEngine?.recordingGeneration
            val feedback = feedbackRepository?.state?.value
            fun verifyInputs() {
                context.ensureActive()
                check(
                    ytiePreferences.enabled().get() &&
                        ytieEngine?.isRecordingActive() != false &&
                        recordingGeneration == ytieEngine?.recordingGeneration &&
                        feedback == feedbackRepository?.state?.value &&
                        generation == behaviourSenseRepository.inputGeneration,
                ) { "BehaviourSense inputs changed during processing" }
            }
            val now = nowUtcMs()
            var evaluated = 0
            var updated = 0
            var skipped = 0
            var backfilledCount = 0

            val elapsedNs = measureNanoTime {
                val aggregates = ytieRepository.getAllAnimeAggregates()
                val activeCorrections = behaviourSenseRepository.getAllActiveCorrections()
                val correctionsByAnime = activeCorrections.groupBy { it.canonicalAnimeKey }

                val animeKeys = (aggregates.map { it.canonicalAnimeKey } + correctionsByAnime.keys).distinct()
                evaluated = animeKeys.size
                if (animeKeys.isEmpty()) {
                    if (forceRebuild) {
                        behaviourSenseRepository.commitAnalysis {
                            verifyInputs()
                            behaviourSenseRepository.clearAllBehaviourSense()
                            verifyInputs()
                        }
                    }
                    return@measureNanoTime
                }

                // Check pending unresolved observations that may now have scene annotations & alignment
                val pendingUnresolved = behaviourSenseRepository.getPendingUnresolvedObservations()
                val backfillCandidateAnime = mutableSetOf<String>()
                val newlyBackfilledObsIds = mutableListOf<String>()
                if (pendingUnresolved.isNotEmpty()) {
                    for ((epKey, obsList) in pendingUnresolved.groupBy { it.episodeKey }) {
                        val scenes = contentSenseRepository.getScenesForEpisode(epKey)
                        if (scenes.isEmpty()) continue
                        for (obs in obsList) {
                            val canAlign = scenes.any { scene ->
                                val refEd = scene.referenceEditionKey ?: return@any false
                                val alignment = contentSenseRepository.getTimelineAlignment(
                                    epKey,
                                    obs.editionKey,
                                    refEd,
                                )
                                val aligned = TimelineAlignmentEngine.alignInterval(
                                    observedStartMs = obs.intervalStartMs,
                                    observedEndMs = obs.intervalEndMs,
                                    observedEditionKey = obs.editionKey,
                                    referenceEditionKey = refEd,
                                    alignment = alignment,
                                )
                                aligned.canAttachToScene &&
                                    aligned.referenceStartMs != null &&
                                    aligned.referenceEndMs != null &&
                                    scene.overlaps(aligned.referenceStartMs!!, aligned.referenceEndMs!!)
                            }
                            if (canAlign) {
                                newlyBackfilledObsIds.add(obs.observationId)
                                backfillCandidateAnime.add(obs.canonicalAnimeKey)
                            }
                        }
                    }
                }

                // Determine which anime require incremental processing using bulk metadata lookups
                val aggByKey = aggregates.associateBy { it.canonicalAnimeKey }
                val existingStates = if (forceRebuild) emptyMap() else behaviourSenseRepository.getAllProcessingStates()
                val eventCountsByKey = ytieRepository.getEventCountsByAnime()
                val timelineStatsByKey = ytieRepository.getTimelineStatsByAnime()
                val contentRefreshByKey = contentSenseRepository.getContentRefreshTimestamps()
                val fbClock = feedbackRepository?.state?.value?.document?.clock ?: 0L

                val sigByKey = mutableMapOf<String, String>()
                val dirtyKeys = mutableListOf<String>()

                for (animeKey in animeKeys) {
                    val agg = aggByKey[animeKey]
                    val tlStats = timelineStatsByKey[animeKey]
                    val tlCount = tlStats?.first ?: 0
                    val latestTimelineTs = tlStats?.second ?: 0L
                    val eventCount = eventCountsByKey[animeKey] ?: 0L
                    val state = existingStates[animeKey]
                    val inputSig =
                        "$eventCount:${agg?.playbackSessionCount ?: 0}:$tlCount:" +
                            "${correctionsByAnime[animeKey]?.size ?: 0}:$fbClock"
                    sigByKey[animeKey] = inputSig

                    val latestEventTs = agg?.lastUpdatedUtcMs ?: 0L
                    val latestContentTs = contentRefreshByKey[animeKey] ?: 0L
                    val latestCorrTs = correctionsByAnime[animeKey]?.maxOfOrNull { it.createdAtUtcMs } ?: 0L
                    val prevSig = state?.evidenceHash?.substringBefore("|")

                    val needsRun = forceRebuild ||
                        animeKey in backfillCandidateAnime ||
                        prevSig != inputSig ||
                        engine.needsReprocessing(
                            state = state,
                            latestEventUtcMs = latestEventTs,
                            latestTimelineUtcMs = latestTimelineTs,
                            latestContentRefreshUtcMs = latestContentTs,
                            latestCorrectionUtcMs = latestCorrTs,
                        )

                    if (needsRun) {
                        dirtyKeys.add(animeKey)
                    } else {
                        skipped++
                    }
                }

                if (dirtyKeys.isEmpty() && !forceRebuild) {
                    return@measureNanoTime
                }

                val existingBaseline = if (forceRebuild) null else behaviourSenseRepository.getPersonalBaseline()
                val needsFullBaseline = forceRebuild ||
                    existingBaseline == null ||
                    existingBaseline.sampleAnimeCount < 5 ||
                    dirtyKeys.size >= 5

                val allAnimeProfilesByKey = contentSenseRepository.getAllAnimeProfilesWithFeatures()
                    .associateBy { it.canonicalAnimeKey }

                val inputsByKey = linkedMapOf<String, AnimeBehaviourSenseInput>()
                for (animeKey in dirtyKeys) {
                    val content = contentSenseRepository.getHierarchicalContent(animeKey)
                    val timelines = ytieRepository.getTimelinesForAnime(animeKey)
                    inputsByKey[animeKey] = loadInputForAnime(
                        canonicalAnimeKey = animeKey,
                        localAnimeIdHint = aggByKey[animeKey]?.localAnimeId,
                        timelines = timelines,
                        content = content,
                        corrections = correctionsByAnime[animeKey].orEmpty(),
                    )
                }

                // Compute / refresh personal baseline
                val baseline = if (!needsFullBaseline) {
                    existingBaseline
                } else {
                    val baselineInputs = animeKeys.map { key ->
                        inputsByKey[key] ?: loadInputForAnime(
                            canonicalAnimeKey = key,
                            localAnimeIdHint = aggByKey[key]?.localAnimeId,
                            timelines = ytieRepository.getTimelinesForAnime(key),
                            content = allAnimeProfilesByKey[key]?.let { HierarchicalAnimeContent(anime = it) },
                            corrections = correctionsByAnime[key].orEmpty(),
                        )
                    }
                    engine.computeBaseline(baselineInputs, now)
                }

                val dirtyOutputs = dirtyKeys.mapNotNull { animeKey ->
                    val input = inputsByKey[animeKey] ?: return@mapNotNull null
                    val rawOutput = engine.analyzeAnime(
                        input = input,
                        baseline = baseline,
                        includeSpoilers = includeSpoilers,
                        nowUtc = now,
                    )
                    val aggLastUpdated = aggByKey[animeKey]?.lastUpdatedUtcMs ?: 0L
                    val sigPrefix = sigByKey[animeKey].orEmpty()
                    rawOutput.copy(
                        processingState = rawOutput.processingState.copy(
                            lastProcessedEventUtcMs = maxOf(
                                rawOutput.processingState.lastProcessedEventUtcMs,
                                aggLastUpdated,
                            ),
                            evidenceHash = "$sigPrefix|${rawOutput.processingState.evidenceHash}",
                        ),
                    )
                }
                behaviourSenseRepository.commitAnalysis {
                    verifyInputs()
                    if (needsFullBaseline) behaviourSenseRepository.savePersonalBaseline(baseline)
                    behaviourSenseRepository.saveAnimeAnalyses(dirtyOutputs)
                    updated = dirtyOutputs.size

                    if (newlyBackfilledObsIds.isNotEmpty()) {
                        behaviourSenseRepository.markObservationsBackfilled(newlyBackfilledObsIds, now)
                        backfilledCount = newlyBackfilledObsIds.size
                    }

                    // Update cross-anime contrastive & conditional evidence from active evidences
                    val allActive = behaviourSenseRepository.getAllActiveEvidences()
                    val contentMap = animeKeys.mapNotNull { key ->
                        val content = inputsByKey[key]?.content
                            ?: allAnimeProfilesByKey[key]?.let { HierarchicalAnimeContent(anime = it) }
                        content?.let { key to it }
                    }.toMap()
                    val crossEvidences = scoringEngine.generateCrossAnimeEvidence(
                        animeEvidences = allActive,
                        contentByAnime = contentMap,
                        includeSpoilers = includeSpoilers,
                        nowUtcMs = now,
                    )
                    behaviourSenseRepository.saveCrossAnimeEvidence(crossEvidences)
                    verifyInputs()
                }
            }

            val totalActive = behaviourSenseRepository.activeEvidenceCount().toInt()
            BehaviourSenseUpdateReport(
                evaluatedAnimeCount = evaluated,
                updatedAnimeCount = updated,
                skippedUnchangedCount = skipped,
                backfilledObservationCount = backfilledCount,
                activeEvidenceCount = totalActive,
                elapsedMs = elapsedNs / 1_000_000L,
            )
        }
    }

    suspend fun submitCorrection(
        kind: PreferenceCorrectionKind,
        canonicalAnimeKey: String,
        episodeKey: String? = null,
        targetEvidenceId: String? = null,
        contentFeatureId: String? = null,
        characterId: String? = null,
        noteCode: String? = null,
    ): PreferenceCorrectionRecord = withContext(ioDispatcher) {
        val now = nowUtcMs()
        val record = PreferenceCorrectionRecord(
            correctionId = "corr:${UUID.randomUUID()}",
            kind = kind,
            canonicalAnimeKey = canonicalAnimeKey,
            episodeKey = episodeKey,
            targetEvidenceId = targetEvidenceId,
            contentFeatureId = contentFeatureId,
            characterId = characterId,
            noteCode = noteCode,
            createdAtUtcMs = now,
            isActive = true,
        )
        behaviourSenseRepository.saveCorrection(record)
        runCatching { runIncrementalUpdate(forceRebuild = false) }
            .onFailure {
                if (it is CancellationException) {
                    throw it
                } else {
                    logcat(
                        LogPriority.WARN,
                        it,
                    ) { "Incremental update after correction failed" }
                }
            }
        record
    }

    suspend fun getEvidenceLedger(): PreferenceEvidenceLedger = withContext(ioDispatcher) {
        behaviourSenseRepository.getEvidenceLedgerSnapshot(nowUtcMs())
    }

    private suspend fun loadInputForAnime(
        canonicalAnimeKey: String,
        localAnimeIdHint: Long?,
        timelines: List<tachiyomi.domain.ytie.model.EpisodeTimeline>,
        content: HierarchicalAnimeContent?,
        corrections: List<PreferenceCorrectionRecord>,
    ): AnimeBehaviourSenseInput {
        val events = ytieRepository.getEventsForAnime(canonicalAnimeKey)
        val sessions = ytieRepository.getPlaybackSessionsForAnime(canonicalAnimeKey)

        val baseFeatures = ytieRepository.getAnimeFeatures(canonicalAnimeKey, events, sessions, timelines)
        val feedbackRecord = feedbackRepository?.state?.value?.document?.records?.get("anime|$canonicalAnimeKey")
        val featuresWithFeedback = baseFeatures?.let { f ->
            if (feedbackRecord != null) {
                val reactionName = feedbackRecord.reaction.takeIf { it != Reaction.NEUTRAL }?.name
                if (f.explicitReaction != reactionName) f.copy(explicitReaction = reactionName) else f
            } else {
                f
            }
        }

        val localId = localAnimeIdHint ?: featuresWithFeedback?.localAnimeId
        val localAnime = localId?.let { animeRepository.getAnimeByIdOrNull(it) }
        val localEpisodes = localId?.let { episodeRepository.getEpisodeByAnimeId(it) }
            .orEmpty()
        val isAiring = localAnime?.status == SAnime.ONGOING.toLong()
        val epNumbersByKey = buildMap<String, Double> {
            content?.episodes?.forEach { ep -> put(ep.episodeKey, ep.episodeNumber) }
            localEpisodes.forEach { ep ->
                val epKey = timelines.firstOrNull { it.localEpisodeId == ep.id }?.episodeKey
                if (epKey != null && !containsKey(epKey)) {
                    put(epKey, ep.episodeNumber)
                }
            }
        }

        val alignments = mutableMapOf<String, EditionTimelineAlignment>()
        if (content != null && content.scenes.isNotEmpty()) {
            for (tl in timelines) {
                val scenes = content.scenesForEpisode(tl.episodeKey)
                for (scene in scenes) {
                    val refEd = scene.referenceEditionKey ?: continue
                    if (refEd == tl.editionKey) continue
                    val mapKey = "${tl.episodeKey}|${tl.editionKey}|$refEd"
                    if (!alignments.containsKey(mapKey)) {
                        contentSenseRepository.getTimelineAlignment(
                            tl.episodeKey,
                            tl.editionKey,
                            refEd,
                        )?.let { alignments[mapKey] = it }
                    }
                }
            }
        }

        return AnimeBehaviourSenseInput(
            canonicalAnimeKey = canonicalAnimeKey,
            animeFeatures = featuresWithFeedback,
            events = events,
            sessions = sessions,
            timelines = timelines,
            content = content,
            alignmentsByKey = alignments,
            episodeNumbersByKey = epNumbersByKey,
            isCurrentlyAiring = isAiring,
            availableEpisodesCount = localEpisodes.size,
            corrections = corrections,
            reliabilityMetrics = ytieEngine?.getReliabilityMetrics(),
        )
    }
}
