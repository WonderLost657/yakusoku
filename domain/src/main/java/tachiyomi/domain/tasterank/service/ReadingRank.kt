package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.service.readingCandidate
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.model.TasteRankRequest

fun TasteRankEngine.readingMatches(pool: List<Manga>, profile: TasteFusionProfile): Map<String, String> {
    val candidates = pool.filter { it.id > 0 && it.url.isNotBlank() && !it.favorite }
        .map { it.readingCandidate() }.filter { it.content.deduplicatedFeatures.isNotEmpty() }
    val result = rank(candidates, profile, TasteRankRequest(limit = pool.size))
    return result.ranked.mapNotNull { row ->
        val content = row.candidate.content
        val preferred = content.deduplicatedFeatures.firstOrNull {
            it.featureId in profile.explicitPreferences.preferredFeatureIds
        }
        val reason = preferred?.displayName ?: row.breakdown.positiveMatches.firstOrNull() ?: return@mapNotNull null
        content.candidateId to reason
    }.take(12).toMap()
}
