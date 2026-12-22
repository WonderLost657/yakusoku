package tachiyomi.domain.entries.anime.model.franchise

import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.animesource.model.SEpisode
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import eu.kanade.tachiyomi.metadata.anilist.ANILIST_ID_KEY
import eu.kanade.tachiyomi.metadata.anilist.getAnilistId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import tachiyomi.domain.items.episode.service.EpisodeRecognition
import java.util.Locale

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
    val provenance: String = "legacy_confirmed",
    val version: Int = 1,
    val layout: CatalogLayout? = null,
    val sourceOrigin: String? = null,
    val projection: SeasonStoredProjection? = null,
)

/** Durable identity evidence is separate from the five-minute raw provider-response cache. */
@Serializable
data class SeasonStoredProjection(
    val localUrl: String,
    val targetEpisodeCount: Int?,
    val offsets: FranchiseOffsetTable,
    val episodes: Map<String, Double>,
)

fun SeasonProviderMapping.isValidFor(
    source: Long,
    target: Int,
    franchise: String,
    origin: String? = sourceOrigin,
): Boolean =
    providerId == source &&
        targetId == target &&
        franchiseId == franchise &&
        version == 1 &&
        provenance in setOf("legacy_confirmed", "verified", "user_confirmed") &&
        url.isNotBlank() &&
        catalog.providerId == source.toString() &&
        catalog.entryId == url &&
        (origin == null || sourceOrigin == null || sourceOrigin == origin) &&
        timestamp >= 0 &&
        timestamp <= System.currentTimeMillis()

fun JsonObject.seasonProviderMapping(
    source: Long,
    target: Int,
    franchise: String,
): SeasonProviderMapping? = runCatching {
    val mapping =
        Json.decodeFromJsonElement<SeasonProviderMapping>((this[MAPPINGS_KEY] as JsonObject)["$source:$target"]!!)
    mapping.takeIf { it.isValidFor(source, target, franchise) }
}.getOrNull()

fun JsonObject.withSeasonProviderMapping(mapping: SeasonProviderMapping): JsonObject = JsonObject(
    toMutableMap().apply {
        put(
            MAPPINGS_KEY,
            JsonObject(
                ((this[MAPPINGS_KEY] as? JsonObject)?.toMutableMap() ?: mutableMapOf()).apply {
                    put("${mapping.providerId}:${mapping.targetId}", Json.encodeToJsonElement(mapping))
                },
            ),
        )
    },
)

/** Carry learned associations across canonical views; each read still validates source, identity and provenance. */
fun JsonObject.withSeasonProviderMappingsFrom(origin: JsonObject): JsonObject = JsonObject(
    toMutableMap().apply {
        put(
            MAPPINGS_KEY,
            JsonObject(
                (origin[MAPPINGS_KEY] as? JsonObject).orEmpty() +
                    (this[MAPPINGS_KEY] as? JsonObject).orEmpty(),
            ),
        )
    },
)

/** A separate local row for a canonical view of a combined provider catalog. Never sent to a source. */
fun scopedSeasonUrl(url: String, anilistId: Int): String =
    url.substringBefore('#') +
        (if ('?' in url.substringBefore('#')) "&" else "?") +
        "yakusoku_installment=$anilistId" +
        url.substringAfter('#', "").let { if (it.isEmpty()) "" else "#$it" }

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

enum class SeasonProviderOutcome {
    VERIFIED,
    AMBIGUOUS,
    NOT_FOUND,
    SEARCH_INCOMPLETE,
    TIMEOUT,
    PROVIDER_UNAVAILABLE,
    CANCELLED,
}

data class SeasonResolutionDiagnostics(
    val outcome: SeasonProviderOutcome,
    val queriesExecuted: Int = 0,
    val pagesFetched: Int = 0,
    val candidatesDiscovered: Int = 0,
    val candidatesInspected: Int = 0,
    val isTruncated: Boolean = false,
)

class SeasonProviderException(
    message: String,
    cause: Throwable? = null,
    val outcome: SeasonProviderOutcome = SeasonProviderOutcome.PROVIDER_UNAVAILABLE,
    val diagnostics: SeasonResolutionDiagnostics? = null,
) : Exception(message, cause)

private class ProviderRequestFailure(cause: Exception) : Exception(cause)
private suspend fun <T> providerCall(block: suspend () -> T): T = try {
    currentCoroutineContext().ensureActive()
    withTimeout(15_000) { block() }
} catch (e: TimeoutCancellationException) {
    currentCoroutineContext().ensureActive()
    throw ProviderRequestFailure(e)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    currentCoroutineContext().ensureActive()
    if (e is java.io.IOException && e.message?.contains("cancel", ignoreCase = true) == true) {
        throw CancellationException("Provider request cancelled", e)
    }
    throw ProviderRequestFailure(e)
}

/** Screen-scoped, bounded evidence cache. Raw provider numbering is retained, never projected numbering. */
class SeasonResolutionSession {
    private data class Value(val at: Long, val value: Any)
    private val entries = linkedMapOf<String, Value>()

