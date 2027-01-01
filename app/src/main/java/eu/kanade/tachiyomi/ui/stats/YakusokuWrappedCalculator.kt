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

package eu.kanade.tachiyomi.ui.stats

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteEntry
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteStatus
import eu.kanade.tachiyomi.source.model.SManga
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.domain.library.anime.LibraryAnime
import tachiyomi.domain.library.manga.LibraryManga
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

enum class EraBucket(
    val shortLabel: String,
    val displayLabel: String,
    val personaWord: String,
) {
    CLASSIC("≤1999", "Classic", "Classic"),
    ERA_2000S("2000s", "2000s", "2000s"),
    ERA_2010S("2010s", "2010s", "2010s"),
    MODERN("2020+", "Modern", "Modern"),
    ;

    companion object {
        fun fromYear(year: Int?): EraBucket? {
            if (year == null || year !in 1900..2100) return null
            return when {
                year <= 1999 -> CLASSIC
                year <= 2009 -> ERA_2000S
                year <= 2019 -> ERA_2010S
                else -> MODERN
            }
        }
    }
}

enum class PeakWindow(
    val displayLabel: String,
    val personaWord: String,
) {
    MIDNIGHT_OWL("Midnight Owl", "Midnight"),
    EARLY_BIRD("Early Bird", "Morning"),
    AFTERNOON_DRIFTER("Afternoon Drifter", "Afternoon"),
    PRIME_TIME_BINGER("Prime-Time Binger", "Prime-Time"),
    ;

    companion object {
        fun fromHour(hour: Int): PeakWindow = when (hour.coerceIn(0, 23)) {
            in 0..4 -> MIDNIGHT_OWL
            in 5..11 -> EARLY_BIRD
            in 12..17 -> AFTERNOON_DRIFTER
            else -> PRIME_TIME_BINGER
        }
    }
}

enum class WrappedCardStyle(
    val fileKey: String,
    val title: String,
    val subtitle: String,
) {
    IDENTITY("identity", "Identity & Time", "Persona, watch time & rhythm"),
    TASTE_DNA("taste_dna", "Taste DNA", "Genres, eras & preferred formats"),
    HALL_OF_FAME("hall_of_fame", "Hall of Fame", "Signature titles & top creator"),
}

data class EraAffinity(
    val shares: Map<EraBucket, Float> = emptyMap(),
    val dominantEra: EraBucket? = null,
    val dominantPercent: Int = 0,
    val label: String = "Balanced Across Eras",
) {
    val isEmpty: Boolean
        get() = shares.isEmpty() || shares.values.all { it <= 0f }
}

data class WrappedInput(
    val profileName: String? = null,
    val libraryAnime: List<LibraryAnime> = emptyList(),
    val libraryManga: List<LibraryManga> = emptyList(),
    val animeHistory: List<AnimeHistoryWithRelations> = emptyList(),
    val mangaHistory: List<MangaHistoryWithRelations> = emptyList(),
    val genreWeights: Map<String, Double> = emptyMap(),
    val trackerAnimeEntries: List<TrackerTasteEntry> = emptyList(),
    val trackerMangaEntries: List<TrackerTasteEntry> = emptyList(),
    val animeYearByLocalId: Map<Long, Int> = emptyMap(),
    val animeYearByAnilistId: Map<Long, Int> = emptyMap(),
    val animeFormatByLocalId: Map<Long, String> = emptyMap(),
    val animeFormatByAnilistId: Map<Long, String> = emptyMap(),
    val recordedAnimeWatchMsByAnimeId: Map<Long, Long> = emptyMap(),
    val recordedAnimeWatchMsTotal: Long = 0L,
    val recordedMangaReadMsByMangaId: Map<Long, Long> = emptyMap(),
    val recordedMangaReadMsTotal: Long = 0L,
    val likedAnimeIds: Set<Long> = emptySet(),
    val dislikedAnimeIds: Set<Long> = emptySet(),
    val likedMangaIds: Set<Long> = emptySet(),
    val dislikedMangaIds: Set<Long> = emptySet(),
    val zoneId: ZoneId = ZoneId.systemDefault(),
    val today: LocalDate = LocalDate.now(zoneId),
)

