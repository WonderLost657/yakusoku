package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.domain.items.episode.model.copyFromSEpisode
import eu.kanade.tachiyomi.animesource.model.*
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.withAnilistId as withSourceId
import eu.kanade.tachiyomi.metadata.anilist.AnilistMediaDto
import eu.kanade.tachiyomi.metadata.anilist.AnilistMetadataService
import eu.kanade.tachiyomi.metadata.anilist.toDomain
import io.mockk.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.*
import tachiyomi.domain.entries.anime.model.franchise.*
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository

class SeasonSwitchCoordinatorTest {
    private val nodes = listOf(
        FranchiseNode(101, "Example Season 1", englishTitle = "Example", episodes = 12, format = "TV", sequels = listOf(102)),
        FranchiseNode(102, "Example Season 2", romajiTitle = "Rei Season 2", episodes = 12, format = "TV", prequels = listOf(101)),
    )
    private fun graph(nodes: List<FranchiseNode> = this.nodes) = FranchiseGraphOrdering.orderAndValidate(nodes, nodes.first().anilistId)
    private fun entry(url: String = "/second", title: String = "Example Season 2", id: Int? = 102) = SAnime.create().apply {
        this.url = url; this.title = title
        if (id != null) withSourceId(id)
    }
    private fun raw(count: Int = 12, start: Int = 1) = (start until start + count).map { number -> SEpisode.create().apply {
        url = "/episode/$number"; name = "Episode $number"; episode_number = number.toFloat()
    } }
    private inner class Harness(val g: FranchiseGraph = graph()) {
        val rows = mutableMapOf<Long, Anime>()
        val episodeRows = mutableMapOf<Long, List<Episode>>()
        val repository = mockk<AnimeRepository>(relaxed = true)
        val episodeRepository = mockk<EpisodeRepository>(relaxed = true)
        val sync = mockk<SyncEpisodesWithSource>()
        val source = mockk<AnimeHttpSource>()
        var nextId = 1L
        var searchCount = 0
        var failNetwork = false
        var results = listOf(entry())
        var episodeList = raw()
        var calls = mutableListOf<String>()
        val current: Anime
        val coordinator: SeasonSwitchCoordinator
        init {
            every { source.id } returns 7L
            every { source.getFilterList() } returns AnimeFilterList()
            coEvery { source.getSearchAnime(any(), any(), any()) } coAnswers {
                searchCount++; calls.add("search:${secondArg<String>()}")
                if (failNetwork) throw java.io.IOException("offline")
                AnimesPage(results.map { it.copy() }, false)
            }
            coEvery { source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy() }
            coEvery { source.getEpisodeList(any()) } coAnswers { calls.add("episodes:${firstArg<SAnime>().url}"); episodeList }
            coEvery { repository.getAnimeById(any()) } answers { rows.getValue(firstArg()) }
            coEvery { repository.getAnimeByUrlAndSourceId(any(), any()) } answers {
                rows.values.singleOrNull { it.url == firstArg<String>() && it.source == secondArg<Long>() }
            }
            coEvery { repository.insertAnime(any()) } answers {
                val id = nextId++; rows[id] = firstArg<Anime>().copy(id = id); id
            }
            coEvery { repository.updateAnime(any()) } answers {
                val u = firstArg<AnimeUpdate>(); val old = rows.getValue(u.id)
                rows[u.id] = old.copy(memo = u.memo ?: old.memo, title = u.title ?: old.title,
                    initialized = u.initialized ?: old.initialized, description = u.description ?: old.description)
                true
            }
            coEvery { episodeRepository.getEpisodeByAnimeId(any()) } answers { episodeRows[firstArg()] ?: emptyList() }
            coEvery { sync.await(any(), any(), any(), any(), any()) } answers {
                val anime = secondArg<Anime>()
                val saved = firstArg<List<SEpisode>>().mapIndexed { i, ep -> Episode.create().copyFromSEpisode(ep).copy(id = i + 1L, animeId = anime.id) }
                episodeRows[anime.id] = saved; saved
            }
            current = Anime.create().copy(id = nextId++, source = 7, url = "/first", title = g.canonSeasons.first().title,
                initialized = true).withAnilistId(g.canonSeasons.first().anilistId).withFranchiseGraph(g)
            rows[current.id] = current
            coordinator = SeasonSwitchCoordinator(repository, episodeRepository, NetworkToLocalAnime(repository, mockk()), sync)
        }
        suspend fun switch(id: Int = 102, confirmed: SeasonProviderChoice? = null, currentRow: Anime = rows.getValue(current.id), valid: () -> Boolean = { true }) =
            coordinator.switch(currentRow, g, id, source, confirmed, valid)
        suspend fun loaded(id: Int = 102): SeasonSwitchOutcome.Loaded {
            val result = switch(id)
            return if (result is SeasonSwitchOutcome.Choose) switch(id, result.choices.single()) as SeasonSwitchOutcome.Loaded
            else result as SeasonSwitchOutcome.Loaded
        }
    }

