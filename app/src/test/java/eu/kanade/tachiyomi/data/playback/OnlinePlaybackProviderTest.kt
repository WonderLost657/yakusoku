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

import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.data.playback.animekai.AnimeKaiPlaybackProvider
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Headers
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

class OnlinePlaybackProviderTest {

    private val baseAnime = Anime.create().copy(
        id = 1L,
        title = "Attack on Titan (2013)",
        description = "Humanity fights Titans behind walls.",
        seasonNumber = 1.0,
        url = "kitsu:anime:7442",
        memo = buildJsonObject { put("yakusoku.kitsu_id", JsonPrimitive(7442L)) },
    )

    private val baseEpisode = Episode.create().copy(
        id = 101L,
        animeId = 1L,
        url = "kitsu:episode:998877",
        name = "To You, in 2000 Years",
        episodeNumber = 1.0,
        memo = buildJsonObject {
            put("kitsu_episode_id", JsonPrimitive("998877"))
            put("season_number", JsonPrimitive(1))
        },
    )

    // =========================================================================
    // 1. Anime and Episode Query Independence
    // =========================================================================

    @Test
    fun `OnlineAnimeQuery extracts title, year, and season independently of Kitsu or AniDB IDs`() {
        val query = OnlineAnimeQuery.fromAnime(baseAnime)

        assertEquals("Attack on Titan (2013)", query.title)
        assertEquals(2013, query.year)
        assertEquals(1.0, query.seasonNumber)
        // Internal Kitsu ID or URL is not part of the query
        assertFalse(query.title.contains("7442"))
    }

    @Test
    fun `OnlineEpisodeQuery extracts episode and season independently of Kitsu episode IDs`() {
        val query = OnlineEpisodeQuery.fromEpisode(baseEpisode, baseAnime)

        assertEquals(1.0, query.episodeNumber)
        assertEquals(1.0, query.seasonNumber)
        assertEquals("To You, in 2000 Years", query.episodeName)
    }

    // =========================================================================
    // 2. PlaybackFormat and MPV Compatibility
    // =========================================================================

    @Test
    fun `PlaybackFormat identifies HLS, Progressive MP4, and DASH streams correctly`() {
        assertEquals(PlaybackFormat.HLS, PlaybackFormat.fromUrl("https://stream.example/master.m3u8"))
        assertEquals(PlaybackFormat.HLS, PlaybackFormat.fromUrl("https://stream.example/video.m3u8?token=xyz"))
        assertEquals(PlaybackFormat.PROGRESSIVE_MP4, PlaybackFormat.fromUrl("https://stream.example/episode.mp4"))
        assertEquals(PlaybackFormat.PROGRESSIVE_MP4, PlaybackFormat.fromUrl("https://stream.example/video.mkv?auth=1"))
        assertEquals(PlaybackFormat.DASH, PlaybackFormat.fromUrl("https://stream.example/manifest.mpd"))
        assertEquals(PlaybackFormat.UNKNOWN, PlaybackFormat.fromUrl("https://stream.example/stream"))
    }

    @Test
    fun `PlaybackSource converts to MPV Video preserving headers, subtitles, and audio tracks`() {
        val headers = Headers.headersOf(
            "User-Agent", "Yakusoku/1.0",
            "Referer", "https://authorized-provider.com/",
        )
        val subtitles = listOf(
            Track("https://stream.example/sub_en.ass", "English (Full ASS)"),
            Track("https://stream.example/sub_ja.vtt", "Japanese (WebVTT)"),
        )
        val audioTracks = listOf(
            Track("https://stream.example/audio_ja.m4a", "Japanese (Original)"),
            Track("https://stream.example/audio_en.m4a", "English (Dub)"),
        )

        val source = PlaybackSource(
            url = "https://stream.example/master.m3u8",
            format = PlaybackFormat.HLS,
            quality = "1080p [HLS]",
            headers = headers,
            subtitleTracks = subtitles,
            audioTracks = audioTracks,
            isDrmProtected = false,
        )

        val video = source.toVideo("test_provider")

        assertEquals("https://stream.example/master.m3u8", video.videoUrl)
        assertEquals("1080p [HLS]", video.videoTitle)
        assertEquals("Yakusoku/1.0", video.headers?.get("User-Agent"))
        assertEquals("https://authorized-provider.com/", video.headers?.get("Referer"))
        assertEquals(2, video.subtitleTracks.size)
        assertEquals("English (Full ASS)", video.subtitleTracks[0].lang)
        assertEquals(2, video.audioTracks.size)
        assertEquals("English (Dub)", video.audioTracks[1].lang)
    }

