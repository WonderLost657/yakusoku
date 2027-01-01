package eu.kanade.tachiyomi.ui.stats

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerMediaType
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Date

class YakusokuWrappedCalculatorTest {

    private val utc = ZoneOffset.UTC

    private fun epochMs(year: Int, month: Int, day: Int, hour: Int = 20, minute: Int = 0): Long =
        LocalDateTime.of(year, month, day, hour, minute).toInstant(utc).toEpochMilli()

    private fun animeEntry(
        id: Long,
        title: String,
        seen: Long,
        total: Long,
        favorite: Boolean = false,
        status: Long = SAnime.COMPLETED.toLong(),
        genres: List<String> = emptyList(),
        author: String? = null,
        artist: String? = null,
        anilistId: Int? = null,
    ): LibraryAnime {
        val memo = if (anilistId != null) {
            JsonObject(mapOf("anilistId" to kotlinx.serialization.json.JsonPrimitive(anilistId)))
        } else {
            JsonObject(emptyMap())
        }
        val anime = Anime.create().copy(
            id = id,
            title = title,
            favorite = favorite,
            status = status,
            genre = genres,
            author = author,
            artist = artist,
            memo = memo,
        )
        return LibraryAnime(
            anime = anime,
            category = 0L,
            totalCount = total,
            seenCount = seen,
            bookmarkCount = 0L,
            fillermarkCount = 0L,
            latestUpload = 0L,
            episodeFetchedAt = 0L,
            lastSeen = 0L,
        )
    }

    private fun mangaEntry(
        id: Long,
        title: String,
        read: Long,
        total: Long,
        favorite: Boolean = false,
        status: Long = SManga.COMPLETED.toLong(),
        genres: List<String> = emptyList(),
        author: String? = null,
        artist: String? = null,
    ): LibraryManga {
        val manga = Manga.create().copy(
            id = id,
            title = title,
            favorite = favorite,
            status = status,
            genre = genres,
            author = author,
            artist = artist,
        )
        return LibraryManga(
            manga = manga,
            category = 0L,
            totalChapters = total,
            readCount = read,
            bookmarkCount = 0L,
            latestUpload = 0L,
            chapterFetchedAt = 0L,
            lastRead = 0L,
        )
    }

    private fun animeHistory(animeId: Long, title: String, seenAtMs: Long) = AnimeHistoryWithRelations(
        id = seenAtMs,
        episodeId = seenAtMs,
        animeId = animeId,
        title = title,
        episodeNumber = 1.0,
        seenAt = Date(seenAtMs),
        coverData = tachiyomi.domain.entries.anime.model.AnimeCover(
            animeId = animeId,
            sourceId = 1L,
            isAnimeFavorite = false,
            url = null,
            lastModified = 0L,
        ),
    )

    private fun mangaHistory(mangaId: Long, title: String, readAtMs: Long, readDurationMs: Long = 0L) =
        MangaHistoryWithRelations(
            id = readAtMs,
            chapterId = readAtMs,
            mangaId = mangaId,
            title = title,
            chapterNumber = 1.0,
            readAt = Date(readAtMs),
            readDuration = readDurationMs,
            coverData = tachiyomi.domain.entries.manga.model.MangaCover(
                mangaId = mangaId,
                sourceId = 1L,
                isMangaFavorite = false,
                url = null,
                lastModified = 0L,
            ),
        )

