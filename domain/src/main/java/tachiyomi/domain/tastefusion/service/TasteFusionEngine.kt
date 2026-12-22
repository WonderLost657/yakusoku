package tachiyomi.domain.tastefusion.service

import tachiyomi.domain.behavioursense.model.CorrectionStatus
import tachiyomi.domain.behavioursense.model.EvidenceDirection
import tachiyomi.domain.behavioursense.model.EvidenceGranularity
import tachiyomi.domain.behavioursense.model.EvidenceLifecycleState
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionKind
import tachiyomi.domain.behavioursense.model.PreferenceCorrectionRecord
import tachiyomi.domain.behavioursense.model.PreferenceEvidence
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceLedger
import tachiyomi.domain.behavioursense.model.PreferenceEvidenceType
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.AnimePreferenceSummary
import tachiyomi.domain.tastefusion.model.CharacterPreference
import tachiyomi.domain.tastefusion.model.ColdStartAnimeRecord
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.EvidenceQualitySummary
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.ExplicitTastePreferences
import tachiyomi.domain.tastefusion.model.FeatureOriginKind
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.LegacyTasteCompatibilityInput
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.model.PlaybackQualityAndLanguagePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.RejectedInferenceWatermark
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TasteFusionSchema
import tachiyomi.domain.tastefusion.model.TasteFusionSyncEnvelope
import tachiyomi.domain.tastefusion.model.TastePreferenceExplanation
import tachiyomi.domain.tastefusion.model.TasteProfileStats
import tachiyomi.domain.tastefusion.model.TemporalHorizonConfig
import tachiyomi.domain.tastefusion.model.TemporalProfileSnapshot
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import tachiyomi.domain.ytie.model.TechnicalErrorCategory
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

data class TasteFusionInput(
    val ledger: PreferenceEvidenceLedger,
    val explicitPreferences: ExplicitTastePreferences = ExplicitTastePreferences(),
    val corrections: List<PreferenceCorrectionRecord> = emptyList(),
    val contentByAnime: Map<String, HierarchicalAnimeContent> = emptyMap(),
    val coldStartAnime: List<ColdStartAnimeRecord> = emptyList(),
    val legacyCompatibility: LegacyTasteCompatibilityInput? = null,
    val playbackSessions: List<PlaybackSessionRecord> = emptyList(),
    val explicitAudioLanguages: List<String> = emptyList(),
    val explicitSubtitleLanguages: List<String> = emptyList(),
    val explicitLanguageMode: PlaybackLanguagePreference? = null,
    val preferredQuality: String? = null,
    val previousProfile: TasteFusionProfile? = null,
    val horizonConfig: TemporalHorizonConfig = TemporalHorizonConfig(),
    val includeSpoilers: Boolean = false,
    val nowUtcMs: Long = System.currentTimeMillis(),
)

/**
 * Pure deterministic orchestrator for YTIE Phase 1D (TasteFusion).
 *
 * Combines BehaviourSense evidence, ContentSense hierarchical metadata, explicit
 * preferences/corrections, and cold-start library signals into a persistent,
 * multidimensional, evidence-weighted, explainable [TasteFusionProfile].
 */
