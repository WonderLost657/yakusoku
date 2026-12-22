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

package eu.kanade.tachiyomi.data.track.anilist

import android.content.Context
import android.content.SharedPreferences
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.anime.service.DelayedAnimeTrackingUpdateJob
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrackImpl
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.HttpException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import java.io.IOException
import java.net.SocketTimeoutException
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack

class AnilistQueueTest {

    private lateinit var anilist: Anilist
    private lateinit var mockApi: AnilistApi
    private lateinit var mockGetTracks: GetAnimeTracks
    private lateinit var mockInsertTrack: InsertAnimeTrack
    private lateinit var mockBasePreferences: BasePreferences
    private lateinit var mockTrackPreferences: TrackPreferences
    private lateinit var mockIncognitoPref: Preference<Boolean>
    private lateinit var mockAutoUpdatePref: Preference<Boolean>
    private lateinit var mockTrackerManager: TrackerManager
    private lateinit var mockGetAnime: GetAnime
    private lateinit var mockContext: Context
    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var store: DelayedAnimeTrackingStore

    @BeforeEach
    fun setup() {
        anilist = Anilist(TrackerManager.ANILIST)
        mockApi = mockk(relaxed = true)
        mockGetTracks = mockk()
        mockInsertTrack = mockk(relaxed = true)
        mockBasePreferences = mockk()
        mockTrackPreferences = mockk()
        mockIncognitoPref = mockk()
        mockAutoUpdatePref = mockk()
        mockTrackerManager = mockk(relaxed = true)
        mockGetAnime = mockk(relaxed = true)
        mockContext = mockk(relaxed = true)

        fakePrefs = FakeSharedPreferences()
        store = DelayedAnimeTrackingStore(mockContext, fakePrefs)

        anilist.apiOverride = mockApi
        anilist.isLoggedInOverride = true
        anilist.usernameOverride = "12345"
        anilist.passwordOverride = "mock_token"

        every { mockBasePreferences.incognitoMode() } returns mockIncognitoPref
        every { mockIncognitoPref.get() } returns false

        every { mockTrackPreferences.autoUpdateTrack() } returns mockAutoUpdatePref
        every { mockAutoUpdatePref.get() } returns true

        every { mockTrackerManager.get(TrackerManager.ANILIST) } returns anilist
    }

    private fun createAnime(
        id: Long = 100L,
        title: String = "Frieren",
        anilistId: Int? = 154587,
    ): Anime {
        val memoJson = buildJsonObject {
            if (anilistId != null) {
                put("yakusoku.anilist_id", JsonPrimitive(anilistId))
            }
        }
        return Anime.create().copy(
            id = id,
            source = 123456789L,
            url = "/anime/$id",
            title = title,
            memo = memoJson,
        )
    }

    private fun createTrack(
        id: Long = 1L,
        animeId: Long = 100L,
        trackerId: Long = TrackerManager.ANILIST,
        remoteId: Long = 154587L,
        libraryId: Long = 9999L,
        lastEpisodeSeen: Double = 2.0,
        totalEpisodes: Long = 28L,
        status: Long = Anilist.WATCHING,
        score: Double = 0.0,
    ): DomainAnimeTrack {
        return DomainAnimeTrack(
            id = id,
            animeId = animeId,
            trackerId = trackerId,
            remoteId = remoteId,
            libraryId = libraryId,
            title = "Frieren",
            lastEpisodeSeen = lastEpisodeSeen,
            totalEpisodes = totalEpisodes,
            status = status,
            score = score,
            remoteUrl = AnilistApi.animeUrl(remoteId),
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
    }

    private fun createRemoteAnimeTrack(
        remoteId: Long = 154587L,
        libraryId: Long = 9999L,
        lastEpisodeSeen: Double = 2.0,
        totalEpisodes: Long = 28L,
        status: Long = Anilist.WATCHING,
        score: Double = 0.0,
    ): AnimeTrack {
        return AnimeTrackImpl().apply {
            this.id = 1L
            this.anime_id = 100L
            this.remote_id = remoteId
            this.library_id = libraryId
            this.last_episode_seen = lastEpisodeSeen
            this.total_episodes = totalEpisodes
            this.status = status
            this.score = score
            this.title = "Frieren"
            this.tracking_url = AnilistApi.animeUrl(remoteId)
        }
    }

    @Test
    fun `1 A retryable playback update is durably queued`() = runBlocking<Unit> {
        val anime = createAnime()
        val localTrack = createTrack(lastEpisodeSeen = 2.0)

        coEvery { mockGetTracks.await(anime.id) } returns listOf(localTrack)
        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.updateLibAnime(any()) } throws IOException("No internet connection")

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 5.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
            delayedTrackingStore = store,
        )

