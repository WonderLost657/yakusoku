package eu.kanade.tachiyomi.velocity

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class VelocityFallbackTest {
    private val batch = listOf(SemanticFeatureExtractor().extractFromStructuredGenres(listOf("Action"), "test"))
    private val supported = 0x0101_0001_0001_0001L

    @Test fun fallbackIsLocalAndInitializationIsCached() = runBlocking {
        val expected = compareVectors(batch) { true }
        assertEquals(Status.DISABLED, expected.second)
        assertEquals(1f, expected.first.single().values.single())
        suspend fun verify(status: Status, load: () -> Long) {
            var attempts = 0
            val session = NativeSession({
                attempts++
                load()
            }) { _, _ -> error("Unexpected invocation") }
            repeat(2) { assertEquals(expected.first to status, compareVectors(batch, session) { true }) }
            assertEquals(1, attempts)
        }
        verify(Status.MISSING) { throw UnsatisfiedLinkError() }
        verify(Status.FAILED) { throw SecurityException() }
        verify(Status.INCOMPATIBLE) { supported xor 1 }
        verify(Status.INCOMPATIBLE) { 0x0101_0000_0001_0001L }
        val rejected = NativeSession({ supported }) { _, _ -> null }
        assertEquals(expected.first to Status.REJECTED, compareVectors(batch, rejected) { true })
        val wrong = NativeSession({ supported }) { _, _ -> emptyList() }
        assertEquals(expected.first to Status.MISMATCH, compareVectors(batch, wrong) { true })
        var calls = 0
        val corrupt = NativeSession({ supported }) { _, _ ->
            calls++
            throw NativeFailure(Status.INVALID_OUTPUT)
        }
        repeat(2) { assertEquals(expected.first to Status.INVALID_OUTPUT, compareVectors(batch, corrupt) { true }) }
        assertEquals(1, calls)
        assertNull(unpack(prepare(batch), ByteArray(HEADER + OUTPUT)))
        assertEquals(Status.DISABLED, compareVectors(List(5001) { emptyList() }, wrong) { true }.second)
    }

    @Test fun staleOwnerAndCancellationDiscardResults() = runBlocking {
        var generation = 1
        val stale = NativeSession({ supported }) { _, _ ->
            generation++
            null
        }
        try {
            compareVectors(batch, stale) { generation == 1 }
            fail("Stale owner received output")
        } catch (_: CancellationException) {
            assertEquals(2, generation)
        }
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val slow = NativeSession({ supported }) { _, _ ->
            entered.complete(Unit)
            check(release.await(10, TimeUnit.SECONDS))
            null
        }
        val job = launch {
            compareVectors(batch, slow) { true }
            fail("Cancelled result delivered")
        }
        entered.await()
        assertEquals(Status.BUSY, compareVectors(batch, slow) { true }.second)
        job.cancel()
        release.countDown()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }
}
