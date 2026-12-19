"""Inject only V4's writer and an existing Robolectric fixture into temporary test sources."""
import subprocess
import tempfile
from pathlib import Path

source = "data/src/main/java/tachiyomi/data/ytie/YtieEventRepositoryImpl.kt"
old = subprocess.check_output(["git", "show", "fd4618af6:" + source], text=True)
writer = old[:old.index("    override suspend fun upsertAppSession")] + old[old.index("    private class AggregateDelta"):]
writer = writer.replace("YtieEventRepositoryImpl", "OriginalWriter").replace(" : YtieEventRepository {", " {")
writer = writer.replace("override suspend fun recordEvents", "suspend fun recordEvents")
fixture = next(Path("app/src/test").rglob("YtiePerformanceBenchmarkTest.kt")).read_text()
test = fixture[:fixture.index("    @Test")].replace("YtiePerformanceBenchmarkTest", "EventComparisonTest")
test = test.replace("import kotlinx.coroutines.Dispatchers", "import kotlinx.coroutines.async")
test += """
    @Test
    fun compare() = runBlocking {
        val other = EventComparisonTest()
        other.setUp()
        try {
            val original = tachiyomi.data.ytie.OriginalWriter(other.handler)
            val baseUtc = 1600000000000L
            for (size in listOf(1, 50, 200, 401)) {
                repeat(26) { batchIdx ->
"""
batch = fixture[fixture.index("                val batch ="):fixture.index("                repository.recordEvents(batch)")]
test += batch.replace("0 until 50", "0 until size").replace("idx % 200", "j").replace(
    "UUID.randomUUID().toString()", '"$size-$batchIdx-$j"')
test += """
                    for (v in listOf(batchIdx % 2, 1 - batchIdx % 2)) {
                        val elapsed = measureNanoTime {
                            val count = if (v == 0) original.recordEvents(batch) else repository.recordEvents(batch)
                            check(count == size)
                        }
                        println("WRITE $size $batchIdx $v $elapsed")
                    }
                    if (batchIdx == 25 && size == 401) {
                        val replay = batch.map { it.copy(eventId = "concurrent-" + it.eventId) }
                        val first = async { repository.recordEvents(replay) }
                        val second = async { repository.recordEvents(replay.reversed()) }
                        check(first.await() + second.await() == size)
                        check(original.recordEvents(replay) == size)
                    }
                }
                check(repository.getStorageStats() == other.repository.getStorageStats())
                check(repository.getAllAnimeAggregates().toSet() == other.repository.getAllAnimeAggregates().toSet())
            }
        } finally {
            other.tearDown()
        }
    }
}
"""
with tempfile.TemporaryDirectory() as directory:
    tmp = Path(directory)
    (tmp / "OriginalWriter.kt").write_text(writer)
    (tmp / "EventComparisonTest.kt").write_text(test)
    init = tmp / "init.gradle"
    init.write_text("beforeProject { p -> if (p.path == ':app') p.pluginManager.withPlugin('com.android.application') { "
                    f"p.android.sourceSets.test.java.srcDir('{directory}')" + " } }")
    subprocess.run(["./gradlew", "--offline", "--max-workers=2", "--no-parallel", "-PvelocityNative=true",
                    "-PvelocityHost=true", "-I", str(init), ":app:cleanCompileDebugUnitTestKotlin",
                    ":app:testDebugUnitTest", "--tests", "*EventComparisonTest", "--rerun"], check=True)
