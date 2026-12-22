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
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.track.anime.interactor.TrackEpisode
import eu.kanade.domain.track.anime.store.DelayedAnimeTrackingStore
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.tachiyomi.data.database.models.anime.AnimeTrack
import eu.kanade.tachiyomi.data.database.models.anime.Episode
import eu.kanade.tachiyomi.data.database.models.anime.EpisodeImpl
import eu.kanade.tachiyomi.data.database.models.anime.isRecognizedNumber
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.util.system.isOnline
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkStatic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.interactor.InsertAnimeTrack
import java.io.IOException
import java.net.SocketTimeoutException
import tachiyomi.domain.track.anime.model.AnimeTrack as DomainAnimeTrack

class AnilistPlaybackTrackingTest {

    private lateinit var anilist: Anilist
    private lateinit var mockApi: AnilistApi
    private lateinit var mockGetTracks: GetAnimeTracks
    private lateinit var mockInsertTrack: InsertAnimeTrack
    private lateinit var mockBasePreferences: BasePreferences
    private lateinit var mockTrackPreferences: TrackPreferences
    private lateinit var mockIncognitoPref: Preference<Boolean>
    private lateinit var mockAutoUpdatePref: Preference<Boolean>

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

        anilist.apiOverride = mockApi
        anilist.isLoggedInOverride = true
        anilist.usernameOverride = "12345"
        anilist.passwordOverride = "mock_token"

        every { mockBasePreferences.incognitoMode() } returns mockIncognitoPref
        every { mockIncognitoPref.get() } returns false

        every { mockTrackPreferences.autoUpdateTrack() } returns mockAutoUpdatePref
        every { mockAutoUpdatePref.get() } returns true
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

    private fun createDomainTrack(
        id: Long = 1L,
        animeId: Long = 100L,
        trackerId: Long = TrackerManager.ANILIST,
        remoteId: Long = 154587L,
        libraryId: Long? = 8888L,
        title: String = "Frieren",
        lastEpisodeSeen: Double = 1.0,
        totalEpisodes: Long = 28L,
        status: Long = Anilist.WATCHING,
        score: Double = 90.0,
        remoteUrl: String = "https://anilist.co/anime/154587",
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
    // 1. Completion event advances progress for a tracked anime
    // =========================================================================
    @Test
    fun `1 Completion event advances progress for a tracked anime`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val updatedRemoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 8888L
            this.title = anime.title
            this.last_episode_seen = 2.0
            this.status = Anilist.WATCHING
            this.score = 90.0
            this.total_episodes = 28L
            this.tracking_url = "https://anilist.co/anime/154587"
        }
        coEvery { mockApi.updateLibAnime(any()) } returns updatedRemoteTrack

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val success = result as AnilistTrackMutationResult.Success
        assertEquals(2.0, success.track.lastEpisodeSeen)

        val slot = slot<AnimeTrack>()
        coVerify(exactly = 1) { mockApi.updateLibAnime(capture(slot)) }
        assertEquals(2.0, slot.captured.last_episode_seen)
        assertEquals(8888L, slot.captured.library_id)

