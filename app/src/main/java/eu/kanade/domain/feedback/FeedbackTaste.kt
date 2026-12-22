package eu.kanade.domain.feedback

/** Explicit reactions are bounded per anime; one long series cannot dominate taste. */
fun Collection<FeedbackRecord>.tasteWeights(): Map<String, Map<String, Double>> {
    val dimensions = mutableMapOf<String, MutableMap<String, Double>>()
    filter {
        it.reaction != Reaction.NEUTRAL && it.target.isValid()
    }.groupBy { it.target.animeKey }.values.forEach { anime ->
        val features = anime.flatMap { record ->
            record.target.features.flatMap { (dimension, labels) ->
                labels.map {
                    dimension to
                        it
                }
            }
        }.toSet()
        features.forEach { (dimension, label) ->
            val signals = anime.filter { label in it.target.features[dimension].orEmpty() }
            val animeWeight = signals.filter { it.target.episodeKey == null }.sumOf {
                if (it.reaction ==
                    Reaction.LIKE
                ) {
                    5.0
                } else {
                    -5.0
                }
            }
            val positive = (
                signals.count {
                    it.target.episodeKey != null && it.reaction == Reaction.LIKE
                } *
                    0.35
                ).coerceAtMost(1.5)
            val negative = (
                signals.count {
                    it.target.episodeKey != null && it.reaction == Reaction.DISLIKE
                } *
                    0.20
                ).coerceAtMost(1.0)
            val weights = dimensions.getOrPut(dimension) { mutableMapOf() }
            weights[label] = (weights[label] ?: 0.0) + animeWeight + positive - negative
        }
    }
    return dimensions
}
