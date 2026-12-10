package tachiyomi.domain.viewingintelligence

import java.time.LocalDate
import java.time.ZoneId

/** Inclusive local calendar dates converted to a half-open UTC interval. */
data class ViewingDateRange(val startUtcMs: Long, val endExclusiveUtcMs: Long) {
    init {
        require(startUtcMs < endExclusiveUtcMs)
    }

    fun contains(timestampUtcMs: Long): Boolean =
        timestampUtcMs >= startUtcMs && timestampUtcMs < endExclusiveUtcMs

    fun intersectionDuration(startUtcMs: Long, endUtcMs: Long): Long =
        (minOf(endUtcMs, endExclusiveUtcMs) - maxOf(startUtcMs, this.startUtcMs)).coerceAtLeast(0L)

    companion object {
        fun fromLocalDates(start: LocalDate, endInclusive: LocalDate, zone: ZoneId): ViewingDateRange {
            require(!endInclusive.isBefore(start))
            return ViewingDateRange(
                start.atStartOfDay(zone).toInstant().toEpochMilli(),
                endInclusive.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            )
        }
    }
}
