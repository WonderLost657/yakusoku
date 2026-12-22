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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicErrorState
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.browse.BrowseTab
import eu.kanade.tachiyomi.ui.search.SearchTab
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.presentation.core.components.material.PullRefresh

data object DiscoveryTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.Explore else Icons.Outlined.Explore
            return TabOptions(
                index = 1u,
                title = androidx.compose.ui.res.stringResource(R.string.nav_explore),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Scroll or refresh
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val tabs = LocalTabNavigator.current
        val context = LocalContext.current
        val screenModel = rememberScreenModel { DiscoveryScreenModel() }
        val state by screenModel.state.collectAsState()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
        ) {
            PullRefresh(
                refreshing = false,
                enabled = !state.isLoading,
                onRefresh = { screenModel.refresh() },
            ) {
                val maxWidth = recommendedContentMaxWidth()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone)
                                .padding(top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = androidx.compose.ui.res.stringResource(R.string.nav_explore),
                                style = CinematicTokens.ScreenHeadingStyle,
                                color = CinematicTokens.TextPrimary,
                            )
                            CinematicTextButton(
                                text = "Sources",
                                onClick = { navigator.push(BrowseTab) },
                            )
                        }

                        Surface(
                            onClick = { navigator.push(SearchTab()) },
                            shape = CinematicTokens.ShapeCard,
                            color = CinematicTokens.Surface,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinematicTokens.OuterMarginPhone)
                                .padding(bottom = 8.dp)
                                .heightIn(min = 48.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = CinematicTokens.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Search anime, studios, or sources",
                                    style = CinematicTokens.BodyMediumStyle,
                                    color = CinematicTokens.TextSecondary,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { navigator.push(SearchTab()) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = "Filter",
                                        tint = CinematicTokens.TextSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        DiscoveryCategoryChipsRow(
                            selectedCategory = state.selectedCategory,
                            onCategorySelected = { screenModel.selectCategory(it) },
                        )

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

                        val bottomDockPadding = 24.dp + LocalFloatingPillPadding.current
                        val motionEnabled = cinematicMotionEnabled()

                        AnimatedContent(
                            targetState = state.selectedCategory,
                            transitionSpec = {
                                if (motionEnabled) {
                                    fadeIn(animationSpec = CinematicTokens.tabEnterTween())
                                        .togetherWith(fadeOut(animationSpec = CinematicTokens.tabExitTween()))
                                } else {
                                    EnterTransition.None.togetherWith(ExitTransition.None)
                                }
                            },
                            label = "discovery_category_transition",
                            modifier = Modifier.fillMaxSize(),
                        ) { category ->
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
                                category == DiscoveryCategory.RECOMMENDED -> {
                                    ExploreEditorialFeed(
                                        spotlight = state.spotlightHero,
                                        items = state.items,
                                        isPersonalized = state.isPersonalized,
                                        onItemClick = { item ->
                                            screenModel.playOrResolveAnime(
                                                item,
                                                context,
                                                navigator,
                                                resumePlayback = false,
                                            )
                                        },
                                        onGenreClick = { genre ->
                                            screenModel.selectCategory(DiscoveryCategory.GENRES)
                                            screenModel.selectGenre(genre)
                                        },
                                        onItemDisplayed = { item, index ->
                                            if (tabs.current.key == key) {
                                                screenModel.onRecommendationItemDisplayed(
                                                    item,
                                                    index,
                                                )
                                            }
                                        },
                                        contentPadding = PaddingValues(
                                            start = CinematicTokens.OuterMarginPhone,
                                            end = CinematicTokens.OuterMarginPhone,
                                            top = 16.dp,
                                            bottom = bottomDockPadding,
                                        ),
                                    )
                                }
                                else -> {
                                    DiscoveryAdaptiveGrid(
                                        items = state.items,
                                        onItemClick = { item ->
                                            screenModel.playOrResolveAnime(
                                                item,
                                                context,
                                                navigator,
                                                resumePlayback = false,
                                            )
                                        },
                                        onLoadMore = { screenModel.loadMore() },
                                        isPaginating = state.isPaginating,
                                        hasNextPage = state.hasNextPage,
                                        contentPadding = PaddingValues(
                                            start = CinematicTokens.OuterMarginPhone,
                                            end = CinematicTokens.OuterMarginPhone,
                                            top = 12.dp,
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
    }
}
