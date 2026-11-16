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
            every { source.baseUrl } returns "https://example.invalid"
            every { source.lang } returns "en"
            every { source.getFilterList() } returns AnimeFilterList()
            coEvery { source.getSearchAnime(any(), any(), any()) } coAnswers {
                searchCount++; calls.add("search:${secondArg<String>()}")
                if (failNetwork) throw java.io.IOException("offline")
                AnimesPage(results.map { it.copy() }, false)
            }
            coEvery { source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy() }
            coEvery { source.getEpisodeList(any()) } coAnswers { calls.add("episodes:${firstArg<SAnime>().url}"); episodeList }
            coEvery { repository.getAnimeBySourceId(any()) } answers { rows.values.filter { it.source == firstArg<Long>() } }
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
        val recreated = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        val again = recreated.switch(h.rows.getValue(h.current.id).copy(memo = restored), h.g, 102, h.source)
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
    @Test fun `durable verified mapping does not expire with response cache`() = runTest {
        val h = Harness(); h.loaded()
        val current = h.rows.getValue(h.current.id)
        val mapping = requireNotNull(current.memo.seasonProviderMapping(7, 102, h.g.franchiseId))
        h.rows[current.id] = current.copy(memo = current.memo.withSeasonProviderMapping(mapping.copy(timestamp = 0)))
        h.searchCount = 0
        val recreated = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        recreated.switch(h.rows.getValue(current.id), h.g, 102, h.source)
        assertEquals(0, h.searchCount)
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
    @Test fun `one verified candidate bypasses picker`() = runTest {
        assertTrue(Harness().switch() is SeasonSwitchOutcome.Loaded)
    }
    @Test fun `one verified result wins over weaker candidates`() = runTest {
        val h = Harness(); h.results = listOf(entry("/verified"), entry("/weak", id = null))
        assertEquals("/verified", (h.switch() as SeasonSwitchOutcome.Loaded).anime.url)
    }
    @Test fun `multiple unverified candidates remain ambiguous`() = runTest {
        val h = Harness(); h.results = listOf(entry("/a", id = null), entry("/b", id = null))
        assertEquals(2, (h.switch() as SeasonSwitchOutcome.Choose).choices.size)
    }
    @Test fun `session reuse avoids provider operations and episode persistence`() = runTest {
        val h = Harness(); h.loaded(); h.calls.clear()
        clearMocks(h.sync, answers = false)
        assertTrue(h.switch() is SeasonSwitchOutcome.Loaded)
        assertTrue(h.calls.isEmpty())
        coVerify(exactly = 0) { h.sync.await(any(), any(), any(), any(), any()) }
    }
    @Test fun `session mapping works when origin snapshot predates persistence`() = runTest {
        val h = Harness(); h.loaded(); h.calls.clear()
        assertTrue(h.switch(currentRow = h.current) is SeasonSwitchOutcome.Loaded)
        assertTrue(h.calls.isEmpty())
    }
    @Test fun `user confirmation provenance survives restart without search`() = runTest {
        val h = Harness(); h.results = listOf(entry(id = null)); h.loaded()
        val row = h.rows.getValue(h.current.id)
        assertEquals("user_confirmed", row.memo.seasonProviderMapping(7, 102, h.g.franchiseId)?.provenance)
        h.searchCount = 0
        val recreated = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        assertTrue(recreated.switch(row, h.g, 102, h.source) is SeasonSwitchOutcome.Loaded)
        assertEquals(0, h.searchCount)
    }
    @Test fun `active confirmed merged catalog switches back with no network or duplicate offset`() = runTest {
        val h = Harness(); h.results = listOf(entry("/combined", "Example Seasons 1-2", null)); h.episodeList = raw(24)
        val choice = (h.switch() as SeasonSwitchOutcome.Choose).choices.first { it.anime.url == "/combined" }
        val second = h.switch(confirmed = choice) as SeasonSwitchOutcome.Loaded
        h.calls.clear()
        val first = h.switch(101, currentRow = second.anime) as SeasonSwitchOutcome.Loaded
        assertEquals(101, first.anime.getAnilistId()); assertEquals("/episode/1", first.episodes.first().url)
        assertEquals(1.0, first.episodes.first().episodeNumber); assertTrue(h.calls.isEmpty())
    }
    @Test fun `equivalent normalized aliases issue one search each`() = runTest {
        val g = graph(nodes.map { it.copy(englishTitle = it.title.uppercase(), romajiTitle = "  " + it.title + "  ") })
        val h = Harness(g); h.results = listOf(entry(id = null)); h.switch()
        val queries = h.calls.filter { it.startsWith("search:") }
        assertEquals(2, queries.size)
    }
    @Test fun `search concurrency is bounded and batches overlap`() = runTest {
        val h = Harness(); var active = 0; var peak = 0
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            active++; peak = maxOf(peak, active)
            try { delay(100); AnimesPage(listOf(entry()), false) } finally { active-- }
        }
        assertTrue(h.switch() is SeasonSwitchOutcome.Loaded)
        assertEquals(2, peak); assertEquals(0, active)
    }
    @Test fun `controlled provider delays disappear on warm switch`() = runTest {
        val h = Harness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers { delay(100); AnimesPage(listOf(entry()), false) }
        coEvery { h.source.getAnimeDetails(any()) } coAnswers { delay(200); firstArg<SAnime>().copy() }
        coEvery { h.source.getEpisodeList(any()) } coAnswers { delay(300); raw() }
        val start = testScheduler.currentTime; h.loaded()
        val cold = testScheduler.currentTime - start
        val warmStart = testScheduler.currentTime; h.switch()
        val warm = testScheduler.currentTime - warmStart
        assertTrue(cold >= 600); assertEquals(0L, warm)
        println("SeasonSwitch controlled virtual delay coldMs=$cold warmMs=$warm")
    }
    @Test fun `newer season request cancels old discovery without publishing destination`() = runTest {
        val h = Harness(); var slow = true
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            if (slow) awaitCancellation() else AnimesPage(listOf(entry()), false)
        }
        val old = launch { h.switch() }; testScheduler.runCurrent(); old.cancelAndJoin()
        slow = false
        assertTrue(h.switch() is SeasonSwitchOutcome.Loaded)
        assertEquals(101, h.rows.getValue(h.current.id).getAnilistId())
    }
    @Test fun `provider timeout is retryable and cannot replace active anime`() = runTest {
        val h = Harness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers { delay(30_000); AnimesPage(emptyList(), false) }
        coEvery { h.source.getAnimeDetails(any()) } coAnswers { delay(30_000); firstArg<SAnime>() }
        try { h.switch(); fail("expected timeout") } catch (_: SeasonProviderException) { }
        assertEquals(1, h.rows.size)
        coEvery { h.source.getSearchAnime(any(), any(), any()) } returns AnimesPage(listOf(entry()), false)
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy() }
        assertTrue(h.switch() is SeasonSwitchOutcome.Loaded)
    }

    @Test fun `known conflicting candidate is excluded from choices`() = runTest {
        val h = Harness(); h.results = listOf(entry("/bad", id = 999), entry("/possible", id = null))
        val choices = (h.switch() as SeasonSwitchOutcome.Choose).choices
        assertEquals(listOf("/possible"), choices.map { it.anime.url })
    }
    @Test fun `source origin change prevents persisted and session reuse`() = runTest {
        val h = Harness(); h.loaded(); h.calls.clear()
        every { h.source.baseUrl } returns "https://different.invalid"
        h.switch()
        assertTrue(h.calls.any { it.startsWith("search:") })
    }
    @Test fun `destination is not persisted while provider episodes are pending`() = runTest {
        val h = Harness()
        val gate = CompletableDeferred<Unit>()
        coEvery { h.source.getEpisodeList(any()) } coAnswers { gate.await(); raw() }
        var outcome: SeasonSwitchOutcome? = null
        val job = launch { outcome = h.switch() }; testScheduler.runCurrent()
        assertNull(outcome); assertEquals(1, h.rows.size); assertTrue(h.episodeRows.isEmpty())
        gate.complete(Unit); job.join()
        val loaded = outcome as SeasonSwitchOutcome.Loaded
        assertEquals(102, loaded.anime.getAnilistId())
        assertTrue(loaded.episodes.all { it.animeId == loaded.anime.id })
    }
    @Test fun `Rent a Girlfriend seasons resolve independently with repeat reuse`() = runTest {
        val g = graph(listOf(
            FranchiseNode(113813, "Rent-a-Girlfriend", format = "TV", episodes = 12, sequels = listOf(124410)),
            FranchiseNode(124410, "Rent-a-Girlfriend Season 2", format = "TV", episodes = 12, prequels = listOf(113813)),
        ))
        val h = Harness(g); h.results = listOf(entry("/rent2", g.canonSeasons.last().title, 124410))
        assertEquals(124410, h.loaded(124410).anime.getAnilistId())
        h.calls.clear(); assertTrue(h.switch(124410) is SeasonSwitchOutcome.Loaded)
        assertTrue(h.calls.isEmpty()); assertEquals(113813, h.rows.getValue(h.current.id).getAnilistId())
    }

    @Test fun `unavailable result is not cached across explicit retry`() = runTest {
        val h = Harness(); h.results = emptyList()
        try { h.switch(); fail("expected unavailable") } catch (_: SeasonProviderException) { }
        h.results = listOf(entry())
        assertTrue(h.switch() is SeasonSwitchOutcome.Loaded)
    }

    // AnimeKai Unoriginal's AnikotoTheme exports Type/Aired/Premiered in a pipe-delimited
    // description and a provider-specific #fragment, without an AniList memo ID.
    private fun soloHarness(withRelease: Boolean = true): Harness {
        val g = graph(listOf(
            FranchiseNode(151807, "Ore dake Level Up na Ken", englishTitle = "Solo Leveling", episodes = 12,
                format = "TV", seasonYear = 2024, sequels = listOf(176496)),
            FranchiseNode(176496, "Ore dake Level Up na Ken Season 2 -Arise from the Shadow-",
                englishTitle = "Solo Leveling Season 2 -Arise from the Shadow-", episodes = 13,
                format = "TV", seasonYear = 2025, prequels = listOf(151807)),
        ))
        return Harness(g).also { h ->
            val current = h.current.copy(url = "/watch/solo-leveling-season-2-3eukp#second", title = g.canonSeasons.last().englishTitle!!)
                .withAnilistId(176496)
            h.rows[current.id] = current
            h.episodeRows[current.id] = raw(13).mapIndexed { index, ep ->
                Episode.create().copyFromSEpisode(ep).copy(id = index + 1L, animeId = current.id,
                    url = "/second/episode/${index + 1}", seen = index == 0, lastSecondSeen = if (index == 0) 123L else 0L)
            }
            h.results = listOf(entry("/watch/solo-leveling-0248", "Solo Leveling", null))
            coEvery { h.source.getAnimeDetails(any()) } coAnswers {
                val seed = firstArg<SAnime>()
                h.calls.add("details:${seed.url}")
                entry(seed.url.substringBefore('#') + "#first", "Solo Leveling", null).apply {
                    initialized = true
                    description = if (withRelease) "Type: TV | Aired: Jan 7, 2024 to Mar 31, 2024 | Premiered: Winter 2024" else null
                }
            }
            coEvery { h.source.getEpisodeList(any()) } coAnswers {
                h.calls.add("episodes:${firstArg<SAnime>().url}")
                raw(12).onEach { it.url = "/first/episode/${it.episode_number.toInt()}" }
            }
        }
    }

    @Test fun `Solo Leveling second to first automatically verifies independent release evidence`() = runTest {
        val h = soloHarness()
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        assertEquals(151807, result.anime.getAnilistId()); assertEquals(12, result.episodes.size)
        assertTrue(result.episodes.all { it.url.startsWith("/first/") })
        assertEquals(176496, h.rows.getValue(h.current.id).getAnilistId())
        assertEquals(13, h.episodeRows.getValue(h.current.id).size)
        assertTrue(h.calls.none { it.startsWith("details:/watch/solo-leveling-season-2") })
    }

    @Test fun `Solo Leveling first to second and repeated switches preserve progress with no requests`() = runTest {
        val h = soloHarness()
        var selected = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        h.calls.clear()
        repeat(4) {
            val target = if (selected.anime.getAnilistId() == 151807) 176496 else 151807
            selected = h.switch(target, currentRow = selected.anime) as SeasonSwitchOutcome.Loaded
            assertEquals(target, selected.anime.getAnilistId())
            assertEquals(if (target == 151807) 12 else 13, selected.episodes.size)
        }
        assertTrue(h.calls.isEmpty())
        assertTrue(h.episodeRows.getValue(h.current.id).first().seen)
        assertEquals(123L, h.episodeRows.getValue(h.current.id).first().lastSecondSeen)
    }

    @Test fun `Solo Leveling restart restores persisted projections with provider completely offline`() = runTest {
        val h = soloHarness()
        val first = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        h.rows.replaceAll { _, row -> row.copy(memo = Json.decodeFromString<JsonObject>(row.memo.toString())) }
        h.calls.clear()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } throws java.io.IOException("offline")
        coEvery { h.source.getAnimeDetails(any()) } throws java.io.IOException("offline")
        coEvery { h.source.getEpisodeList(any()) } throws java.io.IOException("offline")
        val restarted = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        val second = restarted.switch(h.rows.getValue(first.anime.id), h.g, 176496, h.source) as SeasonSwitchOutcome.Loaded
        val again = restarted.switch(second.anime, h.g, 151807, h.source) as SeasonSwitchOutcome.Loaded
        assertEquals(12, again.episodes.size); assertEquals(13, second.episodes.size)
        assertTrue(h.calls.isEmpty())
    }

    @Test fun `Solo Leveling title and count alone still require confirmation`() = runTest {
        val h = soloHarness(withRelease = false)
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Choose
        assertEquals(1, result.choices.size); assertFalse(result.choices.single().verified)
        assertEquals(176496, h.rows.getValue(h.current.id).getAnilistId())
    }

    @Test fun `user confirmed Solo Leveling association remains durable beyond response TTL`() = runTest {
        val h = soloHarness(withRelease = false)
        val choice = (h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Choose).choices.single()
        val loaded = h.switch(151807, choice, h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        h.rows.replaceAll { _, row ->
            val mapping = row.memo.seasonProviderMapping(7, 151807, h.g.franchiseId)
            if (mapping == null) row else row.copy(memo = row.memo.withSeasonProviderMapping(mapping.copy(timestamp = 0)))
        }
        val restored = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        h.calls.clear()
        val again = restored.switch(h.rows.getValue(h.current.id), h.g, 151807, h.source) as SeasonSwitchOutcome.Loaded
        assertEquals(loaded.anime.id, again.anime.id)
        assertEquals("user_confirmed", again.anime.memo.seasonProviderMapping(7, 151807, h.g.franchiseId)?.provenance)
        assertTrue(h.calls.isEmpty())
    }

    @Test fun `visited non-library catalog can resolve locally without discovery`() = runTest {
        val h = soloHarness()
        val existing = Anime.create().copy(id = h.nextId++, source = 7, url = "/watch/solo-leveling-0248#first",
            title = "Solo Leveling", initialized = true).withAnilistId(151807)
        h.rows[existing.id] = existing
        h.episodeRows[existing.id] = raw(12).mapIndexed { index, ep -> Episode.create().copyFromSEpisode(ep).copy(id = index + 50L, animeId = existing.id) }
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        assertEquals(existing.id, result.anime.id); assertEquals(12, result.episodes.size)
        assertTrue(h.calls.isEmpty()); assertNotNull(result.anime.getFranchiseGraph())
    }

    @Test fun `release evidence cannot override conflicting canonical identity`() = runTest {
        val h = soloHarness()
        h.results = listOf(entry("/watch/solo-leveling-0248", "Solo Leveling", 176496))
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) } }
        assertEquals(176496, h.rows.getValue(h.current.id).getAnilistId())
    }

    @Test fun `matching year and format without complete observed sequence remain unverified`() = runTest {
        val h = soloHarness()
        coEvery { h.source.getEpisodeList(any()) } returns raw(11)
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Choose
        assertFalse(result.choices.single().verified)
    }

    @Test fun `duplicate release identities require confirmation`() = runTest {
        val h = soloHarness()
        h.results = listOf(entry("/a", "Solo Leveling", null), entry("/b", "Solo Leveling", null))
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy().apply { description = "Type: TV | Premiered: Winter 2024" } }
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Choose
        assertEquals(2, result.choices.size); assertTrue(result.choices.all { it.verified })
    }

    @Test fun `changed stored canonical identity invalidates a persisted projection`() = runTest {
        val h = soloHarness()
        val loaded = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        h.rows[loaded.anime.id] = loaded.anime.withAnilistId(999)
        val restored = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        assertThrows(SeasonProviderException::class.java) { runBlocking { restored.switch(h.rows.getValue(h.current.id), h.g, 151807, h.source) } }
    }

    @Test fun `warm persisted switch reports local stages and no network stages`() = runTest {
        val h = soloHarness()
        h.switch(151807, currentRow = h.rows.getValue(h.current.id))
        val stages = mutableListOf<Pair<String, Long>>()
        val restored = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync,
            SeasonSwitchTimings { stage, ms -> stages.add(stage to ms) })
        val started = System.nanoTime()
        val result = restored.switch(h.rows.getValue(h.current.id), h.g, 151807, h.source) as SeasonSwitchOutcome.Loaded
        assertEquals(12, result.episodes.size)
        assertTrue(stages.any { it.first == "local_projection_hit" })
        assertTrue(stages.none { it.first in setOf("provider_search", "candidate_details", "episode_retrieval", "episode_persistence") })
        println("SeasonSwitch persisted local controlled wallMs=${(System.nanoTime() - started) / 1_000_000} stages=$stages")
    }

    @Test fun `verified details are reused when only projected episodes are missing`() = runTest {
        val h = soloHarness()
        val loaded = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        h.episodeRows.remove(loaded.anime.id)
        h.calls.clear()
        coEvery { h.source.getAnimeDetails(any()) } throws AssertionError("verified details must not be fetched again")
        val restored = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        val again = restored.switch(h.rows.getValue(h.current.id), h.g, 151807, h.source) as SeasonSwitchOutcome.Loaded
        assertEquals(12, again.episodes.size)
        assertEquals(1, h.calls.count { it.startsWith("episodes:") })
        assertTrue(h.calls.none { it.startsWith("search:") || it.startsWith("details:") })
    }

    @Test fun `merged projections survive restart without double offsets or provider calls`() = runTest {
        val h = Harness(); h.results = listOf(entry("/combined", "Example Seasons 1-2", null)); h.episodeList = raw(24)
        val choice = (h.switch() as SeasonSwitchOutcome.Choose).choices.first { it.anime.url == "/combined" }
        val second = h.switch(confirmed = choice) as SeasonSwitchOutcome.Loaded
        val first = h.switch(101, currentRow = second.anime) as SeasonSwitchOutcome.Loaded
        h.calls.clear()
        val restored = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        val again = restored.switch(first.anime, h.g, 102, h.source) as SeasonSwitchOutcome.Loaded
        assertEquals(102, again.anime.getAnilistId()); assertEquals("/episode/13", again.episodes.first().url)
        assertEquals(1.0, again.episodes.first().episodeNumber); assertTrue(h.calls.isEmpty())
    }

    @Test fun `provider external canonical link establishes identity without title-only matching`() = runTest {
        val h = Harness(); h.results = listOf(entry(id = null))
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy().apply {
            description = "Official metadata: https://anilist.co/anime/102/"
        } }
        assertTrue(h.switch() is SeasonSwitchOutcome.Loaded)
    }

    @Test fun `wrong release year is not automatic verification`() = runTest {
        val h = soloHarness()
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy().apply {
            description = "Type: TV | Premiered: Winter 2025"
        } }
        val choice = h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Choose
        assertFalse(choice.choices.single().verified)
    }

    @Test fun `Solo Leveling controlled discovery delay disappears after persisted restart`() = runTest {
        val h = soloHarness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers { delay(100); AnimesPage(h.results, false) }
        coEvery { h.source.getAnimeDetails(any()) } coAnswers { delay(200); firstArg<SAnime>().copy().apply {
            description = "Type: TV | Premiered: Winter 2024"
        } }
        coEvery { h.source.getEpisodeList(any()) } coAnswers { delay(300); raw(12) }
        val start = testScheduler.currentTime
        h.switch(151807, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        val cold = testScheduler.currentTime - start
        val restored = SeasonSwitchCoordinator(h.repository, h.episodeRepository, NetworkToLocalAnime(h.repository, mockk()), h.sync)
        val warmStart = testScheduler.currentTime
        restored.switch(h.rows.getValue(h.current.id), h.g, 151807, h.source)
        val warm = testScheduler.currentTime - warmStart
        assertEquals(600L, cold); assertEquals(0L, warm)
        println("Solo Leveling controlled virtual coldMs=$cold (search=100, details=200, episodes=300), restartWarmMs=$warm")
    }

    @Test fun `stale local projection cannot be returned as a newer selection`() = runTest {
        val h = soloHarness()
        h.switch(151807, currentRow = h.rows.getValue(h.current.id))
        assertThrows(IllegalStateException::class.java) {
            runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id), valid = { false }) }
        }
    }

    @Test fun `restoring active season cancels pending navigation without rediscovering partial content`() = runTest {
        val h = soloHarness()
        h.episodeRows[h.current.id] = h.episodeRows.getValue(h.current.id).take(3)
        val result = h.switch(176496, currentRow = h.rows.getValue(h.current.id)) as SeasonSwitchOutcome.Loaded
        assertEquals(176496, result.anime.getAnilistId()); assertEquals(3, result.episodes.size)
        assertTrue(h.calls.isEmpty())
    }

    @Test fun `local bootstrap cannot bypass cross franchise catalog rejection`() = runTest {
        val h = soloHarness()
        val unrelated = Anime.create().copy(id = h.nextId++, source = 7, url = "/rent", title = "Rent-a-Girlfriend", initialized = true).withAnilistId(151807)
        h.rows[unrelated.id] = unrelated
        h.episodeRows[unrelated.id] = raw(12).mapIndexed { index, ep -> Episode.create().copyFromSEpisode(ep).copy(id = index + 50L, animeId = unrelated.id) }
        h.results = emptyList()
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy() }
        assertThrows(SeasonProviderException::class.java) { runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) } }
        assertEquals("Rent-a-Girlfriend", h.rows.getValue(unrelated.id).title)
    }

    @Test fun `Solo Leveling with Sub decoration and recap episode 7_5 automatically verifies without confirmation dialog`() = runTest {
        val h = soloHarness()
        h.results = listOf(entry("/watch/solo-leveling-0248", "Solo Leveling (Sub)", null))
        coEvery { h.source.getEpisodeList(any()) } coAnswers {
            val eps = raw(12).toMutableList()
            eps.add(7, SEpisode.create().apply {
                name = "Episode 7.5 Recap"
                episode_number = 7.5f
                url = "/first/episode/7.5"
            })
            eps
        }
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id))
        assertTrue(result is SeasonSwitchOutcome.Loaded, "Expected Loaded without confirmation dialog, but got $result")
        val loaded = result as SeasonSwitchOutcome.Loaded
        assertEquals(151807, loaded.anime.getAnilistId())
        assertEquals(13, loaded.episodes.size)
    }

    @Test fun `Bleach with Sub title and multi-year broadcast description automatically verifies and resolves 366 episodes`() = runTest {
        val g = graph(listOf(
            FranchiseNode(269, "Bleach", format = "TV", seasonYear = 2004, episodes = 366, sequels = listOf(114446)),
            FranchiseNode(114446, "Bleach: Sennen Kessen-hen", englishTitle = "Bleach: Thousand-Year Blood War", format = "TV", seasonYear = 2022, episodes = 13, prequels = listOf(269)),
        ))
        val h = Harness(g)
        val current = h.current.copy(url = "/watch/bleach-tybw", title = "Bleach: Thousand-Year Blood War").withAnilistId(114446)
        h.rows[current.id] = current
        h.episodeRows[current.id] = raw(13).mapIndexed { i, ep -> Episode.create().copyFromSEpisode(ep).copy(id = i + 1L, animeId = current.id) }

        h.results = listOf(entry("/watch/bleach-0010", "Bleach (Sub)", null))
        coEvery { h.source.getAnimeDetails(any()) } coAnswers {
            entry("/watch/bleach-0010", "Bleach (Sub)", null).apply {
                initialized = true
                description = "Type: TV | Aired: Oct 5, 2004 to Mar 27, 2012 | Premiered: Fall 2004"
            }
        }
        coEvery { h.source.getEpisodeList(any()) } coAnswers { raw(366) }

        val result = h.switch(269, currentRow = h.rows.getValue(current.id)) as SeasonSwitchOutcome.Loaded
        assertEquals(269, result.anime.getAnilistId())
        assertEquals(366, result.episodes.size)
    }

    @Test fun `Sakamoto Days with ongoing null episode count and Sub title resolves without error`() = runTest {
        val g = graph(listOf(
            FranchiseNode(176497, "Sakamoto Days", format = "TV", seasonYear = 2025, episodes = null),
        ))
        val h = Harness(g)
        h.results = listOf(entry("/watch/sakamoto-days-sub", "Sakamoto Days (Sub)", null))
        coEvery { h.source.getAnimeDetails(any()) } coAnswers {
            entry("/watch/sakamoto-days-sub", "Sakamoto Days (Sub)", null).apply {
                initialized = true
                description = "Type: TV | Premiered: Winter 2025"
            }
        }
        coEvery { h.source.getEpisodeList(any()) } coAnswers { raw(11) }
        val result = h.switch(176497, currentRow = h.rows.getValue(h.current.id))
        assertTrue(result is SeasonSwitchOutcome.Loaded)
        val loaded = result as SeasonSwitchOutcome.Loaded
        assertEquals(176497, loaded.anime.getAnilistId())
        assertEquals(11, loaded.episodes.size)
    }

    @Test fun `resolution failures categorize accurately between missing catalog and timeout`() = runTest {
        val h = soloHarness()
        h.results = emptyList()
        val missingEx = assertThrows(SeasonProviderException::class.java) {
            runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) }
        }
        assertTrue(missingEx.message?.contains("Could not find matching provider catalog for this season") == true,
            "Expected missing catalog message but was: ${missingEx.message}")

        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            withTimeout(1L) { delay(50L) }
            AnimesPage(emptyList(), false)
        }
        val timeoutEx = assertThrows(SeasonProviderException::class.java) {
            runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) }
        }
        assertTrue(timeoutEx.message?.contains("Provider request timed out. Try again.") == true,
            "Expected timeout message but was: ${timeoutEx.message}")
    }

    @Test fun `ongoing proof is invalidated when new local episodes are appended`() = runTest {
        val h = Harness(graph(nodes.map { if (it.anilistId == 102) it.copy(episodes = null) else it }))
        h.episodeList = raw(5)
        val second = h.loaded()
        val progress = second.episodes.first().copy(lastSecondSeen = 123)
        h.episodeRows[second.anime.id] = listOf(progress) + second.episodes.drop(1) +
            raw(2, start = 6).mapIndexed { index, ep -> Episode.create().copyFromSEpisode(ep).copy(id = 6L + index, animeId = second.anime.id) }
        h.episodeList = raw(7)
        h.calls.clear()
        val refreshed = h.loaded()
        assertEquals(7, refreshed.episodes.size)
        assertTrue(h.calls.any { it.startsWith("episodes:") })
        // Production SyncEpisodesWithSource preserves existing progress; this harness
        // exercises invalidation/provider re-resolution rather than replacing that contract.
    }

    @Test fun `Sakamoto Days ONA format switches to Part 2 with provider TV format and paginated search without false discovery failure`() = runTest {
        val g = graph(listOf(
            FranchiseNode(177709, "SAKAMOTO DAYS", englishTitle = "Sakamoto Days", format = "ONA", seasonYear = 2025, episodes = 11, sequels = listOf(184237)),
            FranchiseNode(184237, "SAKAMOTO DAYS Part 2", englishTitle = "Sakamoto Days Part 2", format = "ONA", seasonYear = 2025, episodes = 11, prequels = listOf(177709)),
        ))
        val h = Harness(g)
        val current = h.current.copy(url = "/watch/sakamoto-days-sfdxz", title = "Sakamoto Days").withAnilistId(177709)
        h.rows[current.id] = current
        h.episodeRows[current.id] = raw(11).mapIndexed { i, ep -> Episode.create().copyFromSEpisode(ep).copy(id = i + 1L, animeId = current.id) }

        // Provider search returns page 1 and page 2 (with hasNextPage = true) simulating real AnimeKai multi-page search
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            val page = firstArg<Int>()
            val candidates = if (page == 1) {
                listOf(
                    entry("/watch/sakamoto-days-part-2-ychi1", "Sakamoto Days Part 2", null),
                    entry("/watch/sakamoto-days-sfdxz", "Sakamoto Days", null),
                )
            } else {
                listOf(entry("/watch/sakamoto-desu-ga", "Haven't You Heard? I'm Sakamoto", null))
            }
            AnimesPage(candidates, hasNextPage = true)
        }
        coEvery { h.source.getAnimeDetails(any()) } coAnswers {
            val seed = firstArg<SAnime>()
            if (seed.url.contains("part-2")) {
                entry("/watch/sakamoto-days-part-2-ychi1", "Sakamoto Days Part 2", null).apply {
                    initialized = true
                    description = "Type: TV | Premiered: Summer 2025 | Date aired: Jul 14, 2025"
                }
            } else {
                entry("/watch/sakamoto-days-sfdxz", "Sakamoto Days", null).apply {
                    initialized = true
                    description = "Type: TV | Premiered: Winter 2025 | Date aired: Jan 11, 2025"
                }
            }
        }
        coEvery { h.source.getEpisodeList(any()) } coAnswers { raw(11) }

        val result = h.switch(184237, currentRow = h.rows.getValue(current.id))
        assertTrue(result is SeasonSwitchOutcome.Loaded, "Expected SeasonSwitchOutcome.Loaded but got: $result")
        val loaded = result as SeasonSwitchOutcome.Loaded
        assertEquals(184237, loaded.anime.getAnilistId())
        assertEquals(11, loaded.episodes.size)
        assertEquals("/watch/sakamoto-days-part-2-ychi1", loaded.anime.url)
    }

    @Test fun `Sakamoto Days preserves cross-part isolation between Part 1 and Part 2`() = runTest {
        val g = graph(listOf(
            FranchiseNode(177709, "SAKAMOTO DAYS", englishTitle = "Sakamoto Days", format = "ONA", seasonYear = 2025, episodes = 11, sequels = listOf(184237)),
            FranchiseNode(184237, "SAKAMOTO DAYS Part 2", englishTitle = "Sakamoto Days Part 2", format = "ONA", seasonYear = 2025, episodes = 11, prequels = listOf(177709)),
        ))
        val h = Harness(g)
        val currentPart2 = h.current.copy(url = "/watch/sakamoto-days-part-2-ychi1", title = "Sakamoto Days Part 2").withAnilistId(184237)
        h.rows[currentPart2.id] = currentPart2
        h.episodeRows[currentPart2.id] = raw(11).mapIndexed { i, ep -> Episode.create().copyFromSEpisode(ep).copy(id = i + 1L, animeId = currentPart2.id) }

        h.results = listOf(
            entry("/watch/sakamoto-days-part-2-ychi1", "Sakamoto Days Part 2", null),
            entry("/watch/sakamoto-days-sfdxz", "Sakamoto Days", null),
        )
        coEvery { h.source.getAnimeDetails(any()) } coAnswers {
            val seed = firstArg<SAnime>()
            if (seed.url.contains("part-2")) {
                entry("/watch/sakamoto-days-part-2-ychi1", "Sakamoto Days Part 2", null).apply {
                    initialized = true
                    description = "Type: TV | Premiered: Summer 2025"
                }
            } else {
                entry("/watch/sakamoto-days-sfdxz", "Sakamoto Days", null).apply {
                    initialized = true
                    description = "Type: TV | Premiered: Winter 2025"
                }
            }
        }
        coEvery { h.source.getEpisodeList(any()) } coAnswers { raw(11) }

        // Switch from Part 2 back to Season 1
        val result = h.switch(177709, currentRow = h.rows.getValue(currentPart2.id))
        assertTrue(result is SeasonSwitchOutcome.Loaded)
        val loaded = result as SeasonSwitchOutcome.Loaded
        assertEquals(177709, loaded.anime.getAnilistId())
        assertEquals("/watch/sakamoto-days-sfdxz", loaded.anime.url)
    }

    @Test fun `truncated search without finding target candidate reports incomplete discovery`() = runTest {
        val h = soloHarness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            // Returns irrelevant titles and has next page
            AnimesPage(listOf(entry("/unrelated", "Completely Unrelated Anime", null)), hasNextPage = true)
        }
        val ex = assertThrows(SeasonProviderException::class.java) {
            runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) }
        }
        assertTrue(ex.message?.contains("Provider discovery was incomplete. Try again.") == true,
            "Expected incomplete discovery message but was: ${ex.message}")
    }

    @Test fun `secondary query failure or timeout does not veto verified candidate found by primary query`() = runTest {
        val h = soloHarness()
        // Primary query returns the verified candidate; secondary query throws
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            val q = secondArg<String>()
            if (q.contains("Solo Leveling Season 2", ignoreCase = true) || q.contains("Solo Leveling", ignoreCase = true)) {
                AnimesPage(listOf(entry("/watch/solo-leveling-s2", "Solo Leveling Season 2", 151807)), false)
            } else {
                throw java.io.IOException("Secondary query timed out")
            }
        }
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy().apply {
            description = "Type: TV | Premiered: Winter 2025"
        } }
        val result = h.switch(151807, currentRow = h.rows.getValue(h.current.id))
        assertTrue(result is SeasonSwitchOutcome.Loaded, "Expected SeasonSwitchOutcome.Loaded but got: $result")
        val loaded = result as SeasonSwitchOutcome.Loaded
        assertEquals(151807, loaded.anime.getAnilistId())
    }

    @Test fun `cancellation during provider call throws CancellationException and does not convert to provider timeout error`() = runTest {
        val h = soloHarness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            awaitCancellation()
        }
        val job = launch { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) }
        testScheduler.runCurrent()
        job.cancelAndJoin()
        // Verify job was cancelled cleanly
        assertTrue(job.isCancelled)
        // Verify current anime was untouched
        assertEquals(176496, h.rows.getValue(h.current.id).getAnilistId())
    }

    @Test fun `rapid Season 1 to Season 2 to Season 3 switching cancels superseded operations without timeout error and commits only final selection`() = runTest {
        val g = graph(listOf(
            FranchiseNode(101, "Series Season 1", englishTitle = "Series", episodes = 12, format = "TV", sequels = listOf(102)),
            FranchiseNode(102, "Series Season 2", englishTitle = "Series Season 2", episodes = 12, format = "TV", prequels = listOf(101), sequels = listOf(103)),
            FranchiseNode(103, "Series Season 3", englishTitle = "Series Season 3", episodes = 12, format = "TV", prequels = listOf(102)),
        ))
        val h = Harness(g)
        var s2Active = true
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            val q = secondArg<String>()
            if (q.contains("Season 2")) {
                if (s2Active) awaitCancellation()
                AnimesPage(listOf(entry("/s2", "Series Season 2", 102)), false)
            } else if (q.contains("Season 3")) {
                AnimesPage(listOf(entry("/s3", "Series Season 3", 103)), false)
            } else {
                AnimesPage(emptyList(), false)
            }
        }
        // Rapid switch: start switching to S2, then immediately switch to S3
        var currentRequestId = 1
        val jobS2 = launch {
            try {
                h.switch(102, valid = { currentRequestId == 1 })
            } catch (e: Exception) {
                // Expected to be cancelled or superseded
                assertTrue(e is CancellationException || e is IllegalStateException)
            }
        }
        testScheduler.runCurrent()
        // Now user selects Season 3
        currentRequestId = 2
        jobS2.cancelAndJoin()
        val resultS3 = h.switch(103, valid = { currentRequestId == 2 })
        assertTrue(resultS3 is SeasonSwitchOutcome.Loaded)
        val loaded = resultS3 as SeasonSwitchOutcome.Loaded
        assertEquals(103, loaded.anime.getAnilistId())
        assertEquals("/s3", loaded.anime.url)
    }

    @Test fun `truncated search with matching season number candidates verifies target season without incomplete discovery error`() = runTest {
        val g = graph(listOf(
            FranchiseNode(101, "Series Season 1", englishTitle = "Series", episodes = 12, format = "TV", sequels = listOf(102)),
            FranchiseNode(102, "Series Season 2", englishTitle = "Series Season 2", episodes = 12, format = "TV", prequels = listOf(101)),
        ))
        val h = Harness(g)
        // Provider search has next page (truncated), but returns Season 2 without Anilist ID
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            AnimesPage(listOf(entry("/s2", "Series Season 2 (Dub)", null)), hasNextPage = true)
        }
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy().apply {
            description = "Type: TV | Premiered: Spring 2025"
        } }
        val result = h.switch(102)
        assertTrue(result is SeasonSwitchOutcome.Loaded, "Expected SeasonSwitchOutcome.Loaded but got: $result")
        val loaded = result as SeasonSwitchOutcome.Loaded
        assertEquals(102, loaded.anime.getAnilistId())
    }

    @Test fun `exhausted search without candidates reports NOT_FOUND outcome category`() = runTest {
        val h = soloHarness()
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            AnimesPage(emptyList(), hasNextPage = false)
        }
        val ex = assertThrows(SeasonProviderException::class.java) {
            runBlocking { h.switch(151807, currentRow = h.rows.getValue(h.current.id)) }
        }
        assertEquals(tachiyomi.domain.entries.anime.model.franchise.SeasonProviderOutcome.NOT_FOUND, ex.outcome)
        assertTrue(ex.message?.contains("Could not find matching provider catalog for this season") == true)
        assertEquals(false, ex.diagnostics?.isTruncated)
    }

    @Test fun `truncated search with multiple viable candidates presents manual selection instead of failing`() = runTest {
        val g = graph(listOf(
            FranchiseNode(101, "Series Season 1", englishTitle = "Series", episodes = 12, format = "TV", sequels = listOf(102)),
            FranchiseNode(102, "Series Season 2", englishTitle = "Series Season 2", episodes = 12, format = "TV", prequels = listOf(101)),
        ))
        val h = Harness(g)
        coEvery { h.source.getSearchAnime(any(), any(), any()) } coAnswers {
            AnimesPage(listOf(
                entry("/s2-sub", "Series Season 2 (Sub)", null),
                entry("/s2-dub", "Series Season 2 (Dub)", null),
            ), hasNextPage = true)
        }
        coEvery { h.source.getAnimeDetails(any()) } answers { firstArg<SAnime>().copy().apply {
            description = "Type: TV | Premiered: Spring 2025"
        } }
        val result = h.switch(102)
        assertTrue(result is SeasonSwitchOutcome.Choose, "Expected SeasonSwitchOutcome.Choose but got: $result")
        val choose = result as SeasonSwitchOutcome.Choose
        assertEquals(2, choose.choices.size)
    }
}

