package mihon.core.archive

import java.io.Closeable
import java.io.IOException

/** Keep the mapped bytes alive until the owner AND every native stream release them. */
internal class ArchiveMemory(private val unmap: () -> Unit) : Closeable {
    private var closed = false
    private var streams = 0
    private var unmapped = false

    @Synchronized
    fun acquire(): Closeable {
        if (closed) throw IOException("Archive reader is closed")
        streams++
        return object : Closeable {
            private var released = false

            @Synchronized
            override fun close() {
                if (!released) {
                    released = true
                    releaseStream()
                }
            }
        }
    }

    @Synchronized
    private fun releaseStream() {
        streams--
        unmapIfUnused()
    }

    @Synchronized
    override fun close() {
        closed = true
        unmapIfUnused()
    }

    private fun unmapIfUnused() {
        if (closed && streams == 0 && !unmapped) {
            unmapped = true
            unmap()
        }
    }
}
