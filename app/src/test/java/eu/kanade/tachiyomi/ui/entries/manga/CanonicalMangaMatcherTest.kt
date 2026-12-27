package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.SManga
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.domain.entries.manga.model.Manga

class CanonicalMangaMatcherTest {

    private fun blinkMasterTarget() = Manga.create().copy(
        title = "Blink Master of the Magic Academy",
        author = "Milhi Eun",
        artist = "Yu Seo",
    )

    private fun candidate(
        url: String,
        title: String,
        author: String? = null,
        artist: String? = null,
    ) = SManga.create().apply {
        this.url = url
        this.title = title
        this.author = author
        this.artist = artist
    }

    @Test
    fun `matches Blink Master of the Magic Academy to Magic Academys Genius Blinker with romanized creators`() {
        val target = blinkMasterTarget()
        val asuraEntry = candidate(
            url = "/series/magic-academys-genius-blinker",
            title = "Magic Academy's Genius Blinker",
            author = "Eunmilhi",
            artist = "Seoyu",
        )

        assertTrue(CanonicalMangaMatcher.creatorsCompatible(target, asuraEntry))
        val outcome = CanonicalMangaMatcher.matchProviderOutcome(target, listOf(asuraEntry))
        assertTrue(outcome is MangaMatchOutcome.Matched)
        assertEquals(asuraEntry.url, (outcome as MangaMatchOutcome.Matched).candidate.url)
        assertEquals(asuraEntry.url, CanonicalMangaMatcher.matchProvider(target, listOf(asuraEntry))?.url)
        assertTrue(CanonicalMangaMatcher.verifyDetailsCompatible(target, asuraEntry))
    }

    @Test
    fun `creator matching accepts concatenated and reversed romanizations and rejects different creators`() {
        val target = blinkMasterTarget()

        assertTrue(
            CanonicalMangaMatcher.creatorsCompatible(
                target,
                candidate("/1", "Any", author = "Eunmilhi"),
            ),
        )
        assertTrue(
            CanonicalMangaMatcher.creatorsCompatible(
                target,
                candidate("/2", "Any", artist = "Seoyu"),
            ),
        )
        assertTrue(
            CanonicalMangaMatcher.creatorsCompatible(
                target,
                candidate("/3", "Any", author = "Eun Milhi"),
            ),
        )
        assertFalse(
            CanonicalMangaMatcher.creatorsCompatible(
                target,
                candidate("/4", "Any", author = "Completely Different", artist = "Someone Else"),
            ),
        )
        assertNull(
            CanonicalMangaMatcher.matchProvider(
                target,
                listOf(
                    candidate(
                        url = "/bad",
                        title = "Magic Academy's Genius Blinker",
                        author = "Wrong Author",
                        artist = "Wrong Artist",
                    ),
                ),
            ),
        )
    }

    @Test
    fun `edition safety rejects light novel, web novel, spin-off, oneshot, anthology, doujinshi, and fanbook`() {
        val target = blinkMasterTarget()
        val forbiddenEditions = listOf(
            "Magic Academy's Genius Blinker (Light Novel)",
            "Magic Academy's Genius Blinker [Web Novel]",
            "Magic Academy's Genius Blinker Spin-Off",
            "Magic Academy's Genius Blinker Oneshot",
            "Magic Academy's Genius Blinker Anthology",
            "Magic Academy's Genius Blinker Doujinshi",
            "Magic Academy's Genius Blinker Fanbook",
        )
        for ((index, editionTitle) in forbiddenEditions.withIndex()) {
            val edition = candidate("/ed/$index", editionTitle, author = "Eunmilhi", artist = "Seoyu")
            assertNull(
                "Expected rejection for $editionTitle",
                CanonicalMangaMatcher.matchProvider(target, listOf(edition)),
            )
            assertFalse(
                "Expected verifyDetailsCompatible false for $editionTitle",
                CanonicalMangaMatcher.verifyDetailsCompatible(target, edition),
            )
        }
    }

