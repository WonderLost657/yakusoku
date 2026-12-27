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

package eu.kanade.presentation.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.home.AnimeCatalogCard
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicGenreChip
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.canonicalAnimeTransitionKey
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.math.PI
import kotlin.math.sin

// =============================================================================
// 1. Search Header & Interactive Input Module (Stitch 04-search-active)
// =============================================================================

@Composable
fun SearchInputField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onFilterClick: () -> Unit = {},
    isFilterActive: Boolean = false,
    isSearching: Boolean = false,
    modifier: Modifier = Modifier,
    onBackClick: (() -> Unit)? = null,
    placeholder: String = "Search anime, studios, or genres",
    autoFocus: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CinematicTokens.Surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBackClick != null) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = CinematicTokens.TextPrimary,
                    )
                }
            } else {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search",
                        tint = if (isFocused) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = CinematicTokens.BodyLargeStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = CinematicTokens.BodyLargeStyle.copy(
                        color = CinematicTokens.TextPrimary,
                    ),
                    cursorBrush = SolidColor(CinematicTokens.AccentGold),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            onSearch()
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { isFocused = it.isFocused },
                )
            }

            val motionEnabled = cinematicMotionEnabled()
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = if (motionEnabled) fadeIn(CinematicTokens.selectionFeedbackTween()) else EnterTransition.None,
                exit = if (motionEnabled) fadeOut(CinematicTokens.selectionFeedbackTween()) else ExitTransition.None,
            ) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = CinematicTokens.TextSecondary,
                    )
                }
            }

            IconButton(
                onClick = onFilterClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Filter options",
                    tint = if (isFilterActive) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                )
            }
        }
        if (isSearching) {
            SearchProgressBar(motionEnabled = cinematicMotionEnabled())
        } else {
            HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
        }
    }
}

@Composable
private fun SearchProgressBar(
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!motionEnabled) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(CinematicTokens.AccentGold.copy(alpha = 0.55f)),
        )
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "search_progress_sweep")
    val progress by infiniteTransition.animateFloat(
        initialValue = -0.38f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep_progress",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .background(CinematicTokens.Divider),
    ) {
        val trackWidthPx = constraints.maxWidth.toFloat()
        Box(
            modifier = Modifier
                .fillMaxWidth(0.38f)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = trackWidthPx * progress
                }
                .background(CinematicTokens.AccentGold),
        )
    }
}

// =============================================================================
// 2. Genre / Fast Category Filter Row
// =============================================================================

@Composable
fun SearchGenreFilterRow(
    selectedGenre: String,
    onSelectGenre: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val genres = remember {
        listOf(
            "All", "Action", "Romance", "Fantasy", "Sci-Fi", "Comedy", "Shonen", "Slice of Life", "Drama", "Mystery",
            "Supernatural",
        )
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(genres, key = { it }) { genre ->
            CinematicGenreChip(
                text = genre,
                selected = genre == selectedGenre,
                onClick = { onSelectGenre(genre) },
            )
        }
    }
}

// =============================================================================
// 3. Hairline-Separated Horizontal Result Rows (Stitch 04-search-active)
// =============================================================================

@Composable
fun SearchAnimeGrid(
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "search_header") {
            header()
        }
        items(
            items = items,
            key = { it.id },
        ) { item ->
            SearchResultRow(
                item = item,
                onClick = { onItemClick(item) },
            )
            HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
        }
    }
}

