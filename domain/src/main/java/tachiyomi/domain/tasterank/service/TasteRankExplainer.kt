package tachiyomi.domain.tasterank.service

import tachiyomi.domain.tasterank.model.LanguageAvailabilityStatus
import tachiyomi.domain.tasterank.model.LanguageCompatibilityMode
import tachiyomi.domain.tasterank.model.RecommendationContext
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankExplanation
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankScoreBreakdown

/**
 * Generates concise, spoiler-safe, evidence-grounded explanations from [TasteRankScoreBreakdown].
 * Never fabricates behavioural history, character traits, or scene-level knowledge.
 */
class TasteRankExplainer {

    fun explain(
        candidate: TasteRankCandidateInput,
        breakdown: TasteRankScoreBreakdown,
        request: TasteRankRequest,
        libraryFranchiseRoots: Set<String>,
        isColdStart: Boolean,
    ): TasteRankExplanation {
        val c = candidate.content
        val isNextSeason = c.seasonOrdinal != null &&
            c.seasonOrdinal > 1 &&
            c.franchiseRoot in libraryFranchiseRoots

        val limitations = (breakdown.confidenceLimitations + breakdown.metadataLimitations).distinct()
        val spoilerSafe = !request.includeSpoilersInExplanations

        val explicitPreferredNames = breakdown.explicitEffectsApplied
            .filter { it.startsWith("Preferred: ") }
            .map { it.removePrefix("Preferred: ").trim() }
            .filter { it.isNotBlank() }
        val hasPositiveExplicit = explicitPreferredNames.isNotEmpty() ||
            breakdown.explicitEffectsApplied.any { it.startsWith("Favorited") }

        if (isColdStart) {
            val summary = when {
                hasPositiveExplicit -> {
                    val names = explicitPreferredNames.ifEmpty { breakdown.positiveMatches }.ifEmpty { c.genres }
                    "Matches your selected preferences: ${names.take(2).joinToString(" & ")}."
                }
                breakdown.qualityPrior >= 0.80f ->
                    "Highly rated anime${if (c.genres.isNotEmpty()) {
                        " in ${c.genres.take(
                            2,
                        ).joinToString(" · ")}"
                    } else {
                        ""
                    }}."
                else ->
                    "Popular release${if (c.genres.isNotEmpty()) {
                        " featuring ${c.genres.take(
                            2,
                        ).joinToString(" · ")}"
                    } else {
                        ""
                    }}."
            }
            return TasteRankExplanation(
                summary = summary,
                primaryReasonTag = if (hasPositiveExplicit) {
                    "explicit_cold_start"
                } else if (breakdown.qualityPrior >=
                    0.80f
                ) {
                    "top_rated"
                } else {
                    "popular_cold_start"
                },
                supportingFeatures = explicitPreferredNames.ifEmpty { breakdown.positiveMatches }.take(2),
                limitations = limitations,
                isSpoilerSafe = spoilerSafe,
            )
        }

        val pos = breakdown.positiveMatches
        val cond = breakdown.conditionalMatches
        val matchedStudio = pos.firstOrNull { match ->
            c.studios.any { it.trim().equals(match.trim(), ignoreCase = true) }
        }
        val nonStudioPos = if (matchedStudio != null) pos.filterNot { it == matchedStudio } else pos

        val (summary, tag) = when {
            isNextSeason ->
                "Next installment of a franchise in your library." to "franchise_sequel"
            request.context == RecommendationContext.REWATCH_SUGGESTIONS && candidate.isRewatched ->
                "An anime you deliberately rewatched." to "rewatch_favorite"
            request.context == RecommendationContext.REWATCH_SUGGESTIONS && candidate.isFavorite ->
                "A favorite from your library worth revisiting." to "library_favorite"
            request.context == RecommendationContext.PREVIOUSLY_CONSIDERED && candidate.isPreviouslyConsidered ->
                "Previously explored and aligned with your current taste." to "previously_considered"
            explicitPreferredNames.isNotEmpty() ->
                "Matches your explicit preference for ${explicitPreferredNames.take(2).joinToString(" and ")}." to
                    "explicit_match"
            cond.isNotEmpty() && breakdown.conditionalContribution >= 0.04f ->
                "Combines ${cond.first()}, matching a pattern in your history." to "conditional_combination"
            request.context == RecommendationContext.RECENT_INTERESTS &&
                breakdown.recentAffinity >= 0.25f &&
                nonStudioPos.isNotEmpty() ->
                "Aligns with your recent interest in ${nonStudioPos.take(2).joinToString(" and ")}." to
                    "recent_interest"
            breakdown.characterCompatibility >= 0.25f ->
                "Aligned with characters or traits you liked." to "character_affinity"
            matchedStudio != null && (matchedStudio == pos.firstOrNull() || nonStudioPos.size <= 1) ->
                "From a creator or studio you've enjoyed." to "studio_affinity"
            nonStudioPos.size >= 3 ->
                "Strong alignment across ${nonStudioPos[0]}, ${nonStudioPos[1]}, and ${nonStudioPos[2]}." to
                    "multi_feature_match"
            nonStudioPos.size >= 2 ->
                "Matches your interest in ${nonStudioPos[0]} and ${nonStudioPos[1]}." to "multi_feature_match"
            nonStudioPos.size == 1 ->
                "Fits your preference for ${nonStudioPos[0]}." to "single_feature_match"
            breakdown.semanticSimilarity >= 0.40f ->
                "Shares narrative profile similarities with anime you enjoyed." to "semantic_similarity"
            breakdown.languageStatus == LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE &&
                request.languageMode != LanguageCompatibilityMode.NO_PREFERENCE ->
                "Compatible with your preferred audio/subtitle setup." to "language_match"
            breakdown.overallConfidence < 0.15f && breakdown.qualityPrior >= 0.80f ->
                "Highly rated release with limited overlap to your current profile." to "low_overlap_top_rated"
            breakdown.overallConfidence < 0.15f ->
                "Popular release with limited overlap to your current profile." to "low_overlap_popular"
            breakdown.freshnessPrior >= 0.85f ->
                "Recent release aligned with your taste profile." to "fresh_match"
            else ->
                "Balanced pick across your taste profile." to "profile_balance"
        }

        return TasteRankExplanation(
            summary = summary,
            primaryReasonTag = tag,
            supportingFeatures = (explicitPreferredNames + pos).distinct().take(4),
            conditionalNotes = cond.take(2),
            limitations = limitations,
            isSpoilerSafe = spoilerSafe,
        )
    }
}
