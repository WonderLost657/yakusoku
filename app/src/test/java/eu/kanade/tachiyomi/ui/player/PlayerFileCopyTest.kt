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

package eu.kanade.tachiyomi.ui.player

import com.hippo.unifile.UniFile
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

class PlayerFileCopyTest {

    @Test
    fun `copyUniFileContents closes both streams when the copy fails`() {
        val input = TrackingInputStream(byteArrayOf(1, 2, 3))
        val output = FailingOutputStream()
        val source = mockk<UniFile> { every { openInputStream() } returns input }
        val target = mockk<UniFile> { every { openOutputStream() } returns output }

        assertThrows(IOException::class.java) {
            copyUniFileContents(source, target)
        }

        assertTrue(input.closed)
        assertTrue(output.closed)
    }

    @Test
    fun `copyUniFileContents closes the source stream when opening the target fails`() {
        val input = TrackingInputStream(byteArrayOf(1, 2, 3))
        val source = mockk<UniFile> { every { openInputStream() } returns input }
        val target = mockk<UniFile> {
            every { openOutputStream() } throws IOException("unavailable")
        }

        assertThrows(IOException::class.java) {
            copyUniFileContents(source, target)
        }

        assertTrue(input.closed)
    }

    @Test
    fun `copyUniFileContents copies bytes and closes streams on success`() {
        val input = TrackingInputStream(byteArrayOf(4, 5, 6))
        val output = TrackingOutputStream()
        val source = mockk<UniFile> { every { openInputStream() } returns input }
        val target = mockk<UniFile> { every { openOutputStream() } returns output }

        copyUniFileContents(source, target)

        assertEquals(listOf<Byte>(4, 5, 6), output.toByteArray().toList())
        assertTrue(input.closed)
        assertTrue(output.closed)
    }

    private class TrackingInputStream(bytes: ByteArray) : ByteArrayInputStream(bytes) {
        var closed = false
            private set

        override fun close() {
            closed = true
            super.close()
        }
    }

    private open class TrackingOutputStream : ByteArrayOutputStream() {
        var closed = false
            private set

        override fun close() {
            closed = true
            super.close()
        }
    }

    private class FailingOutputStream : TrackingOutputStream() {
        override fun write(b: Int) {
            throw IOException("copy failed")
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            throw IOException("copy failed")
        }
    }
}
