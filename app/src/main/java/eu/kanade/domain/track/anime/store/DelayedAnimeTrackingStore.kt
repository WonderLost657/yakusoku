package eu.kanade.domain.track.anime.store

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

class DelayedAnimeTrackingStore(
    context: Context,
    private val preferences: SharedPreferences = context.getSharedPreferences("tracking_queue", Context.MODE_PRIVATE),
) {

    fun addAnime(
        trackId: Long,
        lastEpisodeSeen: Double,
        animeId: Long = 0L,
        mediaId: Long = 0L,
        operation: String = OPERATION_PLAYBACK_PROGRESS,
        accountId: String = "",
    ) {
        if (trackId <= 0 ||
            mediaId < 0 ||
            lastEpisodeSeen <= 0.0 ||
            lastEpisodeSeen.isNaN() ||
            lastEpisodeSeen.isInfinite()
        ) {
            return
        }
        val existing = getAnimeItem(trackId)
        val previousProgress = existing?.lastEpisodeSeen ?: preferences.getFloat(trackId.toString(), 0f)
        if (lastEpisodeSeen.toFloat() > previousProgress) {
            logcat(LogPriority.DEBUG) { "Queuing track item: $trackId, last episode seen: $lastEpisodeSeen" }
            val item = DelayedAnimeTrackingItem(
                trackId = trackId,
                lastEpisodeSeen = lastEpisodeSeen.toFloat(),
                animeId = if (animeId > 0) animeId else existing?.animeId ?: 0L,
                mediaId = if (mediaId > 0) mediaId else existing?.mediaId ?: 0L,
                operation = operation,
                enqueueTime = System.currentTimeMillis(),
                retryCount = existing?.retryCount ?: 0,
                accountId = if (accountId.isNotBlank()) accountId else existing?.accountId ?: "",
            )
            preferences.edit(commit = true) {
                putString(trackId.toString(), json.encodeToString(item))
            }
        }
    }

    fun addItem(item: DelayedAnimeTrackingItem) {
        addAnime(
            trackId = item.trackId,
            lastEpisodeSeen = item.lastEpisodeSeen.toDouble(),
            animeId = item.animeId,
            mediaId = item.mediaId,
            operation = item.operation,
            accountId = item.accountId,
        )
    }

    fun getAnimeItem(trackId: Long): DelayedAnimeTrackingItem? {
        val raw = preferences.all[trackId.toString()] ?: return null
        return parseItem(trackId, raw)
    }

    fun removeAnimeItem(trackId: Long) {
        preferences.edit(commit = true) {
            remove(trackId.toString())
        }
    }

    fun getAnimeItems(): List<DelayedAnimeTrackingItem> {
        return preferences.all.mapNotNull { (key, value) ->
            val trackId = key.toLongOrNull() ?: return@mapNotNull null
            parseItem(trackId, value)
        }
    }

    fun updateRetry(trackId: Long, retryCount: Int) {
        val existing = getAnimeItem(trackId) ?: return
        val updated = existing.copy(retryCount = retryCount)
        preferences.edit(commit = true) {
            putString(trackId.toString(), json.encodeToString(updated))
        }
    }

    private fun parseItem(trackId: Long, raw: Any?): DelayedAnimeTrackingItem? {
        return when (raw) {
            is String -> {
                try {
                    json.decodeFromString<DelayedAnimeTrackingItem>(raw)
                } catch (_: Exception) {
                    val progress = raw.toFloatOrNull() ?: return null
                    DelayedAnimeTrackingItem(trackId = trackId, lastEpisodeSeen = progress)
                }
            }
            is Number -> {
                DelayedAnimeTrackingItem(trackId = trackId, lastEpisodeSeen = raw.toFloat())
            }
            else -> null
        }
    }

    companion object {
        const val OPERATION_PLAYBACK_PROGRESS = "PLAYBACK_PROGRESS"
        private val json = Json { ignoreUnknownKeys = true }
    }

    @Serializable
    data class DelayedAnimeTrackingItem(
        val trackId: Long,
        val lastEpisodeSeen: Float,
        val animeId: Long = 0L,
        val mediaId: Long = 0L,
        val operation: String = OPERATION_PLAYBACK_PROGRESS,
        val enqueueTime: Long = 0L,
        val retryCount: Int = 0,
        val accountId: String = "",
    )
}
