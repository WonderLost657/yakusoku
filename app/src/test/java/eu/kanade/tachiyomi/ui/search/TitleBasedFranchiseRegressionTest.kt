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

package eu.kanade.tachiyomi.ui.search

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.metadata.anilist.AnilistFuzzyDate
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.franchise.FranchiseDate
import tachiyomi.domain.entries.anime.model.franchise.TitleBasedFranchiseEngine

class TitleBasedFranchiseRegressionTest {

    private fun media(
        id: Int,
        title: String,
        english: String? = null,
        romaji: String? = null,
        year: Int? = null,
        month: Int? = 1,
        day: Int? = 1,
        format: String = "TV",
        episodes: Int? = 12,
        status: Int = SAnime.COMPLETED,
    ): AnilistMedia {
        return AnilistMedia(
            id = id,
            idMal = id,
            preferredTitle = title,
            romajiTitle = romaji ?: title,
            englishTitle = english ?: title,
            nativeTitle = romaji ?: title,
            synonyms = emptyList(),
            description = "Description for $title",
            status = status,
            episodes = episodes,
            seasonYear = year,
            startDate = year?.let { AnilistFuzzyDate(it, month, day) },
            coverImageUrl = "https://example.com/$id.jpg",
            bannerImageUrl = null,
            genres = emptyList(),
            format = format,
            averageScore = 80,
            relations = emptyList(),
        )
    }

    // =========================================================================
    // 1. Base Title Extraction
    // =========================================================================

