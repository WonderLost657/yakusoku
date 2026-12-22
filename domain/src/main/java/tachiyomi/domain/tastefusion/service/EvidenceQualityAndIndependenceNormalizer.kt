package tachiyomi.domain.tastefusion.service

import tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness
import tachiyomi.domain.behavioursense.model.ConfoundingFactor
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.tastefusion.model.EvidenceQualitySummary
import tachiyomi.domain.tastefusion.model.TemporalHorizonConfig
import kotlin.math.ln

data class NormalizedEvidenceUnit(
    val evidenceId: String,
    val dedupGroupId: String,
    val canonicalAnimeKey: String,
    val episodeOrSceneKey: String?,
    val featureId: String,
    val secondaryFeatureIds: List<String>,
    val characterId: String?,
    val direction: EvidenceDirection,
    val qualityAdjustedWeight: Double,
    val baseConfidence: Float,
    val contentConfidence: Float,
    val alignmentConfidence: Float,
    val completeness: BehaviouralDataCompleteness,
    val isConfounded: Boolean,
    val isLegacyOnly: Boolean,
    val isExplicit: Boolean,
    val isSpoilerSensitive: Boolean,
    val firstObservedUtcMs: Long,
    val latestObservedUtcMs: Long,
    val sourceObservationIds: Set<String>,
    val granularity: EvidenceGranularity,
    val summary: String,
)

data class AnimeFeatureAggregate(
    val canonicalAnimeKey: String,
    val featureId: String,
    val direction: EvidenceDirection,
    val effectiveMass: Double,
    val effectiveIndependentCount: Double,
    val meanConfidence: Float,
    val distinctEpisodeOrSceneCount: Int,
    val latestObservedUtcMs: Long,
    val hasExplicit: Boolean,
    val isSpoilerSensitive: Boolean,
    val units: List<NormalizedEvidenceUnit>,
)

/**
 * Normalizes raw [PreferenceEvidence] units for TasteFusion:
 * - Filters inactive, non-content (PLAYBACK_SOURCE), curiosity-only, and unaligned scene observations.
 * - Avoids double-counting uncertainty penalties already incorporated into [PreferenceEvidence.confidence].
 * - Deduplicates by [PreferenceEvidence.dedupGroupId] and shared source observation IDs.
 * - Applies logarithmic per-anime saturation so a 100-episode anime cannot overwhelm a 12-episode anime.
 */
