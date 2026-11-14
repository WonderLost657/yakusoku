package tachiyomi.domain.entries.anime.model.franchise

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import eu.kanade.tachiyomi.metadata.anilist.ANILIST_ID_KEY
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import tachiyomi.domain.items.episode.service.EpisodeRecognition
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

private const val MAPPINGS_KEY = "yakusoku.season_provider_mappings"
const val CANONICAL_EPISODE_KEY = "yakusoku.canonical_episode_anilist_id"
const val PROVIDER_URL_KEY = "yakusoku.season_provider_url"

@Serializable
data class SeasonProviderMapping(
    val providerId: Long,
    val targetId: Int,
    val franchiseId: String,
    val url: String,
    val catalog: ProviderCatalogEntry,
    val timestamp: Long,
)

fun JsonObject.seasonProviderMapping(source: Long, target: Int, franchise: String): SeasonProviderMapping? = runCatching {
    val mapping = Json.decodeFromJsonElement<SeasonProviderMapping>((this[MAPPINGS_KEY] as JsonObject)["$source:$target"]!!)
    mapping.takeIf { it.providerId == source && it.targetId == target && it.franchiseId == franchise &&
        it.url.isNotBlank() && it.catalog.providerId == source.toString() && it.catalog.entryId == it.url &&
        System.currentTimeMillis() - it.timestamp in 0..RESOLUTION_CACHE_TTL_MS }
}.getOrNull()

fun JsonObject.withSeasonProviderMapping(mapping: SeasonProviderMapping): JsonObject = JsonObject(toMutableMap().apply {
    put(MAPPINGS_KEY, JsonObject(((this[MAPPINGS_KEY] as? JsonObject)?.toMutableMap() ?: mutableMapOf()).apply {
        put("${mapping.providerId}:${mapping.targetId}", Json.encodeToJsonElement(mapping))
    }))
})

/** A separate local row for a canonical view of a combined provider catalog. Never sent to a source. */
fun scopedSeasonUrl(url: String, anilistId: Int): String =
    url.substringBefore('#') + (if ('?' in url.substringBefore('#')) "&" else "?") +
        "yakusoku_installment=$anilistId" + url.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }

sealed interface SeasonProviderResult {
    data class Ready(val choice: SeasonProviderChoice, val mapping: SeasonProviderMapping) : SeasonProviderResult
    data class Choose(val choices: List<SeasonProviderChoice>) : SeasonProviderResult
}

data class SeasonProviderChoice(
    val anime: SAnime,
    val catalog: ProviderCatalogEntry,
    val layout: ProviderCatalogLayout,
    val episodes: List<SEpisode>,
    val verified: Boolean,
)

class SeasonProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)
private class ProviderRequestFailure(cause: Exception) : Exception(cause)
private suspend fun <T> providerCall(block: suspend () -> T): T = try { block() }
catch (e: CancellationException) { throw e } catch (e: Exception) { throw ProviderRequestFailure(e) }

