package eu.kanade.presentation.entries.anime.components

import eu.kanade.domain.auth.model.AuthTokens
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.sync.SyncPreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.tachiyomi.data.auth.storage.InMemoryTokenStorage
import eu.kanade.tachiyomi.data.sync.*
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import io.mockk.*
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import tachiyomi.domain.library.anime.LibraryAnime

class EpisodeProgressSyncRestorationTest {
    @Test fun `existing sync round trip restores millisecond values without rewriting units`() = runTest {
        val store = InMemoryPreferenceStore()
        val client = mockk<SyncClient>()
        val auth = mockk<AuthManager>()
        every { auth.isGuest() } returns false
        val anime = Anime.create().copy(id = 1, url = "/anime/1", favorite = true)
        val episode = Episode.create().copy(id = 2, animeId = 1, url = "/episode/1", lastSecondSeen = 13_000, totalSeconds = 1_420_000)
        val animeRepository = mockk<AnimeRepository>()
        coEvery { animeRepository.getLibraryAnime() } returns listOf(LibraryAnime(anime, 0, 1, 0, 0, 0, 0, 0, 0))
        val episodes = mockk<EpisodeRepository>(relaxed = true)
        coEvery { episodes.getEpisodeByAnimeId(1) } returns listOf(episode)
        coEvery { episodes.getEpisodeByUrlAndAnimeId(episode.url, 1) } returns episode
        val sent = slot<SyncPushRequest>()
        coEvery { client.push(capture(sent), any()) } returns Result.success(SyncPushResponse("test", 1, "", 0, 1, true))
        coEvery { client.pull(any(), any(), any(), any()) } answers {
            Result.success(SyncPullResponse(1, "", false, progressChanges = sent.captured.progressUpdates))
        }
        val update = slot<EpisodeUpdate>()
        coEvery { episodes.updateEpisode(capture(update)) } just Runs
        val manager = SyncManager(client, SyncPreferences(store), auth, InMemoryTokenStorage(AuthTokens("test-token")),
            animeRepository, episodes, UiPreferences(store), PlayerPreferences(store), AudioPreferences(store))
        assertTrue(manager.sync().getOrThrow() is SyncResult.Success)
        assertEquals(13_000.0, sent.captured.progressUpdates.single().progressSeconds)
        assertEquals(13_000L, update.captured.lastSecondSeen)
        assertEquals(1_420_000L, update.captured.totalSeconds)
        assertEquals("23m left", episodeProgressPresentation(update.captured.lastSecondSeen!!, update.captured.totalSeconds!!, false).remainingLabel)
    }
}
