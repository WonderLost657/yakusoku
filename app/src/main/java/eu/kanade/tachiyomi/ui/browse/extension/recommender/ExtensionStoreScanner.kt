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

package eu.kanade.tachiyomi.ui.browse.extension.recommender

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.interceptor.BoundedRetryInterceptor
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.util.system.isOnline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import tachiyomi.domain.ytie.model.SourceQualityStat
import tachiyomi.domain.ytie.model.SourceUsageStat
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.ln

data class PreScoredCandidate(
    val candidate: ExtensionStoreCandidate,
    val primaryHttpsUrl: String?,
    val contentScore: Float,
    val stabilityScore: Float,
    val qualityScore: Float = 0f,
    val baseOverallScore: Float,
    val baseReasons: List<String>,
)

data class ProbeResult(
    val status: ProbeStatus,
    val latencyMs: Long? = null,
    val httpCode: Int? = null,
    val protocol: Protocol? = null,
    val crossDomainRedirect: Boolean = false,
    val isParkedOrErrorShell: Boolean = false,
    val isTinyNonJson: Boolean = false,
    val hasCatalogStructure: Boolean = false,
    val hasHdHint: Boolean = false,
    val hasSubDubHint: Boolean = false,
)

/**
 * On-device, privacy-first extension store scanner.
 *
 * Phase 1 runs purely on local metadata to filter and shortlist top candidates.
 * Phase 2 performs bounded, cancellable live stability probes against shortlisted HTTPS hosts
 * with an in-memory LRU TTL cache. No cloud services, telemetry, or HTTP downgrades are used.
 */
