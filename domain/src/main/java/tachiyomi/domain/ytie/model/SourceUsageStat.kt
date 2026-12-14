package tachiyomi.domain.ytie.model

data class SourceUsageStat(
    val sourceId: Long,
    val sessionCount: Long,
    val lastLoadedUtcMs: Long,
)
