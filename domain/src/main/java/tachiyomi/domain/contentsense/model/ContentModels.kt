package tachiyomi.domain.contentsense.model

import kotlinx.serialization.Serializable

/**
 * LEVEL 2 — Character representation.
 */
@Serializable
enum class CharacterRole {
    PROTAGONIST,
    MAIN,
    SUPPORTING,
    ANTAGONIST,
    BACKGROUND,
    UNKNOWN,
}

@Serializable
data class CharacterRelationship(
    val targetCharacterId: String,
    val targetName: String,
    val relationKind: String,
    val confidence: Float = 0.5f,
)

@Serializable
data class CharacterContentProfile(
    val characterId: String,
    val canonicalAnimeKey: String,
    val name: String,
    val alternativeNames: List<String> = emptyList(),
    val role: CharacterRole = CharacterRole.UNKNOWN,
    val archetypes: List<String> = emptyList(),
    val traits: List<ContentFeatureObservation> = emptyList(),
    val motivations: List<String> = emptyList(),
    val capabilities: List<String> = emptyList(),
    val relationships: List<CharacterRelationship> = emptyList(),
    val importanceScore: Float = 0.5f,
    val isSpoilerSensitive: Boolean = false,
    val originKind: MetadataOriginKind = MetadataOriginKind.UNKNOWN,
    val confidence: Float = 0.5f,
    val refreshedAtUtcMs: Long = 0L,
)

/**
 * LEVEL 3 — Story arc representation.
 * Never fabricated: empty unless trustworthy arc metadata exists.
 */
@Serializable
data class StoryArcProfile(
    val arcId: String,
    val canonicalAnimeKey: String,
    val title: String,
    val description: String? = null,
    val startEpisodeNumber: Double? = null,
    val endEpisodeNumber: Double? = null,
    val episodeKeys: List<String> = emptyList(),
    val participatingCharacterIds: List<String> = emptyList(),
    val features: List<ContentFeatureObservation> = emptyList(),
    val isSpoilerSensitive: Boolean = true,
    val originKind: MetadataOriginKind = MetadataOriginKind.UNKNOWN,
    val confidence: Float = 0.5f,
    val refreshedAtUtcMs: Long = 0L,
)

/**
 * LEVEL 4 — Episode representation.
 * Episode features must be grounded in episode-level metadata, never blindly copied
 * from the show synopsis.
 */
@Serializable
data class EpisodeContentProfile(
    val episodeKey: String,
    val canonicalAnimeKey: String,
    val localEpisodeId: Long? = null,
    val episodeNumber: Double = -1.0,
    val isSpecial: Boolean = false,
    val title: String? = null,
    val synopsis: String? = null,
    val durationMs: Long? = null,
    val airdateUtcMs: Long? = null,
    val isFiller: Boolean = false,
    val storyArcId: String? = null,
    val participatingCharacterIds: List<String> = emptyList(),
    val features: List<ContentFeatureObservation> = emptyList(),
    val isSpoilerSensitive: Boolean = false,
    val originKind: MetadataOriginKind = MetadataOriginKind.UNKNOWN,
    val confidence: Float = 0.0f,
    val refreshedAtUtcMs: Long = 0L,
)

/**
 * LEVEL 5 — Scene representation.
 * Unknown scene characteristics are explicitly represented as [SceneType.UNKNOWN]
 * rather than fabricated.
 */
@Serializable
enum class SceneType {
    STRATEGIC_REVELATION,
    NEGOTIATION,
    PSYCHOLOGICAL_CONFRONTATION,
    INTELLECTUAL_COMPETITION,
    CHARACTER_DEVELOPMENT,
    EMOTIONAL_RECONCILIATION,
    ROMANTIC_INTERACTION,
    COMEDIC_SEQUENCE,
    EXPOSITION,
    ACTION_SEQUENCE,
    TRAINING_SEQUENCE,
    MYSTERY_REVELATION,
    WORLD_BUILDING,
    OPENING_ENDING_RECAP,
    UNKNOWN,
}

@Serializable
data class SceneContentAnnotation(
    val sceneId: String,
    val canonicalAnimeKey: String,
    val episodeKey: String,
    val referenceEditionKey: String? = null,
    val startPositionMs: Long,
    val endPositionMs: Long,
    val sceneType: SceneType = SceneType.UNKNOWN,
    val participatingCharacterIds: List<String> = emptyList(),
    val dialogueDerivedFeatures: List<ContentFeatureObservation> = emptyList(),
    val features: List<ContentFeatureObservation> = emptyList(),
    val timestampAlignmentConfidence: Float = 0.0f,
    val annotationConfidence: Float = 0.0f,
    val originKind: MetadataOriginKind = MetadataOriginKind.UNKNOWN,
    val evidenceRef: String? = null,
    val isSpoilerSensitive: Boolean = false,
    val refreshedAtUtcMs: Long = 0L,
) {
    val isValidInterval: Boolean
        get() = startPositionMs >= 0L && endPositionMs > startPositionMs

    val durationMs: Long
        get() = (endPositionMs - startPositionMs).coerceAtLeast(0L)

    fun overlaps(intervalStartMs: Long, intervalEndMs: Long): Boolean {
        if (!isValidInterval || intervalEndMs <= intervalStartMs) return false
        return startPositionMs < intervalEndMs && endPositionMs > intervalStartMs
    }
}

