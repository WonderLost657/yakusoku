package eu.kanade.presentation.more.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.stats.data.StatsData
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.toDurationString
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Locale
import kotlin.time.DurationUnit
import kotlin.time.toDuration

@Composable
fun AnimeStatsScreenContent(
    state: StatsScreenState.SuccessAnime,
    paddingValues: PaddingValues,
) {
    val statListState = rememberLazyListState()
    LazyColumn(
        state = statListState,
        contentPadding = paddingValues,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "overview") {
            OverviewSection(state.overview)
        }
        item(key = "titles") {
            TitlesStats(state.titles)
        }
        item(key = "episodes") {
            EpisodeStats(state.episodes)
        }
        item(key = "trackers") {
            TrackerStats(state.trackers)
        }
        item(key = "stats_note") {
            Text(
                text = "Weekly cadence and genre charts are proposed future additions.",
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
            )
        }
    }
}

@Composable
private fun StatsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.TextSecondary),
        )
        Surface(
            color = CinematicTokens.Surface,
            shape = CinematicTokens.ShapeCard,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
        ) {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun MetricCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                color = CinematicTokens.TextPrimary,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun OverviewSection(
    data: StatsData.AnimeOverview,
) {
    val none = stringResource(MR.strings.none)
    val context = LocalContext.current
    val watchDuration = remember(data.totalSeenDuration) {
        data.totalSeenDuration
            .toDuration(DurationUnit.MILLISECONDS)
            .toDurationString(context, fallback = none)
    }
    StatsSection(title = stringResource(MR.strings.label_overview_section)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricCell(
                value = data.libraryAnimeCount.toString(),
                label = stringResource(MR.strings.in_library),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = watchDuration,
                label = stringResource(AYMR.strings.label_watched_duration),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = data.completedAnimeCount.toString(),
                label = stringResource(MR.strings.label_completed_titles),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TitlesStats(
    data: StatsData.AnimeTitles,
) {
    StatsSection(title = stringResource(MR.strings.label_titles_section)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricCell(
                value = data.globalUpdateItemCount.toString(),
                label = stringResource(MR.strings.label_titles_in_global_update),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = data.startedAnimeCount.toString(),
                label = stringResource(MR.strings.label_started),
                modifier = Modifier.weight(1f),
            )
            MetricCell(
                value = data.localAnimeCount.toString(),
                label = stringResource(MR.strings.label_local),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun EpisodeStats(
    data: StatsData.Episodes,
) {
    val fraction = if (data.totalEpisodeCount > 0) {
        (data.readEpisodeCount.toFloat() / data.totalEpisodeCount).coerceIn(0f, 1f)
    } else {
        0f
    }
    StatsSection(title = stringResource(AYMR.strings.episodes)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${data.readEpisodeCount} watched",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = CinematicTokens.TextPrimary,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Text(
                    text = "${data.totalEpisodeCount} total episodes",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = CinematicTokens.TextSecondary,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(100))
                    .background(CinematicTokens.Divider),
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction)
                            .background(CinematicTokens.AccentGold),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackerStats(
    data: StatsData.Trackers,
) {
    val notApplicable = stringResource(MR.strings.not_applicable)
    val meanScoreStr = remember(data.trackedTitleCount, data.meanScore) {
        if (data.trackedTitleCount > 0 && !data.meanScore.isNaN()) {
            "%.2f ★".format(Locale.ENGLISH, data.meanScore)
        } else {
            notApplicable
        }
    }
    StatsSection(title = stringResource(MR.strings.label_tracker_section)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MetricCell(
                    value = data.trackedTitleCount.toString(),
                    label = stringResource(MR.strings.label_tracked_titles),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    value = meanScoreStr,
                    label = stringResource(MR.strings.label_mean_score),
                    modifier = Modifier.weight(1f),
                )
                MetricCell(
                    value = data.trackerCount.toString(),
                    label = stringResource(MR.strings.label_used),
                    modifier = Modifier.weight(1f),
                )
            }
            if (data.trackedTitleCount > 0) {
                HorizontalDivider(color = CinematicTokens.Divider)
                Spacer(Modifier.height(2.dp))
                val normalizedScore = if (!data.meanScore.isNaN()) (data.meanScore / 10.0).toFloat().coerceIn(0f, 1f) else 0f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(100))
                        .background(CinematicTokens.Divider),
                ) {
                    if (normalizedScore > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(normalizedScore)
                                .background(CinematicTokens.AccentGold),
                        )
                    }
                }
            }
        }
    }
}
