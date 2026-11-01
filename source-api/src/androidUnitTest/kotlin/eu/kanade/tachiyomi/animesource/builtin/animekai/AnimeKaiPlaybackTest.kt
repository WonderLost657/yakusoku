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

package eu.kanade.tachiyomi.animesource.builtin.animekai

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.model.Video
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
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
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class AnimeKaiPlaybackTest {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private lateinit var mockClient: OkHttpClient
    private lateinit var source: AnimeKaiSource
    private val hlsParser = HlsPlaylistParser()

    @BeforeEach
    fun setup() {
        mockClient = mockk()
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

        source = AnimeKaiSource(client = mockClient, json = json)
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
                .message(if (code == 200) "OK" else "Error")
                .body(responseBody.toResponseBody(contentType.toMediaType()))
                .build()

            every { call.execute() } returns response
            every { call.clone() } returns call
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

    // =========================================================================
    // 1. VRF Encryption
    // =========================================================================

    @Test
    fun `test VRF encryption produces deterministic URL safe token`() {
        val input = "Steins;Gate"
        val vrf1 = AnimeKaiExtractor.vrfEncrypt(input)
        val vrf2 = AnimeKaiExtractor.vrfEncrypt(input)
        assertEquals(vrf1, vrf2, "VRF encryption must be deterministic")
        assertTrue(vrf1.isNotEmpty())
        assertFalse(vrf1.contains(" "), "VRF output must be URL safe")
    }

    // =========================================================================
    // 2. Episode Discovery & Playback Identity Separation
    // =========================================================================

    @Test
    fun `test getEpisodeList discovers AnimeKai episodes and stores provider identity`() = runBlocking {
        val anime = SAnime.create().apply {
            url = "/watch/steinsgate-34#2051"
            title = "Steins;Gate"
        }

        val episodeHtml = """
            <div class="episodes">
                <ul>
                    <li>
                        <a data-num="1" data-ids="ep1-id" data-sub="1" data-dub="1" data-mal="9253" data-slug="turning-point" data-timestamp="1301980800">
                            <span class="d-title">Turning Point</span>
                        </a>
                    </li>
                    <li>
                        <a data-num="2" data-ids="ep2-id" data-sub="1" data-dub="0" data-mal="9253" data-slug="time-travel-paranoia" data-timestamp="1302585600">
                            <span class="d-title">Time Travel Paranoia</span>
                        </a>
                    </li>
                </ul>
            </div>
        """.trimIndent()

        val episodeListJson = """{"result": ${json.encodeToString(kotlinx.serialization.serializer(), episodeHtml)}}"""

        mockOkHttpResponse("/ajax/episode/list/2051", episodeListJson)
        // Mock Kitsu lookup returning empty (Kitsu metadata offline)
        mockOkHttpResponse("kitsu.io", """{"data": []}""")

        val episodes = source.getEpisodeList(anime)
        assertEquals(2, episodes.size)

        val ep1 = episodes.first { it.episode_number == 1f }
        assertEquals(1f, ep1.episode_number)
        assertEquals("Episode 1: Turning Point", ep1.name)
        assertEquals("ep1-id&epurl=/watch/steinsgate-34/ep-1&mal=9253&slug=turning-point&ts=1301980800", ep1.url)
        assertEquals("Sub & Dub", ep1.scanlator)
        assertEquals(1301980800000L, ep1.date_upload)

        // Verify independent playback memo keys
        assertEquals(ep1.url, ep1.memo["playback_episode_id"]?.toString()?.replace("\"", ""))
        assertEquals(ep1.url, ep1.memo["animekai.episode_id"]?.toString()?.replace("\"", ""))
    }

    // =========================================================================
    // 3. Playback ID Resolution & Legacy Protection
    // =========================================================================

    @Test
    fun `test resolvePlaybackId succeeds with valid AnimeKai URL`() {
        val ep = SEpisode.create().apply {
            url = "s-123&epurl=/watch/steinsgate-34/ep-1"
        }
        val resolved = source.resolvePlaybackId(ep)
        assertEquals("s-123&epurl=/watch/steinsgate-34/ep-1", resolved)
    }

    @Test
    fun `test resolvePlaybackId falls back to memo when URL is Kitsu identifier`() {
        val ep = SEpisode.create().apply {
            url = "kitsu:episode:45678"
            memo = buildJsonObject {
                put("playback_episode_id", JsonPrimitive("s-123&epurl=/watch/steinsgate-34/ep-1"))
            }
        }
        val resolved = source.resolvePlaybackId(ep)
        assertEquals("s-123&epurl=/watch/steinsgate-34/ep-1", resolved)
    }

    @Test
    fun `test resolvePlaybackId rejects legacy AniLab URL with clear diagnostic error`() {
        val legacyEp = SEpisode.create().apply {
            url = "/anime/steins-gate/ep-1" // legacy AniLab ID
        }
        val ex = assertThrows(IllegalArgumentException::class.java) {
            source.resolvePlaybackId(legacyEp)
        }
        assertTrue(ex.message!!.contains("legacy AniLab or Kitsu metadata identifier"))
        assertTrue(ex.message!!.contains("Please refresh the anime episode list"))
    }

    @Test
    fun `test resolvePlaybackId rejects Kitsu URL without AnimeKai playback ID`() {
        val kitsuOnlyEp = SEpisode.create().apply {
            url = "kitsu:episode:99999"
        }
        val ex = assertThrows(IllegalArgumentException::class.java) {
            source.resolvePlaybackId(kitsuOnlyEp)
        }
        assertTrue(ex.message!!.contains("legacy AniLab or Kitsu metadata identifier"))
    }

    // =========================================================================
    // 4. Server Discovery (Hoster List)
    // =========================================================================

    @Test
    fun `test getHosterList discovers servers and sorts by preferred type`() = runBlocking {
        val episode = SEpisode.create().apply {
            url = "ep1-ids&epurl=/watch/steinsgate-34/ep-1"
        }

        val serverHtml = """
            <div class="servers">
                <div class="type" data-type="sub">
                    <label>SUB</label>
                    <ul>
                        <li data-link-id="link-hd1">HD-1</li>
                        <li data-link-id="link-vid2">Vidstream-2</li>
                    </ul>
                </div>
                <div class="type" data-type="dub">
                    <label>DUB</label>
                    <ul>
                        <li data-link-id="link-hd1-dub">HD-1</li>
                    </ul>
                </div>
            </div>
        """.trimIndent()

        val serverResponseJson = """{"result": ${json.encodeToString(kotlinx.serialization.serializer(), serverHtml)}}"""
        mockOkHttpResponse("/ajax/server/list?servers=ep1-ids", serverResponseJson)

        val hosters = source.getHosterList(episode)
        assertEquals(3, hosters.size)

        // Sub servers should come first by default preferred type "Sub"
        val firstHoster = hosters[0]
        assertEquals("HD-1", firstHoster.hosterName)
        assertEquals("link-hd1", firstHoster.hosterUrl)
        assertTrue(firstHoster.internalData.startsWith("Sub\u0000"))

        val sortedDub = source.sortHosters(hosters, preferredType = "Dub", preferredServer = "HD-1")
        assertEquals("DUB", sortedDub.first().internalData.substringBefore("\u0000").uppercase())
    }

    // =========================================================================
    // 5. Critical Integration Test: Full Video Extraction Pipeline
    // =========================================================================

    @Test
    fun `test full MegaPlay video extraction pipeline with AES decryption, HMAC token and HLS parsing`() = runBlocking {
        val hoster = Hoster(
            hosterUrl = "link-hd1",
            hosterName = "HD-1",
            internalData = "Sub\u0000/watch/steinsgate-34/ep-1",
        )

        // 1. Mock /ajax/server?get=link-hd1 returning MegaPlay embed URL
        val embedUrl = "https://megaplay.buzz/stream/s-2/2051/sub?s=tcdn"
        val serverResultJson = """{"status":200,"result":{"url":"$embedUrl"}}"""
        mockOkHttpResponse("/ajax/server?get=link-hd1", serverResultJson)

        // 2. Mock MegaPlay embed HTML containing mediaId
        val embedHtml = """
            <!DOCTYPE html>
            <html>
                <body data-id="media-98765">
                    <div id="player"></div>
                </body>
            </html>
        """.trimIndent()
        mockOkHttpResponse("megaplay.buzz/stream/s-2/2051/sub", embedHtml, contentType = "text/html")

        // 3. Encrypt a test source URL with MegaPlay AES key and IV
        val rawSource = """{"file":"https://megap.shiora.top/stream/a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4/11223344556677889900aabbccddeeff/master.m3u8"}"""
        val keyBytes = ByteArray(32)
        val keySrc = "i?LMTAx0Q6,:}50U".toByteArray(StandardCharsets.UTF_8)
        System.arraycopy(keySrc, 0, keyBytes, 0, keySrc.size)
        val ivBytes = "W0;27ToaUpl_P%'c".toByteArray(StandardCharsets.UTF_8)

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(ivBytes))
        val encryptedBytes = cipher.doFinal(rawSource.toByteArray(StandardCharsets.UTF_8))
        val encryptedBase64 = Base64.getUrlEncoder().withoutPadding().encodeToString(encryptedBytes)

        val getSourcesJson = """
            {
                "enc": "$encryptedBase64",
                "tracks": [
                    {"file": "https://megaplay.buzz/sub/en.vtt", "label": "English"}
                ],
                "intro": {"start": 60, "end": 150},
                "outro": {"start": 1300, "end": 1390}
            }
        """.trimIndent()
        mockOkHttpResponse("/stream/getSources", getSourcesJson)

        // 4. Mock HLS master playlist returned by the signed URL
        val masterPlaylist = """
            #EXTM3U
            #EXT-X-VERSION:4
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080
            1080/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1280x720
            720/index.m3u8
        """.trimIndent()
        mockOkHttpResponse("master.m3u8", masterPlaylist, contentType = "application/vnd.apple.mpegurl")

        // Run video extraction
        val videos = source.getVideoList(hoster)
        assertFalse(videos.isEmpty(), "Extracted videos must not be empty")
        assertEquals(2, videos.size)

        val v1080 = videos[0]
        assertEquals("HD-1 - Sub - 1080p", v1080.videoTitle)
        assertEquals("https://megap.shiora.top/stream/a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4/11223344556677889900aabbccddeeff/1080/index.m3u8", v1080.videoUrl)
        assertEquals("https://megaplay.buzz/", v1080.headers?.get("Referer"))

        // Subtitles check
        assertEquals(1, v1080.subtitleTracks.size)
        assertEquals("English", v1080.subtitleTracks[0].lang)
        assertEquals("https://megaplay.buzz/sub/en.vtt", v1080.subtitleTracks[0].url)

        // Timestamps check (Intro & Outro)
        assertEquals(2, v1080.timestamps.size)
        assertEquals("Intro", v1080.timestamps[0].name)
        assertEquals(60.0, v1080.timestamps[0].start)
        assertEquals(150.0, v1080.timestamps[0].end)
        assertEquals("Outro", v1080.timestamps[1].name)

        // MPV and FFmpeg args check
        assertTrue(v1080.mpvArgs.any { it.first == "demuxer-lavf-o" && it.second == "force_mpegts=1" })
        assertTrue(v1080.ffmpegStreamArgs.any { it.first == "force_mpegts" && it.second == "1" })

        // Sorting check
        val sorted720 = source.sortVideos(videos, preferredQuality = "720")
        assertEquals("HD-1 - Sub - 720p", sorted720.first().videoTitle)
    }

    // =========================================================================
    // 6. HlsPlaylistParser Unit Tests
    // =========================================================================

    @Test
    fun `test HlsPlaylistParser parses variants and subtitle tracks correctly`() {
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",URI="eng.vtt"
            #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080,SUBTITLES="subs"
            https://example.com/hls/1080p.m3u8
        """.trimIndent()

        val variants = hlsParser.parseMasterPlaylist("https://example.com/hls/master.m3u8", master)
        assertNotNull(variants)
        assertEquals(1, variants!!.size)
        assertEquals("1920x1080", variants[0].resolution)
        assertEquals("https://example.com/hls/1080p.m3u8", variants[0].url)
        assertEquals(1, variants[0].subtitleTracks.size)
        assertEquals("English", variants[0].subtitleTracks[0].lang)
        assertEquals("https://example.com/hls/eng.vtt", variants[0].subtitleTracks[0].url)
    }
}
