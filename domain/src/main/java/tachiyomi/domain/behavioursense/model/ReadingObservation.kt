package tachiyomi.domain.behavioursense.model

import kotlinx.serialization.Serializable
import tachiyomi.domain.entries.manga.model.Manga
import java.security.MessageDigest
import java.util.UUID

// The profile database owns this namespace. Never persist an extension URL.
fun Manga.readingKey(): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
    return "manga:$source:$id:" + digest.joinToString("") { "%02x".format(it) }
}

enum class ReadingKind { VISIBLE, ENGAGED, IMPRESSION, SELECTION, DETAILS, LIBRARY_ADD }

@Serializable
data class ReadingObservation(
    val work: String,
    val source: Long,
    val session: String,
    val kind: ReadingKind,
    val time: Long,
    val chapter: Long? = null,
    val context: String = "",
    val features: List<String> = emptyList(),
    val position: Int = 0,
    val algorithm: String = "",
    val revision: Long = 0,
) {
    val key get() = "$session:$work:$chapter:$kind:$context"
}

// Owned by ReaderViewModel across configuration changes. Monotonic time only.
class ReadingSession {
    private var id = UUID.randomUUID().toString()
    private var last = -1L
    private var chapterId: Long? = null
    private var firstPage = -1
    private var engaged = false

    fun observe(chapter: Long, page: Int, now: Long, input: Long): Pair<String, ReadingKind>? {
        if (last >= 0 && now - last >= 300_000L) {
            if (input <= last || now - input !in 0..10_000L) return null
            id = UUID.randomUUID().toString()
            chapterId = null
        }
        if (chapter != chapterId) {
            chapterId = chapter
            firstPage = page
            engaged = false
            last = now
            return id to ReadingKind.VISIBLE
        }
        if (engaged && input > last) last = input
        if (engaged || page == firstPage || input <= last || now - input !in 0..10_000L) return null
        engaged = true
        last = now
        return id to ReadingKind.ENGAGED
    }
}
