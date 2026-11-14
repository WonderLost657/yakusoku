package eu.kanade.presentation.entries.anime.components

import java.util.Locale
import java.util.concurrent.TimeUnit

/** Read-only presentation of the legacy episode fields, both stored in milliseconds. */
internal data class EpisodeProgressPresentation(
    val progressFraction: Float?,
    val remainingMs: Long?,
) {
    // Floor whole minutes, matching the card's existing rounding; retain a label below one minute.
    val remainingLabel: String?
        get() = remainingMs?.let {
            val remainingSeconds = TimeUnit.MILLISECONDS.toSeconds(it)
            val remainingMinutes = TimeUnit.SECONDS.toMinutes(remainingSeconds)
            if (remainingMinutes == 0L) "<1m left" else "${remainingMinutes}m left"
        }
}

internal fun episodeProgressPresentation(positionMs: Long, durationMs: Long, seen: Boolean): EpisodeProgressPresentation {
    if (seen) return EpisodeProgressPresentation(1f, null)
    // Never guess units or repair persisted records here. Unknown/sentinel durations have no badge.
    if (durationMs <= 0L || durationMs == Long.MAX_VALUE || positionMs <= 0L || positionMs == Long.MAX_VALUE) {
        return EpisodeProgressPresentation(null, null)
    }
    val fraction = (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0).toFloat()
    return EpisodeProgressPresentation(fraction, (durationMs - positionMs).takeIf { it > 0L })
}

internal fun formatEpisodeTime(milliseconds: Long): String {
    val seconds = TimeUnit.MILLISECONDS.toSeconds(milliseconds.coerceAtLeast(0L))
    return if (seconds >= 3600L) {
        String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / 60L, seconds % 60L)
    }
}
