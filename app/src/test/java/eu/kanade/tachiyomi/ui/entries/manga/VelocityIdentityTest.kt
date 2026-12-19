package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.source.model.SManga
import org.junit.Test
import tachiyomi.domain.entries.manga.model.Manga
import java.lang.management.ManagementFactory

class VelocityIdentityTest {
    @Test
    fun verifiedAliasAndEdition() {
        val target = Manga.create().copy(title = "星", author = "Example Writer")
        val aliases = listOf("Hoshi")
        val bean = ManagementFactory.getThreadMXBean() as? com.sun.management.ThreadMXBean
        for (size in listOf(10, 50, 200, 500)) {
            val candidates = List(size) { i ->
                SManga.create().apply {
                    url = "/$i"
                    title = when (i) {
                        0 -> "Hoshi [EN]"
                        1 -> "星 [Raw]"
                        else -> "Hoshi $i"
                    }
                    author = "Writer Example"
                }
            }
            repeat(if (System.getenv("VELOCITY_BENCH") == "1") 26 else 1) { run ->
                val id = Thread.currentThread().id
                val bytes = bean?.getThreadAllocatedBytes(id) ?: 0L
                val start = System.nanoTime()
                check(CanonicalMangaMatcher.matchProvider(target, candidates, aliases)?.url == "/0")
                val elapsed = System.nanoTime() - start
                println("MATCH $size $run $elapsed ${(bean?.getThreadAllocatedBytes(id) ?: 0L) - bytes}")
            }
        }
    }
}
