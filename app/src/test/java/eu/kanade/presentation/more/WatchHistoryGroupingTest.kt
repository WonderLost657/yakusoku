package eu.kanade.presentation.more

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.domain.entries.anime.model.AnimeCover
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.ytie.model.PlaybackSessionRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

private fun episode(id: Long, number: Double, name: String) = Episode(
    id = id,
    animeId = 1L,
    seen = false,
    bookmark = false,
    fillermark = false,
    lastSecondSeen = 0L,
    totalSeconds = 0L,
    dateFetch = 0L,
    sourceOrder = 0L,
    url = "url-$id",
    name = name,
    dateUpload = 0L,
    episodeNumber = number,
    scanlator = null,
    summary = null,
    previewUrl = null,
    lastModifiedAt = 0L,
    version = 0L,
    memo = JsonObject(emptyMap()),
)

class WatchHistoryGroupingTest {

    private val zone = ZoneId.of("UTC")
    private val now = 1_800_000_000_000L
    private val day = 24L * 60L * 60L * 1000L

    private fun session(
        id: String,
        animeKey: String? = "local_anime:1",
        localAnimeId: Long? = 1L,
        episodeKey: String = "ep-1",
        localEpisodeId: Long? = 10L,
        startedAt: Long = now - day,
        activeMs: Long = 60_000L,
        mediaMs: Long = 90_000L,
        completion: String = "COMPLETED",
    ) = PlaybackSessionRecord(
        playbackSessionId = id,
        appSessionId = "app-1",
        canonicalAnimeKey = animeKey,
        localAnimeId = localAnimeId,
        anilistId = null,
        episodeKey = episodeKey,
        localEpisodeId = localEpisodeId,
        sourceId = 1L,
        editionKey = "default",
        startedAtUtcMs = startedAt,
        endedAtUtcMs = startedAt + 120_000L,
        startedMonotonicMs = 1_000L,
        endedMonotonicMs = 121_000L,
        initialPositionMs = 0L,
        finalPositionMs = 90_000L,
        episodeDurationMs = 120_000L,
        activeWatchMs = activeMs,
        mediaConsumedMs = mediaMs,
        pausedMs = 0L,
        bufferingMs = 0L,
        pipMs = 0L,
        wallClockMs = 120_000L,
        completionState = completion,
    )

    private fun legacyRow(
        id: Long,
        animeId: Long,
        episodeId: Long,
        title: String,
        episodeNumber: Double = 1.0,
        seenAt: Long = now - day,
    ) = AnimeHistoryWithRelations(
        id = id,
        episodeId = episodeId,
        animeId = animeId,
        title = title,
        episodeNumber = episodeNumber,
        seenAt = Date(seenAt),
        coverData = AnimeCover(animeId, 1L, false, null, 0L),
    )

    private fun records(
        sessions: List<PlaybackSessionRecord> = emptyList(),
        legacy: List<AnimeHistoryWithRelations> = emptyList(),
        titles: Map<Long, String> = mapOf(1L to "Frieren"),
        episodes: Map<Long, Episode> = emptyMap(),
    ) = toHistoryRecords(
        sessions = sessions,
        legacy = legacy,
        animeTitles = titles,
        covers = emptyMap(),
        episodes = episodes,
    )

    @Test
    fun `sessions and legacy rows group under the same anime identity`() {
        val groups = groupHistory(
            records = records(
                sessions = listOf(session("s1")),
                legacy = listOf(legacyRow(1, animeId = 1L, episodeId = 99L, title = "Frieren")),
            ),
            search = "",
            filter = HistoryFilter.ALL,
            range = HistoryDateRange.ALL,
            nowMs = now,
            ascending = false,
            zoneId = zone,
        )

        assertEquals(1, groups.size)
        assertEquals("local_anime:1", groups.single().key)
        assertEquals("Frieren", groups.single().title)
        assertTrue(groups.single().hasYtie)
        assertTrue(groups.single().hasLegacy)
    }

    @Test
    fun `legacy row for an episode already covered by a loaded session is dropped`() {
        val result = records(
            sessions = listOf(session("s1", localEpisodeId = 10L)),
            legacy = listOf(legacyRow(1, animeId = 1L, episodeId = 10L, title = "Frieren")),
        )

        assertEquals(1, result.size)
        assertTrue(result.single().session != null)
        assertNull(result.single().legacy)
    }

    @Test
    fun `legacy rows have no fabricated durations`() {
        val result = records(legacy = listOf(legacyRow(1, animeId = 1L, episodeId = 10L, title = "Frieren")))

        assertEquals(0L, result.single().activeMs)
        assertEquals(0L, result.single().mediaMs)
        assertEquals(HistoryCompletion.LEGACY, result.single().completion)
    }

    @Test
    fun `anime totals only count recorded session durations`() {
        val groups = groupHistory(
            records = records(
                sessions = listOf(session("s1", activeMs = 60_000L, mediaMs = 90_000L)),
                legacy = listOf(legacyRow(1, animeId = 1L, episodeId = 99L, title = "Frieren")),
            ),
            search = "",
            filter = HistoryFilter.ALL,
            range = HistoryDateRange.ALL,
            nowMs = now,
            ascending = false,
            zoneId = zone,
        )

        assertEquals(60_000L, groups.single().totalActiveMs)
        assertEquals(90_000L, groups.single().totalMediaMs)
        assertEquals(1, groups.single().sessionCount)
    }

