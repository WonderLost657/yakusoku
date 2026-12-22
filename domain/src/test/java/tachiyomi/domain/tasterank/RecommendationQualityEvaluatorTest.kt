package tachiyomi.domain.tasterank

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.tasterank.service.RecommendationExposure
import tachiyomi.domain.tasterank.service.RecommendationOutcome
import tachiyomi.domain.tasterank.service.RecommendationOutcomeKind
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator

class RecommendationQualityEvaluatorTest {

    private fun exposure(
        requestId: String,
        itemKey: String,
        position: Int,
        shownAt: Long = 1_000,
        personalized: Boolean = true,
        algorithm: String = "tasterank-stat-v1",
        revision: Long = 1L,
        context: String = "PERSONALIZED_DISCOVERY",
    ) = RecommendationExposure(
        requestId = requestId,
        itemKey = itemKey,
        positionIndex = position,
        shownAtUtcMs = shownAt,
        algorithmVersion = algorithm,
        profileRevision = revision,
        context = context,
        isPersonalized = personalized,
        screen = "HOME",
    )

    private fun outcome(
        itemKey: String,
        kind: RecommendationOutcomeKind,
        at: Long,
        requestId: String? = null,
    ) = RecommendationOutcome(itemKey = itemKey, kind = kind, occurredAtUtcMs = at, requestId = requestId)

    @Test
    fun `only observed exposures are evaluated and unobserved items are never negative`() {
        val snap = RecommendationQualityEvaluator(minCellSamples = 2).evaluate(
            exposures = listOf(
                exposure("r1", "A", 0),
                exposure("r1", "B", 1),
            ),
            outcomes = emptyList(),
        ).single()

        assertEquals(2, snap.impressions)
        assertEquals(0, snap.selections)
        assertEquals(0f, snap.selectionRate)
        assertNull(snap.ndcgAtK)
        assertNull(snap.meanReciprocalRankAtK)
        assertTrue(snap.notes.none { it.contains("negative") })
    }

    @Test
    fun `selection is attributed to the closest preceding exposure and actions outside the window are ignored`() {
        val evaluator = RecommendationQualityEvaluator(attributionWindowMs = 1_000L, minCellSamples = 2)
        val snap = evaluator.evaluate(
            exposures = listOf(
                exposure("r1", "A", 0, shownAt = 10_000),
                exposure("r2", "A", 0, shownAt = 20_000),
            ),
            outcomes = listOf(
                // Before any exposure: not attributable.
                outcome("A", RecommendationOutcomeKind.SELECTED, at = 5_000, requestId = "r1"),
                // Attributed to r1 only.
                outcome("A", RecommendationOutcomeKind.SELECTED, at = 10_500, requestId = "r1"),
                // Too late for r2.
                outcome("A", RecommendationOutcomeKind.SELECTED, at = 22_000, requestId = "r2"),
            ),
        ).single()

        assertEquals(1, snap.selections)
    }

    @Test
    fun `position buckets separate top slot bias from lower rankings`() {
        val snap = RecommendationQualityEvaluator(minCellSamples = 3).evaluate(
            exposures = listOf(
                exposure("r1", "A", 0),
                exposure("r1", "B", 0),
                exposure("r1", "C", 0),
                exposure("r2", "D", 1),
                exposure("r2", "E", 2),
            ),
            outcomes = listOf(
                outcome("A", RecommendationOutcomeKind.SELECTED, 2_000, "r1"),
                outcome("B", RecommendationOutcomeKind.SELECTED, 2_000, "r1"),
                outcome("C", RecommendationOutcomeKind.SELECTED, 2_000, "r1"),
            ),
        ).single()

        assertEquals(3, snap.selections)
        assertEquals(0.6f, snap.selectionRate!!, 0.0001f)
        val top = snap.positionBuckets.first { it.label == "1" }
        val second = snap.positionBuckets.first { it.label == "2-3" }
        assertEquals(3, top.impressions)
        assertEquals(1f, top.selectionRate!!, 0.0001f)
        assertEquals(0f, second.selectionRate!!, 0.0001f)
        assertTrue(top.interpretable)
    }