    private fun updater(h: Harness) = mihon.domain.source.interactor.UpdateAnimeFromRemote(
        mockk(), h.episodeRepository, h.repository, h.sync, mockk(), mockk(), mockk(),
    )
    @Test fun `real details and episode refresh preserves confirmed identity graph and unrelated memo`() = runTest {
        val h = Harness()
        val original = h.current.copy(memo = JsonObject(h.current.memo.toMutableMap().apply { put("anidb.id", JsonPrimitive(42)) }))
        h.rows[original.id] = original
        coEvery { h.source.getAnimeDetails(any()) } returns entry("/first", "Example Season 1", null)
        updater(h).awaitEpisodesUpdate(h.source, original, fetchDetails = true, fetchEpisodes = true).getOrThrow()
        val refreshed = h.rows.getValue(original.id)
        assertEquals(101, refreshed.getAnilistId()); assertNotNull(refreshed.getFranchiseGraph())
        assertEquals(42, refreshed.memo["anidb.id"]?.jsonPrimitive?.intOrNull)
        assertEquals(12, h.episodeRows.getValue(original.id).size)
    }
    @Test fun `details refresh with conflicting confirmed identity never retrieves episodes`() = runTest {
        val h = Harness(); coEvery { h.source.getAnimeDetails(any()) } returns entry("/first", "Wrong", 999)
        val result = updater(h).awaitEpisodesUpdate(h.source, h.current, fetchDetails = true, fetchEpisodes = true)
        assertTrue(result.isFailure); assertEquals(101, h.rows.getValue(h.current.id).getAnilistId())
        coVerify(exactly = 0) { h.source.getEpisodeList(any()) }
    }

