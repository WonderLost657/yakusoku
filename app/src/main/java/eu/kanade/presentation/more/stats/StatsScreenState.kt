package eu.kanade.presentation.more.stats

import androidx.compose.runtime.Immutable
import eu.kanade.presentation.more.stats.data.StatsData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

sealed interface StatsScreenState {
    @Immutable
    data object Loading : StatsScreenState

    @Immutable
    data class SuccessManga(
        val overview: StatsData.MangaOverview,
        val titles: StatsData.MangaTitles,
        val chapters: StatsData.Chapters,
        val trackers: StatsData.Trackers,
        val breakdown: ImmutableList<StatsData.BreakdownBucket> = persistentListOf(),
        val topGenres: ImmutableList<StatsData.GenreStat> = persistentListOf(),
    ) : StatsScreenState {
        val isEmpty: Boolean get() = overview.libraryMangaCount == 0
    }

    @Immutable
    data class SuccessAnime(
        val overview: StatsData.AnimeOverview,
        val titles: StatsData.AnimeTitles,
        val episodes: StatsData.Episodes,
        val trackers: StatsData.Trackers,
        val breakdown: ImmutableList<StatsData.BreakdownBucket> = persistentListOf(),
        val topGenres: ImmutableList<StatsData.GenreStat> = persistentListOf(),
    ) : StatsScreenState {
        val isEmpty: Boolean get() = overview.libraryAnimeCount == 0
    }
}
