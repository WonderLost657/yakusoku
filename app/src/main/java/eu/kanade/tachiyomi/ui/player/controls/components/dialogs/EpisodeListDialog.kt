package eu.kanade.tachiyomi.ui.player.controls.components.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.entries.components.DotSeparatorText
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.formatEpisodeNumber
import eu.kanade.tachiyomi.data.database.models.anime.Episode
import eu.kanade.tachiyomi.util.lang.toRelativeString
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.VerticalFastScroller
import tachiyomi.presentation.core.components.material.DISABLED_ALPHA
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun EpisodeListDialog(
    displayMode: Long?,
    currentEpisodeIndex: Int,
    episodeList: List<Episode>,
    dateRelativeTime: Boolean,
    dateFormat: DateTimeFormatter,
    onBookmarkClicked: (Long?, Boolean) -> Unit,
    onFillermarkClicked: (Long?, Boolean) -> Unit,
    onEpisodeClicked: (Long?) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    val itemScrollIndex = ((episodeList.size - currentEpisodeIndex) - 1).coerceAtLeast(0)
    val episodeListState = rememberLazyListState(initialFirstVisibleItemIndex = itemScrollIndex)

    PlayerEpisodeDrawer(
        title = stringResource(AYMR.strings.episodes),
        onDismissRequest = onDismissRequest,
    ) {
        VerticalFastScroller(
            listState = episodeListState,
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxHeight(),
                state = episodeListState,
            ) {
                items(
                    items = episodeList.reversed(),
                    key = { "episode-${it.id}" },
                    contentType = { "episode" },
                ) { episode ->

                    val isCurrentEpisode = episode.id == episodeList.getOrNull(currentEpisodeIndex)?.id

                    val numberLabel = episode.episode_number.takeIf { it.isFinite() && it >= 0f }?.let {
                        stringResource(AYMR.strings.display_mode_episode, formatEpisodeNumber(it.toDouble()))
                    }
                    val episodeName = episode.name.takeIf(String::isNotBlank)
                    val showNumberFirst = displayMode == Anime.EPISODE_DISPLAY_NUMBER
                    val title = (if (showNumberFirst) numberLabel ?: episodeName else episodeName ?: numberLabel)
                        ?: stringResource(AYMR.strings.episodes)
                    val subtitle = (if (showNumberFirst) episodeName else numberLabel)
                        ?.takeUnless { it.equals(title, ignoreCase = true) }

                    val date = episode.date_upload
                        .takeIf { it > 0L }
                        ?.let {
                            LocalDate.ofInstant(
                                Instant.ofEpochMilli(it),
                                ZoneId.systemDefault(),
                            ).toRelativeString(
                                context = context,
                                relative = dateRelativeTime,
                                dateFormat = dateFormat,
                            )
                        } ?: ""

                    EpisodeListItem(
                        episode = episode,
                        isCurrentEpisode = isCurrentEpisode,
                        title = title,
                        subtitle = subtitle,
                        date = date,
                        onBookmarkClicked = onBookmarkClicked,
                        onFillermarkClicked = onFillermarkClicked,
                        onEpisodeClicked = onEpisodeClicked,
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodeListItem(
    episode: Episode,
    isCurrentEpisode: Boolean,
    title: String,
    subtitle: String?,
    date: String?,
    onBookmarkClicked: (Long?, Boolean) -> Unit,
    onFillermarkClicked: (Long?, Boolean) -> Unit,
    onEpisodeClicked: (Long?) -> Unit,
) {
    var isBookmarked by remember { mutableStateOf(episode.bookmark) }
    var isFillermarked by remember { mutableStateOf(episode.fillermark) }

    val bookmarkColor = if (isBookmarked) CinematicTokens.DarkAccentGold else CinematicTokens.DarkTextSecondary
    val fillermarkColor = if (isFillermarked) CinematicTokens.DarkAccentGold else CinematicTokens.DarkTextSecondary

    val clickBookmark: (Boolean) -> Unit = { bookmarked ->
        episode.bookmark = bookmarked
        isBookmarked = bookmarked
        onBookmarkClicked(episode.id, bookmarked)
    }

    val clickFillermark: (Boolean) -> Unit = { fillermarked ->
        episode.fillermark = fillermarked
        isFillermarked = fillermarked
        onFillermarkClicked(episode.id, fillermarked)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp, horizontal = 2.dp)
            .clickable(onClick = { onEpisodeClicked(episode.id) })
            .semantics { selected = isCurrentEpisode },
        shape = RoundedCornerShape(8.dp),
        color = if (isCurrentEpisode) CinematicTokens.DarkElevatedGraphite else CinematicTokens.DarkSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isCurrentEpisode) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(CinematicTokens.DarkAccentGold),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = CinematicTokens.LabelLargeStyle,
                    color = CinematicTokens.DarkTextPrimary,
                    fontWeight = if (isCurrentEpisode) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.DarkTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isCurrentEpisode) {
                    Text(
                        text = stringResource(AYMR.strings.player_current_episode),
                        style = CinematicTokens.LabelMediumStyle,
                        color = CinematicTokens.DarkAccentGold,
                    )
                }

                if (!date.isNullOrBlank()) {
                    Text(
                        text = date,
                        style = CinematicTokens.BodySmallStyle.copy(
                            color = CinematicTokens.DarkTextSecondary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (episode.seen || episode.last_second_seen > 0) {
                    Text(
                        text = if (episode.seen) {
                            stringResource(AYMR.strings.player_episode_watched)
                        } else {
                            stringResource(
                                AYMR.strings.player_episode_progress,
                                `is`.xyz.mpv.Utils.prettyTime(
                                    (episode.last_second_seen / 1000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                                ),
                            )
                        },
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.DarkTextSecondary,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(
                    onClick = { clickFillermark(!isFillermarked) },
                    modifier = Modifier.size(48.dp).semantics { selected = isFillermarked },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = "Fillermark",
                        tint = fillermarkColor,
                        modifier = Modifier.size(16.dp),
                    )
                }

                IconButton(
                    onClick = { clickBookmark(!isBookmarked) },
                    modifier = Modifier.size(48.dp).semantics { selected = isBookmarked },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = "Bookmark",
                        tint = bookmarkColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