    @Test
    fun `extracts base franchise titles correctly across common patterns`() {
        assertEquals("Bleach", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Bleach: Thousand-Year Blood War Part 2"))
        assertEquals("Ace of Diamond", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Ace of Diamond: Act II Second Season"))
        assertEquals("Attack on Titan", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Attack on Titan Season 3 Part 2"))
        assertEquals("Re:Zero", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Re:Zero - Starting Life in Another World - Season 2 Part 2"))
        assertEquals("Mob Psycho 100", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Mob Psycho 100 II"))
        assertEquals("86", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("86 Part 2"))
        assertEquals("Tokyo 24th Ward", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Tokyo 24th Ward"))
        assertEquals("Level 1 Demon Lord and One Room Hero", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Level 1 Demon Lord and One Room Hero"))
        assertEquals("Shingeki no Kyojin", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Shingeki no Kyojin: The Final Season Part 3"))
        assertEquals("Kimetsu no Yaiba", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Kimetsu no Yaiba: Yuukaku-hen"))
        assertEquals("Jujutsu Kaisen", TitleBasedFranchiseEngine.extractBaseFranchiseTitle("Jujutsu Kaisen 2nd Season"))
    }

    // =========================================================================
    // 2. Token-Boundary Title Matching & False Positive Prevention
    // =========================================================================

    @Test
    fun `anchored token boundary matching accepts valid installments and rejects false positives`() {
        // Valid matches
        assertTrue(TitleBasedFranchiseEngine.matchesFranchiseTitle("Bleach", "Bleach"))
        assertTrue(TitleBasedFranchiseEngine.matchesFranchiseTitle("Bleach: Thousand-Year Blood War", "Bleach"))
        assertTrue(TitleBasedFranchiseEngine.matchesFranchiseTitle("Bleach: Thousand-Year Blood War Part 2", "Bleach"))
        assertTrue(TitleBasedFranchiseEngine.matchesFranchiseTitle("Bleach Movie 1: Memories of Nobody", "Bleach"))

        // False positives: shared word in middle or non-boundary suffix
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Memories of Bleach", "Bleach"))
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Bleachless", "Bleach"))

        // False positives: distinct anime with shared initial token
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Tokyo Revengers", "Tokyo Ghoul"))
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Tokyo 24th Ward", "Tokyo Ghoul"))
        assertFalse(TitleBasedFranchiseEngine.matchesFranchiseTitle("Level 1 Demon Lord and One Room Hero", "Level E"))
    }

    // =========================================================================
    // 3. Bleach Franchise Grouping & Movies Separation
    // =========================================================================

    @Test
    fun `groups Bleach installments and sorts chronologically while isolating movies`() {
        val original = media(1, "Bleach", year = 2004, episodes = 366)
        val tybw1 = media(2, "Bleach: Thousand-Year Blood War", year = 2022, episodes = 13)
        val tybw2 = media(3, "Bleach: Thousand-Year Blood War - The Separation", year = 2023, episodes = 13)
        val tybw3 = media(4, "Bleach: Thousand-Year Blood War - The Conflict", year = 2024, episodes = 13)
        val movie1 = media(5, "Bleach Movie 1: Memories of Nobody", year = 2006, format = "MOVIE", episodes = 1)
        val movie2 = media(6, "Bleach Movie 2: The DiamondDust Rebellion", year = 2007, format = "MOVIE", episodes = 1)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(
            seedAnilistId = original.id,
            seedMedia = original,
            candidates = listOf(tybw3, original, movie1, tybw1, movie2, tybw2),
        )

        // Canon TV seasons
        val canonIds = graph.canonSeasons.map { it.anilistId }
        assertEquals(listOf(1, 2, 3, 4), canonIds)

        // Non-TV releases isolated into relatedMedia
        val relatedIds = graph.relatedMedia.map { it.anilistId }
        assertEquals(listOf(5, 6), relatedIds)

        // UI Group presentation
        val group = AnimeSeriesGrouper.buildGroupFromGraph(graph, original.id)
        assertEquals(4, group.installments.size)
        assertEquals(2, group.relatedMedia.size)
    }

    // =========================================================================
    // 4. Ace of Diamond Grouping & Act Separation (No Four "Season 2" Entries)
    // =========================================================================

    @Test
    fun `groups Ace of Diamond preserving Act namespaces and distinct labels`() {
        val s1 = media(101, "Ace of Diamond", year = 2013, episodes = 75)
        val s2 = media(102, "Ace of Diamond: Second Season", year = 2015, episodes = 51)
        val act2S1 = media(103, "Ace of Diamond Act II", year = 2019, episodes = 52)
        val act2S2 = media(104, "Ace of Diamond Act II Second Season", year = 2024, episodes = 24, status = SAnime.UPCOMING)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(
            seedAnilistId = s1.id,
            seedMedia = s1,
            candidates = listOf(act2S2, s2, act2S1, s1),
        )

        val sortedIds = graph.canonSeasons.map { it.anilistId }
        assertEquals(listOf(101, 102, 103, 104), sortedIds)

        val group = AnimeSeriesGrouper.buildGroupFromGraph(graph, s1.id)
        val labels = group.installments.map { it.displayLabel }

        // Must not contain 4 "Season 2" entries!
        val season2Count = labels.count { it == "Season 2" }
        assertEquals(1, season2Count)

        // Act II Second Season retains its Act II context
        assertTrue(labels.any { it.contains("Act II", ignoreCase = true) })
        val act2Entries = group.installments.filter { it.title.contains("Act II", ignoreCase = true) }
        assertEquals(2, act2Entries.size)
        assertNotEquals(act2Entries[0].displayLabel, act2Entries[1].displayLabel)
    }

    // =========================================================================
    // 5. Attack on Titan Grouping, Split Cours, & Final Season Parts
    // =========================================================================

    @Test
    fun `groups Attack on Titan seasons and split parts in exact chronological order`() {
        val s1 = media(201, "Attack on Titan", year = 2013)
        val s2 = media(202, "Attack on Titan Season 2", year = 2017)
        val s3p1 = media(203, "Attack on Titan Season 3", year = 2018, month = 7)
        val s3p2 = media(204, "Attack on Titan Season 3 Part 2", year = 2019, month = 4)
        val finalP1 = media(205, "Attack on Titan: The Final Season", year = 2020, month = 12)
        val finalP2 = media(206, "Attack on Titan: The Final Season Part 2", year = 2022, month = 1)
        val finalP3 = media(207, "Attack on Titan: The Final Season Part 3", year = 2023, month = 3)

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(
            seedAnilistId = s1.id,
            seedMedia = s1,
            candidates = listOf(finalP3, s1, finalP1, s3p2, s2, finalP2, s3p1),
        )

        val canonIds = graph.canonSeasons.map { it.anilistId }
        assertEquals(listOf(201, 202, 203, 204, 205, 206, 207), canonIds)
    }

    // =========================================================================
    // 6. Re-Zero Grouping & Numbered Seasons / Split Parts
    // =========================================================================

    @Test
    fun `groups Re-Zero numbered seasons and split cours properly`() {
        val s1 = media(301, "Re:Zero - Starting Life in Another World", year = 2016)
        val s2p1 = media(302, "Re:Zero - Starting Life in Another World - Season 2", year = 2020, month = 7)
        val s2p2 = media(303, "Re:Zero - Starting Life in Another World - Season 2 Part 2", year = 2021, month = 1)
        val s3 = media(304, "Re:Zero - Starting Life in Another World - Season 3", year = 2024, month = 10)
        val ova = media(305, "Re:Zero - Memory Snow", year = 2018, format = "OVA")

        val graph = TitleBasedFranchiseEngine.buildFranchiseGraph(
            seedAnilistId = s1.id,
            seedMedia = s1,
            candidates = listOf(s3, s2p2, s1, ova, s2p1),
        )

        assertEquals(listOf(301, 302, 303, 304), graph.canonSeasons.map { it.anilistId })
        assertEquals(listOf(305), graph.relatedMedia.map { it.anilistId })
    }

    // =========================================================================
    // 7. Duplicate Identification & Safe Collapsing
    // =========================================================================

    @Test
    fun `collapses confirmed duplicates with identical normalized title, date, and episodes`() {
        val entry1 = media(401, "Jujutsu Kaisen 2nd Season", year = 2023, month = 7, day = 6, episodes = 23)
        val entry2 = media(402, "Jujutsu Kaisen 2nd Season", year = 2023, month = 7, day = 6, episodes = 23)

        val baseTitles = listOf("Jujutsu Kaisen")
        val parsed1 = TitleBasedFranchiseEngine.parseInstallment(entry1, baseTitles, "Jujutsu Kaisen")
        val parsed2 = TitleBasedFranchiseEngine.parseInstallment(entry2, baseTitles, "Jujutsu Kaisen")

        val collapsed = TitleBasedFranchiseEngine.collapseDuplicates(listOf(parsed1, parsed2), seedAnilistId = 401)
        assertEquals(1, collapsed.size)
        assertEquals(401, collapsed.first().media.id)
    }

    @Test
    fun `does not collapse duplicates when release date or episode count is missing`() {
        val entry1 = media(501, "Demon Slayer Season 4", year = null, episodes = 8)
        val entry2 = media(502, "Demon Slayer Season 4", year = null, episodes = 8)

        val baseTitles = listOf("Demon Slayer")
        val parsed1 = TitleBasedFranchiseEngine.parseInstallment(entry1, baseTitles, "Demon Slayer")
        val parsed2 = TitleBasedFranchiseEngine.parseInstallment(entry2, baseTitles, "Demon Slayer")

        val result = TitleBasedFranchiseEngine.collapseDuplicates(listOf(parsed1, parsed2), seedAnilistId = 501)
        assertEquals(2, result.size)
    }

    @Test
    fun `does not collapse entries with different episode counts or different titles`() {
        val entry1 = media(601, "One Punch Man Season 2", year = 2019, month = 4, day = 9, episodes = 12)
        val entry2 = media(602, "One Punch Man Season 2 Specials", year = 2019, month = 4, day = 9, episodes = 6)

        val baseTitles = listOf("One Punch Man")
        val parsed1 = TitleBasedFranchiseEngine.parseInstallment(entry1, baseTitles, "One Punch Man")
        val parsed2 = TitleBasedFranchiseEngine.parseInstallment(entry2, baseTitles, "One Punch Man")

        val result = TitleBasedFranchiseEngine.collapseDuplicates(listOf(parsed1, parsed2), seedAnilistId = 601)
        assertEquals(2, result.size)
    }

    // =========================================================================
    // 8. Order Stability
    // =========================================================================

    @Test
    fun `franchise sorting is stable regardless of input candidate order`() {
        val s1 = media(701, "Overlord", year = 2015)
        val s2 = media(702, "Overlord II", year = 2018, month = 1)
        val s3 = media(703, "Overlord III", year = 2018, month = 7)
        val s4 = media(704, "Overlord IV", year = 2022)

        val order1 = listOf(s1, s2, s3, s4)
        val order2 = listOf(s4, s1, s3, s2)
        val order3 = listOf(s3, s4, s2, s1)

        val graph1 = TitleBasedFranchiseEngine.buildFranchiseGraph(s1.id, s1, order1)
        val graph2 = TitleBasedFranchiseEngine.buildFranchiseGraph(s1.id, s1, order2)
        val graph3 = TitleBasedFranchiseEngine.buildFranchiseGraph(s1.id, s1, order3)

        assertEquals(graph1.canonSeasons.map { it.anilistId }, graph2.canonSeasons.map { it.anilistId })
        assertEquals(graph1.canonSeasons.map { it.anilistId }, graph3.canonSeasons.map { it.anilistId })
    }
}
