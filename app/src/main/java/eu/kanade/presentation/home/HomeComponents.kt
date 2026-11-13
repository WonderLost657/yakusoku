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

package eu.kanade.presentation.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.material.icons.filled.Star
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicBadge
import eu.kanade.presentation.theme.CinematicBadgeVariant
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicEpisodeCard
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicLandscapePlaceholder
import eu.kanade.presentation.theme.CinematicLinearProgressIndicator
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPosterPlaceholder
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicRailPlaceholder
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSectionHeader
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicSurface
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.RatingBadge
import eu.kanade.tachiyomi.ui.home.ContinueWatchingItem
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

// =============================================================================
// 1. Featured Spotlight Carousel & Hero Banner
// =============================================================================

@Composable
fun AnimeSpotlightCarousel(
    items: List<HomeMediaItem>,
    onPlayClick: (HomeMediaItem) -> Unit,
    onDetailsClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    autoAdvanceIntervalMs: Long = 7000L,
) {
    if (items.isEmpty()) return

    if (items.size == 1) {
        AnimeHeroSlide(
            item = items.first(),
            onPlayClick = { onPlayClick(items.first()) },
            onDetailsClick = { onDetailsClick(items.first()) },
            modifier = modifier,
        )
        return
    }

    val pagerState = rememberPagerState(initialPage = 0) { items.size }
    val isInteracting = pagerState.isScrollInProgress

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(items.size, isInteracting, isResumed) {
        if (items.size > 1 && !isInteracting && isResumed) {
            while (isActive) {
                delay(autoAdvanceIntervalMs)
                if (!pagerState.isScrollInProgress) {
                    val nextPage = (pagerState.currentPage + 1) % items.size
                    pagerState.animateScrollToPage(nextPage)
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(CinematicTokens.HeroHeight),
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { index -> items[index].id },
        ) { page ->
            val item = items[page]
            AnimeHeroSlide(
                item = item,
                onPlayClick = { onPlayClick(item) },
                onDetailsClick = { onDetailsClick(item) },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Animated Carousel Page Indicator Pills
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.indices.forEach { index ->
                val isSelected = index == pagerState.currentPage
                val targetWidth = if (isSelected) 22.dp else 6.dp
                val width by animateDpAsState(
                    targetValue = targetWidth,
                    label = "spotlightIndicatorWidth",
                )
                Box(
                    modifier = Modifier
                        .height(4.dp)
                        .width(width)
                        .clip(CinematicTokens.ShapePill)
                        .background(
                            if (isSelected) {
                                CinematicTokens.PrimaryCoral
                            } else {
                                Color.White.copy(alpha = 0.35f)
                            },
                        ),
                )
            }
        }
    }
}

@Composable
fun AnimeHeroBanner(
    item: HomeMediaItem,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimeHeroSlide(
        item = item,
        onPlayClick = onPlayClick,
        onDetailsClick = onDetailsClick,
        modifier = modifier,
    )
}

@Composable
fun AnimeHeroSlide(
    item: HomeMediaItem,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(CinematicTokens.HeroHeight),
    ) {
        // Visual Image Layer
        val imageUrl = item.bannerUrl ?: item.coverUrl
        AsyncImage(
            model = imageUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.Medium,
            modifier = Modifier.fillMaxSize(),
        )

        // Multi-stop Dark Gradient Scrim Overlay
        val heroGroundColor = MaterialTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.heroScrim(heroGroundColor)),
        )

        // Hero Content Container
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
        ) {
            // Metadata Tag Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp),
            ) {
                CinematicBadge(
                    text = "TOP 1 IN ANIME TODAY",
                    variant = CinematicBadgeVariant.Primary,
                    leadingIcon = Icons.Filled.Star,
                )

                item.score?.let { score ->
                    RatingBadge(score = score)
                }

                item.format?.let { format ->
                    CinematicBadge(
                        text = format.uppercase(),
                        variant = CinematicBadgeVariant.Outline,
                    )
                }
            }

            // Title
            Text(
                text = item.title,
                style = CinematicTokens.DisplayHeroMobileStyle.copy(
                    fontWeight = FontWeight.ExtraBold,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            // Japanese / Genre Subtitle in signature Coral
            val japaneseTitle = item.alternateTitles.firstOrNull { alt ->
                alt.any { c -> c in '\u3040'..'\u30ff' || c in '\u4e00'..'\u9faf' }
            }
            val subtitleGenre = buildString {
                if (!japaneseTitle.isNullOrBlank()) {
                    append(japaneseTitle)
                    if (item.genres.isNotEmpty()) append(" • ")
                }
                if (item.genres.isNotEmpty()) {
                    append(item.genres.take(2).joinToString(" / "))
                }
            }
            if (subtitleGenre.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitleGenre,
                    style = CinematicTokens.JapaneseSubtitleStyle.copy(
                        color = CinematicTokens.PrimaryCoral,
                        fontSize = 11.5.sp,
                        letterSpacing = 1.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Stitch Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicPrimaryButton(
                    text = stringResource(AYMR.strings.home_hero_play),
                    icon = Icons.Default.PlayArrow,
                    onClick = onPlayClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )

                CinematicIconButton(
                    icon = Icons.Outlined.Info,
                    contentDescription = stringResource(AYMR.strings.home_hero_details),
                    onClick = onDetailsClick,
                    size = 44.dp,
                    iconSize = 20.dp,
                    shape = RoundedCornerShape(12.dp),
                    containerColor = CinematicTokens.ElevatedSurface.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                    tint = CinematicTokens.TextPrimary,
                )
            }
        }
    }
}

// =============================================================================
// 2. Section Header
// =============================================================================

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    CinematicSectionHeader(
        title = title,
        subtitle = subtitle,
        badgeText = badgeText,
        actionText = actionText,
        onActionClick = onActionClick,
        modifier = modifier,
    )
}

