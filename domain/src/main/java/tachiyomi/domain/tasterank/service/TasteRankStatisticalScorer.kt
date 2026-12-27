package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.CandidateWatchStatus
import tachiyomi.domain.tasterank.model.EligibilityDecision
import tachiyomi.domain.tasterank.model.LanguageAvailabilityStatus
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.RetrievalChannel
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankSchema
import tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

data class ScoringCalibrationConfig(
    val useLongTermPreferences: Boolean = true,
    val useRecentPreferences: Boolean = true,
    val useCharacterPreferences: Boolean = true,
    val useNarrativeFeatures: Boolean = true,
    val useConditionalPreferences: Boolean = true,
    val useNegativePenalties: Boolean = true,
    val useConfidenceWeighting: Boolean = true,
    val useQualityPriors: Boolean = true,
)

/**
 * Primary explainable statistical ranker for TasteRank (Phase 1E).
 *
 * Design guarantees:
 * - Affinity is kept separate from confidence; unknown preferences are NEVER negative.
 * - Does not double-apply BehaviourSense confidence/confounder penalties already folded
 *   into `FeaturePreference.confidence` by TasteFusion.
 * - Prevents parent-child double counting & tag-density inflation via deduplicated feature weights.
 * - Enforces explicit exclusions, safety filters, season prerequisites, and language policies.
 * - Prevents weak inferred preferences or popularity priors from overriding explicit choices.
 */
