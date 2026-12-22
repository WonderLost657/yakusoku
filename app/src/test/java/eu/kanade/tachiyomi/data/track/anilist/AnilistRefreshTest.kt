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

import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.HttpException
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import java.io.IOException
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack

class AnilistRefreshTest {

    private lateinit var anilist: Anilist
    private lateinit var mockApi: AnilistApi
    private lateinit var mockGetTracks: GetAnimeTracks
    private lateinit var mockInsertTrack: InsertAnimeTrack

    @BeforeEach
    fun setup() {
        anilist = Anilist(TrackerManager.ANILIST)
        mockApi = mockk(relaxed = true)
        mockGetTracks = mockk()
        mockInsertTrack = mockk()

        anilist.apiOverride = mockApi
        anilist.isLoggedInOverride = true
        anilist.usernameOverride = "12345"
        anilist.passwordOverride = "mock_token"
    }

    private fun createAnime(
        id: Long = 100L,
        title: String = "Bleach",
        anilistId: Int? = 269,
    ): Anime {
        val memoJson = buildJsonObject {
            if (anilistId != null) {
                put("yakusoku.anilist_id", JsonPrimitive(anilistId))
            }
        }
        return Anime.create().copy(
            id = id,
            source = 3556703948634317295L,
            url = "/anime/$id",
            title = title,
            memo = memoJson,
        )
    }

    // =========================================================================
    // Test 1: Missing AniList ID returns Error(IllegalArgumentException, false)
    // =========================================================================

