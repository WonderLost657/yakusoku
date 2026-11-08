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

package eu.kanade.tachiyomi.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.search.ActiveFiltersRow
import eu.kanade.presentation.search.ConsolidatedFranchiseBanner
import eu.kanade.presentation.search.SearchAnimeGrid
import eu.kanade.presentation.search.SearchEmptyState
import eu.kanade.presentation.search.SearchFilterSheet
import eu.kanade.presentation.search.SearchGenreFilterRow
import eu.kanade.presentation.search.SearchInputField
import eu.kanade.presentation.search.SearchLoadingSkeleton
import eu.kanade.presentation.search.SearchSuggestionsTray
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

data class SearchTab(
    val initialQuery: String = "",
) : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.Search else Icons.Outlined.Search
            return TabOptions(
                index = 2u,
                title = stringResource(MR.strings.action_search),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Clear or refocus
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val screenModel = rememberScreenModel { SearchScreenModel(initialQuery = initialQuery) }
        val state by screenModel.state.collectAsState()

        val displayedItems = state.results
        val groupedItems = remember(displayedItems) {
            displayedItems.filter { it.seriesGroup != null }
        }
        val activeGenre = state.filters.genres.firstOrNull() ?: "All"

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        ) {
            // Streamlined Streaming Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Explore",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "探す",
                        style = CinematicTokens.JapaneseSubtitleStyle.copy(
                            fontSize = 12.sp,
                            color = CinematicTokens.PrimaryCoral.copy(alpha = 0.85f),
                        ),
                    )
                }

                if (!state.filters.isEmpty) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(CinematicTokens.CoralContainer)
                            .border(BorderStroke(1.dp, CinematicTokens.PrimaryCoral.copy(alpha = 0.5f)), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "FILTER ACTIVE",
                            style = CinematicTokens.LabelTagStyle.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CinematicTokens.PrimaryCoral,
                                letterSpacing = 0.8.sp,
                            ),
                        )
                    }
                }
            }

            // Interactive Search Input Module
            SearchInputField(
                query = state.query,
                onQueryChange = screenModel::updateQuery,
                onSearch = screenModel::search,
                onFilterClick = screenModel::openFilterSheet,
                isFilterActive = !state.filters.isEmpty,
            )

            // Active filters indicator bar
            ActiveFiltersRow(
                filters = state.filters,
                onRemoveFilter = screenModel::removeFilter,
                onClearAll = screenModel::resetFilters,
            )

            // Fast Genre / Category Filter Row
            SearchGenreFilterRow(
                selectedGenre = activeGenre,
                onSelectGenre = { genre ->
                    if (genre == "All") {
                        screenModel.applyFilters(state.filters.copy(genres = emptySet()))
                    } else {
                        screenModel.toggleGenre(genre)
                    }
                },
            )

            // Consolidated Franchise Metrics Banner & Explainer Box
            if (groupedItems.isNotEmpty()) {
                val franchiseCount = groupedItems.size
                val seasonalCount = groupedItems.sumOf { it.seriesGroup?.installments?.size ?: 1 }
                ConsolidatedFranchiseBanner(
                    groupedCount = seasonalCount,
                    franchiseCount = franchiseCount,
                )
            }

            // Suggestions tray when query is empty and no filters
            if (state.query.isBlank() && state.filters.isEmpty && !state.isLoading) {
                SearchSuggestionsTray(
                    onSelectQuery = { franchise ->
                        screenModel.updateQuery(franchise)
                    },
                )
            }

            // Results Container
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading -> {
                        SearchLoadingSkeleton()
                    }
                    displayedItems.isEmpty() -> {
                        SearchEmptyState(
                            message = state.error ?: "No anime results found",
                            onReset = {
                                screenModel.resetFilters()
                                screenModel.updateQuery("")
                            },
                        )
                    }
                    else -> {
                        SearchAnimeGrid(
                            items = displayedItems,
                            onItemClick = { screenModel.resolveAndOpenAnime(it, navigator) },
                        )
                    }
                }
            }
        }

        if (state.isFilterSheetOpen) {
            SearchFilterSheet(
                filters = state.filters,
                onApply = screenModel::applyFilters,
                onReset = screenModel::resetFilters,
                onDismiss = screenModel::closeFilterSheet,
            )
        }
    }
}
