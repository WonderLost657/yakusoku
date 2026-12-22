package eu.kanade.tachiyomi.ui.library

import eu.kanade.domain.items.episode.interactor.SetSeenStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.download.service.DownloadPreferences
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.UpsertAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryUpdate
import tachiyomi.domain.history.anime.repository.AnimeHistoryRepository
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.interactor.UpdateEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.model.EpisodeUpdate
import tachiyomi.domain.items.episode.repository.EpisodeRepository
import java.util.Date

/** Production playback interactors against storage doubles, independent of any History screen model. */
class WatchDataPreservationTest {
    private class Store {
        var episode = Episode.create().copy(
            id = 42,
            animeId = 7,
            lastSecondSeen = 360,
            totalSeconds = 1440,
            seen = false,
        )
        var history = AnimeHistory(10, 42, Date(1700000000000))
        val episodes = mockk<EpisodeRepository>(relaxed = true)
        val histories = mockk<AnimeHistoryRepository>(relaxed = true)
        init {
            coEvery { episodes.getEpisodeById(42) } answers { episode }
            coEvery { episodes.updateEpisode(any()) } answers { this@Store.apply(firstArg<EpisodeUpdate>()) }
            coEvery { episodes.updateAllEpisodes(any()) } answers {
                firstArg<List<EpisodeUpdate>>().forEach(::apply)
            }
            coEvery { histories.getHistoryByAnimeId(7) } answers { listOf(history) }
            coEvery { histories.upsertAnimeHistory(any()) } answers {
                history = history.copy(seenAt = firstArg<AnimeHistoryUpdate>().seenAt)
            }
        }
        fun apply(update: EpisodeUpdate) {
            episode = episode.copy(
                lastSecondSeen = update.lastSecondSeen ?: episode.lastSecondSeen,
                totalSeconds = update.totalSeconds ?: episode.totalSeconds,
                seen = update.seen ?: episode.seen,
            )
        }
        fun assertHistoryNeverCleared() {
            coVerify(exactly = 0) { histories.deleteAllAnimeHistory() }
            coVerify(exactly = 0) { histories.resetHistoryByAnimeId(any()) }
            coVerify(exactly = 0) { histories.resetAnimeHistory(any()) }
        }
    }

    @Test fun `resume reads existing progress and last watched timestamp without a history view model`() = runBlocking {
        val store = Store()
        val episode = GetEpisode(store.episodes).await(42)!!
        assertEquals(360L, episode.lastSecondSeen)
        assertEquals(1440L, episode.totalSeconds)
        assertFalse(episode.seen)
        assertEquals(store.history, GetAnimeHistory(store.histories).await(7).single())
        store.assertHistoryNeverCleared()
    }

    @Test fun `player progress and timestamp updates still persist through existing services`() = runBlocking {
        val store = Store()
        UpdateEpisode(store.episodes).await(EpisodeUpdate(id = 42, lastSecondSeen = 720))
        val time = Date(1700000010000)
        UpsertAnimeHistory(store.histories).await(AnimeHistoryUpdate(42, time))
        assertEquals(720L, GetEpisode(store.episodes).await(42)?.lastSecondSeen)
        val restored = GetAnimeHistory(store.histories).await(7).single()
        assertEquals(10L, restored.id)
        assertEquals(time, restored.seenAt)
        store.assertHistoryNeverCleared()
    }

    @Test fun `marking completed preserves resume position and existing history`() = runBlocking {
        val store = Store()
        val service = SetSeenStatus(
            DownloadPreferences(InMemoryPreferenceStore()),
            mockk(relaxed = true),
            mockk(relaxed = true),
            store.episodes,
        )
        service.await(true, store.episode)
        assertTrue(GetEpisode(store.episodes).await(42)!!.seen)
        assertEquals(360L, store.episode.lastSecondSeen)
        assertEquals(1700000000000L, store.history.seenAt?.time)
        store.assertHistoryNeverCleared()
    }
}
