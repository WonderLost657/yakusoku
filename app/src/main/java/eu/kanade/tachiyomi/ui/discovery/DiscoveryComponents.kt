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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.home.AnimeCatalogCard
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicArtworkFallback
import eu.kanade.presentation.theme.CinematicPosterPlaceholder
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import java.util.Calendar

@Composable
fun DiscoveryCategoryChipsRow(
    selectedCategory: DiscoveryCategory,
    onCategorySelected: (DiscoveryCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            items(DiscoveryCategory.values()) { category ->
                val isSelected = category == selectedCategory
                Column(
                    modifier = Modifier
                        .clickable { onCategorySelected(category) }
                        .heightIn(min = 48.dp)
                        .semantics {
                            role = Role.Tab
                            contentDescription =
                                "${category.displayName} category, ${if (isSelected) "selected" else "not selected"}"
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = category.displayName,
                        style = CinematicTokens.LabelLargeStyle,
                        color = if (isSelected) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    Box(
                        modifier = Modifier
                            .width(48.dp)
                            .height(2.dp)
                            .background(if (isSelected) CinematicTokens.AccentGold else Color.Transparent),
                    )
                }
            }
        }
        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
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
                contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(DiscoveryDefaults.GENRES) { genre ->
                    SubFilterChip(
                        label = genre,
                        selected = genre.equals(selectedGenre, ignoreCase = true),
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
                    contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(AnimeSeason.values()) { season ->
                        SubFilterChip(
                            label = season.displayName,
                            selected = season == selectedSeason,
                            onClick = { onSeasonSelected(season, selectedYear ?: currentYear) },
                        )
                    }
                }
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(years) { year ->
                        SubFilterChip(
                            label = year.toString(),
                            selected = year == selectedYear,
                            onClick = { onSeasonSelected(selectedSeason ?: AnimeSeason.WINTER, year) },
                        )
                    }
                }
            }
        }
        DiscoveryCategory.STUDIOS -> {
            LazyRow(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(DiscoveryDefaults.STUDIOS) { studio ->
                    SubFilterChip(
                        label = studio,
                        selected = studio.equals(selectedStudio, ignoreCase = true),
                        onClick = { onStudioSelected(studio) },
                    )
                }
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
    Surface(
        modifier = modifier
            .clip(CinematicTokens.ShapeSmall)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .semantics {
                role = Role.Button
                contentDescription = "$label filter, ${if (selected) "active" else "inactive"}"
            },
        shape = CinematicTokens.ShapeSmall,
        color = CinematicTokens.Surface,
        border = BorderStroke(
            1.dp,
            if (selected) CinematicTokens.AccentGold else CinematicTokens.Divider,
        ),
    ) {
        Text(
            text = label,
            style = CinematicTokens.LabelMediumStyle.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
            ),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

/**
 * Editorial Explore overview matching Stitch 03-explore.png:
 * 16:9 inset spotlight, 2-col Genres grid, 3-col 2:3 taste poster grid, ranked trending list.
 */
@Composable
fun ExploreEditorialFeed(
    spotlight: HomeMediaItem?,
    items: List<HomeMediaItem>,
    isPersonalized: Boolean,
    onItemClick: (HomeMediaItem) -> Unit,
    onGenreClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onItemDisplayed: ((HomeMediaItem, Int) -> Unit)? = null,
) {
    val spotlightItem = spotlight ?: items.firstOrNull()
    val remainingItems = items.filter { it.id != spotlightItem?.id }
    val tasteMatches = remainingItems.take(6)
    val additionalRecommendations = remainingItems.drop(6).take(4)
    // Recommendation exposure is attributed to the item's position in the full ranked list so
    // impressions and selections share one denominator even though the editorial layout groups
    // items into separate visual sections.
    val positionOf: (HomeMediaItem) -> Int = { item ->
        items.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: 0
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = CinematicTokens.OuterMarginPhone,
            end = CinematicTokens.OuterMarginPhone,
            top = 16.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // 1. Compact 16:9 Inset Editorial Spotlight
        if (spotlightItem != null) {
            item(key = "explore_spotlight") {
                LaunchedEffect(spotlightItem.id) {
                    onItemDisplayed?.invoke(spotlightItem, positionOf(spotlightItem))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onItemClick(spotlightItem) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(CinematicTokens.ShapePoster)
                            .border(1.dp, CinematicTokens.Divider, CinematicTokens.ShapePoster)
                            .background(CinematicTokens.Surface),
                    ) {
                        CinematicArtworkFallback(
                            title = spotlightItem.title,
                            modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
                            aspectRatio = 16f / 9f,
                            shape = CinematicTokens.ShapePoster,
                        )
                        AsyncImage(
                            model = spotlightItem.bannerUrl ?: spotlightItem.coverUrl,
                            contentDescription = spotlightItem.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        text = spotlightItem.title,
                        style = CinematicTokens.SectionHeadingStyle,
                        color = CinematicTokens.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    val meta = listOfNotNull(
                        "Featured",
                        spotlightItem.genres.take(2).joinToString(" · ").takeIf { it.isNotBlank() },
                    ).joinToString(", ")
                    Text(
                        text = meta,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    if (isPersonalized) {
                        spotlightItem.explanation?.takeIf { it.isNotBlank() }?.let { explanation ->
                            Text(
                                text = explanation,
                                style = CinematicTokens.BodySmallStyle,
                                color = CinematicTokens.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // 2. Genres 2-Column Typographic Grid
        item(key = "explore_genres") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Genres",
                    style = CinematicTokens.SectionHeadingStyle,
                    color = CinematicTokens.TextPrimary,
                )
                DiscoveryDefaults.GENRES.take(6).chunked(2).forEachIndexed { rowIndex, rowGenres ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowGenres.forEachIndexed { genreIndex, genre ->
                            Surface(
                                onClick = { onGenreClick(genre) },
                                shape = CinematicTokens.ShapeSmall,
                                color = if ((rowIndex + genreIndex) % 3 == 0) {
                                    CinematicTokens.AccentGold.copy(alpha = 0.08f)
                                } else if (rowIndex % 2 == 0) {
                                    CinematicTokens.ElevatedSurface
                                } else {
                                    CinematicTokens.Surface
                                },
                                border = BorderStroke(1.dp, CinematicTokens.Divider),
                                modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = genre,
                                        style = CinematicTokens.LabelLargeStyle,
                                        color = CinematicTokens.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = CinematicTokens.TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Taste-Matched 3-Column 2:3 Poster Grid
        if (tasteMatches.isNotEmpty()) {
            item(key = "explore_taste_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isPersonalized) "Matches your taste" else "Curated picks",
                        style = CinematicTokens.SectionHeadingStyle,
                        color = CinematicTokens.TextPrimary,
                    )
                    tasteMatches.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEach { item ->
                                LaunchedEffect(item.id) {
                                    onItemDisplayed?.invoke(item, positionOf(item))
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onItemClick(item) },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(CinematicTokens.PosterAspectRatio)
                                            .clip(CinematicTokens.ShapePoster)
                                            .border(1.dp, CinematicTokens.Divider, CinematicTokens.ShapePoster)
                                            .background(CinematicTokens.Surface),
                                    ) {
                                        CinematicArtworkFallback(
                                            title = item.title,
                                            modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
                                            aspectRatio = CinematicTokens.PosterAspectRatio,
                                        )
                                        AsyncImage(
                                            model = item.coverUrl,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    }
                                    Text(
                                        text = item.title,
                                        style = CinematicTokens.LabelMediumStyle,
                                        color = CinematicTokens.TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                    if (isPersonalized) {
                                        item.explanation?.takeIf { it.isNotBlank() }?.let { explanation ->
                                            Text(
                                                text = explanation,
                                                style = CinematicTokens.BodySmallStyle,
                                                color = CinematicTokens.TextSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(top = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 4. Remaining ranked recommendations
        if (additionalRecommendations.isNotEmpty()) {
            item(key = "explore_more_recommendations") {
                Column {
                    Text(
                        text = "More recommendations",
                        style = CinematicTokens.SectionHeadingStyle,
                        color = CinematicTokens.TextPrimary,
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                    HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                    additionalRecommendations.forEachIndexed { index, item ->
                        LaunchedEffect(item.id) {
                            onItemDisplayed?.invoke(item, positionOf(item))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onItemClick(item) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "${index + 8}",
                                style = CinematicTokens.SectionHeadingStyle.copy(fontFeatureSettings = "tnum"),
                                color = if (index == 0) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.width(20.dp),
                            )
                            Box(
                                modifier = Modifier
                                    .width(48.dp)
                                    .aspectRatio(3f / 4f)
                                    .clip(CinematicTokens.ShapeXSmall)
                                    .border(1.dp, CinematicTokens.Divider, CinematicTokens.ShapeXSmall)
                                    .background(CinematicTokens.Surface),
                            ) {
                                CinematicArtworkFallback(
                                    title = item.title,
                                    modifier = Modifier.fillMaxSize().clearAndSetSemantics {},
                                    aspectRatio = 3f / 4f,
                                    shape = CinematicTokens.ShapeXSmall,
                                )
                                AsyncImage(
                                    model = item.coverUrl,
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = CinematicTokens.LabelLargeStyle,
                                    color = CinematicTokens.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = listOfNotNull(item.studio, item.format, item.year)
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
                            }
                        }
                        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

@Composable
fun DiscoveryGridCard(item: HomeMediaItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimeCatalogCard(item, onClick, modifier)
}

@Composable
fun DiscoveryAdaptiveGrid(
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    onLoadMore: () -> Unit,
    isPaginating: Boolean,
    hasNextPage: Boolean,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 12.dp),
    headerContent: (@Composable () -> Unit)? = null,
    gridState: LazyGridState = rememberLazyGridState(),
) {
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
        columns = GridCells.Adaptive(minSize = 112.dp),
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
                    CinematicCircularProgressIndicator(
                        modifier = Modifier.size(28.dp),
                        color = CinematicTokens.AccentGold,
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
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(9) {
            Column(modifier = Modifier.fillMaxWidth()) {
                CinematicPosterPlaceholder(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(CinematicTokens.PosterAspectRatio)
                        .clip(CinematicTokens.ShapePoster),
                )
                Spacer(modifier = Modifier.height(6.dp))
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .height(14.dp),
                    shape = CinematicTokens.ShapeXSmall,
                )
            }
        }
    }
}
