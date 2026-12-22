package eu.kanade.tachiyomi.data.contentsense

import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.metadata.anilist.AnilistContentSenseDetails
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.AnilistRateLimitException
import eu.kanade.tachiyomi.metadata.anizip.AniZipEpisodeData
import eu.kanade.tachiyomi.metadata.anizip.AniZipEpisodeService
import eu.kanade.tachiyomi.metadata.kitsu.KitsuEpisodeService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.contentsense.model.AnimeContentProfile
import tachiyomi.domain.contentsense.model.CanonicalAnimeIdentity
import tachiyomi.domain.contentsense.model.CharacterContentProfile
import tachiyomi.domain.contentsense.model.ContentCoverageStats
import tachiyomi.domain.contentsense.model.ContentCoverageSummary
import tachiyomi.domain.contentsense.model.ContentFeatureObservation
import tachiyomi.domain.contentsense.model.ContentIdentityResolver
import tachiyomi.domain.contentsense.model.ContentLevel
import tachiyomi.domain.contentsense.model.ContentTaxonomySchema
import tachiyomi.domain.contentsense.model.EpisodeContentProfile
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.model.FranchiseRelationSummary
import tachiyomi.domain.contentsense.model.HierarchicalAnimeContent
import tachiyomi.domain.contentsense.model.IdentityMatchConfidence
import tachiyomi.domain.contentsense.model.IdentityResolutionResult
import tachiyomi.domain.contentsense.model.MetadataOriginKind
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.contentsense.repository.ContentSenseRepository
import tachiyomi.domain.contentsense.service.BehaviourContentAttachmentService
import tachiyomi.domain.contentsense.service.RawStructuredTag
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.ytie.model.YtieContentRef
import tachiyomi.domain.ytie.repository.YtieEventRepository
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class EnrichmentBatchReport(
    val attemptedCount: Int,
    val enrichedCount: Int,
    val skippedCachedCount: Int,
    val degradedOfflineCount: Int,
    val rateLimitHits: Int,
    val failedCount: Int,
    val elapsedMs: Long,
)

data class SimilarAnimeMatch(
    val canonicalAnimeKey: String,
    val title: String,
    val similarity: Float,
    val sharedFeatureIds: List<String>,
)

/**
 * Controlled, cache-aware ContentSense metadata enrichment pipeline.
 *
 * Processing priority (not a preference assumption):
 * 1. Library anime
 * 2. Anime with existing YTIE interaction evidence
 * 3. Recently watched / explored anime
 * 4. Explicit candidate items
 *
 * Guarantees:
 * - Bounded concurrency and rate-limit awareness (AniList 429 Retry-After, pacing).
 * - Never uploads private behavioural history or account info to external providers.
 * - Never blocks UI or playback; degrades gracefully to local catalogue metadata.
 * - Respects age-appropriate content controls ([allowAdultContent]).
 */
