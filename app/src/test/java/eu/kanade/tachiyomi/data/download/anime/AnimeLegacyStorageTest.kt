package eu.kanade.tachiyomi.data.download.anime

import android.content.Context
import android.net.Uri
import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.Video
import io.mockk.every
import io.mockk.mockk
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

class AnimeLegacyStorageTest {
    private val context = mockk<Context>(relaxed = true)
    private val provider = mockk<AnimeDownloadProvider>()
    private val cache = mockk<AnimeDownloadCache>()
    private val source = mockk<AnimeSource>()
    private val anime = Anime.create().copy(id = 1, source = 2, title = "Legacy anime")
    private val episode = Episode.create().copy(id = 3, animeId = 1, name = "Episode 1")

    private fun manager(): AnimeDownloadManager {
        Injekt.addSingleton<Json>(Json)
        return AnimeDownloadManager(
            context,
            mockk(),
            provider,
            cache,
            mockk(),
            mockk(),
            DownloadPreferences(InMemoryPreferenceStore()),
        )
    }

    @Test
    fun `previously downloaded episode still produces a playable local video`() {
        val directory = mockk<UniFile>()
        val videoFile = mockk<UniFile>()
        val metadataFile = mockk<UniFile>()
        val uri = mockk<Uri>()
        every { provider.findEpisodeDir(episode.name, null, anime.title, source) } returns directory
        every { directory.listFiles() } returns arrayOf(metadataFile, videoFile)
        every { metadataFile.type } returns "application/json"
        every { videoFile.type } returns "video/mp4"
        every { videoFile.uri } returns uri
        every { uri.toString() } returns "content://legacy/episode-1.mp4"

        val video = manager().buildVideo(source, anime, episode)

        assertEquals("content://legacy/episode-1.mp4", video.videoUrl)
        assertEquals(Video.State.READY, video.status)
    }

    @Test
    fun `legacy download presence and storage statistics still use filesystem cache`() {
        every { cache.isEpisodeDownloaded(episode.name, null, anime.title, anime.source, false) } returns true
        every { cache.getDownloadCount(anime) } returns 4
        every { cache.getDownloadSize(anime) } returns 8192L
        val manager = manager()
        assertTrue(manager.isEpisodeDownloaded(episode.name, null, anime.title, anime.source))
        assertEquals(4, manager.getDownloadCount(anime))
        assertEquals(8192L, manager.getDownloadSize(anime))
    }
}