    @Test
    fun `stem-only ambiguity returns Ambiguous outcome with candidates and exact tier still wins`() {
        val target = Manga.create().copy(title = "Blink Master of the Magic Academy")
        val stemA = candidate("/a", "Magic Academy's Genius Blinker")
        val stemB = candidate("/b", "Magic Academy's Shadow Blinker")

        val ambiguous = CanonicalMangaMatcher.matchProviderOutcome(target, listOf(stemA, stemB))
        assertTrue(ambiguous is MangaMatchOutcome.Ambiguous)
        assertEquals(2, (ambiguous as MangaMatchOutcome.Ambiguous).candidates.size)

        val exact = candidate("/exact", "Blink Master of the Magic Academy")
        val exactWin = CanonicalMangaMatcher.matchProviderOutcome(target, listOf(stemA, stemB, exact))
        assertTrue(exactWin is MangaMatchOutcome.Matched)
        assertEquals("/exact", (exactWin as MangaMatchOutcome.Matched).candidate.url)
    }

    @Test
    fun `query builder deduplicates, filters non-Latin synonyms, adds keyword fallback, and caps at 4`() {
        val built = MangaSourceSearchQueries.build(
            primaryTitle = "Blink Master of the Magic Academy",
            englishTitle = "Blink Master of the Magic Academy",
            romajiTitle = "Mabeophakgyo-ui Cheonjae Jeommyeolja",
            synonyms = listOf("마법학교 천재 점멸자", "   ", "Magic Academy's Genius Blinker"),
        )
        assertEquals(
            listOf(
                "Blink Master of the Magic Academy",
                "Mabeophakgyo-ui Cheonjae Jeommyeolja",
                "Magic Academy's Genius Blinker",
                "Magic Academy",
            ),
            built,
        )

        val capped = MangaSourceSearchQueries.build(
            primaryTitle = "Primary One Two Three",
            englishTitle = "English Alias",
            romajiTitle = "Romaji Alias",
            synonyms = listOf("Syn 1", "Syn 2", "Syn 3"),
        )
        assertEquals(4, capped.size)
        assertEquals("Primary One Two Three", capped.first())
    }

    @Test
    fun `search cascade stops early on exact query 1 hit and falls back on query 1 miss`() = runBlocking {
        val target = blinkMasterTarget()
        val exact = candidate("/exact", target.title, author = "Milhi Eun")
        val askedExact = mutableListOf<String>()
        val sourceExact = mockk<CatalogueSource>()
        every { sourceExact.getFilterList() } returns FilterList()
        coEvery { sourceExact.getSearchManga(1, any(), any()) } answers {
            val q = secondArg<String>()
            askedExact.add(q)
            MangasPage(listOf(exact), false)
        }

        val queries = MangaSourceSearchQueries.build(
            primaryTitle = target.title,
            romajiTitle = "Mabeophakgyo-ui Cheonjae Jeommyeolja",
            synonyms = listOf("Magic Academy's Genius Blinker"),
        )
        val exactOutcome = MangaSourceSearchQueries.searchWithCascade(
            source = sourceExact,
            queries = queries,
            target = target,
            verifiedAliases = listOf("Magic Academy's Genius Blinker"),
        )
        assertTrue(exactOutcome is MangaMatchOutcome.Matched)
        assertEquals(listOf(target.title), askedExact)

        val askedFallback = mutableListOf<String>()
        val asura = candidate(
            "/asura",
            "Magic Academy's Genius Blinker",
            author = "Eunmilhi",
            artist = "Seoyu",
        )
        val noise = candidate("/noise", "Unrelated Academy Comic")
        val sourceFallback = mockk<CatalogueSource>()
        every { sourceFallback.getFilterList() } returns FilterList()
        coEvery { sourceFallback.getSearchManga(1, any(), any()) } answers {
            val q = secondArg<String>()
            askedFallback.add(q)
            when (q) {
                target.title -> MangasPage(listOf(noise), false)
                "Magic Academy" -> MangasPage(listOf(asura, noise), false)
                else -> MangasPage(emptyList(), false)
            }
        }

        val fallbackQueries = MangaSourceSearchQueries.build(
            primaryTitle = target.title,
            romajiTitle = "Mabeophakgyo-ui Cheonjae Jeommyeolja",
        )
        val fallbackOutcome = MangaSourceSearchQueries.searchWithCascade(
            source = sourceFallback,
            queries = fallbackQueries,
            target = target,
        )
        assertTrue(fallbackOutcome is MangaMatchOutcome.Matched)
        assertEquals("/asura", (fallbackOutcome as MangaMatchOutcome.Matched).candidate.url)
        assertEquals(3, askedFallback.size)
        assertTrue(askedFallback.size <= MangaSourceSearchQueries.MAX_AUTO_QUERIES)
    }