class ContentEnrichmentPipeline(
    private val animeRepository: AnimeRepository,
    private val episodeRepository: EpisodeRepository,
    private val contentSenseRepository: ContentSenseRepository,
    private val ytieRepository: YtieEventRepository,
    private val ytiePreferences: YtiePreferences,
    private val anilistMetadataService: AnilistMetadataService,
    private val aniZipEpisodeService: AniZipEpisodeService,
    private val kitsuEpisodeService: KitsuEpisodeService? = null,
    private val featureExtractor: SemanticFeatureExtractor = SemanticFeatureExtractor(),
    private val attachmentService: BehaviourContentAttachmentService = BehaviourContentAttachmentService(),
    private val allowAdultContent: () -> Boolean = { false },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowUtcMs: () -> Long = System::currentTimeMillis,
    private val maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
) {
    private val rateLimitBlockedUntilUtc = AtomicLong(0L)

    suspend fun runPrioritizedEnrichment(
        maxItems: Int = 25,
        extraCandidates: List<Anime> = emptyList(),
        forceRefresh: Boolean = false,
        allowNetwork: Boolean = true,
    ): EnrichmentBatchReport = withContext(ioDispatcher) {
        val startMs = nowUtcMs()
        val library = runCatching { animeRepository.getAnimeFavorites() }.getOrDefault(emptyList())
        val aggregates = runCatching { ytieRepository.getAllAnimeAggregates() }.getOrDefault(emptyList())
        val watchedNonLib = runCatching { animeRepository.getWatchedAnimeNotInLibrary() }.getOrDefault(emptyList())

        val aggByLocalId = aggregates.mapNotNull { agg -> agg.localAnimeId?.let { it to agg } }.toMap()
        val prioritized = linkedMapOf<Long, Anime>()

        // 1. Library anime (prioritizing those with interaction recency if any)
        library.sortedByDescending { aggByLocalId[it.id]?.lastInteractionUtcMs ?: it.dateAdded }
            .forEach { prioritized[it.id] = it }

        // 2. Anime with meaningful existing interaction evidence
        val nonLibById = watchedNonLib.associateBy { it.id }
        aggregates.sortedByDescending { it.playbackSessionCount * 5 + it.detailsVisitCount }
            .forEach { agg ->
                val lid = agg.localAnimeId ?: return@forEach
                if (!prioritized.containsKey(lid)) {
                    nonLibById[lid]?.let { prioritized[lid] = it }
                        ?: runCatching { animeRepository.getAnimeById(lid) }.getOrNull()?.let { prioritized[lid] = it }
                }
            }

        // 3. Recently watched/explored anime
        watchedNonLib.forEach { prioritized.putIfAbsent(it.id, it) }

        // 4. Extra candidates (e.g. recommendation pool)
        extraCandidates.forEach { prioritized.putIfAbsent(it.id, it) }

        val targets = prioritized.values.take(maxItems)
        val semaphore = Semaphore(maxConcurrency)
        val enrichedCount = AtomicInteger(0)
        val skippedCached = AtomicInteger(0)
        val degradedOffline = AtomicInteger(0)
        val rateLimitHits = AtomicInteger(0)
        val failedCount = AtomicInteger(0)

        coroutineScope {
            targets.map { anime ->
                async {
                    semaphore.withPermit {
                        when (val outcome = enrichAnimeInternal(anime, forceRefresh, allowNetwork)) {
                            EnrichOutcome.ENRICHED -> enrichedCount.incrementAndGet()
                            EnrichOutcome.SKIPPED_CACHED -> skippedCached.incrementAndGet()
                            EnrichOutcome.DEGRADED_OFFLINE -> {
                                enrichedCount.incrementAndGet()
                                degradedOffline.incrementAndGet()
                            }
                            EnrichOutcome.RATE_LIMITED -> {
                                rateLimitHits.incrementAndGet()
                                degradedOffline.incrementAndGet()
                            }
                            EnrichOutcome.FAILED -> failedCount.incrementAndGet()
                        }
                    }
                }
            }.awaitAll()
        }

        EnrichmentBatchReport(
            attemptedCount = targets.size,
            enrichedCount = enrichedCount.get(),
            skippedCachedCount = skippedCached.get(),
            degradedOfflineCount = degradedOffline.get(),
            rateLimitHits = rateLimitHits.get(),
            failedCount = failedCount.get(),
            elapsedMs = (nowUtcMs() - startMs).coerceAtLeast(0L),
        )
    }

    suspend fun enrichAnime(
        anime: Anime,
        forceRefresh: Boolean = false,
        allowNetwork: Boolean = true,
    ): HierarchicalAnimeContent? = withContext(ioDispatcher) {
        enrichAnimeInternal(anime, forceRefresh, allowNetwork)
        val id = ContentIdentityResolver.resolveLocalAnimeIdentity(anime, nowUtcMs())
        contentSenseRepository.getHierarchicalContent(id.canonicalAnimeKey)
    }

    private suspend fun enrichAnimeInternal(
        anime: Anime,
        forceRefresh: Boolean,
        allowNetwork: Boolean,
    ): EnrichOutcome {
        return try {
            val now = nowUtcMs()
            var identity = ContentIdentityResolver.resolveLocalAnimeIdentity(anime, now)
            val existingProfile = contentSenseRepository.getAnimeProfile(identity.canonicalAnimeKey)

            if (!forceRefresh &&
                existingProfile != null &&
                existingProfile.taxonomyVersion == ContentTaxonomySchema.TAXONOMY_VERSION &&
                (now - existingProfile.lastRefreshedUtcMs) < cacheTtlMs
            ) {
                return EnrichOutcome.SKIPPED_CACHED
            }

            var anilistDetails: AnilistContentSenseDetails? = null
            var aniZipData: AniZipEpisodeData? = null
            var degraded = false
            var hitRateLimit = false

            if (allowNetwork && now >= rateLimitBlockedUntilUtc.get()) {
                // Step A: Resolve AniList identity if missing via conservative matching (never guesses uncertain!)
                if (identity.anilistId == null && anime.title.isNotBlank()) {
                    val searchRes = runWithRateLimitAndRetry {
                        anilistMetadataService.searchAnime(anime.title, page = 1, perPage = 8)
                    }
                    when (searchRes) {
                        is RemoteCallResult.Success -> {
                            when (
                                val resolved = ContentIdentityResolver.resolveWithAnilistCandidates(
                                    anime,
                                    searchRes.value,
                                    now,
                                )
                            ) {
                                is IdentityResolutionResult.Confirmed -> identity = resolved.identity
                                is IdentityResolutionResult.Uncertain -> identity = resolved.fallbackIdentity
                                is IdentityResolutionResult.Unresolved -> identity = resolved.fallbackIdentity
                            }
                        }
                        is RemoteCallResult.RateLimited -> {
                            hitRateLimit = true
                            degraded = true
                        }
                        is RemoteCallResult.Failed -> degraded = true
                    }
                }

                // Step B: Fetch rich AniList details if AniList ID is confirmed
                val confirmedAlId = identity.anilistId
                if (confirmedAlId != null && !hitRateLimit) {
                    when (
                        val detailsRes = runWithRateLimitAndRetry {
                            anilistMetadataService.getContentSenseDetailsById(confirmedAlId)
                        }
                    ) {
                        is RemoteCallResult.Success -> anilistDetails = detailsRes.value
                        is RemoteCallResult.RateLimited -> {
                            hitRateLimit = true
                            degraded = true
                        }
                        is RemoteCallResult.Failed -> degraded = true
                    }
                }

                // Step C: Fetch AniZip episode-level metadata (only with confirmed AniList ID)
                if (confirmedAlId != null && !hitRateLimit) {
                    val zipRes =
                        runWithRateLimitAndRetry { aniZipEpisodeService.getEpisodesForAnilistId(confirmedAlId) }
                    if (zipRes is RemoteCallResult.Success) {
                        aniZipData = zipRes.value
                        val mappings = aniZipData?.mappings
                        if (mappings != null) {
                            identity = identity.copy(
                                malId = identity.malId ?: mappings.malId,
                                kitsuId = identity.kitsuId ?: mappings.kitsuId,
                                anidbId = identity.anidbId ?: mappings.anidbId,
                                tvdbId = identity.tvdbId ?: mappings.thetvdbId,
                                imdbId = identity.imdbId ?: mappings.imdbId,
                            )
                        }
                    }
                }
            } else if (allowNetwork) {
                degraded = true
            }

            // Respect age-appropriate content controls
            val isAdult = anilistDetails?.isAdult == true
            val adultAllowed = allowAdultContent()
            if (isAdult && !adultAllowed) {
                // Store minimal restricted shell without extracting/surfacing adult tags
                val restrictedProfile = AnimeContentProfile(
                    canonicalAnimeKey = identity.canonicalAnimeKey,
                    identity = identity,
                    preferredTitle = anilistDetails?.preferredTitle ?: anime.title,
                    isAdult = true,
                    coverage = ContentCoverageSummary(hasAnimeMetadata = false),
                    lastRefreshedUtcMs = now,
                )
                contentSenseRepository.saveHierarchicalContent(HierarchicalAnimeContent(anime = restrictedProfile))
                return EnrichOutcome.ENRICHED
            }

            val localEpisodes =
                runCatching { episodeRepository.getEpisodeByAnimeId(anime.id) }.getOrDefault(emptyList())
            val hierarchical = assembleHierarchicalContent(
                anime = anime,
                localEpisodes = localEpisodes,
                identity = identity,
                anilistDetails = anilistDetails,
                aniZipData = aniZipData,
                nowUtc = now,
            )

            contentSenseRepository.saveHierarchicalContent(hierarchical)

            // Update neutral behavioural attachments if recording is enabled and behavioural evidence exists
            if (ytiePreferences.enabled().get()) {
                val behFeatures = ytieRepository.getAnimeFeatures(identity.canonicalAnimeKey)
                val timelines = ytieRepository.getTimelinesForAnime(identity.canonicalAnimeKey)
                if (behFeatures != null || timelines.isNotEmpty()) {
                    val analysis = attachmentService.attachForAnime(
                        content = hierarchical,
                        animeFeatures = behFeatures,
                        timelines = timelines,
                        createdAtUtcMs = now,
                    )
                    contentSenseRepository.replaceBehaviourAttachmentsForAnime(
                        canonicalAnimeKey = identity.canonicalAnimeKey,
                        attachments = analysis.attachments,
                    )
                }
            }

            when {
                hitRateLimit -> EnrichOutcome.RATE_LIMITED
                degraded -> EnrichOutcome.DEGRADED_OFFLINE
                else -> EnrichOutcome.ENRICHED
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "ContentSense enrichment failed for anime ${anime.id}" }
            EnrichOutcome.FAILED
        }
    }

    internal fun assembleHierarchicalContent(
        anime: Anime,
        localEpisodes: List<Episode>,
        identity: CanonicalAnimeIdentity,
        anilistDetails: AnilistContentSenseDetails?,
        aniZipData: AniZipEpisodeData?,
        nowUtc: Long,
    ): HierarchicalAnimeContent {
        val animeKey = identity.canonicalAnimeKey
        val genres = (anilistDetails?.genres.orEmpty() + anime.genre.orEmpty()).distinct()
        val description = anilistDetails?.description?.takeIf { it.isNotBlank() } ?: anime.description

        val rawObservations = mutableListOf<ContentFeatureObservation>()
        rawObservations += featureExtractor.extractFromStructuredGenres(
            genres = genres,
            sourceId = if (anilistDetails != null) "anilist" else "local_catalog",
            level = ContentLevel.ANIME,
            refreshedAtUtcMs = nowUtc,
        )
        if (anilistDetails != null) {
            rawObservations += featureExtractor.extractFromStructuredTags(
                tags = anilistDetails.tags.filter { !it.isAdult || allowAdultContent() }.map {
                    RawStructuredTag(
                        name = it.name,
                        rank = it.rank,
                        isMediaSpoiler = it.isMediaSpoiler,
                        isGeneralSpoiler = it.isGeneralSpoiler,
                    )
                },
                sourceId = "anilist_tags",
                level = ContentLevel.ANIME,
                refreshedAtUtcMs = nowUtc,
            )
        }
        rawObservations += featureExtractor.extractFromText(
            text = description,
            sourceId = if (anilistDetails != null) "anilist_synopsis" else "local_synopsis",
            level = ContentLevel.ANIME,
            evidenceRef = "synopsis:$animeKey",
            refreshedAtUtcMs = nowUtc,
        )
        anilistDetails?.format?.let { fmt ->
            rawObservations += featureExtractor.extractFromStructuredGenres(
                genres = listOf(fmt),
                sourceId = "anilist_format",
                level = ContentLevel.ANIME,
                evidenceRef = "format:$fmt",
                refreshedAtUtcMs = nowUtc,
            )
        }

        val consolidatedAnimeFeatures = ContentFeatureObservation.consolidate(rawObservations)
        val sparseVector = featureExtractor.buildSparseVector(consolidatedAnimeFeatures)

        // Level 2: Characters
        val characters: List<CharacterContentProfile> = anilistDetails?.characters.orEmpty().map { ch ->
            featureExtractor.extractCharacterProfile(
                characterId = "anilist_char:${ch.id}",
                canonicalAnimeKey = animeKey,
                name = ch.name,
                alternativeNames = ch.alternativeNames,
                rawRole = ch.role,
                description = ch.description,
                sourceId = "anilist_characters",
                refreshedAtUtcMs = nowUtc,
            )
        }

        // Level 4: Episodes (strictly grounded in episode metadata — never fabricated from anime synopsis!)
        val aniZipByNumber = aniZipData?.episodes?.values?.associateBy { it.episodeNumber to it.isSpecial }.orEmpty()
        val episodes: List<EpisodeContentProfile> = localEpisodes.map { ep ->
            val epIdentity = ContentIdentityResolver.resolveEpisodeIdentity(anime, ep, animeKey)
            val zipMatch = aniZipByNumber[ep.episodeNumber to epIdentity.isSpecial]
                ?: aniZipByNumber[ep.episodeNumber to false]
            val epTitle = zipMatch?.title?.takeIf { it.isNotBlank() } ?: ep.name.takeIf { it.isNotBlank() }
            val epSummary = zipMatch?.summary?.takeIf { it.isNotBlank() } ?: ep.summary?.takeIf { it.isNotBlank() }
            val epDurationMs = when {
                ep.totalSeconds > 0L -> ep.totalSeconds
                zipMatch?.runtime != null && zipMatch.runtime!! > 0 -> zipMatch.runtime!! * 60_000L
                anilistDetails?.durationMinutes != null -> anilistDetails.durationMinutes!! * 60_000L
                else -> null
            }
            val epFeatures = featureExtractor.extractFromText(
                text = listOfNotNull(epTitle, epSummary).joinToString(". "),
                sourceId = if (zipMatch != null) "anizip" else "local_episode",
                level = ContentLevel.EPISODE,
                evidenceRef = "ep:${epIdentity.episodeKey}",
                refreshedAtUtcMs = nowUtc,
                allowSingleWeakKeyword = false,
            )
            EpisodeContentProfile(
                episodeKey = epIdentity.episodeKey,
                canonicalAnimeKey = animeKey,
                localEpisodeId = ep.id,
                episodeNumber = ep.episodeNumber,
                isSpecial = epIdentity.isSpecial,
                title = epTitle,
                synopsis = epSummary,
                durationMs = epDurationMs,
                airdateUtcMs = ep.dateUpload.takeIf { it > 0L },
                isFiller = ep.fillermark,
                features = epFeatures,
                originKind = if (zipMatch != null) MetadataOriginKind.PROVIDER_TEXTUAL else MetadataOriginKind.UNKNOWN,
                confidence = if (!epSummary.isNullOrBlank()) {
                    0.78f
                } else if (!epTitle.isNullOrBlank()) {
                    0.45f
                } else {
                    0.10f
                },
                refreshedAtUtcMs = nowUtc,
            )
        }

        val relations = anilistDetails?.relations.orEmpty().map { rel ->
            FranchiseRelationSummary(
                sourceAnimeKey = animeKey,
                targetAnimeKey = "anilist:${rel.id}",
                targetAnilistId = rel.id,
                targetTitle = rel.title,
                relationType = rel.relationType,
                targetFormat = rel.format,
                targetSeasonYear = rel.startDate?.year,
                targetEpisodeCount = rel.episodes,
            )
        }

        val presentDims = consolidatedAnimeFeatures
            .filter { it.presenceState == FeaturePresenceState.PRESENT }
            .map { it.dimension }
            .toSet()
        val unknownDims = TaxonomyDimension.entries.filter { it !in presentDims }

        val enrichedEps = episodes.count { !it.synopsis.isNullOrBlank() || it.features.isNotEmpty() }
        val coverage = ContentCoverageSummary(
            hasAnimeMetadata = anilistDetails != null || !description.isNullOrBlank() || genres.isNotEmpty(),
            hasSynopsis = !description.isNullOrBlank(),
            characterCount = characters.size,
            arcCount = 0, // Never fabricate arcs without trustworthy arc metadata
            episodeCount = episodes.size,
            enrichedEpisodeCount = enrichedEps,
            sceneCount = 0, // Never fabricate scenes without scene metadata
            annotatedSceneEpisodeCount = 0,
            animeFeatureCount = consolidatedAnimeFeatures.count { it.presenceState == FeaturePresenceState.PRESENT },
            unknownDimensions = unknownDims,
        )

        val profile = AnimeContentProfile(
            canonicalAnimeKey = animeKey,
            identity = identity.copy(
                malId = identity.malId ?: anilistDetails?.idMal,
                matchConfidence = if (anilistDetails != null &&
                    identity.matchConfidence == IdentityMatchConfidence.UNRESOLVED
                ) {
                    IdentityMatchConfidence.CONFIRMED_ID
                } else {
                    identity.matchConfidence
                },
            ),
            preferredTitle = anilistDetails?.preferredTitle?.takeIf { it.isNotBlank() } ?: anime.title,
            alternativeTitles = anilistDetails?.allTitles.orEmpty().ifEmpty { listOf(anime.title) },
            format = anilistDetails?.format,
            seasonName = anilistDetails?.season,
            seasonYear = anilistDetails?.seasonYear,
            episodeCount = anilistDetails?.episodes ?: localEpisodes.size.takeIf { it > 0 },
            episodeDurationMinutes = anilistDetails?.durationMinutes,
            sourceMaterial = anilistDetails?.sourceMaterial,
            isAdult = anilistDetails?.isAdult == true,
            studios = anilistDetails?.studios.orEmpty().ifEmpty { listOfNotNull(anime.author) },
            genres = genres,
            features = consolidatedAnimeFeatures,
            sparseFeatureVector = sparseVector,
            franchiseRelations = relations,
            coverage = coverage,
            lastRefreshedUtcMs = nowUtc,
        )

        return HierarchicalAnimeContent(
            anime = profile,
            characters = characters,
            storyArcs = emptyList(),
            episodes = episodes,
            scenes = emptyList(),
        )
    }

    /**
     * Efficient sparse-vector similarity query for future TasteRank candidate generation.
     */
    suspend fun findSimilarAnime(
        canonicalAnimeKey: String,
        limit: Int = 10,
        includeAdult: Boolean = allowAdultContent(),
    ): List<SimilarAnimeMatch> = withContext(ioDispatcher) {
        val target = contentSenseRepository.getAnimeProfile(canonicalAnimeKey) ?: return@withContext emptyList()
        val all = contentSenseRepository.getAllAnimeProfiles()
        val targetFeatureSet = target.visibleFeatures().map { it.featureId }.toSet()

        all.asSequence()
            .filter { it.canonicalAnimeKey != canonicalAnimeKey }
            .filter { includeAdult || !it.isAdult }
            .map { other ->
                val sim = target.cosineSimilarity(other)
                val shared = other.visibleFeatures()
                    .map { it.featureId }
                    .filter { it in targetFeatureSet }
                SimilarAnimeMatch(
                    canonicalAnimeKey = other.canonicalAnimeKey,
                    title = other.preferredTitle,
                    similarity = sim,
                    sharedFeatureIds = shared,
                )
            }
            .filter { it.similarity > 0f }
            .sortedByDescending { it.similarity }
            .take(limit)
            .toList()
    }

    suspend fun getRealCatalogCoverage(): ContentCoverageStats = withContext(ioDispatcher) {
        contentSenseRepository.getCoverageStats()
    }

    private suspend fun <T> runWithRateLimitAndRetry(
        maxRetries: Int = 2,
        block: suspend () -> T,
    ): RemoteCallResult<T> {
        var attempt = 0
        while (true) {
            try {
                return RemoteCallResult.Success(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: AnilistRateLimitException) {
                val waitSec = (e.retryAfterSeconds ?: 5L).coerceIn(1L, 60L)
                rateLimitBlockedUntilUtc.set(nowUtcMs() + waitSec * 1000L)
                return RemoteCallResult.RateLimited(waitSec)
            } catch (e: Exception) {
                attempt++
                if (attempt > maxRetries) {
                    return RemoteCallResult.Failed(e)
                }
                delay(250L * attempt)
            }
        }
    }

    private enum class EnrichOutcome {
        ENRICHED,
        SKIPPED_CACHED,
        DEGRADED_OFFLINE,
        RATE_LIMITED,
        FAILED,
    }

    private sealed interface RemoteCallResult<out T> {
        data class Success<T>(val value: T) : RemoteCallResult<T>
        data class RateLimited(val retryAfterSeconds: Long) : RemoteCallResult<Nothing>
        data class Failed(val error: Throwable) : RemoteCallResult<Nothing>
    }

    companion object {
        const val DEFAULT_MAX_CONCURRENCY = 2
        const val DEFAULT_CACHE_TTL_MS = 7L * 86_400_000L // 7 days
    }
}
