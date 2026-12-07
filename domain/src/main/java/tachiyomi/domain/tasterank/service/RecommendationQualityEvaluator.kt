package tachiyomi.domain.tasterank.service

import kotlinx.serialization.Serializable
import kotlin.math.ln

/**
 * One observed recommendation exposure (an item that was actually shown to the user).
 *
 * Only recorded exposures participate in evaluation. Candidates that were merely
 * present in a generated list but never displayed are not exposures, and items that
 * were never shown are never treated as negative feedback.
 */
@Serializable
data class RecommendationExposure(
    val requestId: String,
    val itemKey: String,
    val positionIndex: Int,
    val shownAtUtcMs: Long,
    val algorithmVersion: String,
    val profileRevision: Long,
    val context: String,
    val isPersonalized: Boolean,
    val screen: String,
)

@Serializable
enum class RecommendationOutcomeKind {
    SELECTED,
    DISMISSED,
    PLAYBACK_STARTED,
    EPISODE_COMPLETED,
}

/**
 * A genuine user or playback action that may be attributable to a prior exposure.
 * Impressions themselves are never outcomes.
 */
@Serializable
data class RecommendationOutcome(
    val itemKey: String,
    val kind: RecommendationOutcomeKind,
    val occurredAtUtcMs: Long,
    val requestId: String? = null,
)

@Serializable
data class PositionBucketMetrics(
    val label: String,
    val impressions: Int,
    val selections: Int,
    val selectionRate: Float?,
    val interpretable: Boolean,
)

@Serializable
data class RecommendationQualitySnapshot(
    val windowStartUtcMs: Long,
    val windowEndUtcMs: Long,
    val impressions: Int,
    val uniqueItems: Int,
    val requests: Int,
    val selections: Int,
    val dismissals: Int,
    val selectionRate: Float?,
    val attributionCoverage: Float?,
    val meanReciprocalRankAtK: Float?,
    val ndcgAtK: Float?,
    val selectedPlaybackRate: Float?,
    val selectedCompletionRate: Float?,
    val impressionPlaybackRate: Float?,
    val positionBuckets: List<PositionBucketMetrics>,
    /** Personalized cohort vs non-personalized cohort, computed only when both are observed. */
    val personalizedSelectionRate: Float?,
    val nonPersonalizedSelectionRate: Float?,
    val personalizationLift: Float?,
    val personalizationLiftInterpretable: Boolean,
    /** Per algorithm/profile cohort sizes, so a snapshot can never hide a thin sample. */
    val cohortSizes: Map<String, Int>,
    val minCellSamples: Int,
    val notes: List<String>,
) {
    /** True only when the primary selection rate rests on enough observed exposures. */
    val isInterpretable: Boolean
        get() = (selectionRate != null) && impressions >= minCellSamples
}

/**
 * Continuous, exposure-based recommendation-quality evaluation over recorded events.
 *
 * Design constraints, per the TasteRank decisions:
 * - Unobserved items are never evidence; only recorded exposures and recorded actions count.
 * - Selection is correlated with position, so quality is reported per position bucket
 *   rather than as one unadjusted click-through claim.
 * - Attribution is not causality: a playback after an exposure is reported as a
 *   post-exposure outcome, not proof that the recommendation caused it.
 * - Cross-version comparisons require both cohorts to clear [minCellSamples].
 * - Shadow top-K overlap is not quality and is deliberately absent from this snapshot.
 */