@Composable
fun SearchResultRow(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CinematicAsyncArtwork(
            transitionKey = canonicalAnimeTransitionKey(item.localAnimeId, item.anilistId?.toLong(), item.id),
            model = item.coverUrl,
            title = item.title,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            shape = CinematicTokens.ShapePoster,
            contentDescription = item.title,
            modifier = Modifier.width(56.dp),
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = CinematicTokens.BodyLargeStyle.copy(fontWeight = FontWeight.Medium),
                color = CinematicTokens.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(item.studio, item.year, item.format)
                .filter { it.isNotBlank() }
                .joinToString(", ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (item.localAnimeId != null) {
                Text(
                    text = "In library",
                    style = CinematicTokens.LabelTagStyle,
                    color = CinematicTokens.AccentGoldText,
                    modifier = Modifier.padding(top = 4.dp),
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
}

@Composable
fun SearchAnimeCard(item: HomeMediaItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimeCatalogCard(item, onClick, modifier)
}

// =============================================================================
// 4. Loading, Empty & Error States (Stitch 05-search-states)
// =============================================================================

@Composable
fun SearchLoadingSkeleton(
    modifier: Modifier = Modifier,
    statusText: String = "Searching…",
) {
    SearchWaitingState(statusText = statusText, modifier = modifier)
}

@Composable
fun SearchWaitingState(
    statusText: String = "Searching…",
    modifier: Modifier = Modifier,
) {
    val motionEnabled = cinematicMotionEnabled()
    val phase = if (motionEnabled) {
        val transition = rememberInfiniteTransition(label = "search_waiting_wave")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "waiting_phase",
        ).value
    } else {
        0f
    }

    val titleWidths = remember { listOf(0.78f, 0.62f, 0.72f, 0.58f, 0.68f, 0.52f) }
    val metaWidths = remember { listOf(0.48f, 0.36f, 0.44f, 0.34f, 0.42f, 0.30f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp),
    ) {
        // Compact animated waiting header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { dotIndex ->
                    val wave = if (motionEnabled) {
                        ((sin((phase * 2.0 * PI) - (dotIndex * 0.85)) + 1.0) / 2.0).toFloat()
                    } else {
                        0.65f
                    }
                    val dotAlpha = if (motionEnabled) 0.30f + 0.70f * wave else 0.65f
                    val dotScale = if (motionEnabled) 0.78f + 0.32f * wave else 1f
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .graphicsLayer {
                                alpha = dotAlpha
                                scaleX = dotScale
                                scaleY = dotScale
                            }
                            .clip(CircleShape)
                            .background(CinematicTokens.AccentGold),
                    )
                }
            }
            Text(
                text = statusText,
                style = CinematicTokens.LabelMediumStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)

        // 6 staggered shimmer result rows matching SearchResultRow geometry
        repeat(6) { index ->
            val rowAlpha = if (motionEnabled) {
                val wave = ((sin((phase * 2.0 * PI) - (index * 0.55)) + 1.0) / 2.0).toFloat()
                0.48f + 0.48f * wave
            } else {
                0.85f
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = rowAlpha }
                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .width(56.dp)
                        .height(80.dp),
                    shape = CinematicTokens.ShapePoster,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(titleWidths[index])
                            .height(14.dp),
                        shape = CinematicTokens.ShapeXSmall,
                    )
                    CinematicShimmerBox(
                        modifier = Modifier
                            .fillMaxWidth(metaWidths[index])
                            .height(10.dp),
                        shape = CinematicTokens.ShapeXSmall,
                    )
                }
            }
            HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
        }
    }
}

@Composable
fun SearchEmptyState(
    message: String = stringResource(AYMR.strings.search_no_results),
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = CinematicTokens.TextSecondary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = message.ifBlank { "No anime found" },
                style = CinematicTokens.SectionHeadingStyle,
                color = CinematicTokens.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Try another title, adjust active filters, or check another source.",
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                textAlign = TextAlign.Center,
            )
            if (onReset != null) {
                Spacer(modifier = Modifier.height(16.dp))
                CinematicSecondaryButton(
                    text = "Reset filters",
                    onClick = onReset,
                )
            }
        }
    }
}

@Composable
fun SearchErrorState(
    message: String,
    onRetry: () -> Unit,
    onSwitchSource: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = CinematicTokens.AccentGold,
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Search source unavailable",
                style = CinematicTokens.SectionHeadingStyle,
                color = CinematicTokens.TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            CinematicPrimaryButton(
                text = "Retry",
                onClick = onRetry,
            )
            if (onSwitchSource != null) {
                Spacer(modifier = Modifier.height(6.dp))
                CinematicTextButton(
                    text = "Switch source",
                    onClick = onSwitchSource,
                    contentColor = CinematicTokens.AccentGold,
                )
            }
        }
    }
}

@Composable
fun QuickSearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CinematicTokens.ShapeSmall,
        color = CinematicTokens.Surface,
        border = BorderStroke(
            1.dp,
            if (selected) CinematicTokens.AccentGold else CinematicTokens.Divider,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = CinematicTokens.LabelMediumStyle,
                color = if (selected) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                maxLines = 1,
            )
        }
    }
}
