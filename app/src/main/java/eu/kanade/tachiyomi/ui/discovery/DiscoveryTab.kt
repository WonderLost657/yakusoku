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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.search.SearchTab
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource

data object DiscoveryTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.Explore else Icons.Outlined.Explore
            return TabOptions(
                index = 1u,
                title = stringResource(MR.strings.browse),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Scroll or refresh
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { DiscoveryScreenModel() }
        val state by screenModel.state.collectAsState()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            PullRefresh(
                refreshing = false,
                enabled = !state.isLoading,
                onRefresh = { screenModel.refresh() },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    // Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Discover",
                                style = CinematicTokens.DisplayHeroStyle.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = CinematicTokens.TextPrimary,
                            )
                            Text(
                                text = "Explore anime, genres, seasons, and franchises",
                                style = CinematicTokens.LabelMediumStyle.copy(
                                    fontSize = 12.sp,
                                    color = CinematicTokens.TextSecondary,
                                ),
                            )
                        }

                        CinematicIconButton(
                            icon = Icons.Outlined.Search,
                            contentDescription = "Search",
                            onClick = { navigator.push(SearchTab()) },
                            size = 40.dp,
                            iconSize = 20.dp,
                            containerColor = CinematicTokens.SurfaceContainerHighest,
                            tint = CinematicTokens.TextPrimary,
                        )
                    }

                    // 1. Primary Category Chips
                    DiscoveryCategoryChipsRow(
                        selectedCategory = state.selectedCategory,
                        onCategorySelected = { screenModel.selectCategory(it) },
                    )

                    // 2. Dynamic Sub-filter (Genre, Season, Studio, etc.)
                    DiscoverySubFilterRow(
                        category = state.selectedCategory,
                        selectedGenre = state.selectedGenre,
                        onGenreSelected = { screenModel.selectGenre(it) },
                        selectedSeason = state.selectedSeason,
                        selectedYear = state.selectedYear,
                        onSeasonSelected = { s, y -> screenModel.selectSeason(s, y) },
                        selectedStudio = state.selectedStudio,
                        onStudioSelected = { screenModel.selectStudio(it) },
                        totalCatalogCandidates = state.totalCatalogCandidates,
                        isPersonalized = state.isPersonalized,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Content Area
                    val navBarPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    val bottomDockPadding = navBarPadding + 88.dp // Space for floating bottom dock

                    when {
                        state.isLoading -> {
                            DiscoveryLoadingSkeleton(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = bottomDockPadding),
                            )
                        }
                        state.error != null && state.items.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = bottomDockPadding),
                                contentAlignment = Alignment.Center,
                            ) {
                                CinematicErrorState(
                                    message = state.error ?: "Check your network connection and retry.",
                                    title = "Unable to load discovery",
                                    onRetry = { screenModel.refresh() },
                                )
                            }
                        }
                        state.items.isEmpty() -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = bottomDockPadding),
                                contentAlignment = Alignment.Center,
                            ) {
                                CinematicEmptyState(
                                    title = "No anime found",
                                    subtitle = "Try exploring another category, genre, or season.",
                                )
                            }
                        }
                        else -> {
                            DiscoveryAdaptiveGrid(
                                items = state.items,
                                onItemClick = { item ->
                                    screenModel.playOrResolveAnime(item, context, navigator)
                                },
                                onLoadMore = { screenModel.loadMore() },
                                isPaginating = state.isPaginating,
                                hasNextPage = state.hasNextPage,
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = bottomDockPadding,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