    @Synchronized internal fun <T> get(key: String): T? {
        val item = entries[key] ?: return null
        if (System.currentTimeMillis() - item.at !in 0..300_000) {
            entries.remove(key)
            return null
        }
        @Suppress("UNCHECKED_CAST")
        return item.value as T
    }

    @Synchronized internal fun invalidate(scope: String) {
        entries.keys.removeAll { it.startsWith(scope) }
    }

    @Synchronized internal fun put(key: String, value: Any) {
        entries[key] = Value(System.currentTimeMillis(), value)
        while (entries.size > 64) entries.remove(entries.keys.first())
    }
}

/** Stage diagnostics contain only stage names and durations, never titles, URLs or account data. */
class SeasonSwitchTimings(private val report: (String, Long) -> Unit = { _, _ -> }) {
    fun record(event: String) = report(event, 0)
    suspend fun <T> measure(stage: String, block: suspend () -> T): T {
        val start = System.nanoTime()
        try {
            return block()
        } finally {
            report(stage, (System.nanoTime() - start) / 1_000_000)
        }
    }
}

/** Searches, hydrates, verifies catalog scope, and resolves actual episode URLs before committing a switch. */
class SeasonProviderResolver(
    private val source: AnimeHttpSource,
    private val knownIdentity: suspend (String) -> Int? = { null },
    private val session: SeasonResolutionSession = SeasonResolutionSession(),
    private val timings: SeasonSwitchTimings = SeasonSwitchTimings(),
) {
    suspend fun resolve(
        graph: FranchiseGraph,
        activeId: Int,
        targetId: Int,
        cached: SeasonProviderMapping? = null,
        confirmed: SeasonProviderChoice? = null,
        currentCatalog: SAnime? = null,
        knownCatalogs: List<SAnime> = emptyList(),
        activeMapping: SeasonProviderMapping? = null,
        knownCatalogLookup: suspend () -> List<SAnime> = { knownCatalogs },
        storedCatalog: SAnime? = null,
        isCurrent: () -> Boolean = { true },
    ): SeasonProviderResult {
        suspend fun checkActive() {
            currentCoroutineContext().ensureActive()
            check(isCurrent()) { "Season request is no longer current" }
        }
        val target = timings.measure("canonical_identity") {
            FranchiseIdentity.requireSeason(
                graph,
                activeId,
                targetId,
            )
        }
        val offsets = timings.measure("canonical_offsets") { FranchiseOffsetCalculator.calculateOffsets(graph) }
        fun aliases(node: FranchiseNode) = (
            listOfNotNull(
                node.title,
                node.englishTitle,
                node.romajiTitle,
                node.nativeTitle,
            ) +
                node.synonyms
            )
            .filter { it.isNotBlank() }.distinctBy(::normalizedSeasonAlias)
        val canonicalTargetAliases = aliases(target)
        val targetAliases = canonicalTargetAliases.toMutableList()
        val targetPart = FranchiseOffsetCalculator.parseSeasonPart(target.title)
        val baseFranchiseTitle = FranchiseIdentity.stripReleaseDecorations(target.title)
            .replace(Regex("""(?i)\s+(?:seasons?\s+\d+|part\s+\d+|cour\s+\d+).*$"""), "").trim()
        if (baseFranchiseTitle.isNotBlank() && targetPart.seasonNumber != null && targetPart.seasonNumber > 1) {
            val s = targetPart.seasonNumber
            val roman = when (s) {
                2 -> "II"
                3 -> "III"
                4 -> "IV"
                5 -> "V"
                6 -> "VI"
                7 -> "VII"
                8 -> "VIII"
                9 ->
                    "IX"
                10 -> "X"
                else -> null
            }
            val ordinal = when (s) {
                2 -> "2nd"
                3 -> "3rd"
                else -> "${s}th"
            }
            listOfNotNull(
                "$baseFranchiseTitle Season $s",
                "$baseFranchiseTitle $ordinal Season",
                roman?.let { "$baseFranchiseTitle $it" },
                "$baseFranchiseTitle S$s",
            ).forEach { variant ->
                if (targetAliases.none { normalizedSeasonAlias(it) == normalizedSeasonAlias(variant) }) {
                    targetAliases.add(variant)
                }
            }
        }
        val sourceId = source.id
        val scope = "${source.id}:${source.baseUrl}:${graph.franchiseId}:"
        val identities = mutableMapOf<String, Int?>()
        suspend fun identity(url: String): Int? {
            if (!identities.containsKey(url)) identities[url] = knownIdentity(url)
            return identities[url]
        }
        var networkError: Exception? = null
        var discoveryComplete = true
        var unresolvedCatalog = false
        suspend fun inspect(
            seed: SAnime,
            trusted: ProviderCatalogEntry? = null,
            userConfirmed: Boolean = false,
        ): SeasonProviderChoice? {
            checkActive()
            val seedPart = FranchiseOffsetCalculator.parseSeasonPart(seed.title)
            val preEntryPartNum = seedPart.partNumber
            val preTargetPartNum = targetPart.partNumber
            val isPotentialAggregate = (currentCatalog?.url?.substringBefore('#') == seed.url.substringBefore('#')) ||
                (
                    graph.canonSeasons.firstOrNull()?.let {
                        FranchiseIdentity.matchesTitle(
                            seed.title,
                            aliases(it),
                        )
                    } == true
                    ) ||
                seed.title.contains(Regex("""(?i)(?:Seasons?|S)\s*(\d+)\s*(?:-|–|&|and|\+)\s*(\d+)"""))
            if (trusted == null && !userConfirmed && seed.getAnilistId() != targetId) {
                if (!FranchiseIdentity.sameFranchiseTitle(seed.title, targetAliases)) return null
                if (!isPotentialAggregate) {
                    if (seedPart.seasonNumber != null &&
                        targetPart.seasonNumber != null &&
                        seedPart.seasonNumber != targetPart.seasonNumber
                    ) {
                        return null
                    }
                    if (preEntryPartNum != null &&
                        preTargetPartNum != null &&
                        preEntryPartNum != preTargetPartNum
                    ) {
                        return null
                    }
                    if (preEntryPartNum != null &&
                        preEntryPartNum > 1 &&
                        (preTargetPartNum == null || preTargetPartNum == 1)
                    ) {
                        return null
                    }
                    if (preTargetPartNum != null &&
                        preTargetPartNum > 1 &&
                        (preEntryPartNum == null || preEntryPartNum == 1)
                    ) {
                        return null
                    }
                }
            }
            val details = session.get<SAnime>(scope + "details:" + seed.url)?.takeUnless { userConfirmed }?.copy()
                ?: seed.copy().takeIf { trusted != null && it.initialized && !userConfirmed }
                ?: timings.measure("candidate_details") { providerCall { source.getAnimeDetails(seed.copy()) } }
                    .also { session.put(scope + "details:" + seed.url, it.copy()) }
            val detailUrl = runCatching { details.url }.getOrNull()?.takeIf { it.isNotBlank() }
            fun catalogPath(url: String): String = runCatching {
                val uri = java.net.URI(url.substringBefore('#'))
                uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "")
            }.getOrDefault(url.substringBefore('#'))
            if (detailUrl != null && catalogPath(detailUrl) != catalogPath(seed.url)) return null
            val actual = seed.copy().apply {
                if (detailUrl != null) url = detailUrl
                if (details.title.isNotBlank()) title = details.title
                artist = details.artist ?: artist
                author = details.author ?: author
                genre = details.genre ?: genre
                background_url = details.background_url ?: background_url
                if (details.status != SAnime.UNKNOWN) status = details.status
                initialized = details.initialized
                description = details.description ?: description
                thumbnail_url = details.thumbnail_url ?: thumbnail_url
                // Retain the provider internal fragment while validating both aliases against stored identity.
                memo = JsonObject(memo.toMutableMap().apply { putAll(details.memo) })
            }
            val linkedIds = Regex("""https?://(?:www\.)?anilist\.co/anime/(\d+)(?:[/#?\s"<]|$)""")
                .findAll(details.description.orEmpty()).mapNotNull { it.groupValues[1].toIntOrNull() }.distinct()
                .toList()
            val ids = (
                listOfNotNull(
                    seed.getAnilistId(),
                    details.getAnilistId(),
                    identity(seed.url),
                    detailUrl?.let { identity(it) },
                    identity(seed.url.substringBefore('#')),
                    detailUrl?.let { identity(it.substringBefore('#')) },
                ) +
                    linkedIds
                ).distinct()
            // Explicit single-installment identities cannot be overwritten, even by confirmation.
            if (ids.size > 1) {
                timings.record("candidate_identity_conflict")
                return null
            }
            if (ids.any { id ->
                    !graph.containsAnilistId(id)
                }
            ) {
                timings.record("candidate_cross_franchise")
                return null
            }
            val relevant = FranchiseIdentity.sameFranchiseTitle(actual.title, targetAliases)
            if (!relevant) return null
            val format = Regex("(?i)(?:^|[|\\n])\\s*(?:\\*\\*)?Type:?(?:\\*\\*)?\\s*:?\\s*(TV|MOVIE|OVA|ONA|SPECIAL)")
                .find(actual.description.orEmpty())?.groupValues?.get(1)
            if (format != null && target.format != null && !isFormatCompatible(format, target.format)) return null
            val cachedRaw =
                if (target.episodes != null) session.get<List<SEpisode>>(scope + "episodes:" + actual.url) else null
            val raw = normalizedProviderEpisodes(
                actual.title,
                cachedRaw
                    ?: timings.measure("episode_retrieval") { providerCall { source.getEpisodeList(actual.copy()) } }
                        .also { if (target.episodes != null) session.put(scope + "episodes:" + actual.url, it) },
            )
            currentCoroutineContext().ensureActive()
            if (raw.isEmpty()) return null
            val providerEpisodes = raw.map { it.toProviderEpisode() }
            // Confirmed identity alone does not prove 1-based numbering or catalog layout.
            var catalog = trusted?.copy(title = actual.title, entryId = actual.url) ?: ProviderCatalogEntry(
                providerId = sourceId.toString(),
                entryId = actual.url,
                title = actual.title,
                totalEpisodes = providerEpisodes.count { !it.isSpecial && it.episodeNumber > 0 },
            )
            var layout = timings.measure("catalog_layout") {
                ProviderCatalogLayoutResolver.resolveLayout(
                    targetId,
                    graph,
                    offsets,
                    catalog,
                    providerEpisodes,
                )
            }
            // A root-shaped catalog covering exactly the verified mainline counts is a proposal,
            // never an automatic identity association. The viewer must confirm its coverage.
            if (layout.layout == null &&
                graph.integrity == GraphIntegrity.VALID &&
                graph.canonSeasons.all { (it.episodes ?: 0) > 0 } &&
                graph.canonSeasons.firstOrNull()?.let {
                    FranchiseIdentity.matchesTitle(
                        actual.title,
                        aliases(it),
                    )
                } == true
            ) {
                val expected = graph.canonSeasons.sumOf { requireNotNull(it.episodes) }
                val numbered = providerEpisodes.filter { !it.isSpecial }.map { it.episodeNumber }.distinct().sorted()
                if (numbered == (1..expected).map { it.toDouble() }) {
                    val proposal = catalog.copy(isFranchiseRoot = true)
                    val proposed = ProviderCatalogLayoutResolver.resolveLayout(
                        targetId,
                        graph,
                        offsets,
                        proposal,
                        providerEpisodes,
                    )
                    if (proposed.isOffsetVerified) {
                        catalog = proposal
                        layout = proposed
                    }
                }
            }
            val aggregate = layout.layout in listOf(CatalogLayout.MERGED_SEASON, CatalogLayout.ABSOLUTE_ROOT)
            val entryPart = FranchiseOffsetCalculator.parseSeasonPart(actual.title)
            val targetPart = FranchiseOffsetCalculator.parseSeasonPart(target.title)
            val entryPartNum = entryPart.partNumber
            val targetPartNum = targetPart.partNumber
            if (!aggregate) {
                if (entryPart.seasonNumber != null &&
                    targetPart.seasonNumber != null &&
                    entryPart.seasonNumber != targetPart.seasonNumber
                ) {
                    return null
                }
                if (entryPartNum != null && targetPartNum != null && entryPartNum != targetPartNum) return null
                if (entryPartNum != null &&
                    entryPartNum > 1 &&
                    (targetPartNum == null || targetPartNum == 1)
                ) {
                    return null
                }
                if (targetPartNum != null &&
                    targetPartNum > 1 &&
                    (entryPartNum == null || entryPartNum == 1)
                ) {
                    return null
                }
            }
            if (ids.any { it != targetId } && !aggregate) {
                timings.record("candidate_other_installment")
                return null
            }
            if ((ids.contains(targetId) || userConfirmed) &&
                layout.layout == null &&
                raw.minOf { it.episode_number } == 1f &&
                (target.episodes == null || raw.count { it.episode_number > 0 } <= target.episodes)
            ) {
                // User/external identity establishes which installment this entry represents; numbering is observed.
                layout = ProviderCatalogLayout(
                    CatalogLayout.EXACT_PART,
                    LayoutConfidence.HIGH_CONFIDENCE,
                    appliedCourOffset = 0,
                    appliedAbsoluteOffset = offsets.getOffsets(targetId)?.absoluteOffset,
                    targetAnilistId = targetId,
                    providerEntryId = actual.url,
                    isOffsetVerified = true,
                )
            }
            if (layout.layout == null ||
                !layout.isOffsetVerified ||
                layout.confidence !in listOf(
                    LayoutConfidence.HIGH_CONFIDENCE,
                    LayoutConfidence.MEDIUM_CONFIDENCE,
                )
            ) {
                unresolvedCatalog = true
                return null
            }
            // Use the common engine, including its verified offsets, to select canonical episode URLs.
            if (layout.layout == CatalogLayout.EXACT_PART &&
                (ids.contains(targetId) || userConfirmed || trusted != null)
            ) {
                catalog = catalog.copy(matchedAnilistIds = listOf(targetId))
            }
            val resolved = timings.measure("episode_resolution") {
                projectSeasonEpisodes(
                    graph,
                    targetId,
                    catalog,
                    raw,
                    layout,
                )
            }
            if (resolved.isEmpty()) return null
            val releaseVerified = ids.isEmpty() &&
                !aggregate &&
                layout.layout == CatalogLayout.EXACT_PART &&
                verifiedReleaseIdentity(actual, target, graph, raw)
            val verified = (ids.contains(targetId) && !aggregate) || trusted != null || userConfirmed || releaseVerified
            if (releaseVerified) {
                catalog = catalog.copy(
                    metadata = catalog.metadata +
                        mapOf(
                            "identity_evidence" to "release_metadata",
                            "release_year" to (target.seasonYear ?: target.startDate?.year).toString(),
                            "release_format" to requireNotNull(target.format),
                        ),
                )
                timings.record("candidate_release_verified")
            }
            timings.record(if (verified) "candidate_verified" else "candidate_confirmation_required")
            return SeasonProviderChoice(actual, catalog, layout, resolved, verified)
        }
        suspend fun safeInspect(seed: SAnime, trusted: ProviderCatalogEntry? = null): SeasonProviderChoice? = try {
            checkActive()
            inspect(seed, trusted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            checkActive()
            if (e is ProviderRequestFailure) {
                val cause = e.cause

                if (
                    cause is CancellationException &&
                    cause !is TimeoutCancellationException
                ) {
                    throw cause
                }
                networkError = e
            } else {
                unresolvedCatalog = true
            }
            null
        }
        if (confirmed != null) {
            require(
                confirmed.layout.targetAnilistId == targetId &&
                    confirmed.catalog.providerId == sourceId.toString() &&
                    confirmed.catalog.entryId == confirmed.anime.url,
            )
            val fresh = try {
                checkActive()
                inspect(confirmed.anime, confirmed.catalog, userConfirmed = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                checkActive()
                if (e is ProviderRequestFailure) {
                    val isTimeout = e.cause is TimeoutCancellationException ||
                        e.cause is java.net.SocketTimeoutException ||
                        e.cause?.javaClass?.name?.contains("Timeout", ignoreCase = true) == true
                    val message =
                        if (isTimeout) {
                            "Provider request timed out. Try " +
                                "again."
                        } else {
                            "Provider request failed. Try again."
                        }
                    throw SeasonProviderException(message, e)
                }
                throw e
            } ?: throw SeasonProviderException("This provider entry no longer verifies for the selected season")
            return ready(graph, targetId, fresh, "user_confirmed")
        }
        // A verified shared catalog can serve another installment only if its layout resolves again.
        if (activeMapping != null &&
            activeMapping.providerId == sourceId &&
            activeMapping.franchiseId == graph.franchiseId &&
            (activeMapping.sourceOrigin == null || activeMapping.sourceOrigin == source.baseUrl) &&
            activeMapping.catalog.entryId == activeMapping.url &&
            activeMapping.catalog.providerId == sourceId.toString() &&
            activeMapping.isValidFor(sourceId, activeMapping.targetId, graph.franchiseId, source.baseUrl) &&
            (
                activeMapping.targetId == targetId ||
                    activeMapping.layout in listOf(
                        CatalogLayout.MERGED_SEASON,
                        CatalogLayout.ABSOLUTE_ROOT,
                    ) ||
                    activeMapping.catalog.isFranchiseRoot ||
                    activeMapping.catalog.matchedAnilistIds.contains(targetId)
                )
        ) {
            safeInspect(
                SAnime.create().apply {
                    url = activeMapping.url
                    title = activeMapping.catalog.title
                },
                activeMapping.catalog,
            )
                ?.let { return ready(graph, targetId, it, activeMapping.provenance) }
        }
        if (cached != null &&
            cached.providerId == sourceId &&
            cached.targetId == targetId &&
            cached.franchiseId == graph.franchiseId &&
            (cached.sourceOrigin == null || cached.sourceOrigin == source.baseUrl) &&
            cached.catalog.providerId == sourceId.toString() &&
            cached.catalog.entryId == cached.url &&
            cached.isValidFor(sourceId, targetId, graph.franchiseId, source.baseUrl)
        ) {
            val seed = storedCatalog?.takeIf { it.url == cached.url && it.initialized }?.copy()
                ?: SAnime.create().apply {
                    url = cached.url
                    title = cached.catalog.title
                }
            safeInspect(seed, cached.catalog)?.let { return ready(graph, targetId, it, cached.provenance) }
        }
        val memory = session.get<SeasonProviderMapping>(scope + "mapping:" + targetId)
        if (memory != null && memory.catalog.providerId == sourceId.toString()) {
            safeInspect(
                SAnime.create().apply {
                    url = memory.url
                    title = memory.catalog.title
                },
                memory.catalog,
            )
                ?.let { return ready(graph, targetId, it, memory.provenance) }
        }
        val savedChoices =
            timings.measure("stored_catalog_lookup") { knownCatalogLookup() }.distinctBy { it.url.substringBefore('#') }
                .mapNotNull { safeInspect(it) }
        val savedVerified = savedChoices.filter { it.verified }
        if (savedVerified.size == 1) return ready(graph, targetId, savedVerified.single())
        if (savedChoices.isNotEmpty()) return SeasonProviderResult.Choose(savedChoices)
        val seeds = linkedMapOf<String, SAnime>()
        currentCatalog?.takeIf {
            it.url.isNotBlank() &&
                !(
                    activeMapping?.layout == CatalogLayout.EXACT_PART &&
                        activeId != targetId
                    )
        }?.copy()?.let { catalog ->
            // This ID describes the local canonical view, not necessarily the shared remote catalog.
            if (catalog.memo[PROVIDER_URL_KEY] != null) catalog.memo = JsonObject(catalog.memo - ANILIST_ID_KEY)
            seeds[catalog.url.substringBefore('#')] = catalog
        }
        // Root/part aliases discover combined catalogs too. They do not authorize navigation.
        fun isLatin(str: String): Boolean = str.all { it.code < 0x2E80 }
        val rootAliases = graph.canonSeasons.firstOrNull()?.let(::aliases).orEmpty()
        val primaryQueries = (canonicalTargetAliases + rootAliases).distinctBy(::normalizedSeasonAlias)
        val variantQueries = targetAliases.filter { v ->
            primaryQueries.none { normalizedSeasonAlias(it) == normalizedSeasonAlias(v) }
        }
        val queries = if (source.lang.startsWith("en", ignoreCase = true)) {
            primaryQueries.sortedByDescending { isLatin(it) } + variantQueries.sortedByDescending { isLatin(it) }
        } else {
            primaryQueries + variantQueries
        }
        val inspected = linkedMapOf<String, SeasonProviderChoice?>()
        val conflictingUrls = mutableSetOf<String>()
        var targetQueryTruncated = false
        var queriesExecuted = 0
        var pagesFetched = 0
        val deeperSearch = session.get<Boolean>(scope + "deeper_search") == true
        val maxPagesToFetch = if (deeperSearch) 4 else 2
        // Two searches at most; each source still uses its own HTTP rate-limit scheduler.
        // Finish the batch and inspect every known candidate before accepting a winner.
        for (batch in queries.chunked(2)) {
            checkActive()
            if (source.lang.startsWith("en", ignoreCase = true) && seeds.isNotEmpty() && batch.all { !isLatin(it) }) {
                break
            }
            queriesExecuted += batch.size
            val responses = coroutineScope {
                batch.map { query ->
                    async {
                        val pages = mutableListOf<eu.kanade.tachiyomi.animesource.model.AnimesPage>()
                        var failure: Exception? = null
                        for (page in 1..maxPagesToFetch) {
                            checkActive()
                            val response = try {
                                val key = scope + "search:$page:" + normalizedSeasonAlias(query)
                                session.get<eu.kanade.tachiyomi.animesource.model.AnimesPage>(key)
                                    ?: timings.measure("provider_search") {
                                        providerCall { source.getSearchAnime(page, query, source.getFilterList()) }
                                    }.also { session.put(key, it) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                if (e.message?.contains("Season request is no longer current") == true) throw e
                                failure = e
                                break
                            }
                            pages.add(response)
                            if (!response.hasNextPage) break
                        }
                        Triple(query, pages, failure)
                    }
                }.awaitAll()
            }
            for ((query, pages, failure) in responses) {
                pagesFetched += pages.size
                if (failure != null) networkError = failure
                val isTargetQuery = targetAliases.any { normalizedSeasonAlias(it) == normalizedSeasonAlias(query) }
                if (isTargetQuery && pages.size >= 2 && pages.last().hasNextPage) {
                    targetQueryTruncated = true
                }
                pages.flatMap { it.animes }.filter {
                    it.url.isNotBlank() &&
                        (it.getAnilistId() == targetId || FranchiseIdentity.sameFranchiseTitle(it.title, targetAliases))
                }
                    .forEach { candidate ->
                        val key = candidate.url.substringBefore('#')
                        val previousId = seeds[key]?.getAnilistId()
                        val candidateId = candidate.getAnilistId()
                        if (previousId != null && candidateId != null && previousId != candidateId) {
                            conflictingUrls.add(key)
                            inspected[key] = null
                        }
                        seeds.putIfAbsent(key, candidate)
                    }
            }
            val hasTargetSeed = seeds.values.any { candidate ->
                candidate.getAnilistId() == targetId ||
                    FranchiseIdentity.matchesTitle(candidate.title, targetAliases) ||
                    (
                        targetPart.seasonNumber != null &&
                            FranchiseOffsetCalculator.parseSeasonPart(candidate.title).seasonNumber == targetPart
                                .seasonNumber &&
                            FranchiseIdentity.sameFranchiseTitle(candidate.title, targetAliases)
                        ) ||
                    (
                        targetPart.partNumber != null &&
                            FranchiseOffsetCalculator.parseSeasonPart(candidate.title).partNumber == targetPart
                                .partNumber &&
                            FranchiseIdentity.sameFranchiseTitle(candidate.title, targetAliases)
                        )
            }
            discoveryComplete = !targetQueryTruncated || hasTargetSeed
            val prioritizedSeeds = seeds.entries.sortedWith(
                compareByDescending<Map.Entry<String, SAnime>> { (_, seed) ->
                    seed.getAnilistId() == targetId
                }.thenByDescending { (_, seed) ->
                    FranchiseIdentity.matchesTitle(seed.title, targetAliases)
                }.thenByDescending { (_, seed) ->
                    val part = FranchiseOffsetCalculator.parseSeasonPart(seed.title)
                    part.seasonNumber == targetPart.seasonNumber && part.partNumber == targetPart.partNumber
                }.thenByDescending { (_, seed) ->
                    val part = FranchiseOffsetCalculator.parseSeasonPart(seed.title)
                    part.seasonNumber == null && part.partNumber == null
                },
            )
            for ((key, seed) in prioritizedSeeds.take(20)) {
                checkActive()
                if (key !in conflictingUrls && !inspected.containsKey(key)) {
                    inspected[key] = safeInspect(seed)
                }
            }
            val conclusive = inspected.values.filterNotNull().filter { it.verified }
            if (conclusive.size == 1 &&
                (discoveryComplete || conclusive.single().layout.layout == CatalogLayout.EXACT_PART) &&
                seeds.size <= 20
            ) {
                return ready(graph, targetId, conclusive.single())
            }
            if (hasTargetSeed && seeds.isNotEmpty()) {
                break
            }
        }
        val choices = inspected.values.filterNotNull()
        val verified = choices.filter { it.verified }
        // An incomplete search cannot establish that a verified result is unambiguous unless layout is EXACT_PART.
        if (verified.size == 1 &&
            (discoveryComplete || verified.single().layout.layout == CatalogLayout.EXACT_PART) &&
            seeds.size <= 20
        ) {
            return ready(graph, targetId, verified.single())
        }
        if (choices.isNotEmpty()) return SeasonProviderResult.Choose(choices)
        fun makeDiagnostics(outcome: SeasonProviderOutcome) = SeasonResolutionDiagnostics(
            outcome = outcome,
            queriesExecuted = queriesExecuted,
            pagesFetched = pagesFetched,
            candidatesDiscovered = seeds.size,
            candidatesInspected = inspected.size,
            isTruncated = targetQueryTruncated,
        )
        session.invalidate(scope) // Failed evidence must not turn an explicit retry into a cached failure.
        val err = networkError
        if (err != null) {
            checkActive()
            val isTimeout = err is ProviderRequestFailure &&
                (
                    err.cause is TimeoutCancellationException ||
                        err.cause is java.net.SocketTimeoutException ||
                        err.cause?.javaClass?.name?.contains("Timeout", ignoreCase = true) == true
                    )
            val outcome = if (isTimeout) SeasonProviderOutcome.TIMEOUT else SeasonProviderOutcome.PROVIDER_UNAVAILABLE
            val message =
                if (isTimeout) "Provider request timed out. Try again." else "Provider request failed. Try again."
            throw SeasonProviderException(message, err, outcome, makeDiagnostics(outcome))
        }
        val hasTargetSeed = seeds.values.any { candidate ->
            candidate.getAnilistId() == targetId ||
                FranchiseIdentity.matchesTitle(candidate.title, targetAliases) ||
                (
                    targetPart.seasonNumber != null &&
                        FranchiseOffsetCalculator.parseSeasonPart(candidate.title).seasonNumber == targetPart
                            .seasonNumber &&
                        FranchiseIdentity.sameFranchiseTitle(candidate.title, targetAliases)
                    ) ||
                (
                    targetPart.partNumber != null &&
                        FranchiseOffsetCalculator.parseSeasonPart(
                            candidate.title,
                        ).partNumber == targetPart.partNumber &&
                        FranchiseIdentity.sameFranchiseTitle(candidate.title, targetAliases)
                    )
        }
        if (!discoveryComplete && !hasTargetSeed && (seeds.isEmpty() || inspected.values.all { it == null })) {
            session.put(scope + "deeper_search", true)
            throw SeasonProviderException(
                "Provider discovery was incomplete. Try again.",
                null,
                SeasonProviderOutcome.SEARCH_INCOMPLETE,
                makeDiagnostics(SeasonProviderOutcome.SEARCH_INCOMPLETE),
            )
        }
        if (seeds.isEmpty() || inspected.isEmpty() || inspected.values.all { it == null }) {
            throw SeasonProviderException(
                "Could not find matching provider catalog for this season",
                null,
                SeasonProviderOutcome.NOT_FOUND,
                makeDiagnostics(SeasonProviderOutcome.NOT_FOUND),
            )
        }
        if (unresolvedCatalog) {
            throw SeasonProviderException(
                "Provider catalog identity or offsets could not be verified",
                null,
                SeasonProviderOutcome
                    .AMBIGUOUS,
                makeDiagnostics(SeasonProviderOutcome.AMBIGUOUS),
            )
        }
        throw SeasonProviderException(
            "No available provider episodes found for this season",
            null,
            SeasonProviderOutcome.NOT_FOUND,
            makeDiagnostics(SeasonProviderOutcome.NOT_FOUND),
        )
    }

    private fun ready(
        graph: FranchiseGraph,
        target: Int,
        choice: SeasonProviderChoice,
        provenance: String = "verified",
    ): SeasonProviderResult.Ready {
        val mapping = SeasonProviderMapping(
            source.id, target, graph.franchiseId,
            choice.anime.url, choice.catalog, System.currentTimeMillis(), provenance,
            layout =
            choice.layout.layout,
            sourceOrigin = source.baseUrl,
        )
        session.put("${source.id}:${source.baseUrl}:${graph.franchiseId}:mapping:$target", mapping)
        return SeasonProviderResult.Ready(choice, mapping)
    }
}

private fun normalizedProviderEpisodes(
    title: String,
    episodes: List<SEpisode>,
): List<SEpisode> = episodes.map { original ->
    SEpisode.create().apply {
        copyFrom(original)
        episode_number = EpisodeRecognition.parseEpisodeNumber(title, name, episode_number.toDouble()).toFloat()
    }
}

/** Re-evaluate layout from raw catalogs on refresh; no guessed counts or offsets. */
fun projectSeasonEpisodes(
    graph: FranchiseGraph,
    targetId: Int,
    catalog: ProviderCatalogEntry,
    rawEpisodes: List<SEpisode>,
    knownLayout: ProviderCatalogLayout? = null,
): List<SEpisode> {
    val target = graph.canonSeasons.firstOrNull { it.anilistId == targetId }
        ?: graph.relatedMedia.firstOrNull { it.anilistId == targetId }
        ?: error("Installment $targetId not found in franchise graph")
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
    val count = if (layout.layout == CatalogLayout.EXACT_PART) {
        target.episodes
    } else {
        requireNotNull(target.episodes) {
            "Selected season episode count is unknown"
        }
    }
    return raw
        .filter { it.episode_number > offset && (count == null || it.episode_number <= offset + count) }
        .mapNotNull { episode ->
            val relative = episode.episode_number - offset
            val result = EpisodeResolutionEngine.resolve(
                targetId,
                relative.toDouble(),
                graph,
                offsets,
                catalog,
                provider,
            )
            // For an identity-confirmed exact layout, the resolver can lack title evidence while
            // the observed exact 1-based catalog is already verified by the caller.
            if (result.status != ResolutionStatus.RESOLVED &&
                layout.layout != CatalogLayout.EXACT_PART
            ) {
                return@mapNotNull null
            }
            if (result.status == ResolutionStatus.RESOLVED &&
                result.resolvedProviderEpisodeId != episode.url
            ) {
                return@mapNotNull null
            }
            SEpisode.create().apply {
                copyFrom(episode)
                episode_number = relative
                val isGenericName = Regex("""(?i)^(?:Episode|Ep\.?)\s*\d+(?:\.\d+)?$""").matches(name)
                if (offset > 0 && isGenericName) {
                    val label = if (relative % 1f == 0f) {
                        relative.toInt().toString()
                    } else {
                        relative.toString()
                    }
                    name = "Episode $label"
                }
                memo = JsonObject(
                    episode.memo.toMutableMap().apply {
                        put(CANONICAL_EPISODE_KEY, JsonPrimitive(targetId))
                    },
                )
            }
        }.distinctBy { it.url }
}

internal fun normalizedSeasonAlias(value: String): String =
    java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

internal fun isFormatCompatible(providerFormat: String?, targetFormat: String?): Boolean {
    if (providerFormat == null || targetFormat == null) return true
    val p = providerFormat.uppercase(Locale.ROOT).removeSuffix("_SHORT")
    val t = targetFormat.uppercase(Locale.ROOT).removeSuffix("_SHORT")
    if (p == t) return true
    val episodic = setOf("TV", "ONA")
    return p in episodic && t in episodic
}

/** Title is only a discriminator: independent release year, format and observed layout must agree. */
private fun verifiedReleaseIdentity(
    anime: SAnime,
    target: FranchiseNode,
    graph: FranchiseGraph,
    raw: List<SEpisode>,
): Boolean {
    if (graph.integrity != GraphIntegrity.VALID) return false
    val description = anime.description.orEmpty().replace(Regex("<[^>]+>"), "\n").replace("**", "").replace(" | ", "\n")
    val yearFields =
        Regex("""(?im)^\s*(?:released?(?: date| year)?|year|(?:date )?aired|premiered)\s*:\s*([^\n]{1,80})""")
            .findAll(description).flatMap {
                Regex("""\b(?:19|20)\d{2}\b""").findAll(it.groupValues[1]).map { year ->
                    year.value.toInt()
                }
            }.distinct().toList()
    val formatFields = Regex("""(?im)^\s*type\s*:\s*(TV|MOVIE|OVA|ONA|SPECIAL)\b""")
        .findAll(description).map { it.groupValues[1].uppercase(Locale.ROOT) }.distinct().toList()
    val targetYear = target.seasonYear ?: target.startDate?.year
    val year = if (targetYear != null && yearFields.contains(targetYear)) {
        targetYear
    } else {
        yearFields.firstOrNull()
            ?: Regex("""\b((?:19|20)\d{2})\b""").find(anime.title)?.groupValues?.get(1)?.toIntOrNull()
            ?: return false
    }
    val format = formatFields.firstOrNull() ?: target.format?.uppercase(Locale.ROOT) ?: return false
    fun aliases(node: FranchiseNode) = listOfNotNull(
        node.title,
        node.englishTitle,
        node.romajiTitle,
        node.nativeTitle,
    ) +
        node.synonyms
    val allNodes = (graph.canonSeasons + graph.relatedMedia).distinctBy { it.anilistId }
    val matching = allNodes.filter { node ->
        val nodeYear = node.seasonYear ?: node.startDate?.year
        (nodeYear == null || nodeYear == year) &&
            (node.format == null || formatFields.isEmpty() || isFormatCompatible(format, node.format)) &&
            FranchiseIdentity.matchesTitle(anime.title, aliases(node))
    }

    if (matching.singleOrNull()?.anilistId != target.anilistId) return false
    val count = target.episodes?.takeIf { it > 0 }
    val integerEpisodes = raw.filterNot {
        it.toProviderEpisode().isSpecial ||
            it.episode_number % 1f != 0f ||
            it.name.contains("Recap", ignoreCase = true)
    }.map { it.episode_number }.distinct().sorted()
    if (count != null) {
        return integerEpisodes == (1..count).map { it.toFloat() }
    } else {
        return integerEpisodes.isNotEmpty() &&
            integerEpisodes.first() == 1f &&
            integerEpisodes == (1..integerEpisodes.size).map { it.toFloat() }
    }
}
