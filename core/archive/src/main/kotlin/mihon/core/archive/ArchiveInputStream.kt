package mihon.core.archive

import me.zhanghai.android.libarchive.Archive
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import me.zhanghai.android.libarchive.ArchiveEntry as NativeEntry

/** All access to the native handle (including free/header reads) shares one lock. */
internal class ArchiveInputStream internal constructor(
    private val source: ArchiveSource,
    private val onClose: () -> Unit = {},
) : InputStream() {
    constructor(buffer: Long, size: Long, onClose: () -> Unit = {}) : this(NativeArchiveSource(buffer, size), onClose)

    private val lock = Any()
    private var isClosed = false
    private val oneByte = ByteArray(1)

    override fun read(): Int = synchronized(lock) {
        if (read(oneByte, 0, 1) == -1) -1 else oneByte[0].toInt() and 0xff
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int = synchronized(lock) {
        if (off < 0 || len < 0 || off > b.size - len) throw IndexOutOfBoundsException()
        checkOpen()
        if (len == 0) return@synchronized 0
        // slice has capacity=len and position=0; no native operation can see
        // sentinel bytes outside the caller's requested region.
        val buffer = ByteBuffer.wrap(b, off, len).slice()
        source.read(buffer)
        val count = buffer.position()
        if (count == 0) -1 else count
    }

    override fun close() = synchronized(lock) {
        if (!isClosed) {
            isClosed = true
            try {
                source.close()
            } finally {
                onClose()
            }
        }
    }

    fun getNextEntry(): ArchiveEntry? = synchronized(lock) {
        checkOpen()
        source.nextEntry()
    }

    private fun checkOpen() {
        if (isClosed) throw IOException("Archive stream is closed")
    }
}

/** Narrow seam permits contract/lifetime tests without loading Android JNI. */
internal interface ArchiveSource {
    fun read(buffer: ByteBuffer)
    fun nextEntry(): ArchiveEntry?
    fun close()
}

private class NativeArchiveSource(buffer: Long, size: Long) : ArchiveSource {
    private val archive = Archive.readNew()
    init {
        try {
            Archive.setCharset(archive, Charsets.UTF_8.name().toByteArray())
            Archive.readSupportFilterAll(archive)
            Archive.readSupportFormatAll(archive)
            Archive.readOpenMemoryUnsafe(archive, buffer, size)
        } catch (e: Exception) {
            Archive.readFree(archive)
            throw e
        }
    }

    override fun read(buffer: ByteBuffer) = Archive.readData(archive, buffer)
    override fun close() = Archive.readFree(archive)
    override fun nextEntry(): ArchiveEntry? {
        val entry = Archive.readNextHeader(archive).takeUnless { it == 0L } ?: return null
        val name = NativeEntry.pathnameUtf8(entry) ?: NativeEntry.pathname(entry)?.decodeToString() ?: return null
        return ArchiveEntry(name, NativeEntry.filetype(entry) == NativeEntry.AE_IFREG)
    }
}
