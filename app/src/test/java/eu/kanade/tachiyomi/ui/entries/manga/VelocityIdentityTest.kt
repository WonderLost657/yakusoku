package eu.kanade.tachiyomi.ui.entries.manga

import eu.kanade.tachiyomi.source.model.SManga
import org.junit.Test
import tachiyomi.domain.entries.manga.model.Manga

class VelocityIdentityTest {
    @Test
    fun verifiedAliasAndEdition() {
        val target = Manga.create().copy(title = "星", author = "Example Writer")
        val aliases = listOf("Hoshi")
        // Reflection keeps desktop-only MXBean types off the Android compile classpath.
        val api = runCatching { Class.forName("com.sun.management.ThreadMXBean") }.getOrNull()
        val bean = runCatching {
            Class.forName("java.lang.management.ManagementFactory")
                .getMethod("getThreadMXBean").invoke(null)
        }.getOrNull()
        runCatching {
            api?.getMethod("setThreadAllocatedMemoryEnabled", Boolean::class.javaPrimitiveType)?.invoke(bean, true)
        }
        val thread = Thread.currentThread().id
        fun allocated() = runCatching {
            api?.getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
                ?.invoke(bean, thread) as? Long ?: 0L
        }.getOrDefault(0L)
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
                val bytes = allocated()
                val start = System.nanoTime()
                check(CanonicalMangaMatcher.matchProvider(target, candidates, aliases)?.url == "/0")
                val elapsed = System.nanoTime() - start
                println("MATCH $size $run $elapsed ${allocated() - bytes}")
            }
        }
    }
}
