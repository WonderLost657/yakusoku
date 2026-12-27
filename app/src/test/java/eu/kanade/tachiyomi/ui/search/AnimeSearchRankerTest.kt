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

import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AnimeSearchRankerTest {

    private lateinit var ranker: AnimeSearchRanker

    @BeforeEach
    fun setUp() {
        ranker = AnimeSearchRanker()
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

    @Test
    fun `M8A-01 Exact canonical-title match ranks first`() {
        val exactMatch = createMediaItem("anidb_1", "Naruto")
        val sequel = createMediaItem("anidb_2", "Naruto: Shippuden")
        val movie = createMediaItem("anidb_3", "Naruto the Movie: Ninja Clash in the Land of Snow", format = "Movie")
        val spinOff = createMediaItem("anidb_4", "Boruto: Naruto Next Generations")

        val candidates = listOf(movie, spinOff, sequel, exactMatch)
        val ranked = ranker.rankAndFilter("Naruto", candidates)

        assertEquals(4, ranked.size)
        assertEquals("Naruto", ranked[0].title, "Exact canonical match must rank first")
        assertEquals(exactMatch.id, ranked[0].id)
    }

    @Test
    fun `M8A-02 Exact alternate-title match is recognized and ranks above prefix and token matches`() {
        val aot = createMediaItem(
            id = "anidb_101",
            title = "Attack on Titan",
            alternateTitles = listOf("Shingeki no Kyojin", "進撃の巨人"),
        )
        val juniorHigh = createMediaItem(
            id = "anidb_102",
            title = "Attack on Titan: Junior High",
            alternateTitles = listOf("Shingeki! Kyojin Chuugakkou"),
        )
        val unrelated = createMediaItem("anidb_103", "One Piece")

        val candidates = listOf(juniorHigh, aot, unrelated)
        val ranked = ranker.rankAndFilter("Shingeki no Kyojin", candidates)

        // Unrelated must be filtered out
        assertEquals(2, ranked.size)
        assertEquals("Attack on Titan", ranked[0].title, "Exact alternate title match must rank first")
        assertEquals("Attack on Titan: Junior High", ranked[1].title)
    }

    @Test
    fun `M8A-03 Prefix matches rank above weaker partial and token matches`() {
        val prefixMatch = createMediaItem("anidb_201", "Sword Art Online: Alicization")
        val tokenMatch = createMediaItem("anidb_202", "Accel World feat. Sword Art Online")
        val unrelated = createMediaItem("anidb_203", "Black Clover")

        val candidates = listOf(tokenMatch, prefixMatch, unrelated)
        val ranked = ranker.rankAndFilter("Sword Art Online", candidates)

        assertEquals(2, ranked.size)
        assertEquals("Sword Art Online: Alicization", ranked[0].title, "Prefix match must rank above token match")
        assertEquals("Accel World feat. Sword Art Online", ranked[1].title)
    }

    @Test
    fun `M8A-04 Unrelated titles are filtered out completely`() {
        val target = createMediaItem("anidb_301", "Death Note")
        val unrelated1 = createMediaItem("anidb_302", "Bleach")
        val unrelated2 = createMediaItem("anidb_303", "Dragon Ball Z")
        val unrelated3 = createMediaItem("anidb_304", "Fullmetal Alchemist")

        val candidates = listOf(unrelated1, target, unrelated2, unrelated3)
        val ranked = ranker.rankAndFilter("Death Note", candidates)

        assertEquals(1, ranked.size)
        assertEquals("Death Note", ranked[0].title)
    }

    @Test
    fun `M8A-05 Small spelling mistakes match when confidence is high`() {
        val naruto = createMediaItem("anidb_401", "Naruto")
        val bleach = createMediaItem("anidb_402", "Bleach")

        // Transposition typo "nartuo" -> "naruto"
        val rankedTransposition = ranker.rankAndFilter("nartuo", listOf(bleach, naruto))
        assertEquals(1, rankedTransposition.size)
        assertEquals("Naruto", rankedTransposition[0].title)

        // Missing character typo "attak on titan" -> "Attack on Titan"
        val aot = createMediaItem("anidb_403", "Attack on Titan")
        val rankedDeletion = ranker.rankAndFilter("attak on titan", listOf(bleach, aot))
        assertEquals(1, rankedDeletion.size)
        assertEquals("Attack on Titan", rankedDeletion[0].title)
    }

    @Test
    fun `M8A-06 Short queries do not produce excessive fuzzy matches`() {
        val onePiece = createMediaItem("anidb_501", "One Piece")
        val onePunch = createMediaItem("anidb_502", "One-Punch Man")
        val oreOre = createMediaItem("anidb_503", "Ore Monogatari!!")
        val bone = createMediaItem("anidb_504", "Bone: The Anime")

        // Query "one" is 3 chars: fuzzy distance 1 (matching "ore" or "bone") must be disabled!
        val candidates = listOf(oreOre, bone, onePiece, onePunch)
        val ranked = ranker.rankAndFilter("one", candidates)

        // Only titles that actually start with or contain "one" as a word/prefix are valid
        assertTrue(ranked.any { it.title == "One Piece" })
        assertTrue(ranked.any { it.title == "One-Punch Man" })
        assertFalse(ranked.any { it.title == "Ore Monogatari!!" }, "Short query must not fuzzy match 'ore'")
        assertFalse(ranked.any { it.title == "Bone: The Anime" }, "Short query must not fuzzy match 'bone'")
    }

    @Test
    fun `M8A-07 Case, whitespace, and punctuation differences are handled correctly`() {
        val steinsGate = createMediaItem("anidb_601", "Steins;Gate")

        // Various punctuation and casing representations
        val variations = listOf("steins gate", "Steins;Gate", "STEINS;GATE", "steins-gate", "  steins ; gate  ")
        for (query in variations) {
            val eval = ranker.evaluate(query, steinsGate)
            assertEquals(
                AnimeSearchRanker.MatchTier.EXACT_CANONICAL,
                eval.tier,
                "Query '$query' should be an EXACT_CANONICAL match for Steins;Gate",
            )
        }
    }

    @Test
    fun `M8A-08 Empty queries behave correctly and preserve candidates`() {
        val item1 = createMediaItem("anidb_701", "Title A")
        val item2 = createMediaItem("anidb_702", "Title B")
        val candidates = listOf(item1, item2)

        val rankedEmpty = ranker.rankAndFilter("", candidates)
        assertEquals(2, rankedEmpty.size)

        val rankedWhitespace = ranker.rankAndFilter("   ", candidates)
        assertEquals(2, rankedWhitespace.size)
    }

    @Test
    fun `M8A-09 Deduplication preserves AniDB provider ID and enriches alternate titles`() {
        val anidbItem = createMediaItem("anidb_1000", "Frieren: Beyond Journey's End")
        val anilistItem = createMediaItem(
            id = "8000",
            title = "Frieren: Beyond Journey's End",
            alternateTitles = listOf("Sousou no Frieren", "葬送のフリーレン"),
        )

        val normAniDb = ranker.normalizeCompact(anidbItem.title)
        val normAniList = ranker.normalizeCompact(anilistItem.title)
        assertEquals(normAniDb, normAniList, "Normalized titles must match for identical show")

        // Searching by alternate title matches the canonical AniDB show
        val enriched = anidbItem.copy(alternateTitles = anilistItem.alternateTitles)
        val ranked = ranker.rankAndFilter("Sousou no Frieren", listOf(enriched))

        assertEquals(1, ranked.size)
        assertEquals("anidb_1000", ranked[0].id, "Provider ID must be preserved")
        assertEquals("Frieren: Beyond Journey's End", ranked[0].title)
    }

    @Test
    fun `M8A-10 Remakes, movies, and spin-offs are not incorrectly merged`() {
        val fma2003 = createMediaItem("anidb_901", "Fullmetal Alchemist", year = "2003")
        val fmab2009 = createMediaItem("anidb_902", "Fullmetal Alchemist: Brotherhood", year = "2009")
        val movie =
            createMediaItem("anidb_903", "Fullmetal Alchemist: The Movie - Conqueror of Shamballa", format = "Movie")

        assertNotEquals(ranker.normalizeCompact(fma2003.title), ranker.normalizeCompact(fmab2009.title))
        assertNotEquals(ranker.normalizeCompact(fmab2009.title), ranker.normalizeCompact(movie.title))

        // All 3 remain distinct search results for "Fullmetal Alchemist"
        val ranked = ranker.rankAndFilter("Fullmetal Alchemist", listOf(movie, fmab2009, fma2003))

        assertEquals(3, ranked.size)
        // 2003 is exact canonical match -> ranks #1
        assertEquals("Fullmetal Alchemist", ranked[0].title)
        assertEquals("anidb_901", ranked[0].id)
        // Brotherhood is prefix match -> ranks #2
        assertEquals("Fullmetal Alchemist: Brotherhood", ranked[1].title)
        // Movie is prefix match with Movie format -> ranks #3
        assertEquals("Fullmetal Alchemist: The Movie - Conqueror of Shamballa", ranked[2].title)
    }

    @Test
    fun `M8A-11 Sorting is deterministic across repeated runs with identical inputs`() {
        val item1 = createMediaItem("anidb_1", "Hunter x Hunter")
        val item2 = createMediaItem("anidb_2", "Hunter x Hunter (2011)")
        val item3 = createMediaItem("anidb_3", "Hunter x Hunter: Phantom Rouge", format = "Movie")
        val candidates = listOf(item3, item2, item1)

        val run1 = ranker.rankAndFilter("Hunter x Hunter", candidates).map { it.id }
        val run2 = ranker.rankAndFilter("Hunter x Hunter", candidates).map { it.id }
        val run3 = ranker.rankAndFilter("Hunter x Hunter", candidates).map { it.id }

        assertEquals(run1, run2)
        assertEquals(run2, run3)
        assertEquals("anidb_1", run1[0], "Exact canonical match must consistently rank first")
    }

    @Test
    fun `M8A-12 Pagination and slicing remain correct after ranking and filtering`() {
        val target = createMediaItem("anidb_10", "Bleach")
        val movie1 = createMediaItem("anidb_11", "Bleach the Movie: Memories of Nobody", format = "Movie")
        val movie2 = createMediaItem("anidb_12", "Bleach the Movie: The DiamondDust Rebellion", format = "Movie")
        val unrelated = createMediaItem("anidb_13", "Naruto")

        val candidates = listOf(unrelated, movie2, target, movie1)
        val ranked = ranker.rankAndFilter("Bleach", candidates)

        // 3 valid items, 1 filtered
        assertEquals(3, ranked.size)
        val pagedFirstTwo = ranked.take(2)
        assertEquals(2, pagedFirstTwo.size)
        assertEquals("Bleach", pagedFirstTwo[0].title)
    }

    @Test
    fun `M8A-13 An empty filtered result produces an empty list safely`() {
        val item1 = createMediaItem("anidb_1", "Naruto")
        val item2 = createMediaItem("anidb_2", "Bleach")
        val candidates = listOf(item1, item2)

        val result = ranker.rankAndFilter("xyznonexistenttitle123456", candidates)
        assertTrue(result.isEmpty(), "Unmatched query must return empty list without crashing")
    }

    @Test
    fun `M8A-14 TV format outranks Movie format within the same match tier`() {
        val movie = createMediaItem("anidb_2001", "Frieren: Beyond Journey's End Movie", format = "Movie")
        val tvSeries = createMediaItem("anidb_2002", "Frieren: Beyond Journey's End Series", format = "TV")

        val ranked = ranker.rankAndFilter("Frieren: Beyond Journey's End", listOf(movie, tvSeries))
        assertEquals(2, ranked.size)
        assertEquals(tvSeries.id, ranked[0].id, "TV format must outrank Movie format within prefix matches")
    }

    @Test
    fun `diacritics and ou-o romanization rank exact match first`() {
        val tokyoGhoul = createMediaItem(
            id = "anidb_3001",
            title = "Tokyo Ghoul",
            alternateTitles = listOf("Tōkyō Ghoul", "東京喰種"),
        )
        val frieren = createMediaItem(
            id = "anidb_3002",
            title = "Frieren: Beyond Journey's End",
            alternateTitles = listOf("Sousou no Frieren", "葬送のフリーレン"),
        )
        val noise = createMediaItem("anidb_3003", "Tokyo Revengers")

        for (query in listOf("Tokyo Ghoul", "Toukyou Ghoul", "Tōkyō Ghoul")) {
            val ranked = ranker.rankAndFilter(query, listOf(noise, tokyoGhoul))
            assertEquals("anidb_3001", ranked.first().id, "Query '$query' should rank Tokyo Ghoul first")
        }

        for (query in listOf("Sousou no Frieren", "Sōsō no Frieren", "Soso no Frieren")) {
            val ranked = ranker.rankAndFilter(query, listOf(noise, frieren))
            assertEquals("anidb_3002", ranked.first().id, "Query '$query' should rank Frieren first")
        }
    }

    @Test
    fun `latin diacritic folding preserves kana dakuten and handakuten`() {
        val dakuten = ranker.normalizeCompact("がぎぐげご")
        val plain = ranker.normalizeCompact("かきくけこ")
        assertNotEquals(dakuten, plain, "Kana dakuten must not be stripped during diacritic folding")
        assertEquals("がぎぐげご", dakuten)
        assertEquals("tokyo", ranker.normalizeCompact("Tōkyō"))
    }

    @Test
    fun `multi-word fuzzy matching evaluates alternate titles`() {
        val frieren = createMediaItem(
            id = "anidb_4001",
            title = "Frieren: Beyond Journey's End",
            alternateTitles = listOf("Sousou no Frieren"),
        )
        val unrelated = createMediaItem("anidb_4002", "One Piece")

        // Typos in the romaji alternate title ("sosou" -> "sousou", "freren" -> "frieren")
        val ranked = ranker.rankAndFilter("sosou no freren", listOf(unrelated, frieren))
        assertEquals(1, ranked.size)
        assertEquals("anidb_4001", ranked.single().id)
    }
}
