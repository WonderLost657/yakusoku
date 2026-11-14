package eu.kanade.performance

import eu.kanade.domain.feedback.FeedbackTarget
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode
import java.lang.management.ManagementFactory

/** Host JVM work/allocation probe, not an Android frame/startup benchmark. No timing pass threshold. */
class FeedbackIdentityBenchmarkTest {
    @Test fun `provider episode identity work probe`() {
        val anime = Anime.create().copy(id = 1, source = 17, url = "/series/example", genre = listOf("Fantasy"))
        val episode = Episode.create().copy(animeId = 1, url = "/series/example/episode/13")
        val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        if (bean?.isThreadAllocatedMemorySupported == true) bean.isThreadAllocatedMemoryEnabled = true
        val thread = Thread.currentThread().id
        fun allocated() = if (bean?.isThreadAllocatedMemoryEnabled == true) bean.getThreadAllocatedBytes(thread) else 0L
        repeat(500) { assertNotNull(FeedbackTarget.episode(anime, episode)) }
        val timings = mutableListOf<Long>()
        val allocations = mutableListOf<Long>()
        repeat(9) {
            val beforeBytes = allocated()
            val before = System.nanoTime()
            repeat(200) { assertNotNull(FeedbackTarget.episode(anime, episode)) }
            timings += System.nanoTime() - before
            allocations += allocated() - beforeBytes
        }
        println("PERF31B identity calls=200 rounds=9 warmup=500 median_ns=${timings.sorted()[4]} median_bytes=${allocations.sorted()[4]} java=${System.getProperty("java.version")} arch=${System.getProperty("os.arch")}")
    }
}
