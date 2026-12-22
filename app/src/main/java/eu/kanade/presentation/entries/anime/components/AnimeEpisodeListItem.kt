/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicLinearProgressIndicator
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.util.formatEpisodeNumber
import me.saket.swipe.SwipeableActionsBox
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.secondaryItemAlpha

/**
 * Authoritative 16:9 cinematic episode card adhering to Google Stitch specifications.
 */
@Composable
fun AnimeEpisodeListItem(
    title: String,
    date: String?,
    watchProgress: String?,
    scanlator: String?,
    summary: String?,
    previewUrl: String?,
    seen: Boolean,
    bookmark: Boolean,
    fillermark: Boolean,
    selected: Boolean,
    isAnyEpisodeSelected: Boolean,
    episodeSwipeStartAction: LibraryPreferences.EpisodeSwipeAction,
    episodeSwipeEndAction: LibraryPreferences.EpisodeSwipeAction,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onEpisodeSwipe: (LibraryPreferences.EpisodeSwipeAction) -> Unit,
    modifier: Modifier = Modifier,
    episodeNumber: Double = 0.0,
    durationMs: Long = 0L,
    positionMs: Long = 0L,
    fallbackCoverUrl: String? = null,
    feedbackTarget: eu.kanade.domain.feedback.FeedbackTarget? = null,
) {
    val start = remember(episodeSwipeStartAction, seen, bookmark, fillermark) {
        getSwipeAction(
            action = episodeSwipeStartAction,
            seen = seen,
            bookmark = bookmark,
            fillermark = fillermark,
            background = CinematicTokens.SecondaryContainer,
            onSwipe = { onEpisodeSwipe(episodeSwipeStartAction) },
        )
    }
    val end = remember(episodeSwipeEndAction, seen, bookmark, fillermark) {
        getSwipeAction(
            action = episodeSwipeEndAction,
            seen = seen,
            bookmark = bookmark,
            fillermark = fillermark,
            background = CinematicTokens.SecondaryContainer,
            onSwipe = { onEpisodeSwipe(episodeSwipeEndAction) },
        )
    }

    val progress = remember(positionMs, durationMs, seen) {
        episodeProgressPresentation(positionMs, durationMs, seen)
    }

    val isInProgress =
        !seen && (watchProgress != null || (progress.progressFraction != null && progress.progressFraction > 0f))
    val pressSource = remember { MutableInteractionSource() }
    SwipeableActionsBox(
        modifier = modifier.clipToBounds(),
        startActions = listOfNotNull(start),
        endActions = listOfNotNull(end),
        swipeThreshold = swipeActionThreshold,
        backgroundUntilSwipeThreshold = CinematicTokens.Canvas,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isInProgress) 12.dp else 20.dp)
                .clip(if (isInProgress) CinematicTokens.ShapeCard else RoundedCornerShape(0.dp))
                .background(
                    when {
                        selected -> CinematicTokens.SecondaryContainer
                        isInProgress -> CinematicTokens.Surface
                        else -> Color.Transparent
                    },
                )
                .cinematicPressFeedback(pressSource)
                .combinedClickable(
                    interactionSource = pressSource,
                    indication = androidx.compose.foundation.LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .semantics { this.selected = selected }
                .padding(horizontal = if (isInProgress) 8.dp else 0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val episodeLabel = episodeNumber.takeIf { it > 0.0 }?.let {
                    stringResource(AYMR.strings.display_mode_episode, formatEpisodeNumber(it))
                }
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    style = CinematicTokens.BodyMediumStyle.copy(
                        fontWeight = if (isInProgress) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = when {
                        isInProgress -> CinematicTokens.AccentGoldText
                        seen -> CinematicTokens.TextSecondary
                        else -> CinematicTokens.TextPrimary
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val status = when {
                        seen -> "Watched"
                        watchProgress != null -> progress.remainingLabel ?: watchProgress
                        else -> date ?: "Unwatched"
                    }
                    val metadata = listOfNotNull(
                        episodeLabel?.takeUnless { it == title },
                        status,
                        stringResource(AYMR.strings.filler).takeIf { fillermark },
                        scanlator,
                    )
                    if (metadata.isNotEmpty()) {
                        Text(
                            text = metadata.joinToString(" · "),
                            style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                            color = if (isInProgress) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Box(Modifier.weight(1f))
                    }
                    if (bookmark) BookmarkIcon(bookmark = true)
                    if (!isAnyEpisodeSelected && feedbackTarget != null) {
                        eu.kanade.presentation.feedback.EpisodeFeedbackButtons(target = feedbackTarget)
                    }
                    Icon(
                        imageVector = when {
                            seen -> Icons.Filled.Check
                            isInProgress -> Icons.Filled.PlayCircle
                            else -> Icons.Outlined.PlayCircle
                        },
                        contentDescription = null,
                        tint = if (isInProgress) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (summary != null) {
                    Text(
                        text = summary,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isInProgress && progress.progressFraction != null && progress.progressFraction > 0f) {
                    CinematicLinearProgressIndicator(
                        progress = progress.progressFraction,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(CinematicTokens.ProgressTrackHeight)
                            .clip(CinematicTokens.ShapeXSmall),
                    )
                }
            }
            if (!isInProgress) {
                HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun EpisodeArtwork(
    previewUrl: String?,
    seen: Boolean,
    progressFraction: Float?,
) {
    Box(
        modifier = Modifier
            .width(96.dp)
            .aspectRatio(16f / 9f)
            .clip(CinematicTokens.ShapeSmall)
            .background(CinematicTokens.SurfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        if (!previewUrl.isNullOrBlank()) {
            AsyncImage(
                model = previewUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (seen) Icons.Filled.CheckCircle else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
        if (progressFraction != null && progressFraction > 0f) {
            CinematicLinearProgressIndicator(
                progress = progressFraction.coerceIn(0f, 1f),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp),
            )
        }
    }
}

@Composable
fun NextEpisodeAiringListItem(
    title: String,
    date: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = CinematicTokens.GlassSurface,
        border = BorderStroke(1.dp, CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = CinematicTokens.PrimaryCoral,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = title,
                    style = CinematicTokens.LabelMediumStyle.copy(
                        fontWeight = FontWeight.Bold,
                        color = CinematicTokens.TextPrimary,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = date,
                style = CinematicTokens.LabelTagStyle.copy(
                    color = CinematicTokens.AccentGold,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

private fun getSwipeAction(
    action: LibraryPreferences.EpisodeSwipeAction,
    seen: Boolean,
    bookmark: Boolean,
    fillermark: Boolean,
    background: Color,
    onSwipe: () -> Unit,
): me.saket.swipe.SwipeAction? {
    return when (action) {
        LibraryPreferences.EpisodeSwipeAction.ToggleSeen -> swipeAction(
            icon = if (!seen) Icons.Outlined.Done else Icons.Outlined.RemoveDone,
            background = background,
            isUndo = seen,
            onSwipe = onSwipe,
        )
        LibraryPreferences.EpisodeSwipeAction.ToggleBookmark -> swipeAction(
            icon = if (!bookmark) Icons.Outlined.BookmarkAdd else Icons.Outlined.BookmarkRemove,
            background = background,
            isUndo = bookmark,
            onSwipe = onSwipe,
        )
        LibraryPreferences.EpisodeSwipeAction.ToggleFillermark -> swipeAction(
            icon = Icons.Outlined.Done,
            background = background,
            isUndo = fillermark,
            onSwipe = onSwipe,
        )
        LibraryPreferences.EpisodeSwipeAction.Disabled -> null
    }
}

private fun swipeAction(
    onSwipe: () -> Unit,
    icon: ImageVector,
    background: Color,
    isUndo: Boolean = false,
): me.saket.swipe.SwipeAction {
    return me.saket.swipe.SwipeAction(
        icon = {
            Icon(
                modifier = Modifier.padding(16.dp),
                imageVector = icon,
                tint = contentColorFor(background),
                contentDescription = null,
            )
        },
        background = background,
        onSwipe = onSwipe,
        isUndo = isUndo,
    )
}

private val swipeActionThreshold = 56.dp

@Composable
private fun BookmarkIcon(
    bookmark: Boolean,
) {
    if (bookmark) {
        Icon(
            imageVector = Icons.Filled.Bookmark,
            contentDescription = stringResource(MR.strings.action_filter_bookmarked),
            modifier = Modifier
                .secondaryItemAlpha()
                .padding(start = 4.dp),
            tint = CinematicTokens.PrimaryCoral,
        )
    }
}

@Preview
@Composable
fun AnimeEpisodeListItemPreview() {
    AnimeEpisodeListItem(
        title = "To Defeat Muzan Kibutsuji",
        date = "May 12",
        watchProgress = null,
        scanlator = null,
        summary = "Wind and Serpent Hashira embark on a rescue mission before the urgent Hashira emergency conclave.",
        previewUrl = null,
        seen = false,
        bookmark = false,
        fillermark = false,
        selected = false,
        isAnyEpisodeSelected = false,
        episodeSwipeStartAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
        episodeSwipeEndAction = LibraryPreferences.EpisodeSwipeAction.Disabled,
        onLongClick = {},
        onClick = {},
        onEpisodeSwipe = {},
        episodeNumber = 1.0,
        durationMs = 2_940_000L,
    )
}
