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

package eu.kanade.domain.items.episode.interactor

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import kotlin.math.abs

object EpisodeReconciler {

    data class ReconciliationResult(
        val matches: Map<String, Episode>, // sourceEpisode.url -> dbEpisode
        val ambiguousSourceUrls: Set<String> = emptySet(),
    )

    private val PROVIDER_MEMO_KEYS = listOf(
        "playback_episode_id",
        "animekai.episode_id",
        "animekai_episode_id",
        "anidb.episode_id",
        "anidb_episode_id",
        "anidb.id",
        "anidb_id",
        "provider_episode_id",
        "external_id",
    )

    /**
     * Deterministically reconciles existing database episodes with incoming source episodes.
     *
     * Matching Priority:
     * 1. Exact existing Kitsu episode ID (from URL or memo).
     * 2. Exact stable provider identity stored in episode memo.
     * 3. Confirmed season + episode number.
     * 4. Carefully validated episode-number matching only when unambiguous.
     *
     * Rejects ambiguous candidates, transfers zero watch history between unmatched records,
     * and protects all unmatched database episodes.
     */
    fun reconcile(
        dbEpisodes: List<Episode>,
        sourceEpisodes: List<Episode>,
        anime: Anime,
    ): ReconciliationResult {
        if (dbEpisodes.isEmpty() || sourceEpisodes.isEmpty()) {
            return ReconciliationResult(emptyMap())
        }

        val matches = mutableMapOf<String, Episode>() // sourceUrl -> dbEpisode
        val matchedDbIds = mutableSetOf<Long>()
        val ambiguousSourceUrls = mutableSetOf<String>()

        val remainingSource = sourceEpisodes.toMutableList()
        val remainingDb = dbEpisodes.toMutableList()

        fun recordMatch(src: Episode, db: Episode) {
            matches[src.url] = db
            matchedDbIds.add(db.id)
            remainingSource.remove(src)
            remainingDb.remove(db)
        }

        // Tier 0: Direct URL equality (fast path for already reconciled or identical URLs)
        val urlMatches = remainingSource.filter { src -> remainingDb.any { db -> db.url == src.url } }
        for (src in urlMatches) {
            val matchingDbs = remainingDb.filter { it.url == src.url }
            if (matchingDbs.size == 1) {
                recordMatch(src, matchingDbs.first())
            }
        }

        // Tier 1: Exact Kitsu Episode ID (from URL or memo)
        val tier1Srcs = remainingSource.toList()
        for (src in tier1Srcs) {
            val srcKitsuId = extractKitsuEpisodeId(src) ?: continue
            val matchingDbs = remainingDb.filter { db ->
                extractKitsuEpisodeId(db) == srcKitsuId && isSeasonCompatible(src, db, anime)
            }
            if (matchingDbs.size == 1) {
                val db = matchingDbs.first()
                val otherSrcs = remainingSource.filter {
                    extractKitsuEpisodeId(it) == srcKitsuId && isSeasonCompatible(it, db, anime)
                }
                if (otherSrcs.size == 1) {
                    recordMatch(src, db)
                } else {
                    logcat(LogPriority.WARN) {
                        "Ambiguous Kitsu ID match for anime ${anime.title}: Kitsu ID $srcKitsuId matches multiple source episodes"
                    }
                    ambiguousSourceUrls.add(src.url)
                }
            } else if (matchingDbs.size > 1) {
                logcat(LogPriority.WARN) {
                    "Ambiguous Kitsu ID match for anime ${anime.title}: Kitsu ID $srcKitsuId matches multiple DB episodes"
                }
                ambiguousSourceUrls.add(src.url)
            }
        }

        // Tier 2: Exact stable provider identity stored in episode memo
        val tier2Srcs = remainingSource.toList()
        for (src in tier2Srcs) {
            val srcProvider = extractProviderIdentity(src.memo) ?: continue
            val matchingDbs = remainingDb.filter { db ->
                val dbProvider = extractProviderIdentity(db.memo)
                dbProvider != null &&
                    dbProvider.first == srcProvider.first &&
                    dbProvider.second == srcProvider.second &&
                    isSeasonCompatible(src, db, anime)
            }
            if (matchingDbs.size == 1) {
                val db = matchingDbs.first()
                val otherSrcs = remainingSource.filter {
                    val p = extractProviderIdentity(it.memo)
                    p != null &&
                        p.first == srcProvider.first &&
                        p.second == srcProvider.second &&
                        isSeasonCompatible(it, db, anime)
                }
                if (otherSrcs.size == 1) {
                    recordMatch(src, db)
                } else {
                    logcat(LogPriority.WARN) {
                        "Ambiguous provider identity match for anime ${anime.title}: ${srcProvider.first}=${srcProvider.second}"
                    }
                    ambiguousSourceUrls.add(src.url)
                }
            } else if (matchingDbs.size > 1) {
                logcat(LogPriority.WARN) {
                    "Ambiguous provider identity match in DB for anime ${anime.title}: ${srcProvider.first}=${srcProvider.second}"
                }
                ambiguousSourceUrls.add(src.url)
            }
        }

        // Tier 3: Confirmed season + episode number
        val tier3Srcs = remainingSource.toList()
        for (src in tier3Srcs) {
            val srcSeason = confirmedSeason(src, anime) ?: continue
            val srcRelNum = src.memo["relative_number"]?.jsonPrimitive?.intOrNull?.toDouble()
            val srcEpNum = src.episodeNumber

            val matchingDbs = remainingDb.filter { db ->
                val dbSeason = confirmedSeason(db, anime)
                if (dbSeason == null || dbSeason != srcSeason) return@filter false
                isEpisodeNumberMatch(db.episodeNumber, srcEpNum, srcRelNum)
            }
            if (matchingDbs.size == 1) {
                val db = matchingDbs.first()
                val otherSrcs = remainingSource.filter { s ->
                    val sSeason = confirmedSeason(s, anime)
                    val sRel = s.memo["relative_number"]?.jsonPrimitive?.intOrNull?.toDouble()
                    sSeason == srcSeason && isEpisodeNumberMatch(db.episodeNumber, s.episodeNumber, sRel)
                }
                if (otherSrcs.size == 1) {
                    recordMatch(src, db)
                } else {
                    logcat(LogPriority.WARN) {
                        "Ambiguous Season+Episode match for anime ${anime.title}: Season $srcSeason Ep ${db.episodeNumber}"
                    }
                    ambiguousSourceUrls.add(src.url)
                }
            } else if (matchingDbs.size > 1) {
                logcat(LogPriority.WARN) {
                    "Ambiguous Season+Episode match in DB for anime ${anime.title}: Season $srcSeason Ep $srcEpNum"
                }
                ambiguousSourceUrls.add(src.url)
            }
        }

        // Movie / Single-entry records:
        if (dbEpisodes.size == 1 && sourceEpisodes.size == 1 && remainingDb.size == 1 && remainingSource.size == 1) {
            val onlyDb = remainingDb.first()
            val onlySrc = remainingSource.first()
            val dbSeason = confirmedSeason(onlyDb, anime)
            val srcSeason = confirmedSeason(onlySrc, anime)
            if (dbSeason == null || srcSeason == null || dbSeason == srcSeason) {
                recordMatch(onlySrc, onlyDb)
                return ReconciliationResult(matches, ambiguousSourceUrls)
            }
        }

        // Tier 4: Carefully validated episode-number matching (when unambiguous)
        val tier4Srcs = remainingSource.toList()
        for (src in tier4Srcs) {
            if (!src.isRecognizedNumber) continue
            val srcSeason = confirmedSeason(src, anime)

            // Reject cross-season: if source explicitly specifies season > 1 and anime has no matching season
            if (srcSeason != null &&
                srcSeason > 1 &&
                (anime.seasonNumber <= 0 || anime.seasonNumber.toInt() != srcSeason)
            ) {
                continue
            }

            // Must be globally unique in sourceEpisodes
            val allSrcWithSameNumber = sourceEpisodes.filter { isExactFloat(it.episodeNumber, src.episodeNumber) }
            if (allSrcWithSameNumber.size != 1) {
                ambiguousSourceUrls.add(src.url)
                continue
            }

            // Find matching DB candidates
            val matchingDbs = remainingDb.filter { db ->
                if (!db.isRecognizedNumber) return@filter false
                if (!isSeasonCompatible(src, db, anime)) return@filter false
                isExactFloat(db.episodeNumber, src.episodeNumber)
            }

            if (matchingDbs.size == 1) {
                val db = matchingDbs.first()
                // Must be globally unique in dbEpisodes
                val allDbWithSameNumber = dbEpisodes.filter { isExactFloat(it.episodeNumber, db.episodeNumber) }
                if (allDbWithSameNumber.size == 1) {
                    recordMatch(src, db)
                } else {
                    logcat(LogPriority.WARN) {
                        "Ambiguous episode number match in DB for anime ${anime.title}: duplicate DB episode number ${db.episodeNumber}"
                    }
                    ambiguousSourceUrls.add(src.url)
                }
            } else if (matchingDbs.size > 1) {
                logcat(LogPriority.WARN) {
                    "Ambiguous episode number match for anime ${anime.title}: multiple DB candidates for episode ${src.episodeNumber}"
                }
                ambiguousSourceUrls.add(src.url)
            }
        }

        return ReconciliationResult(matches, ambiguousSourceUrls)
    }

