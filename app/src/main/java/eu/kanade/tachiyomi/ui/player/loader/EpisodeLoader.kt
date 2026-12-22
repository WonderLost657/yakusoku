package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.items.episode.model.playbackSourceId
import eu.kanade.domain.items.episode.model.toSEpisode
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Hoster.Companion.toHosterList
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.online.ParsedAnimeHttpSource
import eu.kanade.tachiyomi.data.download.anime.AnimeDownloadManager
import eu.kanade.tachiyomi.data.playback.PlaybackException
import eu.kanade.tachiyomi.data.playback.PlaybackManager
import eu.kanade.tachiyomi.data.playback.PlaybackNotFoundException
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.franchise.CANONICAL_EPISODE_KEY
import tachiyomi.domain.entries.anime.model.franchise.CachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.CatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.EpisodeResolutionEngine
import tachiyomi.domain.entries.anime.model.franchise.FranchiseOffsetCalculator
import tachiyomi.domain.entries.anime.model.franchise.LayoutConfidence
import tachiyomi.domain.entries.anime.model.franchise.ProviderCatalogEntry
import tachiyomi.domain.entries.anime.model.franchise.ProviderEpisode
import tachiyomi.domain.entries.anime.model.franchise.ResolutionStatus
import tachiyomi.domain.entries.anime.model.franchise.getCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.withCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.items.episode.interactor.GetEpisodesByAnimeId
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import tachiyomi.source.local.io.anime.LocalAnimeSourceFileSystem
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * Loader used to retrieve the hosters for a given episode.
 */
