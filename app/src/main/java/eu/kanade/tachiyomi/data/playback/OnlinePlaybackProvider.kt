/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.tachiyomi.data.playback

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Headers
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

/**
 * Standard video container and streaming formats supported by the MPV player engine.
 */
enum class PlaybackFormat {
    HLS,
    PROGRESSIVE_MP4,
    DASH,
    UNKNOWN,
    ;

    companion object {
        fun fromUrl(url: String): PlaybackFormat {
            val cleanUrl = url.substringBefore('?').lowercase()
            return when {
                cleanUrl.endsWith(".m3u8") -> HLS
                cleanUrl.endsWith(".mpd") -> DASH
                cleanUrl.endsWith(".mp4") || cleanUrl.endsWith(".mkv") -> PROGRESSIVE_MP4
                else -> UNKNOWN
            }
        }
    }
}

/**
 * Resolved playback stream with format, headers, subtitle tracks, audio tracks, and DRM attributes.
 */
data class PlaybackSource(
    val url: String,
    val format: PlaybackFormat,
    val quality: String = "Auto",
    val headers: Headers? = null,
    val subtitleTracks: List<Track> = emptyList(),
    val audioTracks: List<Track> = emptyList(),
    val isDrmProtected: Boolean = false,
) {
    fun toVideo(providerId: String): Video {
        if (isDrmProtected) {
            throw PlaybackDrmUnsupportedException(
                "DRM-protected streams cannot be played without authorized DRM CDM module.",
            )
        }
        return Video(
            videoUrl = url,
            videoTitle = quality,
            headers = headers,
            subtitleTracks = subtitleTracks,
            audioTracks = audioTracks,
            internalData = "$providerId:$quality",
        )
    }
}

/**
 * Provider-independent anime query using confirmed identity and title metadata.
 * Completely decoupled from internal Kitsu and AniDB IDs.
 */
data class OnlineAnimeQuery(
    val title: String,
    val year: Int? = null,
    val seasonNumber: Double? = null,
    val titleVariants: List<String> = emptyList(),
) {
    companion object {
        private val YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")

        fun fromAnime(anime: Anime): OnlineAnimeQuery {
            val year = YEAR_REGEX.find(anime.title)?.value?.toIntOrNull()
                ?: anime.description?.let { YEAR_REGEX.find(it)?.value?.toIntOrNull() }

            return OnlineAnimeQuery(
                title = anime.title,
                year = year,
                seasonNumber = anime.seasonNumber.takeIf { it > 0.0 },
                titleVariants = listOfNotNull(anime.title).distinct(),
            )
        }
    }
}

/**
 * Provider-independent episode query using standard season and episode numbers.
 * Completely decoupled from internal Kitsu and AniDB IDs.
 */
data class OnlineEpisodeQuery(
    val episodeNumber: Double,
    val seasonNumber: Double? = null,
    val episodeName: String = "",
) {
    companion object {
        fun fromEpisode(episode: Episode, anime: Anime): OnlineEpisodeQuery {
            val seasonNum = episode.memo["season_number"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
                ?: anime.seasonNumber.takeIf { it > 0.0 }
                ?: 1.0

            return OnlineEpisodeQuery(
                episodeNumber = episode.episodeNumber,
                seasonNumber = seasonNum,
                episodeName = episode.name,
            )
        }
    }
}

/**
 * Matched anime entity on an online provider.
 */
data class OnlineAnimeMatch(
    val remoteAnimeId: String,
    val title: String,
    val seasonNumber: Double? = null,
)

/**
 * Matched episode entity on an online provider.
 */
data class OnlineEpisodeMatch(
    val remoteAnimeId: String,
    val remoteEpisodeId: String,
    val episodeNumber: Double,
    val seasonNumber: Double? = null,
)

/**
 * Provider-independent integration contract for legitimate online playback providers.
 */
interface OnlinePlaybackProvider : PlaybackResolver {

    /**
     * Whether the provider operates via an authorized, documented API or licensed agreement.
     */
    val isAuthorized: Boolean

    /**
     * Matches an anime title against the provider's remote catalog.
     */
    suspend fun matchAnime(query: OnlineAnimeQuery): OnlineAnimeMatch?

    /**
     * Matches an episode against the remote anime series.
     */
    suspend fun matchEpisode(animeMatch: OnlineAnimeMatch, query: OnlineEpisodeQuery): OnlineEpisodeMatch?

    /**
     * Resolves playable streams for the matched episode.
     */
    suspend fun resolveSources(episodeMatch: OnlineEpisodeMatch): List<PlaybackSource>

    // Bridges the provider-independent contract to the existing PlaybackResolver interface
    override suspend fun getHosters(anime: Anime, episode: Episode): List<Hoster> {
        if (!isAvailable()) {
            throw PlaybackConfigurationException("$displayName is not configured or currently unavailable.")
        }
        if (!isAuthorized) {
            throw PlaybackAuthorizationException(
                "$displayName does not have an authorized, documented API or licensing agreement.",
            )
        }

        val animeQuery = OnlineAnimeQuery.fromAnime(anime)
        val animeMatch = matchAnime(animeQuery)
            ?: throw PlaybackNotFoundException("No matching anime found on $displayName for '${anime.title}'.")

        val episodeQuery = OnlineEpisodeQuery.fromEpisode(episode, anime)
        val episodeMatch = matchEpisode(animeMatch, episodeQuery)
            ?: throw PlaybackNotFoundException(
                "No matching episode ${episode.episodeNumber} found on $displayName for '${anime.title}'.",
            )

        return listOf(
            Hoster(
                hosterName = "$displayName [Online]",
                hosterUrl = "online:$providerId:${episodeMatch.remoteAnimeId}:${episodeMatch.remoteEpisodeId}",
                internalData = "$providerId:${episodeMatch.remoteAnimeId}:${episodeMatch.remoteEpisodeId}",
            ),
        )
    }

    override suspend fun getVideos(hoster: Hoster): List<Video> {
        val parts = hoster.internalData.split(':')
        if (parts.size < 3) {
            throw PlaybackException("Malformed hoster internalData: ${hoster.internalData}")
        }
        val remoteAnimeId = parts[1]
        val remoteEpisodeId = parts[2]

        val match = OnlineEpisodeMatch(
            remoteAnimeId = remoteAnimeId,
            remoteEpisodeId = remoteEpisodeId,
            episodeNumber = 0.0,
        )

        val sources = resolveSources(match)
        if (sources.isEmpty()) {
            throw PlaybackNotFoundException("No media streams resolved from $displayName.")
        }

        return sources.map { it.toVideo(providerId) }
    }
}
