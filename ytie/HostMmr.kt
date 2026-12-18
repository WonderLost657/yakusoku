package tachiyomi.domain.tasterank.service

import tachiyomi.domain.tasterank.model.*

/** Single-threaded synthetic benchmark. No Android entry point. */
class HostMmr {
    companion object {
        var timings = LongArray(4)
        init { System.load(requireNotNull(System.getenv("YTIE_MMR"))) }
    }

    private external fun run(input: IntArray, output: IntArray): Long

    fun rerank(scored: List<Pair<TasteRankCandidateInput, TasteRankScoreBreakdown>>, request: TasteRankRequest): List<RerankedCandidate> {
        val start = System.nanoTime()
        val key = compareBy<Pair<TasteRankCandidateInput, TasteRankScoreBreakdown>> { it.first.content.canonicalAnimeKey }
            .thenBy { it.first.content.title }
        val pool = scored.sortedWith(compareByDescending<Pair<TasteRankCandidateInput, TasteRankScoreBreakdown>> {
            it.second.finalScore
        }.then(key)).take(120)
        val limit = minOf(request.limit, pool.size)
        val input = IntArray(4 + 53 * pool.size)
        val output = IntArray(limit * 2)
        input[0] = limit
        input[1] = request.maxPerFranchise
        input[2] = request.diversityLambda.coerceIn(.55f, .95f).toBits()
        input[3] = request.minRelevanceFloor.toBits()
        val features = mutableMapOf<String, Int>()
        val roots = mutableMapOf<String, Int>()
        var tie = -1
        var previous = -1
        for (i in pool.indices.sortedWith { a, b -> key.compare(pool[a], pool[b]) }) {
            val (row, score) = pool[i]
            val c = row.content
            var j = 4 + i * 53
            input[j++] = score.finalScore.toBits()
            input[j++] = score.noveltyScore.toBits()
            require(c.franchiseRoot.isNotBlank())
            input[j++] = roots.getOrPut(c.franchiseRoot) { roots.size + 1 }
            if (previous < 0 || key.compare(pool[previous], pool[i]) != 0) tie++
            previous = i
            input[j++] = tie
            require(c.sparseL2Vector.size <= 24)
            input[j++] = c.sparseL2Vector.size
            for ((id, value) in c.sparseL2Vector) {
                input[j++] = features.getOrPut(id) { features.size + 1 }
                input[j++] = value.toBits()
            }
        }
        val packed = System.nanoTime()
        val compute = run(input, output)
        val end = System.nanoTime()
        check(compute >= 0)
        val seen = BooleanArray(pool.size)
        val result = List(limit) {
            val index = output[2 * it]
            val adjustment = Float.fromBits(output[2 * it + 1])
            check(index in pool.indices && !seen[index] && adjustment in -1f..1f)
            seen[index] = true
            val (row, score) = pool[index]
            RerankedCandidate(row, score.copy(rerankDiversityAdjustment = adjustment))
        }
        timings = longArrayOf(packed - start, compute, end - packed - compute, System.nanoTime() - end)
        return result
    }
}
