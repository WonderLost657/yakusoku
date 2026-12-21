package eu.kanade.presentation.more.stats.data

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

sealed interface StatsData {

    enum class BreakdownKind {
        COMPLETED,
        IN_PROGRESS,
        NOT_STARTED,
    }

    @Immutable
    data class BreakdownBucket(
        val label: String,
        val count: Int,
        val fraction: Float,
        val kind: BreakdownKind,
    ) : StatsData

    @Immutable
    data class GenreStat(
        val name: String,
        val count: Int,
        val fraction: Float,
    ) : StatsData

    @Immutable
    data class MangaOverview(
        val libraryMangaCount: Int,
        val completedMangaCount: Int,
        val totalReadDuration: Long,
        val formattedReadDuration: String = "",
        val completionPercent: Int = 0,
        val completionFraction: Float = 0f,
    ) : StatsData

    @Immutable
    data class AnimeOverview(
        val libraryAnimeCount: Int,
        val completedAnimeCount: Int,
        val totalSeenDuration: Long,
        val formattedWatchDuration: String = "",
        val completionPercent: Int = 0,
        val completionFraction: Float = 0f,
    ) : StatsData

    @Immutable
    data class MangaTitles(
        val globalUpdateItemCount: Int,
        val startedMangaCount: Int,
        val localMangaCount: Int,
    ) : StatsData

    @Immutable
    data class AnimeTitles(
        val globalUpdateItemCount: Int,
        val startedAnimeCount: Int,
        val localAnimeCount: Int,
    ) : StatsData

    @Immutable
    data class Chapters(
        val totalChapterCount: Int,
        val readChapterCount: Int,
        val downloadCount: Int,
        val formattedReadCount: String = readChapterCount.toString(),
        val formattedTotalCount: String = totalChapterCount.toString(),
    ) : StatsData

    @Immutable
    data class Episodes(
        val totalEpisodeCount: Int,
        val readEpisodeCount: Int,
        val downloadCount: Int,
        val formattedSeenCount: String = readEpisodeCount.toString(),
        val formattedTotalCount: String = totalEpisodeCount.toString(),
    ) : StatsData

    @Immutable
    data class Trackers(
        val trackedTitleCount: Int,
        val meanScore: Double,
        val trackerCount: Int,
        val formattedMeanScore: String = "—",
        val trackerNames: ImmutableList<String> = persistentListOf(),
    ) : StatsData
}
