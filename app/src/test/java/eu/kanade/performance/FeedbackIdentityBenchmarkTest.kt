package eu.kanade.performance

import eu.kanade.domain.feedback.FeedbackTarget
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.items.episode.model.Episode

/** Host JVM work/allocation probe, not an Android frame/startup benchmark. No timing pass threshold. */
class FeedbackIdentityBenchmarkTest {
    @Test fun `provider episode identity work probe`() {
        val anime = Anime.create().copy(id = 1, source = 17, url = "/series/example", genre = listOf("Fantasy"))
        val episode = Episode.create().copy(animeId = 1, url = "/series/example/episode/13")
        // Reflection keeps desktop-only MXBean types off the Android compile classpath.
        val api = runCatching { Class.forName("com.sun.management.ThreadMXBean") }.getOrNull()
        val bean = runCatching {
            Class.forName("java.lang.management.ManagementFactory")
                .getMethod("getThreadMXBean").invoke(null)
        }.getOrNull()
        runCatching {
            api?.getMethod("setThreadAllocatedMemoryEnabled", Boolean::class.javaPrimitiveType)?.invoke(
                bean,
                true,
            )
        }
        val thread = Thread.currentThread().id
        fun allocated() = runCatching {
            api?.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
                ?.invoke(bean, thread) as? Long ?: 0L
        }.getOrDefault(0L)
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
        println(
            "PERF31B identity calls=200 rounds=9 warmup=500 median_ns=${timings.sorted()[4]} " +
                "median_bytes=${allocations.sorted()[4]} java=${System.getProperty("java.version")} " +
                "arch=${System.getProperty("os.arch")}",
        )
    }
}
