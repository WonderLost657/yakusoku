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
import eu.kanade.presentation.theme.cinematicPressFeedback
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.BookmarkRemove
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.RemoveDone
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.presentation.theme.CinematicLinearProgressIndicator
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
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
    isDownloaded: Boolean = false,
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

    val pressSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(8.dp)
    val cardBackground = if (selected) {
        CinematicTokens.SecondaryContainer
    } else {
        Color.Transparent
    }
    val cardBorder = if (selected) BorderStroke(1.dp, CinematicTokens.PrimaryCoral) else null

    SwipeableActionsBox(
        modifier = modifier.clipToBounds(),
        startActions = listOfNotNull(start),
        endActions = listOfNotNull(end),
        swipeThreshold = swipeActionThreshold,
        backgroundUntilSwipeThreshold = CinematicTokens.SurfaceContainerLowest,
    ) {
        Surface(
            shape = cardShape,
            color = cardBackground,
            border = cardBorder,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .cinematicPressFeedback(pressSource)
                .combinedClickable(
                    interactionSource = pressSource,
                    indication = androidx.compose.foundation.LocalIndication.current,
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 16:9 Thumbnail Container
                Episode169Thumbnail(
                    previewUrl = previewUrl ?: fallbackCoverUrl,
                    seen = seen,
                    inProgress = !seen && progress.progressFraction != null,
                    progressFraction = progress.progressFraction,
                    remainingText = progress.remainingLabel,
                )

                // Metadata Column
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Top row: EPISODE 01 + Bookmark icon
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val episodeLabel = if (episodeNumber > 0.0) {
                            if (episodeNumber % 1.0 == 0.0) {
                                "Episode ${episodeNumber.toInt()}"
                            } else {
                                "Episode $episodeNumber"
                            }
                        } else {
                            "Episode"
                        }
                        Text(
                            text = episodeLabel,
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = if (seen) CinematicTokens.TextSecondary else CinematicTokens.PrimaryCoral,
                                fontWeight = FontWeight.Bold,
                            ),
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (feedbackTarget != null) {
                                eu.kanade.presentation.feedback.EpisodeFeedbackButtons(
                                    target = feedbackTarget,
                                )
                            }
                            BookmarkIcon(
                                bookmark = bookmark,
                            )
                        }
                    }

                    // Episode Title
                    Text(
                        text = title,
                        modifier = Modifier.fillMaxWidth(),
                        style = CinematicTokens.LabelLargeStyle.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (seen) CinematicTokens.TextSecondary else CinematicTokens.TextPrimary,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (isDownloaded) {
                        Text(
                            text = stringResource(MR.strings.label_downloaded),
                            style = CinematicTokens.LabelTagStyle.copy(color = CinematicTokens.TextSecondary),
                        )
                    }

                    // Episode Summary (1 line)
                    // Bottom Status Row: Finished • Watched ... or in progress or date
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val statusText = when {
                            seen -> if (date != null) "Watched • $date" else "Watched"
                            watchProgress != null -> if (date != null) "$watchProgress • $date" else watchProgress
                            date != null -> date
                            else -> ""
                        }
                        val statusColor = when {
                            seen -> CinematicTokens.AccentGold
                            watchProgress != null -> CinematicTokens.PrimaryCoral
                            else -> CinematicTokens.TextSecondary
                        }
                        Text(
                            text = statusText,
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = statusColor,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )

                        if (fillermark) {
                            CinematicTag(
                                text = stringResource(AYMR.strings.filler),
                                backgroundColor = CinematicTokens.SecondaryContainer,
                                textColor = CinematicTokens.PrimaryCoral,
                            )
                        } else if (scanlator != null) {
                            Text(
                                text = scanlator,
                                style = CinematicTokens.LabelTagStyle.copy(
                                    color = CinematicTokens.TextSecondary.copy(alpha = 0.7f),
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Episode169Thumbnail(
    previewUrl: String?,
    seen: Boolean,
    inProgress: Boolean,
    progressFraction: Float?,
    remainingText: String?,
) {
    Box(
        modifier = Modifier
            .width(96.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(8.dp))
            .background(CinematicTokens.SurfaceContainerHighest),
    ) {
        if (!previewUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val imageRequest = remember(previewUrl) {
                ImageRequest.Builder(context)
                    .data(previewUrl)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.matchParentSize(),
            )
        }

        // Dark dimming overlay if seen
        if (seen) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
            )
        }

        // Top-left watched checkmark badge
        if (seen) {
            Box(
                modifier = Modifier
                    .padding(4.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(CinematicTokens.Surface.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = CinematicTokens.PrimaryCoral,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // In-progress center play icon
        if (inProgress) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = 0.25f)),
                contentAlignment = if (remainingText != null) Alignment.CenterStart else Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .padding(start = if (remainingText != null) 4.dp else 0.dp)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(CinematicTokens.PrimaryCoral.copy(alpha = 0.9f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = CinematicTokens.OnPrimaryCoral,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Compact remaining time, clear of the play icon and progress bar.
        if (remainingText != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 4.dp, bottom = if (progressFraction != null) 6.dp else 4.dp),
            ) {
                Text(
                    text = remainingText,
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.Black.copy(alpha = 0.85f))
                        .padding(horizontal = 3.dp, vertical = 1.dp),
                )
            }
        }

        // Bottom progress bar
        if (progressFraction != null && progressFraction > 0f) {
            CinematicLinearProgressIndicator(
                progress = progressFraction.coerceIn(0f, 1f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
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
