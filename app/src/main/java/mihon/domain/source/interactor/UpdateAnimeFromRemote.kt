package mihon.domain.source.interactor

import eu.kanade.domain.entries.anime.interactor.SyncSeasonsWithSource
import eu.kanade.domain.entries.anime.model.hasCustomBackground
import eu.kanade.domain.entries.anime.model.hasCustomCover
import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.domain.items.episode.model.toSEpisode
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.cache.AnimeBackgroundCache
import eu.kanade.tachiyomi.data.cache.AnimeCoverCache
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import eu.kanade.tachiyomi.metadata.kitsu.getKitsuId
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonPrimitive
import logcat.LogPriority
import mihon.domain.source.models.RemoteAnimeEpisodeUpdate
import mihon.domain.source.models.RemoteAnimeSeasonUpdate
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.franchise.CachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.CatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.FranchiseOffsetCalculator
import tachiyomi.domain.entries.anime.model.franchise.LayoutConfidence
import tachiyomi.domain.entries.anime.model.franchise.PROVIDER_URL_KEY
import tachiyomi.domain.entries.anime.model.franchise.ProviderCatalogEntry
import tachiyomi.domain.entries.anime.model.franchise.ProviderCatalogLayoutResolver
import tachiyomi.domain.entries.anime.model.franchise.ProviderEpisode
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.projectSeasonEpisodes
import tachiyomi.domain.entries.anime.model.franchise.withCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.getKitsuId
import tachiyomi.domain.entries.anime.model.withKitsuId
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.items.episode.service.EpisodeRecognition
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.isLocal
import java.time.Instant

private class ProviderIdentityConflict : IllegalStateException(
    "Provider details conflict with the confirmed AniList identity",
)

