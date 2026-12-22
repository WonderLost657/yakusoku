package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.ConfoundingFactor
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.SourcePreferenceSignal
import tachiyomi.domain.behavioursense.model.TechnicalConfounderReport
import tachiyomi.domain.ytie.model.EpisodeTimeline
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import tachiyomi.domain.ytie.model.YtieReliabilityMetrics

/**
 * Identifies technical, recording, and session-integrity confounders so technical failures
 * never generate spurious negative content-preference evidence, and source/hoster reliability
 * stays separated from anime content taste.
 */
class TechnicalConfounderAnalyzer {

    fun analyze(
        canonicalAnimeKey: String,
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
        timelines: List<EpisodeTimeline>,
        reliabilityMetrics: YtieReliabilityMetrics? = null,
    ): TechnicalConfounderReport {
        val confounders = linkedSetOf<ConfoundingFactor>()

        val streamFailedEvents = events.filter { it.eventType == YtieEventType.STREAM_RESOLUTION_FAILED }
        val streamFailedPayloads = streamFailedEvents.mapNotNull { it.payload as? YtieEventPayload.Playback }
        val sourceUnavailableCount = streamFailedPayloads.count {
            it.errorCategory == TechnicalErrorCategory.SOURCE_UNAVAILABLE ||
                it.errorCategory == TechnicalErrorCategory.NO_PLAYABLE_STREAMS
        }
        val failedStreamCount = streamFailedEvents.size +
            sessions.count {
                it.errorCategory == TechnicalErrorCategory.EXTENSION_RESOLUTION ||
                    it.errorCategory == TechnicalErrorCategory.SOURCE_UNAVAILABLE ||
                    it.errorCategory == TechnicalErrorCategory.NO_PLAYABLE_STREAMS
            }

        if (failedStreamCount > 0) confounders.add(ConfoundingFactor.STREAM_RESOLUTION_FAILED)
        if (sourceUnavailableCount > 0) confounders.add(ConfoundingFactor.SOURCE_UNAVAILABLE)

        val decoderErrors = events.count {
            val category = (it.payload as? YtieEventPayload.Playback)?.errorCategory
            category == TechnicalErrorCategory.DECODER_ERROR || category == TechnicalErrorCategory.UNSUPPORTED_MEDIA
        } +
            sessions.count {
                it.errorCategory == TechnicalErrorCategory.DECODER_ERROR ||
                    it.errorCategory == TechnicalErrorCategory.UNSUPPORTED_MEDIA
            }
        if (decoderErrors > 0) confounders.add(ConfoundingFactor.DECODER_ERROR)

        val totalActive = sessions.sumOf { it.activeWatchMs }.coerceAtLeast(1L)
        val totalBuffering = sessions.sumOf { it.bufferingMs }
        val totalBufferEvents = sessions.sumOf { it.bufferCount }
        val bufferingRatio = (totalBuffering.toDouble() / (totalActive + totalBuffering).toDouble()).toFloat().coerceIn(
            0f,
            1f,
        )
        if (bufferingRatio >= HIGH_BUFFERING_RATIO || totalBufferEvents >= 4) {
            confounders.add(ConfoundingFactor.REPEATED_BUFFERING)
        }

        val sourceSwitches = events.count { it.eventType == YtieEventType.DETAILS_SOURCE_CHANGED } +
            (sessions.mapNotNull { it.sourceId }.distinct().size - 1).coerceAtLeast(0)
        if (sourceSwitches > 0) confounders.add(ConfoundingFactor.SOURCE_SWITCHING)

        val uncleanSessions = sessions.count {
            it.isIncomplete ||
                it.errorCategory == TechnicalErrorCategory.PROCESS_INTERRUPTION ||
                it.interruptionReason == "process_death"
        } +
            timelines.count { it.isIncomplete }
        if (uncleanSessions > 0) confounders.add(ConfoundingFactor.PROCESS_INTERRUPTION)

        val externalHandoffs = events.count { it.eventType == YtieEventType.EXTERNAL_PLAYER_HANDOFF } +
            sessions.count { it.editionKey.contains("ext") }
        if (externalHandoffs > 0) confounders.add(ConfoundingFactor.EXTERNAL_PLAYER_HANDOFF)

        val multiEditionEpisodes = timelines.groupBy { it.episodeKey }.count { (_, list) ->
            list.map { it.editionKey }.distinct().size > 1
        }
        if (multiEditionEpisodes > 0) confounders.add(ConfoundingFactor.UNCERTAIN_EDITION)

        val suspectedInactivityDwells = events.count { ev ->
            ev.eventType == YtieEventType.DETAILS_VISIT_END &&
                (ev.payload as? YtieEventPayload.DetailsVisit)?.let { p ->
                    val interacted = p.synopsisExpanded ||
                        p.episodeListInteracted ||
                        p.relatedSelected ||
                        p.sourceChanged ||
                        p.libraryChanged ||
                        p.convertedToPlayback
                    p.dwellActiveMs >= PersonalBaselineEstimator.INACTIVITY_DWELL_CUTOFF_MS && !interacted
                } == true
        }
        if (suspectedInactivityDwells > 0) confounders.add(ConfoundingFactor.SUSPECTED_INACTIVITY_DWELL)

        if (events.isNotEmpty() && events.all { it.isImported } && sessions.all { it.isImported }) {
            confounders.add(ConfoundingFactor.IMPORTED_LEGACY_ONLY)
        }
        if (reliabilityMetrics != null &&
            (reliabilityMetrics.droppedCriticalEvents > 0L || reliabilityMetrics.persistenceFailures > 0L)
        ) {
            confounders.add(ConfoundingFactor.DROPPED_EVENTS_DETECTED)
        }

        val nonImportedSessions = sessions.filter { !it.isImported }
        val errorSessions = nonImportedSessions.count {
            it.errorCategory != TechnicalErrorCategory.NONE || it.completionState == "ERROR"
        }
        val shortAbandonedAfterTechnical = nonImportedSessions.isNotEmpty() &&
            nonImportedSessions.none { it.completionState == "COMPLETED" } &&
            (failedStreamCount > 0 || decoderErrors > 0 || bufferingRatio >= HIGH_BUFFERING_RATIO || errorSessions > 0)

        val severity = (
            (failedStreamCount * 0.25f) +
                (decoderErrors * 0.30f) +
                (bufferingRatio * 1.2f) +
                (if (uncleanSessions > 0) 0.20f else 0f) +
                (if (externalHandoffs > 0 && nonImportedSessions.isEmpty()) 0.25f else 0f)
            ).coerceIn(0f, 1f)

        val sourceSignals = buildSourceSignals(events, sessions)

        return TechnicalConfounderReport(
            canonicalAnimeKey = canonicalAnimeKey,
            confounders = confounders.toList(),
            failedStreamCount = failedStreamCount,
            bufferingRatio = bufferingRatio,
            decoderErrorCount = decoderErrors,
            sourceSwitchCount = sourceSwitches,
            uncleanSessionCount = uncleanSessions,
            externalPlayerHandoffCount = externalHandoffs,
            editionUncertaintyCount = multiEditionEpisodes,
            suspectedInactivityDwellCount = suspectedInactivityDwells,
            severityScore = severity,
            shouldWithholdNegativeContentInference = shortAbandonedAfterTechnical || severity >= 0.45f,
            sourcePreferenceSignals = sourceSignals,
        )
    }

