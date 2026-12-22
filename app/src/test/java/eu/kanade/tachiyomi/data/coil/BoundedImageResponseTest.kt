package eu.kanade.tachiyomi.data.coil

import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BoundedImageResponseTest {
    private fun response(
        body: ResponseBody,
    ) = Response.Builder().request(Request.Builder().url("https://example.invalid/cover").build())
        .protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body).build()

    @Test fun normalStreamIsIntactAndKnownOversizeIsRejected() {
        val value = response("image".toResponseBody()).boundedImageResponse(5)
        assertEquals("image", value.body.string())
        assertThrows(IOException::class.java) { response("oversized".toResponseBody()).boundedImageResponse(5) }
    }

    @Test fun unknownLengthCannotBypassLimitAndClosePropagates() {
        var closed = false
        val source = object : okio.ForwardingSource(Buffer().writeUtf8("123456")) {
            override fun close() {
                closed = true
                super.close()
            }
        }.buffer()
        val body = object : ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = -1L
            override fun source(): BufferedSource = source
        }
        val bounded = response(body).boundedImageResponse(5)
        assertThrows(IOException::class.java) { bounded.body.string() }
        assertTrue(closed)
    }

    @Test fun cancellationCleanupClosesUnderlyingBody() {
        var closed = false
        val source = object : okio.ForwardingSource(Buffer().writeUtf8("image")) {
            override fun close() {
                closed = true
                super.close()
            }
        }.buffer()
        val body = object : ResponseBody() {
            override fun contentType() = null
            override fun contentLength() = -1L
            override fun source(): BufferedSource = source
        }
        response(body).boundedImageResponse().close()
        assertTrue(closed)
    }
}
