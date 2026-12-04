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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import eu.kanade.presentation.theme.CinematicBadge
import eu.kanade.presentation.theme.CinematicBadgeVariant
import eu.kanade.presentation.theme.RatingBadge
import eu.kanade.presentation.theme.cinematicMotionEnabled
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
                title = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.nav_explore),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Scroll or refresh
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val tabNavigator = LocalTabNavigator.current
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
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            eu.kanade.presentation.theme.ContextualTopBar(title = androidx.compose.ui.res.stringResource(eu.kanade.tachiyomi.R.string.nav_explore))
                        }
                        CinematicIconButton(
                            icon = Icons.Outlined.Search,
                            contentDescription = stringResource(MR.strings.action_search),
                            onClick = { tabNavigator.current = SearchTab() },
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
                    val bottomDockPadding = 24.dp
                    val motionEnabled = cinematicMotionEnabled()

                    AnimatedContent(
                        targetState = state.selectedCategory,
                        transitionSpec = {
                            if (motionEnabled) {
                                (fadeIn(animationSpec = androidx.compose.animation.core.tween(220)) +
                                    slideInHorizontally(
                                        animationSpec = androidx.compose.animation.core.spring(
                                            dampingRatio = 0.82f,
                                            stiffness = 380f,
                                        ),
                                        initialOffsetX = { 40 },
                                    )).togetherWith(
                                    fadeOut(animationSpec = androidx.compose.animation.core.tween(150)),
                                )
                            } else {
                                androidx.compose.animation.EnterTransition.None.togetherWith(
                                    androidx.compose.animation.ExitTransition.None,
                                )
                            }
                        },
                        label = "discovery_category_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { targetCategory ->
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
                                        screenModel.playOrResolveAnime(item, context, navigator, resumePlayback = false)
                                    },
                                    headerContent = if (targetCategory == DiscoveryCategory.RECOMMENDED &&
                                        state.spotlightHero != null
                                    ) {
                                        {
                                            val featured = state.spotlightHero!!
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 12.dp)
                                                    .clip(CinematicTokens.ShapeCard)
                                                    .border(
                                                        BorderStroke(
                                                            1.dp,
                                                            CinematicTokens.specularBorderBrush(0.35f, 0.08f),
                                                        ),
                                                        CinematicTokens.ShapeCard,
                                                    )
                                                    .background(CinematicTokens.GlassSurface),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(180.dp),
                                                ) {
                                                    eu.kanade.presentation.home.HeroArtwork(
                                                        featured,
                                                        Modifier.fillMaxSize(),
                                                    )
                                                    Box(
                                                        Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                CinematicTokens.heroScrim(
                                                                    CinematicTokens.GlassSurface,
                                                                ),
                                                            ),
                                                    )
                                                }
                                                Column(modifier = Modifier.padding(16.dp)) {
                                                    Text(
                                                        text = featured.title,
                                                        style = CinematicTokens.AnimeTitleMediumStyle,
                                                        color = CinematicTokens.TextPrimary,
                                                        maxLines = 2,
                                                    )
                                                    Row(
                                                        modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        if (!featured.format.isNullOrBlank()) {
                                                            CinematicBadge(
                                                                text = featured.format,
                                                                variant = CinematicBadgeVariant.Outline,
                                                            )
                                                        }
                                                        if (!featured.year.isNullOrBlank()) {
                                                            CinematicBadge(
                                                                text = featured.year,
                                                                variant = CinematicBadgeVariant.Neutral,
                                                            )
                                                        }
                                                        if (!featured.score.isNullOrBlank()) {
                                                            RatingBadge(
                                                                score = featured.score,
                                                            )
                                                        }
                                                    }
                                                    eu.kanade.presentation.theme.CinematicPrimaryButton(
                                                        text = "View details",
                                                        onClick = {
                                                            screenModel.playOrResolveAnime(
                                                                featured,
                                                                context,
                                                                navigator,
                                                                resumePlayback = false,
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        null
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
}
