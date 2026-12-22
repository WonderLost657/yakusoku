package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.animesource.model.AnimesPage
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.toDomain
import eu.kanade.tachiyomi.ui.entries.anime.model.RelationshipType
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import eu.kanade.tachiyomi.ui.search.AnimeSeriesGrouper
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.franchise.CachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.CatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.EpisodeResolutionEngine
import tachiyomi.domain.entries.anime.model.franchise.FRANCHISE_CACHE_KEY
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphOrdering
import tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphTraverser
import tachiyomi.domain.entries.anime.model.franchise.FranchiseIdentity
import tachiyomi.domain.entries.anime.model.franchise.FranchiseNode
import tachiyomi.domain.entries.anime.model.franchise.FranchiseOffsetCalculator
import tachiyomi.domain.entries.anime.model.franchise.GraphIntegrity
import tachiyomi.domain.entries.anime.model.franchise.ProviderCatalogEntry
import tachiyomi.domain.entries.anime.model.franchise.ProviderEpisode
import tachiyomi.domain.entries.anime.model.franchise.RESOLUTION_CACHE_KEY
import tachiyomi.domain.entries.anime.model.franchise.ResolutionStatus
import tachiyomi.domain.entries.anime.model.franchise.getCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.getFranchiseGraph
import tachiyomi.domain.entries.anime.model.franchise.withCachedCatalogLayout
import tachiyomi.domain.entries.anime.model.franchise.withFranchiseGraph
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId as withProviderAnilistId

class FranchiseIdentityRegressionTest {
    // AniList API snapshot, captured during investigation; provider URLs below are explicit test doubles.
    private val json = Json { ignoreUnknownKeys = true }
    private val media =
        json.parseToJsonElement(requireNotNull(javaClass.getResource("/milestone29-anilist.json")).readText())
            .jsonObject.getValue("data").jsonObject.values.map {
                json.decodeFromJsonElement<AnilistMediaDto>(it)
                    .toDomain()
            }.associateBy { it.id }
    private val coteIds = listOf(98659, 145545, 146066, 180745)
    private fun service() = mockk<AnilistMetadataService> {
        coEvery { getAnimeById(any()) } answers { media[firstArg<Int>()] }
    }
    private suspend fun graph() = FranchiseGraphTraverser(service()).traverse(98659)
    private fun provider(
        title: String,
        url: String = "fixture/provider-entry",
    ) = SAnime.create().apply {
        this.title = title
        this.url = url
    }
    private fun source(results: List<SAnime>) = mockk<AnimeHttpSource> {
        every { getFilterList() } returns AnimeFilterList()
        coEvery { getSearchAnime(any(), any(), any()) } returns AnimesPage(results, false)
    }
    private fun item(id: Int) = media.getValue(id).let { m ->
        HomeMediaItem(
            id = id.toString(), title = m.preferredTitle, coverUrl = null, bannerUrl = null,
            description = null, score = null, format = m.format, year = m.seasonYear?.toString(), status = null,
            anilistId =
            id,
        )
    }

    @Test fun `live fixture retains fifth canonical announcement without making it selectable`() = runTest {
        val g = graph()
        assertEquals(coteIds + 213477, g.canonSeasons.map { it.anilistId })
        assertEquals(coteIds, FranchiseIdentity.selectableSeasons(g).map { it.anilistId })
    }

    @Test fun `search playcard and details normalize the same canonical list`() = runTest {
        val groups = AnimeSeriesGrouper().groupSeries(
            "Classroom of the Elite",
            (coteIds + 213477).map(::item),
            media.mapKeys { it.key.toString() },
        )
        val search = groups.single().seriesGroup!!
        val details = AnimeSeriesGrouper.buildGroupFromGraph(graph(), 98659)
        assertEquals(
            search.installments.map { it.canonicalAnilistId },
            details.installments.map { it.canonicalAnilistId },
        )
        assertEquals(4, details.installments.size)
    }

