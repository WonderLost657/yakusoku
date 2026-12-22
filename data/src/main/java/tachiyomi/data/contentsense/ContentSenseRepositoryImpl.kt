package tachiyomi.data.contentsense

import dataanime.Cs_anime_identities
import dataanime.Cs_anime_profiles
import dataanime.Cs_behaviour_evidence_attachments
import dataanime.Cs_characters
import dataanime.Cs_content_features
import dataanime.Cs_episodes
import dataanime.Cs_scenes
import dataanime.Cs_story_arcs
import dataanime.Cs_timeline_alignments
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.data.handlers.anime.AnimeDatabaseHandler
import tachiyomi.domain.contentsense.model.AlignmentAnchor
import tachiyomi.domain.contentsense.model.AlignmentStrategy
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.BehaviourContentEvidenceAttachment
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.CharacterContentProfile
import tachiyomi.domain.contentsense.model.CharacterRelationship
import tachiyomi.domain.contentsense.model.CharacterRole
import tachiyomi.domain.contentsense.model.ContentCoverageStats
import tachiyomi.domain.contentsense.model.ContentCoverageSummary
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.EditionTimelineAlignment
import tachiyomi.domain.contentsense.model.EpisodeContentProfile
import tachiyomi.domain.contentsense.model.ExtractionMethod
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.FranchiseRelationSummary
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.IdentityMatchConfidence
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.MetadataProvenance
import tachiyomi.domain.contentsense.model.ObservedInteractionKind
import tachiyomi.domain.contentsense.model.SceneContentAnnotation
import tachiyomi.domain.contentsense.model.SceneType
import tachiyomi.domain.contentsense.model.SeasonAdaptationType
import tachiyomi.domain.contentsense.model.StoryArcProfile
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.ytie.model.EvidenceQuality
import tachiyomi.domain.ytie.model.YtieContentRef

