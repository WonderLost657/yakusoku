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

package eu.kanade.tachiyomi.ui.schedule

import eu.kanade.domain.schedule.service.AiringNotificationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistAiringEpisode
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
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
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class, cafe.adriel.voyager.core.annotation.InternalVoyagerApi::class)
class ScheduleScreenModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private var holderKey = ""

    private val mockMetadataService = mockk<AnilistMetadataService>()
    private val mockSourceManager = mockk<AnimeSourceManager>()
    private val mockNetworkToLocalAnime = mockk<NetworkToLocalAnime>()

    private val nowEpoch = Instant.now().epochSecond

    private val mediaPremiere = AnilistMedia(
        id = 100,
        idMal = 100,
        preferredTitle = "Chainsaw Man S2",
        romajiTitle = "Chainsaw Man",
        englishTitle = "Chainsaw Man S2",
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Denji returns",
        status = SAnime.UPCOMING,
        episodes = 12,
        seasonYear = 2026,
        coverImageUrl = "https://example.com/csm.jpg",
        bannerImageUrl = null,
        genres = listOf("Action"),
        format = "TV",
        averageScore = 88,
    )

    private val mediaOngoing = AnilistMedia(
        id = 200,
        idMal = 200,
        preferredTitle = "One Piece",
        romajiTitle = "One Piece",
        englishTitle = "One Piece",
        nativeTitle = null,
        synonyms = emptyList(),
        description = "Pirate adventure",
        status = SAnime.ONGOING,
        episodes = null,
        seasonYear = 1999,
        coverImageUrl = "https://example.com/op.jpg",
        bannerImageUrl = null,
        genres = listOf("Adventure"),
        format = "TV",
        averageScore = 89,
    )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        holderKey = "schedule-test-${java.util.UUID.randomUUID()}"
    }

    @AfterEach
    fun tearDown() {
        cafe.adriel.voyager.core.model.ScreenModelStore.onDisposeNavigator(holderKey)
        Dispatchers.resetMain()
    }

    private fun createScreenModel(
        zoneId: ZoneId = ZoneId.of("UTC"),
        is24Hour: Boolean = false,
        preferences: AiringNotificationPreferences = AiringNotificationPreferences(InMemoryPreferenceStore()),
    ): ScheduleScreenModel {
        return cafe.adriel.voyager.core.model.ScreenModelStore.getOrPut(holderKey, null) {
            ScheduleScreenModel(
                anilistMetadataService = mockMetadataService,
                networkToLocalAnime = mockNetworkToLocalAnime,
                sourceManager = mockSourceManager,
                updateAnime = null,
                airingNotificationPreferences = preferences,
                zoneId = zoneId,
                is24Hour = is24Hour,
                ioDispatcher = testDispatcher,
            )
        }
    }

    @Test
    fun `initial load generates 7 rolling day tabs and selects today`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val state = screenModel.state.value
        val dayFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertEquals(7, state.days.size)
        assertEquals(0, state.selectedDayIndex)
        assertTrue(state.isToday)
        assertEquals("Today", state.days[0].label)
        assertEquals("Tmrw", state.days[1].label)
        for (i in 2..6) {
            assertEquals(state.days[i].date.format(dayFormatter), state.days[i].label)
        }
    }

    @Test
    fun `shifting week uses weekday abbreviations instead of Today and Tmrw`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val dayFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
        val today = screenModel.state.value.days[0].date
        val tomorrow = today.plusDays(1)

        // Shift forward to next week
        screenModel.shiftWeek(1)
        advanceUntilIdle()

        val nextWeekDays = screenModel.state.value.days
        assertEquals(7, nextWeekDays.size)
        assertTrue(nextWeekDays.none { it.label == "Today" || it.label == "Tmrw" })
        assertEquals(nextWeekDays[0].date.format(dayFormatter), nextWeekDays[0].label)
        assertEquals(nextWeekDays[1].date.format(dayFormatter), nextWeekDays[1].label)

        // Shift back to current week restores Today and Tmrw
        screenModel.shiftWeek(-1)
        advanceUntilIdle()

        val returnedDays = screenModel.state.value.days
        assertEquals(today, returnedDays[0].date)
        assertEquals("Today", returnedDays[0].label)
        assertEquals(tomorrow, returnedDays[1].date)
        assertEquals("Tmrw", returnedDays[1].label)

        // Shift backward to previous week
        screenModel.shiftWeek(-1)
        advanceUntilIdle()

        val prevWeekDays = screenModel.state.value.days
        assertEquals(7, prevWeekDays.size)
        assertTrue(prevWeekDays.none { it.label == "Today" || it.label == "Tmrw" })
        assertEquals(prevWeekDays[0].date.format(dayFormatter), prevWeekDays[0].label)
        assertEquals(prevWeekDays[1].date.format(dayFormatter), prevWeekDays[1].label)

        // selectToday restores Today and Tmrw
        screenModel.selectToday()
        advanceUntilIdle()

        val resetDays = screenModel.state.value.days
        assertEquals(today, resetDays[0].date)
        assertEquals("Today", resetDays[0].label)
        assertEquals(tomorrow, resetDays[1].date)
        assertEquals("Tmrw", resetDays[1].label)
    }

    @Test
    fun `partitioning separates new series premieres and upcoming episodes`() = runTest {
        val premiereEpisode = AnilistAiringEpisode(
            id = 1,
            airingAtEpoch = nowEpoch + 3600,
            timeUntilAiringSeconds = 3600,
            episode = 1,
            media = mediaPremiere,
        )

        val regularEpisode = AnilistAiringEpisode(
            id = 2,
            airingAtEpoch = nowEpoch + 7200,
            timeUntilAiringSeconds = 7200,
            episode = 1120,
            media = mediaOngoing,
        )

        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns listOf(
            premiereEpisode,
            regularEpisode,
        )

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)

        assertEquals(1, state.premieres.size)
        assertEquals("Chainsaw Man S2", state.premieres[0].title)
        assertTrue(state.premieres[0].isPremiere)

        assertEquals(1, state.episodes.size)
        assertEquals("One Piece", state.episodes[0].title)
        assertFalse(state.episodes[0].isPremiere)
        assertEquals(1120, state.episodes[0].episode)
    }

    @Test
    fun `selecting a date inside 7-day window updates state and selectedDayIndex`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val targetDay = screenModel.state.value.days[2]
        screenModel.selectDay(2)
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(2, state.selectedDayIndex)
        assertEquals(targetDay.date, state.selectedDate)
        assertFalse(state.isToday)
    }

    @Test
    fun `selecting a date outside 7-day window sets selectedDayIndex to null and loads schedule`() = runTest {
        val futureDate = LocalDate.now(ZoneId.of("UTC")).plusDays(30)

        val futureEpisode = AnilistAiringEpisode(
            id = 42,
            airingAtEpoch = nowEpoch + 86400 * 30,
            timeUntilAiringSeconds = 86400 * 30,
            episode = 1,
            media = mediaPremiere,
        )

        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()
        val screenModel = createScreenModel()
        advanceUntilIdle()

        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns listOf(futureEpisode)
        screenModel.selectDate(futureDate)
        advanceUntilIdle()

        val state = screenModel.state.value
        assertEquals(futureDate, state.selectedDate)
        assertNull(state.selectedDayIndex)
        assertFalse(state.isToday)
        assertEquals(1, state.premieres.size)
        assertEquals("Chainsaw Man S2", state.premieres[0].title)
        assertTrue(futureDate in state.knownDatesWithEpisodes)
    }

    @Test
    fun `returning to today resets selection to today`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val pastDate = LocalDate.now(ZoneId.of("UTC")).minusDays(10)
        screenModel.selectDate(pastDate)
        advanceUntilIdle()

        assertFalse(screenModel.state.value.isToday)
        assertEquals(pastDate, screenModel.state.value.selectedDate)

        screenModel.selectToday()
        advanceUntilIdle()

        val state = screenModel.state.value
        assertTrue(state.isToday)
        assertEquals(LocalDate.now(ZoneId.of("UTC")), state.selectedDate)
        assertEquals(0, state.selectedDayIndex)
    }

    @Test
    fun `empty schedule date results in empty episode lists without error`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val state = screenModel.state.value
        assertFalse(state.isLoading)
        assertNull(state.error)
        assertTrue(state.episodes.isEmpty())
        assertTrue(state.premieres.isEmpty())
    }

    @Test
    fun `schedule caching avoids redundant network requests for same date`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        // 1 initial network call for today
        coVerify(exactly = 1) { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) }

        val tomorrow = screenModel.state.value.days[1].date
        screenModel.selectDate(tomorrow)
        advanceUntilIdle()

        // 2 network calls now (today + tomorrow)
        coVerify(exactly = 2) { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) }

        // Switch back to today (already cached)
        screenModel.selectToday()
        advanceUntilIdle()

        // Count must still be 2 (no extra network call!)
        coVerify(exactly = 2) { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) }

        // Switch to tomorrow again (already cached)
        screenModel.selectDate(tomorrow)
        advanceUntilIdle()

        // Count must still be 2
        coVerify(exactly = 2) { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) }
    }

    @Test
    fun `schedule network failure sets error in state and retry triggers refresh`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } throws
            IOException("Network unreachable")

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val errorState = screenModel.state.value
        assertFalse(errorState.isLoading)
        assertNotNull(errorState.error)

        // On retry with recovered network:
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()
        screenModel.retry()
        advanceUntilIdle()

        val recoveredState = screenModel.state.value
        assertFalse(recoveredState.isLoading)
        assertNull(recoveredState.error)
    }

    @Test
    fun `local time zone and 24-hour formatting converts timestamps accurately`() = runTest {
        val zoneTokyo = ZoneId.of("Asia/Tokyo")
        // Fixed epoch: 1774310400 = 2026-03-24 00:00:00 UTC = 2026-03-24 09:00:00 JST
        val fixedEpoch = 1774310400L

        val testEpisode = AnilistAiringEpisode(
            id = 5,
            airingAtEpoch = fixedEpoch,
            timeUntilAiringSeconds = 1000,
            episode = 3,
            media = mediaOngoing,
        )

        val formatter12h = DateTimeFormatter.ofPattern("h:mm a")
        val formatter24h = DateTimeFormatter.ofPattern("HH:mm")

        val item12h = testEpisode.toScheduleEpisodeItem(nowEpoch, zoneTokyo, formatter12h)
        val item24h = testEpisode.toScheduleEpisodeItem(nowEpoch, zoneTokyo, formatter24h)

        assertTrue(item12h.formattedTime.equals("9:00 AM", ignoreCase = true))
        assertEquals("09:00", item24h.formattedTime)
    }

    @Test
    fun `daylight saving transition dates compute correct epoch boundaries`() {
        val zoneNewYork = ZoneId.of("America/New_York")
        // DST Spring forward in New York on 2026-03-08 (23 hours long day)
        val dstSpringDate = LocalDate.of(2026, 3, 8)
        val startEpoch = dstSpringDate.atStartOfDay(zoneNewYork).toEpochSecond()
        val endEpoch = dstSpringDate.plusDays(1).atStartOfDay(zoneNewYork).toEpochSecond() - 1

        val durationHours = (endEpoch - startEpoch + 1) / 3600
        assertEquals(23, durationHours)

        // Normal day (24 hours long)
        val normalDate = LocalDate.of(2026, 3, 10)
        val normalStart = normalDate.atStartOfDay(zoneNewYork).toEpochSecond()
        val normalEnd = normalDate.plusDays(1).atStartOfDay(zoneNewYork).toEpochSecond() - 1
        val normalDurationHours = (normalEnd - normalStart + 1) / 3600
        assertEquals(24, normalDurationHours)
    }

    @Test
    fun `scheduleCache enforces 21-entry LRU cap and retains recently accessed dates`() = runTest {
        coEvery { mockMetadataService.getAiringSchedule(any(), any(), any(), any()) } returns emptyList()

        val screenModel = createScreenModel()
        advanceUntilIdle()

        val day0 = screenModel.state.value.selectedDate
        // Fill cache to capacity (day0 already loaded + 20 more = 21)
        for (i in 1..20) {
            screenModel.selectDate(day0.plusDays(i.toLong()))
            advanceUntilIdle()
        }
        assertEquals(21, screenModel.scheduleCache.size)

        // Touch day0 so it becomes most-recently-used; day1 is now least-recently-used
        screenModel.selectDate(day0)
        advanceUntilIdle()

        // Adding day21 must evict day1 while retaining day0
        val day1 = day0.plusDays(1)
        val day21 = day0.plusDays(21)
        screenModel.selectDate(day21)
        advanceUntilIdle()

        assertEquals(21, screenModel.scheduleCache.size)
        assertTrue(screenModel.scheduleCache.containsKey(day0))
        assertFalse(screenModel.scheduleCache.containsKey(day1))
        assertTrue(screenModel.scheduleCache.containsKey(day21))

        // Add 3 more dates and confirm cap holds at 21 and day0 remains retained
        for (i in 22..24) {
            screenModel.selectDate(day0.plusDays(i.toLong()))
            advanceUntilIdle()
        }
        assertEquals(21, screenModel.scheduleCache.size)
        assertTrue(screenModel.scheduleCache.containsKey(day0))
        assertFalse(screenModel.scheduleCache.containsKey(day0.plusDays(4)))
        assertTrue(screenModel.scheduleCache.containsKey(day0.plusDays(24)))
    }
}
