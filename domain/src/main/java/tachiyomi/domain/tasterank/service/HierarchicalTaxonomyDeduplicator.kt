package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tasterank.model.DeduplicatedFeatureSignal
import kotlin.math.sqrt

/**
 * Prevents feature-count inflation, synonym double-counting, parent-child double-counting,
 * and correlated tag inflation when representing candidate anime for ranking.
 */
class HierarchicalTaxonomyDeduplicator {

    /**
     * Deduplicates and normalizes candidate [ContentFeatureObservation] signals.
     *
     * Rules:
     * 1. Collapse observations sharing canonical featureId (keep highest confidence-weighted relevance).
     * 2. Attenuate ancestor features when a specific descendant is already present on the candidate
     *    (`parentAttenuation = 0.35f`), so e.g. `theme.kingdom_building` + `theme.political_intrigue`
     *    do not add as 2x independent matches.
     * 3. Saturate connected components formed by `relatedIds` on the candidate via `1 / sqrt(clusterSize)`
     *    to limit correlated-tag inflation.
     * 4. Normalize effective weights with bounded mass (`L1` / `L2` controlled) so 40-tag anime
     *    cannot dominate 3-genre anime purely from annotation volume.
     */
    fun deduplicate(
        observations: List<ContentFeatureObservation>,
        includeSpoilers: Boolean = false,
    ): List<DeduplicatedFeatureSignal> {
        if (observations.isEmpty()) return emptyList()

        val usable = observations.filter { obs ->
            obs.presenceState == tachiyomi.domain.contentsense.model.FeaturePresenceState.PRESENT &&
                (includeSpoilers || !obs.isSpoilerSensitive) &&
                obs.relevance > 0f &&
                obs.confidence > 0f
        }
        if (usable.isEmpty()) return emptyList()

        // 1. Canonical collapse per featureId
        val bestByFeature = mutableMapOf<String, ContentFeatureObservation>()
        for (obs in usable) {
            val prev = bestByFeature[obs.featureId]
            if (prev == null || (obs.relevance * obs.confidence) > (prev.relevance * prev.confidence)) {
                bestByFeature[obs.featureId] = obs
            }
        }

        val presentIds = bestByFeature.keys
        val hasPresentChild = HashSet<String>()
        for (fid in presentIds) {
            for (anc in ContentTaxonomyRegistry.ancestorsOf(fid)) {
                if (anc.id in presentIds) {
                    hasPresentChild.add(anc.id)
                }
            }
        }

        // 2. Build connected components across `relatedIds` present on this candidate
        val clusterSizeByFeature = computeRelatedClusterSizes(presentIds)

        // 3. Apply parent attenuation + correlated cluster saturation
        val intermediate = mutableListOf<DeduplicatedFeatureSignal>()
        var totalWeight = 0.0
        for ((fid, obs) in bestByFeature) {
            val tax = ContentTaxonomyRegistry.getById(fid)
            val rawW = (obs.relevance * (0.40f + 0.60f * obs.confidence)).coerceIn(0f, 1f)
            val parentAttenuated = fid in hasPresentChild
            val parentFactor = if (parentAttenuated) PARENT_WITH_CHILD_ATTENUATION else 1.0f
            val clusterSize = clusterSizeByFeature[fid] ?: 1
            val clusterFactor = (1.0 / sqrt(clusterSize.toDouble())).toFloat()
            val specificityBoost = tax?.let { 0.85f + 0.30f * it.specificity } ?: 1.0f
            val dedupW = (rawW * parentFactor * clusterFactor * specificityBoost).coerceIn(0.01f, 1.0f)
            totalWeight += dedupW
            intermediate.add(
                DeduplicatedFeatureSignal(
                    featureId = fid,
                    dimension = tax?.dimension ?: obs.dimension,
                    displayName = tax?.displayName ?: fid,
                    rawWeight = rawW,
                    deduplicatedWeight = dedupW,
                    normalizedWeight = dedupW,
                    confidence = obs.confidence,
                    isSpoilerSensitive = obs.isSpoilerSensitive || (tax?.isSpoilerSensitive == true),
                    wasParentAttenuated = parentAttenuated,
                    clusterSize = clusterSize,
                ),
            )
        }

        // 4. Bounded vector mass normalization:
        //    Keep individual weights <= 1.0 while capping total effective candidate mass so
        //    richly annotated anime do not gain unbounded additive advantage over sparse ones.
        val massScale = if (totalWeight > MAX_EFFECTIVE_CANDIDATE_MASS) {
            (MAX_EFFECTIVE_CANDIDATE_MASS / totalWeight).toFloat()
        } else {
            1.0f
        }

        return intermediate
            .map { sig ->
                sig.copy(normalizedWeight = (sig.deduplicatedWeight * massScale).coerceIn(0f, 1f))
            }
            .sortedByDescending { it.normalizedWeight }
    }

    fun toL2SparseVector(signals: List<DeduplicatedFeatureSignal>): Map<String, Float> {
        if (signals.isEmpty()) return emptyMap()
        var normSq = 0.0
        for (s in signals) {
            val w = s.normalizedWeight.toDouble()
            normSq += w * w
        }
        val norm = sqrt(normSq)
        if (norm <= 1e-8) return emptyMap()
        return signals.associate { it.featureId to (it.normalizedWeight / norm).toFloat() }
    }

    private fun computeRelatedClusterSizes(presentIds: Set<String>): Map<String, Int> {
        val visited = HashSet<String>(presentIds.size)
        val result = HashMap<String, Int>(presentIds.size)
        for (start in presentIds) {
            if (!visited.add(start)) continue
            val component = mutableListOf(start)
            val queue = ArrayDeque<String>()
            queue.addLast(start)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                val related = ContentTaxonomyRegistry.getById(cur)?.relatedIds.orEmpty()
                for (r in related) {
                    if (r in presentIds && visited.add(r)) {
                        component.add(r)
                        queue.addLast(r)
                    }
                }
                // Also traverse reverse related edges
                for (other in presentIds) {
                    if (other !in visited && cur in ContentTaxonomyRegistry.getById(other)?.relatedIds.orEmpty()) {
                        visited.add(other)
                        component.add(other)
                        queue.addLast(other)
                    }
                }
            }
            val size = component.size.coerceAtLeast(1)
            for (node in component) {
                result[node] = size
            }
        }
        return result
    }

    companion object {
        const val PARENT_WITH_CHILD_ATTENUATION: Float = 0.35f
        const val MAX_EFFECTIVE_CANDIDATE_MASS: Double = 5.0
    }
}