class EvidenceQualityAndIndependenceNormalizer(
    private val config: TemporalHorizonConfig = TemporalHorizonConfig(),
) {

    fun normalizeFeatureUnits(
        evidences: List<PreferenceEvidence>,
        includeSpoilers: Boolean = false,
    ): List<NormalizedEvidenceUnit> {
        val eligible = evidences.filter { ev ->
            ev.lifecycleState == EvidenceLifecycleState.ACTIVE &&
                ev.granularity != EvidenceGranularity.PLAYBACK_SOURCE &&
                ev.contentFeatureId != null &&
                (includeSpoilers || !ev.isSpoilerSensitive) &&
                isDirectionUsable(ev.direction) &&
                isSceneAlignmentReliable(ev)
        }

        // Deduplicate correlated emissions sharing (dedupGroupId, featureId, direction)
        val byDedupGroup = eligible.groupBy { Triple(it.dedupGroupId, it.contentFeatureId!!, it.direction) }

        val dedupedUnits = byDedupGroup.values.map { group ->
            val best = group.maxByOrNull { scoreSingleEvidence(it) } ?: group.first()
            val allSourceObs = group.flatMapTo(mutableSetOf()) { it.sourceObservationIds }
            val latestTs = group.maxOf { it.latestObservedUtcMs }
            val firstTs = group.minOf { it.firstObservedUtcMs }
            NormalizedEvidenceUnit(
                evidenceId = best.evidenceId,
                dedupGroupId = best.dedupGroupId,
                canonicalAnimeKey = best.canonicalAnimeKey,
                episodeOrSceneKey = best.sceneId ?: best.episodeKey,
                featureId = best.contentFeatureId!!,
                secondaryFeatureIds = best.secondaryFeatureIds,
                characterId = best.characterId,
                direction = best.direction,
                qualityAdjustedWeight = scoreSingleEvidence(best),
                baseConfidence = best.confidence,
                contentConfidence = best.contentAnnotationConfidence,
                alignmentConfidence = best.timelineAlignmentConfidence,
                completeness = best.behaviouralDataCompleteness,
                isConfounded = best.confoundingFactors.any {
                    it == ConfoundingFactor.REPEATED_BUFFERING ||
                        it == ConfoundingFactor.DECODER_ERROR ||
                        it == ConfoundingFactor.STREAM_RESOLUTION_FAILED ||
                        it == ConfoundingFactor.PROCESS_INTERRUPTION ||
                        it == ConfoundingFactor.DROPPED_EVENTS_DETECTED
                },
                isLegacyOnly = best.behaviouralDataCompleteness == BehaviouralDataCompleteness.LEGACY_ONLY,
                isExplicit = best.isExplicit,
                isSpoilerSensitive = best.isSpoilerSensitive,
                firstObservedUtcMs = firstTs,
                latestObservedUtcMs = latestTs,
                sourceObservationIds = allSourceObs,
                granularity = best.granularity,
                summary = best.explanation.summary,
            )
        }

        // Secondary deduplication: collapse units from the same anime+feature+direction that share the exact same
        // non-empty source observation set
        val result = mutableListOf<NormalizedEvidenceUnit>()
        val seenSourceBuckets = mutableMapOf<String, NormalizedEvidenceUnit>()
        for (unit in dedupedUnits) {
            if (unit.sourceObservationIds.isEmpty()) {
                result.add(unit)
                continue
            }
            val obsSig =
                "${unit.canonicalAnimeKey}|${unit.featureId}|${unit.direction}|" +
                    "${unit.sourceObservationIds.sorted().joinToString(",")}"
            val prev = seenSourceBuckets[obsSig]
            if (prev == null || unit.qualityAdjustedWeight > prev.qualityAdjustedWeight) {
                seenSourceBuckets[obsSig] = unit
            }
        }
        result.addAll(seenSourceBuckets.values)
        return result
    }

    /**
     * Aggregates normalized units per (canonicalAnimeKey, featureId, direction) with
     * saturating diminishing returns so repeated episodes/scenes from one anime stay bounded.
     */
    fun aggregatePerAnime(units: List<NormalizedEvidenceUnit>): List<AnimeFeatureAggregate> {
        return units
            .groupBy { Triple(it.canonicalAnimeKey, it.featureId, it.direction) }
            .values
            .map { animeUnits ->
                val sorted = animeUnits.sortedByDescending { it.qualityAdjustedWeight }
                val primary = sorted.first()
                val tailSum = sorted.drop(1).sumOf { it.qualityAdjustedWeight }
                // Diminishing returns for repeated episodes/scenes within the same anime, strictly capped
                val rawMass = primary.qualityAdjustedWeight + 0.35 * ln(1.0 + tailSum)
                val maxCap = if (animeUnits.any { it.isLegacyOnly } && animeUnits.none { !it.isLegacyOnly }) {
                    0.55
                } else {
                    config.maxSingleAnimeEffectiveWeight
                }
                val effectiveMass = rawMass.coerceIn(0.0, maxCap)
                val effectiveIndep = when {
                    animeUnits.any { it.isExplicit } -> 1.15
                    animeUnits.all { it.isLegacyOnly } -> 0.50
                    else -> (primary.baseConfidence.toDouble() + 0.25 * ln(1.0 + sorted.drop(1).size)).coerceIn(
                        0.15,
                        1.25,
                    )
                }
                val epOrSceneKeys = animeUnits.mapNotNull { it.episodeOrSceneKey }.distinct().size
                AnimeFeatureAggregate(
                    canonicalAnimeKey = primary.canonicalAnimeKey,
                    featureId = primary.featureId,
                    direction = primary.direction,
                    effectiveMass = effectiveMass,
                    effectiveIndependentCount = effectiveIndep,
                    meanConfidence = animeUnits.map { it.baseConfidence }.average().toFloat().coerceIn(0f, 1f),
                    distinctEpisodeOrSceneCount = epOrSceneKeys,
                    latestObservedUtcMs = animeUnits.maxOf { it.latestObservedUtcMs },
                    hasExplicit = animeUnits.any { it.isExplicit },
                    isSpoilerSensitive = animeUnits.all { it.isSpoilerSensitive },
                    units = sorted,
                )
            }
    }

    fun summarizeQuality(units: List<NormalizedEvidenceUnit>): EvidenceQualitySummary {
        if (units.isEmpty()) return EvidenceQualitySummary()
        val completenessScores = units.map {
            when (it.completeness) {
                BehaviouralDataCompleteness.COMPLETE -> 1.0f
                BehaviouralDataCompleteness.PARTIAL -> 0.78f
                BehaviouralDataCompleteness.INCOMPLETE_PROCESS_DEATH -> 0.60f
                BehaviouralDataCompleteness.LEGACY_ONLY -> 0.50f
                BehaviouralDataCompleteness.LOST_OR_UNCERTAIN -> 0.35f
            }
        }
        val worst = units.maxByOrNull { it.completeness.ordinal }?.completeness ?: BehaviouralDataCompleteness.COMPLETE
        return EvidenceQualitySummary(
            meanBehaviouralCompleteness = completenessScores.average().toFloat().coerceIn(0f, 1f),
            meanContentConfidence = units.map { it.contentConfidence }.average().toFloat().coerceIn(0f, 1f),
            meanAlignmentConfidence = units.map { it.alignmentConfidence }.average().toFloat().coerceIn(0f, 1f),
            confoundedFraction = units.count { it.isConfounded }.toFloat() / units.size,
            legacyOnlyFraction = units.count { it.isLegacyOnly }.toFloat() / units.size,
            worstCompleteness = worst,
        )
    }

    private fun scoreSingleEvidence(ev: PreferenceEvidence): Double {
        // BehaviourSense `confidence` already integrates completeness, contentConfidence, and confounders.
        // We combine magnitude and confidence without re-multiplying the same penalties.
        val base = (ev.magnitude.toDouble() * ev.confidence.toDouble()).coerceIn(0.0, 1.0)
        val explicitMultiplier = if (ev.isExplicit) 1.35 else 1.0
        val legacyCap =
            if (ev.behaviouralDataCompleteness == BehaviouralDataCompleteness.LEGACY_ONLY) 0.55 else Double.MAX_VALUE
        val sceneBonus = if (ev.granularity == EvidenceGranularity.SCENE) 1.05 else 1.0
        return (base * explicitMultiplier * sceneBonus).coerceAtMost(legacyCap)
    }

    private fun isDirectionUsable(dir: EvidenceDirection): Boolean {
        return dir == EvidenceDirection.POSITIVE ||
            dir == EvidenceDirection.NEGATIVE ||
            dir == EvidenceDirection.AMBIGUOUS
    }

    private fun isSceneAlignmentReliable(ev: PreferenceEvidence): Boolean {
        if (ev.granularity != EvidenceGranularity.SCENE) return true
        return ev.sceneId != null &&
            ev.contentAnnotationConfidence >= MIN_SCENE_CONTENT_CONFIDENCE &&
            ev.timelineAlignmentConfidence >= MIN_SCENE_ALIGNMENT_CONFIDENCE
    }

    companion object {
        const val MIN_SCENE_CONTENT_CONFIDENCE = 0.40f
        const val MIN_SCENE_ALIGNMENT_CONFIDENCE = 0.50f
    }
}