class ContentSenseRepositoryImpl(
    private val handler: AnimeDatabaseHandler,
) : ContentSenseRepository {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    override suspend fun upsertIdentity(identity: CanonicalAnimeIdentity) {
        handler.await {
            upsertIdentityInternal(ytie_contentsenseQueries, identity)
        }
    }

    override suspend fun getIdentity(canonicalAnimeKey: String): CanonicalAnimeIdentity? {
        return handler.awaitOneOrNull {
            ytie_contentsenseQueries.getIdentity(canonicalAnimeKey)
        }?.toDomain()
    }

    override suspend fun getIdentityByLocalAnimeId(localAnimeId: Long): CanonicalAnimeIdentity? {
        return handler.awaitOneOrNull {
            ytie_contentsenseQueries.getIdentityByLocalAnimeId(localAnimeId)
        }?.toDomain()
    }

    override suspend fun saveHierarchicalContent(content: HierarchicalAnimeContent) {
        handler.await(inTransaction = true) {
            val q = ytie_contentsenseQueries
            val anime = content.anime
            val animeKey = anime.canonicalAnimeKey

            upsertIdentityInternal(q, anime.identity)
            q.upsertAnimeProfile(
                canonicalAnimeKey = animeKey,
                preferredTitle = anime.preferredTitle,
                altTitlesJson = json.encodeToString(anime.alternativeTitles),
                format = anime.format,
                seasonName = anime.seasonName,
                seasonYear = anime.seasonYear?.toLong(),
                episodeCount = anime.episodeCount?.toLong(),
                episodeDurationMinutes = anime.episodeDurationMinutes?.toLong(),
                sourceMaterial = anime.sourceMaterial,
                isAdult = if (anime.isAdult) 1L else 0L,
                studiosJson = json.encodeToString(anime.studios),
                genresJson = json.encodeToString(anime.genres),
                sparseVectorJson = json.encodeToString(anime.sparseFeatureVector),
                relationsJson = json.encodeToString(anime.franchiseRelations),
                coverageJson = json.encodeToString(anime.coverage),
                metadataVersion = anime.metadataVersion.toLong(),
                taxonomyVersion = anime.taxonomyVersion.toLong(),
                lastRefreshedUtc = anime.lastRefreshedUtcMs,
                syncUpdatedAt = anime.lastRefreshedUtcMs,
            )

            q.deleteFeaturesForAnime(animeKey)
            for (obs in anime.features) {
                val obsId = "obs:${YtieContentRef.sha256(
                    "$animeKey|ANIME|$animeKey|${obs.featureId}|${obs.provenance.sourceId}",
                ).take(24)}"
                q.upsertContentFeature(
                    observationId = obsId,
                    canonicalAnimeKey = animeKey,
                    targetLevel = ContentLevel.ANIME.name,
                    targetKey = animeKey,
                    featureId = obs.featureId,
                    dimension = obs.dimension.name,
                    relevance = obs.relevance.toDouble(),
                    confidence = obs.confidence.toDouble(),
                    presenceState = obs.presenceState.name,
                    originKind = obs.provenance.originKind.name,
                    extractionMethod = obs.provenance.extractionMethod.name,
                    sourceId = obs.provenance.sourceId,
                    evidenceRef = obs.provenance.evidenceRef,
                    rawTagRank = obs.provenance.rawTagRank?.toLong(),
                    isSpoilerSensitive = if (obs.isSpoilerSensitive) 1L else 0L,
                    hasContradiction = if (obs.hasContradiction) 1L else 0L,
                    contradictoryRefsJson = json.encodeToString(obs.contradictorySourceRefs),
                    metadataVersion = obs.provenance.metadataVersion.toLong(),
                    refreshedAtUtc = obs.provenance.lastRefreshedUtcMs,
                )
            }

            q.deleteCharactersForAnime(animeKey)
            for (c in content.characters) {
                q.upsertCharacter(
                    characterId = c.characterId,
                    canonicalAnimeKey = c.canonicalAnimeKey,
                    name = c.name,
                    altNamesJson = json.encodeToString(c.alternativeNames),
                    role = c.role.name,
                    archetypesJson = json.encodeToString(c.archetypes),
                    traitsJson = json.encodeToString(c.traits),
                    motivationsJson = json.encodeToString(c.motivations),
                    capabilitiesJson = json.encodeToString(c.capabilities),
                    relationshipsJson = json.encodeToString(c.relationships),
                    importanceScore = c.importanceScore.toDouble(),
                    isSpoilerSensitive = if (c.isSpoilerSensitive) 1L else 0L,
                    originKind = c.originKind.name,
                    confidence = c.confidence.toDouble(),
                    refreshedAtUtc = c.refreshedAtUtcMs,
                )
            }

            q.deleteStoryArcsForAnime(animeKey)
            for (arc in content.storyArcs) {
                q.upsertStoryArc(
                    arcId = arc.arcId,
                    canonicalAnimeKey = arc.canonicalAnimeKey,
                    title = arc.title,
                    description = arc.description,
                    startEpisodeNumber = arc.startEpisodeNumber,
                    endEpisodeNumber = arc.endEpisodeNumber,
                    episodeKeysJson = json.encodeToString(arc.episodeKeys),
                    participatingCharsJson = json.encodeToString(arc.participatingCharacterIds),
                    featuresJson = json.encodeToString(arc.features),
                    isSpoilerSensitive = if (arc.isSpoilerSensitive) 1L else 0L,
                    originKind = arc.originKind.name,
                    confidence = arc.confidence.toDouble(),
                    refreshedAtUtc = arc.refreshedAtUtcMs,
                )
            }

            q.deleteEpisodesForAnime(animeKey)
            for (ep in content.episodes) {
                q.upsertEpisode(
                    episodeKey = ep.episodeKey,
                    canonicalAnimeKey = ep.canonicalAnimeKey,
                    localEpisodeId = ep.localEpisodeId,
                    episodeNumber = ep.episodeNumber,
                    isSpecial = if (ep.isSpecial) 1L else 0L,
                    title = ep.title,
                    synopsis = ep.synopsis,
                    durationMs = ep.durationMs,
                    airdateUtc = ep.airdateUtcMs,
                    isFiller = if (ep.isFiller) 1L else 0L,
                    arcId = ep.storyArcId,
                    participatingCharsJson = json.encodeToString(ep.participatingCharacterIds),
                    featuresJson = json.encodeToString(ep.features),
                    isSpoilerSensitive = if (ep.isSpoilerSensitive) 1L else 0L,
                    originKind = ep.originKind.name,
                    confidence = ep.confidence.toDouble(),
                    refreshedAtUtc = ep.refreshedAtUtcMs,
                )
            }

            for (scene in content.scenes.filter { it.isValidInterval }) {
                upsertSceneInternal(q, scene)
            }
        }
    }

    override suspend fun getAnimeProfile(canonicalAnimeKey: String): AnimeContentProfile? {
        return handler.await {
            val q = ytie_contentsenseQueries
            val row = q.getAnimeProfile(canonicalAnimeKey).executeAsOneOrNull() ?: return@await null
            val identity = q.getIdentity(canonicalAnimeKey).executeAsOneOrNull()?.toDomain()
                ?: CanonicalAnimeIdentity(canonicalAnimeKey = canonicalAnimeKey)
            val features = q.getFeaturesForTarget(canonicalAnimeKey, ContentLevel.ANIME.name, canonicalAnimeKey)
                .executeAsList()
                .map { it.toDomain() }
            row.toDomain(identity, features)
        }
    }

    override suspend fun getAnimeProfiles(animeKeys: List<String>): List<AnimeContentProfile> = handler.await {
        val queries = ytie_contentsenseQueries
        animeKeys.distinct().chunked(256).flatMap { batch ->
            val features = queries.getAnimeLevelFeaturesByKeys(batch).executeAsList().groupBy { it.canonical_anime_key }
            queries.getAnimeProfilesByKeys(batch).executeAsList().map { row ->
                row.toDomain(
                    CanonicalAnimeIdentity(canonicalAnimeKey = row.canonical_anime_key),
                    features[row.canonical_anime_key].orEmpty().map { it.toDomain() },
                )
            }
        }
    }

    override suspend fun getAllAnimeProfiles(): List<AnimeContentProfile> {
        return getAllAnimeProfilesWithFeatures()
    }

    override suspend fun getContentRefreshTimestamps(): Map<String, Long> {
        return handler.awaitList {
            ytie_contentsenseQueries.getContentRefreshTimestamps()
        }.associate { it.canonical_anime_key to it.last_refreshed_utc }
    }

    override suspend fun getAllAnimeProfilesWithFeatures(): List<AnimeContentProfile> {
        return handler.await {
            val q = ytie_contentsenseQueries
            val profiles = q.getAllAnimeProfiles().executeAsList()
            val featuresByAnime = q.getAllAnimeLevelFeatures().executeAsList()
                .groupBy { it.canonical_anime_key }
            profiles.map { row ->
                val features = featuresByAnime[row.canonical_anime_key].orEmpty().map { it.toDomain() }
                row.toDomain(CanonicalAnimeIdentity(canonicalAnimeKey = row.canonical_anime_key), features)
            }
        }
    }

    override suspend fun getHierarchicalContent(canonicalAnimeKey: String): HierarchicalAnimeContent? {
        return handler.await {
            val q = ytie_contentsenseQueries
            val profileRow = q.getAnimeProfile(canonicalAnimeKey).executeAsOneOrNull() ?: return@await null
            val identity = q.getIdentity(canonicalAnimeKey).executeAsOneOrNull()?.toDomain()
                ?: CanonicalAnimeIdentity(canonicalAnimeKey = canonicalAnimeKey)
            val features = q.getFeaturesForTarget(canonicalAnimeKey, ContentLevel.ANIME.name, canonicalAnimeKey)
                .executeAsList()
                .map { it.toDomain() }
            val animeProfile = profileRow.toDomain(identity, features)
            val characters = q.getCharactersForAnime(canonicalAnimeKey).executeAsList().map { it.toDomain() }
            val arcs = q.getStoryArcsForAnime(canonicalAnimeKey).executeAsList().map { it.toDomain() }
            val episodes = q.getEpisodesForAnime(canonicalAnimeKey).executeAsList().map { it.toDomain() }
            val scenes = q.getScenesForAnime(canonicalAnimeKey).executeAsList().map { it.toDomain() }
            HierarchicalAnimeContent(
                anime = animeProfile,
                characters = characters,
                storyArcs = arcs,
                episodes = episodes,
                scenes = scenes,
            )
        }
    }

    override suspend fun getCharactersForAnime(canonicalAnimeKey: String): List<CharacterContentProfile> {
        return handler.awaitList {
            ytie_contentsenseQueries.getCharactersForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getStoryArcsForAnime(canonicalAnimeKey: String): List<StoryArcProfile> {
        return handler.awaitList {
            ytie_contentsenseQueries.getStoryArcsForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getEpisodesForAnime(canonicalAnimeKey: String): List<EpisodeContentProfile> {
        return handler.awaitList {
            ytie_contentsenseQueries.getEpisodesForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getEpisodeProfile(episodeKey: String): EpisodeContentProfile? {
        return handler.awaitOneOrNull {
            ytie_contentsenseQueries.getEpisodeByKey(episodeKey)
        }?.toDomain()
    }

    override suspend fun upsertScenes(scenes: List<SceneContentAnnotation>) {
        val valid = scenes.filter { it.isValidInterval }
        if (valid.isEmpty()) return
        handler.await(inTransaction = true) {
            val q = ytie_contentsenseQueries
            for (scene in valid) {
                upsertSceneInternal(q, scene)
            }
        }
    }

    override suspend fun getScenesForEpisode(episodeKey: String): List<SceneContentAnnotation> {
        return handler.awaitList {
            ytie_contentsenseQueries.getScenesForEpisode(episodeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getScenesForAnime(canonicalAnimeKey: String): List<SceneContentAnnotation> {
        return handler.awaitList {
            ytie_contentsenseQueries.getScenesForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun upsertTimelineAlignment(alignment: EditionTimelineAlignment) {
        handler.await {
            ytie_contentsenseQueries.upsertTimelineAlignment(
                alignmentId = alignment.alignmentId,
                canonicalAnimeKey = alignment.canonicalAnimeKey,
                episodeKey = alignment.episodeKey,
                observedEditionKey = alignment.observedEditionKey,
                referenceEditionKey = alignment.referenceEditionKey,
                strategy = alignment.strategy.name,
                offsetMs = alignment.offsetMs,
                scaleFactor = alignment.scaleFactor.toDouble(),
                anchorsJson = json.encodeToString(alignment.piecewiseAnchors),
                confidence = alignment.confidence.toDouble(),
                reason = alignment.reason,
                updatedAtUtc = alignment.updatedAtUtcMs,
            )
        }
    }

    override suspend fun getTimelineAlignment(
        episodeKey: String,
        observedEditionKey: String,
        referenceEditionKey: String,
    ): EditionTimelineAlignment? {
        return handler.awaitOneOrNull {
            ytie_contentsenseQueries.getTimelineAlignment(episodeKey, observedEditionKey, referenceEditionKey)
        }?.toDomain()
    }

    override suspend fun replaceBehaviourAttachmentsForAnime(
        canonicalAnimeKey: String,
        attachments: List<BehaviourContentEvidenceAttachment>,
    ) {
        handler.await(inTransaction = true) {
            val q = ytie_contentsenseQueries
            q.deleteAttachmentsForAnime(canonicalAnimeKey)
            for (att in attachments) {
                q.upsertAttachment(
                    attachmentId = att.attachmentId,
                    canonicalAnimeKey = att.canonicalAnimeKey,
                    episodeKey = att.episodeKey,
                    sceneId = att.sceneId,
                    behaviouralEvidenceId = att.behaviouralEvidenceId,
                    contentLevel = att.contentLevel.name,
                    contentFeatureId = att.contentFeatureId,
                    observedInteraction = att.observedInteraction.name,
                    mediaIntervalStartMs = att.mediaIntervalStartMs,
                    mediaIntervalEndMs = att.mediaIntervalEndMs,
                    alignmentStrategy = att.alignmentStrategy.name,
                    contentConfidence = att.contentConfidence.toDouble(),
                    alignmentConfidence = att.alignmentConfidence.toDouble(),
                    behaviouralEvidenceQuality = att.behaviouralEvidenceQuality.name,
                    createdAtUtc = att.createdAtUtcMs,
                )
            }
        }
    }

    override suspend fun getBehaviourAttachmentsForAnime(
        canonicalAnimeKey: String,
    ): List<BehaviourContentEvidenceAttachment> {
        return handler.awaitList {
            ytie_contentsenseQueries.getAttachmentsForAnime(canonicalAnimeKey)
        }.map { it.toDomain() }
    }

    override suspend fun getAllBehaviourAttachments(): List<BehaviourContentEvidenceAttachment> {
        return handler.awaitList {
            ytie_contentsenseQueries.getAllAttachments()
        }.map { it.toDomain() }
    }

    override suspend fun deleteBehaviourAttachmentsForAnime(canonicalAnimeKey: String) {
        handler.await {
            ytie_contentsenseQueries.deleteAttachmentsForAnime(canonicalAnimeKey)
        }
    }

    override suspend fun clearAllBehaviourAttachments() {
        handler.await {
            ytie_contentsenseQueries.clearAllAttachments()
        }
    }

    override suspend fun getCoverageStats(): ContentCoverageStats {
        return handler.await {
            val q = ytie_contentsenseQueries
            ContentCoverageStats(
                animeProfileCount = q.countAnimeProfiles().executeAsOne(),
                characterCount = q.countCharacters().executeAsOne(),
                storyArcCount = q.countStoryArcs().executeAsOne(),
                episodeCount = q.countEpisodes().executeAsOne(),
                enrichedEpisodeCount = q.countEnrichedEpisodes().executeAsOne(),
                sceneCount = q.countScenes().executeAsOne(),
                annotatedSceneEpisodeCount = q.countAnnotatedSceneEpisodes().executeAsOne(),
                alignmentCount = q.countAlignments().executeAsOne(),
                attachmentCount = q.countAttachments().executeAsOne(),
            )
        }
    }

    private fun upsertIdentityInternal(
        q: dataanime.Ytie_contentsenseQueries,
        id: CanonicalAnimeIdentity,
    ) {
        q.upsertIdentity(
            canonicalAnimeKey = id.canonicalAnimeKey,
            anilistId = id.anilistId?.toLong(),
            malId = id.malId?.toLong(),
            kitsuId = id.kitsuId,
            anidbId = id.anidbId,
            tvdbId = id.tvdbId?.toLong(),
            imdbId = id.imdbId,
            localAnimeId = id.localAnimeId,
            sourceId = id.sourceId,
            providerAnimeKey = id.providerAnimeKey,
            franchiseRoot = id.franchiseRoot,
            seasonAdaptationType = id.seasonAdaptationType.name,
            seasonOrdinal = id.seasonOrdinal?.toLong(),
            matchConfidence = id.matchConfidence.name,
            matchReason = id.matchReason,
            isUncertain = if (id.isUncertain) 1L else 0L,
            updatedAtUtc = id.updatedAtUtcMs,
            schemaVersion = id.schemaVersion.toLong(),
        )
    }

    private fun upsertSceneInternal(
        q: dataanime.Ytie_contentsenseQueries,
        scene: SceneContentAnnotation,
    ) {
        q.upsertScene(
            sceneId = scene.sceneId,
            canonicalAnimeKey = scene.canonicalAnimeKey,
            episodeKey = scene.episodeKey,
            referenceEditionKey = scene.referenceEditionKey,
            startPosMs = scene.startPositionMs,
            endPosMs = scene.endPositionMs,
            sceneType = scene.sceneType.name,
            participatingCharsJson = json.encodeToString(scene.participatingCharacterIds),
            dialogueFeaturesJson = json.encodeToString(scene.dialogueDerivedFeatures),
            featuresJson = json.encodeToString(scene.features),
            timestampAlignmentConfidence = scene.timestampAlignmentConfidence.toDouble(),
            annotationConfidence = scene.annotationConfidence.toDouble(),
            originKind = scene.originKind.name,
            evidenceRef = scene.evidenceRef,
            isSpoilerSensitive = if (scene.isSpoilerSensitive) 1L else 0L,
            refreshedAtUtc = scene.refreshedAtUtcMs,
        )
    }

    private fun Cs_anime_identities.toDomain() = CanonicalAnimeIdentity(
        canonicalAnimeKey = canonical_anime_key,
        anilistId = anilist_id?.toInt(),
        malId = mal_id?.toInt(),
        kitsuId = kitsu_id,
        anidbId = anidb_id,
        tvdbId = tvdb_id?.toInt(),
        imdbId = imdb_id,
        localAnimeId = local_anime_id,
        sourceId = source_id,
        providerAnimeKey = provider_anime_key,
        franchiseRoot = franchise_root,
        seasonAdaptationType = runCatching {
            SeasonAdaptationType.valueOf(season_adaptation_type)
        }.getOrDefault(SeasonAdaptationType.UNKNOWN),
        seasonOrdinal = season_ordinal?.toInt(),
        matchConfidence = runCatching {
            IdentityMatchConfidence.valueOf(match_confidence)
        }.getOrDefault(IdentityMatchConfidence.UNRESOLVED),
        matchReason = match_reason,
        isUncertain = is_uncertain != 0L,
        updatedAtUtcMs = updated_at_utc,
        schemaVersion = schema_version.toInt(),
    )

    private fun Cs_anime_profiles.toDomain(
        identity: CanonicalAnimeIdentity,
        features: List<ContentFeatureObservation>,
    ) = AnimeContentProfile(
        canonicalAnimeKey = canonical_anime_key,
        identity = identity,
        preferredTitle = preferred_title,
        alternativeTitles = decodeOr(alt_titles_json, emptyList()),
        format = format,
        seasonName = season_name,
        seasonYear = season_year?.toInt(),
        episodeCount = episode_count?.toInt(),
        episodeDurationMinutes = episode_duration_minutes?.toInt(),
        sourceMaterial = source_material,
        isAdult = is_adult != 0L,
        studios = decodeOr(studios_json, emptyList()),
        genres = decodeOr(genres_json, emptyList()),
        features = features,
        sparseFeatureVector = decodeOr(sparse_vector_json, emptyMap()),
        franchiseRelations = decodeOr<List<FranchiseRelationSummary>>(relations_json, emptyList()),
        coverage = decodeOr(coverage_json, ContentCoverageSummary()),
        metadataVersion = metadata_version.toInt(),
        taxonomyVersion = taxonomy_version.toInt(),
        lastRefreshedUtcMs = last_refreshed_utc,
    )

    private fun Cs_content_features.toDomain() = ContentFeatureObservation(
        featureId = feature_id,
        dimension = runCatching {
            TaxonomyDimension.valueOf(dimension)
        }.getOrDefault(TaxonomyDimension.NARRATIVE_THEME),
        relevance = relevance.toFloat().coerceIn(0f, 1f),
        confidence = confidence.toFloat().coerceIn(0f, 1f),
        presenceState = runCatching {
            FeaturePresenceState.valueOf(presence_state)
        }.getOrDefault(FeaturePresenceState.PRESENT),
        provenance = MetadataProvenance(
            sourceId = source_id,
            originKind = runCatching {
                MetadataOriginKind.valueOf(origin_kind)
            }.getOrDefault(MetadataOriginKind.UNKNOWN),
            extractionMethod = runCatching {
                ExtractionMethod.valueOf(extraction_method)
            }.getOrDefault(ExtractionMethod.UNKNOWN),
            metadataVersion = metadata_version.toInt(),
            lastRefreshedUtcMs = refreshed_at_utc,
            applicableLevel = runCatching { ContentLevel.valueOf(target_level) }.getOrDefault(ContentLevel.ANIME),
            evidenceRef = evidence_ref,
            rawTagRank = raw_tag_rank?.toInt(),
        ),
        isSpoilerSensitive = is_spoiler_sensitive != 0L,
        hasContradiction = has_contradiction != 0L,
        contradictorySourceRefs = decodeOr(contradictory_refs_json, emptyList()),
    )

    private fun Cs_characters.toDomain() = CharacterContentProfile(
        characterId = character_id,
        canonicalAnimeKey = canonical_anime_key,
        name = name,
        alternativeNames = decodeOr(alt_names_json, emptyList()),
        role = runCatching { CharacterRole.valueOf(role) }.getOrDefault(CharacterRole.UNKNOWN),
        archetypes = decodeOr(archetypes_json, emptyList()),
        traits = decodeOr(traits_json, emptyList()),
        motivations = decodeOr(motivations_json, emptyList()),
        capabilities = decodeOr(capabilities_json, emptyList()),
        relationships = decodeOr<List<CharacterRelationship>>(relationships_json, emptyList()),
        importanceScore = importance_score.toFloat(),
        isSpoilerSensitive = is_spoiler_sensitive != 0L,
        originKind = runCatching { MetadataOriginKind.valueOf(origin_kind) }.getOrDefault(MetadataOriginKind.UNKNOWN),
        confidence = confidence.toFloat(),
        refreshedAtUtcMs = refreshed_at_utc,
    )

    private fun Cs_story_arcs.toDomain() = StoryArcProfile(
        arcId = arc_id,
        canonicalAnimeKey = canonical_anime_key,
        title = title,
        description = description,
        startEpisodeNumber = start_episode_number,
        endEpisodeNumber = end_episode_number,
        episodeKeys = decodeOr(episode_keys_json, emptyList()),
        participatingCharacterIds = decodeOr(participating_chars_json, emptyList()),
        features = decodeOr(features_json, emptyList()),
        isSpoilerSensitive = is_spoiler_sensitive != 0L,
        originKind = runCatching { MetadataOriginKind.valueOf(origin_kind) }.getOrDefault(MetadataOriginKind.UNKNOWN),
        confidence = confidence.toFloat(),
        refreshedAtUtcMs = refreshed_at_utc,
    )

    private fun Cs_episodes.toDomain() = EpisodeContentProfile(
        episodeKey = episode_key,
        canonicalAnimeKey = canonical_anime_key,
        localEpisodeId = local_episode_id,
        episodeNumber = episode_number,
        isSpecial = is_special != 0L,
        title = title,
        synopsis = synopsis,
        durationMs = duration_ms,
        airdateUtcMs = airdate_utc,
        isFiller = is_filler != 0L,
        storyArcId = arc_id,
        participatingCharacterIds = decodeOr(participating_chars_json, emptyList()),
        features = decodeOr(features_json, emptyList()),
        isSpoilerSensitive = is_spoiler_sensitive != 0L,
        originKind = runCatching { MetadataOriginKind.valueOf(origin_kind) }.getOrDefault(MetadataOriginKind.UNKNOWN),
        confidence = confidence.toFloat(),
        refreshedAtUtcMs = refreshed_at_utc,
    )

    private fun Cs_scenes.toDomain() = SceneContentAnnotation(
        sceneId = scene_id,
        canonicalAnimeKey = canonical_anime_key,
        episodeKey = episode_key,
        referenceEditionKey = reference_edition_key,
        startPositionMs = start_pos_ms,
        endPositionMs = end_pos_ms,
        sceneType = runCatching { SceneType.valueOf(scene_type) }.getOrDefault(SceneType.UNKNOWN),
        participatingCharacterIds = decodeOr(participating_chars_json, emptyList()),
        dialogueDerivedFeatures = decodeOr(dialogue_features_json, emptyList()),
        features = decodeOr(features_json, emptyList()),
        timestampAlignmentConfidence = timestamp_alignment_confidence.toFloat(),
        annotationConfidence = annotation_confidence.toFloat(),
        originKind = runCatching { MetadataOriginKind.valueOf(origin_kind) }.getOrDefault(MetadataOriginKind.UNKNOWN),
        evidenceRef = evidence_ref,
        isSpoilerSensitive = is_spoiler_sensitive != 0L,
        refreshedAtUtcMs = refreshed_at_utc,
    )

    private fun Cs_timeline_alignments.toDomain() = EditionTimelineAlignment(
        alignmentId = alignment_id,
        canonicalAnimeKey = canonical_anime_key,
        episodeKey = episode_key,
        observedEditionKey = observed_edition_key,
        referenceEditionKey = reference_edition_key,
        strategy = runCatching {
            AlignmentStrategy.valueOf(strategy)
        }.getOrDefault(AlignmentStrategy.UNKNOWN_ALIGNMENT),
        offsetMs = offset_ms,
        scaleFactor = scale_factor.toFloat(),
        piecewiseAnchors = decodeOr<List<AlignmentAnchor>>(anchors_json, emptyList()),
        confidence = confidence.toFloat(),
        reason = reason,
        updatedAtUtcMs = updated_at_utc,
    )

    private fun Cs_behaviour_evidence_attachments.toDomain() = BehaviourContentEvidenceAttachment(
        attachmentId = attachment_id,
        canonicalAnimeKey = canonical_anime_key,
        episodeKey = episode_key,
        sceneId = scene_id,
        behaviouralEvidenceId = behavioural_evidence_id,
        contentLevel = runCatching { ContentLevel.valueOf(content_level) }.getOrDefault(ContentLevel.ANIME),
        contentFeatureId = content_feature_id,
        observedInteraction = runCatching {
            ObservedInteractionKind.valueOf(observed_interaction)
        }.getOrDefault(ObservedInteractionKind.ACTIVE_WATCH),
        mediaIntervalStartMs = media_interval_start_ms,
        mediaIntervalEndMs = media_interval_end_ms,
        alignmentStrategy = runCatching {
            AlignmentStrategy.valueOf(alignment_strategy)
        }.getOrDefault(AlignmentStrategy.UNKNOWN_ALIGNMENT),
        contentConfidence = content_confidence.toFloat(),
        alignmentConfidence = alignment_confidence.toFloat(),
        behaviouralEvidenceQuality = runCatching {
            EvidenceQuality.valueOf(behavioural_evidence_quality)
        }.getOrDefault(EvidenceQuality.NO_EVIDENCE),
        createdAtUtcMs = created_at_utc,
    )

    private inline fun <reified T> decodeOr(raw: String, fallback: T): T {
        return runCatching { json.decodeFromString<T>(raw) }.getOrDefault(fallback)
    }
}
