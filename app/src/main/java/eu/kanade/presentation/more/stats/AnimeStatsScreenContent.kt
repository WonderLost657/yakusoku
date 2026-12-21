package eu.kanade.presentation.more.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.stats.components.StatsActionRow
import eu.kanade.presentation.more.stats.components.StatsBentoGrid
import eu.kanade.presentation.more.stats.components.StatsBreakdownCard
import eu.kanade.presentation.more.stats.components.StatsEmptyStateCard
import eu.kanade.presentation.more.stats.components.StatsHeroCard
import eu.kanade.presentation.more.stats.components.StatsKpiItem
import eu.kanade.presentation.more.stats.components.StatsSubMetric
import eu.kanade.presentation.more.stats.components.StatsTopGenresCard
import eu.kanade.presentation.more.stats.components.StatsTrackingCard

@Composable
fun AnimeStatsScreenContent(
    state: StatsScreenState.SuccessAnime,
    paddingValues: PaddingValues,
    onOpenDetailedAnalytics: (() -> Unit)? = null,
) {
    val statListState = rememberLazyListState()

    LazyColumn(
        state = statListState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = paddingValues,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (state.isEmpty) {
            item(key = "anime_empty", contentType = "empty") {
                StatsEmptyStateCard(
                    title = "No anime stats yet",
                    message = "Add anime to your library and watch episodes to see watch time, completion progress, top genres, and tracking insights here.",
                    icon = Icons.Outlined.LiveTv,
                )
            }
            if (onOpenDetailedAnalytics != null) {
                item(key = "anime_detailed_analytics", contentType = "action") {
                    StatsActionRow(
                        title = "Detailed viewing analytics",
                        subtitle = "Session cadence, playback habits, and exports",
                        onClick = onOpenDetailedAnalytics,
                    )
                }
            }
            return@LazyColumn
        }

        item(key = "anime_hero", contentType = "hero") {
            StatsHeroCard(
                eyebrow = "Anime · Watch Time",
                headlineValue = state.overview.formattedWatchDuration,
                headlineCaption = "Total watched across your library",
                subMetrics = listOf(
                    StatsSubMetric(
                        value = state.episodes.formattedSeenCount,
                        label = "Episodes",
                    ),
                    StatsSubMetric(
                        value = state.overview.libraryAnimeCount.toString(),
                        label = "In Library",
                    ),
                    StatsSubMetric(
                        value = "${state.overview.completionPercent}%",
                        label = "Completion",
                    ),
                ),
            )
        }

        item(key = "anime_bento", contentType = "kpi_grid") {
            StatsBentoGrid(
                items = listOf(
                    StatsKpiItem(
                        icon = Icons.Outlined.CollectionsBookmark,
                        value = state.overview.libraryAnimeCount.toString(),
                        label = "In Library",
                    ),
                    StatsKpiItem(
                        icon = Icons.Outlined.CheckCircle,
                        value = state.overview.completedAnimeCount.toString(),
                        label = "Completed",
                    ),
                    StatsKpiItem(
                        icon = Icons.Outlined.DownloadDone,
                        value = state.episodes.downloadCount.toString(),
                        label = "Downloaded",
                    ),
                    StatsKpiItem(
                        icon = Icons.Outlined.StarOutline,
                        value = state.trackers.formattedMeanScore,
                        label = "Mean Score",
                    ),
                ),
            )
        }

        item(key = "anime_breakdown", contentType = "breakdown") {
            StatsBreakdownCard(
                title = "Completion & Library",
                progressLabel = "Episode progress",
                progressCounts = "${state.episodes.formattedSeenCount} / ${state.episodes.formattedTotalCount} episodes watched",
                progressFraction = state.overview.completionFraction,
                progressPercent = state.overview.completionPercent,
                buckets = state.breakdown,
                downloadedCountText = state.episodes.downloadCount.toString(),
            )
        }

        if (state.topGenres.isNotEmpty()) {
            item(key = "anime_genres", contentType = "genres") {
                StatsTopGenresCard(genres = state.topGenres)
            }
        }

        if (state.trackers.trackedTitleCount > 0) {
            item(key = "anime_tracking", contentType = "tracking") {
                StatsTrackingCard(trackers = state.trackers)
            }
        }

        if (onOpenDetailedAnalytics != null) {
            item(key = "anime_detailed_analytics", contentType = "action") {
                StatsActionRow(
                    title = "Detailed viewing analytics",
                    subtitle = "Session cadence, playback habits, and exports",
                    onClick = onOpenDetailedAnalytics,
                )
            }
        }
    }
}
