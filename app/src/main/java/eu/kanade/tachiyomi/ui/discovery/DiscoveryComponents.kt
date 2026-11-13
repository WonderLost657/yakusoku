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

package eu.kanade.tachiyomi.ui.discovery

import eu.kanade.presentation.feedback.MediaFeedbackMenu
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicBadge
import eu.kanade.presentation.theme.CinematicBadgeVariant
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPosterPlaceholder
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.RatingBadge
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import java.util.Calendar

@Composable
fun DiscoveryCategoryChipsRow(
    selectedCategory: DiscoveryCategory,
    onCategorySelected: (DiscoveryCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(DiscoveryCategory.values()) { category ->
            val isSelected = category == selectedCategory
            CinematicFilterChip(
                selected = isSelected,
                onClick = { onCategorySelected(category) },
                label = category.displayName,
                modifier = Modifier.semantics {
                    role = Role.Tab
                    contentDescription = "${category.displayName} category, ${if (isSelected) "selected" else "not selected"}"
                },
            )
        }
    }
}

@Composable
fun DiscoverySubFilterRow(
    category: DiscoveryCategory,
    selectedGenre: String?,
    onGenreSelected: (String) -> Unit,
    selectedSeason: AnimeSeason?,
    selectedYear: Int?,
    onSeasonSelected: (AnimeSeason, Int) -> Unit,
    selectedStudio: String?,
    onStudioSelected: (String) -> Unit,
    totalCatalogCandidates: Int,
    isPersonalized: Boolean,
    modifier: Modifier = Modifier,
) {
    when (category) {
        DiscoveryCategory.GENRES -> {
            LazyRow(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(DiscoveryDefaults.GENRES) { genre ->
                    val isSelected = genre.equals(selectedGenre, ignoreCase = true)
                    SubFilterChip(
                        label = genre,
                        selected = isSelected,
                        onClick = { onGenreSelected(genre) },
                    )
                }
            }
        }
        DiscoveryCategory.SEASONAL -> {
            val currentYear = Calendar.getInstance().get(Calendar.YEAR)
            val years = listOf(currentYear, currentYear - 1, currentYear - 2)
            Column(modifier = modifier.fillMaxWidth()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(AnimeSeason.values()) { season ->
                        val isSelected = season == selectedSeason
                        SubFilterChip(
                            label = season.displayName,
                            selected = isSelected,
                            onClick = { onSeasonSelected(season, selectedYear ?: currentYear) },
                        )
                    }
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(years) { year ->
                        val isSelected = year == selectedYear
                        SubFilterChip(
                            label = year.toString(),
                            selected = isSelected,
                            onClick = { onSeasonSelected(selectedSeason ?: AnimeSeason.WINTER, year) },
                        )
                    }
                }
            }
        }
        DiscoveryCategory.STUDIOS -> {
            LazyRow(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(DiscoveryDefaults.STUDIOS) { studio ->
                    val isSelected = studio.equals(selectedStudio, ignoreCase = true)
                    SubFilterChip(
                        label = studio,
                        selected = isSelected,
                        onClick = { onStudioSelected(studio) },
                    )
                }
            }
        }
        DiscoveryCategory.RECOMMENDED -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = CinematicTokens.PrimaryCoral,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (isPersonalized) "Personalized for your watch taste" else "Popular catalog starter recommendations",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            color = CinematicTokens.TextSecondary,
                            fontWeight = FontWeight.Medium,
                        ),
                    )
                }
                if (totalCatalogCandidates > 0) {
                    CinematicBadge(
                        text = "$totalCatalogCandidates titles in pool",
                        variant = CinematicBadgeVariant.Neutral,
                    )
                }
            }
        }
        DiscoveryCategory.FRANCHISES -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.CollectionsBookmark,
                    contentDescription = null,
                    tint = CinematicTokens.PrimaryCoral,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Consolidated series, sequels, and canonical seasons",
                    style = CinematicTokens.LabelMediumStyle.copy(
                        color = CinematicTokens.TextSecondary,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
        else -> Unit
    }
}