class TasteRankStatisticalScorer(
    private val conditionalRefiner: ConditionalPreferenceRefiner = ConditionalPreferenceRefiner(),
    private val calibration: ScoringCalibrationConfig = ScoringCalibrationConfig(),
) {

    fun score(
        candidate: TasteRankCandidateInput,
        profile: TasteFusionProfile,
        request: TasteRankRequest,
        positiveProfileL2: Map<String, Float>,
        libraryFranchiseRoots: Set<String>,
        recentShownKeys: Set<String> = emptySet(),
        recentShownCounts: Map<String, Int> = emptyMap(),
        studioAffinities: Map<String, Float> = emptyMap(),
    ): TasteRankScoreBreakdown {
        val content = candidate.content
        val eligibility = evaluateEligibility(candidate, profile, request, libraryFranchiseRoots)
        val langStatus = evaluateLanguageStatus(content.languageMetadata, request.languageMode)

        if (eligibility != EligibilityDecision.ELIGIBLE) {
            return TasteRankScoreBreakdown(
                candidateId = content.candidateId,
                canonicalAnimeKey = content.canonicalAnimeKey,
                eligibility = eligibility,
                languageStatus = langStatus,
                metadataCoverage = content.metadataCoverage,
                profileRevision = profile.profileRevision,
                algorithmVersion = TasteRankSchema.ALGORITHM_VERSION,
            )
        }

        val features = content.deduplicatedFeatures
        val featureWeights = features.associate { it.featureId to it.normalizedWeight }
        val explicit = profile.explicitPreferences

        // 1. Confidence-aware affinity accumulation (separate from confidence & missingness)
        var longSum = 0.0
        var recentSum = 0.0
        var weightNorm = 0.0
        var confSum = 0.0

        var narrativeSum = 0.0
        var narrativeWeight = 0.0
        var storytellingSum = 0.0
        var storytellingWeight = 0.0

        var explicitEffectSum = 0.0
        var negativePenaltySum = 0.0
        var totalFeatureMass = 0.0
        var knownFeatureMass = 0.0

        var knownCount = 0
        var unknownCount = 0

        val posMatches = mutableListOf<Pair<String, Float>>()
        val negMatches = mutableListOf<Pair<String, Float>>()
        val explicitNotes = mutableListOf<String>()
        val confidenceNotes = mutableListOf<String>()
        val metadataNotes = mutableListOf<String>()

        val recentBlend = when {
            !calibration.useRecentPreferences -> 0.0
            !calibration.useLongTermPreferences -> 1.0
            request.context == RecommendationContext.RECENT_INTERESTS -> 0.75
            request.context == RecommendationContext.REWATCH_SUGGESTIONS -> 0.15
            else -> 0.30
        }

        for (sig in features) {
            val w = sig.normalizedWeight.toDouble()
            val cCand = if (calibration.useConfidenceWeighting) sig.confidence.toDouble() else 1.0
            val wc = w * cCand
            totalFeatureMass += wc

            // Explicit feature overrides take precedence over weak inferred preferences
            val expPol = explicit.polarityForFeature(sig.featureId)
            when (expPol) {
                ExplicitPreferencePolarity.PREFERRED -> {
                    explicitEffectSum += 0.35 * wc
                    explicitNotes.add("Preferred: ${sig.displayName}")
                }
                ExplicitPreferencePolarity.DISLIKED -> {
                    explicitEffectSum -= 0.45 * wc
                    explicitNotes.add("Disliked: ${sig.displayName}")
                }
                ExplicitPreferencePolarity.HARD_EXCLUDED -> Unit // Already rejected in eligibility
                null -> Unit
            }

            val fp = profile.featurePreferences[sig.featureId]
            if (fp == null || fp.status == PreferenceStatus.UNKNOWN) {
                unknownCount++
                continue
            }

            knownCount++
            knownFeatureMass += wc
            val fpConf = if (calibration.useConfidenceWeighting) fp.confidence.toDouble() else 1.0
            // Combine candidate confidence and TasteFusion confidence without re-applying BehaviourSense penalties
            val effW = wc * (0.30 + 0.70 * fpConf)
            weightNorm += effW

            val longAff = if (calibration.useLongTermPreferences) fp.longTermAffinity.toDouble() else 0.0
            val recAff = when {
                !calibration.useRecentPreferences -> longAff
                fp.recentConfidence >= 0.20f -> fp.recentAffinity.toDouble()
                else -> longAff
            }

            longSum += longAff * effW
            recentSum += recAff * effW
            confSum += fpConf * wc

            val blendedAff = (1.0 - recentBlend) * longAff + recentBlend * recAff
            when (sig.dimension) {
                TaxonomyDimension.GENRE,
                TaxonomyDimension.NARRATIVE_THEME,
                TaxonomyDimension.SETTING,
                -> {
                    if (calibration.useNarrativeFeatures) {
                        narrativeSum += blendedAff * effW
                        narrativeWeight += effW
                    }
                }
                TaxonomyDimension.STORYTELLING,
                TaxonomyDimension.TONE_MOOD,
                TaxonomyDimension.FORMAT_STRUCTURE,
                TaxonomyDimension.SCENE_CHARACTERISTIC,
                -> {
                    storytellingSum += blendedAff * effW
                    storytellingWeight += effW
                }
                TaxonomyDimension.CHARACTER_TRAIT -> {
                    if (calibration.useNarrativeFeatures) {
                        narrativeSum += blendedAff * effW * 0.5
                        narrativeWeight += effW * 0.5
                    }
                    storytellingSum += blendedAff * effW * 0.5
                    storytellingWeight += effW * 0.5
                }
            }

            val contrib = (blendedAff * fpConf * wc).toFloat()
            if (contrib > 0.03f) {
                posMatches.add(sig.displayName to contrib)
            } else if (calibration.useNegativePenalties &&
                (
                    contrib < -0.03f ||
                        fp.status == PreferenceStatus.WEAK_NEGATIVE ||
                        fp.status == PreferenceStatus.STRONG_NEGATIVE
                    )
            ) {
                val negAmt = abs(blendedAff) * fpConf * wc
                if (blendedAff < 0.0) {
                    negativePenaltySum += negAmt
                    negMatches.add(sig.displayName to negAmt.toFloat())
                }
            }
        }

        // Bayesian shrinkage denominator avoids inflated +/-1.0 from a single weak feature
        val shrunkLong =
            if (weightNorm > 0.0) (longSum / (weightNorm + FEATURE_SHRINKAGE_PRIOR)).toFloat().coerceIn(-1f, 1f) else 0f
        val shrunkRecent =
            if (weightNorm > 0.0) {
                (recentSum / (weightNorm + FEATURE_SHRINKAGE_PRIOR)).toFloat().coerceIn(
                    -1f,
                    1f,
                )
            } else {
                0f
            }
        val narrativeScore =
            if (narrativeWeight > 0.0) (narrativeSum / (narrativeWeight + 0.35)).toFloat().coerceIn(-1f, 1f) else 0f
        val storytellingScore =
            if (storytellingWeight > 0.0) {
                (storytellingSum / (storytellingWeight + 0.35)).toFloat().coerceIn(
                    -1f,
                    1f,
                )
            } else {
                0f
            }

        // 2. Character-specific & archetype compatibility
        val charScore = if (calibration.useCharacterPreferences) {
            computeCharacterCompatibility(content.characterIds, content.characterArchetypes, profile)
        } else {
            0f
        }

        // 3. Conditional preference refinement (residual only, sparse-shrunk, bounded)
        val condEval = if (calibration.useConditionalPreferences) {
            conditionalRefiner.evaluateCandidateConditionals(
                candidateFeatureWeights = featureWeights,
                conditionalPreferences = profile.conditionalPreferences,
                individualPreferences = profile.featurePreferences,
                totalExposedAnimeCount =
                profile.stats.supportingAnimeCount.coerceAtLeast(profile.animePreferences.size),
            )
        } else {
            ConditionalEvaluationSummary(0f, emptyList())
        }

        // 4. Explicit anime-level reaction/favorite/rating signals (e.g. rewatch/planned/franchise boost)
        if (candidate.isFavorite && request.context == RecommendationContext.REWATCH_SUGGESTIONS) {
            explicitEffectSum += 0.25
            explicitNotes.add("Favorited anime")
        }
        val explicitEffect = explicitEffectSum.toFloat().coerceIn(-0.65f, 0.55f)
        val negPenalty = if (totalFeatureMass > 0.0) {
            (negativePenaltySum / (totalFeatureMass + 0.5)).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        // 5. Semantic L2 cosine similarity against positive user taste vector
        val semanticSim = cosine(content.sparseL2Vector, positiveProfileL2).toFloat().coerceIn(0f, 1f)

        // 6. Language compatibility score (unknown is neutral for soft preferences)
        val langScore = computeLanguageScore(langStatus, request.languageMode)
        val langNorm = ((langScore + 0.35f) / 0.50f).coerceIn(0f, 1f)

        // 7. Quality & freshness priors (bounded so popularity never overwhelms personal taste)
        val qualityPrior = (content.communityScoreNormalized ?: 0.50f).coerceIn(0f, 1f)
        val freshnessPrior = computeFreshness(content.year, content.isAiring, request.referenceYear)
        val priorBlend = if (calibration.useQualityPriors) {
            (0.65f * qualityPrior + 0.35f * freshnessPrior).coerceIn(0f, 1f)
        } else {
            0.50f
        }

        // 8. Novelty, creator/studio affinity & context bonuses
        val knownCov = if (knownCount + unknownCount > 0) knownCount.toFloat() / (knownCount + unknownCount) else 0f
        val noveltyScore = computeNovelty(features, profile, knownCov)
        val (studioBonus, matchedStudioName) = computeStudioAffinity(content.studios, studioAffinities)
        if (studioBonus >= STUDIO_MATCH_EXPLANATION_THRESHOLD && matchedStudioName != null) {
            posMatches.add(matchedStudioName to studioBonus)
        }
        val contextBonus = computeContextBonus(candidate, profile, request, libraryFranchiseRoots)
        val shownCount = recentShownCounts[content.canonicalAnimeKey]
            ?: if (content.canonicalAnimeKey in recentShownKeys) 1 else 0
        val repetitionPenalty = computeRepetitionPenalty(shownCount)

        val hasExplicitSignals = explicit.preferredFeatureIds.isNotEmpty() ||
            explicit.dislikedFeatureIds.isNotEmpty() ||
            explicit.favoriteAnimeKeys.isNotEmpty() ||
            explicit.explicitAnimeRatings.isNotEmpty()

        val isColdStartProfile = profile.isColdStart &&
            profile.featurePreferences.isEmpty() &&
            !hasExplicitSignals &&
            studioAffinities.isEmpty()

        val statisticalScore = if (isColdStartProfile) {
            // Conservative cold-start: community quality + freshness + explicit/seed similarity + language
            (
                0.45f *
                    priorBlend +
                    0.25f *
                    semanticSim +
                    0.15f *
                    langNorm +
                    0.15f *
                    candidate.seedSimilarityScore +
                    contextBonus +
                    studioBonus -
                    repetitionPenalty
                )
                .coerceIn(0f, 1f)
        } else {
            val blendedCore = ((1.0 - recentBlend) * shrunkLong + recentBlend * shrunkRecent).toFloat()
            val signedNet = blendedCore +
                0.22f *
                narrativeScore +
                0.14f *
                storytellingScore +
                0.12f *
                charScore +
                condEval.totalResidualBonus +
                explicitEffect -
                0.30f *
                negPenalty
            val relevance01 = (0.5 + 0.5 * tanh(1.35 * signedNet)).toFloat().coerceIn(0f, 1f)

            val priorWeight = if (request.context == RecommendationContext.SEASONAL) 0.16f else 0.10f
            val relWeight = if (request.context == RecommendationContext.SEASONAL) 0.62f else 0.68f
            (
                relWeight *
                    relevance01 +
                    0.14f *
                    semanticSim +
                    0.08f *
                    langNorm +
                    priorWeight *
                    priorBlend +
                    contextBonus +
                    studioBonus -
                    repetitionPenalty
                ).coerceIn(0f, 1f)
        }

        val avgProfileConf = if (knownFeatureMass > 0.0) (confSum / knownFeatureMass).toFloat().coerceIn(0f, 1f) else 0f
        val overallConf =
            (avgProfileConf * (0.35f + 0.65f * knownCov) * (0.50f + 0.50f * content.meanFeatureConfidence))
                .coerceIn(0f, 1f)

        // Record honest confidence & metadata limitations
        if (profile.isColdStart) {
            confidenceNotes.add("Limited personal viewing history available")
        } else if (overallConf < 0.35f) {
            confidenceNotes.add("Low preference confidence for matched features")
        }
        if (content.metadataCoverage < 0.35f) metadataNotes.add("Limited content metadata available")
        if (content.verifiedSceneCount == 0) metadataNotes.add("No verified scene-level annotations")
        if (request.languageMode != LanguageCompatibilityMode.NO_PREFERENCE &&
            langStatus == LanguageAvailabilityStatus.UNKNOWN
        ) {
            metadataNotes.add("Audio/subtitle language availability unknown")
        }

        return TasteRankScoreBreakdown(
            candidateId = content.candidateId,
            canonicalAnimeKey = content.canonicalAnimeKey,
            eligibility = EligibilityDecision.ELIGIBLE,
            longTermAffinity = shrunkLong,
            recentAffinity = shrunkRecent,
            explicitEffect = explicitEffect,
            narrativeCompatibility = narrativeScore,
            storytellingCompatibility = storytellingScore,
            characterCompatibility = charScore,
            conditionalContribution = condEval.totalResidualBonus,
            negativePenalty = negPenalty,
            languageCompatibility = langScore,
            languageStatus = langStatus,
            semanticSimilarity = semanticSim,
            qualityPrior = qualityPrior,
            freshnessPrior = freshnessPrior,
            noveltyScore = noveltyScore,
            contextBonus = contextBonus,
            statisticalScore = statisticalScore,
            finalScore = statisticalScore,
            overallConfidence = overallConf,
            metadataCoverage = content.metadataCoverage,
            knownPreferenceCoverage = knownCov,
            positiveMatches = posMatches.sortedByDescending { it.second }.take(4).map { it.first },
            negativeMatches = negMatches.sortedByDescending { it.second }.take(3).map { it.first },
            conditionalMatches = condEval.matches.map { it.displayName },
            explicitEffectsApplied = explicitNotes.take(3),
            confidenceLimitations = confidenceNotes,
            metadataLimitations = metadataNotes,
            profileRevision = profile.profileRevision,
            algorithmVersion = TasteRankSchema.ALGORITHM_VERSION,
        )
    }

    fun evaluateEligibility(
        candidate: TasteRankCandidateInput,
        profile: TasteFusionProfile,
        request: TasteRankRequest,
        libraryFranchiseRoots: Set<String>,
    ): EligibilityDecision {
        val c = candidate.content
        val explicit = profile.explicitPreferences

        if (c.canonicalAnimeKey in explicit.notInterestedAnimeKeys ||
            explicit.explicitAnimeReactions[c.canonicalAnimeKey] == "DISLIKE" ||
            (candidate.userRatingNormalized != null && candidate.userRatingNormalized <= 0.40f)
        ) {
            return EligibilityDecision.EXCLUDED_EXPLICIT_ANIME
        }

        if (candidate.isDismissed) {
            return EligibilityDecision.EXCLUDED_DISMISSED
        }

        if (!request.allowAdultContent && c.isAdult) {
            return EligibilityDecision.EXCLUDED_ADULT_FILTER
        }

        val hardExcludedHit = c.deduplicatedFeatures.any {
            it.normalizedWeight >= 0.25f &&
                explicit.polarityForFeature(it.featureId) == ExplicitPreferencePolarity.HARD_EXCLUDED
        }
        if (hardExcludedHit) {
            return EligibilityDecision.EXCLUDED_EXPLICIT_FEATURE
        }

        // Context-specific library status gates
        if (request.context == RecommendationContext.REWATCH_SUGGESTIONS &&
            !candidate.isCompleted &&
            !candidate.isRewatched
        ) {
            return EligibilityDecision.EXCLUDED_LIBRARY
        }
        if (request.context == RecommendationContext.PLANNED_LIBRARY &&
            candidate.watchStatus != CandidateWatchStatus.IN_LIBRARY_PLANNED
        ) {
            return EligibilityDecision.EXCLUDED_LIBRARY
        }

        // Do not show completed anime as new discoveries
        val allowCompleted = request.context == RecommendationContext.REWATCH_SUGGESTIONS ||
            request.context == RecommendationContext.RELATED_FRANCHISE ||
            !request.excludeCompleted
        if (!allowCompleted && candidate.isCompleted) {
            return EligibilityDecision.EXCLUDED_COMPLETED
        }

        val allowLibrary = request.context == RecommendationContext.PLANNED_LIBRARY ||
            request.context == RecommendationContext.REWATCH_SUGGESTIONS ||
            request.context == RecommendationContext.RELATED_FRANCHISE ||
            !request.excludeLibrary
        if (!allowLibrary && candidate.isInLibrary) {
            return EligibilityDecision.EXCLUDED_LIBRARY
        }

        // Sequel guard for discoveries: do not surface Season 2+ unless user engaged with franchise root
        if (request.context == RecommendationContext.PERSONALIZED_DISCOVERY &&
            c.seasonOrdinal != null &&
            c.seasonOrdinal > 1 &&
            c.franchiseRoot !in libraryFranchiseRoots
        ) {
            return EligibilityDecision.EXCLUDED_PREREQUISITE_SEASON
        }

        // Strict language eligibility
        val langStatus = evaluateLanguageStatus(c.languageMetadata, request.languageMode)
        val isStrictLang = request.languageMode == LanguageCompatibilityMode.STRICT_DUB_ONLY ||
            request.languageMode == LanguageCompatibilityMode.STRICT_SUB_ONLY
        if (isStrictLang) {
            if (langStatus == LanguageAvailabilityStatus.CONFIRMED_INCOMPATIBLE) {
                return EligibilityDecision.EXCLUDED_LANGUAGE_POLICY
            }
            if (langStatus == LanguageAvailabilityStatus.UNKNOWN &&
                request.unknownLanguagePolicy == UnknownLanguagePolicy.REQUIRE_CONFIRMED_MATCH
            ) {
                return EligibilityDecision.EXCLUDED_LANGUAGE_POLICY
            }
        }

        return EligibilityDecision.ELIGIBLE
    }

    fun evaluateLanguageStatus(
        meta: CandidateLanguageMetadata,
        mode: LanguageCompatibilityMode,
    ): LanguageAvailabilityStatus {
        return when (mode) {
            LanguageCompatibilityMode.NO_PREFERENCE -> LanguageAvailabilityStatus.UNKNOWN
            LanguageCompatibilityMode.PREFER_DUB,
            LanguageCompatibilityMode.STRICT_DUB_ONLY,
            -> when (meta.confirmedDubAvailable) {
                true -> LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE
                false -> LanguageAvailabilityStatus.CONFIRMED_INCOMPATIBLE
                null -> if ("en" in meta.knownAudioLanguages || "english" in meta.knownAudioLanguages) {
                    LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE
                } else {
                    LanguageAvailabilityStatus.UNKNOWN
                }
            }
            LanguageCompatibilityMode.PREFER_SUB,
            LanguageCompatibilityMode.STRICT_SUB_ONLY,
            -> when (meta.confirmedSubAvailable) {
                true -> LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE
                false -> LanguageAvailabilityStatus.CONFIRMED_INCOMPATIBLE
                null -> if ("ja" in meta.knownAudioLanguages ||
                    "japanese" in meta.knownAudioLanguages ||
                    meta.knownSubtitleLanguages.isNotEmpty()
                ) {
                    LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE
                } else {
                    LanguageAvailabilityStatus.UNKNOWN
                }
            }
            LanguageCompatibilityMode.OTHER_LANGUAGE -> {
                if (meta.knownAudioLanguages.any { it != "ja" && it != "japanese" && it != "en" && it != "english" }) {
                    LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE
                } else {
                    LanguageAvailabilityStatus.UNKNOWN
                }
            }
        }
    }

    private fun computeLanguageScore(
        status: LanguageAvailabilityStatus,
        mode: LanguageCompatibilityMode,
    ): Float {
        if (mode == LanguageCompatibilityMode.NO_PREFERENCE) return 0f
        return when (status) {
            LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE -> 0.12f
            LanguageAvailabilityStatus.UNKNOWN -> 0f // Soft preference must NEVER penalize unknown metadata
            LanguageAvailabilityStatus.CONFIRMED_INCOMPATIBLE -> -0.25f
        }
    }

    private fun computeCharacterCompatibility(
        characterIds: List<String>,
        archetypes: List<String>,
        profile: TasteFusionProfile,
    ): Float {
        if (characterIds.isEmpty() && archetypes.isEmpty()) return 0f
        var sum = 0.0
        var count = 0.0

        for (cid in characterIds) {
            val cp = profile.characterPreferences[cid] ?: continue
            if (cp.status == PreferenceStatus.UNKNOWN) continue
            sum += cp.affinity * cp.confidence
            count += 1.0
        }
        for (arch in archetypes) {
            if (arch in profile.explicitPreferences.preferredCharacterArchetypes) {
                sum += 0.70
                count += 1.0
            } else if (arch in profile.explicitPreferences.dislikedCharacterArchetypes) {
                sum -= 0.70
                count += 1.0
            } else {
                val ap = profile.archetypePreferences[arch] ?: continue
                if (ap.status != PreferenceStatus.UNKNOWN) {
                    sum += ap.affinity * ap.confidence
                    count += 1.0
                }
            }
        }
        if (count <= 0.0) return 0f
        return (sum / (count + 1.5)).toFloat().coerceIn(-1f, 1f)
    }

    private fun computeFreshness(year: Int?, isAiring: Boolean, refYear: Int): Float {
        val airingBonus = if (isAiring) 0.92f else 0f
        val yearScore = if (year != null) {
            when {
                year >= refYear - 1 -> 1.0f
                year == refYear - 2 -> 0.85f
                year == refYear - 3 -> 0.70f
                year == refYear - 4 -> 0.55f
                else -> (1.0f / (1.0f + 0.15f * (refYear - 1 - year).coerceAtLeast(0))).coerceIn(0.10f, 1.0f)
            }
        } else {
            0.40f
        }
        return maxOf(airingBonus, yearScore).coerceIn(0f, 1f)
    }

    private fun computeNovelty(
        features: List<tachiyomi.domain.tasterank.model.DeduplicatedFeatureSignal>,
        profile: TasteFusionProfile,
        knownCov: Float,
    ): Float {
        if (features.isEmpty()) return 0f
        val unfamiliarCount = features.count { sig ->
            val fp = profile.featurePreferences[sig.featureId]
            (fp == null || fp.status == PreferenceStatus.UNKNOWN || fp.distinctAnimeCount <= 1) &&
                sig.confidence >= 0.60f
        }
        val ratio = unfamiliarCount.toFloat() / features.size.toFloat()
        // Controlled exploration: highest when candidate bridges known taste (knownCov ~ 0.3..0.7) with novel traits
        val bridge = if (knownCov in 0.20f..0.75f) 1.0f else 0.55f
        return (ratio * bridge).coerceIn(0f, 1f)
    }

    private fun computeContextBonus(
        candidate: TasteRankCandidateInput,
        profile: TasteFusionProfile,
        request: TasteRankRequest,
        libraryFranchiseRoots: Set<String>,
    ): Float {
        val c = candidate.content
        var bonus = 0f
        when (request.context) {
            RecommendationContext.PERSONALIZED_DISCOVERY -> {
                if (c.seasonOrdinal != null && c.seasonOrdinal > 1 && c.franchiseRoot in libraryFranchiseRoots) {
                    bonus += 0.10f
                }
                if (RetrievalChannel.PREVIOUSLY_CONSIDERED in candidate.channels) {
                    bonus += 0.03f
                }
            }
            RecommendationContext.SIMILAR_ANIME -> {
                bonus += (candidate.seedSimilarityScore * 0.20f).coerceIn(0f, 0.20f)
            }
            RecommendationContext.SEASONAL -> {
                if (c.isAiring) bonus += 0.10f
                if (request.currentSeasonName != null &&
                    c.seasonName.equals(
                        request.currentSeasonName,
                        ignoreCase = true,
                    )
                ) {
                    bonus += 0.06f
                }
            }
            RecommendationContext.RELATED_FRANCHISE -> {
                if (c.franchiseRoot in libraryFranchiseRoots) bonus += 0.15f
            }
            RecommendationContext.PREVIOUSLY_CONSIDERED -> {
                if (candidate.isPreviouslyConsidered) bonus += 0.12f
            }
            RecommendationContext.PLANNED_LIBRARY -> {
                if (candidate.watchStatus == CandidateWatchStatus.IN_LIBRARY_PLANNED) bonus += 0.12f
            }
            RecommendationContext.REWATCH_SUGGESTIONS -> {
                if (candidate.isRewatched) bonus += 0.14f
                if (candidate.isFavorite) bonus += 0.10f
                if ((candidate.userRatingNormalized ?: 0f) >= 0.80f) bonus += 0.08f
            }
            RecommendationContext.RECENT_INTERESTS -> Unit
        }
        return bonus.coerceIn(0f, 0.25f)
    }

    private fun cosine(a: Map<String, Float>, b: Map<String, Float>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for ((k, v) in a) {
            normA += v * v
            val bv = b[k] ?: continue
            dot += v * bv
        }
        for (v in b.values) normB += v * v
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-8) (dot / denom).coerceIn(0.0, 1.0) else 0.0
    }

    private fun computeStudioAffinity(
        studios: List<String>,
        studioAffinities: Map<String, Float>,
    ): Pair<Float, String?> {
        if (studios.isEmpty() || studioAffinities.isEmpty()) return 0f to null
        var sum = 0f
        var count = 0
        var bestMatchName: String? = null
        var bestMatchScore = 0f
        for (raw in studios) {
            val key = normalizeStudioName(raw) ?: continue
            val affinity = studioAffinities[key] ?: continue
            sum += affinity
            count++
            if (affinity > bestMatchScore) {
                bestMatchScore = affinity
                bestMatchName = raw.trim()
            }
        }
        if (count == 0) return 0f to null
        val bounded = (sum / count).coerceIn(MIN_STUDIO_AFFINITY_BONUS, MAX_STUDIO_AFFINITY_BONUS)
        return bounded to bestMatchName
    }

    private fun computeRepetitionPenalty(shownCount: Int): Float = when {
        shownCount <= 0 -> 0f
        shownCount == 1 -> 0.04f
        shownCount == 2 -> 0.09f
        shownCount == 3 -> 0.14f
        else -> 0.18f
    }

    companion object {
        const val FEATURE_SHRINKAGE_PRIOR: Double = 0.60
        const val MIN_STUDIO_AFFINITY_BONUS: Float = -0.08f
        const val MAX_STUDIO_AFFINITY_BONUS: Float = 0.10f
        const val STUDIO_MATCH_EXPLANATION_THRESHOLD: Float = 0.04f

        private val GENERIC_STUDIO_NAMES = setOf(
            "unknown",
            "none",
            "n/a",
            "various",
            "tba",
            "studio",
            "anonymous",
            "other",
        )

        fun normalizeStudioName(raw: String): String? {
            val norm = raw.trim().lowercase()
            if (norm.length < 2 || norm in GENERIC_STUDIO_NAMES) return null
            return norm
        }

        fun buildStudioAffinities(
            candidates: List<TasteRankCandidateInput>,
            profile: TasteFusionProfile,
            extra: Map<String, Float> = emptyMap(),
        ): Map<String, Float> {
            val totals = HashMap<String, Float>()
            for ((k, v) in extra) {
                val norm = normalizeStudioName(k) ?: continue
                totals[norm] = (totals[norm] ?: 0f) + v
            }
            val explicit = profile.explicitPreferences
            for (cand in candidates) {
                val studios = cand.content.studios
                if (studios.isEmpty()) continue
                val key = cand.content.canonicalAnimeKey
                val animePref = profile.animePreferences[key]
                val explicitRating = explicit.explicitAnimeRatings[key] ?: cand.userRatingNormalized?.toDouble()
                val reaction = explicit.explicitAnimeReactions[key]
                val isPositive = cand.isFavorite ||
                    key in explicit.favoriteAnimeKeys ||
                    reaction == "LIKE" ||
                    (explicitRating != null && explicitRating >= 0.75) ||
                    (animePref != null && animePref.affinity >= 0.35f && animePref.confidence >= 0.30f)
                val isNegative = key in explicit.notInterestedAnimeKeys ||
                    reaction == "DISLIKE" ||
                    (explicitRating != null && explicitRating <= 0.40) ||
                    (animePref != null && animePref.affinity <= -0.35f && animePref.confidence >= 0.30f)
                val delta = when {
                    isPositive && !isNegative -> 0.05f
                    isNegative && !isPositive -> -0.04f
                    else -> continue
                }
                for (studio in studios) {
                    val norm = normalizeStudioName(studio) ?: continue
                    totals[norm] = (totals[norm] ?: 0f) + delta
                }
            }
            return totals.mapValues { (_, v) -> v.coerceIn(MIN_STUDIO_AFFINITY_BONUS, MAX_STUDIO_AFFINITY_BONUS) }
        }
    }
}