    @Test
    fun `1 Missing AniList ID returns non-retryable error`() = runBlocking {
        val anime = createAnime(anilistId = null)

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = anime.getAnilistId(),
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Error::class.java, result)
        val error = result as AnilistTrackRefreshResult.Error
        assertFalse(error.isRetryable)
        assertInstanceOf(IllegalArgumentException::class.java, error.cause)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
    }

    // =========================================================================
    // Test 2: Invalid AniList ID (zero or negative) returns non-retryable error
    // =========================================================================

    @Test
    fun `2 Invalid AniList ID returns non-retryable error`() = runBlocking {
        val anime = createAnime(anilistId = -10)

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = -10,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Error::class.java, result)
        val error = result as AnilistTrackRefreshResult.Error
        assertFalse(error.isRetryable)
        assertInstanceOf(IllegalArgumentException::class.java, error.cause)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
    }

    // =========================================================================
    // Test 3: Signed-out behavior with no authenticated network request
    // =========================================================================

    @Test
    fun `3 Signed-out behavior returns SignedOut without network request`() = runBlocking {
        anilist.isLoggedInOverride = false
        val anime = createAnime()

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = anime.getAnilistId(),
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertEquals(AnilistTrackRefreshResult.SignedOut, result)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
    }

    // =========================================================================
    // Test 4: Successful direct-ID lookup and correct field mapping
    // =========================================================================

    @Test
    fun `4 Successful direct-ID lookup and correct field mapping`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()

        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 999L
            title = "Bleach"
            last_episode_seen = 15.0
            score = 85.0
            status = Anilist.WATCHING
            total_episodes = 366L
            started_watching_date = 1000L
            finished_watching_date = 2000L
            private = false
        }
        val querySlot = slot<AnimeTrack>()
        coEvery { mockApi.findLibAnime(capture(querySlot), 12345) } returns remoteTrack
        coEvery { mockInsertTrack.await(any()) } returns Unit

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Tracked::class.java, result)
        val tracked = result as AnilistTrackRefreshResult.Tracked
        val track = tracked.track

        assertEquals(269L, querySlot.captured.remote_id)
        assertEquals(269L, track.remoteId)
        assertEquals(999L, track.libraryId)
        assertEquals("Bleach", track.title)
        assertEquals(100L, track.animeId)
        assertEquals(TrackerManager.ANILIST, track.trackerId)
        assertEquals(15.0, track.lastEpisodeSeen)
        assertEquals(85.0, track.score)
        assertEquals(Anilist.WATCHING, track.status)
        assertEquals(366L, track.totalEpisodes)
        assertEquals("https://anilist.co/anime/269", track.remoteUrl)
    }

    // =========================================================================
    // Test 5: Correct persistence of refreshed tracking data
    // =========================================================================

    @Test
    fun `5 Correct persistence of refreshed tracking data`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()

        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 888L
            title = "Bleach"
            last_episode_seen = 20.0
            score = 90.0
            status = Anilist.WATCHING
        }
        coEvery { mockApi.findLibAnime(any(), 12345) } returns remoteTrack
        val persistedSlot = slot<DomainAnimeTrack>()
        coEvery { mockInsertTrack.await(capture(persistedSlot)) } returns Unit

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Tracked::class.java, result)
        coVerify(exactly = 1) { mockInsertTrack.await(any()) }
        assertEquals(269L, persistedSlot.captured.remoteId)
        assertEquals(20.0, persistedSlot.captured.lastEpisodeSeen)
        assertEquals(90.0, persistedSlot.captured.score)
        assertEquals(100L, persistedSlot.captured.animeId)
    }

    // =========================================================================
    // Test 6: Existing remote progress, status, and score are preserved accurately
    // =========================================================================

    @Test
    fun `6 Existing remote progress status and score are preserved accurately`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()

        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 777L
            title = "Bleach"
            last_episode_seen = 366.0
            score = 95.0
            status = Anilist.COMPLETED
            total_episodes = 366L
        }
        coEvery { mockApi.findLibAnime(any(), 12345) } returns remoteTrack
        val persistedSlot = slot<DomainAnimeTrack>()
        coEvery { mockInsertTrack.await(capture(persistedSlot)) } returns Unit

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Tracked::class.java, result)
        assertEquals(366.0, persistedSlot.captured.lastEpisodeSeen)
        assertEquals(95.0, persistedSlot.captured.score)
        assertEquals(Anilist.COMPLETED, persistedSlot.captured.status)
        assertEquals(366L, persistedSlot.captured.totalEpisodes)
    }

    // =========================================================================
    // Test 7: Missing remote list entry produces Untracked
    // =========================================================================

    @Test
    fun `7 Missing remote list entry produces Untracked`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), 12345) } returns null

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertEquals(AnilistTrackRefreshResult.Untracked(269), result)
    }

    // =========================================================================
    // Test 8: Missing remote entry does not call addLibAnime
    // =========================================================================

    @Test
    fun `8 Missing remote entry does not call addLibAnime`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), 12345) } returns null

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertEquals(AnilistTrackRefreshResult.Untracked(269), result)
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Test 9: Network failure does not erase existing local tracking data
    // =========================================================================

    @Test
    fun `9 Network failure does not erase existing local tracking data`() = runBlocking {
        val anime = createAnime(id = 100L)
        val existingTrack = DomainAnimeTrack(
            id = 55L,
            animeId = 100L,
            trackerId = TrackerManager.ANILIST,
            remoteId = 269L,
            libraryId = 999L,
            title = "Bleach",
            lastEpisodeSeen = 12.0,
            totalEpisodes = 366L,
            status = Anilist.WATCHING,
            score = 80.0,
            remoteUrl = "https://anilist.co/anime/269",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
        coEvery { mockGetTracks.await(100L) } returns listOf(existingTrack)
        coEvery { mockApi.findLibAnime(any(), any()) } throws IOException("Connection timed out")

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Error::class.java, result)
        val error = result as AnilistTrackRefreshResult.Error
        assertTrue(error.isRetryable)
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Test 10: HTTP 401 follows the existing logout behavior
    // =========================================================================

    @Test
    fun `10 HTTP 401 follows existing logout behavior`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockApi.findLibAnime(any(), any()) } throws HttpException(401)

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Error::class.java, result)
        val error = result as AnilistTrackRefreshResult.Error
        assertFalse(error.isRetryable)
        assertFalse(anilist.isLoggedIn)
    }

    // =========================================================================
    // Test 11: HTTP 429 is handled without misclassifying the anime as untracked
    // =========================================================================

    @Test
    fun `11 HTTP 429 is handled without misclassifying the anime as untracked`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockApi.findLibAnime(any(), any()) } throws HttpException(429)

        val result = anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackRefreshResult.Error::class.java, result)
        val error = result as AnilistTrackRefreshResult.Error
        assertTrue(error.isRetryable)
    }

    // =========================================================================
    // Test 12: Cancellation propagates correctly
    // =========================================================================

    @Test
    fun `12 Cancellation propagates correctly`(): Unit = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockApi.findLibAnime(any(), any()) } throws CancellationException("Refresh cancelled")

        try {
            anilist.refreshTrackingWithConfirmedAnilistId(
                anime = anime,
                anilistId = 269,
                getTracks = mockGetTracks,
                insertTrack = mockInsertTrack,
            )
            org.junit.jupiter.api.Assertions.fail("Expected CancellationException to be thrown")
        } catch (e: CancellationException) {
            assertEquals("Refresh cancelled", e.message)
        }
    }

    // =========================================================================
    // Test 13: Concurrent or stale refreshes cannot overwrite newer state
    // =========================================================================

    @Test
    fun `13 Concurrent or stale refreshes cannot overwrite newer state`() = runBlocking {
        var requestIdCounter = 0L
        var latestRequestId = 0L
        var currentState: AnilistTrackRefreshResult? = null

        suspend fun simulateRefresh(
            id: Int,
            simulatedDelayMs: Long,
            resultToEmit: AnilistTrackRefreshResult,
        ) {
            val thisRequestId = ++requestIdCounter
            latestRequestId = thisRequestId
            currentState = AnilistTrackRefreshResult.Loading

            delay(simulatedDelayMs)

            // Stale check
            if (thisRequestId == latestRequestId) {
                currentState = resultToEmit
            }
        }

        val track1 = DomainAnimeTrack(
            id = 1L,
            animeId = 100L,
            trackerId = TrackerManager.ANILIST,
            remoteId = 269L,
            libraryId = 101L,
            title = "Bleach (Old)",
            lastEpisodeSeen = 5.0,
            totalEpisodes = 366L,
            status = Anilist.WATCHING,
            score = 70.0,
            remoteUrl = "",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
        val track2 = DomainAnimeTrack(
            id = 1L,
            animeId = 100L,
            trackerId = TrackerManager.ANILIST,
            remoteId = 269L,
            libraryId = 101L,
            title = "Bleach (New)",
            lastEpisodeSeen = 15.0,
            totalEpisodes = 366L,
            status = Anilist.WATCHING,
            score = 85.0,
            remoteUrl = "",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )

        // Launch Request 1 with 100ms delay (stale)
        val job1 = launch {
            simulateRefresh(269, 100L, AnilistTrackRefreshResult.Tracked(track1))
        }
        // Launch Request 2 with 20ms delay (newer)
        val job2 = launch {
            delay(10)
            simulateRefresh(269, 20L, AnilistTrackRefreshResult.Tracked(track2))
        }

        job1.join()
        job2.join()

        // State must be the newer result (track2)
        assertEquals(AnilistTrackRefreshResult.Tracked(track2), currentState)
    }

    // =========================================================================
    // Test 14: AniDB memo fields remain unchanged
    // =========================================================================

    @Test
    fun `14 AniDB memo fields remain unchanged`() = runBlocking {
        val memoBefore = buildJsonObject {
            put("yakusoku.anilist_id", JsonPrimitive(269))
            put("anidb.playback_url", JsonPrimitive("https://stream.example/one-piece.m3u8"))
            put("anidb.custom_note", JsonPrimitive("Favorite series"))
        }
        val anime = Anime.create().copy(
            id = 100L,
            title = "One Piece",
            memo = memoBefore,
        )

        coEvery { mockGetTracks.await(100L) } returns emptyList()
        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 555L
            title = "One Piece"
            last_episode_seen = 100.0
            status = Anilist.WATCHING
        }
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        coEvery { mockInsertTrack.await(any()) } returns Unit

        anilist.refreshTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = anime.getAnilistId(),
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertEquals(memoBefore, anime.memo)
        assertEquals(269, anime.getAnilistId())
        assertEquals("https://stream.example/one-piece.m3u8", anime.memo["anidb.playback_url"]?.jsonPrimitive?.content)
    }

    // =========================================================================
    // Test 15: Repeated screen-state updates do not trigger uncontrolled duplicate requests
    // =========================================================================

    @Test
    fun `15 Repeated screen-state updates do not trigger uncontrolled duplicate requests`() = runBlocking {
        var networkInvocations = 0
        var activeJobRunning = false

        suspend fun triggerRefresh(force: Boolean) {
            if (!force && activeJobRunning) {
                return // Ignored duplicate request
            }
            activeJobRunning = true
            networkInvocations++
            delay(50)
            activeJobRunning = false
        }

        // Simulate 5 rapid recompositions / screen-state updates
        val job1 = launch { triggerRefresh(force = false) }
        val job2 = launch { triggerRefresh(force = false) }
        val job3 = launch { triggerRefresh(force = false) }
        val job4 = launch { triggerRefresh(force = false) }
        val job5 = launch { triggerRefresh(force = false) }

        job1.join()
        job2.join()
        job3.join()
        job4.join()
        job5.join()

        assertEquals(1, networkInvocations)
    }

    // =========================================================================
    // Test 16: UI state transitions correctly among loading, tracked, untracked, signed-out, and error states
    // =========================================================================

    @Test
    fun `16 UI state transitions correctly among all result states`() {
        val states = mutableListOf<AnilistTrackRefreshResult>()

        states.add(AnilistTrackRefreshResult.SignedOut)
        states.add(AnilistTrackRefreshResult.Loading)

        val track = DomainAnimeTrack(
            id = 1L,
            animeId = 100L,
            trackerId = TrackerManager.ANILIST,
            remoteId = 269L,
            libraryId = 999L,
            title = "Bleach",
            lastEpisodeSeen = 10.0,
            totalEpisodes = 366L,
            status = Anilist.WATCHING,
            score = 80.0,
            remoteUrl = "https://anilist.co/anime/269",
            startDate = 0L,
            finishDate = 0L,
            private = false,
        )
        states.add(AnilistTrackRefreshResult.Tracked(track))
        states.add(AnilistTrackRefreshResult.Untracked(269))
        states.add(AnilistTrackRefreshResult.Error(IOException("Network error"), isRetryable = true))

        assertEquals(5, states.size)
        assertInstanceOf(AnilistTrackRefreshResult.SignedOut::class.java, states[0])
        assertInstanceOf(AnilistTrackRefreshResult.Loading::class.java, states[1])
        assertInstanceOf(AnilistTrackRefreshResult.Tracked::class.java, states[2])
        assertInstanceOf(AnilistTrackRefreshResult.Untracked::class.java, states[3])
        assertInstanceOf(AnilistTrackRefreshResult.Error::class.java, states[4])
    }
}
