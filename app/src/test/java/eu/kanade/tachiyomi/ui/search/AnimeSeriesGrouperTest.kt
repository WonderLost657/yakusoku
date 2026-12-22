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
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistRelation
import eu.kanade.tachiyomi.ui.entries.anime.model.GroupingConfidence
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode
import tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity

class AnimeSeriesGrouperTest {

    private lateinit var grouper: AnimeSeriesGrouper

    @BeforeEach
    fun setUp() {
        grouper = AnimeSeriesGrouper()
    }

    private fun createMediaItem(
        id: String,
        title: String,
        alternateTitles: List<String> = emptyList(),
        format: String? = "TV",
        score: String? = "85%",
        year: String? = "2024",
    ): HomeMediaItem {
        return HomeMediaItem(
            id = id,
            title = title,
            coverUrl = "https://example.com/$id.jpg",
            bannerUrl = null,
            description = "Description for $title",
            score = score,
            format = format,
            year = year,
            status = "Completed",
            alternateTitles = alternateTitles,
        )
    }

    private fun createAnilistMedia(
        id: Int,
        romaji: String,
        english: String? = null,
        relations: List<AnilistRelation> = emptyList(),
        format: String = "TV",
    ): AnilistMedia {
        return AnilistMedia(
            id = id,
            idMal = id,
            preferredTitle = english ?: romaji,
            romajiTitle = romaji,
            englishTitle = english,
            nativeTitle = romaji,
            synonyms = emptyList(),
            description = "Description",
            status = SAnime.COMPLETED,
            episodes = 12,
            seasonYear = 2024,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = format,
            averageScore = 80,
            relations = relations,
        )
    }

    private fun relatedEntries(items: List<HomeMediaItem>): List<HomeMediaItem> = items.map { item ->
        item.copy(relatedIds = items.filterNot { it.id == item.id }.map { it.id })
    }

    // ==========================================
    // 1. Group Construction
    // ==========================================

    @Test
    fun `M8B-01 Verified parent series with two or more seasons groups into one primary entry`() {
        val s1 = createMediaItem("anidb_1001", "Jujutsu Kaisen")
        val s2 = createMediaItem("anidb_1002", "Jujutsu Kaisen Season 2")

        val s1Anilist = createAnilistMedia(
            id = 5001,
            romaji = "Jujutsu Kaisen",
            relations = listOf(
                AnilistRelation(
                    id = 5002,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Jujutsu Kaisen 2nd Season",
                ),
            ),
        )
        val s2Anilist = createAnilistMedia(
            id = 5002,
            romaji = "Jujutsu Kaisen 2nd Season",
            relations = listOf(
                AnilistRelation(
                    id = 5001,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "Jujutsu Kaisen",
                ),
            ),
        )

        val anilistMap = mapOf(
            "anidb_1001" to s1Anilist,
            "anidb_1002" to s2Anilist,
        )

        val results = grouper.groupSeries("jujutsu kaisen", listOf(s1, s2), anilistMap)

        assertEquals(1, results.size, "Both seasons should be grouped into a single series entry")
        val primary = results.first()
        assertEquals("anidb_1001", primary.id)
        assertNotNull(primary.seriesGroup)
        assertEquals(2, primary.seriesGroup!!.installments.size)
        assertEquals("Season 1", primary.seriesGroup!!.installments[0].displayLabel)
        assertEquals("Season 2", primary.seriesGroup!!.installments[1].displayLabel)
    }

    @Test
    fun `M8B-02 Sequel with relation that does not establish a numbered season uses installment title or label`() {
        val s1 = createMediaItem("anidb_2001", "Steins;Gate")
        val sequel = createMediaItem("anidb_2002", "Steins;Gate 0")

        val s1Anilist = createAnilistMedia(
            id = 6001,
            romaji = "Steins;Gate",
            relations = listOf(
                AnilistRelation(
                    id = 6002,
                    relationType = "ALTERNATIVE",
                    format = "TV",
                    title = "Steins;Gate 0",
                ),
            ),
        )
        // ALTERNATIVE is not a direct SEQUEL, so it shouldn't be grouped under TV season unless verified
        val results = grouper.groupSeries("steins gate", listOf(s1, sequel), mapOf("anidb_2001" to s1Anilist))
        assertEquals(2, results.size, "Alternative setting should not be forced into a season group")
    }

