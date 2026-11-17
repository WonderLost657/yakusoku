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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.theme.CinematicBottomSheetDragHandle
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.search.AnimeSearchFilters
import eu.kanade.tachiyomi.ui.search.FilterCategory
import eu.kanade.tachiyomi.ui.search.SearchFilterState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchFilterSheet(
    filters: SearchFilterState,
    onApply: (SearchFilterState) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftFilters by remember(filters) { mutableStateOf(filters) }

    AdaptiveSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .border(
                    width = 1.dp,
                    brush = CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f),
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                )
                .background(CinematicTokens.DeepMidnight.copy(alpha = 0.96f))
                .navigationBarsPadding(),
        ) {
            CinematicBottomSheetDragHandle(
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Search Filters",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            ),
                            color = CinematicTokens.TextPrimary,
                        )
                        if (draftFilters.activeFilterCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "(${draftFilters.activeFilterCount})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = CinematicTokens.PrimaryCoral,
                            )
                        }
                    }
                    Text(
                        text = "Customize provider discovery and rankings",
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                    )
                }

                if (draftFilters.activeFilterCount > 0) {
                    TextButton(
                        onClick = { draftFilters = SearchFilterState() },
                    ) {
                        Text(
                            text = "Reset",
                            color = CinematicTokens.PrimaryCoral,
                            style = CinematicTokens.LabelMediumStyle,
                        )
                    }
                }

                CinematicIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 32.dp,
                    iconSize = 18.dp,
                    containerColor = CinematicTokens.SurfaceContainerHighest,
                    tint = CinematicTokens.TextSecondary,
                )
            }

            // Scrollable filter categories
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // 1. Sort Order
                FilterSection(title = "Sort Order") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.SORTS.forEach { (display, id) ->
                            val isSelected = draftFilters.sort == id
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.copy(sort = id)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 2. Format / Type
                FilterSection(title = "Type & Format") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.TYPES.forEach { (display, _) ->
                            val isSelected = display in draftFilters.types
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.TYPE, display)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 3. Status
                FilterSection(title = "Status") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.STATUSES.forEach { (display, _) ->
                            val isSelected = display in draftFilters.statuses
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.STATUS, display)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 4. Language / Audio
                FilterSection(title = "Audio & Language") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.LANGUAGES.forEach { (display, _) ->
                            val isSelected = display in draftFilters.languages
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.LANGUAGE, display)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 5. Season
                FilterSection(title = "Broadcast Season") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.SEASONS.forEach { (display, _) ->
                            val isSelected = display in draftFilters.seasons
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.SEASON, display)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 6. Year (Most recent 16 years)
                FilterSection(title = "Release Year") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.YEARS.take(16).forEach { (display, _) ->
                            val isSelected = display in draftFilters.years
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.YEAR, display)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 7. Age Rating
                FilterSection(title = "Age Rating") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.RATINGS.forEach { (display, _) ->
                            val isSelected = display in draftFilters.ratings
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.RATING, display)
                                },
                                label = display,
                            )
                        }
                    }
                }

                // 8. Genres
                FilterSection(title = "Genres") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AnimeSearchFilters.GENRES.forEach { (display, _) ->
                            val isSelected = display in draftFilters.genres
                            CinematicFilterChip(
                                selected = isSelected,
                                onClick = {
                                    draftFilters = draftFilters.withToggled(FilterCategory.GENRE, display)
                                },
                                label = display,
                            )
                        }
                    }
                }
            }

            // Bottom CTA actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        brush = CinematicTokens.specularBorderBrush(highlightAlpha = 0.25f, baseAlpha = 0.05f),
                        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    )
                    .background(CinematicTokens.GlassSurface)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicSecondaryButton(
                    text = "Clear All",
                    onClick = {
                        draftFilters = SearchFilterState()
                        onReset()
                    },
                    modifier = Modifier.weight(1f),
                )

                val ctaText = if (draftFilters.activeFilterCount > 0) {
                    "Apply (${draftFilters.activeFilterCount})"
                } else {
                    "Apply"
                }

                CinematicPrimaryButton(
                    text = ctaText,
                    onClick = { onApply(draftFilters) },
                    modifier = Modifier.weight(2f),
                )
            }
        }
    }
}

@Composable
private fun FilterSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title.uppercase(),
            style = CinematicTokens.LabelTagStyle.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            ),
            color = CinematicTokens.TextSecondary,
        )
        content()
    }
}
