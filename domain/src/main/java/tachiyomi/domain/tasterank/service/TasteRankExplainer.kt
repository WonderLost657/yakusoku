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

        if (isColdStart) {
            val summary = when {
                breakdown.explicitEffectsApplied.isNotEmpty() ->
                    "Matches your selected preferences: ${breakdown.positiveMatches.take(2).joinToString(" & ").ifBlank { c.genres.take(2).joinToString(" & ") }}."
                breakdown.qualityPrior >= 0.80f ->
                    "Highly rated anime${if (c.genres.isNotEmpty()) " in ${c.genres.take(2).joinToString(" · ")}" else ""}."
                else ->
                    "Popular release${if (c.genres.isNotEmpty()) " featuring ${c.genres.take(2).joinToString(" · ")}" else ""}."
            }
            return TasteRankExplanation(
                summary = summary,
                primaryReasonTag = if (breakdown.qualityPrior >= 0.80f) "top_rated" else "popular_cold_start",
                supportingFeatures = breakdown.positiveMatches.take(2),
                limitations = limitations,
                isSpoilerSafe = spoilerSafe,
            )
        }

        val pos = breakdown.positiveMatches
        val cond = breakdown.conditionalMatches
        val exp = breakdown.explicitEffectsApplied

        val (summary, tag) = when {
            isNextSeason ->
                "Next installment of a franchise in your library." to "franchise_sequel"
            request.context == RecommendationContext.REWATCH_SUGGESTIONS && candidate.isRewatched ->
                "An anime you deliberately rewatched." to "rewatch_favorite"
            request.context == RecommendationContext.REWATCH_SUGGESTIONS && candidate.isFavorite ->
                "A favorite from your library worth revisiting." to "library_favorite"
            request.context == RecommendationContext.PREVIOUSLY_CONSIDERED && candidate.isPreviouslyConsidered ->
                "Previously explored and aligned with your current taste." to "previously_considered"
            exp.isNotEmpty() && pos.isNotEmpty() ->
                "Matches your explicit preference for ${pos.take(2).joinToString(" and ")}." to "explicit_match"
            cond.isNotEmpty() && breakdown.conditionalContribution >= 0.04f ->
                "Combines ${cond.first()}, a pairing you tend to enjoy." to "conditional_combination"
            request.context == RecommendationContext.RECENT_INTERESTS && breakdown.recentAffinity >= 0.25f && pos.isNotEmpty() ->
                "Aligns with your recent interest in ${pos.take(2).joinToString(" and ")}." to "recent_interest"
            breakdown.characterCompatibility >= 0.25f ->
                "Features character traits aligned with your taste." to "character_affinity"
            pos.size >= 2 ->
                "Matches your interest in ${pos[0]} and ${pos[1]}." to "multi_feature_match"
            pos.size == 1 ->
                "Fits your preference for ${pos[0]}." to "single_feature_match"
            breakdown.semanticSimilarity >= 0.40f ->
                "Shares narrative profile similarities with anime you enjoyed." to "semantic_similarity"
            breakdown.languageStatus == LanguageAvailabilityStatus.CONFIRMED_COMPATIBLE &&
                request.languageMode != LanguageCompatibilityMode.NO_PREFERENCE ->
                "Compatible with your preferred audio/subtitle setup." to "language_match"
            breakdown.freshnessPrior >= 0.85f ->
                "Recent release aligned with your taste profile." to "fresh_match"
            else ->
                "Balanced pick across your taste profile." to "profile_balance"
        }

        return TasteRankExplanation(
            summary = summary,
            primaryReasonTag = tag,
            supportingFeatures = pos.take(4),
            conditionalNotes = cond.take(2),
            limitations = limitations,
            isSpoilerSafe = spoilerSafe,
        )
    }
}