    fun extractKitsuEpisodeId(episode: Episode): String? {
        if (episode.url.startsWith("kitsu:episode:")) {
            return episode.url.removePrefix("kitsu:episode:").trim().takeIf { it.isNotEmpty() }
        }
        return episode.memo["yakusoku.kitsu_episode_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf {
            it.isNotEmpty()
        }
            ?: episode.memo["kitsu_episode_id"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun extractProviderIdentity(memo: JsonObject): Pair<String, String>? {
        for (key in PROVIDER_MEMO_KEYS) {
            val v = memo[key]?.jsonPrimitive?.contentOrNull?.trim()
            if (!v.isNullOrBlank()) {
                return key to v
            }
        }
        return null
    }

    private val EXPLICIT_SEASON_REGEX = Regex("""(?i)\b(?:Season\s+(\d+)|(\d+)(?:nd|rd|th|st)\s+Season)\b""")
    private val ORDINAL_SEASON_REGEX =
        Regex("""(?i)\b(first|second|third|fourth|fifth|sixth|seventh|eighth|ninth|tenth|final)\s+Season\b""")
    private val ROMAN_NUMERAL_SEASON_REGEX = Regex("""(?i)(?:^|[\s:\-–])(II|III|IV|V|VI|VII|VIII|IX|X)(?:[\s:\-–]|$)""")
    private val PART_COUR_REGEX = Regex("""(?i)\b(?:Part|Cour)\s+(\d+)\b""")
    private val UNNUMBERED_SUBTITLE_REGEX = Regex("""(?i)[:\-–]\s*(.+)$""")

    fun parseSeasonFromTitle(rawTitle: String): Int? {
        val title = rawTitle.trim()
        if (title.isBlank()) return null

        val explicitSeasons = mutableSetOf<Int>()

        // 1. Numeric seasons: "Season 3", "5th Season", "Season 7"
        EXPLICIT_SEASON_REGEX.findAll(title).forEach { match ->
            val num = match.groupValues[1].toIntOrNull() ?: match.groupValues[2].toIntOrNull()
            if (num != null && num > 0) {
                explicitSeasons.add(num)
            }
        }

        // 2. Word ordinals: "Second Season", "Final Season"
        ORDINAL_SEASON_REGEX.findAll(title).forEach { match ->
            when (match.groupValues[1].lowercase()) {
                "first" -> explicitSeasons.add(1)
                "second" -> explicitSeasons.add(2)
                "third" -> explicitSeasons.add(3)
                "fourth" -> explicitSeasons.add(4)
                "fifth" -> explicitSeasons.add(5)
                "sixth" -> explicitSeasons.add(6)
                "seventh" -> explicitSeasons.add(7)
                "eighth" -> explicitSeasons.add(8)
                "ninth" -> explicitSeasons.add(9)
                "tenth" -> explicitSeasons.add(10)
                "final" -> explicitSeasons.add(4)
            }
        }

        // 3. Roman numerals: "Mob Psycho 100 II", "Sword Art Online II"
        ROMAN_NUMERAL_SEASON_REGEX.findAll(title).forEach { match ->
            val roman = match.groupValues[1].uppercase()
            eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper.parseRomanNumeral(roman)?.let { romanNum ->
                if (romanNum > 1) {
                    explicitSeasons.add(romanNum)
                }
            }
        }

        // Conflicting explicit seasons -> ambiguous
        if (explicitSeasons.size > 1) {
            return null
        }
        if (explicitSeasons.size == 1) {
            return explicitSeasons.first()
        }

        // 4. Standalone Part / Cour (e.g. "Part 2", "Cour 2", or "Arise from the Shadow")
        val explicitParts = mutableSetOf<Int>()
        PART_COUR_REGEX.findAll(title).forEach { match ->
            match.groupValues[1].toIntOrNull()?.let { explicitParts.add(it) }
        }
        if (title.contains("arise from the shadow", ignoreCase = true)) {
            explicitParts.add(2)
        }

        if (explicitParts.size > 1) {
            return null
        }
        if (explicitParts.size == 1) {
            return explicitParts.first()
        }

        // 5. Unnumbered sequels, arcs, or subtitle installments (e.g. "Title: Subtitle")
        val subtitleMatch = UNNUMBERED_SUBTITLE_REGEX.find(title)
        if (subtitleMatch != null && subtitleMatch.groupValues[1].isNotBlank()) {
            return null
        }

        val lower = title.lowercase()
        if (eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper.EXCLUDED_FORMAT_KEYWORDS.any { lower.contains(it) } ||
            lower.contains("arc") ||
            lower.contains("chapter") ||
            lower.contains("hen")
        ) {
            return null
        }

        // Plain base series title with no subtitles or season indicators defaults to Season 1
        return 1
    }

    fun confirmedSeason(episode: Episode, anime: Anime): Int? {
        episode.memo["season_number"]?.jsonPrimitive?.intOrNull?.let { return it }
        episode.memo["season"]?.jsonPrimitive?.intOrNull?.let { return it }
        if (anime.seasonNumber > 0) {
            return anime.seasonNumber.toInt()
        }
        return parseSeasonFromTitle(anime.title)
    }

    fun isSeasonCompatible(src: Episode, db: Episode, anime: Anime): Boolean {
        val srcSeason = confirmedSeason(src, anime)
        val dbSeason = confirmedSeason(db, anime)
        return srcSeason == null || dbSeason == null || srcSeason == dbSeason
    }

    private fun isEpisodeNumberMatch(dbNum: Double, srcNum: Double, srcRelNum: Double?): Boolean {
        // Negative or unnumbered sentinels (e.g. -1.0f) are not valid episode numbers for matching
        if (dbNum < 0.0 || (srcNum < 0.0 && (srcRelNum == null || srcRelNum < 0.0))) {
            return false
        }
        if (isExactFloat(dbNum, srcNum)) return true
        if (srcRelNum != null && isExactFloat(dbNum, srcRelNum)) return true
        return false
    }

    fun isExactFloat(a: Double, b: Double): Boolean {
        return abs(a - b) < 0.0001
    }
}