    @Test
    fun `search matches anime title, episode title and episode number`() {
        val base = records(
            sessions = listOf(session("s1")),
            episodes = mapOf(10L to episode(10L, number = 3.0, name = "The Journey")),
        )

        assertTrue(matches(base, "frieren"))
        assertTrue(matches(base, "the journey"))
        assertTrue(matches(base, "ep 3"))
        assertFalse(matches(base, "one piece"))
    }

    @Test
    fun `date range excludes records older than the cutoff`() {
        val old = session("old", startedAt = now - 40 * day)
        val recent = session("recent", startedAt = now - day)
        val base = records(sessions = listOf(old, recent))

        val week = groupHistory(base, "", HistoryFilter.ALL, HistoryDateRange.WEEK, now, false, zone)
        assertEquals(1, week.size)
        assertEquals(1, week.single().sessionCount)

        val all = groupHistory(base, "", HistoryFilter.ALL, HistoryDateRange.ALL, now, false, zone)
        assertEquals(2, all.single().sessionCount)
    }

    @Test
    fun `completed and rewatch filters use real session state`() {
        val partial = session("p1", episodeKey = "ep-2", localEpisodeId = 11L, completion = "IN_PROGRESS")
        val completed = session("c1", episodeKey = "ep-1", localEpisodeId = 10L, completion = "COMPLETED")
        val rewatch =
            session("c2", episodeKey = "ep-1", localEpisodeId = 10L, completion = "COMPLETED", startedAt = now)
        val base = records(sessions = listOf(partial, completed, rewatch))

        val completedGroups = groupHistory(base, "", HistoryFilter.COMPLETED, HistoryDateRange.ALL, now, false, zone)
        assertTrue(
            completedGroups.single().episodes.any { ep ->
                ep.records.any { it.completion == HistoryCompletion.COMPLETED }
            },
        )

        val rewatchGroups = groupHistory(base, "", HistoryFilter.REWATCH, HistoryDateRange.ALL, now, false, zone)
        assertTrue(rewatchGroups.single().episodes.any { it.records.size > 1 })

        val unfinished = groupHistory(base, "", HistoryFilter.UNFINISHED, HistoryDateRange.ALL, now, false, zone)
        assertTrue(
            unfinished.single().episodes.any { ep ->
                ep.records.any {
                    it.completion ==
                        HistoryCompletion.IN_PROGRESS
                }
            },
        )
    }

    @Test
    fun `group ordering follows newest or oldest sort`() {
        val olderAnime = session("s1", animeKey = "local_anime:1", localAnimeId = 1L, startedAt = now - 5 * day)
        val newerAnime = session("s2", animeKey = "local_anime:2", localAnimeId = 2L, startedAt = now - day)
        val base = records(
            sessions = listOf(olderAnime, newerAnime),
            titles = mapOf(1L to "Frieren", 2L to "Dandadan"),
        )

        val newestFirst = groupHistory(base, "", HistoryFilter.ALL, HistoryDateRange.ALL, now, false, zone)
        assertEquals(listOf("Dandadan", "Frieren"), newestFirst.map { it.title })

        val oldestFirst = groupHistory(base, "", HistoryFilter.ALL, HistoryDateRange.ALL, now, true, zone)
        assertEquals(listOf("Frieren", "Dandadan"), oldestFirst.map { it.title })
    }

    @Test
    fun `records for the same episode collapse into one episode group, newest first`() {
        val base = records(
            sessions = listOf(
                session("older", startedAt = now - 3 * day),
                session("newer", startedAt = now - day),
            ),
        )
        val episodes = groupHistory(
            base,
            "",
            HistoryFilter.ALL,
            HistoryDateRange.ALL,
            now,
            false,
            zone,
        ).single().episodes
        assertEquals(1, episodes.size)
        assertEquals(listOf("newer", "older"), episodes.single().records.map { it.session?.playbackSessionId })
    }

    @Test
    fun `episode groups are ordered by episode number`() {
        val base = records(
            sessions = listOf(
                session("s2", episodeKey = "ep-2", localEpisodeId = 11L),
                session("s1", episodeKey = "ep-1", localEpisodeId = 10L),
            ),
            episodes = mapOf(
                10L to episode(10L, number = 1.0, name = "First"),
                11L to episode(11L, number = 2.0, name = "Second"),
            ),
        )
        val episodes = groupHistory(base, "", HistoryFilter.ALL, HistoryDateRange.ALL, now, false, zone)
            .single()
            .episodes
            .map { it.episodeNumber }
        assertEquals(listOf(1.0, 2.0), episodes)
    }

    @Test
    fun `history date separators distinguish today yesterday older and unknown`() {
        val today = LocalDate.of(2026, 12, 13)
        val todayMs = today.atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L
        val yesterdayMs = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 3_600_000L
        val olderMs = Instant.parse("2026-12-01T10:00:00Z").toEpochMilli()

        assertEquals("Today", historyDateLabel(todayMs, today, zone))
        assertEquals("Yesterday", historyDateLabel(yesterdayMs, today, zone))
        assertEquals("Dec 1, 2026", historyDateLabel(olderMs, today, zone))
        assertEquals("Unknown date", historyDateLabel(0L, today, zone))
    }

    private fun matches(records: List<HistoryRecord>, query: String): Boolean {
        return groupHistory(records, query, HistoryFilter.ALL, HistoryDateRange.ALL, now, false, zone).isNotEmpty()
    }
}
