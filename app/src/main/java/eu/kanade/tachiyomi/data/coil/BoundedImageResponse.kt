package eu.kanade.tachiyomi.data.coil

import okhttp3.Response
import okhttp3.ResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.buffer
import java.io.IOException

internal const val MAX_IMAGE_RESPONSE_BYTES = 20L * 1024 * 1024

/** Bound both declared and chunked responses without peeking/duplicating the body. */
internal fun Response.boundedImageResponse(limit: Long = MAX_IMAGE_RESPONSE_BYTES): Response {
    require(limit >= 0L)
    val original = body
    if (original.contentLength() > limit) {
        close()
        throw IOException("Image response exceeds size limit")
    }
    val bounded = object : ForwardingSource(original.source()) {
        private var total = 0L
        override fun read(sink: Buffer, byteCount: Long): Long {
            val read = super.read(sink, minOf(byteCount, limit - total + 1))
            if (read > 0) total += read
            if (total > limit) {
                close()
                throw IOException("Image response exceeds size limit")
            }
            return read
        }
    }.buffer()
    return newBuilder().body(object : ResponseBody() {
        override fun contentType() = original.contentType()
        override fun contentLength() = original.contentLength()
        override fun source(): BufferedSource = bounded
    }).build()
}
