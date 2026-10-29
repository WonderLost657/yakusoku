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
            relations = listOf(AnilistRelation(id = 5002, relationType = "SEQUEL", format = "TV", title = "Jujutsu Kaisen 2nd Season")),
        )
        val s2Anilist = createAnilistMedia(
            id = 5002,
            romaji = "Jujutsu Kaisen 2nd Season",
            relations = listOf(AnilistRelation(id = 5001, relationType = "PREQUEL", format = "TV", title = "Jujutsu Kaisen")),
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
            relations = listOf(AnilistRelation(id = 6002, relationType = "ALTERNATIVE", format = "TV", title = "Steins;Gate 0")),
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
            relations = listOf(AnilistRelation(id = 6102, relationType = "SEQUEL", format = "TV", title = "Clannad: After Story")),
        )
        val s2Anilist = createAnilistMedia(
            id = 6102,
            romaji = "Clannad: After Story",
            relations = listOf(AnilistRelation(id = 6101, relationType = "PREQUEL", format = "TV", title = "Clannad")),
        )

        val results = grouper.groupSeries("clannad", listOf(s1, sequel), mapOf("anidb_2101" to s1Anilist, "anidb_2102" to s2Anilist))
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
    fun `M8B-03 Multiple related entries returned in different upstream orders produce identical deterministic group`() {
        val s1 = createMediaItem("anidb_3001", "Kaguya-sama wa Kokurasetai: Tensai-tachi no Renai Zunousen")
        val s2 = createMediaItem("anidb_3002", "Kaguya-sama wa Kokurasetai? Tensai-tachi no Renai Zunousen Season 2")

        val s1Anilist = createAnilistMedia(
            id = 7001,
            romaji = "Kaguya-sama wa Kokurasetai",
            relations = listOf(AnilistRelation(id = 7002, relationType = "SEQUEL", format = "TV", title = "Kaguya-sama Season 2")),
        )
        val s2Anilist = createAnilistMedia(
            id = 7002,
            romaji = "Kaguya-sama Season 2",
            relations = listOf(AnilistRelation(id = 7001, relationType = "PREQUEL", format = "TV", title = "Kaguya-sama")),
        )
        val anilistMap = mapOf("anidb_3001" to s1Anilist, "anidb_3002" to s2Anilist)

        val forward = grouper.groupSeries("kaguya", listOf(s1, s2), anilistMap)
        val reverse = grouper.groupSeries("kaguya", listOf(s2, s1), anilistMap)

        assertEquals(1, forward.size)
        assertEquals(1, reverse.size)
        assertEquals(forward.first().id, reverse.first().id, "Deterministic primary entry regardless of input order")
        assertEquals(forward.first().seriesGroup!!.installments.map { it.id }, reverse.first().seriesGroup!!.installments.map { it.id })
    }

    @Test
    fun `M8B-04 Duplicate search results for the same underlying AniDB entry are deduplicated`() {
        val entry1 = createMediaItem("anidb_4001", "Naruto")
        val entry2 = createMediaItem("anidb_4001", "Naruto")

        val results = grouper.groupSeries("naruto", listOf(entry1, entry2), emptyMap())
        assertEquals(1, results.size, "Duplicate AniDB IDs must be deduplicated")
    }

    @Test
    fun `M8B-05 Missing or unavailable AniList relations falls back safely to title-based regex`() {
        val s1 = createMediaItem("anidb_5001", "Dr. Stone")
        val s2 = createMediaItem("anidb_5002", "Dr. Stone: Stone Wars Season 2")

        // No AniList metadata provided (e.g. offline or AniList outage)
        val results = grouper.groupSeries("dr stone", listOf(s1, s2), emptyMap())

        assertEquals(1, results.size, "Should group via conservative title structure when AniList is unavailable")
        assertNotNull(results.first().seriesGroup)
        assertEquals(2, results.first().seriesGroup!!.installments.size)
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
            relations = listOf(AnilistRelation(id = 8002, relationType = "SEQUEL", format = "TV", title = "Series A Season 2")),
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
            relations = listOf(AnilistRelation(id = 9501, relationType = "ALTERNATIVE", format = "TV", title = "Fullmetal Alchemist")),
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
            relations = listOf(AnilistRelation(id = 11502, relationType = "SPIN_OFF", format = "TV", title = "Shingeki! Kyojin Chuugakkou")),
        )

        val results = grouper.groupSeries("attack on titan", listOf(aot, juniorHigh), mapOf("anidb_11001" to aotAnilist))
        assertEquals(2, results.size, "Spin-off series must remain independent search results")
    }

    @Test
    fun `M8B-12 Movies related to a series are not grouped as seasons`() {
        val series = createMediaItem("anidb_12001", "Demon Slayer: Kimetsu no Yaiba", format = "TV")
        val movie = createMediaItem("anidb_12002", "Demon Slayer: Kimetsu no Yaiba - The Movie: Mugen Train", format = "MOVIE")

        val seriesAnilist = createAnilistMedia(
            id = 12501,
            romaji = "Kimetsu no Yaiba",
            relations = listOf(AnilistRelation(id = 12502, relationType = "SIDE_STORY", format = "MOVIE", title = "Mugen Train")),
            format = "TV",
        )
        val movieAnilist = createAnilistMedia(
            id = 12502,
            romaji = "Mugen Train",
            format = "MOVIE",
        )

        val results = grouper.groupSeries("demon slayer", listOf(series, movie), mapOf("anidb_12001" to seriesAnilist, "anidb_12002" to movieAnilist))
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
        val a2 = createMediaItem("anidb_15002", "I Got a Cheat Skill in Another World and Became Unrivaled in the Real World, Too", alternateTitles = listOf("Isekai de Cheat Skill"))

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
            relations = listOf(AnilistRelation(id = 16502, relationType = "SEQUEL", format = "TV", title = "Jujutsu Kaisen Season 2")),
        )
        val s2Anilist = createAnilistMedia(
            id = 16502,
            romaji = "Jujutsu Kaisen Season 2",
            relations = listOf(AnilistRelation(id = 16501, relationType = "PREQUEL", format = "TV", title = "Jujutsu Kaisen")),
        )
        val anilistMap = mapOf("anidb_16001" to s1Anilist, "anidb_16002" to s2Anilist)

        val results = grouper.groupSeries("jujutsu kaisen season 2", listOf(s1, s2), anilistMap)
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertNotNull(group!!.defaultInstallment)
        assertEquals("anidb_16002", group.defaultInstallment!!.id, "Query for 'season 2' should set season 2 as defaultInstallment")
    }

    @Test
    fun `M8B-17 Unrelated entries remain visible alongside grouped series`() {
        val s1 = createMediaItem("anidb_17001", "Spy x Family")
        val s2 = createMediaItem("anidb_17002", "Spy x Family Season 2")
        val unrelated = createMediaItem("anidb_17003", "Spy Classroom")

        val results = grouper.groupSeries("spy", listOf(s1, s2, unrelated), emptyMap())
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

        val results = grouper.groupSeries("mob psycho 100", listOf(s1, s2, s3), emptyMap())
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

        val results = grouper.groupSeries("attack on titan", listOf(s1, s2), emptyMap())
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
            relations = listOf(AnilistRelation(id = 21235, relationType = "SEQUEL", format = "TV", title = "KonoSuba 2")),
        )
        val s2Anilist = createAnilistMedia(
            id = 21235,
            romaji = "KonoSuba 2",
            relations = listOf(AnilistRelation(id = 21234, relationType = "PREQUEL", format = "TV", title = "KonoSuba")),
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

        val results = grouper.groupSeries("mob psycho 100 ii", listOf(s1, s2), emptyMap())
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)
        assertEquals("anidb_22002", group!!.defaultInstallmentId, "Query for 'ii' should select installment 2 as default")
    }

    @Test
    fun `M8B-23 Grouping confidence is VERIFIED when metadata present and TITLE_INFERRED when purely regex`() {
        val s1 = createMediaItem("anidb_23001", "Fire Force")
        val s2 = createMediaItem("anidb_23002", "Fire Force Season 2")

        // Without AniList metadata
        val titleOnlyResults = grouper.groupSeries("fire force", listOf(s1, s2), emptyMap())
        assertEquals(GroupingConfidence.TITLE_INFERRED, titleOnlyResults.first().seriesGroup?.confidence)

        // With AniList metadata
        val s1Anilist = createAnilistMedia(
            id = 23501,
            romaji = "Fire Force",
            relations = listOf(AnilistRelation(id = 23502, relationType = "SEQUEL", format = "TV", title = "Fire Force Season 2")),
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
        assertEquals(2, results.size, "Original Pokémon and Pokémon Journeys must remain separate without verified relations")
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
        assertEquals(4, results.size, "All distinct Pokemon franchise entries must remain ungrouped without verified relations")
        results.forEach { assertNull(it.seriesGroup, "No title-based grouping for non-numbered Pokemon entries: ${it.title}") }
    }

    // ==========================================
    // 5. Regression: Bug B – Slime season ordering (Part 1 before Part 2)
    // ==========================================

    @Test
    fun `M10A-BugB-01 Title-based compound season+part parsing orders Part 1 before Part 2`() {
        val s1 = createMediaItem("anidb_T001", "Tensei Slime", year = "2018")
        val s2p1 = createMediaItem("anidb_T002", "Tensei Slime Season 2 Part 1", year = "2021")
        val s2p2 = createMediaItem("anidb_T003", "Tensei Slime Season 2 Part 2", year = "2021")

        val results = grouper.groupSeries("tensei slime", listOf(s1, s2p1, s2p2), emptyMap())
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

        val results = grouper.groupSeries("my show", listOf(s1, s2p1, s2p2, s3), emptyMap())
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
        val s2p1 = createMediaItem("anidb_S002", "That Time I Got Reincarnated as a Slime Season 2 Part 1", year = "2021")
        val s2p2 = createMediaItem("anidb_S003", "That Time I Got Reincarnated as a Slime Season 2 Part 2", year = "2021")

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
        assertEquals(1, results.size)
        val group = results.first().seriesGroup
        assertNotNull(group)

        val installmentIds = group!!.installments.map { it.id }
        val s2p1Index = installmentIds.indexOf("anidb_S002")
        val s2p2Index = installmentIds.indexOf("anidb_S003")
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

        val results = grouper.groupSeries("bleach tybw", listOf(cour1, cour2), emptyMap())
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
}
