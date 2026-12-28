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

import android.content.Context
import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.navigator.Navigator
import eu.kanade.domain.entries.anime.interactor.UpdateAnime
import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.schedule.service.AiringNotificationPreferences
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.notification.airing.EpisodeAiringNotificationJob
import eu.kanade.tachiyomi.metadata.anilist.AnilistAiringEpisode
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.source.local.entries.anime.LocalAnimeSource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class ScheduleState(
    val isLoading: Boolean = true,
    val error: String? = null,
    val days: List<ScheduleDay> = emptyList(),
    val selectedDate: LocalDate = LocalDate.now(),
    val isToday: Boolean = true,
    val knownDatesWithEpisodes: Set<LocalDate> = emptySet(),
    val episodes: List<ScheduleEpisodeItem> = emptyList(),
    val premieres: List<ScheduleEpisodeItem> = emptyList(),
    val notificationsEnabled: Boolean = false,
    val inLibraryOnly: Boolean = false,
) {
    val selectedDayIndex: Int?
        get() {
            val idx = days.indexOfFirst { it.date == selectedDate }
            return if (idx >= 0) idx else null
        }
}

data class ScheduleDay(
    val date: LocalDate,
    val label: String,
    val sublabel: String,
    val startEpoch: Long,
    val endEpoch: Long,
)

data class ScheduleEpisodeItem(
    val id: Int,
    val mediaId: Int,
    val title: String,
    val coverUrl: String?,
    val episode: Int,
    val airingAtEpoch: Long,
    val formattedTime: String,
    val countdownText: String,
    val genres: List<String>,
    val score: String?,
    val isPremiere: Boolean,
)

