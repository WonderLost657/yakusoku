package tachiyomi.domain.ytie.model

data class SourceQualityStat(
    val sourceId: Long,
    val peakResolutionP: Int? = null,
    val lowBufferRatio: Float = 1f,
    val errorFreeRatio: Float = 1f,
    val sessionCount: Long = 0L,
)
