package tachiyomi.domain.tasterank.service

import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentIdentityResolver
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.SeasonAdaptationType
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.tasterank.model.CandidateContentRepresentation
import tachiyomi.domain.tasterank.model.CandidateLanguageMetadata

/**
 * Raw metadata input for constructing a [CandidateContentRepresentation] without
 * coupling domain logic to UI classes (`HomeMediaItem` lives in `:app`).
 */
data class RawCandidateMetadata(
    val candidateId: String,
    val canonicalAnimeKey: String,
    val title: String,
    val anilistId: Int? = null,
    val localAnimeId: Long? = null,
    val sourceId: Long? = null,
    val format: String? = null,
    val year: Int? = null,
    val seasonName: String? = null,
    val isAiring: Boolean = false,
    val isAdult: Boolean = false,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val synopsis: String? = null,
    val communityScoreNormalized: Float? = null,
    val seasonOrdinal: Int? = null,
    val adaptationTypeHint: SeasonAdaptationType? = null,
    val languageMetadata: CandidateLanguageMetadata = CandidateLanguageMetadata(),
    val hierarchicalContent: HierarchicalAnimeContent? = null,
)

/**
 * Constructs normalized, provenance-preserving [CandidateContentRepresentation]s
 * from cached ContentSense profiles and fallback structured/synopsis extraction.
 *
 * Never invents missing features, character traits, scene annotations, or dub availability.
 */
