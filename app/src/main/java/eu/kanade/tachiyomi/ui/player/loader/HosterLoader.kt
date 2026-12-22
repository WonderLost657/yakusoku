package eu.kanade.tachiyomi.ui.player.loader

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.data.playback.PlaybackException
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.getChangedAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

class HosterLoader {
    companion object {
        /**
         * Check for the best video from the current hosterState.
         *
         * The first video with the `preferred` attribute is selected, however
         * if no such video is selected, choose the first stream or unresolved video.
         * If there are no viable videos at all, an error is thrown.
         *
         * @return the indices of the hoster & video
         */
        fun selectBestVideo(hosterState: List<HosterState>): Pair<Int, Int> {
            val availableHosters = hosterState.withIndex()
                .filter { (_, state) -> state is HosterState.Ready }

            // Check for first preferred
            val isCandidate: (Pair<Video, Video.State>) -> Boolean = { (video, state) ->
                when (state) {
                    Video.State.READY -> video.hasStreamUrl()
                    Video.State.QUEUE -> video.hasStreamUrl() || !video.initialized
                    else -> false
                }
            }
            val isPreferred: (Pair<Video, Video.State>) -> Boolean = { pair ->
                pair.first.preferred && isCandidate(pair)
            }
            val prefHosterIdx = availableHosters.indexOfFirst {
                (it.value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }.any(isPreferred)
            }
            if (prefHosterIdx != -1) {
                val videoList = (availableHosters[prefHosterIdx].value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }
                val prefVideoIdx = videoList.indexOfFirst(isPreferred)
                return availableHosters[prefHosterIdx].index to prefVideoIdx
            }

            // A deferred video can carry its resolver input in internalData or memo.
            val firstAvailableHosterIdx = availableHosters.indexOfFirst {
                (it.value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }.any(isCandidate)
            }
            if (firstAvailableHosterIdx != -1) {
                val videoList = (availableHosters[firstAvailableHosterIdx].value as HosterState.Ready).let { hoster ->
                    hoster.videoList zip hoster.videoState
                }
                val firstVideoIdx = videoList.indexOfFirst(isCandidate)
                return availableHosters[firstAvailableHosterIdx].index to firstVideoIdx
            }

            // No success
            return Pair(-1, -1)
        }

        class EarlyReturnException(val video: Video) : Exception()

        /**
         * Return the first loaded and valid "best" video, based on the criteria in the function `selectBestVideo` above.
         *
         * @param source The source for the episode
         * @param hosterList the list of hosters
         * @return the video, or null if no valid video was found
         */
        suspend fun getBestVideo(source: AnimeSource, hosterList: List<Hoster>): Video? {
            val hosterStates = MutableList<HosterState>(hosterList.size) { HosterState.Idle("") }

            return try {
                withContext(Dispatchers.IO) {
                    hosterList.mapIndexed { hosterIdx, hoster ->
                        async {
                            val hosterState = EpisodeLoader.loadHosterVideos(source, hoster)
                            hosterStates[hosterIdx] = hosterState

                            if (hosterState is HosterState.Ready) {
                                val prefIndex = hosterState.videoList.indexOfFirst { it.preferred && !it.initialized }
                                if (prefIndex != -1) {
                                    val video = hosterState.videoList[prefIndex]
                                    hosterStates[hosterIdx] =
                                        (hosterStates[hosterIdx] as HosterState.Ready).getChangedAt(
                                            prefIndex,
                                            video,
                                            Video.State.LOAD_VIDEO,
                                        )

                                    val resolution = resolveVideo(source, video)
                                    val resolvedVideo = resolution.getOrNull()
                                    if (resolvedVideo != null) {
                                        coroutineContext.cancelChildren()
                                        throw EarlyReturnException(resolvedVideo)
                                    }

                                    hosterStates[hosterIdx] =
                                        (hosterStates[hosterIdx] as HosterState.Ready).copy(
                                            failure = resolution.exceptionOrNull() as? PlaybackException,
                                        ).getChangedAt(
                                            prefIndex,
                                            video,
                                            Video.State.ERROR,
                                        )
                                }
                            }
                        }
                    }.awaitAll()

                    var (hosterIdx, videoIdx) = selectBestVideo(hosterStates)
                    while (hosterIdx != -1) {
                        val hosterState = hosterStates[hosterIdx] as HosterState.Ready
                        val video = hosterState.videoList[videoIdx]
                        hosterStates[hosterIdx] =
                            (hosterStates[hosterIdx] as HosterState.Ready).getChangedAt(
                                videoIdx,
                                video,
                                Video.State.LOAD_VIDEO,
                            )

                        val resolution = resolveVideo(source, video)
                        val resolvedVideo = resolution.getOrNull()
                        if (resolvedVideo != null) {
                            coroutineContext.cancelChildren()
                            return@withContext resolvedVideo
                        }

                        hosterStates[hosterIdx] =
                            (hosterStates[hosterIdx] as HosterState.Ready).copy(
                                failure = resolution.exceptionOrNull() as? PlaybackException,
                            ).getChangedAt(
                                videoIdx,
                                video,
                                Video.State.ERROR,
                            )
                        val newResult = selectBestVideo(hosterStates)
                        hosterIdx = newResult.first
                        videoIdx = newResult.second
                    }

                    coroutineContext.cancelChildren()
                    hosterStates.firstNotNullOfOrNull { it.failure }?.let { throw it }
                    return@withContext null
                }
            } catch (e: EarlyReturnException) {
                e.video
            }
        }

        internal suspend fun resolveVideo(source: AnimeSource?, video: Video): Result<Video> {
            val resolvedVideo = try {
                if (source is AnimeHttpSource && !video.initialized) {
                    val candidate = if (video.videoUrl == "null") {
                        video.copy(videoUrl = source.getVideoUrl(video))
                    } else {
                        video
                    }
                    source.resolveVideo(candidate)
                } else {
                    video
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Result.failure(extensionPlaybackFailure("resolve_video", source?.id, e))
            } catch (e: LinkageError) {
                return Result.failure(extensionPlaybackFailure("resolve_video", source?.id, e))
            }
            if (resolvedVideo == null || !resolvedVideo.hasStreamUrl()) {
                logPlaybackResolution(
                    if (resolvedVideo ==
                        null
                    ) {
                        "no_resolved_video"
                    } else {
                        "invalid_stream_url"
                    },
                    source?.id,
                )
                return Result.failure(PlaybackException("The playback source could not resolve a valid video URL."))
            }
            return Result.success(resolvedVideo.copy(initialized = true))
        }
    }
}

internal fun Video.hasStreamUrl(): Boolean = videoUrl.isNotBlank() && !videoUrl.trim().equals("null", ignoreCase = true)