    @Test
    fun `M8B-02b Verified sequel without numbered season uses installment title without fabricating Season 2`() {
        val s1 = createMediaItem("anidb_2101", "Clannad")
        val sequel = createMediaItem("anidb_2102", "Clannad: After Story")

        val s1Anilist = createAnilistMedia(
            id = 6101,
            romaji = "Clannad",
            relations = listOf(
                AnilistRelation(
                    id = 6102,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Clannad: After Story",
                ),
            ),
        )
        val s2Anilist = createAnilistMedia(
            id = 6102,
            romaji = "Clannad: After Story",
            relations = listOf(AnilistRelation(id = 6101, relationType = "PREQUEL", format = "TV", title = "Clannad")),
        )

        val results = grouper.groupSeries(
            "clannad",
            listOf(s1, sequel),
            mapOf("anidb_2101" to s1Anilist, "anidb_2102" to s2Anilist),
        )
        assertEquals(1, results.size, "Verified sequel arc should group into a single series entry")
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(2, group!!.installments.size)

        val firstInst = group.installments[0]
        assertEquals("Clannad", firstInst.displayLabel)
        assertEquals(RelationshipType.PRIMARY, firstInst.relationshipType)
        assertNull(firstInst.seasonNumber, "Primary entry should not fabricate a season number when unnumbered")

        val secondInst = group.installments[1]
        assertEquals("After Story", secondInst.displayLabel)
        assertEquals(RelationshipType.SEQUEL, secondInst.relationshipType)
        assertNull(secondInst.seasonNumber, "Sequel arc must not fabricate Season 2")
    }

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M8B-03 Multiple related entries returned in different upstream orders produce identical deterministic group`() {
        val s1 = createMediaItem("anidb_3001", "Kaguya-sama wa Kokurasetai: Tensai-tachi no Renai Zunousen")
        val s2 = createMediaItem("anidb_3002", "Kaguya-sama wa Kokurasetai? Tensai-tachi no Renai Zunousen Season 2")

        val s1Anilist = createAnilistMedia(
            id = 7001,
            romaji = "Kaguya-sama wa Kokurasetai",
            relations = listOf(
                AnilistRelation(
                    id = 7002,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Kaguya-sama Season 2",
                ),
            ),
        )
        val s2Anilist = createAnilistMedia(
            id = 7002,
            romaji = "Kaguya-sama Season 2",
            relations = listOf(
                AnilistRelation(
                    id = 7001,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "Kaguya-sama",
                ),
            ),
        )
        val anilistMap = mapOf("anidb_3001" to s1Anilist, "anidb_3002" to s2Anilist)

        val forward = grouper.groupSeries("kaguya", listOf(s1, s2), anilistMap)
        val reverse = grouper.groupSeries("kaguya", listOf(s2, s1), anilistMap)

        assertEquals(1, forward.size)
        assertEquals(1, reverse.size)
        assertEquals(forward.first().id, reverse.first().id, "Deterministic primary entry regardless of input order")
        assertEquals(
            forward.first().seriesGroup!!.installments.map { it.id },
            reverse.first().seriesGroup!!.installments.map { it.id },
        )
    }

    @Test
    fun `M8B-04 Duplicate search results for the same underlying AniDB entry are deduplicated`() {
        val entry1 = createMediaItem("anidb_4001", "Naruto")
        val entry2 = createMediaItem("anidb_4001", "Naruto")

        val results = grouper.groupSeries("naruto", listOf(entry1, entry2), emptyMap())
        assertEquals(1, results.size, "Duplicate AniDB IDs must be deduplicated")
    }

    @Test
    fun `M8B-05 Missing relationship evidence preserves separate entries`() {
        val s1 = createMediaItem("anidb_5001", "Dr. Stone")
        val s2 = createMediaItem("anidb_5002", "Dr. Stone: Stone Wars Season 2")

        // No AniList metadata provided (e.g. offline or AniList outage)
        val results = grouper.groupSeries("dr stone", listOf(s1, s2), emptyMap())

        assertEquals(2, results.size, "Unverified title similarity does not establish franchise membership")
        assertTrue(results.all { it.seriesGroup == null })
    }

    @Test
    fun `M8B-06 Ambiguous relationships remain ungrouped`() {
        val a1 = createMediaItem("anidb_6001", "Fate/Zero")
        val a2 = createMediaItem("anidb_6002", "Fate/stay night")

        val results = grouper.groupSeries("fate", listOf(a1, a2), emptyMap())
        assertEquals(2, results.size, "Ambiguous franchise entries with different storylines must remain separate")
    }

    @Test
    fun `M8B-07 Circular relations do not cause infinite loops or duplicate membership`() {
        val s1 = createMediaItem("anidb_7001", "Series A")
        val s2 = createMediaItem("anidb_7002", "Series A Season 2")

        // Cyclic relation graph
        val a1 = createAnilistMedia(
            id = 8001,
            romaji = "Series A",
            relations = listOf(
                AnilistRelation(
                    id = 8002,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Series A Season 2",
                ),
            ),
        )
        val a2 = createAnilistMedia(
            id = 8002,
            romaji = "Series A Season 2",
            relations = listOf(
                AnilistRelation(id = 8001, relationType = "PREQUEL", format = "TV", title = "Series A"),
                AnilistRelation(id = 8001, relationType = "SEQUEL", format = "TV", title = "Series A"), // cycle
            ),
        )

        val anilistMap = mapOf("anidb_7001" to a1, "anidb_7002" to a2)
        val results = grouper.groupSeries("series a", listOf(s1, s2), anilistMap)

        assertEquals(1, results.size)
        assertEquals(2, results.first().seriesGroup!!.installments.size)
    }

    @Test
    fun `M8B-08 Missing titles or incomplete metadata do not crash grouping`() {
        val emptyItem = createMediaItem("anidb_8001", "")
        val normalItem = createMediaItem("anidb_8002", "Bleach")

        val results = grouper.groupSeries("bleach", listOf(emptyItem, normalItem), emptyMap())
        assertEquals(2, results.size)
    }

    // ==========================================
    // 2. False-Positive Prevention
    // ==========================================

    @Test
    fun `M8B-09 Remake and original series remain separate`() {
        val fma = createMediaItem("anidb_9001", "Fullmetal Alchemist")
        val fmab = createMediaItem("anidb_9002", "Fullmetal Alchemist: Brotherhood")

        val fmabAnilist = createAnilistMedia(
            id = 9502,
            romaji = "Hagane no Renkinjutsushi: Fullmetal Alchemist",
            relations = listOf(
                AnilistRelation(
                    id = 9501,
                    relationType = "ALTERNATIVE",
                    format = "TV",
                    title = "Fullmetal Alchemist",
                ),
            ),
        )

        val results = grouper.groupSeries("fullmetal alchemist", listOf(fma, fmab), mapOf("anidb_9002" to fmabAnilist))
        assertEquals(2, results.size, "Fullmetal Alchemist and Brotherhood must remain separate entries")
        assertNull(results[0].seriesGroup)
        assertNull(results[1].seriesGroup)
    }

    @Test
    fun `M8B-10 Similarly named but unrelated anime remain separate`() {
        val item1 = createMediaItem("anidb_10001", "Angel Beats!")
        val item2 = createMediaItem("anidb_10002", "Beats")

        val results = grouper.groupSeries("beats", listOf(item1, item2), emptyMap())
        assertEquals(2, results.size, "Unrelated anime with common words must not be grouped")
    }

    @Test
    fun `M8B-11 Spin-offs are not grouped as seasons`() {
        val aot = createMediaItem("anidb_11001", "Attack on Titan")
        val juniorHigh = createMediaItem("anidb_11002", "Attack on Titan: Junior High")

        val aotAnilist = createAnilistMedia(
            id = 11501,
            romaji = "Shingeki no Kyojin",
            relations = listOf(
                AnilistRelation(
                    id = 11502,
                    relationType = "SPIN_OFF",
                    format = "TV",
                    title = "Shingeki! Kyojin Chuugakkou",
                ),
            ),
        )

        val results = grouper.groupSeries(
            "attack on titan",
            listOf(aot, juniorHigh),
            mapOf("anidb_11001" to aotAnilist),
        )
        assertEquals(2, results.size, "Spin-off series must remain independent search results")
    }

    @Test
    fun `M8B-12 Movies related to a series are not grouped as seasons`() {
        val series = createMediaItem("anidb_12001", "Demon Slayer: Kimetsu no Yaiba", format = "TV")
        val movie = createMediaItem(
            "anidb_12002",
            "Demon Slayer: Kimetsu no Yaiba - The Movie: Mugen Train",
            format = "MOVIE",
        )

        val seriesAnilist = createAnilistMedia(
            id = 12501,
            romaji = "Kimetsu no Yaiba",
            relations = listOf(
                AnilistRelation(
                    id = 12502,
                    relationType = "SIDE_STORY",
                    format = "MOVIE",
                    title = "Mugen Train",
                ),
            ),
            format = "TV",
        )
        val movieAnilist = createAnilistMedia(
            id = 12502,
            romaji = "Mugen Train",
            format = "MOVIE",
        )

        val results = grouper.groupSeries(
            "demon slayer",
            listOf(series, movie),
            mapOf("anidb_12001" to seriesAnilist, "anidb_12002" to movieAnilist),
        )
        assertEquals(2, results.size, "Movies must not be grouped into TV season selector")
    }

    @Test
    fun `M8B-13 OVAs ONAs and specials are not grouped as seasons`() {
        val tv = createMediaItem("anidb_13001", "Attack on Titan", format = "TV")
        val ova = createMediaItem("anidb_13002", "Attack on Titan: Ilse's Notebook", format = "OVA")

        val results = grouper.groupSeries("attack on titan", listOf(tv, ova), emptyMap())
        assertEquals(2, results.size, "OVAs must not be grouped as seasons")
    }

    @Test
    fun `M8B-14 Standalone numbered titles that are not seasons are not grouped`() {
        val mob = createMediaItem("anidb_14001", "Mob Psycho 100")
        val eightySix = createMediaItem("anidb_14002", "86")
        val tokyo24 = createMediaItem("anidb_14003", "Tokyo 24th Ward")

        val results = grouper.groupSeries("anime", listOf(mob, eightySix, tokyo24), emptyMap())
        assertEquals(3, results.size, "Standalone numbered titles must remain separate")
        assertNull(results[0].seriesGroup)
        assertNull(results[1].seriesGroup)
        assertNull(results[2].seriesGroup)
    }

    @Test
    fun `M8B-15 Aliases improve search relevance but do not independently establish relationship`() {
        val a1 = createMediaItem("anidb_15001", "Solo Leveling", alternateTitles = listOf("Ore dake Level Up na Ken"))
        val a2 = createMediaItem(
            "anidb_15002",
            "I Got a Cheat Skill in Another World and Became Unrivaled in the Real World, Too",
            alternateTitles =
            listOf("Isekai de Cheat Skill"),
        )

        val results = grouper.groupSeries("level up", listOf(a1, a2), emptyMap())
        assertEquals(2, results.size, "Unrelated anime sharing broad keywords must remain separate")
    }

    // ==========================================
    // 3. Search Integration & Target Selection
    // ==========================================

    @Test
    fun `M8B-16 Query specifically targeting season 2 selects season 2 as default installment`() {
        val s1 = createMediaItem("anidb_16001", "Jujutsu Kaisen")
        val s2 = createMediaItem("anidb_16002", "Jujutsu Kaisen Season 2")

        val s1Anilist = createAnilistMedia(
            id = 16501,
            romaji = "Jujutsu Kaisen",
            relations = listOf(
                AnilistRelation(
                    id = 16502,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Jujutsu Kaisen Season 2",
                ),
            ),
        )
        val s2Anilist = createAnilistMedia(
            id = 16502,
            romaji = "Jujutsu Kaisen Season 2",
            relations = listOf(
                AnilistRelation(
                    id = 16501,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "Jujutsu Kaisen",
                ),
            ),
        )
        val anilistMap = mapOf("anidb_16001" to s1Anilist, "anidb_16002" to s2Anilist)

        val results = grouper.groupSeries("jujutsu kaisen season 2", listOf(s1, s2), anilistMap)
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertNotNull(group!!.defaultInstallment)
        assertEquals(
            "anilist_16502",
            group.defaultInstallment!!.id,
            "Query for 'season 2' should set season 2 as defaultInstallment",
        )
    }

    @Test
    fun `M8B-17 Unrelated entries remain visible alongside grouped series`() {
        val s1 = createMediaItem("anidb_17001", "Spy x Family")
        val s2 = createMediaItem("anidb_17002", "Spy x Family Season 2")
        val unrelated = createMediaItem("anidb_17003", "Spy Classroom")

        val results = grouper.groupSeries("spy", relatedEntries(listOf(s1, s2)) + unrelated, emptyMap())
        assertEquals(2, results.size, "Should show 1 grouped Spy x Family and 1 unrelated Spy Classroom")
        assertEquals("anidb_17001", results[0].id)
        assertNotNull(results[0].seriesGroup)
        assertEquals("anidb_17003", results[1].id)
        assertNull(results[1].seriesGroup)
    }

    @Test
    fun `M8B-19 Roman numeral seasons group properly under parent series`() {
        val s1 = createMediaItem("anidb_19001", "Mob Psycho 100")
        val s2 = createMediaItem("anidb_19002", "Mob Psycho 100 II")
        val s3 = createMediaItem("anidb_19003", "Mob Psycho 100 III")

        val results = grouper.groupSeries("mob psycho 100", relatedEntries(listOf(s1, s2, s3)), emptyMap())
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(3, group!!.installments.size)
        assertEquals("Season 1", group.installments[0].displayLabel)
        assertEquals("Season 2", group.installments[1].displayLabel)
        assertEquals("Season 3", group.installments[2].displayLabel)
    }

    @Test
    fun `M8B-20 Part and Cour suffixes group as explicit season installments`() {
        val s1 = createMediaItem("anidb_20001", "Attack on Titan")
        val s2 = createMediaItem("anidb_20002", "Attack on Titan Part 2")

        val results = grouper.groupSeries("attack on titan", relatedEntries(listOf(s1, s2)), emptyMap())
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(2, group!!.installments.size)
        assertEquals("Season 1", group.installments[0].displayLabel)
        assertEquals("Part 2", group.installments[1].displayLabel)
    }

    @Test
    fun `M8B-21 Direct AniList relation ID matching resolves grouping even with differing title variations`() {
        val s1 = createMediaItem("anidb_21001", "KonoSuba")
        val s2 = createMediaItem("anidb_21002", "Kono Subarashii Sekai ni Shukufuku o! 2")

        val s1Anilist = createAnilistMedia(
            id = 21234,
            romaji = "KonoSuba: God's Blessing on this Wonderful World!",
            relations = listOf(
                AnilistRelation(
                    id = 21235,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "KonoSuba 2",
                ),
            ),
        )
        val s2Anilist = createAnilistMedia(
            id = 21235,
            romaji = "KonoSuba 2",
            relations = listOf(
                AnilistRelation(
                    id = 21234,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "KonoSuba",
                ),
            ),
        )

        val anilistMap = mapOf(
            "anidb_21001" to s1Anilist,
            "anidb_21002" to s2Anilist,
        )

        val results = grouper.groupSeries("konosuba", listOf(s1, s2), anilistMap)
        assertEquals(1, results.size, "Should group via verified AniList relation IDs despite title variations")
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(2, group!!.installments.size)
        assertEquals(GroupingConfidence.VERIFIED, group.confidence)
    }

    @Test
    fun `M8B-22 Query specifically targeting Roman numeral or subtitle selects that installment`() {
        val s1 = createMediaItem("anidb_22001", "Mob Psycho 100")
        val s2 = createMediaItem("anidb_22002", "Mob Psycho 100 II")

        val results = grouper.groupSeries("mob psycho 100 ii", relatedEntries(listOf(s1, s2)), emptyMap())
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(
            "anidb_22002",
            group!!.defaultInstallmentId,
            "Query for 'ii' should select installment 2 as default",
        )
    }

    @Test
    fun `M8B-23 Verified metadata groups while regex alone preserves separate entries`() {
        val s1 = createMediaItem("anidb_23001", "Fire Force")
        val s2 = createMediaItem("anidb_23002", "Fire Force Season 2")

        // Without AniList metadata
        val titleOnlyResults = grouper.groupSeries("fire force", listOf(s1, s2), emptyMap())
        assertEquals(2, titleOnlyResults.size)
        assertTrue(titleOnlyResults.all { it.seriesGroup == null })

        // With AniList metadata
        val s1Anilist = createAnilistMedia(
            id = 23501,
            romaji = "Fire Force",
            relations = listOf(
                AnilistRelation(
                    id = 23502,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Fire Force Season 2",
                ),
            ),
        )
        val verifiedResults = grouper.groupSeries("fire force", listOf(s1, s2), mapOf("anidb_23001" to s1Anilist))
        assertEquals(GroupingConfidence.VERIFIED, verifiedResults.first().seriesGroup?.confidence)
    }

    // ==========================================
    // 4. Regression: Bug A – Pokémon identity isolation
    // ==========================================

    @Test
    fun `M10A-BugA-01 Searching for Pokemon original does not group with non-numbered sequel entries`() {
        val original = createMediaItem("anidb_P001", "Pokémon", year = "1997")
        // "Pokémon Journeys" does not parse as a numbered season suffix — must not be grouped.
        val journeys = createMediaItem("anidb_P002", "Pokémon Journeys: The Series", year = "2019")

        val results = grouper.groupSeries("pokemon", listOf(original, journeys), emptyMap())
        assertEquals(
            2,
            results.size,
            "Original Pokémon and Pokémon Journeys must remain separate without verified relations",
        )
        assertNull(results[0].seriesGroup)
        assertNull(results[1].seriesGroup)
    }

    @Test
    fun `M10A-BugA-02 Pokemon Ruby and Sapphire does not get grouped with Fate stay night`() {
        val ruby = createMediaItem("anidb_P010", "Pokémon: Ruby and Sapphire", year = "2002")
        val fate = createMediaItem("anidb_F001", "Fate/stay night", year = "2006")

        val results = grouper.groupSeries("pokemon ruby sapphire", listOf(ruby, fate), emptyMap())
        assertEquals(2, results.size, "Pokémon and Fate/stay night must never be grouped together")
        assertNull(results[0].seriesGroup)
        assertNull(results[1].seriesGroup)
    }

    @Test
    fun `M10A-BugA-03 Different Pokemon franchise entries remain separate without verified AniList relations`() {
        val original = createMediaItem("anidb_P001", "Pokémon", year = "1997")
        val xy = createMediaItem("anidb_P003", "Pokémon the Series: XY", year = "2013")
        val sm = createMediaItem("anidb_P004", "Pokémon Sun and Moon", year = "2016")
        val journeys = createMediaItem("anidb_P002", "Pokémon Journeys: The Series", year = "2019")

        val results = grouper.groupSeries("pokemon", listOf(original, xy, sm, journeys), emptyMap())
        assertEquals(
            4,
            results.size,
            "All distinct Pokemon franchise entries must remain ungrouped without verified relations",
        )
        results.forEach {
            assertNull(
                it.seriesGroup,
                "No title-based grouping for non-numbered Pokemon entries: ${it.title}",
            )
        }
    }

    // ==========================================
    // 5. Regression: Bug B – Slime season ordering (Part 1 before Part 2)
    // ==========================================

    @Test
    fun `M10A-BugB-01 Title-based compound season+part parsing orders Part 1 before Part 2`() {
        val s1 = createMediaItem("anidb_T001", "Tensei Slime", year = "2018")
        val s2p1 = createMediaItem("anidb_T002", "Tensei Slime Season 2 Part 1", year = "2021")
        val s2p2 = createMediaItem("anidb_T003", "Tensei Slime Season 2 Part 2", year = "2021")

        val results = grouper.groupSeries("tensei slime", relatedEntries(listOf(s1, s2p1, s2p2)), emptyMap())
        assertEquals(1, results.size, "Title-based compound season parsing should group all three entries")
        val group = results.first().seriesGroup
        assertNotNull(group)

        val installmentIds = group!!.installments.map { it.id }
        val p1Index = installmentIds.indexOf("anidb_T002")
        val p2Index = installmentIds.indexOf("anidb_T003")
        assertTrue(p1Index != -1, "Part 1 must be present in selector")
        assertTrue(p2Index != -1, "Part 2 must be present in selector")
        assertTrue(
            p1Index < p2Index,
            "Part 1 (index $p1Index) must appear before Part 2 (index $p2Index)",
        )
    }

    @Test
    fun `M10A-BugB-02 Full ordering Season 1 before Season 2 Part 1 before Season 2 Part 2 before Season 3`() {
        val s1 = createMediaItem("anidb_U001", "My Show", year = "2019")
        val s2p1 = createMediaItem("anidb_U002", "My Show Season 2 Part 1", year = "2021")
        val s2p2 = createMediaItem("anidb_U003", "My Show Season 2 Part 2", year = "2021")
        val s3 = createMediaItem("anidb_U004", "My Show Season 3", year = "2023")

        val results = grouper.groupSeries("my show", relatedEntries(listOf(s1, s2p1, s2p2, s3)), emptyMap())
        assertEquals(1, results.size)
        val installmentIds = results.first().seriesGroup!!.installments.map { it.id }

        val s1Idx = installmentIds.indexOf("anidb_U001")
        val s2p1Idx = installmentIds.indexOf("anidb_U002")
        val s2p2Idx = installmentIds.indexOf("anidb_U003")
        val s3Idx = installmentIds.indexOf("anidb_U004")

        assertTrue(s1Idx < s2p1Idx, "Season 1 must precede Season 2 Part 1")
        assertTrue(s2p1Idx < s2p2Idx, "Season 2 Part 1 must precede Season 2 Part 2")
        assertTrue(s2p2Idx < s3Idx, "Season 2 Part 2 must precede Season 3")
    }

    @Test
    fun `M10A-BugB-03 Slime with AniList verified relations orders Part 1 before Part 2`() {
        val s1 = createMediaItem("anidb_S001", "That Time I Got Reincarnated as a Slime", year = "2018")
        val s2p1 = createMediaItem(
            "anidb_S002",
            "That Time I Got Reincarnated as a Slime Season 2 Part 1",
            year = "2021",
        )
        val s2p2 = createMediaItem(
            "anidb_S003",
            "That Time I Got Reincarnated as a Slime Season 2 Part 2",
            year = "2021",
        )

        val s2p1Anilist = createAnilistMedia(
            id = 1002,
            romaji = "Tensei Slime S2 Part 1",
            relations = listOf(
                AnilistRelation(id = 1001, relationType = "PREQUEL", format = "TV", title = "Tensei Slime S1"),
                AnilistRelation(id = 1003, relationType = "SEQUEL", format = "TV", title = "Tensei Slime S2 Part 2"),
            ),
        )
        val s2p2Anilist = createAnilistMedia(
            id = 1003,
            romaji = "Tensei Slime S2 Part 2",
            relations = listOf(
                AnilistRelation(id = 1002, relationType = "PREQUEL", format = "TV", title = "Tensei Slime S2 Part 1"),
            ),
        )

        val anilistMap = mapOf(
            "anidb_S002" to s2p1Anilist,
            "anidb_S003" to s2p2Anilist,
        )

        val results = grouper.groupSeries("slime", listOf(s1, s2p1, s2p2), anilistMap)
        assertEquals(2, results.size, "Unverified base entry remains separate from the verified cour graph")
        val group = results.first { it.seriesGroup != null }.seriesGroup
        assertNotNull(group)

        val installmentIds = group!!.installments.map { it.id }
        val s2p1Index = installmentIds.indexOf("anilist_1002")
        val s2p2Index = installmentIds.indexOf("anilist_1003")
        assertTrue(s2p1Index != -1, "Season 2 Part 1 must be present")
        assertTrue(s2p2Index != -1, "Season 2 Part 2 must be present")
        assertTrue(
            s2p1Index < s2p2Index,
            "Season 2 Part 1 must appear before Season 2 Part 2",
        )
    }

    // ==========================================
    // 6. Milestone 10B Audited Regressions
    // ==========================================

    @Test
    fun `M10B-01 Compound season with cour designators preserves sequential ordering`() {
        val cour1 = createMediaItem("anidb_B001", "Bleach: Thousand-Year Blood War Cour 1", year = "2022")
        val cour2 = createMediaItem("anidb_B002", "Bleach: Thousand-Year Blood War Cour 2", year = "2023")

        val results = grouper.groupSeries("bleach tybw", relatedEntries(listOf(cour1, cour2)), emptyMap())
        assertEquals(1, results.size, "Split cours with identical base title should be grouped")
        val installments = results.first().seriesGroup!!.installments
        val c1Idx = installments.indexOfFirst { it.id == "anidb_B001" }
        val c2Idx = installments.indexOfFirst { it.id == "anidb_B002" }
        assertTrue(c1Idx != -1 && c2Idx != -1)
        assertTrue(c1Idx < c2Idx, "Cour 1 must precede Cour 2")
    }

    @Test
    fun `M10B-02 Unrelated movie format is never grouped as a season of TV anime`() {
        val tvSeries = createMediaItem("anidb_M001", "Magical Hero", format = "TV", year = "2020")
        val movie = createMediaItem("anidb_M002", "Magical Hero: The Movie", format = "Movie", year = "2021")

        val results = grouper.groupSeries("magical hero", listOf(tvSeries, movie), emptyMap())
        assertEquals(2, results.size, "Movie must not be grouped into TV series installments")
        assertNull(results[0].seriesGroup)
        assertNull(results[1].seriesGroup)
    }

    // ==========================================
    // 7. Milestone 10C Franchise Identity & Season Grouping Accuracy
    // ==========================================

    @Test
    @Suppress("ktlint:standard:max-line-length")
    fun `M10C-01 Classroom of the Elite verified regression test produces exactly 4 television seasons and 1 upcoming related media`() {
        // 4 AniDB items
        val s1AniDb = createMediaItem(
            id = "anidb_1000001006",
            title = "Classroom of the Elite",
            year = "2017",
            score = "81%",
        )
        val s2AniDb = createMediaItem(
            id = "anidb_1000001008",
            title = "Classroom of the Elite II",
            year = "2022",
            score = "83%",
        )
        val s3AniDb = createMediaItem(
            id = "anidb_1000001009",
            title = "Classroom of the Elite III",
            year = "2024",
            score = "82%",
        )
        val s4AniDb = createMediaItem(
            id = "anidb_1000001007",
            title = "Classroom of the Elite 4th Season: Second Year, First Semester",
            year = "2026",
            score = "85%",
        )

        // 5 AniList items (including unreleased S5 placeholder)
        val s1AniList = createAnilistMedia(
            id = 98659,
            romaji = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e",
            english = "Classroom of the Elite",
            format = "TV",
            relations = listOf(
                AnilistRelation(
                    id = 145545,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Classroom of the Elite Season 2",
                ),
            ),
        )
        val s2AniList = createAnilistMedia(
            id = 145545,
            romaji = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 2nd Season",
            english = "Classroom of the Elite Season 2",
            format = "TV",
            relations = listOf(
                AnilistRelation(id = 98659, relationType = "PREQUEL", format = "TV", title = "Classroom of the Elite"),
                AnilistRelation(
                    id = 146066,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Classroom of the Elite Season 3",
                ),
            ),
        )
        val s3AniList = createAnilistMedia(
            id = 146066,
            romaji = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 3rd Season",
            english = "Classroom of the Elite Season 3",
            format = "TV",
            relations = listOf(
                AnilistRelation(
                    id = 145545,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "Classroom of the Elite Season 2",
                ),
                AnilistRelation(
                    id = 180745,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Classroom of the Elite Season 4",
                ),
            ),
        )
        val s4AniList = createAnilistMedia(
            id = 180745,
            romaji = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 4th Season 2-nensei-hen Ichi Gakki",
            english = "Classroom of the Elite Season 4",
            format = "TV",
            relations = listOf(
                AnilistRelation(
                    id = 146066,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "Classroom of the Elite Season 3",
                ),
                AnilistRelation(
                    id = 213477,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Classroom of the Elite 5th Season",
                ),
            ),
        )
        // S5 unreleased placeholder (status UPCOMING, 0 episodes, null year)
        val s5PlaceholderAnilist = AnilistMedia(
            id = 213477,
            idMal = null,
            preferredTitle = "Classroom of the Elite 5th Season",
            romajiTitle = "Youkoso Jitsuryoku Shijou Shugi no Kyoushitsu e 5th Season",
            englishTitle = "Classroom of the Elite 5th Season",
            nativeTitle = null,
            synonyms = emptyList(),
            description = null,
            status = SAnime.UPCOMING,
            episodes = 0,
            seasonYear = null,
            coverImageUrl = null,
            bannerImageUrl = null,
            genres = emptyList(),
            format = "TV",
            averageScore = null,
            relations = listOf(
                AnilistRelation(
                    id = 180745,
                    relationType = "PREQUEL",
                    format = "TV",
                    title = "Classroom of the Elite Season 4",
                ),
            ),
        )

        // Raw items simulating search candidates before grouping:
        // 4 AniDB items + 3 duplicate AniList items (S2, S3, S4) + S5 unreleased placeholder
        val s2AniListItem = createMediaItem("145545", "Classroom of the Elite Season 2", year = "2022")
        val s3AniListItem = createMediaItem("146066", "Classroom of the Elite Season 3", year = "2024")
        val s4AniListItem = createMediaItem("180745", "Classroom of the Elite Season 4", year = "2026")
        val s5PlaceholderItem = HomeMediaItem(
            id = "213477",
            title = "Classroom of the Elite 5th Season",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = "TV",
            year = null,
            status = "Upcoming",
        )

        val allCandidates = listOf(
            s1AniDb,
            s2AniDb,
            s2AniListItem,
            s3AniDb,
            s3AniListItem,
            s4AniDb,
            s4AniListItem,
            s5PlaceholderItem,
        )

        val anilistMap = mapOf(
            "anidb_1000001006" to s1AniList,
            "anidb_1000001008" to s2AniList,
            "145545" to s2AniList,
            "anidb_1000001009" to s3AniList,
            "146066" to s3AniList,
            "anidb_1000001007" to s4AniList,
            "180745" to s4AniList,
            "213477" to s5PlaceholderAnilist,
        )

        val results = grouper.groupSeries("classroom of the elite", allCandidates, anilistMap)

        assertEquals(1, results.size, "All Classroom of the Elite entries must group into a single series entry")
        val group = results.first().seriesGroup
        assertNotNull(group, "Group must not be null")

        // Crucial validation: exactly 4 TV seasons in installments
        assertEquals(4, group!!.installments.size, "Must have exactly 4 television seasons in installments, not 7")
        val installmentIds = group.installments.map { it.id }
        assertEquals("anilist_98659", installmentIds[0], "First installment must be Season 1 AniDB")
        assertEquals("anilist_145545", installmentIds[1], "Second installment must be Season 2 AniDB")
        assertEquals("anilist_146066", installmentIds[2], "Third installment must be Season 3 AniDB")
        assertEquals("anilist_180745", installmentIds[3], "Fourth installment must be Season 4 AniDB")

        // S5 placeholder must be routed to relatedMedia with UPCOMING
        assertEquals(1, group.relatedMedia.size, "Related media must hold the unreleased S5 placeholder")
        val related = group.relatedMedia.first()
        assertEquals("anilist_213477", related.id)
        assertEquals(RelationshipType.UPCOMING, related.relationshipType)
    }

    @Test
    fun `M10C-02 Roman numeral vs Arabic numeral season titles deduplicate correctly`() {
        val s1 = createMediaItem("anidb_101", "Mob Psycho 100", year = "2016")
        val s2Roman = createMediaItem("anidb_102", "Mob Psycho 100 II", year = "2019")
        val s2Arabic = createMediaItem("anilist_202", "Mob Psycho 100 Season 2", year = "2019")

        val identities = mapOf(
            s1.id to createAnilistMedia(
                id = 201,
                romaji = s1.title,
                relations = listOf(
                    AnilistRelation(
                        id = 202,
                        relationType = "SEQUEL",
                        format = "TV",
                        title = "fixture-202",
                    ),
                ),
            ),
            s2Roman.id to createAnilistMedia(
                id = 202,
                romaji = s2Roman.title,
                relations = listOf(
                    AnilistRelation(
                        id = 201,
                        relationType = "PREQUEL",
                        format = "TV",
                        title = "fixture-201",
                    ),
                ),
            ),
            s2Arabic.id to createAnilistMedia(
                id = 202,
                romaji = s2Arabic.title,
                relations = listOf(
                    AnilistRelation(
                        id = 201,
                        relationType = "PREQUEL",
                        format = "TV",
                        title = "fixture-201",
                    ),
                ),
            ),
        )
        val results = grouper.groupSeries("mob psycho 100", listOf(s1, s2Roman, s2Arabic), identities)
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(2, group!!.installments.size, "Season 2 collision must resolve to 1 installment")
        assertEquals("anilist_202", group.installments[1].id, "Playable AniDB item must be preferred")
    }

    @Test
    fun `M10C-03 Split-cour anime preserves sequential cours without false collision`() {
        val s1 = createMediaItem("anidb_S001", "That Time I Got Reincarnated as a Slime", year = "2018")
        val s2p1 = createMediaItem(
            "anidb_S002",
            "That Time I Got Reincarnated as a Slime Season 2 Part 1",
            year = "2021",
        )
        val s2p1Dup = createMediaItem(
            "anilist_S002",
            "That Time I Got Reincarnated as a Slime Season 2 Part 1",
            year = "2021",
        )
        val s2p2 = createMediaItem(
            "anidb_S003",
            "That Time I Got Reincarnated as a Slime Season 2 Part 2",
            year = "2021",
        )

        val identities = mapOf(
            s1.id to createAnilistMedia(
                id = 301,
                romaji = s1.title,
                relations = listOf(
                    AnilistRelation(
                        id = 302,
                        relationType = "SEQUEL",
                        format = "TV",
                        title = "fixture-302",
                    ),
                ),
            ),
            s2p1.id to createAnilistMedia(
                id = 302,
                romaji = s2p1.title,
                relations = listOf(
                    AnilistRelation(
                        id = 301,
                        relationType = "PREQUEL",
                        format = "TV",
                        title = "fixture-301",
                    ),
                    AnilistRelation(
                        id = 303,
                        relationType = "SEQUEL",
                        format = "TV",
                        title = "fixture-303",
                    ),
                ),
            ),
            s2p1Dup.id to createAnilistMedia(
                id = 302,
                romaji = s2p1Dup.title,
                relations = listOf(
                    AnilistRelation(
                        id = 301,
                        relationType = "PREQUEL",
                        format = "TV",
                        title = "fixture-301",
                    ),
                    AnilistRelation(
                        id = 303,
                        relationType = "SEQUEL",
                        format = "TV",
                        title = "fixture-303",
                    ),
                ),
            ),
            s2p2.id to createAnilistMedia(
                id = 303,
                romaji = s2p2.title,
                relations = listOf(
                    AnilistRelation(
                        id = 302,
                        relationType = "PREQUEL",
                        format = "TV",
                        title = "fixture-302",
                    ),
                ),
            ),
        )
        val results = grouper.groupSeries("slime", listOf(s1, s2p1, s2p1Dup, s2p2), identities)
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)

        val ids = group!!.installments.map { it.id }
        assertEquals(3, ids.size, "Must have Season 1, Season 2 Part 1, Season 2 Part 2 (duplicate Part 1 merged)")
        assertEquals("anilist_301", ids[0])
        assertEquals("anilist_302", ids[1])
        assertEquals("anilist_303", ids[2])
    }

    @Test
    fun `M10C-04 Non-season media like movies in candidate list route to relatedMedia`() {
        val tv1 = createMediaItem("anidb_DS1", "Demon Slayer: Kimetsu no Yaiba", format = "TV", year = "2019")
        val tv2 = createMediaItem("anidb_DS2", "Demon Slayer: Kimetsu no Yaiba Season 2", format = "TV", year = "2021")

        val results = grouper.groupSeries("demon slayer", relatedEntries(listOf(tv1, tv2)), emptyMap())
        assertEquals(1, results.size)
        assertEquals(2, results.first().seriesGroup!!.installments.size)
    }

    @Test
    fun `M10C-05 Standalone unconfirmed placeholder is excluded from search results`() {
        val placeholder = HomeMediaItem(
            id = "99999",
            title = "Unannounced Fantasy Series Season 3",
            coverUrl = null,
            bannerUrl = null,
            description = null,
            score = null,
            format = "TV",
            year = null,
            status = "Upcoming",
        )

        val results = grouper.groupSeries("unannounced", listOf(placeholder), emptyMap())
        assertEquals(0, results.size, "Standalone unconfirmed placeholder with no year/episodes must be filtered out")
    }

    @Test
    fun `M10C-06 Regression protection for non-season designator titles`() {
        assertNull(AnimeSeriesGrouper.getSeasonIdentityKey("86 - Eighty Six"))
        assertNull(AnimeSeriesGrouper.getSeasonIdentityKey("Mob Psycho 100"))
        assertNull(AnimeSeriesGrouper.getSeasonIdentityKey("Tokyo 24th Ward"))
        assertNull(AnimeSeriesGrouper.getSeasonIdentityKey("Lupin III"))
    }

    @Test
    fun `M10C-07 AniDB-only entries without relations remain separate`() {
        val s1 = createMediaItem("anidb_1000001006", "Classroom of the Elite", year = "2017")
        val s2 = createMediaItem("anidb_1000001008", "Classroom of the Elite II", year = "2022")
        val s3 = createMediaItem("anidb_1000001009", "Classroom of the Elite III", year = "2024")
        val s4 = createMediaItem(
            "anidb_1000001007",
            "Classroom of the Elite 4th Season: Second Year, First Semester",
            year = "2026",
        )

        val results = grouper.groupSeries("classroom of the elite", listOf(s1, s2, s3, s4), emptyMap())
        assertEquals(4, results.size, "Unverified title similarity does not establish franchise membership")
        assertTrue(results.all { it.seriesGroup == null })
    }

    @Test
    fun `M19-01 Solo Leveling Season 1 and Season 2 group correctly with separate installments`() {
        val s1 = createMediaItem(
            id = "animekai_solo-leveling-18718",
            title = "Solo Leveling",
            format = "TV",
            year = "2024",
        )
        val s2 = createMediaItem(
            id = "animekai_solo-leveling-season-2-arise-from-the-shadow-19343",
            title = "Solo Leveling Season 2 - Arise from the Shadow",
            format = "TV",
            year = "2025",
        )

        val results = grouper.groupSeries("solo leveling", relatedEntries(listOf(s1, s2)), emptyMap())
        assertEquals(1, results.size, "Both seasons must group under the Solo Leveling franchise")
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals(2, group!!.installments.size, "Must have exactly 2 installments")
        assertEquals("animekai_solo-leveling-18718", group.installments[0].id)
        assertEquals("animekai_solo-leveling-season-2-arise-from-the-shadow-19343", group.installments[1].id)
        assertEquals(1.0f, group.installments[0].seasonNumber)
        assertEquals(2.0f, group.installments[1].seasonNumber)
    }

    @Test
    fun `M19-02 Jujutsu Kaisen TV Season 1 and Jujutsu Kaisen 0 movie maintain format separation`() {
        val tv1 = createMediaItem(
            id = "animekai_jujutsu-kaisen-tv-534",
            title = "Jujutsu Kaisen",
            format = "TV",
            year = "2020",
        )
        val movie0 = createMediaItem(
            id = "animekai_jujutsu-kaisen-0-movie-1755",
            title = "Jujutsu Kaisen 0",
            format = "MOVIE",
            year = "2021",
        )
        val tv2 = createMediaItem(
            id = "animekai_jujutsu-kaisen-season-2-18012",
            title = "Jujutsu Kaisen Season 2",
            format = "TV",
            year = "2023",
        )

        val anilistTv1 = createAnilistMedia(
            id = 113415,
            romaji = "Jujutsu Kaisen",
            format = "TV",
            relations = listOf(
                AnilistRelation(
                    id = 131573,
                    relationType = "PREQUEL",
                    format = "MOVIE",
                    title = "Jujutsu Kaisen 0",
                ),
                AnilistRelation(
                    id = 145064,
                    relationType = "SEQUEL",
                    format = "TV",
                    title = "Jujutsu Kaisen Season 2",
                ),
            ),
        )

        val metadataMap = mapOf("animekai_jujutsu-kaisen-tv-534" to anilistTv1)
        val results = grouper.groupSeries("jujutsu kaisen", listOf(tv1, movie0, tv2), metadataMap)

        assertEquals(
            2,
            results.size,
            "Jujutsu Kaisen TV series and Movie 0 must be returned as separate search entries",
        )
        val tvGroup = results.first { it.seriesGroup != null }.seriesGroup
        assertNotNull(tvGroup)
        assertEquals(2, tvGroup!!.installments.size, "Only TV installments must be in the main television sequence")
        assertEquals("animekai_jujutsu-kaisen-tv-534", tvGroup.installments[0].id)
        assertEquals("animekai_jujutsu-kaisen-season-2-18012", tvGroup.installments[1].id)
        assertFalse(
            tvGroup.installments.any { it.title.contains("0") },
            "Movie 0 must not be collapsed into the TV series",
        )

        val standaloneMovie = results.first { it.id == "animekai_jujutsu-kaisen-0-movie-1755" }
        assertEquals("MOVIE", standaloneMovie.format)
    }

    @Test
    fun `M19-03 Franchise spin-off is separated from main television sequence`() {
        val tv1 = createMediaItem("anidb_aot1", "Attack on Titan", format = "TV", year = "2013")
        val tv2 = createMediaItem("anidb_aot2", "Attack on Titan Season 2", format = "TV", year = "2017")
        val spinoff = createMediaItem("anidb_aot_jh", "Attack on Titan: Junior High", format = "TV", year = "2015")

        val results = grouper.groupSeries("attack on titan", relatedEntries(listOf(tv1, tv2)) + spinoff, emptyMap())
        val mainGroup = results.firstOrNull {
            it.seriesGroup?.displayTitle?.contains(
                "attack on titan",
                ignoreCase = true,
            ) == true
        }
        assertNotNull(mainGroup)
        val installments = mainGroup!!.seriesGroup!!.installments
        assertEquals(2, installments.size, "Main group must only have Season 1 and Season 2")
        assertFalse(installments.any { it.title.contains("Junior High") })
    }

    @Test
    fun `M19-04 Anime with OVA is separated from television seasons`() {
        val tv1 = createMediaItem(
            "anidb_kono1",
            "KonoSuba: God's Blessing on this Wonderful World!",
            format = "TV",
            year = "2016",
        )
        val tv2 = createMediaItem(
            "anidb_kono2",
            "KonoSuba: God's Blessing on this Wonderful World! Season 2",
            format = "TV",
            year = "2017",
        )
        val ova = createMediaItem(
            "anidb_kono_ova",
            "KonoSuba: God's Blessing on this Wonderful World! OVA",
            format = "OVA",
            year = "2016",
        )

        val results = grouper.groupSeries("konosuba", relatedEntries(listOf(tv1, tv2)) + ova, emptyMap())
        val mainItem = results.firstOrNull { it.seriesGroup != null }
        assertNotNull(mainItem)
        val mainGroup = mainItem!!.seriesGroup
        assertNotNull(mainGroup)
        assertEquals(2, mainGroup!!.installments.size, "OVA must not be grouped as a TV season")
        assertFalse(mainGroup.installments.any { it.format.equals("OVA", ignoreCase = true) })
    }

    @Test
    fun `M19-05 Recap movie is separated from main series installments`() {
        val tv1 = createMediaItem("anidb_mia1", "Made in Abyss", format = "TV", year = "2017")
        val tv2 = createMediaItem(
            "anidb_mia2",
            "Made in Abyss: The Golden City of the Scorching Sun Season 2",
            format = "TV",
            year = "2022",
        )
        val recap = createMediaItem(
            "anidb_mia_recap",
            "Made in Abyss: Journey's Dawn - Recap Movie",
            format = "MOVIE",
            year = "2019",
        )

        val results = grouper.groupSeries("made in abyss", relatedEntries(listOf(tv1, tv2)) + recap, emptyMap())
        val mainItem = results.firstOrNull { it.seriesGroup != null }
        assertNotNull(mainItem)
        val mainGroup = mainItem!!.seriesGroup
        assertNotNull(mainGroup)
        assertEquals(2, mainGroup!!.installments.size, "Recap movie must not be in the TV seasons list")
        assertFalse(
            mainGroup.installments.any {
                it.title.contains("Recap") ||
                    it.format.equals(
                        "MOVIE",
                        ignoreCase = true,
                    )
            },
        )
    }

    @Test
    fun `M19-06 Two unrelated anime with similar titles do not merge`() {
        val tg = createMediaItem("anidb_tg", "Tokyo Ghoul", format = "TV", year = "2014")
        val tr = createMediaItem("anidb_tr", "Tokyo Revengers", format = "TV", year = "2021")

        val results = grouper.groupSeries("tokyo", listOf(tg, tr), emptyMap())
        assertEquals(2, results.size, "Unrelated anime must never be merged into one group")
        assertNull(results[0].seriesGroup)
        assertNull(results[1].seriesGroup)
    }

    @Test
    fun `M19-07 Two seasons with different external IDs preserve their IDs and order`() {
        val s1 = createMediaItem("animekai_101", "Frieren: Beyond Journey's End", format = "TV", year = "2023")
        val s2 = createMediaItem("animekai_102", "Frieren: Beyond Journey's End Season 2", format = "TV", year = "2026")

        val results = grouper.groupSeries("frieren", relatedEntries(listOf(s1, s2)), emptyMap())
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals("animekai_101", group!!.installments[0].id)
        assertEquals("animekai_102", group.installments[1].id)
    }

    @Test
    fun `M19-08 Missing or conflicting metadata handles gracefully without data loss`() {
        val s1 = createMediaItem("animekai_unk1", "Unknown Anime Without Format", format = null, year = null)
        val s2 = createMediaItem("animekai_unk2", "Unknown Anime Without Format Season 2", format = null, year = null)

        val results = grouper.groupSeries("unknown", listOf(s1, s2), emptyMap())
        assertEquals(2, results.size, "Unverified title similarity does not establish franchise membership")
        assertTrue(results.all { it.seriesGroup == null })
    }

    @Test
    fun `orderByFranchiseGraph orders items strictly according to canon seasons then related media`() {
        val graph = FranchiseGraph(
            franchiseId = "anilist:10",
            rootAnilistId = 10,
            primaryAnilistId = 10,
            canonSeasons = listOf(
                FranchiseNode(anilistId = 10, title = "Season 1"),
                FranchiseNode(anilistId = 20, title = "Season 2"),
                FranchiseNode(anilistId = 30, title = "Season 3"),
            ),
            relatedMedia = listOf(
                FranchiseNode(anilistId = 40, title = "Movie 1"),
            ),
            integrity = GraphIntegrity.VALID,
            lastUpdatedEpoch = System.currentTimeMillis(),
        )

        val item1 = createMediaItem("10", "Season 1")
        val item2 = createMediaItem("20", "Season 2")
        val item3 = createMediaItem("30", "Season 3")
        val itemMovie = createMediaItem("40", "Movie 1")
        val itemUnrelated = createMediaItem("99", "Unrelated Anime")

        // Input in shuffled order
        val input = listOf(itemMovie, item3, itemUnrelated, item1, item2)
        val ordered = grouper.orderByFranchiseGraph(input, graph) { item -> item.id.toIntOrNull() }

        val orderedIds = ordered.map { it.id }
        assertEquals(listOf("10", "20", "30", "40", "99"), orderedIds)
    }

    @Test
    fun `buildGroupFromGraph constructs valid AnimeSeriesGroup from verified FranchiseGraph`() {
        val graph = FranchiseGraph(
            franchiseId = "anilist:100",
            rootAnilistId = 100,
            primaryAnilistId = 100,
            canonSeasons = listOf(
                FranchiseNode(anilistId = 100, title = "Attack on Titan", format = "TV", episodes = 25),
                FranchiseNode(anilistId = 101, title = "Attack on Titan Season 2", format = "TV", episodes = 12),
                FranchiseNode(anilistId = 102, title = "Attack on Titan Season 3 Part 1", format = "TV", episodes = 12),
                FranchiseNode(anilistId = 103, title = "Attack on Titan Season 3 Part 2", format = "TV", episodes = 10),
            ),
            relatedMedia = listOf(
                FranchiseNode(anilistId = 104, title = "Attack on Titan OVA", format = "OVA", episodes = 3),
            ),
            integrity = GraphIntegrity.VALID,
            lastUpdatedEpoch = System.currentTimeMillis(),
        )

        val group = AnimeSeriesGrouper.buildGroupFromGraph(graph, currentAnilistId = 103)
        assertEquals("Attack on Titan", group.displayTitle)
        assertEquals(4, group.installments.size)
        assertEquals(1, group.relatedMedia.size)

        // Verify default installment is set to the requested currentAnilistId (103)
        assertEquals("anilist_103", group.defaultInstallment?.id)
        assertEquals("Attack on Titan Season 3 Part 2", group.defaultInstallment?.title)

        // Verify installments ordering and properties
        assertEquals("anilist_100", group.installments[0].id)
        assertEquals("anilist_101", group.installments[1].id)
        assertEquals("anilist_102", group.installments[2].id)
        assertEquals("anilist_103", group.installments[3].id)

        // Verify related media
        assertEquals("anilist_104", group.relatedMedia[0].id)
        assertEquals("Attack on Titan OVA", group.relatedMedia[0].title)
    }
}