class ExtensionStoreScanner(
    private val probeClient: OkHttpClient,
    private val canProbeNetwork: () -> Boolean = { true },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val wallClockMs: () -> Long = { System.currentTimeMillis() },
    private val perCandidateTimeoutMs: Long = PER_EXTENSION_TIMEOUT_MS,
    private val overallTimeoutMs: Long = OVERALL_SCAN_TIMEOUT_MS,
    private val maxConcurrency: Int = MAX_CONCURRENCY,
    private val shortlistSize: Int = SHORTLIST_SIZE,
    private val maxResults: Int = MAX_RESULTS,
    private val cacheTtlMs: Long = CACHE_TTL_MS,
    private val cacheMaxEntries: Int = CACHE_MAX_ENTRIES,
) {

    private data class CacheEntry(
        val result: ProbeResult,
        val cachedAtMs: Long,
    )

    private val probeCache = object : LinkedHashMap<String, CacheEntry>(cacheMaxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > cacheMaxEntries
    }

    suspend fun scan(
        candidates: List<ExtensionStoreCandidate>,
        installedPkgNames: Set<String>,
        enabledLanguages: Set<String>,
        showNsfwSource: Boolean,
        supportsLibVersion: (Double) -> Boolean,
        latestSupportedLibVersion: Double,
        usageStats: List<SourceUsageStat> = emptyList(),
        sourceQualityStats: Map<Long, SourceQualityStat> = emptyMap(),
        deviceLocaleLang: String = Locale.getDefault().language,
    ): List<RecommendedExtension> {
        val shortlisted = preScoreCandidates(
            candidates = candidates,
            installedPkgNames = installedPkgNames,
            enabledLanguages = enabledLanguages,
            showNsfwSource = showNsfwSource,
            supportsLibVersion = supportsLibVersion,
            latestSupportedLibVersion = latestSupportedLibVersion,
            usageStats = usageStats,
            sourceQualityStats = sourceQualityStats,
            deviceLocaleLang = deviceLocaleLang,
            shortlistSize = shortlistSize,
        )
        if (shortlisted.isEmpty()) return emptyList()

        if (!canProbeNetwork()) {
            return shortlisted
                .take(maxResults)
                .map { scored ->
                    RecommendedExtension(
                        candidate = scored.candidate,
                        overallScore = scored.baseOverallScore,
                        contentScore = scored.contentScore,
                        stabilityScore = scored.stabilityScore,
                        qualityScore = scored.qualityScore,
                        probeStatus = ProbeStatus.SKIPPED,
                        latencyMs = null,
                        reasons = scored.baseReasons.take(MAX_REASONS),
                    )
                }
        }

        val probeResults = withContext(ioDispatcher) {
            val semaphore = Semaphore(maxConcurrency.coerceAtLeast(1))
            val probedByPkg = ConcurrentHashMap<String, ProbeResult>()
            withTimeoutOrNull(overallTimeoutMs) {
                coroutineScope {
                    shortlisted.map { scored ->
                        async {
                            val url = scored.primaryHttpsUrl
                            if (url == null) {
                                probedByPkg[scored.candidate.pkgName] = ProbeResult(ProbeStatus.UNREACHABLE)
                                return@async
                            }
                            semaphore.withPermit {
                                val result = withTimeoutOrNull(perCandidateTimeoutMs) {
                                    probeHostWithCache(url)
                                } ?: ProbeResult(ProbeStatus.UNREACHABLE)
                                probedByPkg[scored.candidate.pkgName] = result
                            }
                        }
                    }.awaitAll()
                }
            }
            probedByPkg
        }

        val combined = shortlisted.map { scored ->
            val probe = probeResults[scored.candidate.pkgName] ?: ProbeResult(ProbeStatus.SKIPPED)
            combineWithProbe(scored, probe)
        }

        val sorted = combined.sortedWith(
            compareBy<RecommendedExtension> { rankTier(it) }
                .thenByDescending { it.overallScore }
                .thenBy { it.latencyMs ?: Long.MAX_VALUE }
                .thenBy { it.candidate.name.lowercase(Locale.ROOT) },
        )

        val hasNonUnreachable = sorted.any { it.probeStatus != ProbeStatus.UNREACHABLE }
        val filtered = if (hasNonUnreachable) {
            sorted.filter { it.probeStatus != ProbeStatus.UNREACHABLE }
        } else {
            sorted
        }

        return filtered.take(maxResults)
    }

    private fun rankTier(ext: RecommendedExtension): Int = when (ext.probeStatus) {
        ProbeStatus.LIVE -> when {
            "Parked/error" in ext.reasons -> 2
            "Redirect" in ext.reasons -> 1
            else -> 0
        }
        ProbeStatus.SKIPPED -> 1
        ProbeStatus.BLOCKED_OR_CHALLENGED -> 2
        ProbeStatus.UNREACHABLE -> 3
    }

    private fun combineWithProbe(
        scored: PreScoredCandidate,
        probe: ProbeResult,
    ): RecommendedExtension {
        val (stabilityScore, probeReason) = when (probe.status) {
            ProbeStatus.LIVE -> {
                val latency = (probe.latencyMs ?: perCandidateTimeoutMs).coerceAtLeast(0L)
                val latencyBonus = computeLatencyBonus(latency)
                val finalStability = (scored.stabilityScore * 0.45f + 55f * latencyBonus).coerceIn(0f, 100f)
                val tag = probe.latencyMs?.let { "Live · ${it}ms" } ?: "Live"
                finalStability to tag
            }
            ProbeStatus.BLOCKED_OR_CHALLENGED -> {
                val demoted = (scored.stabilityScore * 0.35f).coerceIn(0f, 40f)
                demoted to "Challenge"
            }
            ProbeStatus.UNREACHABLE -> {
                val demoted = (scored.stabilityScore * 0.15f).coerceIn(0f, 20f)
                demoted to "Unreachable"
            }
            ProbeStatus.SKIPPED -> {
                scored.stabilityScore to "Offline estimate"
            }
        }

        val probeQualityExtras = mutableListOf<String>()
        val qualityScore = when (probe.status) {
            ProbeStatus.LIVE -> {
                if (probe.isParkedOrErrorShell) {
                    probeQualityExtras.add("Parked/error")
                    if (probe.crossDomainRedirect) probeQualityExtras.add("Redirect")
                    (scored.qualityScore - PARKED_QUALITY_PENALTY).coerceIn(0f, 35f)
                } else {
                    var delta = 0f
                    when (probe.protocol) {
                        Protocol.HTTP_2 -> {
                            delta += 8f
                            probeQualityExtras.add("HTTP/2")
                        }
                        Protocol.QUIC -> {
                            delta += 8f
                            probeQualityExtras.add("HTTP/3")
                        }
                        else -> Unit
                    }
                    if (probe.crossDomainRedirect) {
                        delta -= CROSS_DOMAIN_REDIRECT_PENALTY
                        probeQualityExtras.add("Redirect")
                    }
                    if (probe.isTinyNonJson) {
                        delta -= TINY_NON_JSON_PENALTY
                    }
                    if (probe.hasCatalogStructure) {
                        delta += 4f
                    }
                    if (probe.hasHdHint) {
                        delta += 3f
                        probeQualityExtras.add("HD")
                    }
                    if (probe.hasSubDubHint) {
                        delta += 2f
                    }
                    (scored.qualityScore + delta).coerceIn(0f, 100f)
                }
            }
            ProbeStatus.SKIPPED -> scored.qualityScore
            ProbeStatus.BLOCKED_OR_CHALLENGED -> (scored.qualityScore * 0.70f).coerceIn(0f, 70f)
            ProbeStatus.UNREACHABLE -> (scored.qualityScore * 0.40f).coerceIn(0f, 40f)
        }

        val weighted = 0.40f * stabilityScore + 0.35f * qualityScore + 0.25f * scored.contentScore
        val overall = when (probe.status) {
            ProbeStatus.LIVE -> if (probe.isParkedOrErrorShell) {
                (weighted * 0.45f).coerceIn(0f, 45f)
            } else {
                weighted.coerceIn(0f, 100f)
            }
            ProbeStatus.SKIPPED -> scored.baseOverallScore
            ProbeStatus.BLOCKED_OR_CHALLENGED -> (weighted * 0.65f).coerceIn(0f, 55f)
            ProbeStatus.UNREACHABLE -> (weighted * 0.35f).coerceIn(0f, 30f)
        }

        val reasons = buildList {
            add(probeReason)
            addAll(probeQualityExtras.filter { it == "Parked/error" || it == "Redirect" })
            addAll(scored.baseReasons.filter { it == "Past errors" })
            addAll(probeQualityExtras.filter { it != "Parked/error" && it != "Redirect" })
            addAll(scored.baseReasons.filter { it != "Past errors" })
        }.distinct().take(MAX_REASONS)

        return RecommendedExtension(
            candidate = scored.candidate,
            overallScore = overall,
            contentScore = scored.contentScore,
            stabilityScore = stabilityScore,
            qualityScore = qualityScore,
            probeStatus = probe.status,
            latencyMs = probe.latencyMs,
            reasons = reasons,
        )
    }

    private fun computeLatencyBonus(latencyMs: Long): Float {
        if (latencyMs <= FAST_LATENCY_MS) return 1.0f
        if (latencyMs >= perCandidateTimeoutMs) return 0.35f
        val range = (perCandidateTimeoutMs - FAST_LATENCY_MS).coerceAtLeast(1L).toFloat()
        val ratio = (latencyMs - FAST_LATENCY_MS).toFloat() / range
        return (1.0f - ratio * 0.65f).coerceIn(0.35f, 1.0f)
    }

    private suspend fun probeHostWithCache(url: String): ProbeResult {
        val cacheKey = normalizeCacheKey(url)
        val now = wallClockMs()
        synchronized(probeCache) {
            val cached = probeCache[cacheKey]
            if (cached != null && now - cached.cachedAtMs in 0L..cacheTtlMs) {
                return cached.result
            }
        }

        val result = executeProbe(url)
        synchronized(probeCache) {
            probeCache[cacheKey] = CacheEntry(result = result, cachedAtMs = wallClockMs())
        }
        return result
    }

    private fun executeProbe(url: String): ProbeResult {
        val httpUrl = url.toHttpUrlOrNull() ?: return ProbeResult(ProbeStatus.UNREACHABLE)
        if (!httpUrl.isHttps) return ProbeResult(ProbeStatus.UNREACHABLE)

        return try {
            val headRequest = Request.Builder()
                .url(httpUrl)
                .head()
                .build()
            val startMs = elapsedRealtimeMs()
            probeClient.newCall(headRequest).execute().use { response ->
                val latency = (elapsedRealtimeMs() - startMs).coerceAtLeast(0L)
                val crossDomain = isCrossDomainRedirect(httpUrl, response)
                if (!response.request.url.isHttps) {
                    return ProbeResult(
                        status = ProbeStatus.UNREACHABLE,
                        latencyMs = latency,
                        httpCode = response.code,
                        protocol = response.protocol,
                        crossDomainRedirect = crossDomain,
                    )
                }
                when {
                    response.code == 405 || response.code == 501 -> executeGetProbe(httpUrl)
                    isChallengeHeader(response) -> ProbeResult(
                        status = ProbeStatus.BLOCKED_OR_CHALLENGED,
                        latencyMs = latency,
                        httpCode = response.code,
                        protocol = response.protocol,
                        crossDomainRedirect = crossDomain,
                    )
                    response.code in 200..399 -> ProbeResult(
                        status = ProbeStatus.LIVE,
                        latencyMs = latency,
                        httpCode = response.code,
                        protocol = response.protocol,
                        crossDomainRedirect = crossDomain,
                    )
                    response.code == 403 || response.code == 503 -> executeGetProbe(httpUrl, fallbackLatency = latency)
                    else -> ProbeResult(
                        status = ProbeStatus.UNREACHABLE,
                        latencyMs = latency,
                        httpCode = response.code,
                        protocol = response.protocol,
                        crossDomainRedirect = crossDomain,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            ProbeResult(ProbeStatus.UNREACHABLE)
        } catch (_: IllegalArgumentException) {
            ProbeResult(ProbeStatus.UNREACHABLE)
        }
    }

    private fun executeGetProbe(
        httpUrl: okhttp3.HttpUrl,
        fallbackLatency: Long? = null,
    ): ProbeResult {
        val getRequest = Request.Builder()
            .url(httpUrl)
            .get()
            .build()
        val startMs = elapsedRealtimeMs()
        return probeClient.newCall(getRequest).execute().use { response ->
            val latency = (elapsedRealtimeMs() - startMs).coerceAtLeast(0L)
            val crossDomain = isCrossDomainRedirect(httpUrl, response)
            if (!response.request.url.isHttps) {
                return ProbeResult(
                    status = ProbeStatus.UNREACHABLE,
                    latencyMs = latency,
                    httpCode = response.code,
                    protocol = response.protocol,
                    crossDomainRedirect = crossDomain,
                )
            }
            val snippet = readBoundedSnippet(response)
            val isJson = response.header("Content-Type")?.contains("json", ignoreCase = true) == true
            val isParked = isParkedOrErrorShell(snippet)
            val isTinyNonJson = !isJson && snippet.trim().length < MIN_HEALTHY_BODY_CHARS
            val hasCatalogStructure = !isParked && (isJson || CATALOG_STRUCTURE_REGEX.containsMatchIn(snippet))
            val hasHdHint = !isParked && HD_CUE_REGEX.containsMatchIn(snippet)
            val hasSubDubHint = !isParked && SUB_DUB_REGEX.containsMatchIn(snippet)
            val challenged = isChallengeHeader(response) || isChallengeBody(snippet)
            when {
                challenged && (response.code == 403 || response.code == 503 || response.code == 429) ->
                    ProbeResult(
                        status = ProbeStatus.BLOCKED_OR_CHALLENGED,
                        latencyMs = latency,
                        httpCode = response.code,
                        protocol = response.protocol,
                        crossDomainRedirect = crossDomain,
                    )
                response.code == 403 || response.code == 503 ->
                    ProbeResult(
                        status = ProbeStatus.BLOCKED_OR_CHALLENGED,
                        latencyMs = fallbackLatency ?: latency,
                        httpCode = response.code,
                        protocol = response.protocol,
                        crossDomainRedirect = crossDomain,
                    )
                response.code in 200..399 ->
                    if (isChallengeHeader(response)) {
                        ProbeResult(
                            status = ProbeStatus.BLOCKED_OR_CHALLENGED,
                            latencyMs = latency,
                            httpCode = response.code,
                            protocol = response.protocol,
                            crossDomainRedirect = crossDomain,
                        )
                    } else {
                        ProbeResult(
                            status = ProbeStatus.LIVE,
                            latencyMs = latency,
                            httpCode = response.code,
                            protocol = response.protocol,
                            crossDomainRedirect = crossDomain,
                            isParkedOrErrorShell = isParked,
                            isTinyNonJson = isTinyNonJson,
                            hasCatalogStructure = hasCatalogStructure,
                            hasHdHint = hasHdHint,
                            hasSubDubHint = hasSubDubHint,
                        )
                    }
                else -> ProbeResult(
                    status = ProbeStatus.UNREACHABLE,
                    latencyMs = latency,
                    httpCode = response.code,
                    protocol = response.protocol,
                    crossDomainRedirect = crossDomain,
                )
            }
        }
    }

    private fun readBoundedSnippet(response: Response): String {
        val body = response.body
        val source = body.source()
        return runCatching {
            source.request(MAX_GET_BYTES)
            val available = minOf(source.buffer.size, MAX_GET_BYTES)
            if (available <= 0L) "" else source.buffer.clone().readUtf8(available)
        }.getOrDefault("")
    }

    internal fun clearCache() {
        synchronized(probeCache) { probeCache.clear() }
    }

    companion object {
        const val SHORTLIST_SIZE = 12
        const val MAX_RESULTS = 5
        const val MAX_CONCURRENCY = 4
        const val PER_EXTENSION_TIMEOUT_MS = 3_500L
        const val OVERALL_SCAN_TIMEOUT_MS = 12_000L
        const val FAST_LATENCY_MS = 600L
        const val CACHE_TTL_MS = 15L * 60L * 1000L
        const val CACHE_MAX_ENTRIES = 128
        const val MAX_GET_BYTES = 16L * 1024L
        private const val MAX_REASONS = 5
        private const val MIN_HEALTHY_BODY_CHARS = 512
        private const val PARKED_QUALITY_PENALTY = 45f
        private const val CROSS_DOMAIN_REDIRECT_PENALTY = 28f
        private const val TINY_NON_JSON_PENALTY = 12f
        private val CATALOG_STRUCTURE_REGEX = Regex(
            """<(?:article|main)\b|class\s*=\s*["'][^"']*(?:card|episode|chapter|catalog|anime|manga)""",
            RegexOption.IGNORE_CASE,
        )
        private val HD_CUE_REGEX = Regex("""\b(?:1080p|full\s*hd|hd)\b""", RegexOption.IGNORE_CASE)
        private val SUB_DUB_REGEX = Regex("""\bsub\b.*\bdub\b|\bdub\b.*\bsub\b""", RegexOption.IGNORE_CASE)

        fun create(
            context: Context,
            networkHelper: NetworkHelper,
        ): ExtensionStoreScanner {
            val client = buildProbeClient(networkHelper.client)
            return ExtensionStoreScanner(
                probeClient = client,
                canProbeNetwork = { isProbingAllowed(context) },
            )
        }

        fun buildProbeClient(baseClient: OkHttpClient): OkHttpClient {
            val builder = baseClient.newBuilder()
                .connectTimeout(PER_EXTENSION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(PER_EXTENSION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .writeTimeout(PER_EXTENSION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .callTimeout(PER_EXTENSION_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
            // Strip WebView challenge and retry interceptors so blocked hosts fail fast.
            builder.interceptors().removeAll { interceptor ->
                interceptor is CloudflareInterceptor || interceptor is BoundedRetryInterceptor
            }
            return builder.build()
        }

        fun isProbingAllowed(context: Context): Boolean {
            if (!context.isOnline()) return false
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            return cm?.restrictBackgroundStatus != ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
        }

        /**
         * Phase 1 pure metadata filter, scorer, and host-deduplicated shortlister.
         */
        fun preScoreCandidates(
            candidates: List<ExtensionStoreCandidate>,
            installedPkgNames: Set<String>,
            enabledLanguages: Set<String>,
            showNsfwSource: Boolean,
            supportsLibVersion: (Double) -> Boolean,
            latestSupportedLibVersion: Double,
            usageStats: List<SourceUsageStat> = emptyList(),
            sourceQualityStats: Map<Long, SourceQualityStat> = emptyMap(),
            deviceLocaleLang: String = Locale.getDefault().language,
            shortlistSize: Int = SHORTLIST_SIZE,
        ): List<PreScoredCandidate> {
            val preferredLanguages = if (enabledLanguages.isNotEmpty()) {
                enabledLanguages.map { it.lowercase(Locale.ROOT) }.toSet()
            } else {
                setOfNotNull(
                    deviceLocaleLang.lowercase(Locale.ROOT).takeIf { it.isNotBlank() },
                    "en",
                    "all",
                )
            }

            val eligible = candidates.filter { candidate ->
                candidate.pkgName !in installedPkgNames &&
                    supportsLibVersion(candidate.libVersion) &&
                    (showNsfwSource || !candidate.isNsfw)
            }
            if (eligible.isEmpty()) return emptyList()

            val languageMatches = eligible.filter { candidate ->
                matchesPreferredLanguage(candidate, preferredLanguages)
            }
            val pool = languageMatches.ifEmpty { eligible }

            val usageBySourceId = usageStats
                .filter { it.sessionCount > 0L }
                .associate { it.sourceId to it.sessionCount }

            val scored = pool.map { candidate ->
                scoreCandidateMetadata(
                    candidate = candidate,
                    preferredLanguages = preferredLanguages,
                    latestSupportedLibVersion = latestSupportedLibVersion,
                    usageBySourceId = usageBySourceId,
                    sourceQualityStats = sourceQualityStats,
                )
            }.sortedWith(
                compareByDescending<PreScoredCandidate> { it.baseOverallScore }
                    .thenByDescending { it.candidate.versionCode }
                    .thenBy { it.candidate.name.lowercase(Locale.ROOT) },
            )

            // Prefer distinct primary hosts in the shortlist to maximize breadth of candidates.
            val selected = ArrayList<PreScoredCandidate>(minOf(shortlistSize, scored.size))
            val overflow = ArrayList<PreScoredCandidate>()
            val seenHosts = HashSet<String>()
            for (item in scored) {
                if (selected.size >= shortlistSize) break
                val host = item.primaryHttpsUrl?.toHttpUrlOrNull()?.host?.lowercase(Locale.ROOT)
                if (host != null && !seenHosts.add(host)) {
                    overflow.add(item)
                } else {
                    selected.add(item)
                }
            }
            for (item in overflow) {
                if (selected.size >= shortlistSize) break
                selected.add(item)
            }
            return selected
        }

        private fun matchesPreferredLanguage(
            candidate: ExtensionStoreCandidate,
            preferredLanguages: Set<String>,
        ): Boolean {
            val extLang = candidate.lang.lowercase(Locale.ROOT)
            if (extLang == "all" || extLang in preferredLanguages) return true
            return candidate.sources.any { source ->
                val srcLang = source.lang.lowercase(Locale.ROOT)
                srcLang == "all" || srcLang in preferredLanguages
            }
        }

        private fun scoreCandidateMetadata(
            candidate: ExtensionStoreCandidate,
            preferredLanguages: Set<String>,
            latestSupportedLibVersion: Double,
            usageBySourceId: Map<Long, Long>,
            sourceQualityStats: Map<Long, SourceQualityStat>,
        ): PreScoredCandidate {
            val validHttpsUrls = candidate.sources.mapNotNull { source ->
                val trimmed = source.baseUrl.trim()
                val parsed = trimmed.toHttpUrlOrNull()
                if (parsed != null && parsed.isHttps) parsed else null
            }
            val distinctHosts = validHttpsUrls.map { it.host.lowercase(Locale.ROOT) }.distinct()
            val primaryHttpsUrl = validHttpsUrls.firstOrNull()?.toString()

            val sourceCount = candidate.sources.size
            val sourceScore = (ln(1.0 + sourceCount.toDouble()) / ln(1.0 + 12.0)).toFloat().coerceIn(0f, 1f) * 52f
            val hostScore = (ln(1.0 + distinctHosts.size.toDouble()) / ln(1.0 + 6.0)).toFloat().coerceIn(0f, 1f) * 33f

            val distinctPreferredLangs = candidate.sources
                .map { it.lang.lowercase(Locale.ROOT) }
                .filter { it in preferredLanguages && it != "all" }
                .distinct()
                .size
            val isMultiLang = candidate.lang.equals("all", ignoreCase = true) || distinctPreferredLangs > 1
            val multiLangBonus = if (isMultiLang) 15f else 0f
            val torrentPenalty = if (candidate.isTorrent) 12f else 0f
            val contentScore = (sourceScore + hostScore + multiLangBonus - torrentPenalty).coerceIn(0f, 100f)

            val isLatestLib = latestSupportedLibVersion > 0.0 && candidate.libVersion >= latestSupportedLibVersion
            val libVersionBonus = if (isLatestLib) 28f else 12f
            val versionScore = (ln(1.0 + candidate.versionCode.coerceAtLeast(0L).toDouble()) / ln(1.0 + 80.0))
                .toFloat()
                .coerceIn(0f, 1f) *
                30f
            val httpsRatio = if (sourceCount == 0) {
                0f
            } else {
                validHttpsUrls.size.toFloat() / sourceCount.toFloat()
            }
            val httpsScore = httpsRatio * 30f
            val historySessions = candidate.sources.sumOf { usageBySourceId[it.id] ?: 0L }
            val historyBonus = if (historySessions > 0L) {
                (ln(1.0 + historySessions.toDouble()) / ln(1.0 + 10.0)).toFloat().coerceIn(0f, 1f) * 12f
            } else {
                0f
            }
            val stabilityScore = (libVersionBonus + versionScore + httpsScore + historyBonus).coerceIn(0f, 100f)

            val cleanHostBonus = if (distinctHosts.isNotEmpty() && distinctHosts.none { it == "localhost" }) {
                10f
            } else {
                0f
            }
            val httpsHygieneScore = httpsRatio * 35f + cleanHostBonus
            val libQuality = if (isLatestLib) 20f else 9f
            val maturityQuality = if (candidate.versionCode <= 1L) {
                4f
            } else {
                (ln(1.0 + candidate.versionCode.toDouble()) / ln(1.0 + 80.0)).toFloat().coerceIn(0f, 1f) * 20f
            }
            val matchingQualityStats = candidate.sources.mapNotNull { sourceQualityStats[it.id] }
            var observedDelta = 0f
            var peakResolutionP: Int? = null
            var hasLowBufferHistory = false
            var hasHighErrorHistory = false
            if (matchingQualityStats.isNotEmpty()) {
                val totalWeight = matchingQualityStats.sumOf { it.sessionCount.coerceAtLeast(1L) }.toFloat()
                val errorFreeRatio = matchingQualityStats.sumOf {
                    (it.errorFreeRatio.coerceIn(0f, 1f) * it.sessionCount.coerceAtLeast(1L)).toDouble()
                }.toFloat() /
                    totalWeight
                val lowBufferRatio = matchingQualityStats.sumOf {
                    (it.lowBufferRatio.coerceIn(0f, 1f) * it.sessionCount.coerceAtLeast(1L)).toDouble()
                }.toFloat() /
                    totalWeight
                peakResolutionP = matchingQualityStats.mapNotNull { it.peakResolutionP }.maxOrNull()

                observedDelta += when {
                    peakResolutionP == null -> 0f
                    peakResolutionP >= 2160 -> 12f
                    peakResolutionP >= 1080 -> 10f
                    peakResolutionP >= 720 -> 5f
                    else -> 0f
                }
                observedDelta += when {
                    errorFreeRatio >= 0.90f -> 5f
                    errorFreeRatio >= 0.80f -> 0f
                    errorFreeRatio >= 0.60f -> -10f
                    else -> {
                        hasHighErrorHistory = true
                        -25f
                    }
                }
                observedDelta += when {
                    lowBufferRatio >= 0.85f -> {
                        hasLowBufferHistory = true
                        4f
                    }
                    lowBufferRatio >= 0.50f -> 0f
                    else -> -10f
                }
            }
            val qualityScore = (httpsHygieneScore + libQuality + maturityQuality + observedDelta).coerceIn(0f, 100f)

            val baseOverallScore = (
                0.40f *
                    stabilityScore +
                    0.35f *
                    qualityScore +
                    0.25f *
                    contentScore
                ).coerceIn(0f, 100f)

            val reasons = buildList {
                if (hasHighErrorHistory) add("Past errors")
                if (peakResolutionP != null && peakResolutionP >= 720) add("${peakResolutionP}p history")
                if (hasLowBufferHistory) add("Low buffering")
                if (sourceCount > 1) {
                    add("$sourceCount sources")
                } else if (sourceCount == 1) {
                    add("1 source")
                }
                if (historySessions > 0L) add("Previously used")
                if (httpsRatio == 1f && sourceCount > 0) add("Clean HTTPS")
                if (isMultiLang) add("Multi-lang")
                if (candidate.versionCode >= 10L && isLatestLib) {
                    add("Actively updated")
                }
                if (candidate.isTorrent) add("Torrent")
            }

            return PreScoredCandidate(
                candidate = candidate,
                primaryHttpsUrl = primaryHttpsUrl,
                contentScore = contentScore,
                stabilityScore = stabilityScore,
                qualityScore = qualityScore,
                baseOverallScore = baseOverallScore,
                baseReasons = reasons,
            )
        }

        private fun normalizeCacheKey(url: String): String {
            val parsed = url.toHttpUrlOrNull() ?: return url.trim().lowercase(Locale.ROOT)
            return "${parsed.scheme}://${parsed.host.lowercase(Locale.ROOT)}:${parsed.port}${parsed.encodedPath}"
        }

        private fun isChallengeHeader(response: Response): Boolean {
            if (response.header("cf-mitigated")?.equals("challenge", ignoreCase = true) == true) {
                return true
            }
            val server = response.header("server")?.lowercase(Locale.ROOT).orEmpty()
            return (response.code == 403 || response.code == 503 || response.code == 429) &&
                (
                    "cloudflare" in server ||
                        "ddos-guard" in server ||
                        "sucuri" in server ||
                        response.header("cf-ray") != null
                    )
        }

        private fun isCrossDomainRedirect(
            originalUrl: okhttp3.HttpUrl,
            response: Response,
        ): Boolean {
            val finalHost = response.request.url.host.lowercase(Locale.ROOT)
            val originalHost = originalUrl.host.lowercase(Locale.ROOT)
            if (finalHost == originalHost) return false
            return registrableHost(finalHost) != registrableHost(originalHost)
        }

        private fun registrableHost(host: String): String {
            val cleaned = host.removePrefix("www.").trimEnd('.')
            val parts = cleaned.split('.').filter { it.isNotEmpty() }
            return if (parts.size >= 2) "${parts[parts.size - 2]}.${parts[parts.size - 1]}" else cleaned
        }

        private fun isParkedOrErrorShell(snippet: String): Boolean {
            if (snippet.isBlank()) return false
            val lower = snippet.lowercase(Locale.ROOT)
            return "domain for sale" in lower ||
                "buy this domain" in lower ||
                "this domain is parked" in lower ||
                "parked free" in lower ||
                "sedoparking" in lower ||
                "under maintenance" in lower ||
                "scheduled maintenance" in lower ||
                "502 bad gateway" in lower ||
                "503 service unavailable" in lower ||
                "account suspended" in lower ||
                "default web site page" in lower
        }

        private fun isChallengeBody(snippet: String): Boolean {
            if (snippet.isBlank()) return false
            val lower = snippet.lowercase(Locale.ROOT)
            return "cf-browser-verification" in lower ||
                "just a moment..." in lower ||
                "ddos-guard" in lower ||
                "__cf_chl_" in lower ||
                "checking your browser" in lower
        }
    }
}