data class YakusokuWrappedData(
    val profileName: String? = null,
    val personaTitle: String = "New Explorer",
    val animeCompleted: Int = 0,
    val episodesWatched: Int = 0,
    val animeWatchMinutes: Long = 0L,
    val animeWatchMinutesEstimated: Boolean = false,
    val mangaCompleted: Int = 0,
    val chaptersRead: Int = 0,
    val mangaReadMinutes: Long = 0L,
    val mangaReadMinutesEstimated: Boolean = false,
    val animePercent: Int = 50,
    val mangaPercent: Int = 50,
    val peakWindow: PeakWindow? = null,
    val peakWindowLabel: String = "No Rhythm Yet",
    val longestStreakDays: Int = 0,
    val currentStreakDays: Int = 0,
    val completionRatePercent: Int = 0,
    val eraAffinity: EraAffinity = EraAffinity(label = "Exploring Eras"),
    val topGenres: List<Pair<String, Float>> = emptyList(),
    val preferredFormats: List<String> = emptyList(),
    val topCreator: String? = null,
    val signatureTitles: List<String> = emptyList(),
) {
    val isColdStart: Boolean
        get() = animeCompleted == 0 &&
            episodesWatched == 0 &&
            animeWatchMinutes == 0L &&
            mangaCompleted == 0 &&
            chaptersRead == 0 &&
            mangaReadMinutes == 0L &&
            topGenres.isEmpty() &&
            signatureTitles.isEmpty()

    fun toTasteCardData(): TasteCardData = TasteCardData(
        profileName = profileName,
        animeCompleted = animeCompleted,
        episodesWatched = episodesWatched,
        mangaCompleted = mangaCompleted,
        chaptersRead = chaptersRead,
        topGenres = topGenres,
        signatureTitles = signatureTitles.take(3),
    )
}

/**
 * Pure, JVM-testable analytics builder for Yakusoku Wrapped and expanded local YTIE signals.
 * Zero network calls, zero database writes, zero schema migrations.
 */
object YakusokuWrappedCalculator {

    const val FALLBACK_MINUTES_PER_EPISODE = 24L
    const val FALLBACK_MINUTES_PER_CHAPTER = 6L
    private const val MS_PER_MINUTE = 60_000L
    private const val DOMINANT_ERA_THRESHOLD = 0.40f
    private val NON_ALNUM = Regex("[^a-z0-9]")