class CandidateContentNormalizer(
    private val semanticExtractor: SemanticFeatureExtractor = SemanticFeatureExtractor(),
    private val deduplicator: HierarchicalTaxonomyDeduplicator = HierarchicalTaxonomyDeduplicator(),
) {

    fun normalize(
        raw: RawCandidateMetadata,
        includeSpoilers: Boolean = false,
        nowUtcMs: Long = 0L,
    ): CandidateContentRepresentation {
        val hc = raw.hierarchicalContent
        val animeProfile = hc?.anime

        val rawObservations = mutableListOf<ContentFeatureObservation>()
        var hasStructuredTags = false

        if (animeProfile != null && animeProfile.features.isNotEmpty()) {
            rawObservations.addAll(animeProfile.visibleFeatures(includeSpoilers))
            hasStructuredTags = animeProfile.features.any {
                it.provenance.extractionMethod ==
                    tachiyomi.domain.contentsense.model.ExtractionMethod.STRUCTURED_TAG_MAP
            }
        } else {
            // Deterministic extraction from known genres & synopsis only (never fabricates)
            val genresToExtract = animeProfile?.genres?.ifEmpty { raw.genres } ?: raw.genres
            if (genresToExtract.isNotEmpty()) {
                rawObservations.addAll(
                    semanticExtractor.extractFromStructuredGenres(
                        genres = genresToExtract,
                        sourceId = "tasterank_candidate_genres",
                        level = ContentLevel.ANIME,
                        refreshedAtUtcMs = nowUtcMs,
                    ),
                )
            }
            if (!raw.synopsis.isNullOrBlank()) {
                rawObservations.addAll(
                    semanticExtractor.extractFromText(
                        text = raw.synopsis,
                        sourceId = "tasterank_candidate_synopsis",
                        level = ContentLevel.ANIME,
                        refreshedAtUtcMs = nowUtcMs,
                    ),
                )
            }
        }

        // Format feature if known and not already present
        val effectiveFormat = animeProfile?.format ?: raw.format
        if (!effectiveFormat.isNullOrBlank() &&
            rawObservations.none { it.dimension == TaxonomyDimension.FORMAT_STRUCTURE }
        ) {
            rawObservations.addAll(
                semanticExtractor.extractFromStructuredGenres(
                    genres = listOf(effectiveFormat),
                    sourceId = "tasterank_candidate_format",
                    level = ContentLevel.ANIME,
                    refreshedAtUtcMs = nowUtcMs,
                ),
            )
        }

        val consolidated = ContentFeatureObservation.consolidate(rawObservations)
        val deduped = deduplicator.deduplicate(consolidated, includeSpoilers = includeSpoilers)
        val sparseVec = deduplicator.toL2SparseVector(deduped)

        val characters = hc?.characters.orEmpty().filter { includeSpoilers || !it.isSpoilerSensitive }
        val characterIds = characters.map { it.characterId }.distinct()
        val characterArchetypes = characters.flatMap {
            it.archetypes
        }.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct()

        // Also include verified episode/scene-level coverage counts without fabricating scene features
        val verifiedSceneCount = hc?.scenes?.count {
            it.annotationConfidence >= 0.40f && it.timestampAlignmentConfidence >= 0.50f
        } ?: animeProfile?.coverage?.sceneCount ?: 0

        val episodeFeatureCount = hc?.episodes?.sumOf { it.features.size } ?: 0

        val presentDimensions = deduped.mapTo(HashSet()) { it.dimension }
        val coreDimensionCount = 6f // GENRE, NARRATIVE_THEME, CHARACTER_TRAIT, STORYTELLING, SETTING, TONE_MOOD
        val coveredCoreDimensions = presentDimensions.count {
            it != TaxonomyDimension.FORMAT_STRUCTURE && it != TaxonomyDimension.SCENE_CHARACTERISTIC
        }
        val coverage = (coveredCoreDimensions / coreDimensionCount).coerceIn(0f, 1f)
        val meanConf = if (deduped.isNotEmpty()) {
            deduped.map { it.confidence }.average().toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }

        val franchiseRoot = animeProfile?.identity?.franchiseRoot
            ?: ContentIdentityResolver.extractFranchiseRoot(raw.title)

        val adaptationType = raw.adaptationTypeHint
            ?: animeProfile?.identity?.seasonAdaptationType
            ?: inferAdaptationType(raw.title, effectiveFormat)

        val seasonOrd = raw.seasonOrdinal
            ?: animeProfile?.identity?.seasonOrdinal

        return CandidateContentRepresentation(
            candidateId = raw.candidateId,
            canonicalAnimeKey = raw.canonicalAnimeKey,
            title = animeProfile?.preferredTitle?.takeIf { it.isNotBlank() } ?: raw.title,
            anilistId = raw.anilistId ?: animeProfile?.identity?.anilistId,
            localAnimeId = raw.localAnimeId ?: animeProfile?.identity?.localAnimeId,
            sourceId = raw.sourceId ?: animeProfile?.identity?.sourceId,
            format = effectiveFormat,
            seasonAdaptationType = adaptationType,
            seasonOrdinal = seasonOrd,
            franchiseRoot = franchiseRoot,
            year = animeProfile?.seasonYear ?: raw.year,
            seasonName = animeProfile?.seasonName ?: raw.seasonName,
            isAiring = raw.isAiring,
            isAdult = animeProfile?.isAdult ?: raw.isAdult,
            studios = animeProfile?.studios?.ifEmpty { raw.studios } ?: raw.studios,
            genres = animeProfile?.genres?.ifEmpty { raw.genres } ?: raw.genres,
            communityScoreNormalized = raw.communityScoreNormalized,
            rawObservations = consolidated,
            deduplicatedFeatures = deduped,
            sparseL2Vector = sparseVec,
            characterIds = characterIds,
            characterArchetypes = characterArchetypes,
            franchiseRelations = animeProfile?.franchiseRelations.orEmpty(),
            languageMetadata = raw.languageMetadata,
            hasSynopsis = !raw.synopsis.isNullOrBlank() || (animeProfile?.coverage?.hasSynopsis == true),
            hasStructuredTags = hasStructuredTags,
            episodeFeatureCount = episodeFeatureCount,
            verifiedSceneCount = verifiedSceneCount,
            metadataCoverage = coverage,
            meanFeatureConfidence = meanConf,
        )
    }

    private fun inferAdaptationType(title: String, format: String?): SeasonAdaptationType {
        val fmt = format?.uppercase()?.trim()
        return when {
            fmt == "MOVIE" -> SeasonAdaptationType.MOVIE
            fmt == "OVA" -> SeasonAdaptationType.OVA
            fmt == "ONA" -> SeasonAdaptationType.ONA
            fmt == "SPECIAL" -> SeasonAdaptationType.SPECIAL
            fmt == "TV_SHORT" -> SeasonAdaptationType.TV_SHORT
            Regex("""(?i)\b(remake|brotherhood|reboot)\b""").containsMatchIn(title) -> SeasonAdaptationType.REMAKE
            Regex("""(?i)\b(ova|oad)\b""").containsMatchIn(title) -> SeasonAdaptationType.OVA
            Regex("""(?i)\b(movie|film|gekijouban)\b""").containsMatchIn(title) -> SeasonAdaptationType.MOVIE
            Regex("""(?i)\bspecial\b""").containsMatchIn(title) -> SeasonAdaptationType.SPECIAL
            fmt == "TV" -> SeasonAdaptationType.TV
            else -> SeasonAdaptationType.UNKNOWN
        }
    }
}
