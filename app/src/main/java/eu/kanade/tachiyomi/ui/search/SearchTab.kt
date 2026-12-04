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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import tachiyomi.core.common.preference.PreferenceStore
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Search
import androidx.compose.animation.togetherWith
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
import eu.kanade.presentation.search.SearchAnimeGrid
import eu.kanade.presentation.search.SearchEmptyState
import eu.kanade.presentation.search.SearchFilterSheet
import eu.kanade.presentation.search.SearchGenreFilterRow
import eu.kanade.presentation.search.SearchInputField
import eu.kanade.presentation.search.SearchLoadingSkeleton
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
        val showingSuggestions = state.query.isBlank() && state.filters.isEmpty
        val recentPreference = remember { Injekt.get<PreferenceStore>().getString("yakusoku_recent_searches", "[]") }
        var recentQueries by remember {
            mutableStateOf(runCatching { Json.decodeFromString<List<String>>(recentPreference.get()) }.getOrDefault(emptyList()))
        }
        fun rememberQuery(query: String) {
            val value = query.trim()
            if (value.isEmpty()) return
            recentQueries = (listOf(value) + recentQueries.filterNot { it.equals(value, ignoreCase = true) }).take(8)
            recentPreference.set(Json.encodeToString(recentQueries))
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            // Interactive Search Input Module
            SearchInputField(
                query = state.query,
                onQueryChange = screenModel::updateQuery,
                onSearch = {
                    rememberQuery(state.query)
                    screenModel.search()
                },
                onFilterClick = screenModel::openFilterSheet,
                isFilterActive = !state.filters.isEmpty,
            )

            // Active filters indicator bar
            ActiveFiltersRow(
                filters = state.filters,
                onRemoveFilter = screenModel::removeFilter,
                onClearAll = screenModel::resetFilters,
            )

            if (showingSuggestions && recentQueries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent searches", style = CinematicTokens.SectionHeadingStyle, modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        recentQueries = emptyList()
                        recentPreference.set("[]")
                    }) { Text("Clear") }
                }
                LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp)) {
                    items(recentQueries, key = { it }) { query ->
                        TextButton(onClick = {
                            screenModel.updateQuery(query)
                            screenModel.search()
                        }) { Text(query, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) }
                    }
                }
            }

            // Results Container
            Box(modifier = Modifier.fillMaxSize()) {
                val searchStateKey = when {
                    state.isLoading -> 0
                    state.error != null -> 1
                    displayedItems.isEmpty() -> 2
                    else -> 3
                }
                val motionEnabled = eu.kanade.presentation.theme.cinematicMotionEnabled()
                androidx.compose.animation.AnimatedContent(
                    targetState = searchStateKey,
                    transitionSpec = {
                        if (motionEnabled) {
                            androidx.compose.animation.fadeIn(animationSpec = androidx.compose.animation.core.tween(200))
                                .togetherWith(androidx.compose.animation.fadeOut(animationSpec = androidx.compose.animation.core.tween(150)))
                        } else {
                            androidx.compose.animation.EnterTransition.None
                                .togetherWith(androidx.compose.animation.ExitTransition.None)
                        }
                    },
                    label = "search_results_transition",
                    modifier = Modifier.fillMaxSize(),
                ) { key ->
                    when (key) {
                        0 -> {
                            SearchLoadingSkeleton()
                        }
                        1 -> {
                            eu.kanade.presentation.home.HomeErrorState(
                                message = "Couldn’t load search results.",
                                onRetry = screenModel::search,
                            )
                        }
                        2 -> {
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
                                onItemClick = {
                                    rememberQuery(state.query)
                                    screenModel.resolveAndOpenAnime(it, navigator)
                                },
                                header = {
                                    Text(
                                        text = if (showingSuggestions) "Suggestions" else "Results",
                                        style = CinematicTokens.SectionHeadingStyle,
                                        modifier = Modifier.padding(vertical = 6.dp),
                                    )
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
