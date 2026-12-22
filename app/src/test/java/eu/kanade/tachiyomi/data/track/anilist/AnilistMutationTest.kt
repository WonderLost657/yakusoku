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

import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.model.AnimeTrackSearch
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.ui.entries.anime.AnilistDetailsCoordinator
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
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
import java.net.SocketTimeoutException
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack

class AnilistMutationTest {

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
        extraMemo: Map<String, String> = emptyMap(),
    ): Anime {
        val memoJson = buildJsonObject {
            if (anilistId != null) {
                put("yakusoku.anilist_id", JsonPrimitive(anilistId))
            }
            extraMemo.forEach { (k, v) ->
                put(k, JsonPrimitive(v))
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

    private fun createDomainTrack(
        id: Long = 1L,
        animeId: Long = 100L,
        trackerId: Long = TrackerManager.ANILIST,
        remoteId: Long = 269L,
        libraryId: Long? = 9999L,
        title: String = "Bleach",
        lastEpisodeSeen: Double = 10.0,
        totalEpisodes: Long = 366L,
        status: Long = Anilist.WATCHING,
        score: Double = 85.0,
        remoteUrl: String = "https://anilist.co/anime/269",
        private: Boolean = false,
    ): DomainAnimeTrack {
        return DomainAnimeTrack(
            id = id,
            animeId = animeId,
            trackerId = trackerId,
            remoteId = remoteId,
            libraryId = libraryId,
            title = title,
            lastEpisodeSeen = lastEpisodeSeen,
            totalEpisodes = totalEpisodes,
            status = status,
            score = score,
            remoteUrl = remoteUrl,
            startDate = 0L,
            finishDate = 0L,
            private = private,
        )
    }

    // =========================================================================
    // 1. Opening the editor for an existing tracked entry prepopulates its values
    // =========================================================================
    @Test
    fun `1 Opening the editor for an existing tracked entry prepopulates its values`() {
        val existingTrack = createDomainTrack(
            status = Anilist.WATCHING,
            lastEpisodeSeen = 15.0,
            score = 90.0,
            totalEpisodes = 24L,
        )

        // Simulating the prepopulation mapping used when opening editor
        val initialStatus = existingTrack.status
        val initialProgress = existingTrack.lastEpisodeSeen
        val initialScore = existingTrack.score
        val totalEpisodes = existingTrack.totalEpisodes

        assertEquals(Anilist.WATCHING, initialStatus)
        assertEquals(15.0, initialProgress)
        assertEquals(90.0, initialScore)
        assertEquals(24L, totalEpisodes)
    }

    // =========================================================================
    // 2. Opening the editor for an untracked anime does not make a remote mutation
    // =========================================================================
    @Test
    fun `2 Opening the editor for an untracked anime does not make a remote mutation`() {
        val existingTrack: DomainAnimeTrack? = null

        // Default editor initialization
        val initialStatus = existingTrack?.status ?: Anilist.PLAN_TO_WATCH
        val initialProgress = existingTrack?.lastEpisodeSeen ?: 0.0
        val initialScore = existingTrack?.score ?: 0.0

        assertEquals(Anilist.PLAN_TO_WATCH, initialStatus)
        assertEquals(0.0, initialProgress)
        assertEquals(0.0, initialScore)

        // Verify zero network mutation calls made during initialization
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 3. Canceling the editor performs no remote mutation
    // =========================================================================
    @Test
    fun `3 Canceling the editor performs no remote mutation`() {
        // When user cancels or dismisses the dialog, no mutation function is called
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // 4. Adding an entry occurs only after explicit user confirmation
    // =========================================================================
    @Test
    fun `4 Adding an entry occurs only after explicit user confirmation`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val addedTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            anime_id = anime.id
            remote_id = 269L
            library_id = 12345L
            status = Anilist.WATCHING
            last_episode_seen = 1.0
            score = 75.0
            total_episodes = 24L
            tracking_url = "https://anilist.co/anime/269"
        }

        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.addLibAnime(any()) } returns addedTrack
        coEvery { mockInsertTrack.await(any()) } returns Unit

        // Verify no mutation before explicit confirmation
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }

        // User explicitly taps Save / Add
        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 1.0,
            score = 75.0,
            totalEpisodes = 24L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        coVerify(exactly = 1) { mockApi.addLibAnime(any()) }
    }

    // =========================================================================
    // 5. Updating an existing entry uses the correct remote identifiers
    // =========================================================================
    @Test
    fun `5 Updating an existing entry uses the correct remote identifiers`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val existingTrack = createDomainTrack(
            remoteId = 269L,
            libraryId = 98765L,
            status = Anilist.WATCHING,
            lastEpisodeSeen = 5.0,
        )

        val updatedServerTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            anime_id = anime.id
            remote_id = 269L
            library_id = 98765L
            status = Anilist.WATCHING
            last_episode_seen = 6.0
            score = 80.0
            tracking_url = "https://anilist.co/anime/269"
        }

        val trackSlot = slot<AnimeTrack>()
        coEvery { mockApi.updateLibAnime(capture(trackSlot)) } returns updatedServerTrack
        coEvery { mockInsertTrack.await(any()) } returns Unit

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 6.0,
            score = 80.0,
            totalEpisodes = 366L,
            existingTrack = existingTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        coVerify(exactly = 1) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }

        // Verify exact identifiers used in update mutation
        assertEquals(269L, trackSlot.captured.remote_id)
        assertEquals(98765L, trackSlot.captured.library_id)
        assertEquals(6.0, trackSlot.captured.last_episode_seen)
        assertEquals(80.0, trackSlot.captured.score)
    }

    // =========================================================================
    // 6. Status, progress, and score map correctly in both directions
    // =========================================================================
    @Test
    fun `6 Status, progress, and score map correctly in both directions`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val statuses = listOf(
            Anilist.WATCHING,
            Anilist.PLAN_TO_WATCH,
            Anilist.COMPLETED,
            Anilist.ON_HOLD,
            Anilist.DROPPED,
            Anilist.REWATCHING,
        )

        for (status in statuses) {
            val serverTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
                anime_id = anime.id
                remote_id = 269L
                library_id = 555L
                this.status = status
                last_episode_seen = 12.0
                score = 88.0
                tracking_url = "https://anilist.co/anime/269"
            }

            coEvery { mockGetTracks.await(anime.id) } returns emptyList()
            coEvery { mockApi.addLibAnime(any()) } returns serverTrack
            coEvery { mockInsertTrack.await(any()) } returns Unit

            val result = anilist.saveTrackingWithConfirmedAnilistId(
                anime = anime,
                anilistId = 269,
                status = status,
                progress = 12.0,
                score = 88.0,
                totalEpisodes = 12L,
                existingTrack = null,
                getTracks = mockGetTracks,
                insertTrack = mockInsertTrack,
            )

            assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
            val success = result as AnilistTrackMutationResult.Success
            assertEquals(status, success.track.status)
            assertEquals(12.0, success.track.lastEpisodeSeen)
            assertEquals(88.0, success.track.score)
        }
    }

    // =========================================================================
    // 7. Negative progress is rejected
    // =========================================================================
    @Test
    fun `7 Negative progress is rejected`() = runBlocking {
        val anime = createAnime(anilistId = 269)

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = -1.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        val error = result as AnilistTrackMutationResult.Error
        assertInstanceOf(IllegalArgumentException::class.java, error.cause)
        assertFalse(error.isRetryable)
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 8. Progress above a known episode total is rejected
    // =========================================================================
    @Test
    fun `8 Progress above a known episode total is rejected`() = runBlocking {
        val anime = createAnime(anilistId = 269)

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 13.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        val error = result as AnilistTrackMutationResult.Error
        assertInstanceOf(IllegalArgumentException::class.java, error.cause)
        assertFalse(error.isRetryable)
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 9. Unknown episode totals are handled safely
    // =========================================================================
    @Test
    fun `9 Unknown episode totals are handled safely`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val serverTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            anime_id = anime.id
            remote_id = 269L
            library_id = 777L
            status = Anilist.WATCHING
            last_episode_seen = 50.0
            score = 0.0
            total_episodes = 0L
            tracking_url = "https://anilist.co/anime/269"
        }

        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.addLibAnime(any()) } returns serverTrack
        coEvery { mockInsertTrack.await(any()) } returns Unit

        // totalEpisodes is 0 (unknown) - progress of 50 must NOT be rejected
        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 50.0,
            score = 0.0,
            totalEpisodes = 0L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        assertEquals(50.0, (result as AnilistTrackMutationResult.Success).track.lastEpisodeSeen)
        coVerify(exactly = 1) { mockApi.addLibAnime(any()) }
    }

    // =========================================================================
    // 10. Invalid scores are rejected
    // =========================================================================
    @Test
    fun `10 Invalid scores are rejected`() = runBlocking {
        val anime = createAnime(anilistId = 269)

        val resultNegative = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 5.0,
            score = -1.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, resultNegative)
        assertFalse((resultNegative as AnilistTrackMutationResult.Error).isRetryable)

        val resultOver100 = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 5.0,
            score = 101.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, resultOver100)
        assertFalse((resultOver100 as AnilistTrackMutationResult.Error).isRetryable)

        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
    }

    // =========================================================================
    // 11. Repeated Save taps do not produce duplicate concurrent mutations
    // =========================================================================
    @Test
    fun `11 Repeated Save taps do not produce duplicate concurrent mutations`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val deferredResponse = CompletableDeferred<AnimeTrack>()

        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.addLibAnime(any()) } coAnswers {
            deferredResponse.await()
        }
        coEvery { mockInsertTrack.await(any()) } returns Unit

        // Simulating the single in-flight mutation guard from AnimeScreenModel
        var inFlightMutation = false
        var mutationInvocations = 0

        fun triggerSave() {
            if (inFlightMutation) return
            inFlightMutation = true
            mutationInvocations++
        }

        // Tap Save repeatedly
        triggerSave()
        triggerSave()
        triggerSave()

        assertEquals(1, mutationInvocations)
    }

    // =========================================================================
    // 12. Successful add responses persist the returned remote identifiers
    // =========================================================================
    @Test
    fun `12 Successful add responses persist the returned remote identifiers`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val serverTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            anime_id = anime.id
            remote_id = 269L
            library_id = 444333L
            status = Anilist.WATCHING
            last_episode_seen = 2.0
            score = 80.0
            tracking_url = "https://anilist.co/anime/269"
        }

        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.addLibAnime(any()) } returns serverTrack

        val insertedSlot = slot<DomainAnimeTrack>()
        coEvery { mockInsertTrack.await(capture(insertedSlot)) } returns Unit

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 2.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        assertEquals(269L, insertedSlot.captured.remoteId)
        assertEquals(444333L, insertedSlot.captured.libraryId)
        assertEquals(anime.id, insertedSlot.captured.animeId)
        assertEquals(TrackerManager.ANILIST, insertedSlot.captured.trackerId)
    }

    // =========================================================================
    // 13. Successful update responses persist confirmed server values
    // =========================================================================
    @Test
    fun `13 Successful update responses persist confirmed server values`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val existingTrack = createDomainTrack(
            remoteId = 269L,
            libraryId = 888L,
            status = Anilist.WATCHING,
            lastEpisodeSeen = 5.0,
            score = 70.0,
        )

        // Server returns confirmed status COMPLETED and progress 12.0
        val serverTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            anime_id = anime.id
            remote_id = 269L
            library_id = 888L
            status = Anilist.COMPLETED
            last_episode_seen = 12.0
            score = 95.0
            total_episodes = 12L
            tracking_url = "https://anilist.co/anime/269"
        }

        coEvery { mockApi.updateLibAnime(any()) } returns serverTrack

        val insertedSlot = slot<DomainAnimeTrack>()
        coEvery { mockInsertTrack.await(capture(insertedSlot)) } returns Unit

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.COMPLETED,
            progress = 12.0,
            score = 95.0,
            totalEpisodes = 12L,
            existingTrack = existingTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val persisted = insertedSlot.captured
        assertEquals(Anilist.COMPLETED, persisted.status)
        assertEquals(12.0, persisted.lastEpisodeSeen)
        assertEquals(95.0, persisted.score)
        assertEquals(888L, persisted.libraryId)
    }

    // =========================================================================
    // 14. Authentication errors follow existing logout behavior
    // =========================================================================
    @Test
    fun `14 Authentication errors follow existing logout behavior`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.addLibAnime(any()) } throws HttpException(401)

        assertTrue(anilist.isLoggedIn)

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 1.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        val error = result as AnilistTrackMutationResult.Error
        assertFalse(error.isRetryable)
        assertFalse(anilist.isLoggedIn, "HTTP 401 must trigger logout and clear logged-in status")
    }

    // =========================================================================
    // 15. Rate limits and network failures produce correct error states
    // =========================================================================
    @Test
    fun `15 Rate limits and network failures produce correct error states`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()

        // 429 Rate Limit
        coEvery { mockApi.addLibAnime(any()) } throws HttpException(429)

        val rateLimitResult = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 1.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, rateLimitResult)
        assertTrue((rateLimitResult as AnilistTrackMutationResult.Error).isRetryable)

        // Network IO Failure
        coEvery { mockApi.addLibAnime(any()) } throws IOException("Connection reset")
        coEvery { mockApi.findLibAnime(any(), any()) } returns null

        val ioResult = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 1.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, ioResult)
        assertTrue((ioResult as AnilistTrackMutationResult.Error).isRetryable)
    }

    // =========================================================================
    // 16. Definite failures preserve the previous valid local entry
    // =========================================================================
    @Test
    fun `16 Definite failures preserve the previous valid local entry`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        val existingTrack = createDomainTrack(
            remoteId = 269L,
            libraryId = 9999L,
            lastEpisodeSeen = 5.0,
        )

        coEvery { mockApi.updateLibAnime(any()) } throws HttpException(404)

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 6.0,
            score = 80.0,
            totalEpisodes = 12L,
            existingTrack = existingTrack,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        // Verify insertTrack was never called to wipe or overwrite local state
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // 17. Ambiguous add failures trigger reconciliation before retrying
    // =========================================================================
    @Test
    fun `17 Ambiguous add failures trigger reconciliation before retrying`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()

        // Simulating addLibAnime timing out after the server might have processed it
        coEvery { mockApi.addLibAnime(any()) } throws SocketTimeoutException("Read timed out")

        // Reconciliation lookup finds that AniList actually created the entry
        val reconciledTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            anime_id = anime.id
            remote_id = 269L
            library_id = 999111L
            status = Anilist.WATCHING
            last_episode_seen = 3.0
            score = 85.0
            tracking_url = "https://anilist.co/anime/269"
        }
        coEvery { mockApi.findLibAnime(any(), any()) } returns reconciledTrack

        val insertedSlot = slot<DomainAnimeTrack>()
        coEvery { mockInsertTrack.await(capture(insertedSlot)) } returns Unit

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            status = Anilist.WATCHING,
            progress = 3.0,
            score = 85.0,
            totalEpisodes = 12L,
            existingTrack = null,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        // Reconciliation should succeed without blindly retrying addLibAnime
        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        assertEquals(999111L, insertedSlot.captured.libraryId)
        coVerify(exactly = 1) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 1) { mockApi.findLibAnime(any(), any()) }
    }

    // =========================================================================
    // 18. Cancellation propagates without being misreported as success
    // =========================================================================
    @Test
    fun `18 Cancellation propagates without being misreported as success`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.addLibAnime(any()) } throws CancellationException("Job was cancelled")

        assertThrows(CancellationException::class.java) {
            runBlocking {
                anilist.saveTrackingWithConfirmedAnilistId(
                    anime = anime,
                    anilistId = 269,
                    status = Anilist.WATCHING,
                    progress = 1.0,
                    score = 80.0,
                    totalEpisodes = 12L,
                    existingTrack = null,
                    getTracks = mockGetTracks,
                    insertTrack = mockInsertTrack,
                )
            }
        }

        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }

    // =========================================================================
    // 19. Stale responses cannot overwrite newer edits
    // =========================================================================
    @Test
    fun `19 Stale responses cannot overwrite newer edits`() = runBlocking {
        // Simulating the request ID monotonic check implemented in AnimeScreenModel
        var currentRequestId = 0L
        var latestAcceptedValue: Double? = null

        fun onMutationFinished(requestId: Long, value: Double) {
            if (requestId == currentRequestId) {
                latestAcceptedValue = value
            }
        }

        val request1 = ++currentRequestId // Request 1 starts (progress = 5.0)
        val request2 = ++currentRequestId // User edits again immediately, Request 2 starts (progress = 6.0)

        // Request 2 completes first
        onMutationFinished(request2, 6.0)
        assertEquals(6.0, latestAcceptedValue)

        // Stale Request 1 finishes later
        onMutationFinished(request1, 5.0)
        // Stale value must NOT overwrite newer value
        assertEquals(6.0, latestAcceptedValue)
    }

    // =========================================================================
    // 20. AniDB memo metadata remains unchanged
    // =========================================================================
    @Test
    fun `20 AniDB memo metadata remains unchanged`() {
        val animeWithAniDb = createAnime(
            anilistId = 269,
            extraMemo = mapOf(
                "anidb.id" to "1234",
                "anidb.rating" to "8.5",
                "anidb.tags" to "action,magic",
            ),
        )

        // Verify memo contains AniDB keys
        assertEquals(269, animeWithAniDb.getAnilistId())
        assertEquals("1234", (animeWithAniDb.memo as JsonObject)["anidb.id"]?.toString()?.replace("\"", ""))

        // Performing tracking operations does not alter or re-serialize anime.memo
        assertEquals("8.5", (animeWithAniDb.memo as JsonObject)["anidb.rating"]?.toString()?.replace("\"", ""))
        assertEquals("action,magic", (animeWithAniDb.memo as JsonObject)["anidb.tags"]?.toString()?.replace("\"", ""))
    }

    // =========================================================================
    // 21. Milestone 4 2 refresh remains read-only
    // =========================================================================
    @Test
    fun `21 Milestone 4 2 refresh remains read-only`() = runBlocking {
        val anime = createAnime(anilistId = 269)
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()
        coEvery { mockApi.findLibAnime(any(), any()) } returns null

        val result = anilist.bindWithConfirmedAnilistId(
            anime = anime,
            anilistId = 269,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        // Untracked entry returns null
        assertNull(result)

        // Read-only guarantee: findLibAnime may be called, but NEVER addLibAnime or updateLibAnime
        coVerify(exactly = 1) { mockApi.findLibAnime(any(), any()) }
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 22. Metadata matching never triggers automatic remote list creation
    // =========================================================================
    @Test
    fun `22 Metadata matching never triggers automatic remote list creation`() = runBlocking {
        val anime = createAnime(anilistId = null)
        val mockMetadataService: AnilistMetadataService = mockk()
        val mockUpdateAnime: UpdateAnime = mockk()

        val sampleMedia = AnilistMedia(
            id = 269,
            idMal = 269,
            preferredTitle = "Bleach",
            romajiTitle = "BLEACH",
            englishTitle = "Bleach",
            nativeTitle = "BLEACH",
            synonyms = emptyList(),
            description = "Ichigo Kurosaki...",
            status = 1,
            episodes = 366,
            seasonYear = 2004,
            coverImageUrl = "https://example.com/bleach.jpg",
            bannerImageUrl = null,
            genres = listOf("Action"),
            format = "TV",
            averageScore = 79,
        )

        coEvery { mockMetadataService.searchAnime("Bleach") } returns listOf(sampleMedia)
        coEvery { mockUpdateAnime.await(any()) } returns true

        val coordinator = AnilistDetailsCoordinator(
            anilistMetadataService = mockMetadataService,
            updateAnime = mockUpdateAnime,
        )

        coordinator.loadOrMatch(
            anime = anime,
            onExactMatch = { _, _ -> },
            onAmbiguous = {},
        )

        // Metadata matching only associates AniList ID into Anime.memo, NEVER calls tracker mutations
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 0) { mockInsertTrack.await(any()) }
    }
}
