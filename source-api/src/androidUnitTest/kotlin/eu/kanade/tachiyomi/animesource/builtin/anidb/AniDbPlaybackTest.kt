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

package eu.kanade.tachiyomi.animesource.builtin.anidb

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException

class AniDbPlaybackTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var mockClient: OkHttpClient
    private lateinit var playbackService: AniDbPlaybackService
    private lateinit var source: AniDbSource
    private val hlsParser = HlsPlaylistParser()

    @BeforeEach
    fun setup() {
        mockClient = mockk()
        // Fast-fail any unmocked requests by default to guarantee tests never hang indefinitely
        every { mockClient.newCall(any()) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val exception = IOException("Unexpected unmocked network request: ${req.url}")
            every { call.execute() } throws exception
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onFailure(call, exception)
            }
            call
        }

        playbackService = AniDbPlaybackService(
            client = mockClient,
            json = json,
            baseUrl = AniDbPlaybackService.DEFAULT_PLAY_URL,
            headers = Headers.Builder().build(),
            hlsParser = hlsParser,
        )
        source = AniDbSource(client = mockClient, json = json)
    }

    private fun mockOkHttpResponse(
        urlSubstring: String,
        responseBody: String,
        code: Int = 200,
        contentType: String = "application/json",
    ) {
        every { mockClient.newCall(match { it.url.toString().contains(urlSubstring) }) } answers {
            val req = firstArg<Request>()
            val call = mockk<Call>()
            val response = Response.Builder()
                .request(req)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(responseBody.toResponseBody(contentType.toMediaType()))
                .build()

            every { call.execute() } returns response
            every { call.enqueue(any()) } answers {
                val callback = firstArg<Callback>()
                if (code in 200..299) {
                    callback.onResponse(call, response)
                } else {
                    callback.onFailure(call, IOException("HTTP error $code"))
                }
            }
            call
        }
    }

    private fun mockOkHttpFailure(urlSubstring: String, exception: IOException) {
        every { mockClient.newCall(match { it.url.toString().contains(urlSubstring) }) } answers {
            val call = mockk<Call>()
            every { call.execute() } throws exception
            every { call.enqueue(any()) } answers {
                firstArg<Callback>().onFailure(call, exception)
            }
            call
        }
    }

    // =========================================================================
    // 1. DTO Parsing & Model Transformation Tests
    // =========================================================================

    @Test
    fun `test EpisodeListDto parsing and SEpisode transformation with offset`() {
        val dto = json.decodeFromString<EpisodeListDto>(SAMPLE_EPISODES_JSON)
        assertEquals(3, dto.list.size)

        val firstDto = dto.list[0]
        assertEquals("ep-101", firstDto.id)
        assertEquals("1", firstDto.number)
        assertFalse(firstDto.filler)

        val fillerDto = dto.list[1]
        assertEquals("ep-102", fillerDto.id)
        assertEquals("2", fillerDto.number)
        assertTrue(fillerDto.filler)

        // With offset = 0
        val ep1 = firstDto.toSEpisode(0f)
        assertEquals("Episode 1", ep1.name)
        assertEquals(1f, ep1.episode_number)
        assertEquals("ep-101", ep1.url)
        assertFalse(ep1.fillermark)

        // With offset = 100 (e.g. movie/special indexing)
        val offsetDto = EpisodeDto(id = "ep-201", number = "101", filler = false)
        val epOffset = offsetDto.toSEpisode(100f)
        assertEquals("Episode 1", epOffset.name)
        assertEquals(1f, epOffset.episode_number)
    }

    @Test
    fun `test ServerListDto parsing and language resolution`() {
        val dto = json.decodeFromString<ServerListDto>(SAMPLE_SERVERS_JSON)
        assertEquals(4, dto.list.size)
        assertEquals("ep-101/jpn", dto.list[0].id)
        assertEquals("ep-101/eng", dto.list[1].id)
        assertEquals("ep-101/chi", dto.list[2].id)
        assertEquals("ep-101/spa", dto.list[3].id)
    }

    @Test
    fun `test IframeDto parsing`() {
        val dto = json.decodeFromString<IframeDto>("""{"link": "https://b1.xlsbox.com/hls/master.m3u8"}""")
        assertEquals("https://b1.xlsbox.com/hls/master.m3u8", dto.link)
    }

    // =========================================================================
    // 2. Post ID Parsing & URL Normalization Tests
    // =========================================================================

    @Test
    fun `test parsePostId handles raw id, old slug, and offset normalization`() {
        // Raw ID under offset gets offset added
        assertEquals(1000000042L, playbackService.parsePostId("42"))
        // ID already >= offset is preserved
        assertEquals(1000000042L, playbackService.parsePostId("1000000042"))
        // URL with slug and trailing slash
        assertEquals(1000000042L, playbackService.parsePostId("/anime/frieren-42/"))
        assertEquals(1000000042L, playbackService.parsePostId("https://anilab2.amdapi.click/anime/frieren-1000000042"))
    }

    @Test
    fun `test parsePostId throws IllegalArgumentException on invalid input`() {
        assertThrows(IllegalArgumentException::class.java) {
            playbackService.parsePostId("no-digits-here")
        }
    }

    // =========================================================================
    // 3. AniDbPlaybackService Episode & Hoster Flows
    // =========================================================================

    @Test
    fun `test episodeListRequest constructs correct URL`() {
        val anime = SAnime.create().apply { url = "42" }
        val request = playbackService.episodeListRequest(anime)
        assertEquals("https://play.anidb.app/api/anime/1000000042/episodes", request.url.toString())
        assertEquals("GET", request.method)
    }

    @Test
    fun `test getEpisodeList parses response and reverses to ascending order`() = runBlocking {
        mockOkHttpResponse("/api/anime/1000000042/episodes", SAMPLE_EPISODES_JSON)

        val anime = SAnime.create().apply { url = "42" }
        val episodes = playbackService.getEpisodeList(anime)

        assertEquals(3, episodes.size)
        // Original list in json is 1, 2, 3 -> reversed order is 3, 2, 1 as expected by reader/player
        assertEquals("Episode 3", episodes[0].name)
        assertEquals(3f, episodes[0].episode_number)
        assertEquals("Episode 2", episodes[1].name)
        assertTrue(episodes[1].fillermark)
        assertEquals("Episode 1", episodes[2].name)
        assertEquals("ep-101", episodes[2].url)
    }

    @Test
    fun `test hosterListRequest constructs correct URL`() {
        val episode = SEpisode.create().apply { url = "ep-101" }
        val request = playbackService.hosterListRequest(episode)
        assertEquals("https://play.anidb.app/api/episode/ep-101/servers", request.url.toString())
        assertEquals("GET", request.method)
    }

    @Test
    fun `test getHosterList parses servers and maps known language codes`() = runBlocking {
        mockOkHttpResponse("/api/episode/ep-101/servers", SAMPLE_SERVERS_JSON)

        val episode = SEpisode.create().apply { url = "ep-101" }
        val hosters = playbackService.getHosterList(episode)

        assertEquals(4, hosters.size)
        // Check Japanese mapping
        assertEquals("Japanese", hosters[0].hosterName)
        assertEquals("jpn", hosters[0].internalData)
        assertEquals("https://play.anidb.app/api/episode/ep-101/jpn/iframe", hosters[0].hosterUrl)

        // Check English mapping
        assertEquals("English", hosters[1].hosterName)
        assertEquals("eng", hosters[1].internalData)

        // Check Chinese mapping
        assertEquals("Chinese", hosters[2].hosterName)
        assertEquals("chi", hosters[2].internalData)

        // Check unknown language code fallback to uppercase
        assertEquals("SPA", hosters[3].hosterName)
        assertEquals("spa", hosters[3].internalData)
    }

    @Test
    fun `test sortHosters places preferred language first`() {
        val hosters = listOf(
            Hoster(hosterUrl = "url1", hosterName = "English", internalData = "eng"),
            Hoster(hosterUrl = "url2", hosterName = "Japanese", internalData = "jpn"),
            Hoster(hosterUrl = "url3", hosterName = "Chinese", internalData = "chi"),
        )

        val sortedJpn = playbackService.sortHosters(hosters, preferredLang = "jpn")
        assertEquals("jpn", sortedJpn.first().internalData)

        val sortedEng = playbackService.sortHosters(hosters, preferredLang = "eng")
        assertEquals("eng", sortedEng.first().internalData)
    }

    // =========================================================================
    // 4. Video & HLS Resolution Tests
    // =========================================================================

    @Test
    fun `test iframeRequest adds required play headers`() {
        val hoster = Hoster(hosterUrl = "https://play.anidb.app/api/episode/ep-101/jpn/iframe", hosterName = "Japanese")
        val request = playbackService.iframeRequest(hoster)

        assertEquals("https://play.anidb.app/api/episode/ep-101/jpn/iframe", request.url.toString())
        assertEquals("https://play.app/", request.header("Referer"))
        assertEquals("PLAY", request.header("X-Requested-With"))
    }

    @Test
    fun `test getVideoList resolves iframe and parses HLS variants with audio and subtitles`() = runBlocking {
        mockOkHttpResponse(
            urlSubstring = "/api/episode/ep-101/jpn/iframe",
            responseBody = """{"link": "https://b1.xlsbox.com/hls/master.m3u8"}""",
        )
        mockOkHttpResponse(
            urlSubstring = "https://b1.xlsbox.com/hls/master.m3u8",
            responseBody = SAMPLE_HLS_MASTER_PLAYLIST,
            contentType = "application/vnd.apple.mpegurl",
        )

        val hoster = Hoster(hosterUrl = "https://play.anidb.app/api/episode/ep-101/jpn/iframe", hosterName = "Japanese")
        val videos = playbackService.getVideoList(hoster)

        assertEquals(3, videos.size)

        // Sorted by bandwidth descending
        val v1080p = videos[0]
        assertEquals("1080p (1920x1080)", v1080p.videoTitle)
        assertEquals("https://b1.xlsbox.com/hls/1080p/index.m3u8", v1080p.videoUrl)
        assertEquals(2, v1080p.audioTracks.size)
        assertEquals("Japanese", v1080p.audioTracks[0].lang)
        assertEquals(2, v1080p.subtitleTracks.size)
        assertEquals("English", v1080p.subtitleTracks[0].lang)

        val v720p = videos[1]
        assertEquals("720p (1280x720)", v720p.videoTitle)
        assertEquals("https://b1.xlsbox.com/hls/720p/index.m3u8", v720p.videoUrl)

        val v480p = videos[2]
        assertEquals("480p (854x480)", v480p.videoTitle)
    }

    @Test
    fun `test extractVideosFromPlaylist falls back to single video when playlist is non-master`() = runBlocking {
        val mediaPlaylistUrl = "https://b1.xlsbox.com/hls/720p/index.m3u8"
        mockOkHttpResponse(
            urlSubstring = mediaPlaylistUrl,
            responseBody = SAMPLE_MEDIA_PLAYLIST,
            contentType = "application/vnd.apple.mpegurl",
        )

        val videos = playbackService.extractVideosFromPlaylist(mediaPlaylistUrl)
        assertEquals(1, videos.size)
        assertEquals("Video", videos[0].videoTitle)
        assertEquals(mediaPlaylistUrl, videos[0].videoUrl)
    }

    @Test
    fun `test sortVideos prioritizes preferred quality`() {
        val videos = listOf(
            Video(url = "u1", quality = "720p (1280x720)", videoUrl = "u1"),
            Video(url = "u2", quality = "1080p (1920x1080)", videoUrl = "u2"),
            Video(url = "u3", quality = "480p (854x480)", videoUrl = "u3"),
        )

        val sorted1080 = playbackService.sortVideos(videos, preferredQuality = "1080p")
        assertEquals("1080p (1920x1080)", sorted1080.first().videoTitle)

        val sorted720 = playbackService.sortVideos(videos, preferredQuality = "720p")
        assertEquals("720p (1280x720)", sorted720.first().videoTitle)
    }

    // =========================================================================
    // 5. HlsPlaylistParser Unit Tests
    // =========================================================================

    @Test
    fun `test HlsPlaylistParser filters out audio-only variants`() {
        val playlist = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=128000,CODECS="mp4a.40.2"
            audio_only.m3u8
        """.trimIndent()

        val variants = hlsParser.parseMasterPlaylist("https://cdn.example.com/master.m3u8", playlist)
        assertNotNull(variants)
        assertEquals(1, variants!!.size)
        assertEquals("https://cdn.example.com/1080p.m3u8", variants[0].url)
    }

    @Test
    fun `test HlsPlaylistParser resolves relative and absolute URIs correctly`() {
        val masterUrl = "https://cdn.example.com/hls/anime/master.m3u8?token=xyz"

        // Relative path
        assertEquals(
            "https://cdn.example.com/hls/anime/1080p.m3u8",
            hlsParser.resolveHlsUri(masterUrl, "1080p.m3u8"),
        )

        // Absolute root-relative path
        assertEquals(
            "https://cdn.example.com/streams/1080p.m3u8",
            hlsParser.resolveHlsUri(masterUrl, "/streams/1080p.m3u8"),
        )

        // Full URL
        assertEquals(
            "https://othercdn.net/stream.m3u8",
            hlsParser.resolveHlsUri(masterUrl, "https://othercdn.net/stream.m3u8"),
        )
    }

    @Test
    fun `test HlsPlaylistParser returns null for non-master playlist`() {
        val nonMaster = """
            #EXTM3U
            #EXT-X-TARGETDURATION:10
            #EXTINF:9.009,
            segment1.ts
        """.trimIndent()

        assertNull(hlsParser.parseMasterPlaylist("https://cdn.example.com/playlist.m3u8", nonMaster))
    }

    // =========================================================================
    // 6. Network Errors & Malformed Response Tests
    // =========================================================================

    @Test
    fun `test HTTP failure propagates IOException`() {
        mockOkHttpResponse("/api/anime/1000000042/episodes", "Not Found", code = 404)

        val anime = SAnime.create().apply { url = "42" }
        assertThrows(IOException::class.java) {
            runBlocking { playbackService.getEpisodeList(anime) }
        }
    }

    @Test
    fun `test network timeout propagates IOException`() {
        mockOkHttpFailure("/api/anime/1000000042/episodes", IOException("Connection timeout"))

        val anime = SAnime.create().apply { url = "42" }
        assertThrows(IOException::class.java) {
            runBlocking { playbackService.getEpisodeList(anime) }
        }
    }

    @Test
    fun `test malformed JSON throws SerializationException`() {
        mockOkHttpResponse("/api/anime/1000000042/episodes", "{ invalid json }")

        val anime = SAnime.create().apply { url = "42" }
        assertThrows(SerializationException::class.java) {
            runBlocking { playbackService.getEpisodeList(anime) }
        }
    }

    // =========================================================================
    // 7. AniDbSource Delegation Tests
    // =========================================================================

    @Test
    fun `test AniDbSource delegates getEpisodeList to playbackService`() = runBlocking {
        mockOkHttpResponse("/api/anime/1000000042/episodes", SAMPLE_EPISODES_JSON)

        val anime = SAnime.create().apply { url = "42" }
        val episodes = source.getEpisodeList(anime)

        assertEquals(3, episodes.size)
        assertEquals("Episode 3", episodes[0].name)
    }

    @Test
    fun `test AniDbSource delegates getHosterList to playbackService`() = runBlocking {
        mockOkHttpResponse("/api/episode/ep-101/servers", SAMPLE_SERVERS_JSON)

        val episode = SEpisode.create().apply { url = "ep-101" }
        val hosters = source.getHosterList(episode)

        assertEquals(4, hosters.size)
        // Default preferred language is Japanese ("jpn") -> sorted first
        assertEquals("Japanese", hosters.first().hosterName)
    }

    @Test
    fun `test AniDbSource delegates getVideoList to playbackService`() = runBlocking {
        mockOkHttpResponse(
            urlSubstring = "/api/episode/ep-101/jpn/iframe",
            responseBody = """{"link": "https://b1.xlsbox.com/hls/master.m3u8"}""",
        )
        mockOkHttpResponse(
            urlSubstring = "https://b1.xlsbox.com/hls/master.m3u8",
            responseBody = SAMPLE_HLS_MASTER_PLAYLIST,
            contentType = "application/vnd.apple.mpegurl",
        )

        val hoster = Hoster(hosterUrl = "https://play.anidb.app/api/episode/ep-101/jpn/iframe", hosterName = "Japanese")
        val videos = source.getVideoList(hoster)

        assertEquals(3, videos.size)
        // Default preferred quality is 1080p -> sorted first
        assertTrue(videos.first().videoTitle.contains("1080p"))
    }

    companion object {
        private const val SAMPLE_EPISODES_JSON = """
        {
            "list": [
                {"id": "ep-101", "number": "1", "filler": false},
                {"id": "ep-102", "number": "2", "filler": true},
                {"id": "ep-103", "number": "3", "filler": false}
            ]
        }
        """

        private const val SAMPLE_SERVERS_JSON = """
        {
            "list": [
                {"id": "ep-101/jpn"},
                {"id": "ep-101/eng"},
                {"id": "ep-101/chi"},
                {"id": "ep-101/spa"}
            ]
        }
        """

        private const val SAMPLE_HLS_MASTER_PLAYLIST = """
#EXTM3U
#EXT-X-VERSION:4
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio-group",NAME="Japanese",DEFAULT=YES,AUTOSELECT=YES,LANGUAGE="jpn",URI="audio/jpn.m3u8"
#EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio-group",NAME="English",DEFAULT=NO,AUTOSELECT=NO,LANGUAGE="eng",URI="audio/eng.m3u8"
#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs-group",NAME="English",DEFAULT=YES,AUTOSELECT=YES,LANGUAGE="eng",URI="subs/eng.vtt"
#EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs-group",NAME="Spanish",DEFAULT=NO,AUTOSELECT=NO,LANGUAGE="spa",URI="subs/spa.vtt"

#EXT-X-STREAM-INF:BANDWIDTH=6000000,AVERAGE-BANDWIDTH=5500000,RESOLUTION=1920x1080,FRAME-RATE=23.976,AUDIO="audio-group",SUBTITLES="subs-group"
1080p/index.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=3500000,AVERAGE-BANDWIDTH=3200000,RESOLUTION=1280x720,FRAME-RATE=23.976,AUDIO="audio-group",SUBTITLES="subs-group"
720p/index.m3u8
#EXT-X-STREAM-INF:BANDWIDTH=1500000,AVERAGE-BANDWIDTH=1400000,RESOLUTION=854x480,FRAME-RATE=23.976,AUDIO="audio-group",SUBTITLES="subs-group"
480p/index.m3u8
        """

        private const val SAMPLE_MEDIA_PLAYLIST = """
#EXTM3U
#EXT-X-VERSION:3
#EXT-X-TARGETDURATION:10
#EXT-X-MEDIA-SEQUENCE:0
#EXTINF:10.0,
segment0.ts
#EXTINF:10.0,
segment1.ts
#EXT-X-ENDLIST
        """
    }
}
