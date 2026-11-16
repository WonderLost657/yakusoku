package eu.kanade.tachiyomi.ui.entries.anime

import eu.kanade.domain.entries.anime.model.toDomainAnime
import eu.kanade.domain.entries.anime.model.toSAnime
import eu.kanade.domain.items.episode.interactor.SyncEpisodesWithSource
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.animesource.model.FetchType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*
import tachiyomi.domain.entries.anime.interactor.NetworkToLocalAnime
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeUpdate
import tachiyomi.domain.entries.anime.model.getAnilistId
import tachiyomi.domain.entries.anime.model.withAnilistId
import tachiyomi.domain.entries.anime.model.franchise.*
import tachiyomi.domain.entries.anime.repository.AnimeRepository
import tachiyomi.domain.items.episode.model.Episode
import tachiyomi.domain.items.episode.repository.EpisodeRepository

sealed interface SeasonSwitchOutcome {
    data class Choose(val choices: List<SeasonProviderChoice>) : SeasonSwitchOutcome
    data class Loaded(val anime: Anime, val episodes: List<Episode>) : SeasonSwitchOutcome
}

/** Prepares a complete destination; the caller publishes visible state only after Loaded. */
class SeasonSwitchCoordinator(
    private val repository: AnimeRepository,
    private val episodes: EpisodeRepository,
    private val networkToLocal: NetworkToLocalAnime,
    private val syncEpisodes: SyncEpisodesWithSource,
    private val timings: SeasonSwitchTimings = SeasonSwitchTimings { stage, ms ->
        logcat.logcat("SeasonSwitch") { "SeasonSwitch stage=$stage durationMs=$ms" }
    },
) {
    private val session = SeasonResolutionSession()
    suspend fun switch(
        current: Anime,
        graph: FranchiseGraph,
        targetId: Int,
        source: AnimeHttpSource,
        confirmed: SeasonProviderChoice? = null,
        isCurrent: () -> Boolean = { true },
    ): SeasonSwitchOutcome {
        fun checkCurrent() { check(isCurrent()) { "Season request is no longer current" } }
        val activeId = requireNotNull(current.getAnilistId() ?: graph.seedAnilistId.takeIf { graph.containsAnilistId(it) } ?: graph.primaryAnilistId)
        require(current.source == source.id)
        val target = timings.measure("canonical_identity") { FranchiseIdentity.requireSeason(graph, activeId, targetId) }
        // Read the latest memo, not the screen snapshot captured before an earlier switch.
        var origin = repository.getAnimeById(current.id)
        require(origin.source == source.id && (origin.getAnilistId() == null || origin.getAnilistId() == activeId || graph.containsAnilistId(origin.getAnilistId()!!))) { "Active catalog identity changed" }
        // Cancelling a pending switch by choosing the already displayed installment needs no discovery.
        // This restores existing content only; it does not infer a new catalog mapping or offsets.
        if (confirmed == null && targetId == activeId && origin.initialized &&
            origin.memo.seasonProviderMapping(source.id, activeId, graph.franchiseId)?.sourceOrigin.let { it == null || it == source.baseUrl }) {
            val currentEpisodes = timings.measure("episode_cache") { episodes.getEpisodeByAnimeId(origin.id) }
            if (currentEpisodes.isNotEmpty() && currentEpisodes.all { it.animeId == origin.id &&
                it.memo[CANONICAL_EPISODE_KEY]?.jsonPrimitive?.intOrNull.let { tag -> tag == null || tag == activeId } }) {
                currentCoroutineContext().ensureActive(); checkCurrent()
                timings.record("active_selection_restored")
                return SeasonSwitchOutcome.Loaded(origin, currentEpisodes)
            }
        }
        if (confirmed == null) {
            ensureExactProjection(origin, graph, source, ::checkCurrent)
            origin = repository.getAnimeById(current.id)
        }
        val cached = timings.measure("mapping_cache") { origin.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId) }
        val activeMapping = origin.memo.seasonProviderMapping(source.id, activeId, graph.franchiseId)
        if (confirmed == null && cached != null) {
            storedProjection(cached, graph, targetId, source, ::checkCurrent)?.let {
                timings.record("local_projection_hit")
                return shareAssociations(origin, it, cached, ::checkCurrent)
            }
        }
        var sourceRows: List<Anime>? = null
        suspend fun knownRows(): List<Anime> = sourceRows ?: timings.measure("stored_catalog_lookup") {
            repository.getAnimeBySourceId(source.id).filter {
                it.getAnilistId() == targetId && it.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId)
                    ?.sourceOrigin.let { origin -> origin == null || origin == source.baseUrl }
            }
        }.also { sourceRows = it }
        if (confirmed == null) {
            val rows = knownRows()
            if (rows.size == 1) {
                val row = rows.single()
                val mapping = row.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId)
                    ?: ensureExactProjection(row, graph, source, ::checkCurrent)
                if (mapping != null) storedProjection(mapping, graph, targetId, source, ::checkCurrent)?.let {
                    timings.record("local_catalog_hit")
                    return shareAssociations(origin, it, mapping, ::checkCurrent)
                }
            }
        }
        suspend fun knownCatalogs() = knownRows().distinctBy { it.url }.map { it.toSAnime() }
        val storedCatalog = if (cached?.sourceOrigin == source.baseUrl) {
            val row = repository.getAnimeByUrlAndSourceId(cached.projection?.localUrl ?: cached.url, source.id)
            row?.takeIf { it.initialized && it.getAnilistId() == targetId && it.toSAnime().url == cached.url }?.toSAnime()?.apply {
                title = cached.catalog.title
                if (row.url != url) memo = JsonObject(memo - "yakusoku.anilist_id")
            }
        } else null
        val cleanOriginCatalog = origin.toSAnime().apply {
            val providerUrl = origin.memo[PROVIDER_URL_KEY]?.jsonPrimitive?.contentOrNull
            if (providerUrl != null) {
                url = providerUrl
            } else {
                url = url.replace(Regex("""(?:\?|&)yakusoku_installment=\d+"""), "")
                    .let { if (it.contains("?") || !it.contains("&")) it else it.replaceFirst("&", "?") }
            }
        }
        val result = SeasonProviderResolver(source, knownIdentity = { url ->
            repository.getAnimeByUrlAndSourceId(url, source.id)?.getAnilistId()
        }, session = session, timings = timings).resolve(graph, activeId, targetId,
            cached, confirmed, cleanOriginCatalog, activeMapping = activeMapping, knownCatalogLookup = ::knownCatalogs, storedCatalog = storedCatalog, isCurrent = isCurrent)
        currentCoroutineContext().ensureActive(); checkCurrent()
        if (result is SeasonProviderResult.Choose) return SeasonSwitchOutcome.Choose(result.choices)
        result as SeasonProviderResult.Ready
        val choice = result.choice
        val combined = choice.layout.layout != CatalogLayout.EXACT_PART
        val existing = repository.getAnimeByUrlAndSourceId(choice.anime.url, source.id)
            ?: repository.getAnimeByUrlAndSourceId(choice.anime.url.substringBefore('#'), source.id)
        val canonicalView = combined || existing?.fetchType == FetchType.Seasons
        val localUrl = if (canonicalView) scopedSeasonUrl(choice.anime.url, targetId)
            else existing?.takeIf { it.getAnilistId() == targetId }?.url ?: choice.anime.url
        val previouslyLoaded = repository.getAnimeByUrlAndSourceId(localUrl, source.id)
        if (previouslyLoaded?.getAnilistId() == targetId &&
            previouslyLoaded.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId)
                ?.takeIf { it.sourceOrigin == result.mapping.sourceOrigin }?.catalog == result.mapping.catalog &&
            previouslyLoaded.getFranchiseGraph() == graph) {
            val stored = timings.measure("episode_cache") { episodes.getEpisodeByAnimeId(previouslyLoaded.id) }
            if (stored.isNotEmpty() && stored.size == choice.episodes.size && stored.all { localEpisode ->
                    localEpisode.animeId == previouslyLoaded.id && choice.episodes.any {
                        it.url == localEpisode.url && it.episode_number.toDouble() == localEpisode.episodeNumber && it.name == localEpisode.name
                    }
                }) {
                currentCoroutineContext().ensureActive(); checkCurrent()
                return SeasonSwitchOutcome.Loaded(previouslyLoaded, stored)
            }
        }
        val incoming = choice.anime.toDomainAnime(source.id)
        // A shared provider's root AniDB/Kitsu IDs and user metadata do not describe this new canonical view.
        val incomingMemo = if (canonicalView) JsonObject(incoming.memo.filterKeys {
            !it.startsWith("yakusoku.") && !it.startsWith("anidb") && !it.startsWith("kitsu")
        }) else incoming.memo
        val seed = incoming.copy(url = localUrl, memo = incomingMemo, fetchType = FetchType.Episodes).withAnilistId(targetId)
        val local = networkToLocal.await(seed)
        require(local.getAnilistId() == targetId) { "Provider entry has a conflicting confirmed identity" }
        val memo = JsonObject(local.memo.withSeasonProviderMapping(result.mapping).toMutableMap().apply {
            put(PROVIDER_URL_KEY, JsonPrimitive(choice.anime.url))
            put("yakusoku.season_catalog", Json.encodeToJsonElement(choice.catalog))
        })
        val destination = local.copy(memo = memo, initialized = true, fetchType = FetchType.Episodes,
            title = if (canonicalView) target.title else local.title).withFranchiseGraph(graph)
        currentCoroutineContext().ensureActive(); checkCurrent()
        timings.measure("episode_persistence") { syncEpisodes.await(choice.episodes, destination, source, manualFetch = true) }
        currentCoroutineContext().ensureActive(); checkCurrent()
        val expected = choice.episodes.associate { it.url to it.episode_number.toDouble() }
        val loadedEpisodes = episodes.getEpisodeByAnimeId(destination.id).filter {
            expected[it.url] == it.episodeNumber && it.animeId == destination.id &&
                it.memo[CANONICAL_EPISODE_KEY]?.jsonPrimitive?.intOrNull.let { id -> id == null || id == targetId }
        }
        require(loadedEpisodes.isNotEmpty() && loadedEpisodes.size == expected.size) { "Incomplete episode projection for selected season" }
        val durableMapping = result.mapping.copy(projection = SeasonStoredProjection(
            destination.url, target.episodes, FranchiseOffsetCalculator.calculateOffsets(graph), expected,
        ))
        val fresh = repository.getAnimeById(destination.id)
        require(fresh.getAnilistId() == targetId) { "Destination identity changed during loading" }
        // Merge into the latest memo so episode sync and concurrent metadata writes are retained.
        val saved = fresh.copy(memo = JsonObject(fresh.memo.withSeasonProviderMappingsFrom(origin.memo).withSeasonProviderMapping(durableMapping).toMutableMap().apply {
            put(FRANCHISE_CACHE_KEY, requireNotNull(destination.memo[FRANCHISE_CACHE_KEY]))
            put(PROVIDER_URL_KEY, JsonPrimitive(choice.anime.url))
            put("yakusoku.season_catalog", Json.encodeToJsonElement(choice.catalog))
        }))
        check(timings.measure("database_persistence") { repository.updateAnime(AnimeUpdate(id = saved.id, memo = saved.memo, initialized = true, fetchType = FetchType.Episodes,
            title = if (canonicalView) target.title else null)) }) { "Unable to save season mapping" }
        if (current.id != saved.id) {
            val origin = repository.getAnimeById(current.id)
            currentCoroutineContext().ensureActive(); checkCurrent()
            check(repository.updateAnime(AnimeUpdate(id = current.id, memo = origin.memo.withSeasonProviderMapping(durableMapping))))
        }
        currentCoroutineContext().ensureActive(); checkCurrent()
        return SeasonSwitchOutcome.Loaded(repository.getAnimeById(saved.id), loadedEpisodes)
    }

    /** A confirmed local canonical row plus observed 1-based episodes proves a separate catalog. */
    private suspend fun ensureExactProjection(row: Anime, graph: FranchiseGraph, source: AnimeHttpSource, checkCurrent: () -> Unit): SeasonProviderMapping? {
        val id = row.getAnilistId() ?: return null
        val target = graph.canonSeasons.firstOrNull { it.anilistId == id }
            ?: graph.relatedMedia.firstOrNull { it.anilistId == id }
            ?: return null
        val aliases = listOfNotNull(target.title, target.englishTitle, target.romajiTitle, target.nativeTitle) + target.synonyms
        if (!FranchiseIdentity.sameFranchiseTitle(row.title, aliases)) return null
        val existing = row.memo.seasonProviderMapping(source.id, id, graph.franchiseId)
        if (existing != null) return existing.takeIf { it.sourceOrigin == source.baseUrl }
        if (!row.initialized || row.source != source.id || row.fetchType != FetchType.Episodes || row.toSAnime().url != row.url) return null
        val stored = timings.measure("episode_cache") { episodes.getEpisodeByAnimeId(row.id) }
        val count = target.episodes?.takeIf { it > 0 } ?: return null
        if (stored.size != count || stored.map { it.episodeNumber }.sorted() != (1..count).map { it.toDouble() } ||
            stored.any { it.animeId != row.id || it.url.isBlank() ||
                it.memo[CANONICAL_EPISODE_KEY]?.jsonPrimitive?.intOrNull.let { tag -> tag != null && tag != id } } ||
            stored.map { it.url }.distinct().size != count) return null
        val mapping = SeasonProviderMapping(source.id, id, graph.franchiseId, row.url,
            ProviderCatalogEntry(source.id.toString(), row.url, row.title, totalEpisodes = count, matchedAnilistIds = listOf(id)),
            System.currentTimeMillis(), "verified", layout = CatalogLayout.EXACT_PART, sourceOrigin = source.baseUrl,
            projection = SeasonStoredProjection(row.url, count, FranchiseOffsetCalculator.calculateOffsets(graph), stored.associate { it.url to it.episodeNumber }))
        currentCoroutineContext().ensureActive(); checkCurrent()
        val fresh = repository.getAnimeById(row.id)
        require(fresh.getAnilistId() == id && fresh.source == source.id)
        check(timings.measure("database_persistence") { repository.updateAnime(AnimeUpdate(row.id, memo = fresh.memo.withSeasonProviderMapping(mapping))) })
        return mapping
    }

    /** Zero provider calls. Verify current DB identities and URL/number membership; keep progress intact. */
    private suspend fun storedProjection(mapping: SeasonProviderMapping, graph: FranchiseGraph, targetId: Int, source: AnimeHttpSource, checkCurrent: () -> Unit): SeasonSwitchOutcome.Loaded? {
        if (!mapping.isValidFor(source.id, targetId, graph.franchiseId, source.baseUrl) || mapping.sourceOrigin != source.baseUrl) return null
        val proof = mapping.projection ?: return null
        val target = graph.canonSeasons.firstOrNull { it.anilistId == targetId }
            ?: graph.relatedMedia.firstOrNull { it.anilistId == targetId }
            ?: return null
        val aliases = listOfNotNull(target.title, target.englishTitle, target.romajiTitle, target.nativeTitle) + target.synonyms
        if (!FranchiseIdentity.sameFranchiseTitle(mapping.catalog.title, aliases) ||
            mapping.catalog.matchedAnilistIds.any { id -> !graph.containsAnilistId(id) }) return null
        if (proof.targetEpisodeCount != target.episodes || proof.episodes.isEmpty() || mapping.layout == null) return null
        if (mapping.layout != CatalogLayout.EXACT_PART && proof.offsets != FranchiseOffsetCalculator.calculateOffsets(graph)) return null
        val row = repository.getAnimeByUrlAndSourceId(proof.localUrl, source.id) ?: return null
        if (row.getAnilistId() != targetId || row.toSAnime().url != mapping.url || !row.initialized) return null
        val own = row.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId) ?: return null
        if (own.url != mapping.url || own.sourceOrigin != source.baseUrl || own.projection != proof || own.layout != mapping.layout || own.catalog != mapping.catalog) return null
        val selected = timings.measure("episode_cache") { episodes.getEpisodeByAnimeId(row.id) }
        // Compare the complete row set before selecting proof members. Filtering
        // first hides newly aired episodes and falsely validates a stale proof.
        if (selected.any { proof.episodes[it.url] != it.episodeNumber }) return null
        if (selected.size != proof.episodes.size || selected.any { it.animeId != row.id ||
            it.memo[CANONICAL_EPISODE_KEY]?.jsonPrimitive?.intOrNull.let { tag -> tag != null && tag != targetId } }) return null
        currentCoroutineContext().ensureActive(); checkCurrent()
        return SeasonSwitchOutcome.Loaded(row.withFranchiseGraph(graph), selected)
    }

    private suspend fun shareAssociations(origin: Anime, loaded: SeasonSwitchOutcome.Loaded, mapping: SeasonProviderMapping, checkCurrent: () -> Unit): SeasonSwitchOutcome.Loaded {
        for (id in listOf(origin.id, loaded.anime.id).distinct()) {
            currentCoroutineContext().ensureActive(); checkCurrent()
            val fresh = repository.getAnimeById(id)
            val memo = JsonObject(fresh.memo.withSeasonProviderMappingsFrom(origin.memo).withSeasonProviderMappingsFrom(loaded.anime.memo).withSeasonProviderMapping(mapping).toMutableMap().apply {
                if (id == loaded.anime.id) loaded.anime.memo[FRANCHISE_CACHE_KEY]?.let { put(FRANCHISE_CACHE_KEY, it) }
            })
            if (memo != fresh.memo) check(timings.measure("database_persistence") { repository.updateAnime(AnimeUpdate(id, memo = memo)) })
        }
        currentCoroutineContext().ensureActive(); checkCurrent()
        return loaded.copy(anime = repository.getAnimeById(loaded.anime.id))
    }

}
