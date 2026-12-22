package mihon.core.archive

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ArchiveInputStreamTest {
    private class Fake : ArchiveSource {
        var remaining = 3
        var closes = 0
        override fun read(buffer: ByteBuffer) {
            repeat(minOf(buffer.remaining(), remaining)) {
                buffer.put(42)
                remaining--
            }
        }
        override fun nextEntry() = ArchiveEntry("fixture", true)
        override fun close() {
            closes++
        }
    }

    @Test fun sliceSentinelsEofAndZeroLength() {
        val source = Fake()
        val stream = ArchiveInputStream(source)
        val bytes = ByteArray(7) { 9 }
        assertEquals(2, stream.read(bytes, 3, 2))
        assertArrayEquals(byteArrayOf(9, 9, 9, 42, 42, 9, 9), bytes)
        assertEquals(0, stream.read(bytes, 0, 0))
        assertEquals(42, stream.read())
        assertEquals(-1, stream.read(bytes))
        stream.close()
        stream.close()
        assertEquals(1, source.closes)
        assertThrows(IOException::class.java) { stream.read() }
        assertThrows(IOException::class.java) { stream.getNextEntry() }
        assertThrows(IndexOutOfBoundsException::class.java) { stream.read(bytes, 6, 2) }
    }

    @Test fun closeWaitsForActiveReadAndThenHeadersAreRejected() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val freed = CountDownLatch(1)
        val stream = ArchiveInputStream(object : ArchiveSource {
            override fun read(
                buffer: ByteBuffer,
            ) {
                entered.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                buffer.put(1)
            }
            override fun nextEntry(): ArchiveEntry? = null
            override fun close() {
                freed.countDown()
            }
        })
        val executor = Executors.newFixedThreadPool(2)
        try {
            val read = executor.submit<Int> { stream.read() }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val close = executor.submit { stream.close() }
            assertFalse(freed.await(50, TimeUnit.MILLISECONDS))
            release.countDown()
            assertEquals(1, read.get(5, TimeUnit.SECONDS).toInt())
            close.get(5, TimeUnit.SECONDS)
            assertEquals(0L, freed.count)
            assertThrows(IOException::class.java) { stream.getNextEntry() }
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    @Test fun headerAccessAlsoHoldsTheNativeLifetimeLock() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val freed = CountDownLatch(1)
        val stream = ArchiveInputStream(object : ArchiveSource {
            override fun read(buffer: ByteBuffer) = Unit
            override fun nextEntry(): ArchiveEntry {
                entered.countDown()
                check(release.await(5, TimeUnit.SECONDS))
                return ArchiveEntry("fixture", true)
            }
            override fun close() {
                freed.countDown()
            }
        })
        val executor = Executors.newFixedThreadPool(2)
        try {
            val header = executor.submit<ArchiveEntry?> { stream.getNextEntry() }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val close = executor.submit { stream.close() }
            assertFalse(freed.await(50, TimeUnit.MILLISECONDS))
            release.countDown()
            assertEquals("fixture", header.get(5, TimeUnit.SECONDS)?.name)
            close.get(5, TimeUnit.SECONDS)
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }
}
