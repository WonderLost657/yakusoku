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
import okhttp3.Request
import okhttp3.Response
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
    val baseOverallScore: Float,
    val baseReasons: List<String>,
)

data class ProbeResult(
    val status: ProbeStatus,
    val latencyMs: Long? = null,
    val httpCode: Int? = null,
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
            compareBy<RecommendedExtension> { rankTier(it.probeStatus) }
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

    private fun rankTier(status: ProbeStatus): Int = when (status) {
        ProbeStatus.LIVE -> 0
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

        val overall = when (probe.status) {
            ProbeStatus.LIVE -> (scored.contentScore * 0.40f + stabilityScore * 0.60f).coerceIn(0f, 100f)
            ProbeStatus.SKIPPED -> scored.baseOverallScore
            ProbeStatus.BLOCKED_OR_CHALLENGED ->
                ((scored.contentScore * 0.35f + stabilityScore * 0.65f) * 0.65f).coerceIn(0f, 55f)
            ProbeStatus.UNREACHABLE ->
                ((scored.contentScore * 0.25f + stabilityScore * 0.75f) * 0.35f).coerceIn(0f, 30f)
        }

        val reasons = buildList {
            add(probeReason)
            addAll(scored.baseReasons)
        }.distinct().take(MAX_REASONS)

        return RecommendedExtension(
            candidate = scored.candidate,
            overallScore = overall,
            contentScore = scored.contentScore,
            stabilityScore = stabilityScore,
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
                if (!response.request.url.isHttps) {
                    return ProbeResult(ProbeStatus.UNREACHABLE, latency, response.code)
                }
                when {
                    response.code == 405 || response.code == 501 -> executeGetProbe(httpUrl)
                    isChallengeHeader(
                        response,
                    ) -> ProbeResult(ProbeStatus.BLOCKED_OR_CHALLENGED, latency, response.code)
                    response.code in 200..399 -> ProbeResult(ProbeStatus.LIVE, latency, response.code)
                    response.code == 403 || response.code == 503 -> executeGetProbe(httpUrl, fallbackLatency = latency)
                    else -> ProbeResult(ProbeStatus.UNREACHABLE, latency, response.code)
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
            if (!response.request.url.isHttps) {
                return ProbeResult(ProbeStatus.UNREACHABLE, latency, response.code)
            }
            val snippet = readBoundedSnippet(response)
            val challenged = isChallengeHeader(response) || isChallengeBody(snippet)
            when {
                challenged && (response.code == 403 || response.code == 503 || response.code == 429) ->
                    ProbeResult(ProbeStatus.BLOCKED_OR_CHALLENGED, latency, response.code)
                response.code == 403 || response.code == 503 ->
                    ProbeResult(ProbeStatus.BLOCKED_OR_CHALLENGED, fallbackLatency ?: latency, response.code)
                response.code in 200..399 ->
                    if (isChallengeHeader(response)) {
                        ProbeResult(ProbeStatus.BLOCKED_OR_CHALLENGED, latency, response.code)
                    } else {
                        ProbeResult(ProbeStatus.LIVE, latency, response.code)
                    }
                else -> ProbeResult(ProbeStatus.UNREACHABLE, latency, response.code)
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
        private const val MAX_REASONS = 4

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

            val libVersionBonus = if (
                latestSupportedLibVersion > 0.0 && candidate.libVersion >= latestSupportedLibVersion
            ) {
                28f
            } else {
                12f
            }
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

            val baseOverallScore = (contentScore * 0.45f + stabilityScore * 0.55f).coerceIn(0f, 100f)

            val reasons = buildList {
                if (sourceCount > 1) {
                    add("$sourceCount sources")
                } else if (sourceCount == 1) {
                    add("1 source")
                }
                if (isMultiLang) add("Multi-lang")
                if (candidate.versionCode >= 10L && candidate.libVersion >= latestSupportedLibVersion) {
                    add("Actively updated")
                }
                if (historySessions > 0L) add("Previously used")
                if (candidate.isTorrent) add("Torrent")
            }

            return PreScoredCandidate(
                candidate = candidate,
                primaryHttpsUrl = primaryHttpsUrl,
                contentScore = contentScore,
                stabilityScore = stabilityScore,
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