    @Test
    fun `personalization lift is withheld until both cohorts clear the sample threshold`() {
        val evaluator = RecommendationQualityEvaluator(minCellSamples = 2)
        val thin = evaluator.evaluate(
            exposures = listOf(
                exposure("r1", "A", 0, personalized = true),
                exposure("r1", "B", 1, personalized = true),
                exposure("r1", "C", 2, personalized = false),
            ),
            outcomes = listOf(outcome("A", RecommendationOutcomeKind.SELECTED, 2_000, "r1")),
        ).single()

        assertNull(thin.personalizationLift)
        assertFalse(thin.personalizationLiftInterpretable)

        val enough = evaluator.evaluate(
            exposures = listOf(
                exposure("r1", "A", 0, personalized = true),
                exposure("r1", "B", 1, personalized = true),
                exposure("r1", "C", 2, personalized = false),
                exposure("r1", "D", 3, personalized = false),
            ),
            outcomes = listOf(outcome("A", RecommendationOutcomeKind.SELECTED, 2_000, "r1")),
        ).single()

        assertTrue(enough.personalizationLiftInterpretable)
        assertEquals(0.5f, enough.personalizationLift!!, 0.0001f)
    }

    @Test
    fun `chronological snapshots split by bucket without mixing requests`() {
        val snapshots = RecommendationQualityEvaluator(minCellSamples = 1).evaluate(
            exposures = listOf(
                exposure("r1", "A", 0, shownAt = 0),
                exposure("r2", "B", 0, shownAt = 10_000),
            ),
            outcomes = listOf(outcome("B", RecommendationOutcomeKind.SELECTED, 10_500, "r2")),
            bucketSizeMs = 5_000,
        )

        assertEquals(2, snapshots.size)
        assertEquals(1, snapshots[0].impressions)
        assertEquals(0, snapshots[0].selections)
        assertEquals(1, snapshots[1].impressions)
        assertEquals(1, snapshots[1].selections)
        assertEquals(10_000, snapshots[1].windowStartUtcMs)
    }

    @Test
    fun `duplicate exposures for the same request and item count once`() {
        val snap = RecommendationQualityEvaluator(minCellSamples = 100).evaluate(
            exposures = listOf(
                exposure("r1", "A", 0),
                exposure("r1", "A", 5),
            ),
            outcomes = emptyList(),
        ).single()

        assertEquals(1, snap.impressions)
        assertEquals(1, snap.uniqueItems)
    }

    @Test
    fun `unattributed selections count towards quality but lower attribution coverage`() {
        val snap = RecommendationQualityEvaluator(minCellSamples = 1).evaluate(
            exposures = listOf(
                exposure(RecommendationQualityEvaluator.UNATTRIBUTED_REQUEST, "A", 0),
            ),
            outcomes = listOf(
                outcome(
                    "A",
                    RecommendationOutcomeKind.SELECTED,
                    2_000,
                    RecommendationQualityEvaluator.UNATTRIBUTED_REQUEST,
                ),
            ),
        ).single()

        assertEquals(1, snap.selections)
        assertEquals(0f, snap.attributionCoverage!!, 0.0001f)
    }

    @Test
    fun `ndcg and mrr follow the real displayed rank of selected items`() {
        val snap = RecommendationQualityEvaluator(k = 10, minCellSamples = 1).evaluate(
            exposures = listOf(
                exposure("r1", "A", 0),
                exposure("r1", "B", 1),
                exposure("r1", "C", 2),
                exposure("r1", "D", 3),
            ),
            outcomes = listOf(
                outcome("B", RecommendationOutcomeKind.SELECTED, 2_000, "r1"),
                outcome("D", RecommendationOutcomeKind.SELECTED, 2_000, "r1"),
            ),
        ).single()

        assertEquals(0.5f, snap.meanReciprocalRankAtK!!, 0.0001f)
        assertEquals(0.651f, snap.ndcgAtK!!, 0.001f)
    }

    @Test
    fun `post exposure playback and completion are reported separately from selection`() {
        val snap = RecommendationQualityEvaluator(minCellSamples = 1).evaluate(
            exposures = listOf(
                exposure("r1", "A", 0),
                exposure("r1", "B", 1),
            ),
            outcomes = listOf(
                outcome("A", RecommendationOutcomeKind.SELECTED, 1_500, "r1"),
                outcome("A", RecommendationOutcomeKind.PLAYBACK_STARTED, 1_800, "r1"),
                outcome("A", RecommendationOutcomeKind.EPISODE_COMPLETED, 9_000, "r1"),
            ),
        ).single()

        assertEquals(1f, snap.selectedPlaybackRate!!, 0.0001f)
        assertEquals(1f, snap.selectedCompletionRate!!, 0.0001f)
        assertEquals(0.5f, snap.impressionPlaybackRate!!, 0.0001f)
        assertNotNull(snap.cohortSizes["tasterank-stat-v1|rev=1|PERSONALIZED_DISCOVERY"])
    }
}