class RecommendationQualityEvaluator(
    private val k: Int = 10,
    private val attributionWindowMs: Long = DEFAULT_ATTRIBUTION_WINDOW_MS,
    private val minCellSamples: Int = DEFAULT_MIN_CELL_SAMPLES,
) {
    fun evaluate(
        exposures: List<RecommendationExposure>,
        outcomes: List<RecommendationOutcome>,
        windowStartUtcMs: Long = Long.MIN_VALUE,
        windowEndUtcMs: Long = Long.MAX_VALUE,
        bucketSizeMs: Long? = null,
    ): List<RecommendationQualitySnapshot> {
        val inWindow = exposures
            .filter { it.shownAtUtcMs in windowStartUtcMs..windowEndUtcMs }
            // A request can re-emit the same item; only the first exposure is counted.
            .distinctBy { it.requestId to it.itemKey }
        if (bucketSizeMs == null || bucketSizeMs <= 0L) {
            return listOf(snapshot(inWindow, outcomes, windowStartUtcMs, windowEndUtcMs))
        }
        val start = inWindow.minOfOrNull { it.shownAtUtcMs } ?: return emptyList()
        return inWindow
            .groupBy { (it.shownAtUtcMs - start) / bucketSizeMs }
            .toSortedMap()
            .map { (bucket, bucketExposures) ->
                val bucketStart = start + bucket * bucketSizeMs
                snapshot(
                    exposures = bucketExposures,
                    outcomes = outcomes,
                    windowStartUtcMs = bucketStart,
                    windowEndUtcMs = bucketStart + bucketSizeMs - 1,
                )
            }
    }

    private fun snapshot(
        exposures: List<RecommendationExposure>,
        outcomes: List<RecommendationOutcome>,
        windowStartUtcMs: Long,
        windowEndUtcMs: Long,
    ): RecommendationQualitySnapshot {
        val notes = mutableListOf<String>()
        val attributed = attribute(exposures, outcomes, notes)

        var selections = 0
        var dismissals = 0
        var selectedPlaybacks = 0
        var selectedCompletions = 0
        var impressionPlaybacks = 0
        var attributedSelections = 0

        val personalizedImpressions = exposures.count { it.isPersonalized }
        val nonPersonalizedImpressions = exposures.size - personalizedImpressions
        var personalizedSelections = 0
        var nonPersonalizedSelections = 0

        val positionImpressions = mutableMapOf<String, Int>()
        val positionSelections = mutableMapOf<String, Int>()
        val requestRanks = mutableMapOf<String, MutableList<Int>>()

        exposures.forEach { exposure ->
            val kinds = attributed[exposure]?.map { it.kind }?.toSet().orEmpty()
            val bucket = positionBucketOf(exposure.positionIndex)
            positionImpressions[bucket] = (positionImpressions[bucket] ?: 0) + 1

            if (RecommendationOutcomeKind.PLAYBACK_STARTED in kinds) impressionPlaybacks++
            if (RecommendationOutcomeKind.DISMISSED in kinds) dismissals++

            if (RecommendationOutcomeKind.SELECTED in kinds) {
                selections++
                positionSelections[bucket] = (positionSelections[bucket] ?: 0) + 1
                if (exposure.isPersonalized) personalizedSelections++ else nonPersonalizedSelections++
                if (exposure.requestId != UNATTRIBUTED_REQUEST) attributedSelections++
                if (RecommendationOutcomeKind.PLAYBACK_STARTED in kinds) selectedPlaybacks++
                if (RecommendationOutcomeKind.EPISODE_COMPLETED in kinds) selectedCompletions++
                requestRanks.getOrPut(exposure.requestId) { mutableListOf() }
                    .add(exposure.positionIndex.coerceAtLeast(0) + 1)
            }
        }

        if (selections < minCellSamples) {
            notes += "selection sample below interpretable threshold ($selections/$minCellSamples)"
        }
        val liftInterpretable =
            personalizedImpressions >= minCellSamples && nonPersonalizedImpressions >= minCellSamples
        if (!liftInterpretable) {
            notes += "personalization lift withheld: both cohorts need >= $minCellSamples exposures"
        }

        val personalizedRate = rate(personalizedSelections, personalizedImpressions)
        val nonPersonalizedRate = rate(nonPersonalizedSelections, nonPersonalizedImpressions)

        val mrr = requestRanks.values
            .takeIf { it.isNotEmpty() }
            ?.map { ranks -> 1.0f / ranks.min() }
            ?.average()
            ?.toFloat()

        return RecommendationQualitySnapshot(
            windowStartUtcMs = windowStartUtcMs,
            windowEndUtcMs = windowEndUtcMs,
            impressions = exposures.size,
            uniqueItems = exposures.map { it.itemKey }.toSet().size,
            requests = exposures.map { it.requestId }.toSet().size,
            selections = selections,
            dismissals = dismissals,
            selectionRate = rate(selections, exposures.size),
            attributionCoverage = rate(attributedSelections, selections),
            meanReciprocalRankAtK = mrr,
            ndcgAtK = ndcgAtK(exposures, attributed),
            selectedPlaybackRate = rate(selectedPlaybacks, selections),
            selectedCompletionRate = rate(selectedCompletions, selections),
            impressionPlaybackRate = rate(impressionPlaybacks, exposures.size),
            positionBuckets = positionBucketsOf(positionImpressions, positionSelections),
            personalizedSelectionRate = personalizedRate,
            nonPersonalizedSelectionRate = nonPersonalizedRate,
            personalizationLift = if (liftInterpretable && personalizedRate != null && nonPersonalizedRate != null) {
                personalizedRate - nonPersonalizedRate
            } else {
                null
            },
            personalizationLiftInterpretable = liftInterpretable,
            cohortSizes = exposures.groupingBy { it.cohortKey() }.eachCount(),
            minCellSamples = minCellSamples,
            notes = notes,
        )
    }

    /**
     * Attributes each outcome to at most one exposure. A candidate exposure must be the
     * same item, precede the outcome, fall inside the attribution window, and match the
     * outcome's request id when one is present. The closest preceding exposure wins, so
     * repeated exposures of the same item cannot double-count a single action.
     */
    private fun attribute(
        exposures: List<RecommendationExposure>,
        outcomes: List<RecommendationOutcome>,
        notes: MutableList<String>,
    ): Map<RecommendationExposure, List<RecommendationOutcome>> {
        if (exposures.isEmpty() || outcomes.isEmpty()) return emptyMap()
        val byItem = exposures.groupBy { it.itemKey }
        val result = LinkedHashMap<RecommendationExposure, MutableList<RecommendationOutcome>>()

        outcomes.sortedBy { it.occurredAtUtcMs }.forEach { outcome ->
            val candidate = byItem[outcome.itemKey].orEmpty()
                .filter { exposure ->
                    outcome.occurredAtUtcMs >= exposure.shownAtUtcMs &&
                        outcome.occurredAtUtcMs - exposure.shownAtUtcMs <= attributionWindowMs &&
                        (outcome.requestId == null || outcome.requestId == exposure.requestId)
                }
                .filterNot { exposure ->
                    // One action per exposure kind, per exposure.
                    result[exposure]?.any { it.kind == outcome.kind } == true
                }
                .maxByOrNull { it.shownAtUtcMs }
            if (candidate == null) {
                if (outcome.kind != RecommendationOutcomeKind.SELECTED) {
                    notes += "unattributed ${outcome.kind.name.lowercase()} for ${outcome.itemKey}"
                }
                return@forEach
            }
            result.getOrPut(candidate) { mutableListOf() }.add(outcome)
        }
        return result
    }

    /**
     * Binary-relevance nDCG at [k] over the real displayed order.
     * Only displayed items are graded; an item that was never displayed cannot be
     * a missed relevant result because its relevance is unknown, not zero.
     */
    private fun ndcgAtK(
        exposures: List<RecommendationExposure>,
        attributed: Map<RecommendationExposure, List<RecommendationOutcome>>,
    ): Float? {
        val scored = exposures.groupBy { it.requestId }.mapNotNull { (_, list) ->
            val selected = list
                .filter { exposure ->
                    attributed[exposure]?.any { it.kind == RecommendationOutcomeKind.SELECTED } == true
                }
                .map { it.itemKey }
                .toSet()
            if (selected.isEmpty()) return@mapNotNull null
            val ranked = list.sortedBy { it.positionIndex }.take(k)
            var dcg = 0.0
            ranked.forEachIndexed { index, exposure ->
                if (exposure.itemKey in selected) dcg += 1.0 / log2(index + 2.0)
            }
            val idealHits = minOf(selected.size, ranked.size)
            if (idealHits == 0) return@mapNotNull null
            var idcg = 0.0
            repeat(idealHits) { index -> idcg += 1.0 / log2(index + 2.0) }
            if (idcg == 0.0) null else (dcg / idcg).toFloat()
        }
        return scored.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    }

    private fun positionBucketsOf(
        impressions: Map<String, Int>,
        selections: Map<String, Int>,
    ): List<PositionBucketMetrics> = BUCKETS.mapNotNull { bucket ->
        val shown = impressions[bucket] ?: 0
        if (shown == 0) return@mapNotNull null
        val picked = selections[bucket] ?: 0
        PositionBucketMetrics(
            label = bucket,
            impressions = shown,
            selections = picked,
            selectionRate = picked.toFloat() / shown.toFloat(),
            interpretable = shown >= minCellSamples,
        )
    }

    private fun rate(numerator: Int, denominator: Int): Float? =
        if (denominator <= 0) null else numerator.toFloat() / denominator.toFloat()

    private fun log2(value: Double): Double = ln(value) / ln(2.0)

    private fun positionBucketOf(positionIndex: Int): String = when {
        positionIndex <= 0 -> "1"
        positionIndex <= 2 -> "2-3"
        positionIndex <= 9 -> "4-10"
        else -> "11+"
    }

    private fun RecommendationExposure.cohortKey(): String =
        "$algorithmVersion|rev=$profileRevision|$context"

    companion object {
        const val DEFAULT_ATTRIBUTION_WINDOW_MS: Long = 24 * 60 * 60 * 1000L
        const val DEFAULT_MIN_CELL_SAMPLES: Int = 30
        const val UNATTRIBUTED_REQUEST: String = "unattributed"
        val BUCKETS: List<String> = listOf("1", "2-3", "4-10", "11+")
    }
}