    private fun buildSourceSignals(
        events: List<YtieEventEnvelope>,
        sessions: List<PlaybackSessionRecord>,
    ): List<SourcePreferenceSignal> {
        val bySource = sessions.filter { !it.isImported && it.sourceId != null }
            .groupBy { it.sourceId!! }
        val switchedTo = events.filter { it.eventType == YtieEventType.DETAILS_SOURCE_CHANGED }
            .mapNotNull { (it.payload as? YtieEventPayload.DetailsInteraction)?.newSourceId }
            .toSet()

        return bySource.map { (sourceId, srcSessions) ->
            val successes = srcSessions.count {
                it.errorCategory == TechnicalErrorCategory.NONE && it.activeWatchMs >= 60_000L
            }
            val failures = srcSessions.count {
                it.errorCategory != TechnicalErrorCategory.NONE || it.completionState == "ERROR"
            }
            val active = srcSessions.sumOf { it.activeWatchMs }.coerceAtLeast(1L)
            val buf = srcSessions.sumOf { it.bufferingMs }
            val bufRatio = (buf.toDouble() / (active + buf).toDouble()).toFloat().coerceIn(0f, 1f)
            val direction = when {
                failures > successes || bufRatio >= 0.25f -> EvidenceDirection.NEGATIVE
                successes >= 2 && failures == 0 && bufRatio < 0.08f -> EvidenceDirection.POSITIVE
                sourceId in switchedTo && successes >= 1 -> EvidenceDirection.POSITIVE
                else -> EvidenceDirection.AMBIGUOUS
            }
            val total = successes + failures
            val conf = (0.25f + (total.coerceAtMost(6) * 0.10f)).coerceIn(0.25f, 0.85f)
            SourcePreferenceSignal(
                sourceId = sourceId,
                hosterName = null,
                successCount = successes,
                failureCount = failures,
                bufferingRatio = bufRatio,
                direction = direction,
                confidence = conf,
            )
        }
    }

    companion object {
        const val HIGH_BUFFERING_RATIO = 0.15f
    }
}