class UpdateAnimeFromRemote(
    private val sourceManager: AnimeSourceManager,
    private val episodeRepository: EpisodeRepository,
    private val animeRepository: AnimeRepository,
    private val syncEpisodesWithSource: SyncEpisodesWithSource,
    private val syncSeasonsWithSource: SyncSeasonsWithSource,
    private val coverCache: AnimeCoverCache,
    private val backgroundCache: AnimeBackgroundCache,
) {
    suspend fun awaitEpisodesUpdate(
        anime: Anime,
        fetchDetails: Boolean = false,
        fetchEpisodes: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): Result<RemoteAnimeEpisodeUpdate> {
        val source = sourceManager.getOrStub(anime.source)
        return awaitEpisodesUpdate(
            source = source,
            anime = anime,
            fetchDetails = fetchDetails,
            fetchEpisodes = fetchEpisodes,
            manualFetch = manualFetch,
            fetchWindow = fetchWindow,
        )
    }

    suspend fun awaitEpisodesUpdate(
        source: AnimeSource,
        anime: Anime,
        fetchDetails: Boolean = false,
        fetchEpisodes: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): Result<RemoteAnimeEpisodeUpdate> {
        return try {
            val episodes = episodeRepository.getEpisodeByAnimeId(anime.id)
                .sortedBy { it.sourceOrder }

            var currentAnime = anime
            var detailsFailure: Throwable? = null

            if (fetchDetails) {
                try {
                    val sAnime = withIOContext { source.getAnimeDetails(anime.toSAnime()) }
                    awaitUpdateFromSource(anime, sAnime, manualFetch)
                    currentAnime = animeRepository.getAnimeById(anime.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.WARN, e) { "Failed to update anime details from remote" }
                    if (e is ProviderIdentityConflict) throw e
                    detailsFailure = e
                }
            }

            var episodesFailure: Throwable? = null
            var newEpisodes: List<Episode> = emptyList()

            if (fetchEpisodes) {
                try {
                    val sAnime = currentAnime.toSAnime()
                    val rawSourceEpisodes = withIOContext { source.getEpisodeList(sAnime) }
                    val resolvedKitsuId = sAnime.getKitsuId()
                    val isAquarian = currentAnime.title.contains("aquarian", ignoreCase = true)
                    if (resolvedKitsuId != null && currentAnime.getKitsuId() != resolvedKitsuId) {
                        currentAnime = currentAnime.withKitsuId(resolvedKitsuId)
                        animeRepository.updateAnime(AnimeUpdate(id = currentAnime.id, memo = currentAnime.memo))
                    } else if (resolvedKitsuId == null && currentAnime.getKitsuId() == 1101L && !isAquarian) {
                        val cleanMemo = JsonObject(currentAnime.memo - "yakusoku.kitsu_id" - "kitsu_id")
                        currentAnime = currentAnime.copy(memo = cleanMemo)
                        animeRepository.updateAnime(AnimeUpdate(id = currentAnime.id, memo = currentAnime.memo))
                    }
                    val storedCatalog = currentAnime.memo["yakusoku.season_catalog"]?.let {
                        Json.decodeFromJsonElement<ProviderCatalogEntry>(it)
                    }
                    val canonicalEpisodes = if (storedCatalog != null && currentAnime.getAnilistId() != null) {
                        projectSeasonEpisodes(
                            requireNotNull(currentAnime.getFranchiseGraph()),
                            requireNotNull(currentAnime.getAnilistId()),
                            storedCatalog,
                            rawSourceEpisodes,
                        )
                    } else {
                        rawSourceEpisodes
                    }
                    newEpisodes = syncEpisodesWithSource.await(
                        rawSourceEpisodes = canonicalEpisodes,
                        anime = currentAnime,
                        source = source,
                        manualFetch = manualFetch,
                        fetchWindow = fetchWindow,
                    )

                    val anilistId = currentAnime.getAnilistId()
                    val franchiseGraph = currentAnime.getFranchiseGraph()
                    if (storedCatalog == null &&
                        anilistId != null &&
                        franchiseGraph != null &&
                        rawSourceEpisodes.isNotEmpty()
                    ) {
                        val offsetTable = FranchiseOffsetCalculator.calculateOffsets(franchiseGraph)
                        val catalogEntry = ProviderCatalogEntry(
                            providerId = source.id.toString(),
                            entryId = currentAnime.url,
                            title = currentAnime.title,
                        )
                        val providerEpisodes = rawSourceEpisodes.map { ep ->
                            ProviderEpisode(
                                episodeId = ep.url,
                                episodeNumber = EpisodeRecognition.parseEpisodeNumber(
                                    currentAnime.title,
                                    ep.name,
                                    ep.episode_number.toDouble(),
                                ),
                                name = ep.name,
                            )
                        }
                        val layoutResult = ProviderCatalogLayoutResolver.resolveLayout(
                            targetAnilistId = anilistId,
                            franchiseGraph = franchiseGraph,
                            offsetTable = offsetTable,
                            catalogEntry = catalogEntry,
                            providerEpisodes = providerEpisodes,
                        )
                        val isConfident = layoutResult.confidence == LayoutConfidence.HIGH_CONFIDENCE ||
                            layoutResult.confidence == LayoutConfidence.MEDIUM_CONFIDENCE
                        val isVerifiedForLayout = when (layoutResult.layout) {
                            CatalogLayout.EXACT_PART -> layoutResult.isOffsetVerified
                            CatalogLayout.CONTINUOUS_PART ->
                                layoutResult.isOffsetVerified &&
                                    layoutResult.appliedCourOffset != null
                            CatalogLayout.MERGED_SEASON ->
                                layoutResult.isOffsetVerified &&
                                    (
                                        layoutResult.appliedMergedSeasonOffset > 0 ||
                                            layoutResult.appliedAbsoluteOffset != null
                                        )
                            CatalogLayout.ABSOLUTE_ROOT ->
                                layoutResult.isOffsetVerified &&
                                    layoutResult.appliedAbsoluteOffset != null
                            null -> false
                        }

                        if (layoutResult.layout != null && isConfident && isVerifiedForLayout) {
                            val offsets = offsetTable.getOffsets(anilistId)
                            val courOffsetToPersist = when (layoutResult.layout) {
                                CatalogLayout.EXACT_PART -> 0
                                CatalogLayout.CONTINUOUS_PART -> layoutResult.appliedCourOffset
                                else -> null
                            }
                            val mergedOffsetToPersist = when (layoutResult.layout) {
                                CatalogLayout.MERGED_SEASON -> layoutResult.appliedMergedSeasonOffset.takeIf { it > 0 }
                                    ?: layoutResult.appliedAbsoluteOffset
                                    ?: offsets?.absoluteOffset
                                else -> null
                            }
                            val absoluteOffsetToPersist = when (layoutResult.layout) {
                                CatalogLayout.ABSOLUTE_ROOT ->
                                    layoutResult.appliedAbsoluteOffset
                                        ?: offsets?.absoluteOffset
                                else -> null
                            }

                            val cached = CachedCatalogLayout(
                                providerId = source.id.toString(),
                                providerEntryId = currentAnime.url,
                                anilistId = anilistId,
                                layout = layoutResult.layout!!,
                                appliedCourOffset = courOffsetToPersist,
                                appliedAbsoluteOffset = absoluteOffsetToPersist,
                                appliedMergedOffset = mergedOffsetToPersist,
                                timestamp = System.currentTimeMillis(),
                            )
                            currentAnime = currentAnime.withCachedCatalogLayout(cached)
                            animeRepository.updateAnime(AnimeUpdate(id = currentAnime.id, memo = currentAnime.memo))
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.ERROR, e) { "Failed to update episodes from remote" }
                    episodesFailure = e
                }
            }

            val updatedAnime = animeRepository.getAnimeById(anime.id)
            when {
                episodesFailure != null -> Result.failure(episodesFailure)
                detailsFailure != null && !fetchEpisodes -> Result.failure(detailsFailure)
                else -> Result.success(RemoteAnimeEpisodeUpdate(anime = updatedAnime, newEpisodes = newEpisodes))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.failure(e)
        }
    }

    suspend fun awaitSeasonsUpdate(
        anime: Anime,
        fetchDetails: Boolean = false,
        fetchSeasons: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): Result<RemoteAnimeSeasonUpdate> {
        val source = sourceManager.getOrStub(anime.source)
        return awaitSeasonsUpdate(
            source = source,
            anime = anime,
            fetchDetails = fetchDetails,
            fetchSeasons = fetchSeasons,
            manualFetch = manualFetch,
            fetchWindow = fetchWindow,
        )
    }

    suspend fun awaitSeasonsUpdate(
        source: AnimeSource,
        anime: Anime,
        fetchDetails: Boolean = false,
        fetchSeasons: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: Pair<Long, Long> = Pair(0, 0),
    ): Result<RemoteAnimeSeasonUpdate> {
        return try {
            val seasons = animeRepository.getAnimeSeasonsById(anime.id)
                .sortedBy { it.anime.seasonSourceOrder }

            var currentAnime = anime
            var detailsFailure: Throwable? = null

            if (fetchDetails) {
                try {
                    val sAnime = withIOContext { source.getAnimeDetails(anime.toSAnime()) }
                    awaitUpdateFromSource(anime, sAnime, manualFetch)
                    currentAnime = animeRepository.getAnimeById(anime.id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.WARN, e) { "Failed to update anime details from remote" }
                    if (e is ProviderIdentityConflict) throw e
                    detailsFailure = e
                }
            }

            var seasonsFailure: Throwable? = null
            var newSeasons: List<Anime> = emptyList()

            if (fetchSeasons) {
                try {
                    val rawSourceSeasons = withIOContext { source.getSeasonList(anime.toSAnime()) }
                    newSeasons = syncSeasonsWithSource.await(
                        rawSourceSeasons = rawSourceSeasons,
                        anime = currentAnime,
                        source = source,
                        manualFetch = manualFetch,
                        fetchWindow = fetchWindow,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logcat(LogPriority.ERROR, e) { "Failed to update seasons from remote" }
                    seasonsFailure = e
                }
            }

            val updatedAnime = animeRepository.getAnimeById(anime.id)
            when {
                seasonsFailure != null -> Result.failure(seasonsFailure)
                detailsFailure != null && !fetchSeasons -> Result.failure(detailsFailure)
                else -> Result.success(RemoteAnimeSeasonUpdate(anime = updatedAnime, newSeasons = newSeasons))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.failure(e)
        }
    }

    private suspend fun awaitUpdateFromSource(
        localAnime: Anime,
        remoteAnime: SAnime,
        manualFetch: Boolean,
    ): Boolean {
        val remoteId = remoteAnime.memo.getAnilistId()
        val catalog = localAnime.memo["yakusoku.season_catalog"]?.let {
            Json.decodeFromJsonElement<ProviderCatalogEntry>(it)
        }
        val rawUrl = localAnime.memo[PROVIDER_URL_KEY]?.jsonPrimitive?.content
        val isScopedView = rawUrl != null &&
            localAnime.getAnilistId()?.let {
                tachiyomi.domain.entries.anime.model.franchise.scopedSeasonUrl(rawUrl, it) == localAnime.url
            } == true
        val sharedIdentity = isScopedView &&
            catalog != null &&
            (
                catalog.isFranchiseRoot ||
                    Regex(
                        """(?i)Seasons?\s*\d+\s*[-–&+]\s*\d+""",
                    ).containsMatchIn(catalog.title)
                ) &&
            localAnime.getFranchiseGraph()?.canonSeasons?.any { it.anilistId == remoteId } == true
        if (remoteId != null &&
            localAnime.getAnilistId() != null &&
            remoteId != localAnime.getAnilistId() &&
            !sharedIdentity
        ) {
            throw ProviderIdentityConflict()
        }
        val remoteTitle = try {
            remoteAnime.title
        } catch (_: UninitializedPropertyAccessException) {
            ""
        }

        // if the anime isn't a favorite, set its title from source and update in db
        val title =
            if (remoteTitle.isNotEmpty() && !localAnime.favorite && !isScopedView) {
                remoteTitle
            } else {
                null
            }

        val coverLastModified =
            when {
                // Never refresh covers if the url is empty to avoid "losing" existing covers
                remoteAnime.thumbnail_url.isNullOrEmpty() -> null
                !manualFetch && localAnime.thumbnailUrl == remoteAnime.thumbnail_url -> null
                localAnime.isLocal() -> Instant.now().toEpochMilli()
                localAnime.hasCustomCover(coverCache) -> {
                    coverCache.deleteFromCache(localAnime, false)
                    null
                }
                else -> {
                    coverCache.deleteFromCache(localAnime, false)
                    Instant.now().toEpochMilli()
                }
            }

        val backgroundLastModified =
            when {
                // Never refresh backgrounds if the url is empty to avoid "losing" existing backgrounds
                remoteAnime.background_url.isNullOrEmpty() -> null
                !manualFetch && localAnime.backgroundUrl == remoteAnime.background_url -> null
                localAnime.isLocal() -> Instant.now().toEpochMilli()
                localAnime.hasCustomBackground(backgroundCache) -> {
                    backgroundCache.deleteFromCache(localAnime, false)
                    null
                }
                else -> {
                    backgroundCache.deleteFromCache(localAnime, false)
                    Instant.now().toEpochMilli()
                }
            }

        val latest = animeRepository.getAnimeById(localAnime.id)
        if (localAnime.getAnilistId() != null &&
            latest.getAnilistId() != localAnime.getAnilistId()
        ) {
            throw ProviderIdentityConflict()
        }

        val thumbnailUrl = remoteAnime.thumbnail_url?.takeIf { it.isNotEmpty() }
        val backgroundUrl = remoteAnime.background_url?.takeIf { it.isNotEmpty() }

        return animeRepository.updateAnime(
            AnimeUpdate(
                id = localAnime.id,
                title = title,
                coverLastModified = coverLastModified,
                backgroundLastModified = backgroundLastModified,
                author = remoteAnime.author,
                artist = remoteAnime.artist,
                description = remoteAnime.description,
                genre = remoteAnime.getGenres(),
                thumbnailUrl = thumbnailUrl,
                backgroundUrl = backgroundUrl,
                status = remoteAnime.status.toLong(),
                updateStrategy = remoteAnime.update_strategy,
                initialized = true,
                memo = JsonObject(
                    latest.memo.toMutableMap().apply {
                        putAll(remoteAnime.memo)
                        // Source parsers return fresh SAnime objects. App-confirmed identity, graph,
                        // feedback/cache scope and user mappings must survive a details refresh.
                        putAll(latest.memo.filterKeys { it.startsWith("yakusoku.") })
                    },
                ),
            ),
        )
    }
}