    fun calculate(input: WrappedInput): YakusokuWrappedData {
        val uniqueAnime = input.libraryAnime.distinctBy { it.id }
        val uniqueManga = input.libraryManga.distinctBy { it.id }

        val animeCompleted = uniqueAnime.count(::isAnimeCompleted)
        val mangaCompleted = uniqueManga.count(::isMangaCompleted)
        val episodesWatched = uniqueAnime.sumOf { it.seenCount.coerceAtLeast(0L) }.toInt()
        val chaptersRead = uniqueManga.sumOf { it.readCount.coerceAtLeast(0L) }.toInt()

        val (animeWatchMinutes, animeWatchEstimated) = computeAnimeWatchMinutes(
            uniqueAnime = uniqueAnime,
            episodesWatched = episodesWatched,
            recordedByAnimeId = input.recordedAnimeWatchMsByAnimeId,
            recordedTotalMs = input.recordedAnimeWatchMsTotal,
        )
        val (mangaReadMinutes, mangaReadEstimated) = computeMangaReadMinutes(
            uniqueManga = uniqueManga,
            chaptersRead = chaptersRead,
            recordedByMangaId = input.recordedMangaReadMsByMangaId,
            recordedTotalMs = input.recordedMangaReadMsTotal,
        )

        val (animePercent, mangaPercent) = computeBalance(animeWatchMinutes, mangaReadMinutes)

        val completionRatePercent = computeCompletionRate(uniqueAnime, uniqueManga)

        val allTimestampsMs = buildList {
            input.animeHistory.forEach { h ->
                h.seenAt?.time?.takeIf { it > 0L }?.let(::add)
            }
            input.mangaHistory.forEach { h ->
                h.readAt?.time?.takeIf { it > 0L }?.let(::add)
            }
        }
        val peakWindow = computePeakWindow(allTimestampsMs, input.zoneId)
        val (longestStreak, currentStreak) = computeStreaks(allTimestampsMs, input.zoneId, input.today)

        val eraWeights = computeEraWeights(input, uniqueAnime, uniqueManga)
        val eraAffinity = computeEraAffinity(eraWeights)

        val mergedGenreWeights = LinkedHashMap<String, Double>()
        input.genreWeights.forEach { (genre, weight) ->
            val key = genre.trim()
            if (key.isNotEmpty() && weight > 0.0 && weight.isFinite()) {
                mergedGenreWeights[key] = (mergedGenreWeights[key] ?: 0.0) + weight
            }
        }
        if (mergedGenreWeights.isEmpty()) {
            uniqueAnime.forEach { entry ->
                val boost = if (entry.seenCount > 0L) 1.5 else 0.75
                entry.anime.genre.orEmpty().forEach { g ->
                    val key = g.trim()
                    if (key.isNotEmpty()) mergedGenreWeights[key] = (mergedGenreWeights[key] ?: 0.0) + boost
                }
            }
            uniqueManga.forEach { entry ->
                val boost = if (entry.readCount > 0L) 1.5 else 0.75
                entry.manga.genre.orEmpty().forEach { g ->
                    val key = g.trim()
                    if (key.isNotEmpty()) mergedGenreWeights[key] = (mergedGenreWeights[key] ?: 0.0) + boost
                }
            }
        }
        val topGenres = TasteCardData.normalizeTopGenres(mergedGenreWeights, limit = 5)

        val preferredFormats = computePreferredFormats(input, uniqueAnime, uniqueManga)
        val topCreator = computeTopCreator(input, uniqueAnime, uniqueManga)
        val signatureTitles = computeSignatureTitles(uniqueAnime, uniqueManga)

        val isColdStart = animeCompleted == 0 &&
            episodesWatched == 0 &&
            animeWatchMinutes == 0L &&
            mangaCompleted == 0 &&
            chaptersRead == 0 &&
            mangaReadMinutes == 0L &&
            topGenres.isEmpty() &&
            signatureTitles.isEmpty()

        val personaTitle = if (isColdStart) {
            "New Explorer"
        } else {
            derivePersonaTitle(
                peakWindow = peakWindow,
                dominantEra = eraAffinity.dominantEra,
                topGenre = topGenres.firstOrNull()?.first,
                topFormat = preferredFormats.firstOrNull(),
                animePercent = animePercent,
                mangaPercent = mangaPercent,
            )
        }

        return YakusokuWrappedData(
            profileName = input.profileName?.trim()?.takeIf { it.isNotEmpty() },
            personaTitle = personaTitle,
            animeCompleted = animeCompleted,
            episodesWatched = episodesWatched,
            animeWatchMinutes = animeWatchMinutes,
            animeWatchMinutesEstimated = animeWatchEstimated,
            mangaCompleted = mangaCompleted,
            chaptersRead = chaptersRead,
            mangaReadMinutes = mangaReadMinutes,
            mangaReadMinutesEstimated = mangaReadEstimated,
            animePercent = animePercent,
            mangaPercent = mangaPercent,
            peakWindow = peakWindow,
            peakWindowLabel = peakWindow?.displayLabel ?: "No Rhythm Yet",
            longestStreakDays = longestStreak,
            currentStreakDays = currentStreak,
            completionRatePercent = completionRatePercent,
            eraAffinity = eraAffinity,
            topGenres = topGenres,
            preferredFormats = preferredFormats,
            topCreator = topCreator,
            signatureTitles = signatureTitles,
        )
    }

