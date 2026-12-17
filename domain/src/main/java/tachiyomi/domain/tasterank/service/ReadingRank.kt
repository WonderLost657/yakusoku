package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.contentsense.service.readingCandidate
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.model.CandidateContentRepresentation
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.CandidateWatchStatus
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.model.TasteRankResult

data class ReadingCatalogCandidate(
    val candidateId: String,
    val anilistId: Int,
    val title: String,
    val genres: List<String>,
    val tags: List<String> = emptyList(),
    val format: String? = null,
    val year: Int? = null,
    val isPublishing: Boolean = false,
    val isAdult: Boolean = false,
    val synopsis: String? = null,
    val averageScore: Int? = null,
    val creators: List<String> = emptyList(),
    val isInLibrary: Boolean = false,
    val isDismissed: Boolean = false,
)

fun ReadingCatalogCandidate.toReadingCandidateInput(
    extractor: SemanticFeatureExtractor = SemanticFeatureExtractor(),
    deduplicator: HierarchicalTaxonomyDeduplicator = HierarchicalTaxonomyDeduplicator(),
    nowUtcMs: Long = 0L,
): TasteRankCandidateInput {
    val rawFeatures = mutableListOf<ContentFeatureObservation>()
    if (genres.isNotEmpty()) {
        rawFeatures += extractor.extractFromStructuredGenres(
            genres = genres,
            sourceId = "anilist_manga_genres",
            level = ContentLevel.MANGA,
            refreshedAtUtcMs = nowUtcMs,
        )
    }
    if (tags.isNotEmpty()) {
        rawFeatures += extractor.extractFromStructuredGenres(
            genres = tags.take(12),
            sourceId = "anilist_manga_tags",
            level = ContentLevel.MANGA,
            refreshedAtUtcMs = nowUtcMs,
        )
    }
    if (!format.isNullOrBlank()) {
        rawFeatures += extractor.extractFromStructuredGenres(
            genres = listOf(format),
            sourceId = "anilist_manga_format",
            level = ContentLevel.MANGA,
            refreshedAtUtcMs = nowUtcMs,
        )
    }
    if (!synopsis.isNullOrBlank()) {
        rawFeatures += extractor.extractFromText(
            text = synopsis,
            sourceId = "anilist_manga_synopsis",
            level = ContentLevel.MANGA,
            refreshedAtUtcMs = nowUtcMs,
        )
    }
    val deduped = deduplicator.deduplicate(
        ContentFeatureObservation.consolidate(rawFeatures),
        includeSpoilers = false,
    )
    val content = CandidateContentRepresentation(
        candidateId = candidateId,
        canonicalAnimeKey = "anilist_manga:$anilistId",
        title = title,
        anilistId = anilistId,
        localAnimeId = null,
        sourceId = null,
        format = format?.lowercase(),
        year = year,
        isAiring = isPublishing,
        isAdult = isAdult,
        genres = genres,
        studios = creators,
        communityScoreNormalized = averageScore?.let { (it / 100f).coerceIn(0f, 1f) },
        languageMetadata = CandidateLanguageMetadata(),
        deduplicatedFeatures = deduped,
        franchiseRoot = candidateId,
        rawObservations = rawFeatures,
        sparseL2Vector = deduplicator.toL2SparseVector(deduped),
    )
    return TasteRankCandidateInput(
        content = content,
        watchStatus = if (isInLibrary) CandidateWatchStatus.IN_LIBRARY_PLANNED else CandidateWatchStatus.UNWATCHED,
        isInLibrary = isInLibrary,
        isFavorite = isInLibrary,
        isDismissed = isDismissed,
    )
}

fun TasteRankEngine.rankReadingCatalog(
    candidates: List<ReadingCatalogCandidate>,
    profile: TasteFusionProfile,
    limit: Int = 20,
    nowUtcMs: Long = System.currentTimeMillis(),
): TasteRankResult {
    if (candidates.isEmpty() || limit <= 0) {
        return rank(emptyList(), profile, TasteRankRequest(limit = 0))
    }
    val extractor = SemanticFeatureExtractor()
    val deduplicator = HierarchicalTaxonomyDeduplicator()
    val inputs = candidates
        .map { it.toReadingCandidateInput(extractor, deduplicator, nowUtcMs) }
    return rank(
        candidates = inputs,
        profile = profile,
        request = TasteRankRequest(
            limit = limit,
        ),
    )
}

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