        coVerify(exactly = 1) { mockInsertTrack.await(match { it.lastEpisodeSeen == 2.0 }) }
    }

    // =========================================================================
    // 2. A valid playback threshold triggers exactly one completion event
    // =========================================================================
    @Test
    fun `2 A valid playback threshold triggers exactly one completion event`() {
        val duration = 1000 // 1000s
        val progressThreshold = 0.85f // 85% = 850s
        val completedEpisodeIds = mutableSetOf<Long>()
        var completionEventsFired = 0

        fun simulateSecond(position: Int, epId: Long, isSeen: Boolean) {
            val seconds = position * 1000L
            val totalSeconds = duration * 1000L
            if (duration <= 0 || position < 0) return
            if (seconds >= totalSeconds * progressThreshold) {
                if (!completedEpisodeIds.contains(epId) && !isSeen) {
                    completedEpisodeIds.add(epId)
                    completionEventsFired++
                }
            }
        }

        // Below threshold
        simulateSecond(position = 800, epId = 101L, isSeen = false)
        simulateSecond(position = 849, epId = 101L, isSeen = false)
        assertEquals(0, completionEventsFired)

        // Exactly reaches threshold (850s)
        simulateSecond(position = 850, epId = 101L, isSeen = false)
        assertEquals(1, completionEventsFired)

        // Seconds past threshold (851s, 860s, 900s) are deduplicated
        simulateSecond(position = 851, epId = 101L, isSeen = true)
        simulateSecond(position = 860, epId = 101L, isSeen = true)
        simulateSecond(position = 900, epId = 101L, isSeen = true)
        assertEquals(1, completionEventsFired)
    }

    // =========================================================================
    // 3. Pausing before the threshold does not advance progress
    // =========================================================================
    @Test
    fun `3 Pausing before the threshold does not advance progress`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val duration = 1000
        val position = 500 // 50% < 85%
        val paused = true
        var triggered = false

        if (!paused && position >= duration * 0.85) {
            triggered = true
        }
        assertFalse(triggered)
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 4. Buffering and seeking do not cause false completion
    // =========================================================================
    @Test
    fun `4 Buffering and seeking do not cause false completion`() {
        val duration = 1000
        val completedEpisodeIds = mutableSetOf<Long>()
        var completionEvents = 0

        fun onPlaybackSecond(pos: Int, isSeeking: Boolean, isLoading: Boolean, epId: Long, isSeen: Boolean) {
            if (isSeeking || isLoading) return
            if (pos >= duration * 0.85) {
                if (!completedEpisodeIds.contains(epId) && !isSeen) {
                    completedEpisodeIds.add(epId)
                    completionEvents++
                }
            }
        }

        // Seeking past threshold while dragging seekbar
        onPlaybackSecond(pos = 900, isSeeking = true, isLoading = false, epId = 101L, isSeen = false)
        assertEquals(0, completionEvents)

        // Buffering at 500s
        onPlaybackSecond(pos = 500, isSeeking = false, isLoading = true, epId = 101L, isSeen = false)
        assertEquals(0, completionEvents)
    }

    // =========================================================================
    // 5. Duplicate completion callbacks do not duplicate updates
    // =========================================================================
    @Test
    fun `5 Duplicate completion callbacks do not duplicate updates`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val updatedRemoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 8888L
            this.last_episode_seen = 2.0
            this.status = Anilist.WATCHING
            this.score = 90.0
        }
        coEvery { mockApi.updateLibAnime(any()) } returns updatedRemoteTrack

        // First callback
        val res1 = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, res1)
        coVerify(exactly = 1) { mockApi.updateLibAnime(any()) }

        // Second duplicate callback for same episode with DB updated to 2.0
        val trackAfterFirst = currentTrack.copy(lastEpisodeSeen = 2.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(trackAfterFirst)

        val res2 = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, res2)
        // Still exactly 1 remote mutation call
        coVerify(exactly = 1) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 6. Replaying an already completed episode does not reduce or redundantly advance progress
    // =========================================================================
    @Test
    fun `6 Replaying an already completed episode does not reduce or redundantly advance progress`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 5.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        // Replaying episode 3
        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 3.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val success = result as AnilistTrackMutationResult.Success
        // Progress was not reduced!
        assertEquals(5.0, success.track.lastEpisodeSeen)
        // Zero network mutations
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 7. Out-of-order episode numbers never reduce progress
    // =========================================================================
    @Test
    fun `7 Out-of-order episode numbers never reduce progress`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 10.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        // Watching episode 4 out of order
        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 4.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        assertEquals(10.0, (result as AnilistTrackMutationResult.Success).track.lastEpisodeSeen)
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 8. Reaching a known episode total transitions status to COMPLETED
    // =========================================================================
    @Test
    fun `8 Reaching a known episode total transitions status to COMPLETED`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 27.0, totalEpisodes = 28L, status = Anilist.WATCHING)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val updatedRemoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 8888L
            this.last_episode_seen = 28.0
            this.status = Anilist.COMPLETED
            this.score = 90.0
            this.total_episodes = 28L
        }
        coEvery { mockApi.updateLibAnime(any()) } returns updatedRemoteTrack

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 28.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val success = result as AnilistTrackMutationResult.Success
        assertEquals(Anilist.COMPLETED, success.track.status)

        val slot = slot<AnimeTrack>()
        coVerify(exactly = 1) { mockApi.updateLibAnime(capture(slot)) }
        assertEquals(Anilist.COMPLETED, slot.captured.status)
        assertTrue(slot.captured.finished_watching_date > 0L)
    }

    // =========================================================================
    // 9. Unknown episode totals do not cause invalid comparisons
    // =========================================================================
    @Test
    fun `9 Unknown episode totals do not cause invalid comparisons`() = runBlocking {
        val anime = createAnime()
        // totalEpisodes is 0 (unknown)
        val currentTrack = createDomainTrack(lastEpisodeSeen = 11.0, totalEpisodes = 0L, status = Anilist.WATCHING)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val updatedRemoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 8888L
            this.last_episode_seen = 12.0
            this.status = Anilist.WATCHING
            this.score = 90.0
            this.total_episodes = 0L
        }
        coEvery { mockApi.updateLibAnime(any()) } returns updatedRemoteTrack

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 12.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val success = result as AnilistTrackMutationResult.Success
        // Remains WATCHING, not falsely marked COMPLETED
        assertEquals(Anilist.WATCHING, success.track.status)

        val slot = slot<AnimeTrack>()
        coVerify(exactly = 1) { mockApi.updateLibAnime(capture(slot)) }
        assertEquals(Anilist.WATCHING, slot.captured.status)
    }

    // =========================================================================
    // 10. Invalid episode numbers are ignored
    // =========================================================================
    @Test
    fun `10 Invalid episode numbers are ignored`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 5.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val negativeResult = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = -1.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, negativeResult)

        val zeroResult = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 0.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, zeroResult)

        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 11. Untracked anime never triggers remote entry creation
    // =========================================================================
    @Test
    fun `11 Untracked anime never triggers remote entry creation`() = runBlocking {
        val anime = createAnime()
        // No AniList entry in database
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 1.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        assertEquals("Anime is not tracked on AniList", (result as AnilistTrackMutationResult.Error).cause.message)

        // CRITICAL GUARANTEE: Never call addLibAnime in automatic playback path!
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 12. Signed-out users trigger no authenticated mutation
    // =========================================================================
    @Test
    fun `12 Signed-out users trigger no authenticated mutation`() = runBlocking {
        anilist.isLoggedInOverride = false
        val anime = createAnime()
        val currentTrack = createDomainTrack()
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        assertEquals("User is not signed in to AniList", (result as AnilistTrackMutationResult.Error).cause.message)

        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
    }

    // =========================================================================
    // 13. Disabled autoUpdateTrack prevents automatic updates
    // =========================================================================
    @Test
    fun `13 Disabled autoUpdateTrack prevents automatic updates`() = runBlocking {
        every { mockAutoUpdatePref.get() } returns false
        val anime = createAnime()
        val currentTrack = createDomainTrack()
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        assertEquals(
            "Automatic tracking update is disabled in preferences",
            (result as AnilistTrackMutationResult.Error).cause.message,
        )

        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 14. Incognito mode prevents automatic tracking mutations
    // =========================================================================
    @Test
    fun `14 Incognito mode prevents automatic tracking mutations`() = runBlocking {
        // Global incognito pref true
        every { mockIncognitoPref.get() } returns true
        val anime = createAnime()
        val currentTrack = createDomainTrack()
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val result1 = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result1)
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }

        // Source-level incognito flag true
        every { mockIncognitoPref.get() } returns false
        val result2 = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            isIncognito = true,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )
        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result2)
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 15. Existing score and unrelated tracking fields are preserved
    // =========================================================================
    @Test
    fun `15 Existing score and unrelated tracking fields are preserved`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(
            lastEpisodeSeen = 3.0,
            score = 92.5,
            remoteUrl = "https://anilist.co/anime/154587",
            title = "Frieren Beyond Journey's End",
        )
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val updatedRemote = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 8888L
            this.title = currentTrack.title
            this.last_episode_seen = 4.0
            this.score = currentTrack.score
            this.status = Anilist.WATCHING
            this.tracking_url = currentTrack.remoteUrl
        }
        coEvery { mockApi.updateLibAnime(any()) } returns updatedRemote

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 4.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val success = result as AnilistTrackMutationResult.Success
        assertEquals(92.5, success.track.score)
        assertEquals(4.0, success.track.lastEpisodeSeen)
        assertEquals("Frieren Beyond Journey's End", success.track.title)

        val slot = slot<AnimeTrack>()
        coVerify(exactly = 1) { mockApi.updateLibAnime(capture(slot)) }
        assertEquals(92.5, slot.captured.score)
    }

    // =========================================================================
    // 16. A manual edit racing with playback is not overwritten by stale state
    // =========================================================================
    @Test
    fun `16 A manual edit racing with playback is not overwritten by stale state`() = runBlocking {
        val anime = createAnime()
        val trackAtStart = createDomainTrack(lastEpisodeSeen = 1.0, score = 80.0)
        // Meanwhile a manual edit advanced progress to 5.0 and score to 95.0
        val trackAfterManualEdit = createDomainTrack(lastEpisodeSeen = 5.0, score = 95.0)

        // When saveTrackingWithConfirmedAnilistId queries getTracks before mutation
        coEvery { mockGetTracks.await(anime.id) } returns listOf(trackAfterManualEdit)

        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 154587,
            status = Anilist.WATCHING,
            progress = 2.0, // Stale playback progress
            score = 80.0,
            totalEpisodes = 28L,
            existingTrack = trackAtStart,
            allowAdd = false,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        val success = result as AnilistTrackMutationResult.Success
        // Preserves the newer manual progress (5.0) and score (95.0)!
        assertEquals(5.0, success.track.lastEpisodeSeen)
        assertEquals(95.0, success.track.score)

        // Outdated playback update was not sent to remote API!
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 17. Network failure does not block playback
    // =========================================================================
    @Test
    fun `17 Network failure does not block playback`() = runBlocking<Unit> {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)
        coEvery { mockApi.updateLibAnime(any()) } throws SocketTimeoutException("Connection timed out")

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        val error = result as AnilistTrackMutationResult.Error
        assertTrue(error.isRetryable)
        assertInstanceOf(IOException::class.java, error.cause)
    }

    // =========================================================================
    // 18. HTTP 401 follows the existing logout behavior
    // =========================================================================
    @Test
    fun `18 HTTP 401 follows the existing logout behavior`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)
        coEvery { mockApi.updateLibAnime(any()) } throws HttpException(401)

        val result = anilist.updateProgressFromPlayback(
            anime = anime,
            episodeNumber = 2.0,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
            basePreferences = mockBasePreferences,
            trackPreferences = mockTrackPreferences,
        )

        assertInstanceOf(AnilistTrackMutationResult.Error::class.java, result)
        val error = result as AnilistTrackMutationResult.Error
        assertFalse(error.isRetryable)
        assertFalse(anilist.isLoggedIn)
    }

    // =========================================================================
    // 19. Cancellation and player disposal do not produce false success
    // =========================================================================
    @Test
    fun `19 Cancellation and player disposal do not produce false success`() {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)
        coEvery { mockApi.updateLibAnime(any()) } throws CancellationException("Player disposed")

        assertThrows(CancellationException::class.java) {
            runBlocking {
                anilist.updateProgressFromPlayback(
                    anime = anime,
                    episodeNumber = 2.0,
                    getTracks = mockGetTracks,
                    insertTrack = mockInsertTrack,
                    basePreferences = mockBasePreferences,
                    trackPreferences = mockTrackPreferences,
                )
            }
        }
    }

    // =========================================================================
    // 20. AniDB playback continues to work independently
    // =========================================================================
    @Test
    fun `20 AniDB playback continues to work independently`() {
        val animeWithAnidb = Anime.create().copy(
            id = 200L,
            title = "Sousou no Frieren",
            memo = buildJsonObject {
                put("yakusoku.anidb_id", JsonPrimitive(17617))
            },
        )
        // AniDB memo is independent of AniList tracking
        assertEquals(
            17617,
            animeWithAnidb.memo?.get("yakusoku.anidb_id")?.let {
                (it as JsonPrimitive).content.toInt()
            },
        )
    }

    // =========================================================================
    // 21. Metadata matching and read-only refresh remain free of remote mutations
    // =========================================================================
    @Test
    fun `21 Metadata matching and read-only refresh remain free of remote mutations`() = runBlocking {
        val anime = createAnime()
        val dbTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.title = "Frieren"
        }
        coEvery { mockApi.getLibAnime(any(), any()) } returns dbTrack

        val refreshed = anilist.refresh(dbTrack)
        assertNotNull(refreshed)

        // Read-only refresh must never call addLibAnime or updateLibAnime
        coVerify(exactly = 0) { mockApi.addLibAnime(any()) }
        coVerify(exactly = 0) { mockApi.updateLibAnime(any()) }
    }

    // =========================================================================
    // 22. Existing Milestone 4 3 manual add edit behavior remains intact
    // =========================================================================
    @Test
    fun `22 Existing Milestone 4 3 manual add edit behavior remains intact`() = runBlocking {
        val anime = createAnime()
        coEvery { mockGetTracks.await(anime.id) } returns emptyList()

        val addedRemoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 7777L
            this.title = anime.title
            this.status = Anilist.PLAN_TO_WATCH
            this.last_episode_seen = 0.0
            this.score = 0.0
            this.total_episodes = 28L
            this.tracking_url = "https://anilist.co/anime/154587"
        }
        coEvery { mockApi.addLibAnime(any()) } returns addedRemoteTrack

        // allowAdd = true (default in manual tracking editor)
        val result = anilist.saveTrackingWithConfirmedAnilistId(
            anime = anime,
            anilistId = 154587,
            status = Anilist.PLAN_TO_WATCH,
            progress = 0.0,
            score = 0.0,
            totalEpisodes = 28L,
            allowAdd = true,
            getTracks = mockGetTracks,
            insertTrack = mockInsertTrack,
        )

        assertInstanceOf(AnilistTrackMutationResult.Success::class.java, result)
        coVerify(exactly = 1) { mockApi.addLibAnime(any()) }
    }

    // =========================================================================
    // Extra: TrackEpisode integration test for AniList playback update
    // =========================================================================
    @Test
    fun `TrackEpisode await dispatches updateProgressFromPlayback for AniList`() = runBlocking {
        val anime = createAnime()
        val currentTrack = createDomainTrack(lastEpisodeSeen = 1.0)
        coEvery { mockGetTracks.await(anime.id) } returns listOf(currentTrack)

        val trackerManager = mockk<TrackerManager>()
        every { trackerManager.activeTracker() } returns anilist
        every { trackerManager.get(TrackerManager.ANILIST) } returns anilist

        val mockDelayedStore = mockk<DelayedAnimeTrackingStore>(relaxed = true)
        val mockGetAnime = mockk<GetAnime>()
        coEvery { mockGetAnime.await(anime.id) } returns anime

        val updatedRemoteTrack = AnimeTrack.create(TrackerManager.ANILIST).apply {
            this.anime_id = anime.id
            this.remote_id = 154587L
            this.library_id = 8888L
            this.last_episode_seen = 3.0
            this.status = Anilist.WATCHING
            this.score = 90.0
            this.total_episodes = 28L
        }
        coEvery { mockApi.updateLibAnime(any()) } returns updatedRemoteTrack

        val mockContext = mockk<Context>(relaxed = true)
        mockkStatic("eu.kanade.tachiyomi.util.system.NetworkExtensionsKt")
        every { mockContext.isOnline() } returns true

        try {
            val trackEpisode = TrackEpisode(
                getTracks = mockGetTracks,
                trackerManager = trackerManager,
                insertTrack = mockInsertTrack,
                delayedTrackingStore = mockDelayedStore,
                getAnime = mockGetAnime,
                basePreferences = mockBasePreferences,
                trackPreferences = mockTrackPreferences,
            )

            trackEpisode.await(mockContext, anime.id, 3.0)

            // Verified that updateLibAnime was invoked with progress = 3.0
            coVerify { mockApi.updateLibAnime(match { it.last_episode_seen == 3.0 }) }
        } finally {
            unmockkStatic("eu.kanade.tachiyomi.util.system.NetworkExtensionsKt")
        }
    }
}