/** Searches, hydrates, verifies catalog scope, and resolves actual episode URLs before committing a switch. */
class SeasonProviderResolver(
    private val source: AnimeHttpSource,
    private val knownIdentity: suspend (String) -> Int? = { null },
) {
    suspend fun resolve(
        graph: FranchiseGraph,
        activeId: Int,
        targetId: Int,
        cached: SeasonProviderMapping? = null,
        confirmed: SeasonProviderChoice? = null,
        currentCatalog: SAnime? = null,
        knownCatalogs: List<SAnime> = emptyList(),
    ): SeasonProviderResult {
        val target = FranchiseIdentity.requireSeason(graph, activeId, targetId)
        val offsets = FranchiseOffsetCalculator.calculateOffsets(graph)
        fun aliases(node: FranchiseNode) = (listOfNotNull(node.title, node.englishTitle, node.romajiTitle, node.nativeTitle) + node.synonyms)
            .filter { it.isNotBlank() }.distinct()
        val targetAliases = aliases(target)
        val sourceId = source.id
        var networkError: Exception? = null
        var discoveryComplete = true
        var unresolvedCatalog = false
        suspend fun inspect(seed: SAnime, trusted: ProviderCatalogEntry? = null, userConfirmed: Boolean = false): SeasonProviderChoice? {
            currentCoroutineContext().ensureActive()
            val details = providerCall { source.getAnimeDetails(seed.copy()) }
            val detailUrl = runCatching { details.url }.getOrNull()?.takeIf { it.isNotBlank() }
            fun catalogPath(url: String): String = runCatching {
                val uri = java.net.URI(url.substringBefore('#'))
                uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
            }.getOrDefault(url.substringBefore('#'))
            if (detailUrl != null && catalogPath(detailUrl) != catalogPath(seed.url)) return null
            val actual = seed.copy().apply {
                if (detailUrl != null) url = detailUrl
                if (details.title.isNotBlank()) title = details.title
                artist = details.artist ?: artist; author = details.author ?: author
                genre = details.genre ?: genre; background_url = details.background_url ?: background_url
                if (details.status != SAnime.UNKNOWN) status = details.status
                initialized = details.initialized
                description = details.description ?: description
                thumbnail_url = details.thumbnail_url ?: thumbnail_url
                // Retain the provider internal fragment while validating both aliases against stored identity.
                memo = JsonObject(memo.toMutableMap().apply { putAll(details.memo) })
            }
            val ids = listOfNotNull(seed.getAnilistId(), details.getAnilistId(), knownIdentity(seed.url),
                detailUrl?.let { knownIdentity(it) }, knownIdentity(seed.url.substringBefore('#')),
                detailUrl?.let { knownIdentity(it.substringBefore('#')) }).distinct()
            // Explicit single-installment identities cannot be overwritten, even by confirmation.
            if (ids.size > 1) return null
            if (ids.any { id -> graph.canonSeasons.none { it.anilistId == id } }) return null
            val relevant = FranchiseIdentity.sameFranchiseTitle(actual.title, targetAliases)
            if (!relevant) return null
            val format = Regex("(?i)(?:^|[|\\n])\\s*(?:\\*\\*)?Type:?(?:\\*\\*)?\\s*:?\\s*(TV|MOVIE|OVA|ONA|SPECIAL)")
                .find(actual.description.orEmpty())?.groupValues?.get(1)
            if (format != null && target.format != null && format.uppercase().removeSuffix("_SHORT") != target.format.uppercase().removeSuffix("_SHORT")) return null
            val raw = normalizedProviderEpisodes(actual.title, providerCall { source.getEpisodeList(actual.copy()) })
            currentCoroutineContext().ensureActive()
            if (raw.isEmpty()) return null
            val providerEpisodes = raw.map { it.toProviderEpisode() }
            // Confirmed identity alone does not prove 1-based numbering or catalog layout.
            var catalog = trusted?.copy(title = actual.title, entryId = actual.url) ?: ProviderCatalogEntry(
                providerId = sourceId.toString(), entryId = actual.url, title = actual.title,
                totalEpisodes = providerEpisodes.count { !it.isSpecial && it.episodeNumber > 0 },
            )
            var layout = ProviderCatalogLayoutResolver.resolveLayout(targetId, graph, offsets, catalog, providerEpisodes)
            // A root-shaped catalog covering exactly the verified mainline counts is a proposal,
            // never an automatic identity association. The viewer must confirm its coverage.
            if (layout.layout == null && graph.integrity == GraphIntegrity.VALID &&
                graph.canonSeasons.all { (it.episodes ?: 0) > 0 } &&
                graph.canonSeasons.firstOrNull()?.let { FranchiseIdentity.matchesTitle(actual.title, aliases(it)) } == true) {
                val expected = graph.canonSeasons.sumOf { requireNotNull(it.episodes) }
                val numbered = providerEpisodes.filter { !it.isSpecial }.map { it.episodeNumber }.distinct().sorted()
                if (numbered == (1..expected).map { it.toDouble() }) {
                    val proposal = catalog.copy(isFranchiseRoot = true)
                    val proposed = ProviderCatalogLayoutResolver.resolveLayout(targetId, graph, offsets, proposal, providerEpisodes)
                    if (proposed.isOffsetVerified) { catalog = proposal; layout = proposed }
                }
            }
            val aggregate = layout.layout in listOf(CatalogLayout.MERGED_SEASON, CatalogLayout.ABSOLUTE_ROOT)
            val entryPart = FranchiseOffsetCalculator.parseSeasonPart(actual.title)
            val targetPart = FranchiseOffsetCalculator.parseSeasonPart(target.title)
            if (!aggregate && ((entryPart.seasonNumber != null && targetPart.seasonNumber != null &&
                    entryPart.seasonNumber != targetPart.seasonNumber) ||
                (entryPart.partNumber != null && targetPart.partNumber != null && entryPart.partNumber != targetPart.partNumber))) return null
            if (ids.any { it != targetId } && !aggregate) return null
            if ((ids.contains(targetId) || userConfirmed) && layout.layout == null && raw.minOf { it.episode_number } == 1f &&
                (target.episodes == null || raw.count { it.episode_number > 0 } <= target.episodes)) {
                // User/external identity establishes which installment this entry represents; numbering is observed.
                layout = ProviderCatalogLayout(CatalogLayout.EXACT_PART, LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = 0, appliedAbsoluteOffset = offsets.getOffsets(targetId)?.absoluteOffset,
                    targetAnilistId = targetId, providerEntryId = actual.url, isOffsetVerified = true)
            }
            if (layout.layout == null || !layout.isOffsetVerified ||
                layout.confidence !in listOf(LayoutConfidence.HIGH_CONFIDENCE, LayoutConfidence.MEDIUM_CONFIDENCE)) { unresolvedCatalog = true; return null }
            // Use the common engine, including its verified offsets, to select canonical episode URLs.
            if (layout.layout == CatalogLayout.EXACT_PART && (ids.contains(targetId) || userConfirmed || trusted != null)) {
                catalog = catalog.copy(matchedAnilistIds = listOf(targetId))
            }
            val resolved = projectSeasonEpisodes(graph, targetId, catalog, raw, layout)
            if (resolved.isEmpty()) return null
            return SeasonProviderChoice(actual, catalog, layout, resolved, (ids.contains(targetId) && !aggregate) || trusted != null || userConfirmed)
        }
        suspend fun safeInspect(seed: SAnime, trusted: ProviderCatalogEntry? = null): SeasonProviderChoice? = try {
            inspect(seed, trusted)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if (e is ProviderRequestFailure) networkError = e else unresolvedCatalog = true; null }
        if (confirmed != null) {
            require(confirmed.layout.targetAnilistId == targetId && confirmed.catalog.providerId == sourceId.toString() && confirmed.catalog.entryId == confirmed.anime.url)
            val fresh = inspect(confirmed.anime, confirmed.catalog, userConfirmed = true)
                ?: throw SeasonProviderException("This provider entry no longer verifies for the selected season")
            return ready(graph, targetId, fresh)
        }
        if (cached != null && cached.providerId == sourceId && cached.targetId == targetId && cached.franchiseId == graph.franchiseId &&
            cached.catalog.entryId == cached.url && System.currentTimeMillis() - cached.timestamp in 0..RESOLUTION_CACHE_TTL_MS) {
            val seed = SAnime.create().apply { url = cached.url; title = cached.catalog.title }
            safeInspect(seed, cached.catalog)?.let { return ready(graph, targetId, it) }
        }
        val savedChoices = knownCatalogs.distinctBy { it.url.substringBefore('#') }.mapNotNull { safeInspect(it) }
        if (savedChoices.size == 1 && savedChoices.single().verified) return ready(graph, targetId, savedChoices.single())
        if (savedChoices.isNotEmpty()) return SeasonProviderResult.Choose(savedChoices)
        val seeds = linkedMapOf<String, SAnime>()
        currentCatalog?.takeIf { it.url.isNotBlank() }?.copy()?.let { catalog ->
            // This ID describes the local canonical view, not necessarily the shared remote catalog.
            if (catalog.memo[PROVIDER_URL_KEY] != null) catalog.memo = JsonObject(catalog.memo - ANILIST_ID_KEY)
            seeds[catalog.url.substringBefore('#')] = catalog
        }
        // Root/part aliases discover combined catalogs too. They do not authorize navigation.
        val queries = (targetAliases + graph.canonSeasons.firstOrNull()?.let(::aliases).orEmpty()).distinct()
        for (query in queries) {
            for (page in 1..2) {
                currentCoroutineContext().ensureActive()
                val response = try { providerCall { source.getSearchAnime(page, query, source.getFilterList()) } }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { networkError = e; break }
                response.animes.filter { it.url.isNotBlank() &&
                    (it.getAnilistId() == targetId || FranchiseIdentity.sameFranchiseTitle(it.title, targetAliases)) }
                    .forEach { seeds.putIfAbsent(it.url.substringBefore('#'), it) }
                if (page == 2 && response.hasNextPage) discoveryComplete = false
                if (!response.hasNextPage) break
            }
        }
        val choices = seeds.values.take(20).mapNotNull { safeInspect(it) }
        val verified = choices.filter { it.verified }
        // An incomplete search cannot establish that a verified result is unambiguous.
        if (verified.size == 1 && networkError == null && discoveryComplete && seeds.size <= 20) return ready(graph, targetId, verified.single())
        if (choices.isNotEmpty()) return SeasonProviderResult.Choose(choices)
        if (networkError != null) throw SeasonProviderException("Provider request failed. Try again.", networkError)
        if (unresolvedCatalog) throw SeasonProviderException("Provider catalog identity or offsets could not be verified")
        throw SeasonProviderException("No available provider episodes found for this season")
    }

    private fun ready(graph: FranchiseGraph, target: Int, choice: SeasonProviderChoice): SeasonProviderResult.Ready =
        SeasonProviderResult.Ready(choice, SeasonProviderMapping(source.id, target, graph.franchiseId,
            choice.anime.url, choice.catalog, System.currentTimeMillis()))
}