    fun computeEraWeights(
        input: WrappedInput,
        uniqueAnime: List<LibraryAnime> = input.libraryAnime.distinctBy { it.id },
        uniqueManga: List<LibraryManga> = input.libraryManga.distinctBy { it.id },
    ): Map<EraBucket, Double> {
        val weights = LinkedHashMap<EraBucket, Double>()
        val trackerAnimeByAnilist = input.trackerAnimeEntries
            .filter { it.anilistId != null && it.anilistId > 0L }
            .associateBy { it.anilistId!! }
        val trackerAnimeByTitle = input.trackerAnimeEntries
            .associateBy { normalizeTitle(it.title) }

        val coveredAnimeAnilistIds = HashSet<Long>()
        val coveredAnimeTitles = HashSet<String>()

        for (entry in uniqueAnime) {
            val anilistId = runCatching { entry.anime.getAnilistId()?.toLong() }.getOrNull()?.takeIf { it > 0L }
            val normTitle = normalizeTitle(entry.anime.title)
            if (anilistId != null) coveredAnimeAnilistIds.add(anilistId)
            if (normTitle.isNotEmpty()) coveredAnimeTitles.add(normTitle)

            val matchedTracker = anilistId?.let { trackerAnimeByAnilist[it] } ?: trackerAnimeByTitle[normTitle]
            val year = input.animeYearByLocalId[entry.id]
                ?: anilistId?.let { input.animeYearByAnilistId[it] }
                ?: matchedTracker?.releaseYear
            val bucket = EraBucket.fromYear(year) ?: continue

            val weight = libraryEntryEraWeight(
                isCompleted = isAnimeCompleted(entry),
                isFavorite = entry.anime.favorite,
                isLiked = entry.id in input.likedAnimeIds,
                isDisliked = entry.id in input.dislikedAnimeIds || matchedTracker?.status == TrackerTasteStatus.DROPPED,
                hasStarted = entry.seenCount > 0L,
            )
            weights[bucket] = (weights[bucket] ?: 0.0) + weight
        }

        for (trackerEntry in input.trackerAnimeEntries) {
            val anilistId = trackerEntry.anilistId?.takeIf { it > 0L }
            val normTitle = normalizeTitle(trackerEntry.title)
            if ((anilistId != null && anilistId in coveredAnimeAnilistIds) ||
                (normTitle.isNotEmpty() && normTitle in coveredAnimeTitles)
            ) {
                continue
            }
            val bucket = EraBucket.fromYear(trackerEntry.releaseYear) ?: continue
            weights[bucket] = (weights[bucket] ?: 0.0) + trackerEntryEraWeight(trackerEntry)
        }

        val trackerMangaByTitle = input.trackerMangaEntries.associateBy { normalizeTitle(it.title) }
        val coveredMangaTitles = HashSet<String>()

        for (entry in uniqueManga) {
            val normTitle = normalizeTitle(entry.manga.title)
            if (normTitle.isNotEmpty()) coveredMangaTitles.add(normTitle)
            val matchedTracker = trackerMangaByTitle[normTitle]
            val bucket = EraBucket.fromYear(matchedTracker?.releaseYear) ?: continue
            val weight = libraryEntryEraWeight(
                isCompleted = isMangaCompleted(entry),
                isFavorite = entry.manga.favorite,
                isLiked = entry.id in input.likedMangaIds,
                isDisliked = entry.id in input.dislikedMangaIds || matchedTracker?.status == TrackerTasteStatus.DROPPED,
                hasStarted = entry.readCount > 0L,
            )
            weights[bucket] = (weights[bucket] ?: 0.0) + weight
        }

        for (trackerEntry in input.trackerMangaEntries) {
            val normTitle = normalizeTitle(trackerEntry.title)
            if (normTitle.isNotEmpty() && normTitle in coveredMangaTitles) continue
            val bucket = EraBucket.fromYear(trackerEntry.releaseYear) ?: continue
            weights[bucket] = (weights[bucket] ?: 0.0) + trackerEntryEraWeight(trackerEntry)
        }

        return weights
    }

