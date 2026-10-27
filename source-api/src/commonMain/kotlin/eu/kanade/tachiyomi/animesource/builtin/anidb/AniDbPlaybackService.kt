/*
 * Copyright 2024-2026 Yuzono / Aniyomi Contributors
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

package eu.kanade.tachiyomi.animesource.builtin.anidb

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

class AniDbPlaybackService(
    private val client: OkHttpClient,
    private val json: Json,
    private val baseUrl: String = DEFAULT_PLAY_URL,
    private val headers: Headers = Headers.Builder().build(),
    private val hlsParser: HlsPlaylistParser = HlsPlaylistParser(),
) {

    private val playHeaders: Headers by lazy {
        headers.newBuilder()
            .set("Referer", "https://play.app/")
            .set("X-Requested-With", "PLAY")
            .build()
    }

    // ============================== Episodes ==============================

    fun episodeListRequest(anime: SAnime): Request {
        val postId = parsePostId(anime.url)
        return GET("$baseUrl/api/anime/$postId/episodes", headers)
    }

    fun parseEpisodeList(response: Response): List<SEpisode> {
        val episodes = json.decodeFromString<EpisodeListDto>(response.body.string()).list
        val minEpNumber = episodes.mapNotNull { it.number.toFloatOrNull() }.minOrNull() ?: 0f
        val offset = if (minEpNumber > 1f) minEpNumber - 1f else 0f
        return episodes.map { it.toSEpisode(offset) }.reversed()
    }

    suspend fun getEpisodeList(anime: SAnime): List<SEpisode> {
        val response = client.newCall(episodeListRequest(anime)).awaitSuccess()
        return parseEpisodeList(response)
    }

    // =============================== Hosters ==============================

    fun hosterListRequest(episode: SEpisode): Request {
        return GET("$baseUrl/api/episode/${episode.url}/servers", headers)
    }

    fun parseHosterList(response: Response): List<Hoster> {
        val servers = json.decodeFromString<ServerListDto>(response.body.string()).list
        return servers.distinctBy { it.id }.map { server ->
            val langCode = server.id.substringAfterLast('/')
            val langName = LANGUAGES[langCode] ?: langCode.uppercase()
            Hoster(
                hosterUrl = "$baseUrl/api/episode/${server.id}/iframe",
                hosterName = langName,
                internalData = langCode,
            )
        }
    }

    suspend fun getHosterList(episode: SEpisode): List<Hoster> {
        val response = client.newCall(hosterListRequest(episode)).awaitSuccess()
        return parseHosterList(response)
    }

    fun sortHosters(hosters: List<Hoster>, preferredLang: String = PREF_LANG_DEFAULT): List<Hoster> {
        return hosters.sortedByDescending { it.internalData.equals(preferredLang, ignoreCase = true) }
    }

    // =============================== Videos ===============================

    fun iframeRequest(hoster: Hoster): Request {
        return GET(hoster.hosterUrl, playHeaders)
    }

    suspend fun getVideoList(hoster: Hoster): List<Video> {
        val iframeResponse = client.newCall(iframeRequest(hoster)).awaitSuccess()
        val iframeDto = json.decodeFromString<IframeDto>(iframeResponse.body.string())
        return extractVideosFromPlaylist(iframeDto.link)
    }

    suspend fun extractVideosFromPlaylist(playlistUrl: String): List<Video> {
        val playlistResponse = client.newCall(GET(playlistUrl, headers)).awaitSuccess()
        val playlistContent = playlistResponse.body.string()

        val variants = hlsParser.parseMasterPlaylist(playlistUrl, playlistContent)
        if (variants.isNullOrEmpty()) {
            return listOf(
                Video(
                    url = playlistUrl,
                    quality = "Video",
                    videoUrl = playlistUrl,
                    headers = headers,
                ),
            )
        }

        return variants.map { variant ->
            val resolution = variant.resolution
            val qualityLabel = when {
                resolution != null -> {
                    val height = resolution.substringAfter('x').toIntOrNull()
                    if (height != null) "${height}p ($resolution)" else resolution
                }
                else -> "Video"
            }
            val videoUrl = variant.url
            Video(
                url = videoUrl,
                quality = qualityLabel,
                videoUrl = videoUrl,
                headers = headers,
                subtitleTracks = variant.subtitleTracks,
                audioTracks = variant.audioTracks,
            )
        }
    }

    fun sortVideos(videos: List<Video>, preferredQuality: String = PREF_QUALITY_DEFAULT): List<Video> {
        return videos.sortedByDescending { it.videoTitle.contains(preferredQuality, ignoreCase = true) }
    }

    // ============================== Helpers ===============================

    fun parsePostId(url: String): Long {
        val id = POST_ID_REGEX.find(url.trimEnd('/'))?.value?.toLong()
            ?: throw IllegalArgumentException("Invalid AniDB URL: $url")
        return if (id < POST_ID_OFFSET) id + POST_ID_OFFSET else id
    }

    companion object {
        const val DEFAULT_PLAY_URL = "https://play.anidb.app"
        private const val POST_ID_OFFSET = 1_000_000_000L
        private val POST_ID_REGEX = Regex("""\d+$""")

        const val PREF_QUALITY_KEY = "preferred_quality"
        const val PREF_QUALITY_DEFAULT = "1080p"
        val PREF_QUALITY_ENTRIES = listOf("1080p", "720p", "480p", "360p")

        const val PREF_LANG_KEY = "preferred_lang"
        const val PREF_LANG_DEFAULT = "jpn"
        val LANGUAGES = mapOf(
            "jpn" to "Japanese",
            "eng" to "English",
            "chi" to "Chinese",
            "kor" to "Korean",
        )
    }
}