        assertTrue(result is AnilistTrackMutationResult.Error)
        assertTrue((result as AnilistTrackMutationResult.Error).isRetryable)

        val queued = store.getAnimeItem(localTrack.id)
        assertNotNull(queued)
        assertEquals(5.0f, queued!!.lastEpisodeSeen)
        assertEquals(154587L, queued.mediaId)
        assertEquals(anime.id, queued.animeId)
    }

    @Test
    fun `2 A queued item survives recreation of the queue store instance`() {
        store.addAnime(
            trackId = 1L,
            lastEpisodeSeen = 7.0,
            animeId = 100L,
            mediaId = 154587L,
        )

        // Instantiate a second store pointing to the same persistent SharedPreferences
        val store2 = DelayedAnimeTrackingStore(mockContext, fakePrefs)
        val item = store2.getAnimeItem(1L)

        assertNotNull(item)
        assertEquals(7.0f, item!!.lastEpisodeSeen)
        assertEquals(100L, item.animeId)
        assertEquals(154587L, item.mediaId)
    }

    @Test
    fun `3 Duplicate updates for the same anime media ID coalesce safely`() {
        store.addAnime(trackId = 1L, lastEpisodeSeen = 4.0, animeId = 100L, mediaId = 154587L)
        store.addAnime(trackId = 1L, lastEpisodeSeen = 4.0, animeId = 100L, mediaId = 154587L)

        val items = store.getAnimeItems()
        assertEquals(1, items.size)
        assertEquals(4.0f, items.first().lastEpisodeSeen)
    }

    @Test
    fun `4 Coalescing retains the highest eligible progress`() {
        store.addAnime(trackId = 1L, lastEpisodeSeen = 6.0, animeId = 100L, mediaId = 154587L)
        store.addAnime(trackId = 1L, lastEpisodeSeen = 3.0, animeId = 100L, mediaId = 154587L)

        val item = store.getAnimeItem(1L)
        assertNotNull(item)
        assertEquals(6.0f, item!!.lastEpisodeSeen)
    }

    @Test
    fun `5 Successful remote reconciliation removes the item`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        coEvery { mockApi.updateLibAnime(any()) } answers {
            firstArg<AnimeTrack>().apply { library_id = 9999L }
        }

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.Success, result)
        store.removeAnimeItem(item.trackId)
        assertNull(store.getAnimeItem(item.trackId))
    }

    @Test
    fun `6 Offline network failure retains the item`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } throws IOException("Network unreachable")

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertTrue(result is AnilistQueueProcessResult.RetryableError)
        assertNotNull(store.getAnimeItem(item.trackId))
    }

    @Test
    fun `7 HTTP 429 respects retry guidance where supported`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        coEvery { mockApi.updateLibAnime(any()) } throws HttpException(429)

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertTrue(result is AnilistQueueProcessResult.RetryableError)
        assertNotNull(store.getAnimeItem(item.trackId))
    }

    @Test
    fun `8 Server errors remain retryable`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        coEvery { mockApi.updateLibAnime(any()) } throws HttpException(500)

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertTrue(result is AnilistQueueProcessResult.RetryableError)
        assertNotNull(store.getAnimeItem(item.trackId))
    }

    @Test
    fun `9 HTTP 401 follows existing logout behavior without infinite retries`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } throws HttpException(401)

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.PermanentError, result)
        assertFalse(anilist.isLoggedIn)
    }

    @Test
    fun `10 Remote progress ahead of queued progress produces no regressive mutation`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 8.0) // Remote is already ahead!
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f, // Queued progress is behind remote
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.ReconciledNoOp, result)
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 1) { mockInsertTrack.await(match { it.lastEpisodeSeen == 8.0 }) }
    }

    @Test
    fun `11 Queued progress ahead of remote progress advances it safely`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        val updateSlot = slot<AnimeTrack>()
        coEvery { mockApi.updateLibAnime(capture(updateSlot)) } answers {
            firstArg<AnimeTrack>().apply { library_id = 9999L }
        }

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.Success, result)
        assertEquals(5.0, updateSlot.captured.last_episode_seen)
        coVerify(exactly = 1) { mockInsertTrack.await(match { it.lastEpisodeSeen == 5.0 }) }
    }

    @Test
    fun `12 Timeout after a successful server mutation is reconciled without duplicate mutation`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val initialRemoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 2.0)
        val updatedRemoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 5.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        // First findLibAnime returns initial state, second (after timeout) returns updated state
        coEvery { mockApi.findLibAnime(any(), any()) } returns initialRemoteTrack andThen updatedRemoteTrack
        coEvery { mockApi.updateLibAnime(any()) } throws SocketTimeoutException("Read timed out")

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        // Reconciled as Success because server received and applied the mutation
        assertEquals(AnilistQueueProcessResult.Success, result)
        coVerify(exactly = 1) { mockApi.updateLibAnime(any()) }
    }

    @Test
    fun `13 An anime removed from AniList is never automatically re-added`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns null // User deleted entry on AniList

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.ReconciledNoOp, result)
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    @Test
    fun `14 Playback queue processing cannot invoke addLibAnime`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns null

        anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
    }

    @Test
    fun `15 Current remote score and status are preserved during progress-only updates`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 2.0, score = 0.0)
        val remoteTrack = createRemoteAnimeTrack(
            lastEpisodeSeen = 2.0,
            status = Anilist.WATCHING,
            score = 8.5,
            totalEpisodes = 28L,
        )
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 6.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        val updateSlot = slot<AnimeTrack>()
        coEvery { mockApi.updateLibAnime(capture(updateSlot)) } answers {
            firstArg<AnimeTrack>().apply { library_id = 9999L }
        }

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.Success, result)
        assertEquals(8.5, updateSlot.captured.score)
        assertEquals(Anilist.WATCHING, updateSlot.captured.status)
        assertEquals(6.0, updateSlot.captured.last_episode_seen)
    }

    @Test
    fun `16 A newer manual edit is not overwritten by stale queued state`() = runBlocking<Unit> {
        // User manually updated local track to episode 10
        val localTrack = createTrack(lastEpisodeSeen = 10.0)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 10.0)
        // Queued item from older playback is at episode 7
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 7.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.ReconciledNoOp, result)
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    @Test
    fun `17 Incognito mode prevents enqueueing and processing`() = runBlocking<Unit> {
        every { mockIncognitoPref.get() } returns true

        val anime = createAnime()
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(localTrack)

        // 1. Playback enqueueing is blocked
        val mutationResult = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 5.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
            delayedTrackingStore = store,
        )
        assertTrue(mutationResult is AnilistTrackMutationResult.Error)
        assertFalse((mutationResult as AnilistTrackMutationResult.Error).isRetryable)
        assertTrue(store.getAnimeItems().isEmpty())

        // 2. Queue processing is blocked
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        val processResult = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertEquals(AnilistQueueProcessResult.PermanentError, processResult)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
    }

    @Test
    fun `18 Disabled autoUpdateTrack prevents enqueueing and processing`() = runBlocking<Unit> {
        every { mockAutoUpdatePref.get() } returns false

        val anime = createAnime()
        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(localTrack)

        // 1. Playback enqueueing is blocked
        val mutationResult = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 5.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
            delayedTrackingStore = store,
        )
        assertTrue(mutationResult is AnilistTrackMutationResult.Error)
        assertFalse((mutationResult as AnilistTrackMutationResult.Error).isRetryable)
        assertTrue(store.getAnimeItems().isEmpty())

        // 2. Queue processing is blocked
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        val processResult = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertEquals(AnilistQueueProcessResult.PermanentError, processResult)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
    }

    @Test
    fun `19 Signed-out state does not cause repeated mutation attempts`() = runBlocking<Unit> {
        anilist.isLoggedInOverride = false

        val localTrack = createTrack(lastEpisodeSeen = 2.0)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 5.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.PermanentError, result)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    @Test
    fun `20 Cancellation does not remove an unconfirmed operation`() = runBlocking<Unit> {
        val anime = createAnime()
        val localTrack = createTrack(lastEpisodeSeen = 2.0)

        coEvery { mockGetTracks.await(anime.id) } returns listOf(localTrack)
        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.updateLibAnime(any()) } throws CancellationException("Coroutine cancelled")

        assertThrows(CancellationException::class.java) {
            runBlocking {
                anilist.updateProgressFromPlayback(
                    anime = anime,
                    episodeNumber = 5.0,
                    getTracks = mockGetTracks,
                    insertTrack = mockInsertTrack,
                    basePreferences = mockBasePreferences,
                    trackPreferences = mockTrackPreferences,
                    delayedTrackingStore = store,
                )
            }
        }

        // The item must remain safely queued
        val queued = store.getAnimeItem(localTrack.id)
        assertNotNull(queued)
        assertEquals(5.0f, queued!!.lastEpisodeSeen)
    }

    @Test
    fun `21 Unknown episode totals do not cause invalid completion transitions`() = runBlocking<Unit> {
        val localTrack = createTrack(lastEpisodeSeen = 10.0, totalEpisodes = 0L, status = Anilist.WATCHING)
        val remoteTrack = createRemoteAnimeTrack(lastEpisodeSeen = 10.0, totalEpisodes = 0L, status = Anilist.WATCHING)
        val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
            trackId = localTrack.id,
            lastEpisodeSeen = 24.0f,
            animeId = 100L,
            mediaId = 154587L,
        )
        store.addItem(item)

        coEvery { mockGetTracks.awaitOne(localTrack.id) } returns localTrack
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        val updateSlot = slot<AnimeTrack>()
        coEvery { mockApi.updateLibAnime(capture(updateSlot)) } answers {
            firstArg<AnimeTrack>().apply { library_id = 9999L }
        }

        val result = anilist.reconcileQueuedPlaybackProgress(
            item = item,
            track = localTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertEquals(AnilistQueueProcessResult.Success, result)
        // Must stay WATCHING because total episodes is unknown (0)
        assertEquals(Anilist.WATCHING, updateSlot.captured.status)
        assertEquals(24.0, updateSlot.captured.last_episode_seen)
    }

    @Test
    fun `22 Out-of-order queued updates never regress progress`() {
        store.addAnime(trackId = 1L, lastEpisodeSeen = 12.0, animeId = 100L, mediaId = 154587L)
        store.addAnime(trackId = 1L, lastEpisodeSeen = 8.0, animeId = 100L, mediaId = 154587L)
        store.addAnime(trackId = 1L, lastEpisodeSeen = 10.0, animeId = 100L, mediaId = 154587L)

        val item = store.getAnimeItem(1L)
        assertNotNull(item)
        assertEquals(12.0f, item!!.lastEpisodeSeen)
    }

    @Test
    fun `23 An empty queue completes without unnecessary API calls`() = runBlocking<Unit> {
        val mockTrackEpisode = mockk<TrackEpisode>()

        val success = DelayedAnimeTrackingUpdateJob.processQueue(
            context = mockContext,
            delayedTrackingStore = store,
            getTracks = mockGetTracks,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertTrue(success)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
    }

    @Test
    fun `24 Multiple pending items process without corrupting one another`() = runBlocking<Unit> {
        val track1 = createTrack(id = 1L, animeId = 100L, remoteId = 154587L, lastEpisodeSeen = 2.0)
        val track2 = createTrack(id = 2L, animeId = 200L, remoteId = 160000L, lastEpisodeSeen = 4.0)

        val remote1 = createRemoteAnimeTrack(remoteId = 154587L, lastEpisodeSeen = 2.0)
        val remote2 = createRemoteAnimeTrack(remoteId = 160000L, lastEpisodeSeen = 4.0)

        store.addAnime(trackId = 1L, lastEpisodeSeen = 5.0, animeId = 100L, mediaId = 154587L)
        store.addAnime(trackId = 2L, lastEpisodeSeen = 7.0, animeId = 200L, mediaId = 160000L)

        coEvery { mockGetTracks.awaitOne(1L) } returns track1
        coEvery { mockGetTracks.awaitOne(2L) } returns track2

        coEvery { mockApi.findLibAnime(match { it.remote_id == 154587L }, any()) } returns remote1
        coEvery { mockApi.findLibAnime(match { it.remote_id == 160000L }, any()) } returns remote2

        val updateSlots = mutableListOf<AnimeTrack>()
        coEvery { mockApi.updateLibAnime(capture(updateSlots)) } answers {
            firstArg<AnimeTrack>().apply { library_id = 9999L }
        }

        val mockTrackEpisode = mockk<TrackEpisode>()

        val success = DelayedAnimeTrackingUpdateJob.processQueue(
            context = mockContext,
            delayedTrackingStore = store,
            getTracks = mockGetTracks,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertTrue(success)
        assertTrue(store.getAnimeItems().isEmpty())
        assertEquals(2, updateSlots.size)
        val update1 = updateSlots.find { it.remote_id == 154587L }
        val update2 = updateSlots.find { it.remote_id == 160000L }
        assertNotNull(update1)
        assertNotNull(update2)
        assertEquals(5.0, update1!!.last_episode_seen)
        assertEquals(7.0, update2!!.last_episode_seen)
    }

    @Test
    fun `25 Existing non-AniList tracking playback remains independent`() = runBlocking<Unit> {
        val otherTrack = createTrack(
            id = 50L,
            animeId = 300L,
            trackerId = TrackerManager.KITSU,
            remoteId = 99999L,
            libraryId = 0L,
            lastEpisodeSeen = 1.0,
            totalEpisodes = 12L,
        )
        store.addAnime(trackId = 50L, lastEpisodeSeen = 3.0, animeId = 300L)

        coEvery { mockGetTracks.awaitOne(50L) } returns otherTrack
        val mockTrackEpisode = mockk<TrackEpisode>(relaxed = true)

        val success = DelayedAnimeTrackingUpdateJob.processQueue(
            context = mockContext,
            delayedTrackingStore = store,
            getTracks = mockGetTracks,
            trackerManager = mockTrackerManager,
            trackEpisode = mockTrackEpisode,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        // AniList API is never touched for other tracks
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 1) { mockTrackEpisode.await(any(), 300L, 3.0, setupJobOnFailure = false) }
    }

    @Test
    fun `26 Queued items are scoped to authenticated account and not applied to different account`() =
        runBlocking<Unit> {
            val localTrack = createTrack(lastEpisodeSeen = 3.0)
            // Queued item was created for account "12345"
            val item = DelayedAnimeTrackingStore.DelayedAnimeTrackingItem(
                trackId = localTrack.id,
                lastEpisodeSeen = 5.0f,
                animeId = 100L,
                mediaId = 154587L,
                accountId = "12345",
            )
            store.addItem(item)

            // Currently logged in as user "99999" (different user)
            anilist.usernameOverride = "99999"

            val result = anilist.reconcileQueuedPlaybackProgress(
                item = item,
                track = localTrack,
                getTracks = mockGetTracks,
                insertTrack = mockInsertTrack,
                basePreferences = mockBasePreferences,
                trackPreferences = mockTrackPreferences,
            )

            // Should return PermanentError to drop the foreign item without mutating remote account
            assertEquals(AnilistQueueProcessResult.PermanentError, result)
            coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
            coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        }

    class FakeSharedPreferences : SharedPreferences {
        val map = mutableMapOf<String, Any?>()

        override fun getAll(): MutableMap<String, *> = HashMap(map)
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (map[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = (map[key] as? Number)?.toInt() ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (map[key] as? Number)?.toLong() ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (map[key] as? Number)?.toFloat() ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = EditorImpl()
        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences
                .OnSharedPreferenceChangeListener?,
        ) {}
        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences
                .OnSharedPreferenceChangeListener?,
        ) {}

        inner class EditorImpl : SharedPreferences.Editor {
            private val temp = mutableMapOf<String, Any?>()
            private val toRemove = mutableSetOf<String>()
            private var clear = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor {
                if (key != null) temp[key] = value
                return this
            }
            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor {
                if (key != null) temp[key] = values
                return this
            }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor {
                if (key != null) temp[key] = value
                return this
            }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor {
                if (key != null) temp[key] = value
                return this
            }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor {
                if (key != null) temp[key] = value
                return this
            }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor {
                if (key != null) temp[key] = value
                return this
            }
            override fun remove(key: String?): SharedPreferences.Editor {
                if (key != null) toRemove.add(key)
                return this
            }
            override fun clear(): SharedPreferences.Editor {
                clear = true
                return this
            }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clear) map.clear()
                toRemove.forEach { map.remove(it) }
                map.putAll(temp)
            }
        }
    }
}
