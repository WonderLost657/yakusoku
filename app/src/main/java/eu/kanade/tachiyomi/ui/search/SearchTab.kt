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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.schedule.ScheduleLoadingSkeleton
import eu.kanade.presentation.search.SearchAnimeGrid
import eu.kanade.presentation.search.SearchEmptyState
import eu.kanade.presentation.search.SearchInputField
import eu.kanade.presentation.util.Tab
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
        ) {
            SearchInputField(
                query = state.query,
                onQueryChange = screenModel::updateQuery,
                onSearch = screenModel::search,
            )

            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    state.isLoading -> {
                        ScheduleLoadingSkeleton()
                    }
                    state.results.isEmpty() -> {
                        if (state.error != null) {
                            SearchEmptyState(message = state.error!!)
                        } else {
                            SearchEmptyState()
                        }
                    }
                    else -> {
                        SearchAnimeGrid(
                            items = state.results,
                            onItemClick = { screenModel.resolveAndOpenAnime(it, navigator) },
                        )
                    }
                }
            }
        }
    }
}