    @Test
    fun `search cascade caps at 4 queries and returns accumulated deduplicated candidates when unmatched`() =
        runBlocking {
            val target = Manga.create().copy(title = "Unique Unmatched Title Here")
            val asked = mutableListOf<String>()
            val source = mockk<CatalogueSource>()
            every { source.getFilterList() } returns FilterList()
            coEvery { source.getSearchManga(1, any(), any()) } answers {
                val q = secondArg<String>()
                asked.add(q)
                MangasPage(
                    listOf(
                        candidate("/shared", "Different Comic"),
                        candidate("/$q", "Another Comic $q"),
                    ),
                    false,
                )
            }

            val queries = listOf("q1", "q2", "q3", "q4", "q5", "q6")
            val outcome = MangaSourceSearchQueries.searchWithCascade(source, queries, target)
            assertEquals(listOf("q1", "q2", "q3", "q4"), asked)
            assertTrue(outcome is MangaMatchOutcome.NotFound)
            val returned = (outcome as MangaMatchOutcome.NotFound).candidates
            assertEquals(5, returned.size)
            assertEquals(returned.map { it.url }.toSet().size, returned.size)
        }

    @Test
    fun `subtitle prefix query and stem ratio handle real scanlation title variants`() {
        val queries = MangaSourceSearchQueries.build(primaryTitle = "Solo Leveling: Ragnarok")
        assertTrue(queries.contains("Solo Leveling: Ragnarok"))
        assertTrue(queries.contains("Solo Leveling"))

        val target = Manga.create().copy(title = "The Survival Academy")
        val variant = candidate("/surv", "The Surviving Academy")
        val outcome = CanonicalMangaMatcher.matchProviderOutcome(target, listOf(variant))
        assertTrue(outcome is MangaMatchOutcome.Matched)
        assertEquals("/surv", (outcome as MangaMatchOutcome.Matched).candidate.url)
    }

    @Test
    fun `search cascade stops immediately on HTTP 429 or 403 block without spamming`() = runBlocking {
        val target = Manga.create().copy(title = "Blocked Title Here")
        val asked = mutableListOf<String>()
        val source = mockk<CatalogueSource>()
        every { source.getFilterList() } returns FilterList()
        coEvery { source.getSearchManga(1, any(), any()) } answers {
            asked.add(secondArg())
            throw eu.kanade.tachiyomi.network.HttpException(429)
        }
        val outcome = MangaSourceSearchQueries.searchWithCascade(
            source = source,
            queries = listOf("q1", "q2", "q3", "q4"),
            target = target,
        )
        assertEquals(listOf("q1"), asked)
        assertTrue(outcome is MangaMatchOutcome.NotFound)
    }

