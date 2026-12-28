package eu.kanade.tachiyomi.data.ytie.tracker

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic, app-private local JSON store for normalized connected-tracker taste snapshots.
 * Data never leaves the device.
 */
class TrackerTasteSnapshotStore(
    private val baseDir: File,
    private val json: Json = defaultJson,
) {
    constructor(context: Context, json: Json = defaultJson) : this(context.filesDir, json)

    private val lock = Any()
    private val dir: File get() = File(baseDir, DIR_NAME)
    private val snapshotFile: File get() = File(dir, FILE_NAME)
    private val tempFile: File get() = File(dir, "$FILE_NAME.tmp")

    private var cachedLoaded: Boolean = false
    private var cachedExists: Boolean = false
    private var cachedSnapshot: TrackerTasteSnapshot? = null
    private var cachedLastModified: Long = 0L
    private var cachedLength: Long = 0L

    fun save(snapshot: TrackerTasteSnapshot): Boolean = synchronized(lock) {
        val encoded = runCatching { json.encodeToString(snapshot) }.getOrElse { return false }
        return runCatching {
            val targetDir = dir
            if (!targetDir.exists() && !targetDir.mkdirs()) return@runCatching false
            val tmp = tempFile
            tmp.outputStream().use { out ->
                out.write(encoded.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            val target = snapshotFile
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                deleteQuietly(tmp)
            }
            val exists = target.exists()
            updateCacheLocked(
                exists = exists,
                lastModified = if (exists) target.lastModified() else 0L,
                length = if (exists) target.length() else 0L,
                snapshot = snapshot,
            )
            true
        }.getOrElse {
            deleteQuietly(tempFile)
            invalidateMemoryCacheLocked()
            false
        }
    }

    fun load(): TrackerTasteSnapshot? = synchronized(lock) {
        val file = snapshotFile
        val exists = file.exists()
        val lastModified = if (exists) file.lastModified() else 0L
        val length = if (exists) file.length() else 0L
        if (cachedLoaded &&
            cachedExists == exists &&
            cachedLastModified == lastModified &&
            cachedLength == length
        ) {
            return cachedSnapshot
        }
        if (!exists) {
            updateCacheLocked(exists = false, lastModified = 0L, length = 0L, snapshot = null)
            return null
        }
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrElse { return null }
        val decoded = runCatching { json.decodeFromString<TrackerTasteSnapshot>(raw) }.getOrNull()
        updateCacheLocked(
            exists = true,
            lastModified = lastModified,
            length = length,
            snapshot = decoded,
        )
        return decoded
    }

    fun clear() = synchronized(lock) {
        deleteQuietly(tempFile)
        deleteQuietly(snapshotFile)
        updateCacheLocked(exists = false, lastModified = 0L, length = 0L, snapshot = null)
    }

    fun invalidateMemoryCache() = synchronized(lock) {
        invalidateMemoryCacheLocked()
    }

    private fun updateCacheLocked(
        exists: Boolean,
        lastModified: Long,
        length: Long,
        snapshot: TrackerTasteSnapshot?,
    ) {
        cachedLoaded = true
        cachedExists = exists
        cachedLastModified = lastModified
        cachedLength = length
        cachedSnapshot = snapshot
    }

    private fun invalidateMemoryCacheLocked() {
        cachedLoaded = false
        cachedExists = false
        cachedLastModified = 0L
        cachedLength = 0L
        cachedSnapshot = null
    }

    fun removeTracker(trackerId: Long): TrackerTasteSnapshot? = synchronized(lock) {
        val current = load() ?: return null
        val updated = current.copy(
            connectedTrackerIds = current.connectedTrackerIds.filterNot { it == trackerId },
            animeEntries = current.animeEntries.filterNot { it.trackerId == trackerId },
            mangaEntries = current.mangaEntries.filterNot { it.trackerId == trackerId },
        )
        save(updated)
        return updated
    }

    private fun deleteQuietly(file: File) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    companion object {
        const val DIR_NAME: String = "ytie"
        const val FILE_NAME: String = "tracker_taste_snapshot.json"

        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
    }
}
