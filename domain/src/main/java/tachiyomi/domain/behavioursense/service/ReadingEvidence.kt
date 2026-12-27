package tachiyomi.domain.behavioursense.service

import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceExplanation
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation

fun BehaviourSenseEngine.readingLedger(events: List<ReadingObservation>, now: Long): PreferenceEvidenceLedger {
    val deduped = events.distinctBy { it.key }
    val engagedFeaturePairs = mutableSetOf<Pair<String, String>>()
    val worksWithIntent = mutableSetOf<String>()
    val byWork = deduped.groupBy { it.work }

    val evidences = mutableListOf<PreferenceEvidence>()

    for ((work, workRows) in byWork) {
        if (workRows.any {
                it.kind == ReadingKind.ENGAGED ||
                    it.kind == ReadingKind.SELECTION ||
                    it.kind == ReadingKind.DETAILS ||
                    it.kind == ReadingKind.LIBRARY_ADD
            }
        ) {
            worksWithIntent.add(work)
        }

        // 1. Engaged reading evidence scaled dynamically by distinct sessions and distinct chapters
        val byFeatureSessions = linkedMapOf<String, MutableMap<String, ReadingObservation>>()
        val byFeatureChapters = linkedMapOf<String, MutableMap<Long, ReadingObservation>>()
        for (row in workRows) {
            if (row.kind != ReadingKind.ENGAGED) continue
            for (feature in row.features) {
                val sessionMap = byFeatureSessions.getOrPut(feature) { linkedMapOf() }
                val existing = sessionMap[row.session]
                if (existing == null || row.time > existing.time) {
                    sessionMap[row.session] = row
                }
                row.chapter?.let { ch ->
                    val chapterMap = byFeatureChapters.getOrPut(feature) { linkedMapOf() }
                    val existingCh = chapterMap[ch]
                    if (existingCh == null || row.time > existingCh.time) {
                        chapterMap[ch] = row
                    }
                }
            }
        }

        for ((feature, sessions) in byFeatureSessions) {
            val sessionCount = sessions.size
            val distinctChapters = byFeatureChapters[feature]?.size ?: 0
            val supportPool = if (sessionCount == 1 && distinctChapters >= 2) {
                byFeatureChapters.getValue(feature).values
            } else {
                sessions.values
            }
            val (magnitude, confidence, evidenceType, completeness, summary, confidenceLabel) = when {
                sessionCount >= 4 || distinctChapters >= 6 -> {
                    val depth = maxOf((sessionCount - 4).coerceAtLeast(0), (distinctChapters - 6).coerceAtLeast(0))
                    ReadingEvidenceTier(
                        magnitude = (0.80f + depth * 0.02f).coerceAtMost(0.88f),
                        confidence = (0.72f + depth * 0.04f).coerceAtMost(0.88f),
                        evidenceType = PreferenceEvidenceType.RECURRING_INTEREST,
                        completeness = BehaviouralDataCompleteness.COMPLETE,
                        summary = "Deep reading engagement",
                        confidenceLabel = "High",
                    )
                }
                sessionCount in 2..3 -> {
                    val mag = if (sessionCount == 2) 0.62f else 0.72f
                    val conf = if (sessionCount == 2) 0.50f else 0.65f
                    ReadingEvidenceTier(
                        magnitude = mag,
                        confidence = conf,
                        evidenceType = PreferenceEvidenceType.RECURRING_INTEREST,
                        completeness = BehaviouralDataCompleteness.PARTIAL,
                        summary = "Repeated reading sessions",
                        confidenceLabel = "Moderate",
                    )
                }
                sessionCount == 1 && distinctChapters >= 2 -> ReadingEvidenceTier(
                    magnitude = 0.48f,
                    confidence = 0.35f,
                    evidenceType = PreferenceEvidenceType.CONTINUITY_ENGAGEMENT,
                    completeness = BehaviouralDataCompleteness.PARTIAL,
                    summary = "Multi-chapter reading session",
                    confidenceLabel = "Limited",
                )
                else -> continue
            }

            engagedFeaturePairs.add(work to feature)
            val support = supportPool.sortedByDescending { it.time }.take(4)
            val id = "reading:$work:$feature"
            evidences.add(
                PreferenceEvidence(
                    evidenceId = "$id:${support.first().session}",
                    sourceObservationIds = support.map { it.key },
                    dedupGroupId = id,
                    canonicalAnimeKey = work,
                    contentFeatureId = feature,
                    granularity = EvidenceGranularity.CONTENT_FEATURE,
                    evidenceType = evidenceType,
                    direction = EvidenceDirection.POSITIVE,
                    magnitude = magnitude,
                    confidence = confidence,
                    contentAnnotationConfidence = 0.92f,
                    timelineAlignmentConfidence = 1f,
                    behaviouralDataCompleteness = completeness,
                    supportingObservationCount = support.size,
                    firstObservedUtcMs = support.last().time,
                    latestObservedUtcMs = support.first().time,
                    inferenceMethod = "reading-return-v2",
                    explanation = EvidenceExplanation(
                        summary = summary,
                        confidenceLabel = confidenceLabel,
                        isExplicit = false,
                    ),
                ),
            )
        }

        // 2. LIBRARY_ADD cold-start positive prior when no stronger ENGAGED evidence exists
        val libraryAddsByFeature = linkedMapOf<String, MutableList<ReadingObservation>>()
        for (row in workRows) {
            if (row.kind != ReadingKind.LIBRARY_ADD) continue
            for (feature in row.features.distinct()) {
                if ((work to feature) in engagedFeaturePairs) continue
                libraryAddsByFeature.getOrPut(feature) { mutableListOf() }.add(row)
            }
        }
        for ((feature, rows) in libraryAddsByFeature) {
            val support = rows.sortedByDescending { it.time }.take(2)
            val id = "reading:$work:$feature"
            evidences.add(
                PreferenceEvidence(
                    evidenceId = "$id:lib:${support.first().session}",
                    sourceObservationIds = support.map { it.key },
                    dedupGroupId = id,
                    canonicalAnimeKey = work,
                    contentFeatureId = feature,
                    granularity = EvidenceGranularity.CONTENT_FEATURE,
                    evidenceType = PreferenceEvidenceType.POSITIVE_BEHAVIOURAL,
                    direction = EvidenceDirection.POSITIVE,
                    magnitude = 0.38f,
                    confidence = 0.28f,
                    contentAnnotationConfidence = 0.90f,
                    timelineAlignmentConfidence = 1f,
                    behaviouralDataCompleteness = BehaviouralDataCompleteness.PARTIAL,
                    supportingObservationCount = support.size,
                    firstObservedUtcMs = support.last().time,
                    latestObservedUtcMs = support.first().time,
                    inferenceMethod = "reading-library-add-v1",
                    explanation = EvidenceExplanation(
                        summary = "Saved to reading library",
                        confidenceLabel = "Limited",
                        isExplicit = false,
                    ),
                ),
            )
        }

        // 3. Repeated IMPRESSION without SELECTION/DETAILS/ENGAGED/LIBRARY_ADD -> mild fatigue negative
        if (work !in worksWithIntent) {
            val impressionsByFeature = linkedMapOf<String, MutableMap<String, ReadingObservation>>()
            for (row in workRows) {
                if (row.kind != ReadingKind.IMPRESSION) continue
                for (feature in row.features) {
                    val sessionMap = impressionsByFeature.getOrPut(feature) { linkedMapOf() }
                    val existing = sessionMap[row.session]
                    if (existing == null || row.time > existing.time) {
                        sessionMap[row.session] = row
                    }
                }
            }
            for ((feature, sessions) in impressionsByFeature) {
                if (sessions.size < 3) continue
                val support = sessions.values.sortedByDescending { it.time }.take(4)
                val id = "reading-fatigue:$work:$feature"
                evidences.add(
                    PreferenceEvidence(
                        evidenceId = "$id:${support.first().session}",
                        sourceObservationIds = support.map { it.key },
                        dedupGroupId = id,
                        canonicalAnimeKey = work,
                        contentFeatureId = feature,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType = PreferenceEvidenceType.NEGATIVE_BEHAVIOURAL,
                        direction = EvidenceDirection.NEGATIVE,
                        magnitude = 0.22f,
                        confidence = 0.20f,
                        contentAnnotationConfidence = 0.85f,
                        timelineAlignmentConfidence = 1f,
                        behaviouralDataCompleteness = BehaviouralDataCompleteness.PARTIAL,
                        supportingObservationCount = support.size,
                        firstObservedUtcMs = support.last().time,
                        latestObservedUtcMs = support.first().time,
                        inferenceMethod = "reading-impression-fatigue-v1",
                        explanation = EvidenceExplanation(
                            summary = "Shown repeatedly without interaction",
                            confidenceLabel = "Limited",
                            isExplicit = false,
                        ),
                    ),
                )
            }
        }
    }

    return assembleLedger(
        evidences = evidences,
        unresolved = emptyList(),
        baseline = computeBaseline(emptyList(), now),
        nowUtc = now,
    )
}

private data class ReadingEvidenceTier(
    val magnitude: Float,
    val confidence: Float,
    val evidenceType: PreferenceEvidenceType,
    val completeness: BehaviouralDataCompleteness,
    val summary: String,
    val confidenceLabel: String,
)