@Serializable
data class ContentCoverageSummary(
    val hasAnimeMetadata: Boolean = false,
    val hasSynopsis: Boolean = false,
    val characterCount: Int = 0,
    val arcCount: Int = 0,
    val episodeCount: Int = 0,
    val enrichedEpisodeCount: Int = 0,
    val sceneCount: Int = 0,
    val annotatedSceneEpisodeCount: Int = 0,
    val animeFeatureCount: Int = 0,
    val unknownDimensions: List<TaxonomyDimension> = emptyList(),
)

@Serializable
data class ContentCoverageStats(
    val animeProfileCount: Long = 0L,
    val characterCount: Long = 0L,
    val storyArcCount: Long = 0L,
    val episodeCount: Long = 0L,
    val enrichedEpisodeCount: Long = 0L,
    val sceneCount: Long = 0L,
    val annotatedSceneEpisodeCount: Long = 0L,
    val alignmentCount: Long = 0L,
    val attachmentCount: Long = 0L,
)

/**
 * LEVEL 1 — Anime representation + hierarchical links to Levels 2–5.
 */
@Serializable
data class AnimeContentProfile(
    val canonicalAnimeKey: String,
    val identity: CanonicalAnimeIdentity,
    val preferredTitle: String,
    val alternativeTitles: List<String> = emptyList(),
    val format: String? = null,
    val seasonName: String? = null,
    val seasonYear: Int? = null,
    val episodeCount: Int? = null,
    val episodeDurationMinutes: Int? = null,
    val sourceMaterial: String? = null,
    val isAdult: Boolean = false,
    val studios: List<String> = emptyList(),
    val genres: List<String> = emptyList(),
    val features: List<ContentFeatureObservation> = emptyList(),
    val sparseFeatureVector: Map<String, Float> = emptyMap(),
    val franchiseRelations: List<FranchiseRelationSummary> = emptyList(),
    val coverage: ContentCoverageSummary = ContentCoverageSummary(),
    val metadataVersion: Int = 1,
    val taxonomyVersion: Int = ContentTaxonomySchema.TAXONOMY_VERSION,
    val lastRefreshedUtcMs: Long = 0L,
) {
    fun visibleFeatures(includeSpoilers: Boolean = false): List<ContentFeatureObservation> {
        return features.filter {
            it.presenceState == FeaturePresenceState.PRESENT &&
                (includeSpoilers || !it.isSpoilerSensitive)
        }
    }

    fun cosineSimilarity(other: AnimeContentProfile): Float {
        if (sparseFeatureVector.isEmpty() || other.sparseFeatureVector.isEmpty()) return 0f
        var dot = 0.0
        for ((k, v) in sparseFeatureVector) {
            val ov = other.sparseFeatureVector[k] ?: continue
            dot += v * ov
        }
        return dot.toFloat().coerceIn(0f, 1f)
    }
}

@Serializable
data class HierarchicalAnimeContent(
    val anime: AnimeContentProfile,
    val characters: List<CharacterContentProfile> = emptyList(),
    val storyArcs: List<StoryArcProfile> = emptyList(),
    val episodes: List<EpisodeContentProfile> = emptyList(),
    val scenes: List<SceneContentAnnotation> = emptyList(),
) {
    fun scenesForEpisode(episodeKey: String): List<SceneContentAnnotation> {
        return scenes.filter { it.episodeKey == episodeKey && it.isValidInterval }
            .sortedBy { it.startPositionMs }
    }

    fun episodeByKey(episodeKey: String): EpisodeContentProfile? {
        return episodes.firstOrNull { it.episodeKey == episodeKey }
    }

    fun arcForEpisode(episodeKey: String, episodeNumber: Double? = null): StoryArcProfile? {
        return storyArcs.firstOrNull { arc ->
            episodeKey in arc.episodeKeys ||
                (
                    episodeNumber != null &&
                        arc.startEpisodeNumber != null &&
                        arc.endEpisodeNumber != null &&
                        episodeNumber >= arc.startEpisodeNumber &&
                        episodeNumber <= arc.endEpisodeNumber
                    )
        }
    }
}
