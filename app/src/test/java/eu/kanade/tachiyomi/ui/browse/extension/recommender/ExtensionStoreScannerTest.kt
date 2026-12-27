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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import tachiyomi.domain.ytie.model.SourceUsageStat
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionStoreScannerTest {

    private fun candidate(
        pkgName: String,
        name: String = pkgName,
        lang: String = "en",
        versionCode: Long = 10,
        libVersion: Double = 17.0,
        isNsfw: Boolean = false,
        isTorrent: Boolean = false,
        sources: List<CandidateSource> = listOf(
            CandidateSource(
                id = pkgName.hashCode().toLong(),
                name = name,
                lang = lang,
                baseUrl = "https://$pkgName.example",
            ),
        ),
        mediaType: CandidateMediaType = CandidateMediaType.ANIME,
    ) = ExtensionStoreCandidate(
        mediaType = mediaType,
        pkgName = pkgName,
        name = name,
        lang = lang,
        versionCode = versionCode,
        versionName = "1.$versionCode",
        libVersion = libVersion,
        isNsfw = isNsfw,
        isTorrent = isTorrent,
        iconUrl = "https://$pkgName.example/icon.png",
        sources = sources,
        storeId = "https://store.example/index.min.json",
    )

    private fun fakeResponse(
        request: okhttp3.Request,
        code: Int,
        body: String = "",
        headers: Map<String, String> = emptyMap(),
    ): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .body(body.toResponseBody("text/html".toMediaType()))
        headers.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    @Test
    fun `phase 1 filters installed unsupported libVersion nsfw and respects language preference`() {
        val candidates = listOf(
            candidate(pkgName = "installed", lang = "en"),
            candidate(pkgName = "oldlib", lang = "en", libVersion = 12.0),
            candidate(pkgName = "nsfw", lang = "en", isNsfw = true),
            candidate(pkgName = "french", lang = "fr"),
            candidate(pkgName = "english", lang = "en"),
            candidate(pkgName = "multi", lang = "all"),
        )

        val shortlisted = ExtensionStoreScanner.preScoreCandidates(
            candidates = candidates,
            installedPkgNames = setOf("installed"),
            enabledLanguages = setOf("en", "all"),
            showNsfwSource = false,
            supportsLibVersion = { it in setOf(14.0, 16.0, 17.0) },
            latestSupportedLibVersion = 17.0,
        )

        val pkgs = shortlisted.map { it.candidate.pkgName }.toSet()
        assertEquals(setOf("english", "multi"), pkgs)
        assertFalse("installed" in pkgs)
        assertFalse("oldlib" in pkgs)
        assertFalse("nsfw" in pkgs)
        assertFalse("french" in pkgs)
    }

    @Test
    fun `phase 1 ranks multi-source modern active extension above single-source legacy and torrent`() {
        val richModern = candidate(
            pkgName = "rich",
            name = "Rich Multi",
            lang = "all",
            versionCode = 60,
            libVersion = 17.0,
            sources = listOf(
                CandidateSource(1L, "A", "en", "https://a.example"),
                CandidateSource(2L, "B", "ja", "https://b.example"),
                CandidateSource(3L, "C", "es", "https://c.example"),
                CandidateSource(4L, "D", "en", "https://d.example"),
            ),
        )
        val legacySingle = candidate(
            pkgName = "legacy",
            name = "Legacy Single",
            lang = "en",
            versionCode = 2,
            libVersion = 14.0,
            sources = listOf(CandidateSource(5L, "L", "en", "http://legacy.example")),
        )
        val torrentOnly = candidate(
            pkgName = "torrent",
            name = "Torrent Only",
            lang = "en",
            versionCode = 10,
            libVersion = 17.0,
            isTorrent = true,
            sources = listOf(CandidateSource(6L, "T", "en", "https://torrent.example")),
        )

        val shortlisted = ExtensionStoreScanner.preScoreCandidates(
            candidates = listOf(legacySingle, torrentOnly, richModern),
            installedPkgNames = emptySet(),
            enabledLanguages = setOf("en"),
            showNsfwSource = true,
            supportsLibVersion = { it in setOf(14.0, 16.0, 17.0) },
            latestSupportedLibVersion = 17.0,
            usageStats = listOf(SourceUsageStat(sourceId = 1L, sessionCount = 5L, lastLoadedUtcMs = 1_000L)),
        )

        assertEquals("rich", shortlisted.first().candidate.pkgName)
        assertTrue(shortlisted.first().baseReasons.contains("4 sources"))
        assertTrue(shortlisted.first().baseReasons.contains("Previously used"))
        assertEquals("legacy", shortlisted.last().candidate.pkgName)
    }

    @Test
    fun `phase 2 ranks fast live above slow live above challenge and excludes unreachable`() = runTest {
        val fakeClock = AtomicLong(0L)
        val latencyByHost = mapOf(
            "fast.example" to 120L,
            "slow.example" to 2_400L,
            "challenge.example" to 150L,
            "down.example" to 100L,
        )
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val host = req.url.host
                fakeClock.addAndGet(latencyByHost[host] ?: 100L)
                when (host) {
                    "fast.example", "slow.example" -> fakeResponse(req, 200)
                    "challenge.example" -> fakeResponse(
                        req,
                        403,
                        headers = mapOf("cf-mitigated" to "challenge"),
                    )
                    "down.example" -> fakeResponse(req, 500)
                    else -> throw IOException("unknown host")
                }
            }
            .build()

        val scanner = ExtensionStoreScanner(
            probeClient = client,
            canProbeNetwork = { true },
            ioDispatcher = Dispatchers.Unconfined,
            elapsedRealtimeMs = { fakeClock.get() },
            wallClockMs = { 10_000L },
        )

        val candidates = listOf(
            candidate(pkgName = "down", sources = listOf(CandidateSource(1L, "Down", "en", "https://down.example"))),
            candidate(
                pkgName = "challenge",
                sources = listOf(CandidateSource(2L, "CF", "en", "https://challenge.example")),
            ),
            candidate(pkgName = "slow", sources = listOf(CandidateSource(3L, "Slow", "en", "https://slow.example"))),
            candidate(pkgName = "fast", sources = listOf(CandidateSource(4L, "Fast", "en", "https://fast.example"))),
        )

        val results = scanner.scan(
            candidates = candidates,
            installedPkgNames = emptySet(),
            enabledLanguages = setOf("en"),
            showNsfwSource = false,
            supportsLibVersion = { it == 17.0 },
            latestSupportedLibVersion = 17.0,
        )

        assertEquals(listOf("fast", "slow", "challenge"), results.map { it.candidate.pkgName })
        assertEquals(ProbeStatus.LIVE, results[0].probeStatus)
        assertEquals(ProbeStatus.LIVE, results[1].probeStatus)
        assertEquals(ProbeStatus.BLOCKED_OR_CHALLENGED, results[2].probeStatus)
        assertTrue(results[0].overallScore > results[1].overallScore)
        assertTrue(results[1].overallScore > results[2].overallScore)
        assertTrue(results[0].reasons.any { it.startsWith("Live ·") })
    }

    @Test
    fun `offline or data saver skips network probes and returns skipped metadata results`() = runTest {
        val callCount = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCount.incrementAndGet()
                fakeResponse(chain.request(), 200)
            }
            .build()

        val scanner = ExtensionStoreScanner(
            probeClient = client,
            canProbeNetwork = { false },
            ioDispatcher = Dispatchers.Unconfined,
        )

        val results = scanner.scan(
            candidates = listOf(
                candidate(pkgName = "a", versionCode = 50),
                candidate(pkgName = "b", versionCode = 10),
            ),
            installedPkgNames = emptySet(),
            enabledLanguages = setOf("en"),
            showNsfwSource = false,
            supportsLibVersion = { it == 17.0 },
            latestSupportedLibVersion = 17.0,
        )

        assertEquals(0, callCount.get())
        assertEquals(2, results.size)
        assertTrue(results.all { it.probeStatus == ProbeStatus.SKIPPED })
        assertEquals("a", results.first().candidate.pkgName)
    }

    @Test
    fun `head 405 falls back to bounded get probe`() = runTest {
        val methodsSeen = ConcurrentHashMap.newKeySet<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                methodsSeen.add(req.method)
                if (req.method == "HEAD") {
                    fakeResponse(req, 405)
                } else {
                    fakeResponse(req, 200, body = "<html>ok</html>")
                }
            }
            .build()

        val scanner = ExtensionStoreScanner(
            probeClient = client,
            canProbeNetwork = { true },
            ioDispatcher = Dispatchers.Unconfined,
            elapsedRealtimeMs = { 50L },
        )

        val results = scanner.scan(
            candidates = listOf(candidate(pkgName = "getonly")),
            installedPkgNames = emptySet(),
            enabledLanguages = setOf("en"),
            showNsfwSource = false,
            supportsLibVersion = { it == 17.0 },
            latestSupportedLibVersion = 17.0,
        )

        assertEquals(setOf("HEAD", "GET"), methodsSeen)
        assertEquals(ProbeStatus.LIVE, results.single().probeStatus)
    }

    @Test
    fun `in-memory TTL cache avoids duplicate probes within ttl window`() = runTest {
        val wallClock = AtomicLong(1_000_000L)
        val probeCount = AtomicInteger(0)
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                probeCount.incrementAndGet()
                fakeResponse(chain.request(), 200)
            }
            .build()

        val scanner = ExtensionStoreScanner(
            probeClient = client,
            canProbeNetwork = { true },
            ioDispatcher = Dispatchers.Unconfined,
            elapsedRealtimeMs = { 100L },
            wallClockMs = { wallClock.get() },
        )

        val input = listOf(candidate(pkgName = "cachedhost"))
        scanner.scan(input, emptySet(), setOf("en"), false, { it == 17.0 }, 17.0)
        assertEquals(1, probeCount.get())

        wallClock.addAndGet(5 * 60 * 1000L) // +5m, inside 15m TTL
        scanner.scan(input, emptySet(), setOf("en"), false, { it == 17.0 }, 17.0)
        assertEquals(1, probeCount.get())

        wallClock.addAndGet(16 * 60 * 1000L) // past 15m TTL
        scanner.scan(input, emptySet(), setOf("en"), false, { it == 17.0 }, 17.0)
        assertEquals(2, probeCount.get())
    }

    @Test
    fun `cancellation exception propagates cleanly`() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor {
                throw CancellationException("caller cancelled")
            }
            .build()

        val scanner = ExtensionStoreScanner(
            probeClient = client,
            canProbeNetwork = { true },
            ioDispatcher = Dispatchers.IO,
            elapsedRealtimeMs = { 0L },
            wallClockMs = { 0L },
        )

        var sawCancellation = false
        try {
            scanner.scan(
                candidates = listOf(candidate(pkgName = "cancelme")),
                installedPkgNames = emptySet(),
                enabledLanguages = setOf("en"),
                showNsfwSource = false,
                supportsLibVersion = { it == 17.0 },
                latestSupportedLibVersion = 17.0,
            )
        } catch (_: CancellationException) {
            sawCancellation = true
        }
        assertTrue(sawCancellation)

        val slowScanner = ExtensionStoreScanner(
            probeClient = OkHttpClient.Builder()
                .addInterceptor { chain ->
                    Thread.sleep(500)
                    fakeResponse(chain.request(), 200)
                }
                .build(),
            canProbeNetwork = { true },
            ioDispatcher = Dispatchers.IO,
            elapsedRealtimeMs = { 0L },
            wallClockMs = { 0L },
        )
        val job = async {
            slowScanner.scan(
                candidates = listOf(candidate(pkgName = "slowcancel")),
                installedPkgNames = emptySet(),
                enabledLanguages = setOf("en"),
                showNsfwSource = false,
                supportsLibVersion = { it == 17.0 },
                latestSupportedLibVersion = 17.0,
            )
        }
        delay(20)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