    @Test fun `season one to two discovers and retrieves episodes with no saved mapping`() = runTest {
        val h = Harness(); val result = h.loaded()
        assertEquals(102, result.anime.getAnilistId()); assertEquals(12, result.episodes.size)
        assertEquals("/episode/1", result.episodes.first().url)
        assertTrue(h.calls.any { it.startsWith("search:") }); assertTrue(h.calls.any { it.startsWith("episodes:") })
        assertEquals(101, h.rows.getValue(h.current.id).getAnilistId())
    }
    @Test fun `title match alone requires viewer confirmation`() = runTest {
        val h = Harness(); h.results = listOf(entry(id = null))
        val choice = h.switch() as SeasonSwitchOutcome.Choose
        assertEquals(1, choice.choices.size); assertEquals(1, h.rows.size)
        assertEquals(102, (h.switch(confirmed = choice.choices.single()) as SeasonSwitchOutcome.Loaded).anime.getAnilistId())
    }
    @Test fun `persisted mapping is reused without search after coordinator recreation`() = runTest {
        val h = Harness(); h.loaded(); h.searchCount = 0
        val restored = Json.decodeFromString<JsonObject>(h.rows.getValue(h.current.id).memo.toString())
        val again = h.switch(currentRow = h.rows.getValue(h.current.id).copy(memo = restored))
        assertTrue(again is SeasonSwitchOutcome.Loaded); assertEquals(0, h.searchCount)
    }
    @Test fun `alternative title search discovers verified catalog`() = runTest {
        val h = Harness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } answers {
            AnimesPage(if (secondArg<String>() == "Rei Season 2") listOf(entry(title = "Rei Season 2")) else emptyList(), false)
        }
        assertEquals(102, h.loaded().anime.getAnilistId())
    }
    @Test fun `multiple verified candidates require explicit choice`() = runTest {
        val h = Harness(); h.results = listOf(entry("/a"), entry("/b"))
        val result = h.switch() as SeasonSwitchOutcome.Choose
        assertEquals(2, result.choices.size)
        assertEquals("/b", (h.switch(confirmed = result.choices.last()) as SeasonSwitchOutcome.Loaded).anime.url)
    }
    @Test fun `confirmation rechecks fresh conflicting provider identity`() = runTest {
        val h = Harness(); h.results = listOf(entry(id = null))
        val choice = (h.switch() as SeasonSwitchOutcome.Choose).choices.single()
        coEvery { h.source.getAnimeDetails(any()) } returns entry(id = 999)
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch(confirmed = choice) } }
        assertEquals(1, h.rows.size)
    }
    @Test fun `confirmed local identity from another franchise cannot be overwritten`() = runTest {
        val h = Harness(); h.rows[99] = Anime.create().copy(id = 99, source = 7, url = "/second", title = "Example Season 2").withAnilistId(999)
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch() } }
        assertEquals(999, h.rows.getValue(99).getAnilistId())
    }
    @Test fun `no provider results preserves current anime and episodes`() = runTest {
        val h = Harness(); h.results = emptyList()
        coEvery { h.source.getEpisodeList(match { it.url == "/first" }) } returns raw()
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch() } }
        assertEquals(1, h.rows.size); assertEquals(101, h.rows.getValue(h.current.id).getAnilistId())
    }
    @Test fun `network failure can be retried successfully`() = runTest {
        val h = Harness(); h.failNetwork = true
        coEvery { h.source.getAnimeDetails(any()) } coAnswers {
            if (h.failNetwork) throw java.io.IOException("offline") else firstArg<SAnime>().copy()
        }
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch() } }
        h.failNetwork = false; assertEquals(102, h.loaded().anime.getAnilistId())
    }
    @Test fun `cancellation before episode retrieval publishes no destination`() = runTest {
        val h = Harness()
        coEvery { h.source.getEpisodeList(any()) } coAnswers { awaitCancellation() }
        val job = launch { h.switch() }; testScheduler.runCurrent(); job.cancelAndJoin()
        assertEquals(1, h.rows.size); assertTrue(h.episodeRows.isEmpty())
    }
    @Test fun `stale source or account request cannot commit`() = runTest {
        val h = Harness()
        assertThrows(IllegalStateException::class.java) { runBlocking { h.switch(valid = { false }) } }
        assertEquals(1, h.rows.size)
    }
    @Test fun `expired mapping rediscovery cannot reuse a conflicting catalog`() = runTest {
        val h = Harness(); h.loaded()
        val current = h.rows.getValue(h.current.id)
        val mapping = requireNotNull(current.memo.seasonProviderMapping(7, 102, h.g.franchiseId))
        h.rows[current.id] = current.copy(memo = current.memo.withSeasonProviderMapping(mapping.copy(timestamp = 0)))
        h.searchCount = 0; h.loaded(); assertTrue(h.searchCount > 0)
    }
    @Test fun `split cour continuous numbering becomes local numbering with original URLs`() = runTest {
        val g = graph(listOf(
            FranchiseNode(201, "Example Season 2 Part 1", episodes = 12, sequels = listOf(202)),
            FranchiseNode(202, "Example Season 2 Part 2", episodes = 12, prequels = listOf(201)),
        ))
        val h = Harness(g); h.results = listOf(entry(title = "Example Season 2 Part 2", id = 202)); h.episodeList = raw(12, 13)
        val loaded = h.loaded(202)
        assertEquals(1.0, loaded.episodes.first().episodeNumber); assertEquals("/episode/13", loaded.episodes.first().url)
        assertEquals(202, loaded.anime.getAnilistId())
    }
    @Test fun `merged seasons create scoped canonical view without overwriting root identity`() = runTest {
        val h = Harness(); h.results = listOf(entry("/combined", "Example Seasons 1-2", null)); h.episodeList = raw(24)
        val choices = h.switch() as SeasonSwitchOutcome.Choose
        val loaded = h.switch(confirmed = choices.choices.first { it.anime.url == "/combined" }) as SeasonSwitchOutcome.Loaded
        assertEquals(12, loaded.episodes.size); assertEquals("/episode/13", loaded.episodes.first().url)
        assertTrue(loaded.anime.url.contains("yakusoku_installment=102")); assertEquals("/combined", loaded.anime.toSAnime().url)
        assertEquals(101, h.rows.getValue(h.current.id).getAnilistId())
    }
    @Test fun `absolute root proposal requires confirmation and verified counts`() = runTest {
        val h = Harness(); h.results = listOf(entry("/complete", "Example", null)); h.episodeList = raw(24)
        val candidates = h.switch() as SeasonSwitchOutcome.Choose
        val choice = candidates.choices.first { it.catalog.entryId == "/complete" }
        assertEquals(CatalogLayout.ABSOLUTE_ROOT, choice.layout.layout)
        val loaded = h.switch(confirmed = choice) as SeasonSwitchOutcome.Loaded
        assertEquals("/episode/13", loaded.episodes.first().url)
    }
    @Test fun `combined view refresh keeps relative numbers and playback never adds offset twice`() = runTest {
        val h = Harness(); h.results = listOf(entry("/combined", "Example Seasons 1-2", null)); h.episodeList = raw(24)
        val choice = (h.switch() as SeasonSwitchOutcome.Choose).choices.first { it.anime.url == "/combined" }
        val loaded = h.switch(confirmed = choice) as SeasonSwitchOutcome.Loaded
        coEvery { h.source.getAnimeDetails(any()) } answers { entry("/combined", "Example Seasons 1-2", 101) }
        updater(h).awaitEpisodesUpdate(h.source, loaded.anime, fetchDetails = true, fetchEpisodes = true).getOrThrow()
        val refreshed = h.rows.getValue(loaded.anime.id)
        val episodes = h.episodeRows.getValue(refreshed.id)
        assertEquals(102, refreshed.getAnilistId()); assertEquals("Example Season 2", refreshed.title)
        assertEquals(1.0, episodes.first().episodeNumber)
        val played = eu.kanade.tachiyomi.ui.player.loader.EpisodeLoader.resolvePlaybackEpisodeInternal(
            episodes.first(), refreshed, "7", episodes,
        )
        assertEquals("/episode/13", played.url)
    }
    @Test fun `existing combined root is not reassigned when viewing a later season`() = runTest {
        val h = Harness(); h.results = emptyList(); h.episodeList = raw(24)
        val choice = (h.switch() as SeasonSwitchOutcome.Choose).choices.single()
        val loaded = h.switch(confirmed = choice) as SeasonSwitchOutcome.Loaded
        assertEquals(CatalogLayout.ABSOLUTE_ROOT, choice.layout.layout)
        assertEquals(102, loaded.anime.getAnilistId()); assertEquals(101, h.rows.getValue(h.current.id).getAnilistId())
        assertNotEquals(h.current.url, loaded.anime.url)
    }
    @Test fun `identity conflict hidden behind a provider fragment is rejected`() = runTest {
        val h = Harness(); h.results = listOf(entry(id = null))
        h.rows[99] = Anime.create().copy(id = 99, source = 7, url = "/second#internal", title = "Example Season 2").withAnilistId(999)
        coEvery { h.source.getAnimeDetails(match { it.url == "/second" }) } returns entry("/second#internal", "Example Season 2", null)
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch() } }
        assertEquals(999, h.rows.getValue(99).getAnilistId())
    }
    @Test fun `provider internal fragment reuses existing library row instead of duplicating it`() = runTest {
        val h = Harness(); h.rows[99] = Anime.create().copy(id = 99, source = 7, url = "/second", title = "Example Season 2", favorite = true).withAnilistId(102)
        coEvery { h.source.getAnimeDetails(match { it.url == "/second" }) } returns entry("/second#internal", "Example Season 2", 102)
        val loaded = h.loaded()
        assertEquals(99L, loaded.anime.id); assertTrue(loaded.anime.favorite); assertEquals(2, h.rows.size)
    }
    @Test fun `provider season catalog opens a canonical episode view without mutating library mode`() = runTest {
        val h = Harness()
        h.rows[99] = Anime.create().copy(id = 99, source = 7, url = "/second", title = "Example Season 2",
            fetchType = FetchType.Seasons, favorite = true).withAnilistId(102)
        val loaded = h.loaded()
        assertEquals(FetchType.Episodes, loaded.anime.fetchType)
        assertEquals(FetchType.Seasons, h.rows.getValue(99).fetchType)
        assertTrue(h.rows.getValue(99).favorite)
    }
    @Test fun `provider redirect to another catalog cannot inherit a trusted association`() = runTest {
        val h = Harness(); coEvery { h.source.getAnimeDetails(any()) } returns entry("/different", "Example Season 2", 102)
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch() } }
        assertEquals(1, h.rows.size)
    }
    @Test fun `source change during episode persistence cannot publish stale result`() = runTest {
        val h = Harness(); var current = true
        coEvery { h.sync.await(any(), any(), any(), any(), any()) } answers { current = false; emptyList() }
        assertThrows(IllegalStateException::class.java) { runBlocking { h.switch(valid = { current }) } }
        assertNull(h.rows.getValue(h.current.id).memo.seasonProviderMapping(7, 102, h.g.franchiseId))
    }

    @Test fun `missing preceding count cannot invent merged offsets`() = runTest {
        val h = Harness(graph(nodes.map { if (it.anilistId == 101) it.copy(episodes = null) else it }))
        h.results = listOf(entry("/combined", "Example Seasons 1-2", null)); h.episodeList = raw(24)
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch() } }
    }
    @Test fun `Classroom cannot select Rent a Girlfriend season five`() = runTest {
        val json = Json { ignoreUnknownKeys = true }
        val data = json.parseToJsonElement(requireNotNull(javaClass.getResource("/milestone29-anilist.json")).readText())
            .jsonObject.getValue("data").jsonObject.values.map { json.decodeFromJsonElement<AnilistMediaDto>(it).toDomain() }.associateBy { it.id }
        val service = mockk<AnilistMetadataService>()
        coEvery { service.getAnimeById(any()) } answers { data[firstArg()] }
        val g = FranchiseGraphTraverser(service).traverse(98659)
        val h = Harness(g); h.results = listOf(entry("/rent", "Rent-a-Girlfriend Season 5", 199029))
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch(145545) } }
        assertEquals(98659, h.rows.getValue(h.current.id).getAnilistId())
        assertEquals(1, h.rows.size)
    }
    @Test fun `canonical view does not inherit root AniDB or feedback identities`() = runTest {
        val h = Harness(); val origin = h.current.copy(memo = JsonObject(h.current.memo.toMutableMap().apply {
            put("anidb.id", JsonPrimitive(42)); put("yakusoku.feedback", JsonPrimitive("root feedback"))
        }))
        h.rows[origin.id] = origin; h.results = emptyList(); h.episodeList = raw(24)
        val choice = (h.switch() as SeasonSwitchOutcome.Choose).choices.single()
        val loaded = h.switch(confirmed = choice) as SeasonSwitchOutcome.Loaded
        assertNull(loaded.anime.memo["anidb.id"]); assertNull(loaded.anime.memo["yakusoku.feedback"])
        assertEquals(42, h.rows.getValue(origin.id).memo["anidb.id"]?.jsonPrimitive?.intOrNull)
    }
    @Test fun `details refresh retains app state changed while request was running`() = runTest {
        val h = Harness()
        coEvery { h.source.getAnimeDetails(any()) } answers {
            h.rows[h.current.id] = h.current.copy(memo = JsonObject(h.current.memo.toMutableMap().apply {
                put("yakusoku.feedback", JsonPrimitive("new reaction"))
            }))
            entry("/first", "Example Season 1", null)
        }
        updater(h).awaitEpisodesUpdate(h.source, h.current, fetchDetails = true, fetchEpisodes = true).getOrThrow()
        assertEquals("new reaction", h.rows.getValue(h.current.id).memo["yakusoku.feedback"]?.jsonPrimitive?.content)
    }
    @Test fun `Returner season one and two remain separate canonical identities`() = runTest {
        val g = graph(listOf(
            FranchiseNode(163142, "A Returner's Magic Should Be Special", format = "TV", episodes = 12, sequels = listOf(172192)),
            FranchiseNode(172192, "A Returner's Magic Should Be Special Season 2", format = "TV", seasonYear = 2026, prequels = listOf(163142)),
        ))
        val h = Harness(g); h.results = listOf(entry(title = g.canonSeasons.last().title, id = 172192))
        val result = h.loaded(172192)
        assertEquals(172192, result.anime.getAnilistId()); assertEquals(163142, h.rows.getValue(h.current.id).getAnilistId())
    }
}