// =============================================================================
// 3. Horizontal Content Rails
// =============================================================================

@Composable
fun AnimeContentRail(
    title: String,
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onDismissClick: ((HomeMediaItem) -> Unit)? = null,
    showExplanation: Boolean = false,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            subtitle = if (showExplanation) "Curated for you" else null,
            badgeText = if (items.isNotEmpty()) "${items.size}" else null,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { it.id },
            ) { item ->
                AnimePosterCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onDismissClick = onDismissClick?.let { { it(item) } },
                    showExplanation = showExplanation,
                )
            }
        }
    }
}

/**
 * Ranked Content Rail with large stylized watermark numbers behind each card.
 *
 * Implements the Stitch Section 3 ("Top Rated on AniList") visual treatment.
 */
@Composable
fun AnimeRankedContentRail(
    title: String,
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            badgeText = "TOP 10",
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id },
            ) { index, item ->
                Box(
                    modifier = Modifier.padding(bottom = 4.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    // Big stylized watermark number behind poster
                    Text(
                        text = "${index + 1}",
                        style = CinematicTokens.DisplayHeroStyle.copy(
                            fontSize = 110.sp,
                            lineHeight = 110.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CinematicTokens.ElevatedSurface.copy(alpha = 0.55f),
                        ),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = (-8).dp, y = (-24).dp),
                    )

                    AnimePosterCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.padding(start = 24.dp),
                    )
                }
            }
        }
    }
}

// =============================================================================
// 4. Anime Poster Card
// =============================================================================