    @Test
    fun `last first comma format matches first last without splitting into single-word creators`() {
        val target = Manga.create().copy(title = "Berserk", author = "Kentaro Miura")
        val commaCandidate = candidate("/berserk", "Berserk", author = "Miura, Kentaro")
        assertTrue(CanonicalMangaMatcher.creatorsCompatible(target, commaCandidate))
        assertTrue(CanonicalMangaMatcher.verifyDetailsCompatible(target, commaCandidate))
        assertEquals("/berserk", CanonicalMangaMatcher.matchProvider(target, listOf(commaCandidate))?.url)

        // Must NOT split "Miura, Kentaro" into separate single-word creators.
        val falseSurnameTarget = Manga.create().copy(title = "Berserk", author = "Miura, Kentaro")
        assertFalse(
            CanonicalMangaMatcher.creatorsCompatible(
                falseSurnameTarget,
                candidate("/wrong1", "Berserk", author = "Someone Kentaro"),
            ),
        )
        assertFalse(
            CanonicalMangaMatcher.creatorsCompatible(
                falseSurnameTarget,
                candidate("/wrong2", "Berserk", author = "Koji Miura"),
            ),
        )

        // Multi-creator lists still split cleanly.
        val deathNote = Manga.create().copy(title = "Death Note", author = "Tsugumi Ohba, Takeshi Obata")
        assertTrue(
            CanonicalMangaMatcher.creatorsCompatible(
                deathNote,
                candidate("/dn1", "Death Note", author = "Obata, Takeshi"),
            ),
        )
        assertTrue(
            CanonicalMangaMatcher.creatorsCompatible(
                deathNote,
                candidate("/dn2", "Death Note", author = "Tsugumi Ohba"),
            ),
        )

        // Genuinely contradictory creators remain strictly rejected.
        val onePiece = Manga.create().copy(title = "One Piece", author = "Eiichiro Oda")
        assertFalse(
            CanonicalMangaMatcher.creatorsCompatible(
                onePiece,
                candidate("/op-bad", "One Piece", author = "Masashi Kishimoto"),
            ),
        )
    }

    @Test
    fun `creator role suffixes are stripped before comparison`() {
        val target = Manga.create().copy(title = "Frieren", author = "Kanehito Yamada")
        val variants = listOf(
            "Kanehito Yamada (Story)",
            "Yamada, Kanehito (Original Story)",
            "Kanehito Yamada (Author)",
            "Kanehito Yamada [Artist]",
            "Kanehito Yamada (Story), Tsukasa Abe (Art)",
        )
        for (authorStr in variants) {
            val cand = candidate("/frieren", "Frieren", author = authorStr)
            assertTrue("Expected compatible for $authorStr", CanonicalMangaMatcher.creatorsCompatible(target, cand))
            assertTrue(
                "Expected verifyDetailsCompatible true for $authorStr",
                CanonicalMangaMatcher.verifyDetailsCompatible(target, cand),
            )
        }
    }

    @Test
    fun `NFKD diacritics and Japanese romanization variants match safely`() {
        val tokyoTarget = Manga.create().copy(title = "Tōkyō Ghoul", author = "Sui Ishida")
        assertEquals(
            "/tg1",
            CanonicalMangaMatcher.matchProvider(
                tokyoTarget,
                listOf(candidate("/tg1", "Toukyou Ghoul", author = "Sui Ishida")),
            )?.url,
        )
        assertEquals(
            "/tg2",
            CanonicalMangaMatcher.matchProvider(
                tokyoTarget,
                listOf(candidate("/tg2", "Tokyo Ghoul", author = "Sui Ishida")),
            )?.url,
        )

        val creatorTarget = Manga.create().copy(title = "Fire Force", author = "Atsushi Ōkubo")
        assertTrue(
            CanonicalMangaMatcher.creatorsCompatible(
                creatorTarget,
                candidate("/ff", "Fire Force", author = "Okubo, Atsushi"),
            ),
        )

        // Short English words must not falsely fold ("yo" != "you", "or" != "our").
        val shortTarget = Manga.create().copy(title = "Our")
        assertNull(CanonicalMangaMatcher.matchProvider(shortTarget, listOf(candidate("/or", "Or"))))
    }

