package tachiyomi.domain.tastefusion.service

import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.tastefusion.model.ConditionalPreference
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.TastePreferenceExplanation
import tachiyomi.domain.tastefusion.model.TemporalHorizonConfig
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/**
 * Learns conditional feature interactions across exposed anime while distinguishing
 * genuine synergy/antagonism from coincidental co-occurrence of individually liked features.
 */
class ConditionalAndContrastiveLearner(
    private val config: TemporalHorizonConfig = TemporalHorizonConfig(),
    private val temporalModel: TemporalPreferenceModel = TemporalPreferenceModel(config),
) {

    private data class PairAccumulator(
        val f1: String,
        val f2: String,
        val posAnimeMass: MutableMap<String, Double> = mutableMapOf(),
        val negAnimeMass: MutableMap<String, Double> = mutableMapOf(),
        val evidenceIds: MutableSet<String> = mutableSetOf(),
        var latestUtcMs: Long = 0L,
    )

    fun learnConditionalPreferences(
        allActiveEvidences: List<PreferenceEvidence>,
        perAnimeAggregates: List<AnimeFeatureAggregate>,
        individualPreferences: Map<String, FeaturePreference>,
        includeSpoilers: Boolean,
        nowUtcMs: Long,
    ): Map<String, ConditionalPreference> {
        val accumulators = mutableMapOf<Pair<String, String>, PairAccumulator>()

        fun getAcc(a: String, b: String): PairAccumulator {
            val pair = if (a <= b) a to b else b to a
            return accumulators.getOrPut(pair) { PairAccumulator(pair.first, pair.second) }
        }

        // 1. Ingest direct conditional evidences from BehaviourSense (if valid & cross-dimension)
        for (ev in allActiveEvidences) {
            if (ev.lifecycleState != EvidenceLifecycleState.ACTIVE) continue
            if (ev.granularity != EvidenceGranularity.FEATURE_COMBINATION) continue
            if (!includeSpoilers && ev.isSpoilerSensitive) continue
            val primary = ev.contentFeatureId ?: continue
            val secondary = ev.secondaryFeatureIds.firstOrNull() ?: continue
            if (primary == secondary) continue
            val acc = getAcc(primary, secondary)
            val temporal = temporalModel.computeWeights(ev.latestObservedUtcMs, nowUtcMs, ev.isExplicit)
            val w = (ev.magnitude * ev.confidence * temporal.longTermWeight).coerceIn(0.0, 1.2)
            val animeKeys = ev.supportingObservations.ifEmpty { listOf(ev.canonicalAnimeKey) }
            for (ak in animeKeys) {
                if (ev.direction == EvidenceDirection.POSITIVE) {
                    acc.posAnimeMass[ak] = maxOf(acc.posAnimeMass[ak] ?: 0.0, w / animeKeys.size.coerceAtLeast(1))
                } else if (ev.direction == EvidenceDirection.NEGATIVE) {
                    acc.negAnimeMass[ak] = maxOf(acc.negAnimeMass[ak] ?: 0.0, w / animeKeys.size.coerceAtLeast(1))
                }
            }
            acc.evidenceIds.add(ev.evidenceId)
            acc.latestUtcMs = maxOf(acc.latestUtcMs, ev.latestObservedUtcMs)
        }

        // 2. Bounded feature-pair discovery from exposed anime-level aggregates (never unobserved catalog items)
        val byAnime = perAnimeAggregates
            .filter { it.units.isNotEmpty() && (includeSpoilers || !it.isSpoilerSensitive) }
            .groupBy { it.canonicalAnimeKey }

        for ((animeKey, animeAggs) in byAnime) {
            val posAggs = animeAggs
                .filter { it.direction == EvidenceDirection.POSITIVE }
                .sortedByDescending {
                    it.effectiveMass *
                        (ContentTaxonomyRegistry.getById(it.featureId)?.specificity ?: 0.5f)
                }
                .take(5)
            val negAggs = animeAggs
                .filter { it.direction == EvidenceDirection.NEGATIVE }
                .sortedByDescending {
                    it.effectiveMass *
                        (ContentTaxonomyRegistry.getById(it.featureId)?.specificity ?: 0.5f)
                }
                .take(5)

            recordAnimePairs(animeKey, posAggs, isPositive = true, nowUtcMs = nowUtcMs, getAcc = ::getAcc)
            recordAnimePairs(animeKey, negAggs, isPositive = false, nowUtcMs = nowUtcMs, getAcc = ::getAcc)
        }

        // 3. Evaluate lift relative to constituent feature affinities and apply shrinkage
        val candidates = mutableListOf<ConditionalPreference>()
        for ((pair, acc) in accumulators) {
            val distinctAnime = (acc.posAnimeMass.keys + acc.negAnimeMass.keys).distinct()
            if (distinctAnime.size < config.conditionalMinDistinctAnime) continue

            val posMass = acc.posAnimeMass.values.sum()
            val negMass = acc.negAnimeMass.values.sum()
            val totalMass = posMass + negMass
            if (totalMass <= 0.15) continue

            val affinity = ((posMass - negMass) / (totalMass + config.conditionalShrinkagePrior))
                .toFloat()
                .coerceIn(-1f, 1f)

            val aff1 = individualPreferences[pair.first]?.affinity ?: 0f
            val aff2 = individualPreferences[pair.second]?.affinity ?: 0f
            val expectedBaseline = ((aff1 + aff2) * 0.5f).coerceIn(-1f, 1f)
            val interactionLift = (affinity - expectedBaseline).coerceIn(-1.5f, 1.5f)

            val contradiction = if (posMass > 0.0 && negMass > 0.0) {
                (2.0 * min(posMass, negMass) / (posMass + negMass + 1e-6)).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }

            // Two anime form a low-confidence candidate hypothesis, not high confidence
            val effCount = distinctAnime.size.toFloat()
            val sampleFactor = (1.0 - exp(-effCount / 3.5)).toFloat()
            val liftMagnitudeFactor = (0.55f + 0.45f * min(1f, abs(interactionLift) / 0.35f))
            val conf = (sampleFactor * liftMagnitudeFactor * (1f - 0.55f * contradiction) * 0.85f)
                .coerceIn(0.10f, if (distinctAnime.size <= 2) 0.48f else 0.84f)

            // Promote only when meaningful net signal or notable interaction lift exists
            if (abs(affinity) < 0.10f && abs(interactionLift) < 0.12f) continue

            val name1 = ContentTaxonomyRegistry.getById(pair.first)?.displayName ?: pair.first
            val name2 = ContentTaxonomyRegistry.getById(pair.second)?.displayName ?: pair.second
            val condId = "cond:${pair.first}+${pair.second}"
            val confCategory = when {
                conf >= 0.70f -> ConfidenceCategory.HIGH
                conf >= 0.45f -> ConfidenceCategory.MODERATE
                conf >= 0.22f -> ConfidenceCategory.LOW
                else -> ConfidenceCategory.INSUFFICIENT
            }
            val liftSummary = when {
                interactionLift >= 0.15f ->
                    "$name1 combined with $name2 shows stronger positive engagement than either alone across ${distinctAnime.size} anime."
                interactionLift <= -0.15f ->
                    "$name1 combined with $name2 shows weaker or negative reception compared to individual baseline across ${distinctAnime.size} anime."
                distinctAnime.size == 2 ->
                    "Candidate combination hypothesis for $name1 + $name2 across 2 exposed anime (low sample size)."
                else ->
                    "Observed co-occurrence of $name1 + $name2 across ${distinctAnime.size} exposed anime."
            }

            candidates.add(
                ConditionalPreference(
                    conditionId = condId,
                    featureIds = listOf(pair.first, pair.second),
                    displayName = "$name1 + $name2",
                    affinity = affinity,
                    interactionLift = interactionLift,
                    confidence = conf,
                    confidenceCategory = confCategory,
                    positiveEvidenceMass = posMass.toFloat(),
                    negativeEvidenceMass = negMass.toFloat(),
                    effectiveIndependentEvidenceCount = effCount,
                    distinctAnimeCount = distinctAnime.size,
                    contradictionLevel = contradiction,
                    latestObservedUtcMs = acc.latestUtcMs,
                    relevantEvidenceIds = acc.evidenceIds.take(12),
                    explanation = TastePreferenceExplanation(
                        featureId = condId,
                        contentLevel = ContentLevel.ANIME,
                        summary = liftSummary,
                        supportingObservations = listOf(
                            "Distinct supporting anime: ${distinctAnime.size}",
                            "Interaction lift vs constituent baseline: ${"%+.2f".format(interactionLift)}",
                        ),
                        distinctSupportingAnime = distinctAnime.sorted(),
                        contradictoryObservations = if (contradiction > 0.25f) {
                            listOf("Mixed positive and negative receptions observed for this combination.")
                        } else {
                            emptyList()
                        },
                        limitations = buildList {
                            if (distinctAnime.size <= 2) {
                                add("Only 2 exposed anime observed; treated as tentative candidate hypothesis.")
                            }
                            add("Observational co-occurrence does not prove causal preference.")
                        },
                        isExplicit = false,
                        lastMeaningfulUpdateUtcMs = acc.latestUtcMs,
                    ),
                ),
            )
        }

        return candidates
            .sortedWith(
                compareByDescending<ConditionalPreference> {
                    abs(it.interactionLift) * it.confidence
                }.thenByDescending { it.distinctAnimeCount },
            )
            .take(config.conditionalMaxPairs)
            .associateBy { it.conditionId }
    }

    private fun recordAnimePairs(
        animeKey: String,
        aggs: List<AnimeFeatureAggregate>,
        isPositive: Boolean,
        nowUtcMs: Long,
        getAcc: (String, String) -> PairAccumulator,
    ) {
        for (i in aggs.indices) {
            for (j in i + 1 until aggs.size) {
                val a = aggs[i]
                val b = aggs[j]
                val taxA = ContentTaxonomyRegistry.getById(a.featureId)
                val taxB = ContentTaxonomyRegistry.getById(b.featureId)
                // Avoid redundant pairs within same parent-child chain or same dimension when trivial
                if (taxA?.dimension != null && taxA.dimension == taxB?.dimension) continue
                if (taxA?.parentId == b.featureId || taxB?.parentId == a.featureId) continue

                val acc = getAcc(a.featureId, b.featureId)
                val latest = maxOf(a.latestObservedUtcMs, b.latestObservedUtcMs)
                val w = min(a.effectiveMass, b.effectiveMass) *
                    temporalModel.computeWeights(latest, nowUtcMs, a.hasExplicit || b.hasExplicit).longTermWeight
                if (isPositive) {
                    acc.posAnimeMass[animeKey] = maxOf(acc.posAnimeMass[animeKey] ?: 0.0, w)
                } else {
                    acc.negAnimeMass[animeKey] = maxOf(acc.negAnimeMass[animeKey] ?: 0.0, w)
                }
                acc.evidenceIds.addAll(a.units.take(2).map { it.evidenceId })
                acc.evidenceIds.addAll(b.units.take(2).map { it.evidenceId })
                acc.latestUtcMs = maxOf(acc.latestUtcMs, latest)
            }
        }
    }
}
