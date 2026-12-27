package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.contentsense.service.readingCandidate
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.model.CandidateContentRepresentation
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata
import tachiyomi.domain.tasterank.model.CandidateWatchStatus
import tachiyomi.domain.tasterank.model.DeduplicatedFeatureSignal
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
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
): TasteRankCandidateInput = input(prepare(extractor, deduplicator, nowUtcMs))

internal data class ReadingFeatures(
    val raw: List<ContentFeatureObservation>,
    val signals: List<DeduplicatedFeatureSignal>,
    val vector: Map<String, Float>,
)

private fun ReadingCatalogCandidate.prepare(
    extractor: SemanticFeatureExtractor,
    deduplicator: HierarchicalTaxonomyDeduplicator,
    nowUtcMs: Long,
): ReadingFeatures {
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
    return ReadingFeatures(rawFeatures, deduped, deduplicator.toL2SparseVector(deduped))
}

internal fun ReadingCatalogCandidate.input(features: ReadingFeatures): TasteRankCandidateInput {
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
        deduplicatedFeatures = features.signals,
        franchiseRoot = normalizeMangaFranchiseRoot(title, candidateId),
        rawObservations = features.raw,
        sparseL2Vector = features.vector,
    )
    return TasteRankCandidateInput(
        content = content,
        watchStatus = if (isInLibrary) CandidateWatchStatus.IN_LIBRARY_PLANNED else CandidateWatchStatus.UNWATCHED,
        isInLibrary = isInLibrary,
        isFavorite = isInLibrary,
        isDismissed = isDismissed,
    )
}

internal fun normalizeMangaFranchiseRoot(title: String, fallbackId: String): String {
    var normalized = title.trim().lowercase()
    if (normalized.isBlank()) return fallbackId
    var prev: String
    do {
        prev = normalized
        val candidate = normalized
            .replace(Regex("""\s*[:\-–—]\s*re\b.*$"""), "")
            .replace(Regex("""\s+\bpart\s+\d+\b.*$"""), "")
            .replace(Regex("""\s+\bseason\s+\d+\b.*$"""), "")
            .replace(Regex("""\s+\bs\d+\b.*$"""), "")
            .replace(Regex("""\s+\b\d+(st|nd|rd|th)(\s+season)?\b.*$"""), "")
            .replace(Regex("""\s+\b(ii|iii|iv|v|vi|vii|viii|ix|x)\s*$"""), "")
            .replace(Regex("""\s+\d+\s*$"""), "")
            .replace(Regex("""\s*[:\-–—]\s*$"""), "")
            .trim()
        if (candidate.isNotBlank()) normalized = candidate
    } while (normalized != prev)
    val slug = normalized
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
        .trim()
    return slug.ifBlank { fallbackId }
}

fun TasteRankEngine.rankReadingCatalog(
    candidates: List<ReadingCatalogCandidate>,
    profile: TasteFusionProfile,
    limit: Int = 20,
    nowUtcMs: Long = System.currentTimeMillis(),
    engineMode: TasteRankEngineMode = TasteRankEngineMode.TASTERANK_STATISTICAL,
    modelArtifact: SerializedModelArtifact? = null,
): TasteRankResult {
    if (candidates.isEmpty() || limit <= 0) {
        return rank(emptyList(), profile, TasteRankRequest(limit = 0))
    }
    val extractor = SemanticFeatureExtractor()
    val deduplicator = HierarchicalTaxonomyDeduplicator()
    // Only genre-only rows share all extraction inputs. Never retain a profile or cross a refresh.
    val byGenres = HashMap<List<String>, ReadingFeatures>()
    val inputs = candidates.map { row ->
        val features = if (row.tags.isEmpty() && row.format.isNullOrBlank() && row.synopsis.isNullOrBlank()) {
            byGenres[row.genres] ?: row.prepare(extractor, deduplicator, nowUtcMs).also {
                if (byGenres.size < 128) byGenres[row.genres.toList()] = it
            }
        } else {
            row.prepare(extractor, deduplicator, nowUtcMs)
        }
        row.input(features)
    }
    return rank(
        candidates = inputs,
        profile = profile,
        request = TasteRankRequest(
            limit = limit,
        ),
        engineMode = engineMode,
        modelArtifact = modelArtifact,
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
