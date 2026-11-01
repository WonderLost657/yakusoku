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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicShimmerBox
import eu.kanade.presentation.theme.CinematicSurface
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.RatingBadge
import eu.kanade.tachiyomi.ui.home.HomeMediaItem
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

// =============================================================================
// 1. Search Header & Interactive Input Module
// =============================================================================

@Composable
fun SearchInputField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onFilterClick: () -> Unit = {},
    isFilterActive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current

    Surface(
        shape = CinematicTokens.ShapeMedium,
        color = CinematicTokens.SurfaceContainer,
        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = "Search",
                tint = CinematicTokens.PrimaryCoral,
                modifier = Modifier.size(20.dp),
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search franchises, kanji, studios...",
                        style = CinematicTokens.BodyMediumStyle,
                        color = CinematicTokens.TextSecondary.copy(alpha = 0.7f),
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
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(CinematicTokens.PrimaryCoral),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            onSearch()
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (query.isNotEmpty()) {
                CinematicIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Clear",
                    onClick = { onQueryChange("") },
                    size = 28.dp,
                    iconSize = 16.dp,
                    containerColor = Color.Transparent,
                    tint = CinematicTokens.TextSecondary,
                )
            }

            // Subtle vertical separator
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(CinematicTokens.SurfaceContainerHighest),
            )

            // Filter button
            CinematicIconButton(
                icon = Icons.Outlined.Tune,
                contentDescription = "Filter",
                onClick = onFilterClick,
                size = 32.dp,
                iconSize = 17.dp,
                containerColor = if (isFilterActive) CinematicTokens.CoralContainer else CinematicTokens.SurfaceContainerHighest,
                tint = if (isFilterActive) CinematicTokens.PrimaryCoral else CinematicTokens.TextSecondary,
            )
        }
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
        listOf("All", "Action", "Romance", "Fantasy", "Sci-Fi", "Comedy", "Shonen", "Slice of Life", "Drama", "Mystery", "Supernatural")
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(genres, key = { it }) { genre ->
            val isSelected = (genre == selectedGenre)
            CinematicFilterChip(
                selected = isSelected,
                onClick = { onSelectGenre(genre) },
                label = genre,
            )
        }
    }
}

// =============================================================================
// 3. Consolidated Franchise State Banner & Explainer Box
// =============================================================================

@Composable
fun ConsolidatedFranchiseBanner(
    groupedCount: Int,
    franchiseCount: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        // Stitch Consolidated Clean View Banner
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CinematicTokens.SurfaceContainer,
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        )
                        Text(
                            text = "Live Match",
                            style = CinematicTokens.LabelMediumStyle.copy(
                                fontWeight = FontWeight.Bold,
                                color = CinematicTokens.TextPrimary,
                            ),
                        )
                        CinematicTag(
                            text = "$franchiseCount FRANCHISES",
                            backgroundColor = CinematicTokens.SecondaryContainer,
                            textColor = CinematicTokens.OnSecondaryContainer,
                        )
                    }
                }

                Text(
                    text = "Catalog Clean View is active. Sequels, movies, and spin-offs are grouped into unified series hubs.",
                    style = CinematicTokens.BodySmallStyle.copy(
                        fontSize = 11.5.sp,
                        color = CinematicTokens.TextSecondary,
                        lineHeight = 16.sp,
                    ),
                )
            }
        }
    }
}

// =============================================================================
// 4. 2-Column Consolidated Poster Grid
// =============================================================================

@Composable
fun SearchAnimeGrid(
    items: List<HomeMediaItem>,
    onItemClick: (HomeMediaItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(
            items = items,
            key = { it.id },
        ) { item ->
            SearchAnimeCard(
                item = item,
                onClick = { onItemClick(item) },
            )
        }

        item {
            Spacer(modifier = Modifier.height(96.dp))
        }
    }
}

@Composable
fun SearchAnimeCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val group = item.seriesGroup
    val isGrouped = group != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        CinematicPosterCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onClick,
            topBadge = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isGrouped) {
                        CinematicTag(
                            text = "✨ Master",
                            backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }

                    if (!item.score.isNullOrBlank()) {
                        RatingBadge(score = item.score)
                    }
                }
            },
            bottomOverlay = {
                if (isGrouped) {
                    val tvSeasons = group.installments.size
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CinematicTag(
                            text = if (tvSeasons > 1) "$tvSeasons Seasons" else "1 Season",
                            backgroundColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.85f),
                            textColor = CinematicTokens.TextPrimary,
                        )
                        if (!item.score.isNullOrBlank()) {
                            CinematicTag(
                                text = "★ ${item.score}",
                                backgroundColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                } else {
                    val formatBadge = item.format ?: "TV"
                    CinematicTag(
                        text = formatBadge.uppercase(),
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        textColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            },
        ) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Title
        Text(
            text = item.title,
            style = CinematicTokens.AnimeTitleMediumStyle.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        // Japanese title in PrimaryCoral if available
        val japaneseTitle = item.alternateTitles.firstOrNull { alt ->
            alt.any { c -> c in '\u3040'..'\u30ff' || c in '\u4e00'..'\u9faf' }
        }
        if (!japaneseTitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = japaneseTitle,
                style = CinematicTokens.JapaneseSubtitleStyle.copy(
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Subtitle: Genres
        val subtitle = if (item.genres.isNotEmpty()) item.genres.take(3).joinToString(" • ") else listOfNotNull(item.format, item.year).joinToString(" • ")
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(
                    fontSize = 10.sp,
                    color = CinematicTokens.TextSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// =============================================================================
// 5. Suggestions & Trending Tray
// =============================================================================

@Composable
fun SearchSuggestionsTray(
    onSelectQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trendingFranchises = remember {
        listOf(
            "Classroom of the Elite",
            "Attack on Titan",
            "Demon Slayer",
            "Jujutsu Kaisen",
            "Solo Leveling",
            "Frieren",
            "Bleach",
            "DanDaDan",
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = CinematicTokens.PrimaryCoral,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Popular Franchises",
                style = CinematicTokens.SectionHeadingStyle.copy(fontSize = 15.sp),
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(trendingFranchises, key = { it }) { title ->
                CinematicSecondaryButton(
                    text = title,
                    onClick = { onSelectQuery(title) },
                    shape = CinematicTokens.ShapePill,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

// =============================================================================
// 6. Loading Skeleton & Empty States
// =============================================================================

@Composable
fun SearchLoadingSkeleton(modifier: Modifier = Modifier) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(6) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(CinematicTokens.PosterAspectRatio),
                    shape = CinematicTokens.ShapePoster,
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(14.dp),
                )
                CinematicShimmerBox(
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(12.dp),
                )
            }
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
            .padding(32.dp),
    ) {
        CinematicSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = CinematicTokens.ShapeLarge,
            backgroundColor = CinematicTokens.SurfaceContainer,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = CinematicTokens.PrimaryCoral,
                    modifier = Modifier.size(44.dp),
                )

                Text(
                    text = message,
                    style = CinematicTokens.AnimeTitleMediumStyle,
                    color = CinematicTokens.TextPrimary,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "Try searching for another anime title, Japanese alternate name, or character.",
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    textAlign = TextAlign.Center,
                )

                if (onReset != null) {
                    CinematicPrimaryButton(
                        text = "Reset Search",
                        onClick = onReset,
                    )
                }
            }
        }
    }
}