    @Test fun `announced fifth installment is labeled upcoming`() = runTest {
        val group = AnimeSeriesGrouper.buildGroupFromGraph(graph())
        assertEquals(
            RelationshipType.UPCOMING,
            group.relatedMedia.single { it.canonicalAnilistId == 213477 }.relationshipType,
        )
    }

    @Test fun `related adaptations do not inflate canonical season counts`() = runTest {
        assertTrue(graph().relatedMedia.any { it.anilistId == 94970 })
        assertFalse(FranchiseIdentity.selectableSeasons(graph()).any { it.anilistId == 94970 })
    }

    @Test fun `invalid fifth click fails before searching or fetching unrelated provider entry`() = runTest {
        val src = source(listOf(provider(media.getValue(199029).preferredTitle)))
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                FranchiseIdentity.resolveSeason(
                    graph(),
                    98659,
                    213477,
                    src,
                )
            }
        }
        coVerify(exactly = 0) { src.getSearchAnime(any(), any(), any()) }
    }

    @Test fun `unrelated season five with identical ordinal is rejected`() {
        assertNull(
            FranchiseIdentity.matchProvider(
                listOf(provider("Rent-a-Girlfriend Season 5")),
                213477,
                listOf(media.getValue(213477).preferredTitle),
            ),
        )
    }

    @Test fun `unrelated season five cannot become canonical member`() = runTest {
        assertThrows(IllegalStateException::class.java) {
            FranchiseIdentity.requireSeason(
                runBlocking { graph() },
                98659,
                199029,
            )
        }
    }

    @Test fun `successful season selection resolves verified AniList installment and provider URL`() = runTest {
        val candidate = provider("Classroom of the Elite Season 2", "fixture/cote-s2")
        val result = FranchiseIdentity.resolveSeason(graph(), 98659, 145545, source(listOf(candidate)))
        assertEquals("fixture/cote-s2", result.url)
        assertEquals(145545, FranchiseIdentity.requireSeason(graph(), 98659, 145545).anilistId)
    }

    @Test fun `stable identity survives selector reordering`() = runTest {
        val g = graph()
        val reordered = g.copy(canonSeasons = g.canonSeasons.reversed())
        assertEquals(145545, FranchiseIdentity.requireSeason(reordered, 98659, 145545).anilistId)
    }

    @Test fun `ambiguous duplicate provider catalogs are not automatically selected`() = runTest {
        val candidates = listOf(
            provider("Classroom of the Elite Season 2", "a"),
            provider("Classroom of the Elite Season 2", "b"),
        )
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                FranchiseIdentity.resolveSeason(
                    graph(),
                    98659,
                    145545,
                    source(candidates),
                )
            }
        }
    }

    @Test fun `first unrelated provider result cannot redirect valid selection`() = runTest {
        val candidates = listOf(
            provider("Rent-a-Girlfriend Season 2", "wrong"),
            provider("Classroom of the Elite II", "correct"),
        )
        assertEquals("correct", FranchiseIdentity.resolveSeason(graph(), 98659, 145545, source(candidates)).url)
    }

    @Test fun `confirmed provider identity conflicts reject otherwise exact title`() {
        val candidate = provider("Classroom of the Elite Season 2").also { it.withProviderAnilistId(199029) }
        assertNull(FranchiseIdentity.matchProvider(listOf(candidate), 145545, listOf(candidate.title)))
    }

    @Test fun `duplicate search rows for one provider entry are deduplicated`() {
        val candidate = provider("Classroom of the Elite Season 2")
        assertSame(
            candidate,
            FranchiseIdentity.matchProvider(
                listOf(candidate, candidate),
                145545,
                listOf(candidate.title),
            ),
        )
    }

    @Test fun `cache reopening preserves confirmed identity and normalized season list`() = runTest {
        val anime = Anime.create().withAnilistId(98659).withFranchiseGraph(graph())
        val restored = anime.copy(memo = json.parseToJsonElement(anime.memo.toString()).jsonObject)
        assertEquals(98659, restored.getAnilistId())
        assertEquals(
            coteIds,
            AnimeSeriesGrouper.buildGroupFromGraph(restored.getFranchiseGraph()!!).installments
                .map { it.canonicalAnilistId },
        )
    }

    @Test fun `another franchise cannot restore Classroom season cache`() = runTest {
        assertNull(Anime.create().withAnilistId(199029).withFranchiseGraph(graph()).getFranchiseGraph())
    }

    @Test fun `disconnected stale cache entry is removed by mainline provenance validation`() = runTest {
        val g = graph()
        val contaminated = g.copy(
            canonSeasons = g.canonSeasons +
                FranchiseNode(
                    199029,
                    "Rent-a-Girlfriend Season 5",
                    format = "TV",
                ),
        )
        val restored = Anime.create().withAnilistId(98659).withFranchiseGraph(contaminated).getFranchiseGraph()!!
        assertFalse(restored.canonSeasons.any { it.anilistId == 199029 })
    }

    @Test fun `distinct verified franchises with similar titles cannot merge`() {
        val a = media.getValue(98659)
        val b =
            media.getValue(199029).copy(preferredTitle = "Classroom of the Elite Season 5")
        assertFalse(
            AnimeSeriesGrouper().areVerifiedSeriesInstallments(
                item(a.id),
                item(b.id).copy(title = b.preferredTitle),
                a,
                b,
            ),
        )
    }

    @Test fun `split cour identities retain shared season number and explicit parts`() {
        val nodes = listOf(
            FranchiseNode(1, "Example Season 2 Part 1", sequels = listOf(2)),
            FranchiseNode(2, "Example Season 2 Part 2", prequels = listOf(1)),
        )
        val group = AnimeSeriesGrouper.buildGroupFromGraph(FranchiseGraphOrdering.orderAndValidate(nodes, 1))
        assertEquals(listOf(2f, 2f), group.installments.map { it.seasonNumber })
        assertEquals(2, group.installments.map { it.id }.distinct().size)
    }

    @Test fun `unrelated provider cannot resolve episodes through matching season number`() = runTest {
        val g = graph()
        val catalog = ProviderCatalogEntry(
            "fixture",
            "wrong",
            "Rent-a-Girlfriend Season 2",
            totalEpisodes = 13,
            seasonNumber = 2,
        )
        val result = EpisodeResolutionEngine.resolve(
            145545,
            1.0,
            g,
            FranchiseOffsetCalculator.calculateOffsets(g),
            catalog,
            listOf(ProviderEpisode("wrong-ep1", 1.0)),
        )
        assertNotEquals(ResolutionStatus.RESOLVED, result.status)
        assertNull(result.resolvedProviderEpisodeId)
    }

    @Test fun `resolution cache is scoped to provider catalog URL`() {
        val cached = CachedCatalogLayout(
            providerId = "fixture",
            providerEntryId = "correct",
            anilistId = 98659,
            layout = CatalogLayout.EXACT_PART,
            timestamp = System.currentTimeMillis(),
        )
        val anime = Anime.create().withAnilistId(98659).withCachedCatalogLayout(cached)
        assertNull(anime.getCachedCatalogLayout("fixture", "wrong"))
        assertNotNull(anime.getCachedCatalogLayout("fixture", "correct"))
    }

    @Test fun `mismatched metadata response cannot introduce another franchise`() = runTest {
        val api = service()
        coEvery { api.getAnimeById(145545) } returns media.getValue(199029)
        val g = FranchiseGraphTraverser(api).traverse(98659)
        assertEquals(GraphIntegrity.INCOMPLETE, g.integrity)
        assertFalse(g.canonSeasons.any { it.anilistId == 199029 })
    }

    @Test fun `cancellation cannot publish a stale provider destination`() = runTest {
        val entered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val src = source(emptyList())
        coEvery { src.getSearchAnime(any(), any(), any()) } coAnswers {
            entered.complete(Unit)
            withContext(NonCancellable) { gate.await() }
            AnimesPage(listOf(provider("Classroom of the Elite Season 2")), false)
        }
        var destination: SAnime? = null
        val g = graph()
        val job = launch { destination = FranchiseIdentity.resolveSeason(g, 98659, 145545, src) }
        entered.await()
        job.cancel()
        gate.complete(Unit)
        job.join()
        assertNull(destination)
    }

    @Test fun `a released fifth season still rejects unrelated provider instead of merely hiding its row`() = runTest {
        val g = graph().let {
            it.copy(
                canonSeasons = it.canonSeasons.map { node ->
                    if (node.anilistId ==
                        213477
                    ) {
                        node.copy(status = SAnime.ONGOING, seasonYear = 2027, episodes = 12)
                    } else {
                        node
                    }
                },
            )
        }
        assertEquals(213477, FranchiseIdentity.requireSeason(g, 98659, 213477).anilistId)
        val src = source(listOf(provider("Rent-a-Girlfriend Season 5", "fixture/rent-s5")))
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                FranchiseIdentity.resolveSeason(
                    g,
                    98659,
                    213477,
                    src,
                )
            }
        }
        coVerify(exactly = 1) { src.getSearchAnime(any(), any(), any()) }
    }

    @Test fun `malformed franchise cache is safely rejected`() {
        val malformed =
            JsonObject(mapOf(FRANCHISE_CACHE_KEY to JsonObject(mapOf("schema_version" to JsonObject(emptyMap())))))
        assertNull(malformed.getFranchiseGraph())
    }

    @Test fun `malformed resolution cache is safely rejected`() {
        val malformed =
            JsonObject(
                mapOf(
                    RESOLUTION_CACHE_KEY to JsonObject(
                        mapOf("schema_version" to JsonObject(emptyMap())),
                    ),
                ),
            )
        assertNull(malformed.getCachedCatalogLayout("fixture", 98659, "entry"))
    }

    @Test fun `out of order franchise traversals remain scoped to their requested identity`() = runTest {
        val api = service()
        val gate = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        coEvery { api.getAnimeById(98659) } coAnswers {
            entered.complete(Unit)
            gate.await()
            media.getValue(98659)
        }
        val traverser = FranchiseGraphTraverser(api)
        val older = async { traverser.traverse(98659) }
        entered.await()
        val newer = traverser.traverse(199029)
        gate.complete(Unit)
        assertTrue(newer.canonSeasons.any { it.anilistId == 199029 })
        assertFalse(newer.canonSeasons.any { it.anilistId == 98659 })
        assertFalse(older.await().canonSeasons.any { it.anilistId == 98659 })
    }

    @Test
    fun `metadata lookup for new local anime is not suppressed by previous anime search`() = runTest {
        val api = service()
        val update = mockk<eu.kanade.domain.entries.anime.interactor.UpdateAnime>()
        coEvery { api.searchAnime("Unmatched fixture") } returns emptyList()
        coEvery { api.searchAnime("Classroom of the Elite") } returns listOf(media.getValue(98659))
        coEvery { update.await(any()) } returns true
        val coordinator = AnilistDetailsCoordinator(api, update)
        coordinator.loadOrMatch(
            Anime.create().copy(id = 1, title = "Unmatched fixture"),
            onExactMatch = { _, _ -> fail("Unexpected match") },
            onAmbiguous = {},
        )
        var confirmed: Int? = null
        coordinator.loadOrMatch(
            Anime.create().copy(id = 2, title = "Classroom of the Elite"),
            onExactMatch = { anime, _ -> confirmed = anime.getAnilistId() },
            onAmbiguous = {},
        )
        assertEquals(98659, confirmed)
    }
}
