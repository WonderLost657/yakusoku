package tachiyomi.domain.contentsense.service

import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.tasterank.model.CandidateContentRepresentation
import tachiyomi.domain.tasterank.model.TasteRankCandidateInput
import tachiyomi.domain.tasterank.service.HierarchicalTaxonomyDeduplicator

fun Manga.workFeatures() = SemanticFeatureExtractor().extractFromStructuredGenres(
    genre.orEmpty().take(64),
    "manga-source:$source",
    ContentLevel.MANGA,
    readingKey(),
).filterNot { it.isSpoilerSensitive }.distinctBy { it.featureId }

fun Manga.readingCandidate(): TasteRankCandidateInput {
    val key = readingKey()
    val observations = workFeatures()
    val taxonomy = HierarchicalTaxonomyDeduplicator()
    val signals = taxonomy.deduplicate(observations)
    val classification = genre.orEmpty().map { it.trim().lowercase() }
        .filter { it in setOf("manga", "manhwa", "manhua") }.distinct().singleOrNull()
    return TasteRankCandidateInput(
        content = CandidateContentRepresentation(
            candidateId = key,
            canonicalAnimeKey = key,
            title = title,
            sourceId = source,
            franchiseRoot = key,
            format = classification,
            genres = genre.orEmpty(),
            rawObservations = observations,
            deduplicatedFeatures = signals,
            sparseL2Vector = taxonomy.toL2SparseVector(signals),
        ),
        isInLibrary = favorite,
    )
}
