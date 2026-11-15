package eu.kanade.tachiyomi.data.sync

/**
 * SQLDelight/backup modification fields historically use epoch seconds; some
 * restored rows use milliseconds. Normalize only at the sync boundary so old
 * backups and database readers retain their existing representation.
 */
internal object SyncTimestamp {
    fun epochMillis(value: Long): Long = when {
        value <= 0L -> 0L
        value < 100_000_000_000L -> value * 1_000L
        else -> value
    }

    // Seconds-granularity triggers may update during the same second as a sync.
    // Re-send that boundary second rather than silently skipping a local edit.
    fun modifiedSince(value: Long, cursorMillis: Long): Boolean =
        epochMillis(value) >= (epochMillis(cursorMillis) / 1_000L) * 1_000L
}
