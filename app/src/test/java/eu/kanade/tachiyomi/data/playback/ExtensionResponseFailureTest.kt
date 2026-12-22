package eu.kanade.tachiyomi.data.playback

import eu.kanade.tachiyomi.animesource.model.Hoster
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.ui.player.controls.components.sheets.HosterState
import eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader
import eu.kanade.tachiyomi.ui.player.loader.HosterLoader
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.MissingFieldException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

@OptIn(ExperimentalSerializationApi::class)
class ExtensionResponseFailureTest {
    private val source = mockk<AnimeHttpSource> {
        every { id } returns 975930199828232260L
        every { any<List<Video>>().sortVideos() } answers { firstArg() }
    }
    private val hoster = Hoster(hosterName = "Fixture")
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `missing subtitle label aborts strict extension decoding but valid video can survive isolated subtitle parsing`() = runBlocking {
        val exception =
            assertThrows(MissingFieldException::class.java) { json.decodeFromString<EpisodeSource>(VALID_VIDEO) }
        assertEquals(listOf("label"), exception.missingFields)
        coEvery { source.getVideoList(hoster) } answers {
            json.decodeFromString<EpisodeSource>(VALID_VIDEO).sources.map { Video(videoUrl = it.url) }
        }
        val failure = EpisodeLoader.loadHosterVideos(source, hoster) as HosterState.Error
        assertEquals("The playback extension received an unexpected response format.", failure.failure.message)
        assertNull(failure.failure.cause)

        // A fixture with extension-side recovery checks required episode fields first.
        coEvery { source.getVideoList(hoster) } answers {
            val episode = json.decodeFromString<IsolatedSubtitles>(VALID_VIDEO)
            val tracks = episode.subtitles.mapNotNull {
                try {
                    val subtitle = json.decodeFromJsonElement<SubtitleData>(it)
                    Track(subtitle.file, subtitle.label)
                } catch (_: MissingFieldException) {
                    null
                }
            }
            episode.sources.map { Video(videoUrl = it.url, subtitleTracks = tracks, initialized = true) }
        }
        val resolved = HosterLoader.getBestVideo(source, listOf(hoster))
        assertEquals("https://example.invalid/fixture.mp4", resolved?.videoUrl)
        assertEquals(listOf("English"), resolved?.subtitleTracks?.map { it.lang })
    }

    @Test
    fun `six missing episode fields are rejected even when subtitles are parsed separately`() = runBlocking {
        val wrongShape = """{"error":"fixture rejected"}"""
        val expected = listOf("slug", "number", "providerId", "subType", "cached", "stale")
        assertEquals(
            expected,
            assertThrows(MissingFieldException::class.java) {
                json.decodeFromString<EpisodeSource>(wrongShape)
            }.missingFields,
        )
        assertEquals(
            expected,
            assertThrows(MissingFieldException::class.java) {
                json.decodeFromString<IsolatedSubtitles>(wrongShape)
            }.missingFields,
        )
        coEvery { source.getVideoList(hoster) } answers {
            json.decodeFromString<EpisodeSource>(wrongShape).sources.map { Video(videoUrl = it.url) }
        }
        val error = assertThrows(PlaybackException::class.java) {
            runBlocking { HosterLoader.getBestVideo(source, listOf(hoster)) }
        }
        assertEquals("The playback extension received an unexpected response format.", error.message)
    }

    @Test
    fun `HTTP error and an extension returning no videos are distinguishable`() = runBlocking {
        coEvery { source.getVideoList(hoster) } throws HttpException(503)
        val failure = EpisodeLoader.loadHosterVideos(source, hoster) as HosterState.Error
        assertEquals("The playback provider returned HTTP 503.", failure.failure.message)
        coEvery { source.getVideoList(hoster) } returns emptyList()
        val empty = EpisodeLoader.loadHosterVideos(source, hoster) as HosterState.Ready
        assertEquals(emptyList<Video>(), empty.videoList)
        assertNull(empty.failure)
        assertNull(HosterLoader.getBestVideo(source, listOf(hoster)))
    }

    @Test
    fun `playable results survive another hoster's schema failure`() = runBlocking {
        val broken = Hoster(hosterName = "Broken")
        val video = Video(videoUrl = "https://example.invalid/fixture.mp4", initialized = true)
        coEvery { source.getVideoList(broken) } answers {
            json.decodeFromString<EpisodeSource>(VALID_VIDEO).sources.map { Video(videoUrl = it.url) }
        }
        coEvery { source.getVideoList(hoster) } returns listOf(video)
        assertEquals(video, HosterLoader.getBestVideo(source, listOf(broken, hoster)))
    }

    // Fixture-only models with the required-field contract from the extension's serializers.
    @Serializable
    @SerialName("eu.kanade.tachiyomi.animeextension.en.anikage.SubtitleData")
    private data class SubtitleData(val file: String, val label: String, val kind: String)

    @Serializable
    @SerialName("eu.kanade.tachiyomi.animeextension.en.anikage.EpisodeSource")
    private data class EpisodeSource(
        val slug: String,
        val number: Int,
        val providerId: String,
        val subType: String,
        val sources: List<SourceData> = emptyList(),
        val subtitles: List<SubtitleData> = emptyList(),
        val cached: Boolean,
        val stale: Boolean,
    )

    @Serializable
    private data class SourceData(val url: String, val quality: String, val type: String?)

    @Serializable
    private data class IsolatedSubtitles(
        val slug: String,
        val number: Int,
        val providerId: String,
        val subType: String,
        val sources: List<SourceData> = emptyList(),
        val subtitles: List<JsonElement> = emptyList(),
        val cached: Boolean,
        val stale: Boolean,
    )

    private companion object {
        const val VALID_VIDEO = """{
            "slug":"fixture","number":1,"providerId":"fixture","subType":"sub","cached":false,"stale":false,
            "sources":[{"url":"https://example.invalid/fixture.mp4","quality":"fixture","type":null}],
            "subtitles":[{"file":"bad.vtt","kind":"captions"},{"file":"en.vtt","label":"English","kind":"captions"}]
        }"""
    }
}
