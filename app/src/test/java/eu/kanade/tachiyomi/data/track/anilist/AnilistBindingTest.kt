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
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack
import java.io.IOException

class AnilistBindingTest {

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
        memo: JsonObject = buildJsonObject {
            put("yakusoku.anilist_id", JsonPrimitive(269))
        },
    ): Anime {
        return Anime.create().copy(
            id = id,
            source = 3556703948634317295L,
            url = "/anime/$id",
            title = title,
            memo = memo,
        )
    }

    // =========================================================================
    // Requirement 1: A confirmed AniList ID triggers direct media-ID lookup
    // =========================================================================

    @Test
    fun `1 A confirmed AniList ID triggers direct media-ID lookup`() = runBlocking {
        val anime = createAnime(id = 100L, title = "Bleach")
        coEvery { mockGetTracks.await(100L) } returns emptyList()

        val querySlot = slot<AnimeTrack>()
        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 555L
            title = "Bleach"
            last_episode_seen = 10.0
            score = 80.0
            status = Anilist.WATCHING
        }
        coEvery { mockApi.findLibAnime(capture(querySlot), 12345) } returns remoteTrack
        coEvery { mockInsertTrack.await(any()) } returns Unit

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNotNull(result)
        assertEquals(269L, querySlot.captured.remote_id)
        assertEquals(269L, result?.remote_id)
        assertEquals(100L, result?.anime_id)
        coVerify(exactly = 1) { mockApi.findLibAnime(any(), 12345) }
    }

    // =========================================================================
    // Requirement 2: No fuzzy title search is performed when confirmed ID is available
    // =========================================================================

    @Test
    fun `2 No fuzzy title search is performed when the confirmed ID is available`() = runBlocking {
        val anime = createAnime(id = 100L, title = "Bleach (2004) TV Series")
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), any()) } returns null

        anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        // Verify direct media-ID lookup happened, but NO fuzzy search
        coVerify(exactly = 1) { mockApi.findLibAnime(match { it.remote_id == 269L }, 12345) }
        coVerify(exactly = 0) { mockApi.searchAnime(any()) }
    }

    // =========================================================================
    // Requirement 3: An existing tracking entry is preserved
    // =========================================================================

    @Test
    fun `3 An existing tracking entry is preserved`() = runBlocking {
        val anime = createAnime(id = 100L)
        val existingDomainTrack = DomainAnimeTrack(
            id = 10L,
            animeId = 100L,
            trackerId = TrackerManager.ANILIST,
            remoteId = 269L,
            libraryId = 999L,
            title = "Bleach",
            lastEpisodeSeen = 15.0,
            totalEpisodes = 366L,
            status = Anilist.WATCHING,
            score = 85.0,
            remoteUrl = "https://anilist.co/anime/269",
            startDate = 1000L,
            finishDate = 0L,
            private = false,
        )
        coEvery { mockGetTracks.await(100L) } returns listOf(existingDomainTrack)

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNotNull(result)
        assertEquals(269L, result?.remote_id)
        assertEquals(15.0, result?.last_episode_seen)
        assertEquals(85.0, result?.score)
        assertEquals(999L, result?.library_id)

        // Neither remote lookup nor overwrite insert occurs
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Requirement 4: Existing progress, status, and score are not reset
    // =========================================================================

    @Test
    fun `4 Existing progress, status, and score are not reset`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()

        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 888L
            title = "Bleach"
            last_episode_seen = 45.0
            score = 92.0
            status = Anilist.COMPLETED
            total_episodes = 366L
        }
        coEvery { mockApi.findLibAnime(any(), 12345) } returns remoteTrack

        val insertSlot = slot<DomainAnimeTrack>()
        coEvery { mockInsertTrack.await(capture(insertSlot)) } returns Unit

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNotNull(result)
        assertEquals(45.0, result?.last_episode_seen)
        assertEquals(92.0, result?.score)
        assertEquals(Anilist.COMPLETED, result?.status)

        // Verify inserted domain track preserved remote progress, score, and status without resetting
        assertEquals(45.0, insertSlot.captured.lastEpisodeSeen)
        assertEquals(92.0, insertSlot.captured.score)
        assertEquals(Anilist.COMPLETED, insertSlot.captured.status)
        assertEquals(888L, insertSlot.captured.libraryId)
    }

    // =========================================================================
    // Requirement 5: Missing tracking entry produces untracked result without remote creation
    // =========================================================================

    @Test
    fun `5 A missing tracking entry produces an untracked result without creating a remote entry`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), 12345) } returns null

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNull(result)
        // Must NOT create a remote AniList entry automatically
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Requirement 6: Signed-out users trigger no authenticated lookup
    // =========================================================================

    @Test
    fun `6 Signed-out users trigger no authenticated lookup`() = runBlocking {
        anilist.isLoggedInOverride = false
        val anime = createAnime(id = 100L)

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNull(result)
        coVerify(exactly = 0) { mockGetTracks.await(any()) }
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Requirement 7: Network errors preserve existing metadata and tracking state
    // =========================================================================

    @Test
    fun `7 Network errors preserve existing metadata and tracking state`() = runBlocking {
        val anime = createAnime(
            id = 100L,
            memo = buildJsonObject {
                put("anidb.id", JsonPrimitive("500"))
                put("yakusoku.anilist_id", JsonPrimitive(269))
            },
        )
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), any()) } throws IOException("Connection timeout")

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNull(result)
        assertEquals("500", anime.memo["anidb.id"]?.jsonPrimitive?.content)
        assertEquals(269, anime.memo["yakusoku.anilist_id"]?.jsonPrimitive?.int)
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Requirement 8: HTTP 401 follows existing authentication handling
    // =========================================================================

    @Test
    fun `8 HTTP 401 follows existing authentication handling`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), any()) } throws HttpException(401)

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNull(result)
        // Credentials cleared / logged out
        assertEquals("", anilist.getUsername())
        assertEquals("", anilist.getPassword())
    }

    // =========================================================================
    // Requirement 9: Repeated calls do not create duplicate tracking associations
    // =========================================================================

    @Test
    fun `9 Repeated calls do not create duplicate tracking associations`() = runBlocking {
        val anime = createAnime(id = 100L)
        val remoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            library_id = 777L
            title = "Bleach"
            last_episode_seen = 1.0
            score = 0.0
            status = Anilist.WATCHING
        }

        var persistedTrack: DomainAnimeTrack? = null
        coEvery { mockGetTracks.await(100L) } answers {
            persistedTrack?.let { listOf(it) } ?: emptyList()
        }
        coEvery { mockApi.findLibAnime(any(), any()) } returns remoteTrack
        coEvery { mockInsertTrack.await(any()) } answers {
            persistedTrack = firstArg()
        }

        val result1 = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)
        val result2 = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNotNull(result1)
        assertNotNull(result2)
        assertEquals(result1?.remote_id, result2?.remote_id)
        assertEquals(result1?.library_id, result2?.library_id)

        // insertTrack is called exactly once, second call reuses existing local track
        coVerify(exactly = 1) { mockInsertTrack.await(any()) }
        coVerify(exactly = 1) { mockApi.findLibAnime(any(), any()) }
    }

    // =========================================================================
    // Requirement 10: Invalid or missing media IDs are handled safely
    // =========================================================================

    @Test
    fun `10 Invalid or missing media IDs are handled safely`() = runBlocking {
        val anime = createAnime(id = 100L)

        val resultNegative = anilist.bindWithConfirmedAnilistId(anime, -1, mockGetTracks, mockInsertTrack)
        val resultZero = anilist.bindWithConfirmedAnilistId(anime, 0, mockGetTracks, mockInsertTrack)

        assertNull(resultNegative)
        assertNull(resultZero)
        coVerify(exactly = 0) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Requirement 11: Cancellation propagates without corrupting state
    // =========================================================================

    @Test
    fun `11 Cancellation propagates without corrupting state`() = runBlocking {
        val anime = createAnime(id = 100L)
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), any()) } throws CancellationException("Coroutine cancelled")

        try {
            anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)
            fail("Expected CancellationException to be thrown")
        } catch (e: CancellationException) {
            assertEquals("Coroutine cancelled", e.message)
        }

        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // Requirement 12: Existing AniDB memo keys remain unchanged
    // =========================================================================

    @Test
    fun `12 Existing AniDB memo keys remain unchanged`() = runBlocking {
        val memo = buildJsonObject {
            put("anidb.id", JsonPrimitive("9876"))
            put("yakusoku.anilist_id", JsonPrimitive(269))
        }
        val anime = createAnime(id = 100L, memo = memo)
        coEvery { mockGetTracks.await(100L) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), any()) } returns null

        val result = anilist.bindWithConfirmedAnilistId(anime, 269, mockGetTracks, mockInsertTrack)

        assertNull(result)
        // Confirm memo content is unaltered
        assertEquals("9876", anime.memo["anidb.id"]?.jsonPrimitive?.content)
        assertEquals(269, anime.memo["yakusoku.anilist_id"]?.jsonPrimitive?.int)
    }

    // =========================================================================
    // Requirement 13: Search anime routes to direct media ID query for numeric queries
    // =========================================================================

    @Test
    fun `13 searchAnime routes to direct media ID query when search string is numeric`() = runBlocking {
        val sampleSearch = eu.kanade.tachiyomi.data.track.model.AnimeTrackSearch.create(TrackerManager.ANILIST).apply {
            remote_id = 269L
            title = "Bleach"
        }
        coEvery { mockApi.searchAnime("269") } returns listOf(sampleSearch)

        val results = anilist.searchAnime("269")

        assertEquals(1, results.size)
        assertEquals(269L, results.first().remote_id)
        coVerify(exactly = 1) { mockApi.searchAnime("269") }
    }
}
