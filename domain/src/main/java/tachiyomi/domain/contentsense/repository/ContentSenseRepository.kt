package tachiyomi.domain.contentsense.repository

import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.BehaviourContentEvidenceAttachment
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.CharacterContentProfile
import tachiyomi.domain.contentsense.model.ContentCoverageStats
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.EpisodeContentProfile
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.StoryArcProfile

interface ContentSenseRepository {

    suspend fun upsertIdentity(identity: CanonicalAnimeIdentity)

    suspend fun getIdentity(canonicalAnimeKey: String): CanonicalAnimeIdentity?

    suspend fun getIdentityByLocalAnimeId(localAnimeId: Long): CanonicalAnimeIdentity?

    suspend fun saveHierarchicalContent(content: HierarchicalAnimeContent)

    suspend fun getAnimeProfile(canonicalAnimeKey: String): AnimeContentProfile?

    suspend fun getAnimeProfiles(animeKeys: List<String>): List<AnimeContentProfile> =
        animeKeys.mapNotNull { getAnimeProfile(it) }

    suspend fun getAllAnimeProfiles(): List<AnimeContentProfile>

    suspend fun getContentRefreshTimestamps(): Map<String, Long> = emptyMap()

    suspend fun getAllAnimeProfilesWithFeatures(): List<AnimeContentProfile> = getAllAnimeProfiles()

    suspend fun getHierarchicalContent(canonicalAnimeKey: String): HierarchicalAnimeContent?

    suspend fun getCharactersForAnime(canonicalAnimeKey: String): List<CharacterContentProfile>

    suspend fun getStoryArcsForAnime(canonicalAnimeKey: String): List<StoryArcProfile>

    suspend fun getEpisodesForAnime(canonicalAnimeKey: String): List<EpisodeContentProfile>

    suspend fun getEpisodeProfile(episodeKey: String): EpisodeContentProfile?

    suspend fun upsertScenes(scenes: List<SceneContentAnnotation>)

    suspend fun getScenesForEpisode(episodeKey: String): List<SceneContentAnnotation>

    suspend fun getScenesForAnime(canonicalAnimeKey: String): List<SceneContentAnnotation>

    suspend fun upsertTimelineAlignment(alignment: EditionTimelineAlignment)

    suspend fun getTimelineAlignment(
        episodeKey: String,
        observedEditionKey: String,
        referenceEditionKey: String,
    ): EditionTimelineAlignment?

    suspend fun replaceBehaviourAttachmentsForAnime(
        canonicalAnimeKey: String,
        attachments: List<BehaviourContentEvidenceAttachment>,
    )

    suspend fun getBehaviourAttachmentsForAnime(canonicalAnimeKey: String): List<BehaviourContentEvidenceAttachment>

    suspend fun getAllBehaviourAttachments(): List<BehaviourContentEvidenceAttachment>

    suspend fun deleteBehaviourAttachmentsForAnime(canonicalAnimeKey: String)

    suspend fun clearAllBehaviourAttachments()

    suspend fun getCoverageStats(): ContentCoverageStats
}
