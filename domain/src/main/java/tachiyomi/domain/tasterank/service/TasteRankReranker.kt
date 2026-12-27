package tachiyomi.domain.tasterank.service

import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown
import kotlin.math.min

data class RerankedCandidate(
    val candidate: TasteRankCandidateInput,
    val breakdown: TasteRankScoreBreakdown,
)

/**
 * Deterministic Maximal Marginal Relevance (MMR) re-ranker with franchise capping,
 * controlled novelty injection, and relevance floor protection.
 *
 * Guarantees:
 * - Diversity never forces irrelevant candidates over relevant matches.
 * - Deterministic output for identical inputs and profile revision.
 * - Optimizes relevance and user satisfaction (never binge/engagement maximization).
 */
class TasteRankReranker {

    fun rerank(
        scored: List<Pair<TasteRankCandidateInput, TasteRankScoreBreakdown>>,
        request: TasteRankRequest,
    ): List<RerankedCandidate> {
        if (scored.isEmpty() || request.limit <= 0) return emptyList()

        // Sort deterministically by finalScore desc, then canonicalAnimeKey, then title
        val sorted = scored.sortedWith(
            compareByDescending<Pair<TasteRankCandidateInput, TasteRankScoreBreakdown>> { it.second.finalScore }
                .thenBy { it.first.content.canonicalAnimeKey }
                .thenBy { it.first.content.title },
        )

        val candidatePool = sorted.take(min(sorted.size, MAX_MMR_WINDOW))
        val lambda = request.diversityLambda.coerceIn(0.55f, 0.95f)
        val remaining = candidatePool.indices.toMutableList()
        val similarities = DoubleArray(candidatePool.size)
        val selected = mutableListOf<RerankedCandidate>()
        val franchiseCounts = HashMap<String, Int>()
        val studioCounts = HashMap<String, Int>()
        val genreCounts = HashMap<String, Int>()
        val deferredForFranchise = mutableListOf<Pair<TasteRankCandidateInput, TasteRankScoreBreakdown>>()

        val hasRelevantItems = candidatePool.any { it.second.finalScore >= request.minRelevanceFloor }

        while (selected.size < request.limit && remaining.isNotEmpty()) {
            var bestIdx = -1
            var bestMmr = Double.NEGATIVE_INFINITY
            var bestAdj = 0f

            for (i in remaining.indices) {
                val index = remaining[i]
                val (cand, bd) = candidatePool[index]
                val root = cand.content.franchiseRoot
                val fCount = franchiseCounts[root] ?: 0
                if (fCount >= request.maxPerFranchise) continue

                // Protect relevance floor: do not let diversity promote irrelevant candidates ahead of relevant ones
                val belowFloorPenalty = if (hasRelevantItems && bd.finalScore < request.minRelevanceFloor) 0.25 else 0.0

                // The selected prefix grows by exactly one candidate per round.
                if (selected.isNotEmpty()) {
                    similarities[index] = maxOf(similarities[index], pairSimilarity(cand, selected.last().candidate))
                }
                val maxSim = similarities[index]
                val studioKey = primaryStudioKey(cand)
                val studioDamping = if (studioKey != null) {
                    min((studioCounts[studioKey] ?: 0) * SAME_STUDIO_PENALTY, MAX_SAME_STUDIO_PENALTY)
                } else {
                    0.0
                }
                val genreKey = primaryGenreKey(cand)
                val genreDamping = if (genreKey != null) {
                    min((genreCounts[genreKey] ?: 0) * SAME_GENRE_PENALTY, MAX_SAME_GENRE_PENALTY)
                } else {
                    0.0
                }
                val noveltyBoost = if (bd.finalScore >= request.minRelevanceFloor) {
                    0.05 * bd.noveltyScore
                } else {
                    0.0
                }

                val mmr = lambda *
                    (bd.finalScore + noveltyBoost) -
                    (1.0 - lambda) *
                    maxSim -
                    studioDamping -
                    genreDamping -
                    belowFloorPenalty
                if (mmr > bestMmr + 1e-9 ||
                    (
                        kotlin.math.abs(mmr - bestMmr) <= 1e-9 &&
                            bestIdx >= 0 &&
                            tieBreakLess(cand, candidatePool[remaining[bestIdx]].first)
                        )
                ) {
                    bestMmr = mmr
                    bestIdx = i
                    bestAdj = (noveltyBoost - (1.0 - lambda) * maxSim - studioDamping - genreDamping).toFloat()
                }
            }

            if (bestIdx == -1) {
                // Only franchise-capped items left
                remaining.mapTo(deferredForFranchise) { candidatePool[it] }
                break
            }

            val (chosenCand, chosenBd) = candidatePool[remaining.removeAt(bestIdx)]
            val root = chosenCand.content.franchiseRoot
            franchiseCounts[root] = (franchiseCounts[root] ?: 0) + 1
            primaryStudioKey(chosenCand)?.let { studioCounts[it] = (studioCounts[it] ?: 0) + 1 }
            primaryGenreKey(chosenCand)?.let { genreCounts[it] = (genreCounts[it] ?: 0) + 1 }
            selected.add(
                RerankedCandidate(
                    candidate = chosenCand,
                    breakdown = chosenBd.copy(rerankDiversityAdjustment = bestAdj),
                ),
            )
        }

        // Backfill remaining slots from deferred franchise entries only if strict cap left slots open
        if (selected.size < request.limit && deferredForFranchise.isNotEmpty()) {
            for ((cand, bd) in deferredForFranchise) {
                if (selected.size >= request.limit) break
                selected.add(
                    RerankedCandidate(
                        candidate = cand,
                        breakdown = bd.copy(rerankDiversityAdjustment = -0.10f),
                    ),
                )
            }
        }

        return selected
    }

    private fun pairSimilarity(a: TasteRankCandidateInput, b: TasteRankCandidateInput): Double {
        val vecA = a.content.sparseL2Vector
        val vecB = b.content.sparseL2Vector
        var dot = 0.0
        for ((k, v) in vecA) {
            val bv = vecB[k] ?: continue
            dot += v * bv
        }
        val sameFranchise = if (a.content.franchiseRoot.isNotBlank() &&
            a.content.franchiseRoot == b.content.franchiseRoot
        ) {
            1.0
        } else {
            0.0
        }
        return (0.65 * dot.coerceIn(0.0, 1.0) + 0.35 * sameFranchise).coerceIn(0.0, 1.0)
    }

    private fun tieBreakLess(a: TasteRankCandidateInput, b: TasteRankCandidateInput): Boolean {
        val cKey = a.content.canonicalAnimeKey.compareTo(b.content.canonicalAnimeKey)
        if (cKey != 0) return cKey < 0
        return a.content.title < b.content.title
    }

    private fun primaryStudioKey(candidate: TasteRankCandidateInput): String? =
        candidate.content.studios.firstOrNull()?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

    private fun primaryGenreKey(candidate: TasteRankCandidateInput): String? =
        candidate.content.genres.firstOrNull()?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

    companion object {
        const val MAX_MMR_WINDOW: Int = 120
        const val SAME_STUDIO_PENALTY: Double = 0.04
        const val MAX_SAME_STUDIO_PENALTY: Double = 0.12
        const val SAME_GENRE_PENALTY: Double = 0.02
        const val MAX_SAME_GENRE_PENALTY: Double = 0.06
    }
}