    @Test
    fun `PlaybackSource rejects DRM-protected streams without authorized DRM module`() {
        val drmSource = PlaybackSource(
            url = "https://stream.example/widevine.mpd",
            format = PlaybackFormat.DASH,
            isDrmProtected = true,
        )

        val ex = assertThrows(PlaybackDrmUnsupportedException::class.java) {
            drmSource.toVideo("test_provider")
        }
        assertTrue(ex.message?.contains("DRM-protected") == true)
    }

    // =========================================================================
    // 3. Authorized Online Provider Resolution Flow
    // =========================================================================

    private class MockAuthorizedOnlineProvider : OnlinePlaybackProvider {
        override val providerId: String = "mock_authorized"
        override val displayName: String = "Mock Authorized Provider"
        override val isAuthorized: Boolean = true

        override suspend fun isAvailable(): Boolean = true

        override suspend fun matchAnime(query: OnlineAnimeQuery): OnlineAnimeMatch? {
            return if (query.title.contains("Attack on Titan")) {
                OnlineAnimeMatch(remoteAnimeId = "aot-series-1", title = query.title, seasonNumber = query.seasonNumber)
            } else {
                null
            }
        }

        override suspend fun matchEpisode(animeMatch: OnlineAnimeMatch, query: OnlineEpisodeQuery): OnlineEpisodeMatch? {
            return if (query.episodeNumber == 1.0) {
                OnlineEpisodeMatch(
                    remoteAnimeId = animeMatch.remoteAnimeId,
                    remoteEpisodeId = "ep-1-stream",
                    episodeNumber = 1.0,
                    seasonNumber = 1.0,
                )
            } else {
                null
            }
        }

        override suspend fun resolveSources(episodeMatch: OnlineEpisodeMatch): List<PlaybackSource> {
            return listOf(
                PlaybackSource(
                    url = "https://cdn.authorized.example/ep1.m3u8",
                    format = PlaybackFormat.HLS,
                    quality = "1080p [HLS]",
                    subtitleTracks = listOf(Track("https://cdn.authorized.example/sub.vtt", "en")),
                ),
            )
        }
    }

    @Test
    fun `MockAuthorizedOnlineProvider resolves hoster and videos via generic contract`() = runBlocking {
        val provider = MockAuthorizedOnlineProvider()

        val hosters = provider.getHosters(baseAnime, baseEpisode)
        assertEquals(1, hosters.size)
        val hoster = hosters.first()
        assertEquals("Mock Authorized Provider [Online]", hoster.hosterName)
        assertEquals("mock_authorized:aot-series-1:ep-1-stream", hoster.internalData)

        val videos = provider.getVideos(hoster)
        assertEquals(1, videos.size)
        val video = videos.first()
        assertEquals("https://cdn.authorized.example/ep1.m3u8", video.videoUrl)
        assertEquals("1080p [HLS]", video.videoTitle)
        assertEquals(1, video.subtitleTracks.size)
    }

    // =========================================================================
    // 4. Typed Error Handling
    // =========================================================================

    @Test
    fun `Typed playback exceptions differentiate auth, network, rate limits, and missing content`() {
        val authEx = PlaybackAuthException("Invalid token")
        assertEquals("Invalid token", authEx.message)

        val authorizationEx = PlaybackAuthorizationException("Unauthorized commercial redistribution")
        assertEquals("Unauthorized commercial redistribution", authorizationEx.message)

        val netEx = PlaybackNetworkException(statusCode = 503, message = "Service Unavailable")
        assertEquals(503, netEx.statusCode)
        assertEquals("Service Unavailable", netEx.message)

        val rateLimitEx = PlaybackRateLimitException()
        assertTrue(rateLimitEx.message?.contains("429") == true)

        val notFoundEx = PlaybackNotFoundException("Episode missing")
        assertEquals("Episode missing", notFoundEx.message)
    }

    // =========================================================================
    // 5. AnimeKai Feasibility and Unsuitability Verification
    // =========================================================================

    @Test
    fun `AnimeKaiPlaybackProvider evaluates to unauthorized and unavailable`() = runBlocking {
        val animeKai = AnimeKaiPlaybackProvider()

        assertEquals("animekai", animeKai.providerId)
        assertEquals("AnimeKai", animeKai.displayName)
        assertFalse(animeKai.isAuthorized)
        assertFalse(animeKai.isAvailable())

        // Attempting to match anime or episodes rejects with PlaybackAuthorizationException
        val animeQuery = OnlineAnimeQuery.fromAnime(baseAnime)
        assertThrows(PlaybackAuthorizationException::class.java) {
            runBlocking { animeKai.matchAnime(animeQuery) }
        }

        assertThrows(PlaybackAuthorizationException::class.java) {
            runBlocking { animeKai.getHosters(baseAnime, baseEpisode) }
        }
    }
}
