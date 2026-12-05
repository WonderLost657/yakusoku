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

package eu.kanade.tachiyomi.ui.home

import eu.kanade.presentation.home.openHomeSettings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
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
import eu.kanade.presentation.home.AnimeContentRail
import eu.kanade.presentation.home.AnimeHeroBanner
import eu.kanade.presentation.home.AnimeRankedContentRail
import eu.kanade.presentation.home.AnimeSpotlightCarousel
import eu.kanade.presentation.home.ContinueWatchingRail
import eu.kanade.presentation.home.HomeErrorState
import eu.kanade.presentation.home.HomeLoadingSkeleton
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.search.SearchTab
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource

data object HomeTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.Home else Icons.Outlined.Home
            return TabOptions(
                index = 0u,
                title = stringResource(AYMR.strings.label_home),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Scroll to top or refresh
    }

    @Composable
    override fun Content() {
        val scope = rememberCoroutineScope()
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val screenModel = rememberScreenModel { HomeScreenModel() }
        val state by screenModel.state.collectAsState()
        val heroLabel: (eu.kanade.tachiyomi.ui.home.HomeMediaItem) -> String = { item ->
            val progress = state.continueWatching.firstOrNull { it.animeId == item.localAnimeId }
            if (progress != null) "Resume E${progress.episodeNumber.toInt()}" else "Watch"
        }

        val scrollState = androidx.compose.foundation.lazy.rememberLazyListState()
        val hasResumeItems = state.continueWatching.isNotEmpty()
        val hasFeaturedAnime = state.heroItem != null || state.spotlight.isNotEmpty()
        val headerOpaque by androidx.compose.runtime.remember(scrollState, hasFeaturedAnime, hasResumeItems) {
            androidx.compose.runtime.derivedStateOf {
                hasResumeItems || !hasFeaturedAnime || scrollState.firstVisibleItemIndex > 0
            }
        }
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding(),
        ) {
            PullRefresh(
                refreshing = state.isRefreshing,
                enabled = !state.isLoading,
                onRefresh = { screenModel.loadData(refresh = true) },
                indicatorPadding = PaddingValues(top = 56.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && !hasFeaturedAnime && !hasResumeItems -> {
                        HomeLoadingSkeleton(Modifier.padding(top = 64.dp))
                    }
                    state.error != null && !hasFeaturedAnime && !hasResumeItems -> {
                        HomeErrorState(
                            message = state.error!!,
                            modifier = Modifier.padding(top = 64.dp),
                            onRetry = { screenModel.loadData(refresh = true) },
                        )
                    }
                    else -> {
                        val bottomClearance = 24.dp
                        LazyColumn(
                            state = scrollState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(
                                top = if (!hasFeaturedAnime || hasResumeItems) 64.dp else 0.dp,
                                bottom = bottomClearance,
                            ),
                        ) {
                            if (hasResumeItems) {
                                item(key = "continue_watching") {
                                    ContinueWatchingRail(
                                        items = state.continueWatching,
                                        onItemClick = { item ->
                                            screenModel.resumePlayback(item, context, navigator)
                                        },
                                        onResumeClick = { item ->
                                            screenModel.resumePlayback(item, context, navigator)
                                        },
                                        onLongClick = { item ->
                                            screenModel.openAnimeDetails(item.animeId, navigator)
                                        },
                                    )
                                }
                            }

                            if (state.spotlight.isNotEmpty()) {
                                item(key = "spotlight_carousel") {
                                    AnimeSpotlightCarousel(
                                        playLabel = heroLabel,
                                        items = state.spotlight,
                                        onPlayClick = { item ->
                                            screenModel.playOrResolveAnime(item, context, navigator)
                                        },
                                        onDetailsClick = { item ->
                                            screenModel.resolveAndOpenAnime(item, navigator)
                                        },
                                    )
                                }
                            } else if (state.heroItem != null) {
                                item(key = "hero") {
                                    AnimeHeroBanner(
                                        playLabel = heroLabel(state.heroItem!!),
                                        item = state.heroItem!!,
                                        onPlayClick = {
                                            screenModel.playOrResolveAnime(state.heroItem!!, context, navigator)
                                        },
                                        onDetailsClick = {
                                            screenModel.resolveAndOpenAnime(state.heroItem!!, navigator)
                                        },
                                    )
                                }
                            }

                            // 2b. Library / Watchlist Shortcuts
                            if (state.libraryShortcuts.isNotEmpty()) {
                                item(key = "library_shortcuts") {
                                    AnimeContentRail(
                                        title = stringResource(MR.strings.label_library),
                                        items = state.libraryShortcuts,
                                        onItemClick = { item ->
                                            if (item.localAnimeId != null) {
                                                screenModel.openAnimeDetails(item.localAnimeId, navigator)
                                            } else {
                                                screenModel.resolveAndOpenAnime(item, navigator)
                                            }
                                        },
                                    )
                                }
                            }

                            // 3. Recommended for You (Personalized or Discovery)
                            if (state.recommended.isNotEmpty()) {
                                item(key = "recommended") {
                                    AnimeContentRail(
                                        title = if (state.isPersonalizedRecommendation) "For You" else "Discover something new",
                                        items = state.recommended,
                                        onItemClick = { item ->
                                            screenModel.resolveAndOpenAnime(item, navigator)
                                        },
                                        showExplanation = false,
                                    )
                                }
                            }

                            // 4. Trending This Season
                            if (state.trending.isNotEmpty()) {
                                item(key = "trending") {
                                    AnimeContentRail(
                                        title = stringResource(AYMR.strings.home_trending_now),
                                        items = state.trending,
                                        onItemClick = { item ->
                                            screenModel.resolveAndOpenAnime(item, navigator)
                                        },
                                    )
                                }
                            }

                            // 5. Top Rated / Popular Anime (Ranked numbers)
                            if (state.popular.isNotEmpty()) {
                                item(key = "popular") {
                                    AnimeRankedContentRail(
                                        title = stringResource(AYMR.strings.home_popular),
                                        items = state.popular,
                                        onItemClick = { item ->
                                            screenModel.resolveAndOpenAnime(item, navigator)
                                        },
                                    )
                                }
                            }

                            // 6. New Releases
                            if (state.newReleases.isNotEmpty()) {
                                item(key = "new_releases") {
                                    AnimeContentRail(
                                        title = stringResource(AYMR.strings.home_new_releases),
                                        items = state.newReleases,
                                        onItemClick = { item ->
                                            screenModel.resolveAndOpenAnime(item, navigator)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            eu.kanade.presentation.home.HomeHeader(
                onSettings = { navigator.openHomeSettings() },
                solidBackground = headerOpaque,
            )
        }
    }
}
