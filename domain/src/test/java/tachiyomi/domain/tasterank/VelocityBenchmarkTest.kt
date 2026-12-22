package tachiyomi.domain.tasterank

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.behavioursense.service.BehaviourSenseEngine
import tachiyomi.domain.behavioursense.service.readingLedger
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import tachiyomi.domain.tastefusion.service.readingProfile
import tachiyomi.domain.tastefusion.service.withTransfer
import tachiyomi.domain.tasterank.model.EligibilityDecision
import tachiyomi.domain.tasterank.model.TasteRankRequest
import tachiyomi.domain.tasterank.service.HierarchicalTaxonomyDeduplicator
import tachiyomi.domain.tasterank.service.MultiChannelCandidateRetriever
import tachiyomi.domain.tasterank.service.ReadingCatalogCandidate
import tachiyomi.domain.tasterank.service.TasteRankEngine
import tachiyomi.domain.tasterank.service.TasteRankReranker
import tachiyomi.domain.tasterank.service.TasteRankStatisticalScorer
import tachiyomi.domain.tasterank.service.rankReadingCatalog
import tachiyomi.domain.tasterank.service.toReadingCandidateInput
import tachiyomi.domain.viewingintelligence.ViewingActivity
import tachiyomi.domain.viewingintelligence.ViewingDateRange
import tachiyomi.domain.viewingintelligence.editionCoverage
import tachiyomi.domain.ytie.model.WatchedInterval
import tachiyomi.domain.ytie.model.YtieEventEnvelope
import tachiyomi.domain.ytie.model.YtieEventPayload
import tachiyomi.domain.ytie.model.YtieEventType
import java.time.ZoneOffset

@EnabledIfEnvironmentVariable(named = "VELOCITY_BENCH", matches = "1")
class VelocityBenchmarkTest {
    // Desktop counters are absent from android.jar.
    private val factory = Class.forName("java.lang.management.ManagementFactory")
    private val bean = factory.getMethod("getThreadMXBean").invoke(null)
    private val api = Class.forName("com.sun.management.ThreadMXBean")
    private val cpu = api.getMethod("getCurrentThreadCpuTime")
    private val allocated = api.getMethod("getCurrentThreadAllocatedBytes")
    private val collectors = factory.getMethod("getGarbageCollectorMXBeans").invoke(null) as List<*>
    private val count = Class.forName("java.lang.management.GarbageCollectorMXBean").getMethod("getCollectionCount")
    private fun gc() = collectors.sumOf { count.invoke(it) as Long }

    private fun probe(name: String, run: () -> Int) {
        val first = System.nanoTime()
        val expected = run()
        val cold = System.nanoTime() - first
        repeat(6) { check(run() == expected) }
        val wall = LongArray(40)
        val bytes = LongArray(40)
        val thread = LongArray(40)
        val before = gc()
        for (i in wall.indices) {
            val b = allocated.invoke(bean) as Long
            val c = cpu.invoke(bean) as Long
            val t = System.nanoTime()
            val result = run()
            wall[i] = System.nanoTime() - t
            thread[i] = (cpu.invoke(bean) as Long) - c
            bytes[i] = (allocated.invoke(bean) as Long) - b
            check(result == expected)
        }
        fun LongArray.median() = sorted().let { (it[19] + it[20]) / 2 }
        println(
            "V1 $name $cold ${wall.median()} ${wall.sorted()[37]} ${thread.median()} ${bytes.median()} ${gc() - before} $expected",
        )
    }

