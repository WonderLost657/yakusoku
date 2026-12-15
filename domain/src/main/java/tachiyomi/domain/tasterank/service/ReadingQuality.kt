package tachiyomi.domain.tasterank.service

import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation

fun RecommendationQualityEvaluator.readingQuality(events: List<ReadingObservation>) =
    events.filter { it.context.isNotEmpty() }.groupBy { it.context }.mapValues { (_, group) ->
        val exposures = group.filter { it.kind == ReadingKind.IMPRESSION }.map {
            RecommendationExposure(
                it.session, it.work, it.position, it.time, it.algorithm, it.revision,
                it.context, true, it.context.substringBefore(':'),
            )
        }
        val selections = group.filter { it.kind == ReadingKind.SELECTION }.map {
            RecommendationOutcome(it.work, RecommendationOutcomeKind.SELECTED, it.time, it.session)
        }
        evaluate(exposures, selections).single()
    }