class EpisodeLoader {
    companion object {

        /**
         * Returns a list of hosters of an [episode] based on the type of [source] used.
         *
         * @param episode the episode being parsed.
         * @param anime the anime of the episode.
         * @param source the source of the anime.
         */
        suspend fun getHosters(episode: Episode, anime: Anime, source: AnimeSource): List<Hoster> {
            val isDownloaded = isDownload(episode, anime)
            if (isDownloaded) {
                return getHostersOnDownloaded(episode, anime, source)
            }

            val playbackManager: PlaybackManager? = runCatching { Injekt.get<PlaybackManager>() }.getOrNull()
            if (playbackManager != null && playbackManager.isCustomResolverActive()) {
                val customHosters = playbackManager.getHosters(anime, episode)
                if (!customHosters.isNullOrEmpty()) {
                    return customHosters
                }
                throw PlaybackNotFoundException(
                    "No streams available from ${playbackManager.getActiveResolver()?.displayName ?: "playback provider"}",
                )
            }

            val targetEpisode = if (source is AnimeHttpSource) {
                resolvePlaybackEpisode(episode, anime, source)
            } else {
                episode
            }

            return when {
                source is AnimeHttpSource -> getHostersOnHttp(targetEpisode, source)
                source is LocalAnimeSource -> getHostersOnLocal(targetEpisode)
                else -> error("source not supported")
            }
        }

        internal suspend fun resolvePlaybackEpisode(
            episode: Episode,
            anime: Anime,
            source: AnimeSource,
        ): Episode {
            val getEpisodesByAnimeId: GetEpisodesByAnimeId =
                runCatching { Injekt.get<GetEpisodesByAnimeId>() }.getOrNull() ?: return episode
            val localEpisodes = runCatching { getEpisodesByAnimeId.await(anime.id) }.getOrNull() ?: return episode
            val updateAnime: UpdateAnime? = runCatching { Injekt.get<UpdateAnime>() }.getOrNull()
            val providerUrl = if (source.id == anime.source) {
                anime.url
            } else {
                (anime.memo["yakusoku.provider_url_${source.id}"] as? JsonPrimitive)?.content ?: return episode
            }
            return resolvePlaybackEpisodeInternal(
                episode = episode,
                anime = anime.copy(url = providerUrl),
                sourceId = source.id.toString(),
                localEpisodes = localEpisodes.filter { it.playbackSourceId(anime.source) == source.id },
                updateAnime = updateAnime,
            )
        }

        internal suspend fun resolvePlaybackEpisodeInternal(
            episode: Episode,
            anime: Anime,
            sourceId: String,
            localEpisodes: List<Episode>,
            updateAnime: UpdateAnime? = null,
        ): Episode {
            require(episode.animeId == anime.id && localEpisodes.all { it.animeId == anime.id }) {
                "Playback episodes do not belong to the selected local anime"
            }
            val anilistId = anime.getAnilistId() ?: return episode
            val franchiseGraph = anime.getFranchiseGraph() ?: return episode
            if (localEpisodes.isEmpty()) return episode
            val targetNode =
                (franchiseGraph.canonSeasons + franchiseGraph.relatedMedia).singleOrNull { it.anilistId == anilistId }
                    ?: error("Playback installment is outside the active franchise")
            require(
                tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity.sameFranchiseTitle(
                    anime.title,
                    listOfNotNull(
                        targetNode.title,
                        targetNode.englishTitle,
                        targetNode.romajiTitle,
                        targetNode.nativeTitle,
                    ) +
                        targetNode.synonyms,
                ),
            ) { "Stored provider catalog conflicts with confirmed AniList identity" }

            // A switching/refresh projection already selected this canonical episode's provider URL.
            // Reapplying an offset to its now-relative number can silently select another episode.
            if (episode.memo[CANONICAL_EPISODE_KEY]?.jsonPrimitive?.intOrNull == anilistId &&
                localEpisodes.any { it.id == episode.id && it.url == episode.url }
            ) {
                return episode
            }

            val cachedLayout = anime.getCachedCatalogLayout(sourceId, expectedProviderEntryId = anime.url)
            if (cachedLayout != null && cachedLayout.anilistId == anilistId) {
                val targetProviderEp = when (cachedLayout.layout) {
                    CatalogLayout.EXACT_PART -> episode.episodeNumber
                    CatalogLayout.CONTINUOUS_PART -> {
                        val offset = cachedLayout.appliedCourOffset
                        if (offset != null && offset > 0) episode.episodeNumber + offset else episode.episodeNumber
                    }
                    CatalogLayout.MERGED_SEASON -> {
                        val offset = cachedLayout.appliedMergedOffset ?: cachedLayout.appliedAbsoluteOffset
                        if (offset != null && offset > 0) episode.episodeNumber + offset else episode.episodeNumber
                    }
                    CatalogLayout.ABSOLUTE_ROOT -> {
                        val offset = cachedLayout.appliedAbsoluteOffset
                        if (offset != null && offset > 0) episode.episodeNumber + offset else episode.episodeNumber
                    }
                }
                val matched = localEpisodes.firstOrNull {
                    kotlin.math.abs(it.episodeNumber - targetProviderEp) < 0.001
                }
                if (matched != null) return matched
            }

            val rootNode = franchiseGraph.canonSeasons.find { it.anilistId == franchiseGraph.rootAnilistId }
            val isRootTitle = rootNode != null && anime.title.equals(rootNode.title, ignoreCase = true)
            val catalogEntry = ProviderCatalogEntry(
                providerId = sourceId,
                entryId = anime.url,
                title = anime.title,
                isFranchiseRoot = isRootTitle && franchiseGraph.canonSeasons.size > 1,
            )

            val providerEpisodes = localEpisodes.map { ep ->
                ProviderEpisode(
                    episodeId = ep.url,
                    episodeNumber = ep.episodeNumber.toDouble(),
                    name = ep.name,
                )
            }

            val offsetTable = FranchiseOffsetCalculator.calculateOffsets(franchiseGraph)

            val resolution = EpisodeResolutionEngine.resolve(
                targetAnilistId = anilistId,
                targetAnilistEpisodeNumber = episode.episodeNumber.toDouble(),
                franchiseGraph = franchiseGraph,
                offsetTable = offsetTable,
                catalogEntry = catalogEntry,
                providerEpisodes = providerEpisodes,
            )

            val isConfident = resolution.confidence == LayoutConfidence.HIGH_CONFIDENCE ||
                resolution.confidence == LayoutConfidence.MEDIUM_CONFIDENCE
            val isVerifiedForLayout = when (resolution.detectedLayout) {
                CatalogLayout.EXACT_PART -> true
                CatalogLayout.CONTINUOUS_PART -> resolution.appliedCourOffset != null
                CatalogLayout.MERGED_SEASON ->
                    resolution.appliedAbsoluteOffset != null ||
                        offsetTable.getOffsets(anilistId)?.absoluteOffset != null
                CatalogLayout.ABSOLUTE_ROOT -> resolution.appliedAbsoluteOffset != null
                null -> false
            }

            if (cachedLayout == null && resolution.detectedLayout != null && isConfident && isVerifiedForLayout) {
                val offsets = offsetTable.getOffsets(anilistId)
                val courOffsetToPersist = when (resolution.detectedLayout) {
                    CatalogLayout.EXACT_PART -> 0
                    CatalogLayout.CONTINUOUS_PART -> resolution.appliedCourOffset
                    else -> null
                }
                val mergedOffsetToPersist = when (resolution.detectedLayout) {
                    CatalogLayout.MERGED_SEASON -> resolution.appliedAbsoluteOffset ?: offsets?.absoluteOffset
                    else -> null
                }
                val absoluteOffsetToPersist = when (resolution.detectedLayout) {
                    CatalogLayout.ABSOLUTE_ROOT -> resolution.appliedAbsoluteOffset ?: offsets?.absoluteOffset
                    else -> null
                }

                val newCached = CachedCatalogLayout(
                    providerId = sourceId,
                    providerEntryId = anime.url,
                    anilistId = anilistId,
                    layout = resolution.detectedLayout!!,
                    appliedCourOffset = courOffsetToPersist,
                    appliedAbsoluteOffset = absoluteOffsetToPersist,
                    appliedMergedOffset = mergedOffsetToPersist,
                    timestamp = System.currentTimeMillis(),
                )
                updateAnime?.await(
                    AnimeUpdate(
                        id = anime.id,
                        memo = anime.withCachedCatalogLayout(newCached).memo,
                    ),
                )
            }

            if (resolution.status == ResolutionStatus.RESOLVED && resolution.resolvedProviderEpisodeId != null) {
                val matched = localEpisodes.firstOrNull { it.url == resolution.resolvedProviderEpisodeId }
                if (matched != null) return matched
            }

            return episode
        }

        /**
         * Returns true if the given [episode] is downloaded.
         *
         * @param episode the episode being parsed.
         * @param anime the anime of the episode.
         */
        fun isDownload(episode: Episode, anime: Anime): Boolean {
            val downloadManager: AnimeDownloadManager = Injekt.get()
            return downloadManager.isEpisodeDownloaded(
                episode.name,
                episode.scanlator,
                anime.title,
                anime.source,
                skipCache = true,
            )
        }

        private fun checkHasHosters(source: AnimeHttpSource): Boolean {
            var current: Class<in AnimeHttpSource> = source.javaClass
            while (true) {
                if (current == ParsedAnimeHttpSource::class.java ||
                    current == AnimeHttpSource::class.java ||
                    current == AnimeSource::class.java
                ) {
                    return false
                }
                if (current.declaredMethods.any {
                        it.name in
                            listOf("getHosterList", "hosterListRequest", "hosterListParse")
                    }
                ) {
                    return true
                }
                current = current.superclass ?: return false
            }
        }

        /**
         * Returns a list of hosters when the [episode] is online.
         *
         * @param episode the episode being parsed.
         * @param source the online source of the episode.
         */
        private suspend fun getHostersOnHttp(episode: Episode, source: AnimeHttpSource): List<Hoster> {
            // TODO(1.6): Remove else block when dropping support for ext lib <1.6
            var stage = "inspect_extension_api"
            return try {
                val hasHosters = checkHasHosters(source)
                stage = if (hasHosters) "list_hosters" else "list_episode_videos"
                if (hasHosters) {
                    source.getHosterList(episode.toSEpisode())
                        .let { source.run { it.sortHosters() } }
                        .also { if (it.isEmpty()) logPlaybackResolution("empty_hoster_list", source.id) }
                } else {
                    source.getVideoList(episode.toSEpisode())
                        .let { source.run { it.sortVideos() } }
                        .toHosterList()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw extensionPlaybackFailure(stage, source.id, e)
            } catch (e: LinkageError) {
                throw extensionPlaybackFailure(stage, source.id, e)
            }
        }

        /**
         * Returns the hoster when the [episode] is downloaded.
         *
         * @param episode the episode being parsed.
         * @param anime the anime of the episode.
         * @param source the source of the anime.
         */
        private fun getHostersOnDownloaded(
            episode: Episode,
            anime: Anime,
            source: AnimeSource,
        ): List<Hoster> {
            val downloadManager: AnimeDownloadManager = Injekt.get()
            return try {
                val video = downloadManager.buildVideo(source, anime, episode)
                listOf(video).toHosterList()
            } catch (e: Throwable) {
                emptyList()
            }
        }

        /**
         * Returns the hoster when the [episode] is from local source.
         *
         * @param episode the episode being parsed.
         */
        private fun getHostersOnLocal(
            episode: Episode,
        ): List<Hoster> {
            return try {
                val (animeDirName, episodeName) = episode.url.split('/', limit = 2)
                val fileSystem: LocalAnimeSourceFileSystem = Injekt.get()
                val videoFile = fileSystem.getBaseDirectory()
                    ?.findFile(animeDirName)
                    ?.findFile(episodeName)
                val videoUri = videoFile!!.uri

                val video = Video(
                    videoUri.toString(),
                    "Local source: ${episode.url}",
                )
                listOf(video).toHosterList()
            } catch (e: Exception) {
                emptyList()
            }
        }

        /**
         * Returns a list of videos of a [hoster] based on the type of [source] used.
         * Note that for every type of episode except non-downloaded online, `videoList`
         * will be set to null.
         *
         * @param source the source of the anime.
         * @param hoster the hoster.
         */
        private suspend fun getVideos(source: AnimeSource, hoster: Hoster): List<Video> {
            val playbackManager: PlaybackManager? = runCatching { Injekt.get<PlaybackManager>() }.getOrNull()
            if (playbackManager != null && playbackManager.supportsHoster(hoster)) {
                val resolverVideos = playbackManager.getVideos(hoster)
                if (!resolverVideos.isNullOrEmpty()) {
                    return resolverVideos
                }
                throw PlaybackException("No playable video streams found for hoster: ${hoster.hosterName}")
            }

            val videos = when {
                hoster.videoList != null -> hoster.videoList!!
                source is AnimeHttpSource -> source.getVideoList(hoster)
                else -> error("source not supported")
            }

            return if (source is AnimeHttpSource) {
                source.run { videos.sortVideos() }
            } else {
                videos
            }
        }

        suspend fun loadHosterVideos(source: AnimeSource, hoster: Hoster, force: Boolean = false): HosterState {
            if (!force && hoster.lazy) {
                return HosterState.Idle(hoster.hosterName)
            }

            return try {
                val videos = getVideos(source, hoster)
                when {
                    videos.isEmpty() -> logPlaybackResolution("empty_video_list", source.id)
                    videos.any {
                        it.initialized && !it.hasStreamUrl()
                    } -> logPlaybackResolution("invalid_stream_url", source.id)
                }
                HosterState.Ready(hoster.hosterName, videos, List(videos.size) { Video.State.QUEUE })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HosterState.Error(hoster.hosterName, extensionPlaybackFailure("list_hoster_videos", source.id, e))
            } catch (e: LinkageError) {
                HosterState.Error(hoster.hosterName, extensionPlaybackFailure("list_hoster_videos", source.id, e))
            }
        }
    }
}