private fun normalizedProviderEpisodes(title: String, episodes: List<SEpisode>): List<SEpisode> = episodes.map { original ->
    SEpisode.create().apply {
        copyFrom(original)
        episode_number = EpisodeRecognition.parseEpisodeNumber(title, name, episode_number.toDouble()).toFloat()
    }
}

/** Re-evaluate layout from raw catalogs on refresh; no guessed counts or offsets. */
fun projectSeasonEpisodes(
    graph: FranchiseGraph, targetId: Int, catalog: ProviderCatalogEntry, rawEpisodes: List<SEpisode>,
    knownLayout: ProviderCatalogLayout? = null,
): List<SEpisode> {
    val target = graph.canonSeasons.single { it.anilistId == targetId }
    val raw = normalizedProviderEpisodes(catalog.title, rawEpisodes)
    val offsets = FranchiseOffsetCalculator.calculateOffsets(graph)
    val provider = raw.map { it.toProviderEpisode() }
    val layout = knownLayout ?: ProviderCatalogLayoutResolver.resolveLayout(targetId, graph, offsets, catalog, provider)
    require(layout.layout != null && layout.isOffsetVerified) { "Provider offsets are not verified" }
    val offset = when (layout.layout) {
        CatalogLayout.EXACT_PART -> 0
        CatalogLayout.CONTINUOUS_PART -> requireNotNull(layout.appliedCourOffset)
        CatalogLayout.MERGED_SEASON -> layout.appliedMergedSeasonOffset
        CatalogLayout.ABSOLUTE_ROOT -> requireNotNull(layout.appliedAbsoluteOffset)
        null -> error("Unknown catalog layout")
    }
    // An unbounded combined catalog cannot be partitioned without a verified target count.
    val count = if (layout.layout == CatalogLayout.EXACT_PART) target.episodes else requireNotNull(target.episodes) {
        "Selected season episode count is unknown"
    }
    return raw.filter { it.episode_number > offset && (count == null || it.episode_number <= offset + count) }
        .mapNotNull { episode ->
            val relative = episode.episode_number - offset
            val result = EpisodeResolutionEngine.resolve(targetId, relative.toDouble(), graph, offsets, catalog, provider)
            // For an identity-confirmed exact layout, the resolver can lack title evidence while
            // the observed exact 1-based catalog is already verified by the caller.
            if (result.status != ResolutionStatus.RESOLVED && layout.layout != CatalogLayout.EXACT_PART) return@mapNotNull null
            if (result.status == ResolutionStatus.RESOLVED && result.resolvedProviderEpisodeId != episode.url) return@mapNotNull null
            SEpisode.create().apply {
                copyFrom(episode)
                episode_number = relative
                if (offset > 0 && Regex("""(?i)^(?:Episode|Ep\.?)\s*\d+(?:\.\d+)?$""").matches(name)) {
                    name = "Episode ${if (relative % 1f == 0f) relative.toInt().toString() else relative.toString()}"
                }
                memo = JsonObject(episode.memo.toMutableMap().apply { put(CANONICAL_EPISODE_KEY, JsonPrimitive(targetId)) })
            }
        }.distinctBy { it.url }
}
