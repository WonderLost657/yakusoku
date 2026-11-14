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
) {
    private val session = SeasonResolutionSession()
    private val timings = SeasonSwitchTimings { stage, ms ->
        logcat.logcat("SeasonSwitch") { "SeasonSwitch stage=$stage durationMs=$ms" }
    }
    suspend fun switch(
        current: Anime,
        graph: FranchiseGraph,
        targetId: Int,
        source: AnimeHttpSource,
        confirmed: SeasonProviderChoice? = null,
        isCurrent: () -> Boolean = { true },
    ): SeasonSwitchOutcome {
        fun checkCurrent() { check(isCurrent()) { "Season request is no longer current" } }
        val activeId = requireNotNull(current.getAnilistId())
        require(current.source == source.id)
        val target = timings.measure("canonical_identity") { FranchiseIdentity.requireSeason(graph, activeId, targetId) }
        val cached = timings.measure("mapping_cache") { current.memo.seasonProviderMapping(source.id, targetId, graph.franchiseId) }
        val activeMapping = current.memo.seasonProviderMapping(source.id, activeId, graph.franchiseId)
        suspend fun knownCatalogs() =
            (repository.getLibraryAnime().map { it.anime } + repository.getWatchedAnimeNotInLibrary())
                .filter { it.source == source.id && it.getAnilistId() == targetId }.distinctBy { it.url }.map { it.toSAnime() }
        val result = SeasonProviderResolver(source, knownIdentity = { url ->
            repository.getAnimeByUrlAndSourceId(url, source.id)?.getAnilistId()
        }, session = session, timings = timings).resolve(graph, activeId, targetId,
            cached, confirmed, current.toSAnime(), activeMapping = activeMapping, knownCatalogLookup = ::knownCatalogs)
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
        val loadedEpisodes = episodes.getEpisodeByAnimeId(destination.id)
        require(loadedEpisodes.isNotEmpty() && loadedEpisodes.all { it.animeId == destination.id }) { "No episodes loaded for selected season" }
        val fresh = repository.getAnimeById(destination.id)
        require(fresh.getAnilistId() == targetId) { "Destination identity changed during loading" }
        // Merge into the latest memo so episode sync and concurrent metadata writes are retained.
        val saved = fresh.copy(memo = JsonObject(fresh.memo.withSeasonProviderMappingsFrom(current.memo).withSeasonProviderMapping(result.mapping).toMutableMap().apply {
            put(FRANCHISE_CACHE_KEY, requireNotNull(destination.memo[FRANCHISE_CACHE_KEY]))
            put(PROVIDER_URL_KEY, JsonPrimitive(choice.anime.url))
            put("yakusoku.season_catalog", Json.encodeToJsonElement(choice.catalog))
        }))
        check(timings.measure("database_persistence") { repository.updateAnime(AnimeUpdate(id = saved.id, memo = saved.memo, initialized = true, fetchType = FetchType.Episodes,
            title = if (canonicalView) target.title else null)) }) { "Unable to save season mapping" }
        if (current.id != saved.id) {
            val origin = repository.getAnimeById(current.id)
            currentCoroutineContext().ensureActive(); checkCurrent()
            check(repository.updateAnime(AnimeUpdate(id = current.id, memo = origin.memo.withSeasonProviderMapping(result.mapping))))
        }
        currentCoroutineContext().ensureActive(); checkCurrent()
        return SeasonSwitchOutcome.Loaded(repository.getAnimeById(saved.id), loadedEpisodes)
    }
}