    @Test
    fun `cold start empty library returns safe defaults and New Explorer persona`() {
        val result = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                profileName = "   ",
                zoneId = utc,
                today = LocalDate.of(2027, 1, 1),
            ),
        )

        assertTrue(result.isColdStart)
        assertNull(result.profileName)
        assertEquals("New Explorer", result.personaTitle)
        assertEquals(0L, result.animeWatchMinutes)
        assertEquals(0L, result.mangaReadMinutes)
        assertEquals(50, result.animePercent)
        assertEquals(50, result.mangaPercent)
        assertEquals(100, result.animePercent + result.mangaPercent)
        assertNull(result.peakWindow)
        assertEquals(0, result.longestStreakDays)
        assertEquals(0, result.currentStreakDays)
        assertEquals(0, result.completionRatePercent)
        assertTrue(result.eraAffinity.isEmpty)
        assertNull(result.topCreator)
        assertTrue(result.signatureTitles.isEmpty())
    }

    @Test
    fun `era bucketing classifies years weights completed higher than dropped and detects dominant or balanced`() {
        assertEquals(EraBucket.CLASSIC, EraBucket.fromYear(1998))
        assertEquals(EraBucket.CLASSIC, EraBucket.fromYear(1999))
        assertEquals(EraBucket.ERA_2000S, EraBucket.fromYear(2000))
        assertEquals(EraBucket.ERA_2000S, EraBucket.fromYear(2009))
        assertEquals(EraBucket.ERA_2010S, EraBucket.fromYear(2010))
        assertEquals(EraBucket.ERA_2010S, EraBucket.fromYear(2019))
        assertEquals(EraBucket.MODERN, EraBucket.fromYear(2020))
        assertEquals(EraBucket.MODERN, EraBucket.fromYear(2026))
        assertNull(EraBucket.fromYear(null))
        assertNull(EraBucket.fromYear(1800))

        // Dominant 2010s weighted higher (completed + favorited) vs dropped modern title
        val dominant = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                libraryAnime = listOf(
                    animeEntry(1, "Steins;Gate", 24, 24, favorite = true),
                    animeEntry(2, "New Drop", 1, 12, status = SAnime.ONGOING.toLong()),
                ),
                animeYearByLocalId = mapOf(1L to 2011, 2L to 2024),
                dislikedAnimeIds = setOf(2L),
                zoneId = utc,
            ),
        )
        assertEquals(EraBucket.ERA_2010S, dominant.eraAffinity.dominantEra)
        assertTrue(dominant.eraAffinity.label.startsWith("2010s Enthusiast · "))
        assertEquals(4, dominant.eraAffinity.shares.size)

        // Balanced across 4 equal eras (25% each -> none exceeds 40%)
        val balanced = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                libraryAnime = listOf(
                    animeEntry(1, "Cowboy Bebop", 26, 26),
                    animeEntry(2, "Monster", 74, 74),
                    animeEntry(3, "Attack on Titan", 25, 25),
                    animeEntry(4, "Frieren", 28, 28),
                ),
                animeYearByLocalId = mapOf(1L to 1998, 2L to 2004, 3L to 2013, 4L to 2023),
                zoneId = utc,
            ),
        )
        assertNull(balanced.eraAffinity.dominantEra)
        assertEquals("Balanced Across Eras", balanced.eraAffinity.label)
    }

    @Test
    fun `watch and reading minutes prefer recorded durations without double counting fallbacks`() {
        val result = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                libraryAnime = listOf(
                    animeEntry(1, "Recorded Anime", seen = 10, total = 12), // 100 recorded min (must NOT add 240)
                    animeEntry(2, "Fallback Anime", seen = 5, total = 12), // 5 * 24 = 120 fallback min
                ),
                recordedAnimeWatchMsByAnimeId = mapOf(
                    1L to 100L * 60_000L,
                    99L to 20L * 60_000L, // history-only recorded watch
                ),
                libraryManga = listOf(
                    mangaEntry(10, "Recorded Manga", read = 20, total = 20), // 30 recorded min
                    mangaEntry(11, "Fallback Manga", read = 10, total = 50), // 10 * 6 = 60 fallback min
                ),
                recordedMangaReadMsByMangaId = mapOf(10L to 30L * 60_000L),
                zoneId = utc,
            ),
        )

        assertEquals(240L, result.animeWatchMinutes)
        assertTrue(result.animeWatchMinutesEstimated)
        assertEquals(90L, result.mangaReadMinutes)
        assertTrue(result.mangaReadMinutesEstimated)
        assertEquals(73, result.animePercent)
        assertEquals(27, result.mangaPercent)
        assertEquals(100, result.animePercent + result.mangaPercent)
        assertEquals(15, result.episodesWatched)
        assertEquals(30, result.chaptersRead)
        assertEquals(25, result.completionRatePercent) // 1 of 4 started entries completed
    }

    @Test
    fun `exact recorded totals suppress fallback estimation flag`() {
        val result = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                libraryAnime = listOf(animeEntry(1, "Full", seen = 12, total = 12)),
                recordedAnimeWatchMsByAnimeId = mapOf(1L to 288L * 60_000L),
                libraryManga = listOf(mangaEntry(2, "Full Manga", read = 10, total = 10)),
                recordedMangaReadMsByMangaId = mapOf(2L to 60L * 60_000L),
                zoneId = utc,
            ),
        )

        assertEquals(288L, result.animeWatchMinutes)
        assertFalse(result.animeWatchMinutesEstimated)
        assertEquals(60L, result.mangaReadMinutes)
        assertFalse(result.mangaReadMinutesEstimated)
    }

    @Test
    fun `peak hour windows map correctly and consecutive day streaks compute longest and current`() {
        assertEquals(PeakWindow.MIDNIGHT_OWL, PeakWindow.fromHour(0))
        assertEquals(PeakWindow.MIDNIGHT_OWL, PeakWindow.fromHour(4))
        assertEquals(PeakWindow.EARLY_BIRD, PeakWindow.fromHour(5))
        assertEquals(PeakWindow.EARLY_BIRD, PeakWindow.fromHour(11))
        assertEquals(PeakWindow.AFTERNOON_DRIFTER, PeakWindow.fromHour(12))
        assertEquals(PeakWindow.AFTERNOON_DRIFTER, PeakWindow.fromHour(17))
        assertEquals(PeakWindow.PRIME_TIME_BINGER, PeakWindow.fromHour(18))
        assertEquals(PeakWindow.PRIME_TIME_BINGER, PeakWindow.fromHour(23))

        val today = LocalDate.of(2027, 1, 10)
        val result = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                libraryAnime = listOf(animeEntry(1, "Late Show", seen = 6, total = 12)),
                animeHistory = listOf(
                    animeHistory(1, "Late Show", epochMs(2027, 1, 1, hour = 1)),
                    animeHistory(1, "Late Show", epochMs(2027, 1, 2, hour = 2)),
                    animeHistory(1, "Late Show", epochMs(2027, 1, 3, hour = 3)),
                    animeHistory(1, "Late Show", epochMs(2027, 1, 4, hour = 1)),
                    animeHistory(1, "Late Show", epochMs(2027, 1, 8, hour = 2)),
                ),
                mangaHistory = listOf(
                    mangaHistory(2, "Night Manga", epochMs(2027, 1, 9, hour = 1), readDurationMs = 15L * 60_000L),
                ),
                zoneId = utc,
                today = today,
            ),
        )

        assertEquals(PeakWindow.MIDNIGHT_OWL, result.peakWindow)
        assertEquals("Midnight Owl", result.peakWindowLabel)
        assertEquals(4, result.longestStreakDays)
        assertEquals(2, result.currentStreakDays) // Jan 8 & Jan 9, with today Jan 10
    }

    @Test
    fun `deterministic persona creator format origins and top 5 signature titles work across anime and manga`() {
        val result = YakusokuWrappedCalculator.calculate(
            WrappedInput(
                profileName = "Bhaswat",
                libraryAnime = listOf(
                    animeEntry(
                        1,
                        "Monster",
                        74,
                        74,
                        favorite = true,
                        genres = listOf("Seinen", "Mystery"),
                        author = "Naoki Urasawa",
                    ),
                    animeEntry(2, "Texhnolyze", 22, 22, favorite = true, genres = listOf("Seinen", "Sci-Fi")),
                ),
                libraryManga = listOf(
                    mangaEntry(
                        10,
                        "20th Century Boys",
                        249,
                        249,
                        favorite = true,
                        genres = listOf("Seinen", "Mystery"),
                        author = "Naoki Urasawa",
                    ),
                    mangaEntry(
                        11,
                        "Solo Leveling",
                        50,
                        200,
                        status = SManga.ONGOING.toLong(),
                        genres = listOf("Manhwa"),
                    ),
                    mangaEntry(
                        12,
                        "Vagabond",
                        100,
                        327,
                        favorite = true,
                        status = SManga.ONGOING.toLong(),
                        genres = listOf("Seinen"),
                    ),
                    mangaEntry(
                        13,
                        "Pluto",
                        65,
                        65,
                        favorite = true,
                        author = "Naoki Urasawa",
                        artist = "Naoki Urasawa",
                    ),
                ),
                trackerAnimeEntries = listOf(
                    TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = TrackerMediaType.ANIME,
                        remoteId = 19L,
                        anilistId = 19L,
                        title = "Monster",
                        status = TrackerTasteStatus.COMPLETED,
                        format = "TV",
                        releaseYear = 2004,
                    ),
                    TrackerTasteEntry(
                        trackerId = 2L,
                        trackerName = "AniList",
                        mediaType = TrackerMediaType.ANIME,
                        remoteId = 26L,
                        anilistId = 26L,
                        title = "Texhnolyze",
                        status = TrackerTasteStatus.COMPLETED,
                        format = "TV",
                        releaseYear = 2003,
                    ),
                ),
                animeHistory = listOf(
                    animeHistory(1, "Monster", epochMs(2027, 1, 1, hour = 1)),
                    animeHistory(1, "Monster", epochMs(2027, 1, 2, hour = 2)),
                ),
                zoneId = utc,
                today = LocalDate.of(2027, 1, 2),
            ),
        )

        assertEquals("Naoki Urasawa", result.topCreator)
        assertEquals(EraBucket.ERA_2000S, result.eraAffinity.dominantEra)
        assertTrue(result.preferredFormats.contains("TV"))
        assertTrue(result.preferredFormats.contains("Manga"))
        assertTrue(result.preferredFormats.contains("Manhwa"))
        assertEquals(5, result.signatureTitles.size)
        val wordCount = result.personaTitle.split(Regex("\\s+")).size
        assertTrue("Expected 2-4 words, got '${result.personaTitle}'", wordCount in 2..4)
        assertTrue(result.personaTitle.contains("2000s"))
        assertTrue(result.personaTitle.contains("Seinen"))
    }
}
