package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceExplanation
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation

fun BehaviourSenseEngine.readingLedger(events: List<ReadingObservation>, now: Long) = assembleLedger(
    evidences = events.filter { it.kind == ReadingKind.ENGAGED }
        .distinctBy { it.key }.groupBy { it.work }.flatMap { (work, rows) ->
            rows.flatMap { row -> row.features.distinct().map { it to row } }
                .groupBy({ it.first }, { it.second }).mapNotNull { (feature, samples) ->
                    val sessions = samples.distinctBy { it.session }
                    if (sessions.size < 2) return@mapNotNull null
                    val support = sessions.sortedByDescending { it.time }.take(4)
                    val id = "reading:$work:$feature"
                    PreferenceEvidence(
                        evidenceId = "$id:${support.first().session}",
                        sourceObservationIds = support.map { it.key },
                        dedupGroupId = id,
                        canonicalAnimeKey = work,
                        contentFeatureId = feature,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType = PreferenceEvidenceType.RECURRING_INTEREST,
                        direction = EvidenceDirection.POSITIVE,
                        magnitude = 0.55f,
                        confidence = 0.4f,
                        contentAnnotationConfidence = 0.92f,
                        timelineAlignmentConfidence = 1f,
                        behaviouralDataCompleteness = BehaviouralDataCompleteness.PARTIAL,
                        supportingObservationCount = support.size,
                        firstObservedUtcMs = support.last().time,
                        latestObservedUtcMs = support.first().time,
                        inferenceMethod = "reading-return-v1",
                        explanation = EvidenceExplanation("Repeated reading sessions", confidenceLabel = "Limited", isExplicit = false),
                    )
                }
        },
    unresolved = emptyList(),
    baseline = computeBaseline(emptyList(), now),
    nowUtc = now,
)