@Composable
fun AnimePosterCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissClick: (() -> Unit)? = null,
    showExplanation: Boolean = false,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .width(CinematicTokens.PosterWidth)
            .clickable(onClick = onClick),
    ) {
        CinematicPosterCard(
            width = CinematicTokens.PosterWidth,
            onClick = onClick,
            topBadge = {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.score != null) {
                        RatingBadge(score = item.score)
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }

                    if (onDismissClick != null) {
                        Box(
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Options",
                                    tint = CinematicTokens.TextPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }

                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Not Interested") },
                                    onClick = {
                                        menuExpanded = false
                                        onDismissClick()
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.VisibilityOff,
                                            contentDescription = null,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            },
            bottomOverlay = {
                val formatBadge = item.format ?: "TV"
                CinematicBadge(
                    text = formatBadge.uppercase(),
                    variant = CinematicBadgeVariant.Primary,
                )
            },
        ) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Title
        Text(
            text = item.title,
            style = CinematicTokens.cardTitleStyle(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Subtitle (season count / format / year)
        val seriesLabel = if (item.seriesGroup != null && item.seriesGroup.installments.size > 1) {
            "${item.seriesGroup.installments.size} Seasons"
        } else {
            null
        }
        val subtitle = listOfNotNull(seriesLabel, item.genres.firstOrNull(), item.year).joinToString(" • ")
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = CinematicTokens.cardSubtitleStyle().copy(
                    fontSize = 11.sp,
                    color = CinematicTokens.TextSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Recommendation explanation tag
        if (showExplanation && !item.explanation.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            CinematicBadge(
                text = item.explanation,
                variant = CinematicBadgeVariant.Secondary,
            )
        }
    }
}

// =============================================================================
// 5. Continue Watching Rail & Card
// =============================================================================

@Composable
fun ContinueWatchingRail(
    items: List<ContinueWatchingItem>,
    onItemClick: (ContinueWatchingItem) -> Unit,
    onResumeClick: (ContinueWatchingItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = stringResource(AYMR.strings.home_continue_watching),
            badgeText = "${items.size}",
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(
                items = items,
                key = { it.episodeId },
            ) { item ->
                ContinueWatchingCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onResumeClick = { onResumeClick(item) },
                )
            }
        }
    }
}

@Composable
fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(CinematicTokens.ContinueWatchingWidth)
            .clickable(onClick = onClick),
    ) {
        val epLabel = if (item.episodeNumber > 0) "Ep ${item.episodeNumber.toInt()}" else "Ep"
        CinematicEpisodeCard(
            progressFraction = item.progressPercent,
            durationBadge = epLabel,
            onClick = onClick,
            centerOverlay = {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(
                            role = Role.Button,
                            onClick = onResumeClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.85f))
                            .border(BorderStroke(1.dp, CinematicTokens.SubtleBorder), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Resume",
                            tint = CinematicTokens.PrimaryCoral,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            },
        ) {
            AsyncImage(
                model = item.coverData,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Card Info
        Text(
            text = item.animeTitle,
            style = CinematicTokens.AnimeTitleMediumStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(2.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Episode ${if (item.episodeNumber > 0) item.episodeNumber.toInt() else 1}",
                style = CinematicTokens.BodySmallStyle.copy(
                    fontSize = 11.sp,
                    color = CinematicTokens.TextSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.progressPercent > 0f) {
                Text(
                    text = "• ${(item.progressPercent * 100).toInt()}%",
                    style = CinematicTokens.BodySmallStyle.copy(
                        fontSize = 11.sp,
                        color = CinematicTokens.PrimaryCoral,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
        }
    }
}

// =============================================================================
// 6. Loading Skeleton & Error States
// =============================================================================

@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Hero placeholder
        CinematicShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(CinematicTokens.HeroHeight),
            shape = RoundedCornerShape(0.dp),
        )

        // Continue watching landscape shimmer rail
        CinematicRailPlaceholder(
            itemCount = 3,
            isLandscape = true,
        )

        // Poster rails shimmer
        CinematicRailPlaceholder(
            itemCount = 4,
            isLandscape = false,
        )
    }
}

@Composable
fun AnimeContentRailSkeleton(
    title: String? = null,
    modifier: Modifier = Modifier,
) {
    CinematicRailPlaceholder(
        itemCount = 4,
        isLandscape = false,
        modifier = modifier,
    )
}

@Composable
fun HomeErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CinematicErrorState(
        message = message,
        title = "Unable to Load Home Feed",
        onRetry = onRetry,
        retryText = stringResource(MR.strings.action_retry),
        modifier = modifier.fillMaxSize(),
    )
}