    fun computeEraAffinity(weights: Map<EraBucket, Double>): EraAffinity {
        val cleaned = weights.filterValues { it > 0.0 && it.isFinite() }
        if (cleaned.isEmpty()) {
            return EraAffinity(
                shares = emptyMap(),
                dominantEra = null,
                dominantPercent = 0,
                label = "Exploring Eras",
            )
        }
        val total = cleaned.values.sum()
        val shares = EraBucket.entries.associateWith { bucket ->
            ((cleaned[bucket] ?: 0.0) / total).toFloat().coerceIn(0f, 1f)
        }
        val topEntry = shares.maxByOrNull { it.value }
        val topShare = topEntry?.value ?: 0f
        val topPercent = (topShare * 100f).roundToInt()
        return if (topEntry != null && topShare > DOMINANT_ERA_THRESHOLD) {
            EraAffinity(
                shares = shares,
                dominantEra = topEntry.key,
                dominantPercent = topPercent,
                label = "${topEntry.key.displayLabel} Enthusiast · $topPercent%",
            )
        } else {
            EraAffinity(
                shares = shares,
                dominantEra = null,
                dominantPercent = topPercent,
                label = "Balanced Across Eras",
            )
        }
    }

    fun computeAnimeWatchMinutes(
        uniqueAnime: List<LibraryAnime>,
        episodesWatched: Int,
        recordedByAnimeId: Map<Long, Long>,
        recordedTotalMs: Long,
    ): Pair<Long, Boolean> {
        val positiveByAnime = recordedByAnimeId.filterValues { it > 0L }
        if (positiveByAnime.isNotEmpty()) {
            var totalMinutes = 0L
            var usedFallback = false
            val seenIds = HashSet<Long>()
            for (entry in uniqueAnime) {
                seenIds.add(entry.id)
                val recordedMs = positiveByAnime[entry.id]
                if (recordedMs != null && recordedMs > 0L) {
                    totalMinutes += recordedMs / MS_PER_MINUTE
                } else if (entry.seenCount > 0L) {
                    totalMinutes += entry.seenCount * FALLBACK_MINUTES_PER_EPISODE
                    usedFallback = true
                }
            }
            for ((animeId, recordedMs) in positiveByAnime) {
                if (animeId !in seenIds) {
                    totalMinutes += recordedMs / MS_PER_MINUTE
                }
            }
            return totalMinutes.coerceAtLeast(0L) to usedFallback
        }
        if (recordedTotalMs > 0L) {
            return (recordedTotalMs / MS_PER_MINUTE) to false
        }
        val safeEpisodes = episodesWatched.coerceAtLeast(0).toLong()
        return (safeEpisodes * FALLBACK_MINUTES_PER_EPISODE) to (safeEpisodes > 0L)
    }

    fun computeMangaReadMinutes(
        uniqueManga: List<LibraryManga>,
        chaptersRead: Int,
        recordedByMangaId: Map<Long, Long>,
        recordedTotalMs: Long,
    ): Pair<Long, Boolean> {
        val positiveByManga = recordedByMangaId.filterValues { it > 0L }
        if (positiveByManga.isNotEmpty()) {
            var totalMinutes = 0L
            var usedFallback = false
            val seenIds = HashSet<Long>()
            for (entry in uniqueManga) {
                seenIds.add(entry.id)
                val recordedMs = positiveByManga[entry.id]
                if (recordedMs != null && recordedMs > 0L) {
                    totalMinutes += recordedMs / MS_PER_MINUTE
                } else if (entry.readCount > 0L) {
                    totalMinutes += entry.readCount * FALLBACK_MINUTES_PER_CHAPTER
                    usedFallback = true
                }
            }
            for ((mangaId, recordedMs) in positiveByManga) {
                if (mangaId !in seenIds) {
                    totalMinutes += recordedMs / MS_PER_MINUTE
                }
            }
            return totalMinutes.coerceAtLeast(0L) to usedFallback
        }
        if (recordedTotalMs > 0L) {
            return (recordedTotalMs / MS_PER_MINUTE) to false
        }
        val safeChapters = chaptersRead.coerceAtLeast(0).toLong()
        return (safeChapters * FALLBACK_MINUTES_PER_CHAPTER) to (safeChapters > 0L)
    }

