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
            true
        }.getOrElse {
            deleteQuietly(tempFile)
            false
        }
    }

    fun load(): TrackerTasteSnapshot? = synchronized(lock) {
        val file = snapshotFile
        if (!file.exists()) return null
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrElse { return null }
        return runCatching { json.decodeFromString<TrackerTasteSnapshot>(raw) }.getOrNull()
    }

    fun clear() = synchronized(lock) {
        deleteQuietly(tempFile)
        deleteQuietly(snapshotFile)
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