class ScheduleScreenModel(
    private val anilistMetadataService: AnilistMetadataService = Injekt.get(),
    private val networkToLocalAnime: NetworkToLocalAnime = Injekt.get(),
    private val sourceManager: AnimeSourceManager = Injekt.get(),
    private val updateAnime: UpdateAnime? = runCatching { Injekt.get<UpdateAnime>() }.getOrNull(),
    private val airingNotificationPreferences: AiringNotificationPreferences = Injekt.get(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val is24Hour: Boolean = false,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    scope: CoroutineScope? = null,
    private val ytieEngine: eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine? = runCatching {
        Injekt.get<eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine>()
    }.getOrNull(),
) : StateScreenModel<ScheduleState>(ScheduleState()) {

    private val modelScope = scope ?: screenModelScope

    private val timeFormatter = DateTimeFormatter.ofPattern(
        if (is24Hour) "HH:mm" else "h:mm a",
        Locale.getDefault(),
    )
    private val sublabelFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val dayOfWeekFormatter = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

    // Bounded LRU in-memory cache: LocalDate -> Pair(Premieres, Episodes)
    val scheduleCache: MutableMap<LocalDate, Pair<List<ScheduleEpisodeItem>, List<ScheduleEpisodeItem>>> =
        object : LinkedHashMap<LocalDate, Pair<List<ScheduleEpisodeItem>, List<ScheduleEpisodeItem>>>(
            MAX_CACHE_ENTRIES,
            0.75f,
            true,
        ) {
            override fun removeEldestEntry(
                eldest: MutableMap.MutableEntry<LocalDate, Pair<List<ScheduleEpisodeItem>, List<ScheduleEpisodeItem>>>?,
            ): Boolean = size > MAX_CACHE_ENTRIES
        }

    init {
        val today = LocalDate.now(zoneId)
        val days = generateWeekDays(startDate = today, today = today)
        val initialNotifications = airingNotificationPreferences.airingNotificationsEnabled().get()

        mutableState.update {
            it.copy(
                days = days,
                selectedDate = today,
                isToday = true,
                notificationsEnabled = initialNotifications,
            )
        }

        airingNotificationPreferences.airingNotificationsEnabled().changes()
            .onEach { enabled ->
                mutableState.update { it.copy(notificationsEnabled = enabled) }
            }
            .launchIn(modelScope)

        loadScheduleForDate(today)
    }

    private fun generateWeekDays(
        startDate: LocalDate,
        today: LocalDate = LocalDate.now(zoneId),
    ): List<ScheduleDay> {
        val tomorrow = today.plusDays(1)
        return (0..6).map { offset ->
            val date = startDate.plusDays(offset.toLong())
            val startEpoch = date.atStartOfDay(zoneId).toEpochSecond()
            val endEpoch = date.plusDays(1).atStartOfDay(zoneId).toEpochSecond() - 1

            val label = when (date) {
                today -> "Today"
                tomorrow -> "Tmrw"
                else -> date.format(dayOfWeekFormatter)
            }
            val sublabel = date.format(sublabelFormatter)

            ScheduleDay(
                date = date,
                label = label,
                sublabel = sublabel,
                startEpoch = startEpoch,
                endEpoch = endEpoch,
            )
        }
    }

    fun selectDay(index: Int) {
        val day = state.value.days.getOrNull(index) ?: return
        selectDate(day.date)
    }

    fun selectToday() {
        val today = LocalDate.now(zoneId)
        val days = generateWeekDays(startDate = today, today = today)
        mutableState.update { it.copy(days = days) }
        selectDate(today)
    }

    fun setInLibraryOnly(inLibraryOnly: Boolean) {
        mutableState.update { it.copy(inLibraryOnly = inLibraryOnly) }
    }

    fun shiftWeek(weeks: Long) {
        val today = LocalDate.now(zoneId)
        val anchor = state.value.days.firstOrNull()?.date ?: today
        val shiftedAnchor = anchor.plusWeeks(weeks)
        val days = generateWeekDays(startDate = shiftedAnchor, today = today)
        mutableState.update { it.copy(days = days) }
        selectDate(shiftedAnchor)
    }

    fun selectDate(date: LocalDate) {
        val today = LocalDate.now(zoneId)
        mutableState.update {
            it.copy(
                selectedDate = date,
                isToday = (date == today),
            )
        }
        loadScheduleForDate(date)
    }

    fun retry() {
        loadScheduleForDate(state.value.selectedDate, forceRefresh = true)
    }

    fun loadScheduleForDate(date: LocalDate, forceRefresh: Boolean = false) {
        // Check cache first to avoid redundant network requests when switching dates
        val cached = if (!forceRefresh) scheduleCache[date] else null
        if (cached != null) {
            mutableState.update {
                it.copy(
                    isLoading = false,
                    premieres = cached.first,
                    episodes = cached.second,
                    error = null,
                )
            }
            return
        }

        modelScope.launch {
            mutableState.update { it.copy(isLoading = true, error = null) }

            try {
                val startEpoch = date.atStartOfDay(zoneId).toEpochSecond()
                val endEpoch = date.plusDays(1).atStartOfDay(zoneId).toEpochSecond() - 1

                val list = withContext(ioDispatcher) {
                    anilistMetadataService.getAiringSchedule(
                        airingAtGreater = startEpoch,
                        airingAtLesser = endEpoch,
                        page = 1,
                        perPage = 50,
                    )
                }

                val nowEpoch = Instant.now().epochSecond
                val mappedItems = list.map { it.toScheduleEpisodeItem(nowEpoch, zoneId, timeFormatter) }
                val (premieres, episodes) = mappedItems.partition { it.isPremiere }

                scheduleCache[date] = Pair(premieres, episodes)

                val updatedKnownDates = if (mappedItems.isNotEmpty()) {
                    state.value.knownDatesWithEpisodes + date
                } else {
                    state.value.knownDatesWithEpisodes
                }

                mutableState.update {
                    it.copy(
                        isLoading = false,
                        premieres = premieres,
                        episodes = episodes,
                        error = null,
                        knownDatesWithEpisodes = updatedKnownDates,
                    )
                }
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to load schedule for date: $date" }
                mutableState.update {
                    it.copy(
                        isLoading = false,
                        error = "Unable to load schedule. Tap to retry.",
                    )
                }
            }
        }
    }

    fun toggleAiringNotifications(context: Context, enabled: Boolean) {
        airingNotificationPreferences.airingNotificationsEnabled().set(enabled)
        EpisodeAiringNotificationJob.setupTask(context, enabled)
        mutableState.update { it.copy(notificationsEnabled = enabled) }
    }

    fun resolveAndOpenAnime(item: ScheduleEpisodeItem, navigator: Navigator) {
        modelScope.launch {
            try {
                val sAnime = SAnime.create().apply {
                    url = "anilist_${item.mediaId}"
                    title = item.title
                    thumbnail_url = item.coverUrl
                }.withAnilistId(item.mediaId)

                val localAnime = withContext(ioDispatcher) {
                    val created = networkToLocalAnime.await(sAnime.toDomainAnime(LocalAnimeSource.ID))
                    if (created.getAnilistId() != item.mediaId) {
                        val updated = created.withAnilistId(item.mediaId)
                        try {
                            updateAnime?.await(AnimeUpdate(id = created.id, memo = updated.memo))
                        } catch (e: Exception) {
                            logcat(LogPriority.ERROR, e) {
                                "Failed to persist AniList ID for schedule item ${created.id}"
                            }
                        }
                        updated
                    } else {
                        created
                    }
                }
                currentCoroutineContext().ensureActive()
                ytieEngine?.recordSemanticInteraction(
                    screen = tachiyomi.domain.ytie.model.YtieScreenContext.SCHEDULE,
                    action = "anime_opened",
                    anime = localAnime,
                )
                navigator.push(AnimeScreen(localAnime.id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to resolve anime for schedule: ${item.title}" }
            }
        }
    }

    companion object {
        internal const val MAX_CACHE_ENTRIES = 21
    }
}

internal fun AnilistAiringEpisode.toScheduleEpisodeItem(
    nowEpoch: Long,
    zoneId: ZoneId,
    timeFormatter: DateTimeFormatter,
): ScheduleEpisodeItem {
    val zonedDateTime = Instant.ofEpochSecond(airingAtEpoch).atZone(zoneId)
    val formattedTime = zonedDateTime.format(timeFormatter)

    val secondsUntil = airingAtEpoch - nowEpoch
    val countdownText = when {
        secondsUntil <= 0 -> "Aired"
        secondsUntil < 3600 -> "in ${secondsUntil / 60}m"
        secondsUntil < 86400 -> "in ${secondsUntil / 3600}h ${(secondsUntil % 3600) / 60}m"
        else -> "in ${secondsUntil / 86400}d"
    }

    val score = media.averageScore?.let { "$it%" }
    val isPremiere = episode == 1 || media.status == SAnime.UPCOMING

    return ScheduleEpisodeItem(
        id = id,
        mediaId = media.id,
        title = media.preferredTitle,
        coverUrl = media.coverImageUrl,
        episode = episode,
        airingAtEpoch = airingAtEpoch,
        formattedTime = formattedTime,
        countdownText = countdownText,
        genres = media.genres,
        score = score,
        isPremiere = isPremiere,
    )
}