class TasteFusionEngine(
    private val nowUtcMsProvider: () -> Long = System::currentTimeMillis,
) {

    fun buildProfile(input: TasteFusionInput): TasteFusionProfile {
        val config = input.horizonConfig
        val now = input.nowUtcMs
        val normalizer = EvidenceQualityAndIndependenceNormalizer(config)
        val temporalModel = TemporalPreferenceModel(config)
        val hierarchyLearner = HierarchicalFeatureLearner(config)
        val conditionalLearner = ConditionalAndContrastiveLearner(config, temporalModel)

        val effectiveExplicit = mergeExplicitAndCorrections(
            base = input.explicitPreferences,
            corrections = input.corrections,
            evidences = input.ledger.evidences,
        )

        // 1. Cold-start supplementation ONLY for anime lacking genuine BehaviourSense evidence
        val ledgerAnimeKeys = input.ledger.evidences.mapTo(HashSet()) { it.canonicalAnimeKey }
        val coldStartEvidences = buildColdStartEvidences(
            coldStartAnime = input.coldStartAnime.filter { it.canonicalAnimeKey !in ledgerAnimeKeys },
            contentByAnime = input.contentByAnime,
            includeSpoilers = input.includeSpoilers,
        )

        val allEvidences = input.ledger.evidences + coldStartEvidences
        val isColdStart = input.ledger.evidences.none { it.lifecycleState == EvidenceLifecycleState.ACTIVE }
        val useLegacyFallback = isColdStart &&
            coldStartEvidences.isEmpty() &&
            input.legacyCompatibility != null &&
            (
                input.legacyCompatibility.positiveGenreWeights.isNotEmpty() ||
                    input.legacyCompatibility.negativeGenreWeights.isNotEmpty() ||
                    input.legacyCompatibility.preferredFormats.isNotEmpty()
                )

        // 2. Normalize & deduplicate feature-level evidence
        val normalizedUnits = normalizer.normalizeFeatureUnits(allEvidences, includeSpoilers = input.includeSpoilers)

        // Apply rejection watermarks so rejected inferences never resurrect from unchanged evidence
        val rejectionFilteredUnits = filterRejectedUnits(normalizedUnits, effectiveExplicit.rejectedInferredFeatures)

        // 3. Per-anime saturating aggregation + hierarchical child->parent sharing
        val directAggregates = normalizer.aggregatePerAnime(rejectionFilteredUnits)
        val hierarchicalAggregates = hierarchyLearner.propagateChildToParent(directAggregates)

        // 4. Accumulate feature preferences across overall, long-term, and recent horizons
        val featurePrefs = buildFeaturePreferences(
            aggregates = hierarchicalAggregates,
            allUnits = normalizedUnits,
            explicit = effectiveExplicit,
            corrections = input.corrections,
            legacyCompatibility = if (useLegacyFallback) input.legacyCompatibility else null,
            temporalModel = temporalModel,
            normalizer = normalizer,
            config = config,
            nowUtcMs = now,
        )

        // 5. Conditional preferences (feature interactions with lift over constituent baselines)
        val conditionalPrefs = conditionalLearner.learnConditionalPreferences(
            allActiveEvidences = allEvidences,
            perAnimeAggregates = directAggregates,
            individualPreferences = featurePrefs,
            includeSpoilers = input.includeSpoilers,
            nowUtcMs = now,
        )

        // 6. Character-specific preferences (strictly grounded; never projected blindly from anime)
        val characterPrefs = buildCharacterPreferences(
            evidences = allEvidences,
            explicit = effectiveExplicit,
            corrections = input.corrections,
            contentByAnime = input.contentByAnime,
            temporalModel = temporalModel,
            config = config,
            includeSpoilers = input.includeSpoilers,
            nowUtcMs = now,
        )

        // 7. Anime-level preference summaries (preserving scene & character conflicts)
        val animePrefs = buildAnimePreferences(
            evidences = allEvidences,
            explicit = effectiveExplicit,
            characterPrefs = characterPrefs,
            temporalModel = temporalModel,
            config = config,
            nowUtcMs = now,
        )

        // 8. Playback language & quality preferences
        val playbackPrefs = buildPlaybackPreferences(
            sessions = input.playbackSessions,
            explicit = effectiveExplicit,
            explicitAudioLanguages = input.explicitAudioLanguages,
            explicitSubtitleLanguages = input.explicitSubtitleLanguages,
            explicitLanguageMode = input.explicitLanguageMode,
            preferredQuality = input.preferredQuality,
        )

        val archetypePrefs = featurePrefs.filterValues {
            it.dimension == TaxonomyDimension.CHARACTER_TRAIT ||
                it.featureId in effectiveExplicit.preferredCharacterArchetypes ||
                it.featureId in effectiveExplicit.dislikedCharacterArchetypes
        }

        // Unknown features across known taxonomy nodes (never treated as dislike or established neutrality)
        val unknownFeatures = ContentTaxonomyRegistry.allFeatures()
            .asSequence()
            .filter { input.includeSpoilers || !it.isSpoilerSensitive }
            .map { it.id }
            .filter { fid ->
                val p = featurePrefs[fid]
                p == null || p.status == PreferenceStatus.UNKNOWN
            }
            .toSet()

        val activeEvidenceCount = allEvidences.count { it.lifecycleState == EvidenceLifecycleState.ACTIVE }
        val sceneEvidenceCount = allEvidences.count {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE && it.granularity == EvidenceGranularity.SCENE
        }
        val stats = TasteProfileStats(
            totalFeatureCount = featurePrefs.size,
            positiveFeatureCount = featurePrefs.values.count {
                it.status == PreferenceStatus.WEAK_POSITIVE ||
                    it.status == PreferenceStatus.STRONG_POSITIVE ||
                    (it.status == PreferenceStatus.EXPLICIT && it.affinity > 0f)
            },
            negativeFeatureCount = featurePrefs.values.count {
                it.status == PreferenceStatus.WEAK_NEGATIVE ||
                    it.status == PreferenceStatus.STRONG_NEGATIVE ||
                    (it.status == PreferenceStatus.EXPLICIT && it.affinity < 0f)
            },
            conflictedFeatureCount = featurePrefs.values.count { it.status == PreferenceStatus.CONFLICTED },
            unknownFeatureCount = unknownFeatures.size,
            conditionalPreferenceCount = conditionalPrefs.size,
            characterPreferenceCount = characterPrefs.size,
            explicitPreferenceCount = effectiveExplicit.preferredFeatureIds.size +
                effectiveExplicit.dislikedFeatureIds.size +
                effectiveExplicit.hardExcludedFeatureIds.size +
                effectiveExplicit.preferredCharacterArchetypes.size +
                effectiveExplicit.dislikedCharacterArchetypes.size +
                effectiveExplicit.preferredCharacterIds.size +
                effectiveExplicit.dislikedCharacterIds.size +
                effectiveExplicit.favoriteAnimeKeys.size +
                effectiveExplicit.notInterestedAnimeKeys.size +
                effectiveExplicit.explicitAnimeRatings.size,
            supportingAnimeCount = (animePrefs.keys + ledgerAnimeKeys).distinct().size,
            totalActiveEvidenceCount = activeEvidenceCount,
            sceneAnnotatedEvidenceCount = sceneEvidenceCount,
        )

        val lastMeaningfulUpdate = listOfNotNull(
            featurePrefs.values.maxOfOrNull { it.latestObservedUtcMs },
            animePrefs.values.maxOfOrNull { it.latestObservedUtcMs },
            effectiveExplicit.updatedAtUtcMs.takeIf { it > 0L },
        ).maxOrNull() ?: input.previousProfile?.lastMeaningfulUpdateUtcMs ?: now

        val prevRevision = input.previousProfile?.profileRevision ?: 0L
        val nextRevision = prevRevision + 1L

        val prevSnapshots = input.previousProfile?.historicalSnapshots.orEmpty()
        val updatedSnapshots = appendSnapshotIfMeaningful(
            prevSnapshots = prevSnapshots,
            revision = nextRevision,
            nowUtcMs = now,
            featurePrefs = featurePrefs,
            activeAnimeCount = stats.supportingAnimeCount,
            activeEvidenceCount = activeEvidenceCount,
        )

        return TasteFusionProfile(
            profileId = input.previousProfile?.profileId ?: TasteFusionSchema.DEFAULT_PROFILE_ID,
            schemaVersion = TasteFusionSchema.CURRENT_VERSION,
            algorithmVersion = TasteFusionSchema.ALGORITHM_VERSION,
            taxonomyVersion = TasteFusionSchema.TAXONOMY_VERSION,
            profileRevision = nextRevision,
            generatedAtUtcMs = now,
            lastMeaningfulUpdateUtcMs = lastMeaningfulUpdate,
            explicitPreferences = effectiveExplicit,
            featurePreferences = featurePrefs,
            conditionalPreferences = conditionalPrefs,
            characterPreferences = characterPrefs,
            archetypePreferences = archetypePrefs,
            animePreferences = animePrefs,
            playbackPreferences = playbackPrefs,
            unknownFeatureIds = unknownFeatures,
            stats = stats,
            historicalSnapshots = updatedSnapshots,
            horizonConfig = config,
            isColdStart = isColdStart,
            coldStartLegacyUsed = useLegacyFallback,
        )
    }

    fun toSyncEnvelope(profile: TasteFusionProfile): TasteFusionSyncEnvelope {
        val posGenres = mutableMapOf<String, Double>()
        val negGenres = mutableMapOf<String, Double>()
        val formats = mutableMapOf<String, Double>()
        for ((fid, fp) in profile.featurePreferences) {
            if (fp.dimension == TaxonomyDimension.GENRE) {
                val key = fp.displayName.lowercase()
                if (fp.affinity > 0.05f) {
                    posGenres[key] = fp.affinity * fp.confidence * 5.0
                } else if (fp.affinity < -0.05f) {
                    negGenres[key] = -fp.affinity * fp.confidence * 5.0
                }
            } else if (fp.dimension == TaxonomyDimension.FORMAT_STRUCTURE && fp.affinity > 0.05f) {
                formats[fp.displayName.lowercase()] = fp.affinity * fp.confidence * 5.0
            }
        }
        return TasteFusionSyncEnvelope(
            syncSchemaVersion = 2,
            profileRevision = profile.profileRevision,
            algorithmVersion = profile.algorithmVersion,
            taxonomyVersion = profile.taxonomyVersion,
            updatedAtUtcMs = profile.lastMeaningfulUpdateUtcMs,
            explicitPreferences = profile.explicitPreferences,
            compressedFeatureAffinities = profile.featurePreferences.mapValues { it.value.affinity },
            compressedLongTermAffinities = profile.featurePreferences.mapValues { it.value.longTermAffinity },
            compressedConfidence = profile.featurePreferences.mapValues { it.value.confidence },
            legacyPositiveGenres = posGenres,
            legacyNegativeGenres = negGenres,
            legacyFormats = formats,
        )
    }

    private fun mergeExplicitAndCorrections(
        base: ExplicitTastePreferences,
        corrections: List<PreferenceCorrectionRecord>,
        evidences: List<PreferenceEvidence>,
    ): ExplicitTastePreferences {
        val prefFeatures = base.preferredFeatureIds.toMutableSet()
        val disFeatures = base.dislikedFeatureIds.toMutableSet()
        val prefChars = base.preferredCharacterIds.toMutableSet()
        val disChars = base.dislikedCharacterIds.toMutableSet()
        val rejectedMap = base.rejectedInferredFeatures.toMutableMap()
        var latestTs = base.updatedAtUtcMs

        val evById = evidences.associateBy { it.evidenceId }
        val activeEvByFeature = evidences
            .filter { it.contentFeatureId != null }
            .groupBy { it.contentFeatureId!! }

        for (corr in corrections.filter { it.isActive }.sortedBy { it.createdAtUtcMs }) {
            latestTs = maxOf(latestTs, corr.createdAtUtcMs)
            when (corr.kind) {
                PreferenceCorrectionKind.LIKED_FEATURE_OR_CHARACTER -> {
                    corr.contentFeatureId?.let {
                        prefFeatures.add(it)
                        disFeatures.remove(it)
                        rejectedMap.remove(it)
                    }
                    corr.characterId?.let {
                        prefChars.add(it)
                        disChars.remove(it)
                    }
                }
                PreferenceCorrectionKind.DISLIKED_FEATURE_OR_CHARACTER -> {
                    corr.contentFeatureId?.let {
                        disFeatures.add(it)
                        prefFeatures.remove(it)
                    }
                    corr.characterId?.let {
                        disChars.add(it)
                        prefChars.remove(it)
                    }
                }
                PreferenceCorrectionKind.INFERRED_PREFERENCE_INCORRECT,
                PreferenceCorrectionKind.REPLAYED_FOR_DIFFERENT_REASON,
                -> {
                    val fid = corr.contentFeatureId ?: corr.targetEvidenceId?.let { evById[it]?.contentFeatureId }
                    if (fid != null) {
                        val existing = rejectedMap[fid]
                        val evIds = buildSet {
                            existing?.rejectedEvidenceIds?.let(::addAll)
                            corr.targetEvidenceId?.let(::add)
                            activeEvByFeature[fid]?.filter { it.latestObservedUtcMs <= corr.createdAtUtcMs }
                                ?.forEach { add(it.evidenceId) }
                        }
                        rejectedMap[fid] = RejectedInferenceWatermark(
                            targetId = fid,
                            rejectedAtUtcMs = maxOf(existing?.rejectedAtUtcMs ?: 0L, corr.createdAtUtcMs),
                            rejectedEvidenceIds = evIds,
                        )
                    }
                }
                else -> Unit
            }
        }

        return base.copy(
            preferredFeatureIds = prefFeatures,
            dislikedFeatureIds = disFeatures,
            preferredCharacterIds = prefChars,
            dislikedCharacterIds = disChars,
            rejectedInferredFeatures = rejectedMap,
            updatedAtUtcMs = latestTs,
        )
    }

    private fun filterRejectedUnits(
        units: List<NormalizedEvidenceUnit>,
        rejected: Map<String, RejectedInferenceWatermark>,
    ): List<NormalizedEvidenceUnit> {
        if (rejected.isEmpty()) return units
        return units.filter { unit ->
            val wm = rejected[unit.featureId] ?: return@filter true
            // Suppress pre-rejection or known rejected evidence; admit only genuinely newer independent evidence
            unit.evidenceId !in wm.rejectedEvidenceIds && unit.latestObservedUtcMs > wm.rejectedAtUtcMs
        }
    }

    private fun buildFeaturePreferences(
        aggregates: List<AnimeFeatureAggregate>,
        allUnits: List<NormalizedEvidenceUnit>,
        explicit: ExplicitTastePreferences,
        corrections: List<PreferenceCorrectionRecord>,
        legacyCompatibility: LegacyTasteCompatibilityInput?,
        temporalModel: TemporalPreferenceModel,
        normalizer: EvidenceQualityAndIndependenceNormalizer,
        config: TemporalHorizonConfig,
        nowUtcMs: Long,
    ): Map<String, FeaturePreference> {
        val aggsByFeature = aggregates.groupBy { it.featureId }
        val unitsByFeature = allUnits.groupBy { it.featureId }

        val allFeatureIds = buildSet {
            addAll(aggsByFeature.keys)
            addAll(explicit.preferredFeatureIds)
            addAll(explicit.dislikedFeatureIds)
            addAll(explicit.hardExcludedFeatureIds)
            addAll(explicit.preferredCharacterArchetypes)
            addAll(explicit.dislikedCharacterArchetypes)
            addAll(explicit.rejectedInferredFeatures.keys)
        }.toMutableSet()

        // Cold-start legacy genre/format fallback if genuine history is absent
        val legacyMassByFeature = mutableMapOf<String, Pair<Double, Double>>()
        if (legacyCompatibility != null) {
            legacyCompatibility.positiveGenreWeights.forEach { (genre, w) ->
                val fid = ContentTaxonomyRegistry.resolveTag(genre)?.id ?: return@forEach
                if (w > 0.0) {
                    allFeatureIds.add(fid)
                    val cur = legacyMassByFeature[fid] ?: (0.0 to 0.0)
                    legacyMassByFeature[fid] = (cur.first + (w / 10.0).coerceIn(0.1, 0.55)) to cur.second
                }
            }
            legacyCompatibility.negativeGenreWeights.forEach { (genre, w) ->
                val fid = ContentTaxonomyRegistry.resolveTag(genre)?.id ?: return@forEach
                if (w > 0.0) {
                    allFeatureIds.add(fid)
                    val cur = legacyMassByFeature[fid] ?: (0.0 to 0.0)
                    legacyMassByFeature[fid] = cur.first to (cur.second + (w / 10.0).coerceIn(0.1, 0.55))
                }
            }
            legacyCompatibility.preferredFormats.forEach { (fmt, w) ->
                val fid = ContentTaxonomyRegistry.resolveTag(fmt)?.id ?: return@forEach
                if (w > 0.0) {
                    allFeatureIds.add(fid)
                    val cur = legacyMassByFeature[fid] ?: (0.0 to 0.0)
                    legacyMassByFeature[fid] = (cur.first + (w / 10.0).coerceIn(0.1, 0.45)) to cur.second
                }
            }
        }

        val out = linkedMapOf<String, FeaturePreference>()
        for (fid in allFeatureIds) {
            val tax = ContentTaxonomyRegistry.getById(fid)
            val displayName = tax?.displayName ?: fid
            val dimension = tax?.dimension ?: TaxonomyDimension.NARRATIVE_THEME
            val isSpoiler = tax?.isSpoilerSensitive == true

            val featureAggs = aggsByFeature[fid].orEmpty()
            val rawUnits = unitsByFeature[fid].orEmpty()
            val rejectionWm = explicit.rejectedInferredFeatures[fid]

            var posMass = 0.0
            var negMass = 0.0
            var ambMass = 0.0
            var longPosMass = 0.0
            var longNegMass = 0.0
            var recentPosMass = 0.0
            var recentNegMass = 0.0
            var effIndepTotal = 0.0

            val distinctAnimeSet = mutableSetOf<String>()
            var epOrSceneCount = 0
            var latestTs = 0L
            var hasExplicitEvidence = false
            var hasAnyInferred = false

            for (agg in featureAggs) {
                val tw = temporalModel.computeWeights(agg.latestObservedUtcMs, nowUtcMs, agg.hasExplicit)
                distinctAnimeSet.add(agg.canonicalAnimeKey)
                epOrSceneCount += agg.distinctEpisodeOrSceneCount
                latestTs = maxOf(latestTs, agg.latestObservedUtcMs)
                if (agg.hasExplicit) hasExplicitEvidence = true
                if (agg.units.isNotEmpty() || agg.effectiveMass > 0.0) hasAnyInferred = true

                when (agg.direction) {
                    EvidenceDirection.POSITIVE -> {
                        posMass += agg.effectiveMass * tw.longTermWeight
                        longPosMass += agg.effectiveMass * tw.longTermWeight
                        recentPosMass += agg.effectiveMass * tw.recentWeight
                        effIndepTotal += agg.effectiveIndependentCount
                    }
                    EvidenceDirection.NEGATIVE -> {
                        negMass += agg.effectiveMass * tw.longTermWeight
                        longNegMass += agg.effectiveMass * tw.longTermWeight
                        recentNegMass += agg.effectiveMass * tw.recentWeight
                        effIndepTotal += agg.effectiveIndependentCount
                    }
                    EvidenceDirection.AMBIGUOUS -> {
                        ambMass += agg.effectiveMass * 0.5
                        effIndepTotal += agg.effectiveIndependentCount * 0.4
                    }
                    else -> Unit
                }
            }

            // Apply legacy fallback only when no direct evidence exists for this feature
            val legacyPair = legacyMassByFeature[fid]
            var usedLegacyOnly = false
            if (featureAggs.isEmpty() && legacyPair != null) {
                posMass += legacyPair.first
                negMass += legacyPair.second
                longPosMass += legacyPair.first
                longNegMass += legacyPair.second
                effIndepTotal += 0.45
                usedLegacyOnly = true
            }

            // If user previously rejected this inference, require >= 2 genuinely NEW distinct anime before inferring
            // again
            if (rejectionWm != null && distinctAnimeSet.size < 2 && explicit.polarityForFeature(fid) == null) {
                posMass = 0.0
                negMass = 0.0
                longPosMass = 0.0
                longNegMass = 0.0
                recentPosMass = 0.0
                recentNegMass = 0.0
                effIndepTotal = 0.0
            }

            val prior = config.regularizationPriorWeight
            val inferredAffinity = if (posMass + negMass > 0.0) {
                ((posMass - negMass) / (posMass + negMass + prior)).toFloat().coerceIn(-1f, 1f)
            } else {
                0f
            }
            val longTermAffinity = if (longPosMass + longNegMass > 0.0) {
                ((longPosMass - longNegMass) / (longPosMass + longNegMass + prior)).toFloat().coerceIn(-1f, 1f)
            } else {
                0f
            }
            val recentAffinity = if (recentPosMass + recentNegMass > 0.0) {
                ((recentPosMass - recentNegMass) / (recentPosMass + recentNegMass + prior)).toFloat().coerceIn(-1f, 1f)
            } else {
                0f
            }

            // Explicit polarity & disagreement detection
            val explicitPolarity = when {
                fid in explicit.hardExcludedFeatureIds -> ExplicitPreferencePolarity.HARD_EXCLUDED
                fid in explicit.dislikedFeatureIds || fid in explicit.dislikedCharacterArchetypes ->
                    ExplicitPreferencePolarity.DISLIKED
                fid in explicit.preferredFeatureIds || fid in explicit.preferredCharacterArchetypes ->
                    ExplicitPreferencePolarity.PREFERRED
                else -> null
            }

            val hasExplicitDisagreement = when (explicitPolarity) {
                ExplicitPreferencePolarity.HARD_EXCLUDED,
                ExplicitPreferencePolarity.DISLIKED,
                -> inferredAffinity > 0.15f && effIndepTotal >= 0.8
                ExplicitPreferencePolarity.PREFERRED -> inferredAffinity < -0.15f && effIndepTotal >= 0.8
                null -> rejectionWm != null && distinctAnimeSet.isNotEmpty()
            }

            val baseContradiction = if (posMass + negMass + ambMass > 0.0) {
                ((2.0 * min(posMass, negMass) + ambMass) / (posMass + negMass + ambMass + 1e-6))
                    .toFloat()
                    .coerceIn(0f, 1f)
            } else {
                0f
            }
            val temporalDivergence = if (abs(recentAffinity - longTermAffinity) >= 0.30f &&
                (recentPosMass + recentNegMass) >= 0.5 &&
                (longPosMass + longNegMass) >= 0.5
            ) {
                0.20f
            } else {
                0f
            }
            val disagreementBoost = if (hasExplicitDisagreement) 0.35f else 0f
            val contradictionLevel = maxOf(baseContradiction, temporalDivergence, disagreementBoost).coerceIn(0f, 1f)

            val qualitySummary = if (rawUnits.isNotEmpty()) {
                normalizer.summarizeQuality(rawUnits)
            } else {
                EvidenceQualitySummary(
                    meanBehaviouralCompleteness = if (usedLegacyOnly) 0.50f else 1.0f,
                    meanContentConfidence = if (usedLegacyOnly) 0.55f else 0.75f,
                    meanAlignmentConfidence = 1.0f,
                    legacyOnlyFraction = if (usedLegacyOnly) 1.0f else 0f,
                )
            }

            // Confidence estimation (strictly separate from affinity!)
            val rawConfidence = computeHeuristicConfidence(
                effectiveIndependentCount = effIndepTotal,
                distinctAnimeCount = distinctAnimeSet.size,
                qualitySummary = qualitySummary,
                contradictionLevel = contradictionLevel,
                isConfirmed = fid in explicit.confirmedInferredFeatureIds || hasExplicitEvidence,
                hasExplicitPolarity = explicitPolarity != null,
                usedLegacyOnly = usedLegacyOnly,
            )
            val longTermConfidence = computeHeuristicConfidence(
                effectiveIndependentCount = effIndepTotal,
                distinctAnimeCount = distinctAnimeSet.size,
                qualitySummary = qualitySummary,
                contradictionLevel = contradictionLevel,
                isConfirmed = fid in explicit.confirmedInferredFeatureIds || hasExplicitEvidence,
                hasExplicitPolarity = explicitPolarity != null,
                usedLegacyOnly = usedLegacyOnly,
            )
            val recentEffCount = if (recentPosMass + recentNegMass > 0.0) {
                (effIndepTotal * ((recentPosMass + recentNegMass) / (posMass + negMass + 1e-6))).coerceAtLeast(0.0)
            } else {
                0.0
            }
            val recentConfidence = if (recentEffCount > 0.0) {
                computeHeuristicConfidence(
                    effectiveIndependentCount = recentEffCount,
                    distinctAnimeCount = distinctAnimeSet.size,
                    qualitySummary = qualitySummary,
                    contradictionLevel = contradictionLevel,
                    isConfirmed = false,
                    hasExplicitPolarity = explicitPolarity != null,
                    usedLegacyOnly = usedLegacyOnly,
                )
            } else {
                0f
            }

            val finalAffinity = when (explicitPolarity) {
                ExplicitPreferencePolarity.HARD_EXCLUDED -> -1.0f
                ExplicitPreferencePolarity.DISLIKED -> minOf(-0.65f, inferredAffinity)
                ExplicitPreferencePolarity.PREFERRED -> maxOf(0.65f, inferredAffinity)
                null -> inferredAffinity
            }.coerceIn(-1f, 1f)

            val finalLongTerm = when (explicitPolarity) {
                ExplicitPreferencePolarity.HARD_EXCLUDED -> -1.0f
                ExplicitPreferencePolarity.DISLIKED -> minOf(-0.65f, longTermAffinity)
                ExplicitPreferencePolarity.PREFERRED -> maxOf(0.65f, longTermAffinity)
                null -> longTermAffinity
            }.coerceIn(-1f, 1f)

            val status = classifyPreferenceStatus(
                affinity = finalAffinity,
                confidence = rawConfidence,
                contradictionLevel = contradictionLevel,
                explicitPolarity = explicitPolarity,
                effIndepCount = effIndepTotal,
            )

            val confCategory = when {
                explicitPolarity != null -> ConfidenceCategory.EXPLICIT_CONFIRMED
                rawConfidence >= 0.72f -> ConfidenceCategory.HIGH
                rawConfidence >= 0.45f -> ConfidenceCategory.MODERATE
                rawConfidence >= 0.20f -> ConfidenceCategory.LOW
                else -> ConfidenceCategory.INSUFFICIENT
            }

            val corrStatus = when {
                fid in explicit.confirmedInferredFeatureIds -> CorrectionStatus.USER_CONFIRMED
                rejectionWm != null -> CorrectionStatus.USER_REJECTED
                corrections.any { it.isActive && it.contentFeatureId == fid } -> CorrectionStatus.USER_CORRECTED
                else -> CorrectionStatus.NONE
            }

            val originKind = when {
                explicitPolarity != null && hasAnyInferred -> FeatureOriginKind.HYBRID
                explicitPolarity != null -> FeatureOriginKind.EXPLICIT
                else -> FeatureOriginKind.INFERRED
            }

            val finalUpdateTs = maxOf(
                latestTs,
                if (explicitPolarity != null) explicit.updatedAtUtcMs else 0L,
                rejectionWm?.rejectedAtUtcMs ?: 0L,
            )

            val explanation = buildFeatureExplanation(
                featureId = fid,
                displayName = displayName,
                status = status,
                explicitPolarity = explicitPolarity,
                hasExplicitDisagreement = hasExplicitDisagreement,
                contradictionLevel = contradictionLevel,
                longTermAffinity = finalLongTerm,
                recentAffinity = recentAffinity,
                recentConfidence = recentConfidence,
                longTermConfidence = longTermConfidence,
                distinctAnime = distinctAnimeSet.sorted(),
                rawUnits = rawUnits,
                qualitySummary = qualitySummary,
                rejectionWm = rejectionWm,
                usedLegacyOnly = usedLegacyOnly,
                temporalModel = temporalModel,
                latestUpdateUtcMs = finalUpdateTs,
                isSpoiler = isSpoiler,
            )

            out[fid] = FeaturePreference(
                featureId = fid,
                dimension = dimension,
                displayName = displayName,
                status = status,
                originKind = originKind,
                affinity = finalAffinity,
                confidence = rawConfidence,
                confidenceCategory = confCategory,
                positiveEvidenceMass = posMass.toFloat(),
                negativeEvidenceMass = negMass.toFloat(),
                effectiveIndependentEvidenceCount = effIndepTotal.toFloat(),
                distinctAnimeCount = distinctAnimeSet.size,
                distinctEpisodeOrSceneCount = epOrSceneCount,
                latestObservedUtcMs = latestTs,
                longTermAffinity = finalLongTerm,
                longTermConfidence = longTermConfidence,
                recentAffinity = recentAffinity,
                recentConfidence = recentConfidence,
                contradictionLevel = contradictionLevel,
                evidenceQualitySummary = qualitySummary,
                correctionStatus = corrStatus,
                explicitPolarity = explicitPolarity,
                hasExplicitDisagreement = hasExplicitDisagreement,
                relevantEvidenceIds = rawUnits.map { it.evidenceId }.distinct().take(16),
                isSpoilerSensitive = isSpoiler,
                explanation = explanation,
            )
        }
        return out
    }

    private fun computeHeuristicConfidence(
        effectiveIndependentCount: Double,
        distinctAnimeCount: Int,
        qualitySummary: EvidenceQualitySummary,
        contradictionLevel: Float,
        isConfirmed: Boolean,
        hasExplicitPolarity: Boolean,
        usedLegacyOnly: Boolean,
    ): Float {
        if (hasExplicitPolarity) return 0.96f
        if (effectiveIndependentCount <= 0.0 && !usedLegacyOnly) return 0f

        val sampleFactor = (1.0 - exp(-effectiveIndependentCount / 2.8)).toFloat()
        val diversityFactor = when {
            distinctAnimeCount >= 4 -> 1.0f
            distinctAnimeCount == 3 -> 0.90f
            distinctAnimeCount == 2 -> 0.78f
            distinctAnimeCount == 1 -> 0.56f
            else -> 0.35f
        }
        val qualityFactor = (
            qualitySummary.meanBehaviouralCompleteness *
                0.45f +
                qualitySummary.meanContentConfidence *
                0.35f +
                qualitySummary.meanAlignmentConfidence *
                0.20f
            ).coerceIn(0.25f, 1.0f)

        val contradictionPenalty = (1.0f - 0.55f * contradictionLevel).coerceIn(0.25f, 1.0f)
        val legacyCap = if (usedLegacyOnly) 0.35f else 0.92f
        val confirmBoost = if (isConfirmed) 1.15f else 1.0f

        val raw = sampleFactor * diversityFactor * qualityFactor * contradictionPenalty * confirmBoost
        return raw.coerceIn(0f, if (isConfirmed) 0.96f else legacyCap)
    }

    private fun classifyPreferenceStatus(
        affinity: Float,
        confidence: Float,
        contradictionLevel: Float,
        explicitPolarity: ExplicitPreferencePolarity?,
        effIndepCount: Double,
    ): PreferenceStatus {
        if (explicitPolarity != null) return PreferenceStatus.EXPLICIT
        if (effIndepCount < 0.20 && abs(affinity) < 0.05f) return PreferenceStatus.UNKNOWN
        if (contradictionLevel >= 0.45f) return PreferenceStatus.CONFLICTED
        return when {
            affinity >= 0.38f && confidence >= 0.45f -> PreferenceStatus.STRONG_POSITIVE
            affinity >= 0.08f -> PreferenceStatus.WEAK_POSITIVE
            affinity <= -0.38f && confidence >= 0.45f -> PreferenceStatus.STRONG_NEGATIVE
            affinity <= -0.08f -> PreferenceStatus.WEAK_NEGATIVE
            else -> PreferenceStatus.UNKNOWN
        }
    }

    private fun buildFeatureExplanation(
        featureId: String,
        displayName: String,
        status: PreferenceStatus,
        explicitPolarity: ExplicitPreferencePolarity?,
        hasExplicitDisagreement: Boolean,
        contradictionLevel: Float,
        longTermAffinity: Float,
        recentAffinity: Float,
        recentConfidence: Float,
        longTermConfidence: Float,
        distinctAnime: List<String>,
        rawUnits: List<NormalizedEvidenceUnit>,
        qualitySummary: EvidenceQualitySummary,
        rejectionWm: RejectedInferenceWatermark?,
        usedLegacyOnly: Boolean,
        temporalModel: TemporalPreferenceModel,
        latestUpdateUtcMs: Long,
        isSpoiler: Boolean,
    ): TastePreferenceExplanation {
        val emerging = temporalModel.isRecentlyEmerging(
            longTermAffinity = longTermAffinity,
            recentAffinity = recentAffinity,
            recentConfidence = recentConfidence,
            longTermConfidence = longTermConfidence,
        )

        val summary = when {
            explicitPolarity == ExplicitPreferencePolarity.HARD_EXCLUDED ->
                "$displayName is explicitly excluded and will not be overridden by inferred behaviour."
            explicitPolarity != null && hasExplicitDisagreement ->
                "$displayName is explicitly marked ${explicitPolarity.name.lowercase()}, though behavioural signals " +
                    "point the opposite way."
            explicitPolarity == ExplicitPreferencePolarity.PREFERRED ->
                "$displayName is explicitly preferred by user setting or feedback."
            explicitPolarity == ExplicitPreferencePolarity.DISLIKED ->
                "$displayName is explicitly disliked by user setting or feedback."
            rejectionWm != null && distinctAnime.size < 2 ->
                "Previously inferred preference for $displayName was rejected by the user and remains suppressed."
            status == PreferenceStatus.CONFLICTED ->
                "Evidence for $displayName is contradictory across ${distinctAnime.size} anime and does not support " +
                    "a single conclusion."
            emerging ->
                "Recent interest in $displayName has strengthened relative to the historical profile."
            usedLegacyOnly ->
                "Conservative initial estimate for $displayName derived from legacy profile data."
            status == PreferenceStatus.STRONG_POSITIVE ->
                "Supported by consistent positive signals across ${distinctAnime.size} distinct anime."
            status == PreferenceStatus.WEAK_POSITIVE ->
                "Tentative positive interest in $displayName observed across ${distinctAnime.size} anime."
            status == PreferenceStatus.STRONG_NEGATIVE ->
                "Consistent negative engagement or feedback observed for $displayName across ${distinctAnime.size} " +
                    "anime."
            status == PreferenceStatus.WEAK_NEGATIVE ->
                "Conservative negative signal observed for $displayName across ${distinctAnime.size} anime."
            else ->
                "Insufficient reliable evidence to establish a preference for $displayName."
        }

        val supportingObs = rawUnits
            .filter { it.direction == EvidenceDirection.POSITIVE || it.direction == EvidenceDirection.NEGATIVE }
            .sortedByDescending { it.qualityAdjustedWeight }
            .take(4)
            .map { it.summary }

        val contradictoryObs = buildList {
            if (contradictionLevel >= 0.30f) {
                add(
                    "Both positive and negative signals were observed " +
                        "(contradiction=${"%.2f".format(contradictionLevel)}).",
                )
            }
            if (hasExplicitDisagreement) {
                add("Explicit preference disagrees with inferred behavioural trend.")
            }
        }

        val limitations = buildList {
            if (usedLegacyOnly) add("Derived from legacy/imported profile without detailed playback timelines.")
            if (qualitySummary.confoundedFraction > 0.25f) add("Some underlying sessions had technical confounders.")
            if (rawUnits.none { it.granularity == EvidenceGranularity.SCENE }) {
                add("Scene-level annotation coverage is missing or unavailable.")
            }
            if (rejectionWm != null) {
                add(
                    "User rejected prior inference at ${rejectionWm.rejectedAtUtcMs}; unchanged evidence stays " +
                        "suppressed.",
                )
            }
        }

        return TastePreferenceExplanation(
            featureId = featureId,
            contentLevel =
            if (rawUnits.any { it.granularity == EvidenceGranularity.SCENE }) {
                ContentLevel.SCENE
            } else {
                ContentLevel
                    .ANIME
            },
            summary = summary,
            supportingObservations = supportingObs,
            distinctSupportingAnime = distinctAnime,
            contradictoryObservations = contradictoryObs,
            limitations = limitations,
            isExplicit = explicitPolarity != null,
            hasExplicitInferredDisagreement = hasExplicitDisagreement,
            lastMeaningfulUpdateUtcMs = latestUpdateUtcMs,
            containsSpoilers = isSpoiler,
        )
    }

    private fun buildCharacterPreferences(
        evidences: List<PreferenceEvidence>,
        explicit: ExplicitTastePreferences,
        corrections: List<PreferenceCorrectionRecord>,
        contentByAnime: Map<String, HierarchicalAnimeContent>,
        temporalModel: TemporalPreferenceModel,
        config: TemporalHorizonConfig,
        includeSpoilers: Boolean,
        nowUtcMs: Long,
    ): Map<String, CharacterPreference> {
        val charEvidences = evidences.filter {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE &&
                it.characterId != null &&
                (includeSpoilers || !it.isSpoilerSensitive) &&
                (it.direction == EvidenceDirection.POSITIVE || it.direction == EvidenceDirection.NEGATIVE)
        }

        val charProfilesById = contentByAnime.values
            .flatMap { it.characters }
            .associateBy { it.characterId }

        val allCharIds = (
            charEvidences.mapNotNull { it.characterId } +
                explicit.preferredCharacterIds +
                explicit.dislikedCharacterIds
            ).distinct()

        val out = linkedMapOf<String, CharacterPreference>()
        for (cid in allCharIds) {
            val evs = charEvidences.filter { it.characterId == cid }
            val profile = charProfilesById[cid]
            val animeKey = evs.firstOrNull()?.canonicalAnimeKey
                ?: profile?.canonicalAnimeKey
                ?: corrections.firstOrNull { it.characterId == cid }?.canonicalAnimeKey
                ?: "unknown"

            var pos = 0.0
            var neg = 0.0
            var latestTs = 0L
            for (ev in evs.distinctBy { it.dedupGroupId }) {
                val tw = temporalModel.computeWeights(ev.latestObservedUtcMs, nowUtcMs, ev.isExplicit)
                val w = ev.magnitude * ev.confidence * tw.longTermWeight * (if (ev.isExplicit) 1.35 else 1.0)
                if (ev.direction == EvidenceDirection.POSITIVE) pos += w else neg += w
                latestTs = maxOf(latestTs, ev.latestObservedUtcMs)
            }

            val isExpLike = cid in explicit.preferredCharacterIds
            val isExpDislike = cid in explicit.dislikedCharacterIds
            val isExplicit = isExpLike || isExpDislike || evs.any { it.isExplicit }

            val inferredAff = if (pos + neg > 0.0) {
                ((pos - neg) / (pos + neg + 1.5)).toFloat().coerceIn(-1f, 1f)
            } else {
                0f
            }
            val finalAff = when {
                isExpLike -> maxOf(0.75f, inferredAff)
                isExpDislike -> minOf(-0.75f, inferredAff)
                else -> inferredAff
            }.coerceIn(-1f, 1f)

            val contradiction = if (pos > 0.0 && neg > 0.0) {
                (2.0 * min(pos, neg) / (pos + neg + 1e-6)).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }

            val conf = when {
                isExpLike || isExpDislike -> 0.95f
                evs.isNotEmpty() -> (1.0 - exp(-(pos + neg) / 1.8)).toFloat().coerceIn(0.15f, 0.85f)
                else -> 0f
            }

            val status = when {
                isExpLike || isExpDislike -> PreferenceStatus.EXPLICIT
                contradiction >= 0.45f -> PreferenceStatus.CONFLICTED
                finalAff >= 0.30f && conf >= 0.45f -> PreferenceStatus.STRONG_POSITIVE
                finalAff >= 0.08f -> PreferenceStatus.WEAK_POSITIVE
                finalAff <= -0.30f && conf >= 0.45f -> PreferenceStatus.STRONG_NEGATIVE
                finalAff <= -0.08f -> PreferenceStatus.WEAK_NEGATIVE
                else -> PreferenceStatus.UNKNOWN
            }

            val confCat = when {
                isExplicit -> ConfidenceCategory.EXPLICIT_CONFIRMED
                conf >= 0.70f -> ConfidenceCategory.HIGH
                conf >= 0.45f -> ConfidenceCategory.MODERATE
                conf >= 0.20f -> ConfidenceCategory.LOW
                else -> ConfidenceCategory.INSUFFICIENT
            }

            val charName = profile?.name ?: cid
            out[cid] = CharacterPreference(
                characterId = cid,
                canonicalAnimeKey = animeKey,
                characterName = charName,
                role = profile?.role ?: CharacterRole.UNKNOWN,
                archetypes = profile?.archetypes.orEmpty(),
                status = status,
                affinity = finalAff,
                confidence = conf,
                confidenceCategory = confCat,
                positiveEvidenceMass = pos.toFloat(),
                negativeEvidenceMass = neg.toFloat(),
                contradictionLevel = contradiction,
                isExplicit = isExplicit,
                correctionStatus = if (isExpLike ||
                    isExpDislike
                ) {
                    CorrectionStatus.USER_CORRECTED
                } else {
                    CorrectionStatus.NONE
                },
                latestObservedUtcMs = maxOf(latestTs, if (isExplicit) explicit.updatedAtUtcMs else 0L),
                relevantEvidenceIds = evs.map { it.evidenceId }.take(8),
                explanation = TastePreferenceExplanation(
                    featureId = cid,
                    contentLevel = ContentLevel.CHARACTER,
                    summary = if (isExpLike || isExpDislike) {
                        "Explicit user preference recorded for character $charName."
                    } else {
                        "Character-specific engagement observed for $charName independently of overall anime rating."
                    },
                    supportingObservations = evs.take(3).map { it.explanation.summary },
                    distinctSupportingAnime = listOf(animeKey),
                    limitations = listOf("Character preference does not imply affinity for every character trait."),
                    isExplicit = isExplicit,
                    lastMeaningfulUpdateUtcMs = latestTs,
                    containsSpoilers = profile?.isSpoilerSensitive == true,
                ),
            )
        }
        return out
    }

    private fun buildAnimePreferences(
        evidences: List<PreferenceEvidence>,
        explicit: ExplicitTastePreferences,
        characterPrefs: Map<String, CharacterPreference>,
        temporalModel: TemporalPreferenceModel,
        config: TemporalHorizonConfig,
        nowUtcMs: Long,
    ): Map<String, AnimePreferenceSummary> {
        val active = evidences.filter {
            it.lifecycleState == EvidenceLifecycleState.ACTIVE &&
                it.granularity != EvidenceGranularity.PLAYBACK_SOURCE &&
                it.granularity != EvidenceGranularity.FEATURE_COMBINATION
        }
        val byAnime = active.groupBy { it.canonicalAnimeKey }
        val allKeys = (
            byAnime.keys +
                explicit.favoriteAnimeKeys +
                explicit.notInterestedAnimeKeys +
                explicit.explicitAnimeRatings.keys +
                explicit.explicitAnimeReactions.keys
            ).distinct()

        val out = linkedMapOf<String, AnimePreferenceSummary>()
        for (animeKey in allKeys) {
            val evs = byAnime[animeKey].orEmpty()
            val animeLevelEvs = evs.filter {
                it.granularity == EvidenceGranularity.ANIME ||
                    it.granularity == EvidenceGranularity.EPISODE
            }
            val sceneLevelEvs = evs.filter { it.granularity == EvidenceGranularity.SCENE }

            var pos = 0.0
            var neg = 0.0
            var longPos = 0.0
            var longNeg = 0.0
            var recentPos = 0.0
            var recentNeg = 0.0
            var latestTs = 0L

            for (ev in animeLevelEvs.distinctBy { it.dedupGroupId }) {
                if (ev.direction != EvidenceDirection.POSITIVE && ev.direction != EvidenceDirection.NEGATIVE) continue
                val tw = temporalModel.computeWeights(ev.latestObservedUtcMs, nowUtcMs, ev.isExplicit)
                val w = ev.magnitude * ev.confidence * (if (ev.isExplicit) 1.4 else 1.0)
                if (ev.direction == EvidenceDirection.POSITIVE) {
                    pos += w * tw.longTermWeight
                    longPos += w * tw.longTermWeight
                    recentPos += w * tw.recentWeight
                } else {
                    neg += w * tw.longTermWeight
                    longNeg += w * tw.longTermWeight
                    recentNeg += w * tw.recentWeight
                }
                latestTs = maxOf(latestTs, ev.latestObservedUtcMs)
            }

            val isFav = animeKey in explicit.favoriteAnimeKeys
            val isNotInterested = animeKey in explicit.notInterestedAnimeKeys
            val rating = explicit.explicitAnimeRatings[animeKey]
            val reaction = explicit.explicitAnimeReactions[animeKey]
            val expLiked = isFav || reaction == "LIKE" || (rating != null && rating >= 0.70)
            val expDisliked = isNotInterested || reaction == "DISLIKE" || (rating != null && rating <= 0.40)

            if (expLiked && pos < 0.8) pos += 0.95
            if (expDisliked && neg < 0.8) neg += 0.95

            val aff = if (pos + neg > 0.0) ((pos - neg) / (pos + neg + 1.2)).toFloat().coerceIn(-1f, 1f) else 0f
            val longAff =
                if (longPos + longNeg > 0.0) {
                    ((longPos - longNeg) / (longPos + longNeg + 1.2)).toFloat().coerceIn(
                        -1f,
                        1f,
                    )
                } else {
                    0f
                }
            val recAff =
                if (recentPos + recentNeg > 0.0) {
                    ((recentPos - recentNeg) / (recentPos + recentNeg + 1.2)).toFloat()
                        .coerceIn(-1f, 1f)
                } else {
                    0f
                }

            val hasSceneConflict = (aff > 0.15f && sceneLevelEvs.any { it.direction == EvidenceDirection.NEGATIVE }) ||
                (aff < -0.15f && sceneLevelEvs.any { it.direction == EvidenceDirection.POSITIVE })
            val animeChars = characterPrefs.values.filter { it.canonicalAnimeKey == animeKey }
            val hasCharConflict = (aff > 0.15f && animeChars.any { it.affinity < -0.15f }) ||
                (aff < -0.15f && animeChars.any { it.affinity > 0.15f })

            val baseContradiction = if (pos > 0.0 && neg > 0.0) {
                (2.0 * min(pos, neg) / (pos + neg + 1e-6)).toFloat().coerceIn(0f, 1f)
            } else {
                0f
            }
            val contradiction = maxOf(
                baseContradiction,
                if (hasSceneConflict || hasCharConflict) 0.35f else 0f,
                if (expLiked && expDisliked) 0.85f else 0f,
            ).coerceIn(0f, 1f)

            val conf = when {
                expLiked || expDisliked -> 0.95f
                animeLevelEvs.isNotEmpty() -> (1.0 - exp(-(pos + neg) / 1.5)).toFloat().coerceIn(0.15f, 0.90f)
                else -> 0f
            }

            val status = when {
                expLiked && expDisliked -> PreferenceStatus.CONFLICTED
                expLiked || expDisliked -> PreferenceStatus.EXPLICIT
                contradiction >= 0.45f -> PreferenceStatus.CONFLICTED
                aff >= 0.35f && conf >= 0.45f -> PreferenceStatus.STRONG_POSITIVE
                aff >= 0.08f -> PreferenceStatus.WEAK_POSITIVE
                aff <= -0.35f && conf >= 0.45f -> PreferenceStatus.STRONG_NEGATIVE
                aff <= -0.08f -> PreferenceStatus.WEAK_NEGATIVE
                else -> PreferenceStatus.UNKNOWN
            }

            val confCat = when {
                expLiked || expDisliked -> ConfidenceCategory.EXPLICIT_CONFIRMED
                conf >= 0.70f -> ConfidenceCategory.HIGH
                conf >= 0.45f -> ConfidenceCategory.MODERATE
                conf >= 0.20f -> ConfidenceCategory.LOW
                else -> ConfidenceCategory.INSUFFICIENT
            }

            out[animeKey] = AnimePreferenceSummary(
                canonicalAnimeKey = animeKey,
                status = status,
                affinity = if (isNotInterested) -1.0f else aff,
                confidence = conf,
                confidenceCategory = confCat,
                longTermAffinity = longAff,
                recentAffinity = recAff,
                contradictionLevel = contradiction,
                isExplicitlyLiked = expLiked,
                isExplicitlyDisliked = expDisliked,
                isNotInterested = isNotInterested,
                explicitRatingNormalized = rating,
                hasCharacterConflict = hasCharConflict,
                hasSceneConflict = hasSceneConflict,
                latestObservedUtcMs = latestTs,
                relevantEvidenceIds = evs.map { it.evidenceId }.take(12),
                explanation = TastePreferenceExplanation(
                    featureId = animeKey,
                    contentLevel = ContentLevel.ANIME,
                    summary = when {
                        isNotInterested -> "Marked not interested by user."
                        hasSceneConflict -> "Overall anime affinity coexists with selective negative scene signals."
                        hasCharConflict -> "Overall anime affinity differs from character-specific preference."
                        expLiked -> "Explicitly liked/favorited or highly rated by user."
                        expDisliked -> "Explicitly disliked or dropped by user."
                        status == PreferenceStatus.CONFLICTED -> "Conflicting behavioural observations for this anime."
                        else -> evs.firstOrNull()?.explanation?.summary ?: "Insufficient evidence for this anime."
                    },
                    supportingObservations = evs.take(3).map { it.explanation.summary },
                    distinctSupportingAnime = listOf(animeKey),
                    isExplicit = expLiked || expDisliked,
                    lastMeaningfulUpdateUtcMs = latestTs,
                ),
            )
        }
        return out
    }

    private fun buildPlaybackPreferences(
        sessions: List<PlaybackSessionRecord>,
        explicit: ExplicitTastePreferences,
        explicitAudioLanguages: List<String>,
        explicitSubtitleLanguages: List<String>,
        explicitLanguageMode: PlaybackLanguagePreference?,
        preferredQuality: String?,
    ): PlaybackQualityAndLanguagePreference {
        val clean = sessions
            .filter { !it.isImported && it.errorCategory == TechnicalErrorCategory.NONE && it.activeWatchMs >= 15_000L }
            .distinctBy { it.episodeKey }

        var subCount = 0
        var dubCount = 0
        val qualityCounts = mutableMapOf<String, Int>()
        for (s in clean) {
            val lang = s.selectedLanguage?.lowercase().orEmpty()
            if (lang.contains("dub") && !lang.contains("sub")) {
                dubCount++
            } else if (lang.contains("sub") || lang.contains("japanese")) {
                subCount++
            }
            s.selectedQuality?.takeIf { it.isNotBlank() }?.let { q ->
                qualityCounts[q] = (qualityCounts[q] ?: 0) + 1
            }
        }
        val inferredMode = when {
            subCount + dubCount == 0 -> PlaybackLanguagePreference.NO_PREFERENCE
            subCount > dubCount * 1.5 -> PlaybackLanguagePreference.SUB
            dubCount > subCount * 1.5 -> PlaybackLanguagePreference.DUB
            else -> PlaybackLanguagePreference.NO_PREFERENCE
        }
        val totalSamples = subCount + dubCount
        val langConf = if (totalSamples > 0) (1.0 - exp(-totalSamples / 5.0)).toFloat().coerceIn(0f, 0.90f) else 0f
        val effectiveExplicitMode = explicit.playbackLanguageOverride ?: explicitLanguageMode
        val topQuality = preferredQuality ?: qualityCounts.maxByOrNull { it.value }?.key

        return PlaybackQualityAndLanguagePreference(
            explicitLanguageMode = effectiveExplicitMode,
            inferredLanguageMode = inferredMode,
            strictExcludedAudioLanguages = explicit.strictExcludedLanguages,
            strictExcludedSubtitleLanguages = explicit.strictExcludedLanguages,
            preferredAudioLanguages = explicitAudioLanguages,
            preferredSubtitleLanguages = explicitSubtitleLanguages,
            preferredQuality = topQuality,
            languageConfidence = if (effectiveExplicitMode != null) 1.0f else langConf,
            sampleCount = totalSamples,
        )
    }

    private fun buildColdStartEvidences(
        coldStartAnime: List<ColdStartAnimeRecord>,
        contentByAnime: Map<String, HierarchicalAnimeContent>,
        includeSpoilers: Boolean,
    ): List<PreferenceEvidence> {
        if (coldStartAnime.isEmpty()) return emptyList()
        val out = mutableListOf<PreferenceEvidence>()
        for (item in coldStartAnime) {
            val isNegative = item.isDropped ||
                (item.explicitRatingNormalized != null && item.explicitRatingNormalized <= 0.40)
            val isPositive = !isNegative &&
                (
                    item.isFavorite ||
                        item.isCompleted ||
                        (item.explicitRatingNormalized != null && item.explicitRatingNormalized >= 0.70) ||
                        item.seenEpisodesCount >= 2
                    )
            if (!isPositive && !isNegative) continue

            val dir = if (isNegative) EvidenceDirection.NEGATIVE else EvidenceDirection.POSITIVE
            val mag = when {
                item.explicitRatingNormalized != null -> 0.75f
                item.isFavorite || item.isCompleted -> 0.65f
                item.isDropped -> 0.55f
                else -> 0.40f
            }
            val conf = if (item.explicitRatingNormalized != null || item.isFavorite) 0.68f else 0.48f
            val ts = item.observedAtUtcMs ?: 0L

            val resolvedFeatureIds = buildSet {
                val content = contentByAnime[item.canonicalAnimeKey]
                content?.anime?.visibleFeatures(includeSpoilers)?.forEach { add(it.featureId) }
                item.genres.forEach { g -> ContentTaxonomyRegistry.resolveTag(g)?.let { add(it.id) } }
                item.format?.let { f -> ContentTaxonomyRegistry.resolveTag(f)?.let { add(it.id) } }
            }.take(8)

            for (fid in resolvedFeatureIds) {
                out.add(
                    PreferenceEvidence(
                        evidenceId = "cold:${item.canonicalAnimeKey}:$fid:${dir.name}",
                        dedupGroupId = "cold_start:${item.canonicalAnimeKey}:${dir.name}",
                        canonicalAnimeKey = item.canonicalAnimeKey,
                        contentFeatureId = fid,
                        granularity = EvidenceGranularity.CONTENT_FEATURE,
                        evidenceType =
                        if (isNegative) {
                            PreferenceEvidenceType.NEGATIVE_BEHAVIOURAL
                        } else {
                            PreferenceEvidenceType
                                .POSITIVE_BEHAVIOURAL
                        },
                        direction = dir,
                        magnitude = mag,
                        confidence = conf,
                        contentAnnotationConfidence = 0.70f,
                        timelineAlignmentConfidence = 1.0f,
                        behaviouralDataCompleteness =
                        tachiyomi.domain.behavioursense.model.BehaviouralDataCompleteness.LEGACY_ONLY,
                        firstObservedUtcMs = ts,
                        latestObservedUtcMs = ts,
                        isExplicit = item.isFavorite || item.explicitRatingNormalized != null,
                        explanation = tachiyomi.domain.behavioursense.model.EvidenceExplanation(
                            summary = "Cold-start signal from library/rating record for ${item.canonicalAnimeKey}.",
                            confidenceLabel = "moderate",
                            isExplicit = item.isFavorite || item.explicitRatingNormalized != null,
                        ),
                    ),
                )
            }
        }
        return out
    }

    private fun appendSnapshotIfMeaningful(
        prevSnapshots: List<TemporalProfileSnapshot>,
        revision: Long,
        nowUtcMs: Long,
        featurePrefs: Map<String, FeaturePreference>,
        activeAnimeCount: Int,
        activeEvidenceCount: Int,
    ): List<TemporalProfileSnapshot> {
        val last = prevSnapshots.lastOrNull()
        val topLong = featurePrefs.values
            .filter { it.longTermAffinity > 0.10f }
            .sortedByDescending { it.longTermAffinity * it.longTermConfidence }
            .take(5)
            .map { it.featureId }
        val topRecent = featurePrefs.values
            .filter { it.recentAffinity > 0.10f && it.recentConfidence >= 0.20f }
            .sortedByDescending { it.recentAffinity * it.recentConfidence }
            .take(5)
            .map { it.featureId }
        val negs = featurePrefs.values
            .filter { it.affinity < -0.10f }
            .sortedBy { it.affinity }
            .take(5)
            .map { it.featureId }

        val changedSignificantly = last == null ||
            last.topLongTermFeatureIds != topLong ||
            last.topRecentFeatureIds != topRecent ||
            last.negativeFeatureIds != negs ||
            abs(last.activeAnimeCount - activeAnimeCount) >= 1

        if (!changedSignificantly) return prevSnapshots

        val snap = TemporalProfileSnapshot(
            snapshotId = "snap:$revision:$nowUtcMs",
            profileRevision = revision,
            capturedAtUtcMs = nowUtcMs,
            topLongTermFeatureIds = topLong,
            topRecentFeatureIds = topRecent,
            negativeFeatureIds = negs,
            activeAnimeCount = activeAnimeCount,
            activeEvidenceCount = activeEvidenceCount,
        )
        return (prevSnapshots + snap).takeLast(MAX_HISTORICAL_SNAPSHOTS)
    }

    companion object {
        const val MAX_HISTORICAL_SNAPSHOTS = 24
    }
}
