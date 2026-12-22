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

package eu.kanade.tachiyomi.ui.home

import android.content.Context
import android.content.Intent
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.presentation.entries.anime.components.episodeProgressPresentation
import eu.kanade.presentation.entries.anime.components.formatEpisodeTime
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.player.PlayerActivity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.InMemoryPreferenceStore
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.GetNextEpisodes
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.source.anime.service.AnimeSourceManager

@OptIn(ExperimentalCoroutinesApi::class)
class Milestone31D24PolishTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val mockMetadataService: AnilistMetadataService = mockk(relaxed = true)
    private val mockSourceManager: AnimeSourceManager = mockk(relaxed = true)
    private val mockNetworkToLocalAnime: NetworkToLocalAnime = mockk(relaxed = true)
    private val mockGetAnimeHistory: GetAnimeHistory = mockk(relaxed = true)
    private val mockGetLibraryAnime: GetLibraryAnime = mockk(relaxed = true)
    private val mockRecommendationPreferences: RecommendationPreferences = mockk(relaxed = true)
    private val mockDismissedPreference: Preference<Set<String>> = mockk(relaxed = true)
    private val mockGetEpisode: GetEpisode = mockk()
    private val mockGetNextEpisodes: GetNextEpisodes = mockk()
    private val mockContext: Context = mockk(relaxed = true)
    private val mockNavigator: Navigator = mockk(relaxed = true)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(PlayerActivity)
        every { PlayerActivity.newIntent(any(), any(), any()) } returns mockk(relaxed = true)
        every { mockGetAnimeHistory.subscribe("") } returns flowOf(emptyList())
        coEvery { mockGetAnimeHistory.await(any()) } returns emptyList()
        coEvery { mockGetLibraryAnime.await() } returns emptyList()
        coEvery { mockGetEpisode.await(any()) } returns null
        every { mockRecommendationPreferences.dismissedAnimeIds() } returns mockDismissedPreference
        every { mockDismissedPreference.get() } returns emptySet()
        every { mockDismissedPreference.changes() } returns flowOf(emptySet())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkObject(PlayerActivity)
    }

    private fun createScreenModel(
        scope: CoroutineScope,
        fakeClock: (() -> Long)? = null,
    ): HomeScreenModel {
        return HomeScreenModel(
            anilistMetadataService = mockMetadataService,
            getAnimeHistory = mockGetAnimeHistory,
            getLibraryAnime = mockGetLibraryAnime,
            getEpisode = mockGetEpisode,
            networkToLocalAnime = mockNetworkToLocalAnime,
            sourceManager = mockSourceManager,
            recommendationPreferences = mockRecommendationPreferences,
            ioDispatcher = testDispatcher,
            scope = scope,
            getNextEpisodes = mockGetNextEpisodes,
            elapsedRealtime = fakeClock ?: { 1000L },
        )
    }

    // =========================================================================
    // Phase 1 Tests: Direct Playback from Continue Watching
    // =========================================================================

    @Test
    fun `direct playback launches PlayerActivity with correct animeId and episodeId`() = runTest {
        val animeId = 101L
        val episodeId = 505L
        val episode = Episode.create().copy(
            id = episodeId,
            animeId = animeId,
            name = "Episode 1",
            seen = false,
            lastSecondSeen = 15_000L,
            totalSeconds = 1_489_000L,
        )
        coEvery { mockGetEpisode.await(episodeId) } returns episode

        val screenModel = createScreenModel(this)

        val item = ContinueWatchingItem(
            animeId = animeId,
            episodeId = episodeId,
            animeTitle = "Blue Lock",
            episodeNumber = 1.0,
            coverData = null,
            progressPercent = 0.01f,
            lastSecond = 15_000L,
            totalSeconds = 1_489_000L,
        )

        screenModel.resumePlayback(item, mockContext, mockNavigator)
        advanceUntilIdle()

        verify(exactly = 1) { PlayerActivity.newIntent(mockContext, animeId, episodeId) }
        verify(exactly = 1) { mockContext.startActivity(any()) }
    }

    @Test
    fun `direct playback debounces rapid consecutive taps on same episode`() = runTest {
        val animeId = 101L
        val episodeId = 505L
        val episode = Episode.create().copy(
            id = episodeId,
            animeId = animeId,
            name = "Episode 1",
            seen = false,
        )
        coEvery { mockGetEpisode.await(episodeId) } returns episode

        var fakeTime = 1000L
        val screenModel = createScreenModel(this, fakeClock = { fakeTime })

        val item = ContinueWatchingItem(
            animeId = animeId,
            episodeId = episodeId,
            animeTitle = "Blue Lock",
            episodeNumber = 1.0,
            coverData = null,
            progressPercent = 0.5f,
            lastSecond = 700_000L,
            totalSeconds = 1_400_000L,
        )

        // Rapid duplicate taps within 800ms debounce window
        screenModel.resumePlayback(item, mockContext, mockNavigator)
        fakeTime = 1300L // 300ms later (< 800ms)
        screenModel.resumePlayback(item, mockContext, mockNavigator)
        advanceUntilIdle()

        // Only one launch intent should be triggered within the debounce window
        verify(exactly = 1) { PlayerActivity.newIntent(mockContext, animeId, episodeId) }
    }

    @Test
    fun `direct playback does not block rapid taps on a different episode`() = runTest {
        val animeId = 101L
        val epId1 = 505L
        val epId2 = 506L
        val episode1 = Episode.create().copy(id = epId1, animeId = animeId, name = "Episode 1", seen = false)
        val episode2 = Episode.create().copy(id = epId2, animeId = animeId, name = "Episode 2", seen = false)
        coEvery { mockGetEpisode.await(epId1) } returns episode1
        coEvery { mockGetEpisode.await(epId2) } returns episode2

        var fakeTime = 1000L
        val screenModel = createScreenModel(this, fakeClock = { fakeTime })

        val item1 = ContinueWatchingItem(
            animeId = animeId,
            episodeId = epId1,
            animeTitle = "Blue Lock",
            episodeNumber = 1.0,
            coverData = null,
            progressPercent = 0.5f,
            lastSecond = 700_000L,
            totalSeconds = 1_400_000L,
        )
        val item2 = ContinueWatchingItem(
            animeId = animeId,
            episodeId = epId2,
            animeTitle = "Blue Lock",
            episodeNumber = 2.0,
            coverData = null,
            progressPercent = 0.1f,
            lastSecond = 100_000L,
            totalSeconds = 1_400_000L,
        )

        // Tap first episode at t=1000ms
        screenModel.resumePlayback(item1, mockContext, mockNavigator)
        // Rapid tap on DIFFERENT episode at t=1200ms (200ms < 800ms window)
        fakeTime = 1200L
        screenModel.resumePlayback(item2, mockContext, mockNavigator)
        advanceUntilIdle()

        // Both episodes should launch because tapping a different episode is not blocked
        verify(exactly = 1) { PlayerActivity.newIntent(mockContext, animeId, epId1) }
        verify(exactly = 1) { PlayerActivity.newIntent(mockContext, animeId, epId2) }
    }

    @Test
    fun `direct playback permits tap on same episode after debounce window expires`() = runTest {
        val animeId = 101L
        val episodeId = 505L
        val episode = Episode.create().copy(id = episodeId, animeId = animeId, name = "Episode 1", seen = false)
        coEvery { mockGetEpisode.await(episodeId) } returns episode

        var fakeTime = 1000L
        val screenModel = createScreenModel(this, fakeClock = { fakeTime })

        val item = ContinueWatchingItem(
            animeId = animeId,
            episodeId = episodeId,
            animeTitle = "Blue Lock",
            episodeNumber = 1.0,
            coverData = null,
            progressPercent = 0.5f,
            lastSecond = 700_000L,
            totalSeconds = 1_400_000L,
        )

        // First tap at t=1000ms
        screenModel.resumePlayback(item, mockContext, mockNavigator)
        // Second tap after debounce window expires (850ms later at t=1850ms)
        fakeTime = 1850L
        screenModel.resumePlayback(item, mockContext, mockNavigator)
        advanceUntilIdle()

        // Both launches should occur
        verify(exactly = 2) { PlayerActivity.newIntent(mockContext, animeId, episodeId) }
    }

    @Test
    fun `direct playback resolves next unplayed episode if current episode is completed`() = runTest {
        val animeId = 101L
        val completedEpId = 505L
        val nextEpId = 506L

        val completedEp = Episode.create().copy(
            id = completedEpId,
            animeId = animeId,
            name = "Episode 1",
            seen = true,
        )
        val nextEp = Episode.create().copy(
            id = nextEpId,
            animeId = animeId,
            name = "Episode 2",
            seen = false,
        )

        coEvery { mockGetEpisode.await(completedEpId) } returns completedEp
        coEvery { mockGetNextEpisodes.await(animeId, completedEpId, onlyUnseen = true) } returns
            listOf(completedEp, nextEp)

        val screenModel = createScreenModel(this)

        val item = ContinueWatchingItem(
            animeId = animeId,
            episodeId = completedEpId,
            animeTitle = "Blue Lock",
            episodeNumber = 1.0,
            coverData = null,
            progressPercent = 1.0f,
            lastSecond = 1_489_000L,
            totalSeconds = 1_489_000L,
        )

        screenModel.resumePlayback(item, mockContext, mockNavigator)
        advanceUntilIdle()

        // Should resolve to nextEpId because current is marked seen
        verify(exactly = 1) { PlayerActivity.newIntent(mockContext, animeId, nextEpId) }
    }

    @Test
    fun `direct playback falls back to anime details when episode is missing`() = runTest {
        val animeId = 101L
        val missingEpisodeId = 999L
        coEvery { mockGetEpisode.await(missingEpisodeId) } returns null

        val screenModel = createScreenModel(this)

        val item = ContinueWatchingItem(
            animeId = animeId,
            episodeId = missingEpisodeId,
            animeTitle = "Blue Lock",
            episodeNumber = 1.0,
            coverData = null,
            progressPercent = 0.5f,
            lastSecond = 500_000L,
            totalSeconds = 1_000_000L,
        )

        screenModel.resumePlayback(item, mockContext, mockNavigator)
        advanceUntilIdle()

        // Should NOT start player with null episode
        verify(exactly = 0) { mockContext.startActivity(any()) }
        // Should fall back to details screen
        verify(exactly = 1) { mockNavigator.push(any<AnimeScreen>()) }
    }

    // =========================================================================
    // Phase 2 Tests: Canonical Remaining Time Presentation
    // =========================================================================

    @Test
    fun `Blue Lock remaining time displays 24m left and eliminates 24566m bug`() {
        // Device report: 0:15 / 24:49
        val positionMs = 15_000L
        val durationMs = 1_489_000L // 24 * 60 + 49 = 1489s = 1489000ms

        val presentation = episodeProgressPresentation(positionMs, durationMs, seen = false)

        assertEquals("24m left", presentation.remainingLabel)
        assertEquals("0:15", formatEpisodeTime(positionMs))
        assertEquals("24:49", formatEpisodeTime(durationMs))
        assertEquals(1_474_000L, presentation.remainingMs)
        assertTrue(presentation.progressFraction!! in 0.010f..0.011f)
    }

    @Test
    fun `less than one minute remaining displays subminute label`() {
        val durationMs = 1_489_000L
        val positionMs = 1_450_000L // 39 seconds left

        val presentation = episodeProgressPresentation(positionMs, durationMs, seen = false)
        assertEquals("<1m left", presentation.remainingLabel)
    }

    @Test
    fun `seen episode has no remaining time badge`() {
        val presentation = episodeProgressPresentation(15_000L, 1_489_000L, seen = true)
        assertNull(presentation.remainingLabel)
        assertEquals(1.0f, presentation.progressFraction)
    }

    @Test
    fun `zero or invalid durations have no progress badge`() {
        assertNull(episodeProgressPresentation(0L, 0L, seen = false).remainingLabel)
        assertNull(episodeProgressPresentation(-100L, 1_000_000L, seen = false).remainingLabel)
        assertNull(episodeProgressPresentation(100L, -1_000_000L, seen = false).remainingLabel)
        assertNull(episodeProgressPresentation(100L, Long.MAX_VALUE, seen = false).remainingLabel)
    }

    // =========================================================================
    // Phase 3 Tests: Episode-Level Feedback Isolation & Persistence
    // =========================================================================

    @Test
    fun `episode feedback is scoped independently and does not overwrite anime feedback`() {
        val preferences = InMemoryPreferenceStore()
        val repo = FeedbackRepository(preferences)

        val anime = Anime.create().copy(
            id = 1L,
            source = 1000L,
            url = "/anime/blue-lock",
            title = "Blue Lock",
        )
        val episode1 = Episode.create().copy(
            id = 101L,
            animeId = 1L,
            url = "/anime/blue-lock/ep-1",
            name = "Episode 1",
        )
        val episode2 = Episode.create().copy(
            id = 102L,
            animeId = 1L,
            url = "/anime/blue-lock/ep-2",
            name = "Episode 2",
        )

        val animeTarget = FeedbackTarget.anime(anime)
        val ep1Target = FeedbackTarget.episode(anime, episode1)
        val ep2Target = FeedbackTarget.episode(anime, episode2)

        assertNotNull(animeTarget)
        assertNotNull(ep1Target)
        assertNotNull(ep2Target)

        // Verify distinct target keys
        assertTrue(animeTarget!!.key.startsWith("anime|"))
        assertTrue(ep1Target!!.key.startsWith("episode|"))
        assertTrue(ep2Target!!.key.startsWith("episode|"))
        assertFalse(ep1Target.key == ep2Target.key)
        assertFalse(ep1Target.key == animeTarget.key)

        // Like Episode 1
        repo.toggle(ep1Target, Reaction.LIKE)
        assertEquals(Reaction.LIKE, repo.state.value.document.records[ep1Target.key]?.reaction)
        // Episode 2 and Anime remain unaffected
        assertNull(repo.state.value.document.records[ep2Target.key])
        assertNull(repo.state.value.document.records[animeTarget.key])

        // Switch Episode 1 to Dislike
        repo.toggle(ep1Target, Reaction.DISLIKE)
        assertEquals(Reaction.DISLIKE, repo.state.value.document.records[ep1Target.key]?.reaction)

        // Clear Episode 1 reaction
        repo.toggle(ep1Target, Reaction.DISLIKE)
        assertEquals(Reaction.NEUTRAL, repo.state.value.document.records[ep1Target.key]?.reaction)
    }

    @Test
    fun `episode feedback is persisted across repository reloads`() {
        val preferences = InMemoryPreferenceStore()
        val repo1 = FeedbackRepository(preferences)

        val anime = Anime.create().copy(id = 1L, source = 1000L, url = "/anime/test", title = "Test")
        val episode = Episode.create().copy(id = 10L, animeId = 1L, url = "/anime/test/ep-1", name = "Ep 1")

        val target = FeedbackTarget.episode(anime, episode)!!
        repo1.toggle(target, Reaction.LIKE)
        assertEquals(Reaction.LIKE, repo1.state.value.document.records[target.key]?.reaction)

        // Reload repository from preferences
        val repo2 = FeedbackRepository(preferences)
        assertEquals(Reaction.LIKE, repo2.state.value.document.records[target.key]?.reaction)
    }
}
