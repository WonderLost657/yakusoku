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
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.stats.components.StatsBentoGrid
import eu.kanade.presentation.more.stats.components.StatsBreakdownCard
import eu.kanade.presentation.more.stats.components.StatsEmptyStateCard
import eu.kanade.presentation.more.stats.components.StatsHeroCard
import eu.kanade.presentation.more.stats.components.StatsKpiItem
import eu.kanade.presentation.more.stats.components.StatsSubMetric
import eu.kanade.presentation.more.stats.components.StatsTopGenresCard
import eu.kanade.presentation.more.stats.components.StatsTrackingCard

@Composable
fun MangaStatsScreenContent(
    state: StatsScreenState.SuccessManga,
    paddingValues: PaddingValues,
) {
    val statListState = rememberLazyListState()

    LazyColumn(
        state = statListState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = paddingValues,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (state.isEmpty) {
            item(key = "manga_empty", contentType = "empty") {
                StatsEmptyStateCard(
                    title = "No manga stats yet",
                    message = "Add manga to your library and read chapters to see reading volume, completion progress, top genres, and tracking insights here.",
                    icon = Icons.AutoMirrored.Outlined.MenuBook,
                )
            }
            return@LazyColumn
        }

        item(key = "manga_hero", contentType = "hero") {
            val subMetrics = buildList {
                add(
                    StatsSubMetric(
                        value = state.overview.libraryMangaCount.toString(),
                        label = "In Library",
                    ),
                )
                add(
                    StatsSubMetric(
                        value = state.overview.completedMangaCount.toString(),
                        label = "Completed",
                    ),
                )
                add(
                    StatsSubMetric(
                        value = "${state.overview.completionPercent}%",
                        label = "Completion",
                    ),
                )
                if (state.overview.formattedReadDuration.isNotEmpty()) {
                    add(
                        StatsSubMetric(
                            value = state.overview.formattedReadDuration,
                            label = "Read Time",
                        ),
                    )
                }
            }

            StatsHeroCard(
                eyebrow = "Manga · Chapters Read",
                headlineValue = state.chapters.formattedReadCount,
                headlineCaption = "Total chapters read across your library",
                subMetrics = subMetrics,
            )
        }

        item(key = "manga_bento", contentType = "kpi_grid") {
            StatsBentoGrid(
                items = listOf(
                    StatsKpiItem(
                        icon = Icons.Outlined.CollectionsBookmark,
                        value = state.overview.libraryMangaCount.toString(),
                        label = "In Library",
                    ),
                    StatsKpiItem(
                        icon = Icons.Outlined.CheckCircle,
                        value = state.overview.completedMangaCount.toString(),
                        label = "Completed",
                    ),
                    StatsKpiItem(
                        icon = Icons.Outlined.DownloadDone,
                        value = state.chapters.downloadCount.toString(),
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

        item(key = "manga_breakdown", contentType = "breakdown") {
            StatsBreakdownCard(
                title = "Completion & Library",
                progressLabel = "Chapter progress",
                progressCounts = "${state.chapters.formattedReadCount} / ${state.chapters.formattedTotalCount} chapters read",
                progressFraction = state.overview.completionFraction,
                progressPercent = state.overview.completionPercent,
                buckets = state.breakdown,
                downloadedCountText = state.chapters.downloadCount.toString(),
            )
        }

        if (state.topGenres.isNotEmpty()) {
            item(key = "manga_genres", contentType = "genres") {
                StatsTopGenresCard(genres = state.topGenres)
            }
        }

        if (state.trackers.trackedTitleCount > 0) {
            item(key = "manga_tracking", contentType = "tracking") {
                StatsTrackingCard(trackers = state.trackers)
            }
        }
    }
}
