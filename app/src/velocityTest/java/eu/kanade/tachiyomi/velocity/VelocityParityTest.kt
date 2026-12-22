package eu.kanade.tachiyomi.velocity

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tachiyomi.domain.contentsense.model.FeaturePresenceState
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import kotlin.random.Random
import kotlin.system.measureNanoTime

class VelocityParityTest {
    private val genres = SemanticFeatureExtractor {
        0
    }.extractFromStructuredGenres(listOf("Action", "Drama"), "fixture")

    @Test fun parityAndBoundary() = runBlocking(Dispatchers.Default) {
        val cold = measureNanoTime {
            System.loadLibrary("yakusoku_core")
            assertEquals(0x0101_0001_0001_0001L, VelocityJni.capabilities())
        }
        println("velocity load+capabilities ns=$cold")
        val input = pack(emptyList())
        val output = ByteArray(HEADER)
        assertEquals(-2, VelocityJni.execute(null, output))
        assertEquals(-2, VelocityJni.execute(input, null))
        assertEquals(-2, VelocityJni.execute(input, input))
        assertEquals(-3, VelocityJni.execute(ByteArray(HEADER + INPUT * 5000 + 1), output))
        assertEquals(-2, VelocityJni.execute(input.copyOf(HEADER - 1), output))
        assertEquals(-1, VelocityJni.execute(input.clone().apply { this[4] = 2 }, output))
        assertEquals(-2, VelocityJni.execute(input.clone().apply { this[12] = 1 }, output))
        assertTrue(output.all { it == 0.toByte() })
        val pair = checkNotNull(VelocityParityTest::class.java.getResourceAsStream("/pair.txt")).bufferedReader().use {
            it.readText()
        }
            .trim().split(" ").map(String::toDouble)
        val rows = listOf(linkedMapOf("本" to pair[0], "🎬" to pair[1]))
        val dst = ByteArray(HEADER + OUTPUT)
        assertEquals(dst.size, VelocityJni.execute(pack(rows), dst))
        assertEquals(pair.drop(2).map(Double::toFloat), unpack(rows, dst)!!.single().values.toList())
        for (bad in listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0)) {
            val corrupt = pack(rows)
            bad.toBits().toLittleEndian(corrupt, HEADER + 4)
            assertEquals(-2, VelocityJni.execute(corrupt, dst))
        }
        val random = Random(108)
        val batch = List(5000) {
            List(random.nextInt(25)) {
                genres.random(random).copy(
                    featureId = listOf("genre.action", "İ", "本", "🎬", "é", "é").random(random),
                    relevance = random.nextFloat(),
                    confidence = random.nextFloat(),
                    presenceState = FeaturePresenceState.entries.random(random),
                )
            }
        }
        assertEquals(Status.MATCH, compareVectors(batch, nativeSession) { true }.second)
        for (n in listOf(0, 1, 100, 240, 1000, 5000)) {
            val sample = List(n) { genres }
            assertEquals(Status.MATCH, compareVectors(sample, nativeSession) { true }.second)
            if (System.getenv("VELOCITY_BENCH") == "1" || System.getProperty("java.vm.name") == "Dalvik") {
                measure(sample)
            }
        }
    }

    private fun Long.toLittleEndian(bytes: ByteArray, offset: Int) {
        java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).putLong(offset, this)
    }

    private suspend fun measure(batch: Observations) {
        val rows = prepare(batch)
        val src = pack(rows)
        val dst = ByteArray(HEADER + OUTPUT * rows.size)
        val expected = checkNotNull(reference.normalize(batch) {})
        val empty = pack(emptyList())
        val reply = ByteArray(HEADER)
        val times = linkedMapOf<String, MutableList<Long>>()
        repeat(50) { index ->
            suspend fun probe(name: String, block: suspend () -> Any) {
                val start = System.nanoTime()
                val result = block()
                val elapsed = System.nanoTime() - start
                if (index >= 10) times.getOrPut(name) { mutableListOf() }.add(elapsed)
                when (name) {
                    "kotlin", "unpack", "total" -> check(result == expected)
                    "bridge" -> check(result == HEADER)
                    "jni" -> check(result == dst.size)
                    "shadow" -> check(result == Status.MATCH)
                }
            }
            probe("kotlin") { reference.normalize(batch) {}!! }
            probe("prepare") { prepare(batch) }
            probe("pack") { pack(rows) }
            probe("bridge") { VelocityJni.execute(empty, reply) }
            probe("jni") { VelocityJni.execute(src, dst) }
            probe("unpack") { unpack(rows, dst)!! }
            probe("total") {
                val prepared = prepare(batch)
                val bytes = ByteArray(HEADER + OUTPUT * prepared.size)
                check(VelocityJni.execute(pack(prepared), bytes) == bytes.size)
                unpack(prepared, bytes)!!
            }
            probe("shadow") { compareVectors(batch, nativeSession) { true }.second }
        }
        for ((name, samples) in times) {
            samples.sort()
            println("velocity ${batch.size} $name ns median=${(samples[19] + samples[20]) / 2} p95=${samples[37]}")
        }
    }
}