    @Test
    fun `corroborated author, canonical title in description, and startYear auto-match`() {
        val target = Manga.create().copy(
            title = "Frieren: Beyond Journey's End",
            author = "Kanehito Yamada",
            artist = "Tsukasa Abe",
        )
        val identity = CanonicalMangaIdentity(
            englishTitle = "Frieren: Beyond Journey's End",
            romajiTitle = "Sousou no Frieren",
            nativeTitle = "葬送のフリーレン",
            synonyms = listOf("Frieren at the Funeral"),
            startYear = 2020,
        )
        val renamedWithAltAndYear = SManga.create().apply {
            url = "/series/renamed-elf"
            title = "The Elf Mage's Journey"
            author = "Yamada, Kanehito (Story)"
            description = """
                Alternative Titles: Sousou no Frieren / 葬送のフリーレン
                Released: 2020
                After a ten-year quest to defeat the Demon King...
            """.trimIndent()
        }
        val outcomeWithYear = CanonicalMangaMatcher.matchProviderOutcome(
            target = target,
            candidates = listOf(renamedWithAltAndYear),
            identity = identity,
        )
        assertTrue(outcomeWithYear is MangaMatchOutcome.Matched)
        assertEquals("/series/renamed-elf", (outcomeWithYear as MangaMatchOutcome.Matched).candidate.url)
        assertTrue(
            CanonicalMangaMatcher.verifyDetailsCompatible(
                target = target,
                details = renamedWithAltAndYear,
                identity = identity,
            ),
        )

        // Extension omitting year still auto-matches on author + canonical title in description.
        val renamedNoYear = SManga.create().apply {
            url = "/series/renamed-no-year"
            title = "The Elf Mage's Journey"
            author = "Yamada, Kanehito"
            description = "Native: 葬送のフリーレン\nAn elf mage walks the world."
        }
        assertTrue(
            CanonicalMangaMatcher.matchProviderOutcome(
                target = target,
                candidates = listOf(renamedNoYear),
                identity = identity,
            ) is MangaMatchOutcome.Matched,
        )

        // Contradictory edition marker still rejected even when description lists canonical title.
        val novelRenamed = renamedWithAltAndYear.copy().apply {
            url = "/series/novel"
            title = "The Elf Mage's Journey (Light Novel)"
        }
        assertNull(
            CanonicalMangaMatcher.matchProvider(
                target = target,
                candidates = listOf(novelRenamed),
                identity = identity,
            ),
        )
        assertFalse(
            CanonicalMangaMatcher.verifyDetailsCompatible(
                target = target,
                details = novelRenamed,
                identity = identity,
            ),
        )
    }

    @Test
    fun `startYear disambiguates same-title series and tolerates 1-year offset`() {
        val target = Manga.create().copy(title = "Shadow Realm", author = "Akira Sato")
        val identity = CanonicalMangaIdentity(startYear = 2022)
        val oldSeries = SManga.create().apply {
            url = "/old"
            title = "Shadow Realm (2018)"
            author = "Akira Sato"
        }
        val matchingSeries = SManga.create().apply {
            url = "/new"
            title = "Shadow Realm"
            author = "Akira Sato"
            description = "Published: 2022"
        }
        val disambiguated = CanonicalMangaMatcher.matchProviderOutcome(
            target = target,
            candidates = listOf(oldSeries, matchingSeries),
            identity = identity,
        )
        assertTrue(disambiguated is MangaMatchOutcome.Matched)
        assertEquals("/new", (disambiguated as MangaMatchOutcome.Matched).candidate.url)

        // 1-year JP volume vs magazine serialization offset is tolerated.
        val offsetOneYear = SManga.create().apply {
            url = "/offset"
            title = "Shadow Realm (2023)"
            author = "Akira Sato"
        }
        assertEquals(
            "/offset",
            CanonicalMangaMatcher.matchProvider(
                target = target,
                candidates = listOf(offsetOneYear),
                identity = identity,
            )?.url,
        )
    }

    @Test
    fun `nativeTitle is appended as trailing fallback query when cap not filled`() {
        val queries = MangaSourceSearchQueries.build(
            primaryTitle = "Frieren",
            romajiTitle = "Sousou no Frieren",
            nativeTitle = "葬送のフリーレン",
        )
        assertEquals(listOf("Frieren", "Sousou no Frieren", "葬送のフリーレン"), queries)

        val capped = MangaSourceSearchQueries.build(
            primaryTitle = "Title One",
            englishTitle = "Title Two",
            romajiTitle = "Title Three",
            synonyms = listOf("Title Four"),
            nativeTitle = "葬送のフリーレン",
        )
        assertEquals(4, capped.size)
        assertFalse(capped.contains("葬送のフリーレン"))
    }
}
