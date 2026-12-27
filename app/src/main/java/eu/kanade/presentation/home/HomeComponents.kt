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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onFirstVisible
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.entries.anime.components.episodeProgressPresentation
import eu.kanade.presentation.entries.anime.components.formatEpisodeTime
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicLinearProgressIndicator
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicRailPlaceholder
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicSectionHeader
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.canonicalAnimeTransitionKey
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicPressScale
import eu.kanade.tachiyomi.ui.home.ContinueWatchingItem
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

private val htmlTagRegex = Regex("<[^>]*>")
private val whitespaceCollapseRegex = Regex("\\s+")
private val heroSlideScrimBrush = Brush.verticalGradient(
    0.0f to CinematicTokens.Canvas.copy(alpha = 0.55f),
    0.22f to Color.Transparent,
    0.48f to Color.Transparent,
    0.74f to CinematicTokens.Canvas.copy(alpha = 0.88f),
    1.0f to CinematicTokens.Canvas,
)

private fun cleanSynopsis(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    return raw.replace(htmlTagRegex, " ")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#039;", "'")
        .replace(whitespaceCollapseRegex, " ")
        .trim()
        .takeIf { it.isNotEmpty() }
}

// =============================================================================
// 1. Featured Spotlight Carousel & Hero Banner (Stitch 01-home)
// =============================================================================

