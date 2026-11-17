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

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import eu.kanade.presentation.entries.anime.components.episodeProgressPresentation
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.collectIsDraggedAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import eu.kanade.presentation.feedback.MediaFeedbackMenu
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
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicMotionEnabled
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
    playLabel: (HomeMediaItem) -> String = { "Watch" },
) {
    if (items.isEmpty()) return

    if (items.size == 1) {
        AnimeHeroSlide(
            item = items.first(),
            playLabel = playLabel(items.first()),
            onPlayClick = { onPlayClick(items.first()) },
            onDetailsClick = { onDetailsClick(items.first()) },
            modifier = modifier,
        )
        return
    }

    val pagerState = rememberPagerState(initialPage = 0) { items.size }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val titleWidth = with(density) { (maxWidth - 32.dp).roundToPx().coerceAtLeast(1) }
        val titleHeight = items.maxOf { item ->
            measurer.measure(
                androidx.compose.ui.text.AnnotatedString(item.title),
                style = CinematicTokens.DisplayHeroMobileStyle,
                constraints = androidx.compose.ui.unit.Constraints(maxWidth = titleWidth),
            ).size.height
        }
        val stage = if (items.all { it.bannerUrl == null && it.coverUrl == null && it.localAnimeId == null }) {
            100f
        } else {
            (configuration.screenHeightDp * 0.43f).coerceIn(240f, 380f)
        }
        val fontScale = density.fontScale.coerceAtLeast(1f)
        val actionRows = if (fontScale > 1.3f) 2 else 1
        val contentHeight = maxOf(88f, stage * 0.52f) +
            with(density) { titleHeight.toDp().value } +
            32f *
            fontScale +
            16f +
            actionRows *
            (24f + 20f * fontScale).coerceAtLeast(48f) +
            48f
        Box(Modifier.fillMaxWidth().height(contentHeight.coerceAtLeast(stage).dp)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().testTag("hero_pager"),
                key = { index -> items[index].id },
            ) { page ->
                val item = items[page]
                AnimeHeroSlide(
                    item = item,
                    playLabel = playLabel(item),
                    onPlayClick = { onPlayClick(item) },
                    onDetailsClick = { onDetailsClick(item) },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Animated Carousel Page Indicator Pills
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .testTag("hero_page_indicators")
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.indices.forEach { index ->
                    val isSelected = index == pagerState.currentPage
                    val targetWidth = if (isSelected) 22.dp else 6.dp
                    val width by animateDpAsState(
                        targetValue = targetWidth,
                        animationSpec = if (eu.kanade.presentation.theme.cinematicMotionEnabled()) CinematicTokens.fastTween() else androidx.compose.animation.core.snap(),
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
}

@Composable
fun AnimeHeroBanner(
    item: HomeMediaItem,
    onPlayClick: () -> Unit,
    onDetailsClick: () -> Unit,
    modifier: Modifier = Modifier,
    playLabel: String = "Watch",
) {
    AnimeHeroSlide(
        item = item,
        playLabel = playLabel,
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
    playLabel: String = "Watch",
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val stageHeight = if (item.bannerUrl == null && item.coverUrl == null && item.localAnimeId == null) {
        100.dp
    } else {
        (configuration.screenHeightDp * 0.43f).coerceIn(240f, 380f).dp
    }
    Box(modifier = modifier.fillMaxWidth().heightIn(min = stageHeight)) {
        HeroArtwork(item, Modifier.fillMaxWidth().height(stageHeight).align(Alignment.TopCenter))
        // Artwork-driven ambient backlight mesh
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight)
                .align(Alignment.TopCenter)
                .background(
                    androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(
                            CinematicTokens.ElectricViolet.copy(alpha = 0.24f),
                            CinematicTokens.PrimaryCoral.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Box(Modifier.matchParentSize().background(CinematicTokens.heroScrim(MaterialTheme.colorScheme.background)))
        Column(
            Modifier.fillMaxWidth().padding(top = maxOf(88.dp, stageHeight * 0.52f))
                .padding(horizontal = 16.dp).padding(bottom = 32.dp),
        ) {
            Text(
                item.title,
                style = CinematicTokens.DisplayHeroMobileStyle,
                color = CinematicTokens.TextPrimary,
            )
            Row(
                modifier = Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!item.format.isNullOrBlank()) {
                    CinematicBadge(
                        text = item.format,
                        variant = CinematicBadgeVariant.Outline,
                    )
                }
                if (!item.year.isNullOrBlank()) {
                    CinematicBadge(
                        text = item.year,
                        variant = CinematicBadgeVariant.Neutral,
                    )
                }
                if (!item.score.isNullOrBlank()) {
                    RatingBadge(
                        score = item.score,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CinematicPrimaryButton(
                    text = playLabel,
                    icon = Icons.Default.PlayArrow,
                    onClick = onPlayClick,
                )
                CinematicSecondaryButton(text = "Details", icon = Icons.Outlined.Info, onClick = onDetailsClick)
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
    showExplanation: Boolean = false,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,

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
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.id },
            ) { index, item ->
                Box(
                    modifier = Modifier.padding(bottom = 4.dp),
                    contentAlignment = Alignment.BottomStart,
                ) {
                    // Stylized editorial rank watermark
                    Text(
                        text = "${index + 1}",
                        style = androidx.compose.ui.text.TextStyle(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 68.sp,
                            lineHeight = 68.sp,
                            brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(
                                    CinematicTokens.ElectricViolet.copy(alpha = 0.50f),
                                    CinematicTokens.CyanHighlight.copy(alpha = 0.15f),
                                    Color.Transparent,
                                ),
                            ),
                        ),
                        modifier = Modifier
                            .offset(x = (-8).dp, y = (10).dp),
                    )
                    AnimePosterCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        modifier = Modifier.padding(start = 14.dp),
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
    showExplanation: Boolean = false,
) {
    AnimeCatalogCard(item, onClick, modifier.width(CinematicTokens.PosterWidth))
}

// =============================================================================
// 5. Continue Watching Rail & Card
// =============================================================================

@Composable
fun ContinueWatchingRail(
    items: List<ContinueWatchingItem>,
    onItemClick: (ContinueWatchingItem) -> Unit,
    onResumeClick: (ContinueWatchingItem) -> Unit,
    onLongClick: ((ContinueWatchingItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = stringResource(AYMR.strings.home_continue_watching),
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
                    onLongClick = onLongClick?.let { { it(item) } },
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
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(onClick = onClick)
    }

    Column(
        modifier = modifier
            .width(CinematicTokens.ContinueWatchingWidth)
            .clip(CinematicTokens.ShapeCard)
            .border(
                BorderStroke(1.dp, CinematicTokens.specularBorderBrush(0.28f, 0.06f, 0.22f)),
                CinematicTokens.ShapeCard,
            )
            .background(CinematicTokens.GlassSurface)
            .then(clickModifier),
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
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CinematicTokens.ElectricViolet.copy(alpha = 0.88f))
                            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Resume",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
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
            eu.kanade.presentation.feedback.LocalFeedbackMenu(
                item.animeId,
                item.episodeId,
                Modifier.align(Alignment.TopEnd),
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
                    fontSize = 12.sp,
                    color = CinematicTokens.TextSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val progressPresentation = remember(item.lastSecond, item.totalSeconds) {
                episodeProgressPresentation(item.lastSecond, item.totalSeconds, seen = false)
            }
            val remainingLabel = progressPresentation.remainingLabel
            if (item.progressPercent > 0f && !remainingLabel.isNullOrBlank()) {
                Text(
                    text = "• $remainingLabel",
                    style = CinematicTokens.BodySmallStyle.copy(
                        fontSize = 12.sp,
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
                .heightIn(min = CinematicTokens.HeroHeight),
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
