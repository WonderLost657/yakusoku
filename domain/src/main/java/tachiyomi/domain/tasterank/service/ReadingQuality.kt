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
    }.filterValues { it.impressions > 0 }

// Last qualifying selection wins across surfaces. Count each downstream kind once per selection.
fun readingFollowUps(events: List<ReadingObservation>): Map<String, Map<ReadingKind, Int>> {
    val impressions = mutableMapOf<Triple<String, String, String>, Long>()
    val selected = mutableMapOf<String, ReadingObservation>()
    val attributed = mutableSetOf<Pair<ReadingObservation, ReadingKind>>()
    val window = RecommendationQualityEvaluator.DEFAULT_ATTRIBUTION_WINDOW_MS
    for (event in events.sortedBy { it.time }) {
        val key = Triple(event.context, event.session, event.work)
        when (event.kind) {
            ReadingKind.IMPRESSION -> impressions[key] = event.time
            ReadingKind.SELECTION -> {
                val shown = impressions[key] ?: continue
                if (event.time - shown <= window) selected[event.work] = event
            }
            ReadingKind.DETAILS, ReadingKind.LIBRARY_ADD, ReadingKind.ENGAGED -> {
                val click = selected[event.work] ?: continue
                if (event.time - click.time <= window) attributed.add(click to event.kind)
            }
            ReadingKind.VISIBLE -> Unit
        }
    }
    return attributed.groupBy { it.first.context }.mapValues { (_, rows) -> rows.groupingBy { it.second }.eachCount() }
}