    fun computeBalance(animeMinutes: Long, mangaMinutes: Long): Pair<Int, Int> {
        val safeAnime = animeMinutes.coerceAtLeast(0L)
        val safeManga = mangaMinutes.coerceAtLeast(0L)
        val total = safeAnime + safeManga
        if (total <= 0L) return 50 to 50
        val animePct = ((safeAnime.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        return animePct to (100 - animePct)
    }

    fun computePeakWindow(timestampsMs: List<Long>, zoneId: ZoneId): PeakWindow? {
        if (timestampsMs.isEmpty()) return null
        val counts = IntArray(PeakWindow.entries.size)
        var validCount = 0
        for (ts in timestampsMs) {
            if (ts <= 0L) continue
            val hour = Instant.ofEpochMilli(ts).atZone(zoneId).hour
            counts[PeakWindow.fromHour(hour).ordinal]++
            validCount++
        }
        if (validCount == 0) return null
        var bestIdx = 0
        for (i in 1 until counts.size) {
            if (counts[i] > counts[bestIdx]) bestIdx = i
        }
        return PeakWindow.entries[bestIdx]
    }

    fun computeStreaks(
        timestampsMs: List<Long>,
        zoneId: ZoneId,
        today: LocalDate,
    ): Pair<Int, Int> {
        val dates = timestampsMs
            .asSequence()
            .filter { it > 0L }
            .map { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            .toSortedSet()
            .toList()
        if (dates.isEmpty()) return 0 to 0

        var longest = 1
        var run = 1
        for (i in 1 until dates.size) {
            if (ChronoUnit.DAYS.between(dates[i - 1], dates[i]) == 1L) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }

        val dateSet = dates.toHashSet()
        val start = when {
            today in dateSet -> today
            today.minusDays(1) in dateSet -> today.minusDays(1)
            else -> return longest to 0
        }
        var current = 0
        var cursor = start
        while (cursor in dateSet) {
            current++
            cursor = cursor.minusDays(1)
        }
        return longest to current
    }

    fun derivePersonaTitle(
        peakWindow: PeakWindow?,
        dominantEra: EraBucket?,
        topGenre: String?,
        topFormat: String?,
        animePercent: Int,
        mangaPercent: Int,
    ): String {
        val isRetroEra = dominantEra == EraBucket.CLASSIC || dominantEra == EraBucket.ERA_2000S
        val noun = when {
            mangaPercent >= 65 && topFormat.equals("Manhwa", ignoreCase = true) -> "Devourer"
            mangaPercent >= 65 -> "Reader"
            animePercent >= 65 && isRetroEra -> "Archivist"
            animePercent >= 65 -> "Binger"
            else -> "Curator"
        }

        val parts = mutableListOf<String>()
        val peakWord = when {
            peakWindow == PeakWindow.MIDNIGHT_OWL && mangaPercent >= 65 -> "Late-Night"
            peakWindow != null -> peakWindow.personaWord
            else -> null
        }
        if (peakWord != null) parts.add(peakWord)
        if (dominantEra != null) parts.add(dominantEra.personaWord)

        val genreWord = if (mangaPercent >= 65 && topFormat.equals("Manhwa", ignoreCase = true)) {
            "Manhwa"
        } else {
            topGenre?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                val tokens = raw.split(Regex("\\s+"))
                if (tokens.size == 1) {
                    raw.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase(Locale.ENGLISH) else ch.toString() }
                } else {
                    tokens.joinToString("-") { tok ->
                        tok.replaceFirstChar { ch ->
                            if (ch.isLowerCase()) ch.titlecase(Locale.ENGLISH) else ch.toString()
                        }
                    }
                }
            }
        }
        if (genreWord != null && parts.size < 3) {
            parts.add(genreWord)
        }
        parts.add(noun)

        if (parts.size < 2) {
            parts.add(0, if (mangaPercent >= 65) "Manga" else "Anime")
        }
        return parts.take(4).joinToString(" ")
    }

    fun formatMinutesSubtext(minutes: Long, estimated: Boolean): String {
        val safe = minutes.coerceAtLeast(0L)
        val hours = safe / 60L
        val days = hours / 24L
        val base = when {
            days >= 1L -> "${StatsCalculator.formatCount(hours.toInt())}h · ${days}d"
            hours >= 1L -> "${StatsCalculator.formatCount(hours.toInt())}h ${safe % 60L}m"
            else -> "${safe}m"
        }
        return if (estimated && safe > 0L) "est. $base" else base
    }

    private fun computeCompletionRate(
        uniqueAnime: List<LibraryAnime>,
        uniqueManga: List<LibraryManga>,
    ): Int {
        val startedAnime = uniqueAnime.filter { it.seenCount > 0L }
        val startedManga = uniqueManga.filter { it.readCount > 0L }
        val totalStarted = startedAnime.size + startedManga.size
        if (totalStarted == 0) return 0
        val completedStarted = startedAnime.count {
            isAnimeCompleted(it) || (it.totalCount > 0L && it.seenCount >= it.totalCount)
        } +
            startedManga.count {
                isMangaCompleted(it) || (it.totalChapters > 0L && it.readCount >= it.totalChapters)
            }
        return ((completedStarted.toDouble() / totalStarted.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    private fun computePreferredFormats(
        input: WrappedInput,
        uniqueAnime: List<LibraryAnime>,
        uniqueManga: List<LibraryManga>,
    ): List<String> {
        val counts = LinkedHashMap<String, Double>()
        fun bump(label: String?, weight: Double = 1.0) {
            val cleaned = label?.trim()?.takeIf { it.isNotEmpty() } ?: return
            counts[cleaned] = (counts[cleaned] ?: 0.0) + weight
        }

        val trackerAnimeByAnilist = input.trackerAnimeEntries
            .filter { it.anilistId != null && it.anilistId > 0L }
            .associateBy { it.anilistId!! }
        val trackerAnimeByTitle = input.trackerAnimeEntries.associateBy { normalizeTitle(it.title) }

        for (entry in uniqueAnime) {
            val anilistId = runCatching { entry.anime.getAnilistId()?.toLong() }.getOrNull()?.takeIf { it > 0L }
            val normTitle = normalizeTitle(entry.anime.title)
            val rawFormat = input.animeFormatByLocalId[entry.id]
                ?: anilistId?.let { input.animeFormatByAnilistId[it] }
                ?: anilistId?.let { trackerAnimeByAnilist[it]?.format }
                ?: trackerAnimeByTitle[normTitle]?.format
            val normalized = normalizeAnimeFormat(rawFormat)
            val weight = if (entry.seenCount > 0L) 1.5 else 0.75
            bump(normalized, weight)
        }

        val trackerMangaByTitle = input.trackerMangaEntries.associateBy { normalizeTitle(it.title) }
        for (entry in uniqueManga) {
            val normTitle = normalizeTitle(entry.manga.title)
            val tracker = trackerMangaByTitle[normTitle]
            val origin = normalizeMangaOrigin(
                countryOfOrigin = tracker?.countryOfOrigin,
                format = tracker?.format,
                genres = entry.manga.genre.orEmpty(),
            )
            val weight = if (entry.readCount > 0L) 1.5 else 0.75
            bump(origin, weight)
        }

        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
            .take(4)
            .map { it.key }
    }

    private fun computeTopCreator(
        input: WrappedInput,
        uniqueAnime: List<LibraryAnime>,
        uniqueManga: List<LibraryManga>,
    ): String? {
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        fun addNames(rawNames: Collection<String?>) {
            val seenForTitle = HashSet<String>()
            for (raw in rawNames) {
                if (raw.isNullOrBlank()) continue
                val parts = raw.split(',', ';', '/')
                for (part in parts) {
                    val trimmed = part.trim()
                    if (trimmed.length < 2) continue
                    val key = trimmed.lowercase(Locale.ENGLISH)
                    if (!seenForTitle.add(key)) continue
                    val existing = counts[key]
                    counts[key] = if (existing == null) trimmed to 1 else existing.first to (existing.second + 1)
                }
            }
        }

        uniqueAnime.forEach { addNames(listOf(it.anime.author, it.anime.artist)) }
        uniqueManga.forEach { addNames(listOf(it.manga.author, it.manga.artist)) }

        if (counts.isEmpty()) {
            input.trackerAnimeEntries.forEach { addNames(it.studiosOrAuthors) }
            input.trackerMangaEntries.forEach { addNames(it.studiosOrAuthors) }
        }

        return counts.values
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
            .firstOrNull()
            ?.first
    }

    private fun computeSignatureTitles(
        uniqueAnime: List<LibraryAnime>,
        uniqueManga: List<LibraryManga>,
    ): List<String> {
        val candidates = buildList {
            uniqueAnime.forEach { entry ->
                val score = (if (entry.anime.favorite) 100L else 0L) +
                    entry.seenCount *
                    4L +
                    if (isAnimeCompleted(entry)) 20L else 0L
                add(entry.anime.title to score)
            }
            uniqueManga.forEach { entry ->
                val score = (if (entry.manga.favorite) 100L else 0L) +
                    entry.readCount *
                    2L +
                    if (isMangaCompleted(entry)) 20L else 0L
                add(entry.manga.title to score)
            }
        }
        return TasteCardData.pickSignatureTitles(candidates, limit = 5)
    }

    private fun isAnimeCompleted(entry: LibraryAnime): Boolean =
        entry.anime.status.toInt() == SAnime.COMPLETED && entry.totalCount > 0L && entry.unseenCount == 0L

    private fun isMangaCompleted(entry: LibraryManga): Boolean =
        entry.manga.status.toInt() == SManga.COMPLETED && entry.totalChapters > 0L && entry.unreadCount == 0L

    private fun libraryEntryEraWeight(
        isCompleted: Boolean,
        isFavorite: Boolean,
        isLiked: Boolean,
        isDisliked: Boolean,
        hasStarted: Boolean,
    ): Double {
        if (isDisliked) return 0.2
        var weight = when {
            isCompleted -> 3.0
            hasStarted -> 1.5
            else -> 0.5
        }
        if (isFavorite) weight += 2.0
        if (isLiked) weight += 2.0
        return weight
    }

    private fun trackerEntryEraWeight(entry: TrackerTasteEntry): Double {
        val score = entry.normalizedScore
        val base = when (entry.status) {
            TrackerTasteStatus.REPEATING -> 4.0
            TrackerTasteStatus.COMPLETED -> 3.0
            TrackerTasteStatus.CURRENT -> 1.5
            TrackerTasteStatus.PAUSED -> 1.0
            TrackerTasteStatus.PLANNING -> 0.5
            TrackerTasteStatus.DROPPED -> 0.2
        }
        return when {
            score != null && score >= 85.0 -> base + 2.0
            score != null && score >= 75.0 -> base + 1.0
            score != null && score <= 40.0 -> 0.2
            else -> base
        }
    }

    private fun normalizeAnimeFormat(raw: String?): String? = when (raw?.trim()?.uppercase(Locale.ENGLISH)) {
        "TV", "TV_SHORT" -> "TV"
        "MOVIE" -> "Movie"
        "OVA" -> "OVA"
        "ONA" -> "ONA"
        "SPECIAL" -> "Special"
        "MUSIC" -> "Music"
        else -> null
    }

    private fun normalizeMangaOrigin(
        countryOfOrigin: String?,
        format: String?,
        genres: List<String>,
    ): String {
        when (countryOfOrigin?.trim()?.uppercase(Locale.ENGLISH)) {
            "KR" -> return "Manhwa"
            "CN" -> return "Manhua"
            "JP" -> return if (format.equals("ONE_SHOT", ignoreCase = true)) "One-Shot" else "Manga"
        }
        val loweredGenres = genres.map { it.trim().lowercase(Locale.ENGLISH) }.toSet()
        return when {
            "manhwa" in loweredGenres || "webtoon" in loweredGenres || "korean" in loweredGenres -> "Manhwa"
            "manhua" in loweredGenres || "chinese" in loweredGenres -> "Manhua"
            format.equals("ONE_SHOT", ignoreCase = true) -> "One-Shot"
            else -> "Manga"
        }
    }

    private fun normalizeTitle(title: String): String =
        title.lowercase(Locale.ENGLISH).trim().replace(NON_ALNUM, "")
}