@Composable
fun AnimeSpotlightCarousel(
    items: List<HomeMediaItem>,
    onPlayClick: (HomeMediaItem) -> Unit,
    onDetailsClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    playLabel: (HomeMediaItem) -> String = { "Watch" },
    remainingLabel: (HomeMediaItem) -> String? = { null },
    primaryIcon: (HomeMediaItem) -> ImageVector = { Icons.Default.PlayArrow },
    eyebrowLabel: (HomeMediaItem) -> String? = { null },
    metaPills: (HomeMediaItem) -> List<String> = { emptyList() },
    secondaryLabel: ((HomeMediaItem) -> String)? = null,
    artworkModel: ((HomeMediaItem) -> Any?)? = null,
) {
    if (items.isEmpty()) return

    if (items.size == 1) {
        val item = items.first()
        AnimeHeroSlide(
            item = item,
            playLabel = playLabel(item),
            remainingTimeLabel = remainingLabel(item),
            primaryIcon = primaryIcon(item),
            eyebrow = eyebrowLabel(item),
            metaPills = metaPills(item),
            secondaryLabel = secondaryLabel?.invoke(item),
            posterModel = artworkModel?.invoke(item),
            onPlayClick = { onPlayClick(item) },
            onDetailsClick = { onDetailsClick(item) },
            modifier = modifier,
        )
        return
    }

    val pagerState = rememberPagerState(initialPage = 0) { items.size }
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val titleWidth = with(density) { (maxWidth - 40.dp).roundToPx().coerceAtLeast(1) }
        val titleHeight = remember(items, titleWidth, density) {
            items.maxOf { item ->
                measurer.measure(
                    AnnotatedString(item.title),
                    style = CinematicTokens.ScreenHeadingStyle,
                    constraints = Constraints(maxWidth = titleWidth),
                ).size.height
            }
        }
        val stage = remember(items, configuration.screenHeightDp) {
            if (items.all {
                    it.bannerUrl == null &&
                        it.coverUrl == null &&
                        it.localAnimeId == null &&
                        artworkModel?.invoke(it) == null
                }
            ) {
                160f
            } else {
                (configuration.screenHeightDp * 0.40f).coerceIn(280f, 360f)
            }
        }
        val fontScale = density.fontScale.coerceAtLeast(1f)
        val hasEyebrow = remember(items) { items.any { !eyebrowLabel(it).isNullOrBlank() } }
        val hasPills = remember(items) { items.any { metaPills(it).isNotEmpty() } }
        val contentHeight = 96f +
            (if (hasEyebrow) 24f else 0f) +
            with(density) { titleHeight.toDp().value } +
            (if (hasPills) 32f else 0f) +
            64f *
            fontScale +
            48f +
            32f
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
                    remainingTimeLabel = remainingLabel(item),
                    primaryIcon = primaryIcon(item),
                    eyebrow = eyebrowLabel(item),
                    metaPills = metaPills(item),
                    secondaryLabel = secondaryLabel?.invoke(item),
                    posterModel = artworkModel?.invoke(item),
                    onPlayClick = { onPlayClick(item) },
                    onDetailsClick = { onDetailsClick(item) },
                    bottomContentPadding = 28.dp,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .testTag("hero_page_indicators")
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.indices.forEach { index ->
                    val isSelected = index == pagerState.currentPage
                    val targetWidth = if (isSelected) 20.dp else 6.dp
                    val width by animateDpAsState(
                        targetValue = targetWidth,
                        animationSpec =
                        if (cinematicMotionEnabled()) {
                            CinematicTokens.fastTween()
                        } else {
                            androidx.compose.animation
                                .core.snap()
                        },
                        label = "spotlightIndicatorWidth",
                    )
                    Box(
                        modifier = Modifier
                            .height(3.dp)
                            .width(width)
                            .clip(CinematicTheme.shapes.xSmall)
                            .background(
                                if (isSelected) CinematicTheme.colors.accent else CinematicTheme.colors.divider,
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
    remainingTimeLabel: String? = null,
) {
    AnimeHeroSlide(
        item = item,
        playLabel = playLabel,
        remainingTimeLabel = remainingTimeLabel,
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
    remainingTimeLabel: String? = null,
    bottomContentPadding: androidx.compose.ui.unit.Dp = 16.dp,
    primaryIcon: ImageVector = Icons.Default.PlayArrow,
    eyebrow: String? = null,
    metaPills: List<String> = emptyList(),
    secondaryLabel: String? = null,
    posterModel: Any? = null,
) {
    val configuration = LocalConfiguration.current
    val stageHeight = if (item.bannerUrl == null &&
        item.coverUrl == null &&
        item.localAnimeId == null &&
        posterModel == null
    ) {
        210.dp
    } else {
        (configuration.screenHeightDp * 0.40f).coerceIn(280f, 360.dp.value).dp
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = stageHeight)
            .clickable(onClick = onDetailsClick),
    ) {
        val artworkModifier = Modifier.fillMaxWidth().height(stageHeight).align(Alignment.TopCenter)
        if (posterModel != null) {
            HeroArtworkLayers(item.bannerUrl, posterModel, artworkModifier)
        } else {
            HeroArtwork(item, artworkModifier)
        }
        Box(
            Modifier.matchParentSize().background(heroSlideScrimBrush),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = CinematicTokens.OuterMarginPhone)
                .padding(bottom = bottomContentPadding),
        ) {
            if (!eyebrow.isNullOrBlank()) {
                Text(
                    text = eyebrow.uppercase(),
                    style = CinematicTokens.OverlineStyle,
                    color = CinematicTokens.AccentGoldText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            Text(
                text = item.title,
                style = CinematicTokens.ScreenHeadingStyle,
                color = CinematicTokens.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (metaPills.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    metaPills.take(4).forEach { pill ->
                        CinematicTag(
                            text = pill,
                            backgroundColor = CinematicTheme.colors.surface.copy(alpha = 0.85f),
                            textColor = CinematicTokens.TextSecondary,
                        )
                    }
                }
            }
            val meta = remember(item.studio, item.year, item.format) {
                listOfNotNull(item.studio, item.year, item.format)
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = if (metaPills.isNotEmpty()) 6.dp else 2.dp),
                )
            }
            val synopsis = remember(item.description) { cleanSynopsis(item.description) }
            if (synopsis != null) {
                Text(
                    text = synopsis,
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextPrimary.copy(alpha = 0.90f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CinematicPrimaryButton(
                    text = playLabel,
                    icon = primaryIcon,
                    onClick = onPlayClick,
                )
                if (!secondaryLabel.isNullOrBlank()) {
                    CinematicSecondaryButton(
                        text = secondaryLabel,
                        onClick = onDetailsClick,
                    )
                }
                if (!remainingTimeLabel.isNullOrBlank()) {
                    Text(
                        text = remainingTimeLabel,
                        style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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
// 3. Continue Watching Rail (Stitch 01-home: 240dp 16:9, 3dp gold track, timecode)
// =============================================================================

@Composable
fun ContinueWatchingRail(
    items: List<ContinueWatchingItem>,
    onItemClick: (ContinueWatchingItem) -> Unit,
    onResumeClick: (ContinueWatchingItem) -> Unit,
    onLongClick: ((ContinueWatchingItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onDismissClick: ((ContinueWatchingItem) -> Unit)? = null,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(AYMR.strings.home_continue_watching))
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(
                items = items,
                key = { it.episodeId },
                contentType = { "continue_watching_card" },
            ) { item ->
                ContinueWatchingCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onResumeClick = { onResumeClick(item) },
                    onLongClick = onLongClick?.let { { it(item) } },
                    onDismissClick = onDismissClick?.let { { it(item) } },
                )
            }
        }
    }
}

@Composable
internal fun ContinueCardDismissButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.58f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(15.dp),
        )
    }
}

@Composable
fun ContinueWatchingCard(
    item: ContinueWatchingItem,
    onClick: () -> Unit,
    onResumeClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onDismissClick: (() -> Unit)? = null,
) {
    val pressSource = remember { MutableInteractionSource() }
    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = pressSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = pressSource,
            indication = androidx.compose.foundation.LocalIndication.current,
            onClick = onClick,
        )
    }

    Column(
        modifier = modifier
            .width(CinematicTokens.ContinueWatchingWidth)
            .cinematicPressScale(pressSource)
            .then(clickModifier),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(CinematicTheme.shapes.card)
                .background(CinematicTheme.colors.surface),
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(item.animeId),
                model = item.coverData,
                title = item.animeTitle,
                aspectRatio = 16f / 9f,
                shape = CinematicTheme.shapes.card,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            CinematicLinearProgressIndicator(
                progress = item.progressPercent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CinematicTokens.ProgressTrackHeight)
                    .align(Alignment.BottomCenter),
            )
            if (onDismissClick != null) {
                ContinueCardDismissButton(
                    contentDescription = "Remove from Continue Watching",
                    onClick = onDismissClick,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = item.animeTitle,
            style = CinematicTokens.LabelLargeStyle,
            color = CinematicTokens.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Episode ${if (item.episodeNumber > 0) item.episodeNumber.toInt() else 1}",
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (item.totalSeconds > 0L &&
                item.totalSeconds != Long.MAX_VALUE &&
                item.lastSecond >= 0L &&
                item.lastSecond != Long.MAX_VALUE
            ) {
                Text(
                    text = "${formatEpisodeTime(item.lastSecond.coerceAtMost(item.totalSeconds))} / " +
                        formatEpisodeTime(item.totalSeconds),
                    style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                )
            }
        }

        CinematicPrimaryButton(
            text = "Resume episode",
            onClick = onResumeClick,
            icon = Icons.Default.PlayArrow,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

// =============================================================================
// 4. Picked For Your Taste (Stitch 01-home: asymmetric 5:7 editorial spotlight)
// =============================================================================

@Composable
fun PickedForYourTasteSection(
    title: String,
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    showReasons: Boolean = true,
    showRowReasons: Boolean = false,
    onItemDisplayed: ((HomeMediaItem, Int) -> Unit)? = null,
    onItemClickWithIndex: ((HomeMediaItem, Int) -> Unit)? = null,
    artworkModel: ((HomeMediaItem) -> Any?)? = null,
    itemModifier: (@Composable (HomeMediaItem, Int) -> Modifier)? = null,
) {
    if (items.isEmpty()) return
    val spotlight = items.first()
    val sideItems = items.drop(1).take(3)

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = title)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Left 3:4 Spotlight Poster (5/12)
            Column(
                modifier = Modifier
                    .weight(5f)
                    .then(itemModifier?.invoke(spotlight, 0) ?: Modifier)
                    .onFirstVisible { onItemDisplayed?.invoke(spotlight, 0) }
                    .clickable {
                        if (onItemClickWithIndex != null) {
                            onItemClickWithIndex(spotlight, 0)
                        } else {
                            onItemClick(spotlight)
                        }
                    },
            ) {
                CinematicAsyncArtwork(
                    transitionKey = canonicalAnimeTransitionKey(
                        spotlight.localAnimeId,
                        spotlight.anilistId?.toLong(),
                        spotlight.id,
                    ),
                    model = artworkModel?.invoke(spotlight) ?: spotlight.coverUrl,
                    title = spotlight.title,
                    aspectRatio = 3f / 4f,
                    shape = CinematicTheme.shapes.poster,
                    contentDescription = spotlight.title,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = spotlight.title,
                    style = CinematicTokens.LabelLargeStyle,
                    color = CinematicTokens.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
                val meta = listOfNotNull(spotlight.studio, spotlight.year, spotlight.format)
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString(", ")
                if (meta.isNotEmpty()) {
                    Text(
                        text = meta,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (showReasons && !spotlight.explanation.isNullOrBlank()) {
                    Text(
                        text = spotlight.explanation,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            // Right 3 Stacked #14171D Rows (7/12)
            if (sideItems.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(7f)
                        .fillMaxHeight()
                        .background(CinematicTheme.colors.surface),
                ) {
                    sideItems.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .then(itemModifier?.invoke(item, index + 1) ?: Modifier)
                                .onFirstVisible { onItemDisplayed?.invoke(item, index + 1) }
                                .clickable {
                                    if (onItemClickWithIndex != null) {
                                        onItemClickWithIndex(item, index + 1)
                                    } else {
                                        onItemClick(item)
                                    }
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CinematicAsyncArtwork(
                                transitionKey = canonicalAnimeTransitionKey(
                                    item.localAnimeId,
                                    item.anilistId?.toLong(),
                                    item.id,
                                ),
                                model = artworkModel?.invoke(item) ?: item.coverUrl,
                                title = item.title,
                                aspectRatio = 3f / 4f,
                                shape = CinematicTheme.shapes.xSmall,
                                contentDescription = item.title,
                                modifier = Modifier
                                    .width(48.dp)
                                    .height(64.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = CinematicTokens.LabelLargeStyle,
                                    color = CinematicTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val rowMeta = listOfNotNull(item.studio, item.year, item.format)
                                    .filter { it.isNotBlank() }
                                    .take(2)
                                    .joinToString(", ")
                                if (rowMeta.isNotEmpty()) {
                                    Text(
                                        text = rowMeta,
                                        style = CinematicTokens.BodySmallStyle,
                                        color = CinematicTokens.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                                if (showRowReasons && !item.explanation.isNullOrBlank()) {
                                    Text(
                                        text = item.explanation,
                                        style = CinematicTokens.BodySmallStyle,
                                        color = CinematicTheme.colors.accentText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp),
                                    )
                                }
                            }
                        }
                        if (index < sideItems.lastIndex) {
                            HorizontalDivider(color = CinematicTheme.colors.divider, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 5. Horizontal Poster Strip (Seasonal highlights / Content Rail)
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
        SectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(
                items = items,
                key = { it.id },
                contentType = { "anime_poster_card" },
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

@Composable
fun AnimeRankedContentRail(
    title: String,
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimeContentRail(
        title = title,
        items = items,
        onItemClick = onItemClick,
        modifier = modifier,
    )
}

@Composable
fun AnimePosterCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showExplanation: Boolean = false,
) {
    AnimeCatalogCard(
        item = item,
        onClick = onClick,
        modifier = modifier.width(CinematicTokens.PosterWidth),
        subtitleOverride = if (showExplanation && !item.explanation.isNullOrBlank()) item.explanation else null,
    )
}

// =============================================================================
// 6. New Episodes Compact #14171D List (Stitch 01-home)
// =============================================================================

@Composable
fun NewEpisodesSection(
    title: String,
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone)
                .background(CinematicTheme.colors.surface),
        ) {
            val visibleItems = items.take(6)
            visibleItems.forEachIndexed { index, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onItemClick(item) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CinematicAsyncArtwork(
                        transitionKey = canonicalAnimeTransitionKey(
                            item.localAnimeId,
                            item.anilistId?.toLong(),
                            item.id,
                        ),
                        model = item.coverUrl,
                        title = item.title,
                        aspectRatio = 1f,
                        shape = CinematicTheme.shapes.poster,
                        contentDescription = item.title,
                        modifier = Modifier.size(48.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = CinematicTokens.LabelLargeStyle,
                            color = CinematicTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(item.status, item.format, item.year)
                            .filter { it.isNotBlank() }
                            .take(2)
                            .joinToString(", ")
                        if (meta.isNotEmpty()) {
                            Text(
                                text = meta,
                                style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                                color = CinematicTokens.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = CinematicTokens.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (index < visibleItems.lastIndex) {
                    HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                }
            }
        }
    }
}

// =============================================================================
// 7. Loading Skeleton & Error States
// =============================================================================

@Composable
fun HomeLoadingSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        CinematicShimmerBox(
            modifier = Modifier
                .fillMaxWidth()
                .height(CinematicTokens.HeroHeight),
            shape = RoundedCornerShape(0.dp),
        )
        CinematicRailPlaceholder(
            itemCount = 3,
            isLandscape = true,
        )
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
        title = "Unable to load home feed",
        onRetry = onRetry,
        retryText = stringResource(MR.strings.action_retry),
        modifier = modifier.fillMaxSize(),
    )
}
