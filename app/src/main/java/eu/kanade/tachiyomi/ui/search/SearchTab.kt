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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.NorthWest
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.search.ActiveFiltersRow
import eu.kanade.presentation.search.QuickSearchFilterChip
import eu.kanade.presentation.search.SearchAnimeGrid
import eu.kanade.presentation.search.SearchEmptyState
import eu.kanade.presentation.search.SearchErrorState
import eu.kanade.presentation.search.SearchFilterSheet
import eu.kanade.presentation.search.SearchInputField
import eu.kanade.presentation.search.SearchLoadingSkeleton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.home.HomeScreen
import kotlinx.serialization.json.Json
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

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
        val showingSuggestions = state.query.isBlank() && state.filters.isEmpty
        val recentPreference = remember { Injekt.get<PreferenceStore>().getString("yakusoku_recent_searches", "[]") }
        var recentQueries by remember {
            mutableStateOf(
                runCatching { Json.decodeFromString<List<String>>(recentPreference.get()) }
                    .getOrDefault(emptyList()),
            )
        }
        fun rememberQuery(query: String) {
            val value = query.trim()
            if (value.isEmpty()) return
            recentQueries = (listOf(value) + recentQueries.filterNot { it.equals(value, ignoreCase = true) }).take(8)
            recentPreference.set(Json.encodeToString(recentQueries))
        }

        val maxWidth = recommendedContentMaxWidth()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top +
                            WindowInsetsSides.Horizontal,
                    ),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                SearchInputField(
                    query = state.query,
                    onQueryChange = screenModel::updateQuery,
                    onSearch = {
                        rememberQuery(state.query)
                        screenModel.search()
                    },
                    onFilterClick = screenModel::openFilterSheet,
                    isFilterActive = !state.filters.isEmpty,
                    isSearching = state.isLoading,
                    onBackClick = {
                        if (navigator.canPop) {
                            navigator.pop()
                        } else {
                            navigator.replaceAll(HomeScreen)
                        }
                    },
                )

                // Quick filter strip matching Stitch 04-search-active
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CinematicTokens.Canvas),
                    contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item("sources") {
                        QuickSearchFilterChip(
                            label = "All sources",
                            selected = false,
                            onClick = { navigator.push(BrowseTab) },
                        )
                    }
                    item("dub") {
                        val dubSelected = "Dubbed" in state.filters.languages
                        QuickSearchFilterChip(
                            label = "English dub",
                            selected = dubSelected,
                            onClick = {
                                screenModel.applyFilters(state.filters.withToggled(FilterCategory.LANGUAGE, "Dubbed"))
                            },
                        )
                    }
                    item("tv") {
                        val tvSelected = "TV" in state.filters.types
                        QuickSearchFilterChip(
                            label = "TV",
                            selected = tvSelected,
                            onClick = {
                                screenModel.applyFilters(state.filters.withToggled(FilterCategory.TYPE, "TV"))
                            },
                        )
                    }
                    item("sort") {
                        val sortDisplay = AnimeSearchFilters.SORTS
                            .firstOrNull { it.second == state.filters.sort }?.first
                            ?: "Relevance"
                        QuickSearchFilterChip(
                            label = "Sort: $sortDisplay",
                            selected = state.filters.sort !=
                                AnimeSearchFilters.SORTS.first().second,
                            onClick = screenModel::openFilterSheet,
                        )
                    }
                }
                HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)

                ActiveFiltersRow(
                    filters = state.filters,
                    onRemoveFilter = screenModel::removeFilter,
                    onClearAll = screenModel::resetFilters,
                )

                // Recent searches inline row
                if (recentQueries.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Recent searches",
                                style = CinematicTokens.LabelMediumStyle,
                                color = CinematicTokens.TextSecondary,
                            )
                            CinematicTextButton(
                                text = "Clear",
                                onClick = {
                                    recentQueries = emptyList()
                                    recentPreference.set("[]")
                                },
                                contentColor = CinematicTokens.AccentGold,
                            )
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            itemsIndexed(recentQueries, key = { _, q -> q }) { index, query ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                screenModel.submitQuery(query)
                                            }
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        Text(
                                            text = query,
                                            style = CinematicTokens.BodyMediumStyle,
                                            color = CinematicTokens.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (index < recentQueries.lastIndex) {
                                        Text(
                                            text = "•",
                                            style = CinematicTokens.BodySmallStyle,
                                            color = CinematicTokens.Divider,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Live query suggestion row when user is typing and top result differs from typed query
                val topSuggestion = displayedItems.firstOrNull()?.title
                if (state.query.isNotBlank() &&
                    !topSuggestion.isNullOrBlank() &&
                    !topSuggestion.equals(
                        state.query.trim(),
                        ignoreCase = true,
                    )
                ) {
                    HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable {
                                rememberQuery(topSuggestion)
                                screenModel.submitQuery(topSuggestion)
                            }
                            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = CinematicTokens.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = topSuggestion,
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Outlined.NorthWest,
                            contentDescription = null,
                            tint = CinematicTokens.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    val searchStateKey = when {
                        state.isLoading && displayedItems.isEmpty() -> 0
                        state.error != null -> 1
                        displayedItems.isEmpty() -> 2
                        else -> 3
                    }
                    val motionEnabled = cinematicMotionEnabled()
                    val refiningAlpha by animateFloatAsState(
                        targetValue = if (state.isLoading && displayedItems.isNotEmpty()) 0.6f else 1f,
                        animationSpec = if (motionEnabled) {
                            CinematicTokens.selectionFeedbackTween()
                        } else {
                            androidx.compose.animation.core.snap()
                        },
                        label = "search_refining_alpha",
                    )
                    AnimatedContent(
                        targetState = searchStateKey,
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(animationSpec = CinematicTokens.tabEnterTween())
                                    .togetherWith(fadeOut(animationSpec = CinematicTokens.tabExitTween()))
                            } else {
                                EnterTransition.None.togetherWith(ExitTransition.None)
                            }
                        },
                        label = "search_results_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { key ->
                        when (key) {
                            0 -> SearchLoadingSkeleton(statusText = "Searching anime…")
                            1 -> SearchErrorState(
                                message = state.error
                                    ?: "Could not connect to search source. Check your network or switch sources.",
                                onRetry = { screenModel.search(force = true) },
                                onSwitchSource = { navigator.push(BrowseTab) },
                            )
                            2 -> SearchEmptyState(
                                message = "No anime found",
                                onReset = {
                                    screenModel.resetFilters()
                                    screenModel.updateQuery("")
                                },
                            )
                            else -> SearchAnimeGrid(
                                items = displayedItems,
                                onItemClick = {
                                    rememberQuery(state.query)
                                    screenModel.resolveAndOpenAnime(it, navigator)
                                },
                                modifier = Modifier.graphicsLayer { alpha = refiningAlpha },
                                header = {
                                    Column {
                                        Text(
                                            text = if (showingSuggestions) "Suggestions" else "Results",
                                            style = CinematicTokens.SectionHeadingStyle,
                                            color = CinematicTokens.TextPrimary,
                                            modifier = Modifier.padding(
                                                horizontal = CinematicTokens.OuterMarginPhone,
                                                vertical = 12.dp,
                                            ),
                                        )
                                        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                                    }
                                },
                            )
                        }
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
