package eu.kanade.tachiyomi.ui.search

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.toDomain
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.franchise.FRANCHISE_CACHE_KEY
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphTraverser
import tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity
import tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.isFranchiseGraphFresh
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import tachiyomi.domain.source.anime.service.AnimeSourceManager

@OptIn(ExperimentalCoroutinesApi::class)
class FranchiseGroupingReliabilityTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val media =
        json.parseToJsonElement(requireNotNull(javaClass.getResource("/milestone30-returner.json")).readText())
            .jsonObject.getValue("data").jsonObject.getValue("Page").jsonObject.getValue("media").jsonArray
            .map { json.decodeFromJsonElement<AnilistMediaDto>(it).toDomain() }
    private fun item(m: AnilistMedia, title: String = m.preferredTitle) = HomeMediaItem(
        id = m.id.toString(), title = title, coverUrl = null, bannerUrl = null, description = null,
        score = null, format = m.format, year = m.seasonYear?.toString(), status = null, anilistId = m.id,
    )
    private fun api() = mockk<AnilistMetadataService> {
        coEvery { getAnimeById(any()) } answers { media.singleOrNull { it.id == firstArg<Int>() } }
    }

    @Test fun `reported TV installments group through inspected sequel edges despite Special in the title`() {
        val results = AnimeSeriesGrouper().groupSeries(
            "A Returner's Magic Should Be Special",
            media.map(::item),
            media.associateBy { it.id.toString() },
        )
        assertEquals(1, results.size)
        assertEquals(listOf(163142, 172192), results.single().seriesGroup!!.installments.map { it.canonicalAnilistId })
    }

    @Test fun `production traversal preserves both TV seasons rather than classifying the title as a special`() =
        runTest {
            val graph = FranchiseGraphTraverser(api()).traverse(163142)
            assertEquals(listOf(163142, 172192), graph.canonSeasons.map { it.anilistId })
        }

    @Test fun `production search reconciles independent provider entries with AniList franchise identity`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val api = api()
            coEvery { api.searchAnime(any(), any(), any()) } returns media
            val source = mockk<AnimeHttpSource> {
                every { id } returns 12345L
                every { getFilterList() } returns AnimeFilterList()
                coEvery {
                    getSearchAnime(
                        any(),
                        any(),
                        any(),
                    )
                } returns AnimesPage(
                    media.map { m ->
                        SAnime.create().apply {
                            url = "fixture/provider-${m.id}"
                            title = m.preferredTitle
                            status = SAnime.COMPLETED
                        }
                    },
                    false,
                )
            }
            coEvery { api.getCuratedAnime(any(), any(), any()) } returns emptyList()
            val sources = mockk<AnimeSourceManager>()
            every { sources.getOnlineSources() } returns listOf(source)
            every { sources.get(any()) } returns source
            val model = SearchScreenModel(
                initialQuery = "A Returner's Magic Should Be Special",
                anilistMetadataService = api,
                sourceManager = sources,
                networkToLocalAnime = mockk<NetworkToLocalAnime>(),
                ioDispatcher =
                dispatcher,
                scope = this,
            )
            advanceUntilIdle()
            assertEquals(2, model.state.value.results.size)
            assertTrue(model.state.value.results.all { it.seriesGroup == null })
        } finally {
            Dispatchers.resetMain()
        }
    }
    private val evaluation =
        json.parseToJsonElement(requireNotNull(javaClass.getResource("/milestone30-franchises.json")).readText())
            .jsonObject
    private val catalog =
        evaluation.getValue("media").jsonArray.map { json.decodeFromJsonElement<AnilistMediaDto>(it).toDomain() }
    private val cases = evaluation.getValue("cases").jsonArray.map { it.jsonObject }

    @TestFactory fun `inspected franchise evaluation`() = cases.map { case ->
        dynamicTest(case.getValue("name").jsonPrimitive.content) {
            val expected = case.getValue("selectableIds").jsonArray.map { it.jsonPrimitive.int }.toSet()
            val candidates = catalog.filter { it.id in expected }.map(::item)
            val results = AnimeSeriesGrouper().groupSeries("", candidates, catalog.associateBy { it.id.toString() })
            assertEquals(1, results.size, "False split for ${case["name"]}")
            val actual = results.single().seriesGroup?.installments?.mapNotNull { it.canonicalAnilistId }?.toSet()
                ?: setOf(results.single().anilistId)
            assertEquals(expected, actual, "Incorrect canonical membership for ${case["name"]}")
        }
    }

    @Test fun `combined diverse catalog has no false merges or false splits`() {
        val expected = cases.map { case ->
            case.getValue("selectableIds").jsonArray.map { it.jsonPrimitive.int }.toSet()
        }
        val ids = expected.flatten().toSet()
        val rows = AnimeSeriesGrouper().groupSeries(
            "",
            catalog.filter { it.id in ids }.map(::item),
            catalog.associateBy { it.id.toString() },
        )
        val actual = rows.map { row ->
            row.seriesGroup?.installments?.mapNotNull { it.canonicalAnilistId }?.toSet()
                ?: setOf(row.anilistId)
        }
        val splits = expected.count { group -> actual.none { it == group } }
        val merges = actual.count { group -> expected.count { known -> group.any { it in known } } > 1 }
        println(
            "Franchise evaluation: ${expected.size} cases, ${ids.size} selectable IDs, false splits=$splits, false " +
                "merges=$merges",
        )
        assertEquals(0, splits)
        assertEquals(0, merges)
    }

    @Test fun `alternate English Romaji and Japanese titles retain one verified group`() {
        for (title in listOf(media[0].preferredTitle, media[0].romajiTitle!!, media[0].nativeTitle!!)) {
            val rows = AnimeSeriesGrouper().groupSeries(
                title,
                media.map { item(it, it.nativeTitle!!) },
                media.associateBy { it.id.toString() },
            )
            assertEquals(1, rows.size)
            assertEquals(163142, rows.single().seriesGroup!!.defaultInstallment!!.canonicalAnilistId)
            assertTrue(rows.single().seriesGroup!!.installments.first().alternateTitles.contains(media[0].nativeTitle))
        }
    }

    @Test fun `secondary relation never turns adaptation into a canonical installment`() = runTest {
        val graph = FranchiseGraphTraverser(api()).traverse(163142)
        assertFalse(graph.canonSeasons.any { it.anilistId == 105393 })
        assertTrue(graph.relatedMedia.any { it.anilistId == 105393 })
    }

    @Test fun `an incomplete persisted graph remains readable but cannot suppress refresh`() = runTest {
        val partial = FranchiseGraphTraverser(api()).traverse(163142, maxDepth = 0)
        val anime = tachiyomi.domain.entries.anime.model.Anime.create().withFranchiseGraph(partial)
        assertEquals(GraphIntegrity.INCOMPLETE, anime.getFranchiseGraph()!!.integrity)
        assertFalse(anime.isFranchiseGraphFresh())
    }

    @Test fun `candidate cache does not merge distinct identities with an identical title`() {
        val repo = eu.kanade.tachiyomi.ui.discovery.CandidateCatalogRepository(api(), mockk(), Dispatchers.Unconfined)
        val a = item(media[0])
        val b = item(media[1], a.title)
        repo.addCandidates(listOf(a, b))
        assertEquals(setOf(163142, 172192), repo.getCandidates().map { it.anilistId }.toSet())
        repo.addCandidates(listOf(a.copy(description = "enriched")))
        assertEquals(2, repo.getCandidatesCount())
    }

    @Test fun `undated sequel remains upcoming without creating an extra selectable season`() = runTest {
        val announced = media[1].copy(status = SAnime.UPCOMING, episodes = null, seasonYear = null, startDate = null)
        val rows = AnimeSeriesGrouper().groupSeries(
            "",
            listOf(media[0], announced).map(::item),
            listOf(media[0], announced).associateBy { it.id.toString() },
        )
        assertEquals(1, rows.single().seriesGroup!!.installments.size)
        assertEquals(172192, rows.single().seriesGroup!!.relatedMedia.single().canonicalAnilistId)
    }

    @Test fun `split cours preserve one season with separately identifiable parts`() {
        val split = catalog.filter { it.id in setOf(108511, 116742) }
        assertEquals(2, split.size)
        val rows = AnimeSeriesGrouper().groupSeries("", split.map(::item), split.associateBy { it.id.toString() })
        assertEquals(1, rows.size)
        assertEquals(
            setOf(108511, 116742),
            rows.single().seriesGroup!!.installments.map { it.canonicalAnilistId }.toSet(),
        )
        assertEquals(2, rows.single().seriesGroup!!.installments.map { it.id }.distinct().size)
    }

    @Test fun `Home Search and Details project identical verified installment identities`() = runTest {
        val canonical = AnimeSeriesGrouper.buildGroupFromGraph(FranchiseGraphTraverser(api()).traverse(163142))
        val rows = AnimeSeriesGrouper().groupSeries("", media.map(::item), media.associateBy { it.id.toString() })
        assertEquals(
            canonical.installments.map { it.canonicalAnilistId },
            rows.single().seriesGroup!!.installments.map { it.canonicalAnilistId },
        )
        assertEquals(canonical.seasonCountLabel, rows.single().seriesGroup!!.seasonCountLabel)
    }

    private fun searchModel(
        api: AnilistMetadataService,
        query: String,
        dispatcher: kotlinx.coroutines.CoroutineDispatcher,
        scope: CoroutineScope,
        provider: List<SAnime> = emptyList(),
    ): SearchScreenModel {
        val source = mockk<AnimeHttpSource> {
            every { id } returns 12345L
            every { getFilterList() } returns AnimeFilterList()
            coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(provider, false)
        }
        coEvery { api.getCuratedAnime(any(), any(), any()) } returns emptyList()
        val sources = mockk<AnimeSourceManager>()
        every { sources.getOnlineSources() } returns listOf(source)
        every { sources.get(any()) } returns source
        return SearchScreenModel(
            query,
            api,
            sources,
            mockk(),
            ioDispatcher = dispatcher,
            scope = scope,
        )
    }

    @Test fun `missing initial AniList identities reconcile after asynchronous metadata arrives`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = CompletableDeferred<List<AnilistMedia>>()
            val service = api()
            coEvery { service.searchAnime(any(), any(), any()) } coAnswers { gate.await() }
            val providers = media.map { m ->
                SAnime.create().apply {
                    url = "fixture/${m.id}"
                    title = m.preferredTitle
                }
            }
            val model = searchModel(service, "A Returner's Magic Should Be Special", dispatcher, this, providers)
            runCurrent()
            assertTrue(model.state.value.isLoading)
            gate.complete(media)
            advanceUntilIdle()
            assertEquals(2, model.state.value.results.size)
            assertTrue(model.state.value.results.all { it.seriesGroup == null })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `search presents verified installment independently without background sequel expansion`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val service = api()
            coEvery { service.searchAnime(any(), any(), any()) } returns listOf(media[0])
            val model = searchModel(service, "A Returner's Magic Should Be Special", dispatcher, this)
            advanceUntilIdle()
            assertEquals(1, model.state.value.results.size)
            assertNull(model.state.value.results.single().seriesGroup)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `stale search cannot overwrite a newer franchise search`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gate = CompletableDeferred<List<AnilistMedia>>()
            val service = api()
            val other = catalog.single { it.id == 199029 }
            coEvery { service.searchAnime("Returner", any(), any()) } coAnswers { gate.await() }
            coEvery { service.searchAnime("Rent-a-Girlfriend", any(), any()) } returns listOf(other)
            val model = searchModel(service, "Returner", dispatcher, this)
            runCurrent()
            model.updateQuery("Rent-a-Girlfriend")
            advanceTimeBy(351)
            runCurrent()
            gate.complete(listOf(media[0]))
            advanceUntilIdle()
            assertEquals("Rent-a-Girlfriend", model.state.value.query)
            assertFalse(model.state.value.results.any { row -> row.anilistId == 163142 })
            assertTrue(model.state.value.results.any { row -> row.anilistId == 199029 })
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test fun `similar names without a canonical edge cannot merge verified franchises`() {
        val unrelated = catalog.single { it.id == 3470 }
        val first = media[0].copy(relations = emptyList())
        val rows = AnimeSeriesGrouper().groupSeries(
            "",
            listOf(first, unrelated).map(::item),
            listOf(first, unrelated).associateBy { it.id.toString() },
        )
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.seriesGroup == null })
    }

    @Test fun `Japanese provider title resolves only to its inspected canonical installment`() = runTest {
        val graph = FranchiseGraphTraverser(api()).traverse(163142)
        val source = mockk<AnimeHttpSource> {
            every { getFilterList() } returns AnimeFilterList()
            coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(
                listOf(
                    SAnime.create().apply {
                        title = media[1].nativeTitle!!
                        url = "fixture/japanese-season2"
                    },
                ),
                false,
            )
        }
        assertEquals("fixture/japanese-season2", FranchiseIdentity.resolveSeason(graph, 163142, 172192, source).url)
    }

    @Test fun `synonym shared by both inspected seasons cannot prove a provider installment identity`() = runTest {
        val shared = media[0].allTitles().intersect(media[1].allTitles().toSet()).single()
        val graph = FranchiseGraphTraverser(api()).traverse(163142)
        val source = mockk<AnimeHttpSource> {
            every { getFilterList() } returns AnimeFilterList()
            coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(
                listOf(
                    SAnime.create().apply {
                        title = shared
                        url = "fixture/ambiguous-season"
                    },
                ),
                false,
            )
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { FranchiseIdentity.resolveSeason(graph, 163142, 172192, source) }
        }
    }

    @Test fun `legacy valid graph that excluded the Special TV sequel is invalidated on upgrade`() = runTest {
        val full = FranchiseGraphTraverser(api()).traverse(163142)
        val legacy = full.copy(
            canonSeasons = full.canonSeasons.take(1),
            relatedMedia = full.relatedMedia + full.canonSeasons.drop(1),
        )
        val anime = tachiyomi.domain.entries.anime.model.Anime.create().withFranchiseGraph(legacy)
        val container = anime.memo.getValue(FRANCHISE_CACHE_KEY).jsonObject.toMutableMap()
        container["schema_version"] = JsonPrimitive(1)
        val restored =
            anime.copy(
                memo =
                JsonObject(anime.memo.toMutableMap().apply { put(FRANCHISE_CACHE_KEY, JsonObject(container)) }),
            )
        assertEquals(GraphIntegrity.VALID, legacy.integrity)
        assertNull(restored.getFranchiseGraph())
        assertFalse(restored.isFranchiseGraphFresh())
    }
}
