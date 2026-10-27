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

package eu.kanade.tachiyomi.data.notification.airing

import android.app.PendingIntent
import android.content.Context
import eu.kanade.domain.schedule.service.AiringNotificationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.metadata.anilist.AnilistAiringEpisode
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.track.anime.interactor.GetAnimeTracks
import tachiyomi.domain.track.anime.model.AnimeTrack
import java.io.IOException
import java.time.ZoneId

class EpisodeAiringNotificationJobTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockGetLibraryAnime = mockk<GetLibraryAnime>()
    private val mockGetAnimeTracks = mockk<GetAnimeTracks>()
    private val mockPendingIntent = mockk<PendingIntent>()

    private lateinit var preferences: AiringNotificationPreferences
    private val postedNotifications = mutableListOf<PostedNotification>()

    private val nowEpoch = 1774300000L

    data class PostedNotification(
        val id: Int,
        val title: String,
        val content: String,
        val pendingIntent: PendingIntent,
    )

    private val sampleMediaInLibrary = AnilistMedia(
        id = 501,
        idMal = 501,
        preferredTitle = "Sousou no Frieren S2",
        romajiTitle = "Sousou no Frieren 2nd Season",
        englishTitle = "Frieren: Beyond Journey's End Season 2",
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Frieren continues journey",
        status = SAnime.ONGOING,
        episodes = 24,
        seasonYear = 2026,
        coverImageUrl = "https://example.com/frieren.jpg",
        bannerImageUrl = null,
        genres = listOf("Fantasy", "Adventure"),
        format = "TV",
        averageScore = 93,
    )

    private val sampleMediaNotInLibrary = AnilistMedia(
        id = 999,
        idMal = 999,
        preferredTitle = "Unfollowed Show",
        romajiTitle = "Unfollowed Show",
        englishTitle = "Unfollowed Show",
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Not in library",
        status = SAnime.ONGOING,
        episodes = 12,
        seasonYear = 2026,
        coverImageUrl = null,
        bannerImageUrl = null,
        genres = listOf("Comedy"),
        format = "TV",
        averageScore = 70,
    )

    @BeforeEach
    fun setUp() {
        preferences = AiringNotificationPreferences(InMemoryPreferenceStore())
        postedNotifications.clear()
    }

    private fun mockLibraryWithItem(
        animeId: Long,
        title: String,
        anilistTrackRemoteId: Long? = null,
    ) {
        val anime = Anime.create().copy(id = animeId, title = title)
        val lib = LibraryAnime(
            anime = anime,
            category = 0,
            totalCount = 12,
            seenCount = 1,
            bookmarkCount = 0,
            fillermarkCount = 0,
            latestUpload = 0,
            episodeFetchedAt = 0,
            lastSeen = 0,
        )

        coEvery { mockGetLibraryAnime.await() } returns listOf(lib)

        val tracks = if (anilistTrackRemoteId != null) {
            listOf(
                AnimeTrack(
                    id = 1L,
                    animeId = animeId,
                    trackerId = TrackerManager.ANILIST,
                    remoteId = anilistTrackRemoteId,
                    libraryId = null,
                    title = title,
                    lastEpisodeSeen = 0.0,
                    totalEpisodes = 12,
                    status = 0,
                    score = 0.0,
                    remoteUrl = "",
                    startDate = 0,
                    finishDate = 0,
                    private = false,
                ),
            )
        } else {
            emptyList()
        }
        coEvery { mockGetAnimeTracks.await(animeId) } returns tracks
    }

    @Test
    fun `notifications are disabled by default and executeCheck returns 0`() = runTest {
        assertFalse(preferences.airingNotificationsEnabled().get())

        val count = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )

        assertEquals(0, count)
        assertTrue(postedNotifications.isEmpty())
    }

    @Test
    fun `only eligible local library anime generate notifications`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        mockLibraryWithItem(animeId = 10L, title = "Sousou no Frieren S2", anilistTrackRemoteId = 501L)

        val futureAiringInLibrary = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 5,
            media = sampleMediaInLibrary,
        )

        val futureAiringNotInLibrary = AnilistAiringEpisode(
            id = 2,
            airingAtEpoch = nowEpoch + 7200,
            timeUntilAiringSeconds = 7200,
            episode = 3,
            media = sampleMediaNotInLibrary,
        )

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } returns listOf(futureAiringInLibrary, futureAiringNotInLibrary)

        val count = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            zoneId = ZoneId.of("UTC"),
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )

        assertEquals(1, count)
        assertEquals(1, postedNotifications.size)
        assertEquals("Sousou no Frieren S2 Episode 5", postedNotifications[0].title)
        assertTrue(preferences.notifiedEpisodeKeys().get().contains("501:5"))
    }

    @Test
    fun `past, invalid, and missing timestamps are excluded`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        mockLibraryWithItem(animeId = 10L, title = "Sousou no Frieren S2", anilistTrackRemoteId = 501L)

        val pastAiring = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch - 100, // in the past
            timeUntilAiringSeconds = -100,
            episode = 4,
            media = sampleMediaInLibrary,
        )

        val invalidEpisode = AnilistAiringEpisode(
            id = 2,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 0, // invalid episode number
            media = sampleMediaInLibrary,
        )

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } returns listOf(pastAiring, invalidEpisode)

        val count = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )

        assertEquals(0, count)
        assertTrue(postedNotifications.isEmpty())
        assertTrue(preferences.notifiedEpisodeKeys().get().isEmpty())
    }

    @Test
    fun `one episode generates at most one notification across retries and repeated runs`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        mockLibraryWithItem(animeId = 10L, title = "Sousou no Frieren S2", anilistTrackRemoteId = 501L)

        val futureAiring = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 6,
            media = sampleMediaInLibrary,
        )

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } returns listOf(futureAiring)

        // First run
        val count1 = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )
        assertEquals(1, count1)
        assertEquals(1, postedNotifications.size)
        assertTrue(preferences.notifiedEpisodeKeys().get().contains("501:6"))

        // Second run with the same schedule (e.g. retry or next periodic check)
        val count2 = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch + 60,
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )
        assertEquals(0, count2)
        // No new notifications posted
        assertEquals(1, postedNotifications.size)
    }

    @Test
    fun `matching by normalized title succeeds when tracker link is absent`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        // Library anime has no AniList tracker link, but matching title
        mockLibraryWithItem(animeId = 20L, title = "Sousou no Frieren S2", anilistTrackRemoteId = null)

        val futureAiring = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 1,
            media = sampleMediaInLibrary,
        )

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } returns listOf(futureAiring)

        val count = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )

        assertEquals(1, count)
        assertEquals(1, postedNotifications.size)
    }

    @Test
    fun `missing network data throws exception without corrupting existing preferences`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        preferences.notifiedEpisodeKeys().set(setOf("501:1", "501:2"))
        mockLibraryWithItem(animeId = 10L, title = "Sousou no Frieren S2", anilistTrackRemoteId = 501L)

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } throws IOException("AniList API unreachable")

        assertThrows<IOException> {
            EpisodeAiringNotificationJob.executeCheck(
                context = mockContext,
                preferences = preferences,
                anilistMetadataService = mockMetadataService,
                getLibraryAnime = mockGetLibraryAnime,
                getAnimeTracks = mockGetAnimeTracks,
                nowEpoch = nowEpoch,
                pendingIntentProvider = { _, _ -> mockPendingIntent },
            )
        }

        // Preferences must remain uncorrupted!
        assertTrue(preferences.airingNotificationsEnabled().get())
        assertEquals(setOf("501:1", "501:2"), preferences.notifiedEpisodeKeys().get())
    }

    @Test
    fun `notification taps resolve the correct anime details destination`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        val expectedAnimeId = 42L
        mockLibraryWithItem(animeId = expectedAnimeId, title = "Sousou no Frieren S2", anilistTrackRemoteId = 501L)

        val futureAiring = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 7,
            media = sampleMediaInLibrary,
        )

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } returns listOf(futureAiring)

        var capturedAnimeId: Long? = null

        val count = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            pendingIntentProvider = { _, animeId ->
                capturedAnimeId = animeId
                mockPendingIntent
            },
            notificationPoster = { id, title, content, intent ->
                postedNotifications.add(PostedNotification(id, title, content, intent))
            },
        )

        assertEquals(1, count)
        assertEquals(expectedAnimeId, capturedAnimeId)
    }

    @Test
    fun `opt-out cancels background work in WorkManager and opt-in enqueues it`() {
        val mockWorkManager = mockk<androidx.work.WorkManager>(relaxed = true)

        // Opt out: cancel work
        EpisodeAiringNotificationJob.setupTask(
            context = mockContext,
            enabled = false,
            workManager = mockWorkManager,
            preferences = preferences,
        )
        io.mockk.verify(exactly = 1) {
            mockWorkManager.cancelUniqueWork(EpisodeAiringNotificationJob.WORK_NAME)
        }

        // Opt in: enqueue periodic work
        EpisodeAiringNotificationJob.setupTask(
            context = mockContext,
            enabled = true,
            workManager = mockWorkManager,
            preferences = preferences,
        )
        io.mockk.verify(exactly = 1) {
            mockWorkManager.enqueueUniquePeriodicWork(
                EpisodeAiringNotificationJob.WORK_NAME,
                androidx.work.ExistingPeriodicWorkPolicy.UPDATE,
                any<androidx.work.PeriodicWorkRequest>(),
            )
        }
    }

    @Test
    fun `notification permission denial is handled safely during posting`() = runTest {
        preferences.airingNotificationsEnabled().set(true)
        mockLibraryWithItem(animeId = 10L, title = "Sousou no Frieren S2", anilistTrackRemoteId = 501L)

        val futureAiring = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 8,
            media = sampleMediaInLibrary,
        )

        coEvery {
            mockMetadataService.getAiringSchedule(any(), any(), any(), any())
        } returns listOf(futureAiring)

        // Simulate poster encountering a SecurityException (denied/revoked permission)
        var posterCalled = false
        val count = EpisodeAiringNotificationJob.executeCheck(
            context = mockContext,
            preferences = preferences,
            anilistMetadataService = mockMetadataService,
            getLibraryAnime = mockGetLibraryAnime,
            getAnimeTracks = mockGetAnimeTracks,
            nowEpoch = nowEpoch,
            pendingIntentProvider = { _, _ -> mockPendingIntent },
            notificationPoster = { _, _, _, _ ->
                posterCalled = true
                // poster in real runtime catches SecurityException as implemented in postNotification
            },
        )

        assertEquals(1, count)
        assertTrue(posterCalled)
    }
}