@Composable
private fun SubFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (selected) CinematicTokens.PrimaryCoral.copy(alpha = 0.22f) else CinematicTokens.Surface
    val contentColor = if (selected) CinematicTokens.PrimaryCoral else CinematicTokens.TextSecondary
    val borderStroke = if (selected) BorderStroke(1.dp, CinematicTokens.PrimaryCoral) else BorderStroke(1.dp, CinematicTokens.SubtleBorder)

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "$label filter, ${if (selected) "active" else "inactive"}"
            },
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = borderStroke,
    ) {
        Text(
            text = label,
            style = CinematicTokens.LabelMediumStyle.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
            ),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun DiscoveryGridCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = "${item.title}, ${item.format ?: "Anime"}, score ${item.score ?: "unrated"}"
            },
    ) {
        CinematicPosterCard(
            modifier = Modifier.fillMaxWidth(),
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onClick,
            topBadge = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MediaFeedbackMenu(item)
                    if (item.score != null) {
                        RatingBadge(score = item.score)
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }
                    if (item.seriesGroup != null && item.seriesGroup.installments.size > 1) {
                        CinematicBadge(
                            text = "${item.seriesGroup.installments.size} Seasons",
                            variant = CinematicBadgeVariant.Secondary,
                        )
                    } else if (item.status != null) {
                        CinematicBadge(
                            text = item.status,
                            variant = CinematicBadgeVariant.Neutral,
                        )
                    }
                }
            },
            bottomOverlay = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item.year?.let {
                        Text(
                            text = it,
                            style = TextStyle(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CinematicTokens.TextPrimary,
                            ),
                        )
                    }
                    item.format?.let {
                        Text(
                            text = it,
                            style = TextStyle(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Normal,
                                color = CinematicTokens.TextSecondary,
                            ),
                        )
                    }
                }
            },
        ) {
            if (!item.coverUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.Medium,
                )
            } else {
                CinematicPosterPlaceholder(modifier = Modifier.fillMaxSize())
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = item.title,
            style = CinematicTokens.AnimeTitleSmallStyle.copy(fontSize = 13.sp),
            color = CinematicTokens.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (!item.explanation.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.explanation,
                style = CinematicTokens.LabelMediumStyle.copy(
                    fontSize = 11.sp,
                    color = CinematicTokens.PrimaryCoral,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else if (!item.studio.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.studio,
                style = CinematicTokens.LabelMediumStyle.copy(
                    fontSize = 11.sp,
                    color = CinematicTokens.TextMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else if (item.genres.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = item.genres.take(2).joinToString(" • "),
                style = CinematicTokens.LabelMediumStyle.copy(
                    fontSize = 11.sp,
                    color = CinematicTokens.TextMuted,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun DiscoveryAdaptiveGrid(
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    onLoadMore: () -> Unit,
    isPaginating: Boolean,
    hasNextPage: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    headerContent: (@Composable () -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    // Pagination trigger when scrolled near end
    val shouldLoadMore by remember(gridState, isPaginating, hasNextPage) {
        derivedStateOf {
            val totalItems = gridState.layoutInfo.totalItemsCount
            val lastVisibleItem = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            !isPaginating && hasNextPage && totalItems > 0 && lastVisibleItem >= totalItems - 4
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        state = gridState,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        if (headerContent != null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                headerContent()
            }
        }

        items(
            items = items,
            key = { it.id },
        ) { item ->
            DiscoveryGridCard(
                item = item,
                onClick = { onItemClick(item) },
            )
        }

        if (isPaginating) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = CinematicTokens.PrimaryCoral,
                        strokeWidth = 2.5.dp,
                    )
                }
            }
        }
    }
}

@Composable
fun DiscoveryLoadingSkeleton(
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(8) {
            Column(modifier = Modifier.fillMaxWidth()) {
                CinematicPosterPlaceholder(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(CinematicTokens.PosterAspectRatio)
                        .clip(CinematicTokens.ShapePoster),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(CinematicTokens.SurfaceContainerHighest),
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(CinematicTokens.SurfaceContainerHighest),
                )
            }
        }
    }
}
