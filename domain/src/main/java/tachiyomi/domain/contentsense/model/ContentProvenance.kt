package tachiyomi.domain.contentsense.model

import kotlinx.serialization.Serializable

@Serializable
enum class ContentLevel {
    ANIME,
    CHARACTER,
    STORY_ARC,
    EPISODE,
    SCENE,
    MANGA,
}

@Serializable
enum class MetadataOriginKind {
    PROVIDER_STRUCTURED,
    PROVIDER_TEXTUAL,
    USER_ANNOTATION,
    DETERMINISTIC_EXTRACTED,
    MODEL_INFERRED,
    UNVERIFIED,
    UNKNOWN,
}

@Serializable
enum class ExtractionMethod {
    GENRE_DIRECT_MAP,
    STRUCTURED_TAG_MAP,
    PHRASE_PATTERN_RULE,
    SPARSE_TFIDF_SCORER,
    CHARACTER_ROLE_MAP,
    SUBTITLE_CUE_HEURISTIC,
    MANUAL_USER_ANNOTATION,
    COMPACT_LINEAR_CLASSIFIER,
    UNKNOWN,
}

@Serializable
data class MetadataProvenance(
    val sourceId: String,
    val originKind: MetadataOriginKind,
    val extractionMethod: ExtractionMethod,
    val metadataVersion: Int = 1,
    val lastRefreshedUtcMs: Long,
    val applicableLevel: ContentLevel,
    val evidenceRef: String? = null,
    val rawTagRank: Int? = null,
) {
    val isInferredOrUnverified: Boolean
        get() = originKind == MetadataOriginKind.MODEL_INFERRED ||
            originKind == MetadataOriginKind.UNVERIFIED ||
            originKind == MetadataOriginKind.UNKNOWN
}

/**
 * Neutral observation of a content characteristic at a given level.
 *
 * - [relevance]: how central the feature is to the content [0.0, 1.0]
 * - [confidence]: how trustworthy the evidence for this feature is [0.0, 1.0]
 * - Both are strictly independent of any user preference.
 */
@Serializable
data class ContentFeatureObservation(
    val featureId: String,
    val dimension: TaxonomyDimension,
    val relevance: Float,
    val confidence: Float,
    val presenceState: FeaturePresenceState = FeaturePresenceState.PRESENT,
    val provenance: MetadataProvenance,
    val isSpoilerSensitive: Boolean = false,
    val hasContradiction: Boolean = false,
    val contradictorySourceRefs: List<String> = emptyList(),
) {
    init {
        require(relevance in 0f..1f) { "Relevance out of [0,1]: $relevance" }
        require(confidence in 0f..1f) { "Confidence out of [0,1]: $confidence" }
    }

    companion object {
        /**
         * Consolidates multiple observations of the same feature without discarding
         * contradictions or promoting inferred traits into verified facts.
         */
        fun consolidate(observations: List<ContentFeatureObservation>): List<ContentFeatureObservation> {
            if (observations.isEmpty()) return emptyList()
            return observations.groupBy { it.featureId }.values.map { group ->
                if (group.size == 1) return@map group.single()
                val sorted = group.sortedWith(
                    compareByDescending<ContentFeatureObservation> { originPriority(it.provenance.originKind) }
                        .thenByDescending { it.confidence }
                        .thenByDescending { it.relevance },
                )
                val primary = sorted.first()
                val hasPresent = group.any { it.presenceState == FeaturePresenceState.PRESENT }
                val hasNegated = group.any { it.presenceState == FeaturePresenceState.NEGATED_IN_TEXT }
                val relSpread = (group.maxOf { it.relevance } - group.minOf { it.relevance }) >= 0.45f
                val contradictory = (hasPresent && hasNegated) || relSpread
                val otherRefs = if (contradictory) {
                    group.drop(1).mapNotNull { it.provenance.evidenceRef ?: it.provenance.sourceId }.distinct()
                } else {
                    emptyList()
                }
                val adjustedConfidence = if (contradictory) {
                    (primary.confidence * 0.70f).coerceIn(0f, 1f)
                } else {
                    primary.confidence
                }
                primary.copy(
                    confidence = adjustedConfidence,
                    isSpoilerSensitive = group.any { it.isSpoilerSensitive },
                    hasContradiction = contradictory || group.any { it.hasContradiction },
                    contradictorySourceRefs = (primary.contradictorySourceRefs + otherRefs).distinct(),
                )
            }
        }

        private fun originPriority(kind: MetadataOriginKind): Int = when (kind) {
            MetadataOriginKind.USER_ANNOTATION -> 6
            MetadataOriginKind.PROVIDER_STRUCTURED -> 5
            MetadataOriginKind.DETERMINISTIC_EXTRACTED -> 4
            MetadataOriginKind.PROVIDER_TEXTUAL -> 3
            MetadataOriginKind.MODEL_INFERRED -> 2
            MetadataOriginKind.UNVERIFIED -> 1
            MetadataOriginKind.UNKNOWN -> 0
        }
    }
}