    @Test fun localCompute() {
        println("V1 heap=${Runtime.getRuntime().maxMemory()} java=${System.getProperty("java.version")}")
        val now = 1_765_000_000_000L
        for (n in listOf(100, 1000, 10000)) {
            val range = ViewingDateRange(now, now + n * 3_600_000L)
            probe("calendar$n") {
                val activity = ViewingActivity(ZoneOffset.UTC)
                repeat(n) {
                    val start = now + it * 3_600_000L
                    activity.addStart(start)
                    activity.addTimedWindow(start, start + 60_000, range)
                }
                check(activity.timedActiveDays.values.sum() == n * 60_000L)
                activity.hours.sum().toInt().also { check(it == n) }
            }
            val intervals = List(n) { WatchedInterval(it * 1000L, it * 1000L + 1500) }
            probe("timeline$n") {
                editionCoverage(null, intervals, emptyList()).size.also { check(it == 2 * n - 1) }
            }
        }
        val batch = List(5000) {
            YtieEventEnvelope(
                eventId = "e$it", eventType = YtieEventType.PLAYBACK_SEEK, occurredAtUtcMs = now + it,
                timezoneOffsetMinutes = 0, timezoneId = "UTC", elapsedRealtimeMs = it.toLong(),
                appSessionId = "session", canonicalAnimeKey = "anilist:${it % 200}", originScreen = "PLAYER",
                payload = YtieEventPayload.Playback("seek_forward", positionMs = 300_000L),
            )
        }
        probe("validation") { batch.count { it.validate().isSuccess }.also { check(it == batch.size) } }
        val events = List(1000) {
            ReadingObservation(
                "manga:${it % 100}",
                1,
                "s$it",
                ReadingKind.ENGAGED,
                now - it,
                1,
                features = listOf("genre.action"),
            )
        }
        val choices = mapOf("genre.drama" to "PREFERRED")
        val sense = BehaviourSenseEngine()
        probe("ledger") { sense.readingLedger(events, now).evidences.size.also { check(it == 100) } }
        val profile = readingProfile(events, choices, emptyMap(), now)
        probe("fusion") { readingProfile(events, choices, emptyMap(), now).featurePreferences.size }
        val retained = events.filterNot { it.work == "manga:0" }
        probe("correct") {
            readingProfile(retained, choices, mapOf("genre.action" to "$now"), now).featurePreferences.size
        }
        val target = readingProfile(emptyList(), emptyMap(), emptyMap(), now)
        probe("transfer") { target.withTransfer(profile, choices).shared.size.also { check(it == 1) } }
        val engine = TasteRankEngine()
        val retriever = MultiChannelCandidateRetriever()
        val scorer = TasteRankStatisticalScorer()
        val reranker = TasteRankReranker()
        val request = TasteRankRequest(limit = 20)
        for (n in listOf(100, 240, 500, 1000, 5000)) {
            val catalog = (1..n).map {
                ReadingCatalogCandidate(
                    "m$it",
                    it,
                    "Volume $it",
                    listOf(if (it % 3 == 0) "Action" else "Drama", "Fantasy"),
                    averageScore = 50 + it % 45,
                    isInLibrary = it % 10 == 0,
                )
            }
            val pool = catalog.map { it.toReadingCandidateInput(nowUtcMs = now) }
            val extractor = SemanticFeatureExtractor()
            val taxonomy = HierarchicalTaxonomyDeduplicator()
            probe("normalize$n") {
                catalog.map { it.toReadingCandidateInput(extractor, taxonomy, now) }
                    .sumOf { it.content.deduplicatedFeatures.size }.also { check(it > 0) }
            }
            val duplicates = pool + pool.take(n / 10)
            probe("dedup$n") { retriever.deduplicatePreservingInstallments(duplicates).size.also { check(it == n) } }
            probe("retrieve$n") { retriever.retrieve(pool, profile, request).candidates.size }
            fun scores() = pool.map { it to scorer.score(it, profile, request, emptyMap(), emptySet()) }
            probe("score$n") {
                scores().count {
                    it.second.eligibility == EligibilityDecision.ELIGIBLE
                }.also { check(it == n * 9 / 10) }
            }
            val eligible = scores().filter { it.second.eligibility == EligibilityDecision.ELIGIBLE }
            probe("mmr$n") { reranker.rerank(eligible, request).size.also { check(it == 20) } }
            val reference = engine.rank(pool, profile, request).ranked.map { it.candidate.content.candidateId }
            check(engine.rankReadingCatalog(catalog, profile, 20, now) == engine.rank(pool, profile, request))
            check(reference.distinct().size == 20)
            probe("rank$n") {
                engine.rank(pool, profile, request).ranked.map {
                    it.candidate.content.candidateId
                }.also { check(it == reference) }.hashCode()
            }
            probe("catalog$n") {
                engine.rankReadingCatalog(catalog, profile, 20, now).ranked.map {
                    it.candidate.content.candidateId
                }.also { check(it == reference) }.hashCode()
            }
        }
    }

    @Test fun unified() {
        val now = 1_765_000_000_000L
        val extractor = SemanticFeatureExtractor { now }
        val engine = BehaviourSenseEngine()
        for (n in listOf(8, 200, 1000)) {
            val viewing = failures(n)
            val analyzer = tachiyomi.domain.behavioursense.service.TechnicalConfounderAnalyzer()
            probe("failures$n") { analyzer.analyze("anime", viewing, emptyList(), emptyList()).decoderErrorCount }
            val labels = List(n) {
                when (it % 4) {
                    0 -> emptyList()
                    1 -> listOf("Action", "Drama", "Action")
                    2 -> listOf("Action", "SCI-Fi", "unknown")
                    else -> listOf("Fantasy", "Comedy")
                }
            }
            probe("metadata$n") {
                labels.sumOf { extractor.extractFromStructuredGenres(it, "fixture").size }
            }
            val rows = List(n) {
                ReadingObservation(
                    "manga:${it % 4}",
                    1,
                    "s$it",
                    ReadingKind.ENGAGED,
                    now - it,
                    1,
                    features = listOf("genre.action", "genre.action", "genre.drama"),
                )
            }
            val mixed = (rows + rows.take(n / 2)).reversed()
            probe("duplicates$n") { engine.readingLedger(mixed, now).evidences.size }
            probe("reconstruct$n") { readingProfile(rows, emptyMap(), emptyMap(), now).featurePreferences.size }
        }
    }
}
