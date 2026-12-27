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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import eu.kanade.presentation.entries.anime.components.episodeProgressPresentation
import eu.kanade.presentation.home.AnimeContentRail
import eu.kanade.presentation.home.AnimeHeroBanner
import eu.kanade.presentation.home.AnimeSpotlightCarousel
import eu.kanade.presentation.home.ContinueWatchingRail
import eu.kanade.presentation.home.HomeErrorState
import eu.kanade.presentation.home.HomeHeader
import eu.kanade.presentation.home.HomeLoadingSkeleton
import eu.kanade.presentation.home.NewEpisodesSection
import eu.kanade.presentation.home.PickedForYourTasteSection
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalFloatingPillPadding
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.search.SearchTab
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.PullRefresh
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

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

    private val scrollToTopEvent = Channel<Unit>(Channel.CONFLATED)

    override suspend fun onReselect(navigator: Navigator) {
        scrollToTopEvent.trySend(Unit)
    }

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val tabs = LocalTabNavigator.current
        val context = LocalContext.current
        val screenModel = rememberScreenModel { HomeScreenModel() }
        val state by screenModel.state.collectAsState()

        val continueWatchingByAnimeId = remember(state.continueWatching) {
            state.continueWatching.associateBy { it.animeId }
        }
        val heroLabel: (HomeMediaItem) -> String = remember(continueWatchingByAnimeId) {
            { item ->
                val progress = item.localAnimeId?.let(continueWatchingByAnimeId::get)
                if (progress != null) "Resume Episode ${progress.episodeNumber.toInt()}" else "Watch"
            }
        }
        val heroRemaining: (HomeMediaItem) -> String? = remember(continueWatchingByAnimeId) {
            { item ->
                item.localAnimeId?.let(continueWatchingByAnimeId::get)?.let {
                    episodeProgressPresentation(it.lastSecond, it.totalSeconds, seen = false).remainingLabel
                }
            }
        }

        val recPrefs =
            remember {
                runCatching { Injekt.get<eu.kanade.domain.recommendation.service.RecommendationPreferences>() }
                    .getOrNull()
            }
        val showReasonsPref = remember(recPrefs) { recPrefs?.showPersonalizedReasons() }
        var showPersonalizedReasons by remember(showReasonsPref) {
            mutableStateOf(runCatching { (showReasonsPref?.get() as Any?) as? Boolean }.getOrNull() ?: true)
        }
        LaunchedEffect(showReasonsPref) {
            runCatching {
                showReasonsPref?.changes()?.collect { value ->
                    ((value as Any?) as? Boolean)?.let { showPersonalizedReasons = it }
                }
            }
        }
        val scrollState = rememberLazyListState()
        val motionEnabled = cinematicMotionEnabled()
        LaunchedEffect(Unit) {
            scrollToTopEvent.receiveAsFlow().collect {
                if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0) {
                    if (motionEnabled) scrollState.animateScrollToItem(0) else scrollState.scrollToItem(0)
                }
            }
        }
        val maxWidth = recommendedContentMaxWidth()
        val constrainedModifier = if (maxWidth != Dp.Unspecified) {
            Modifier.widthIn(max = maxWidth).fillMaxWidth()
        } else {
            Modifier.fillMaxWidth()
        }
        val hasResumeItems = state.continueWatching.isNotEmpty()
        val hasFeaturedAnime = state.heroItem != null || state.spotlight.isNotEmpty()
        var previousHasFeaturedAnime by remember { mutableStateOf(hasFeaturedAnime) }
        LaunchedEffect(hasFeaturedAnime) {
            if (!previousHasFeaturedAnime &&
                hasFeaturedAnime &&
                scrollState.firstVisibleItemIndex <= 1 &&
                scrollState.firstVisibleItemScrollOffset == 0
            ) {
                scrollState.scrollToItem(0)
            }
            previousHasFeaturedAnime = hasFeaturedAnime
        }
        val headerOpaque by remember(scrollState, hasFeaturedAnime) {
            derivedStateOf {
                !hasFeaturedAnime ||
                    scrollState.firstVisibleItemIndex > 0 ||
                    scrollState.firstVisibleItemScrollOffset > 140
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas),
        ) {
            PullRefresh(
                refreshing = state.isRefreshing,
                enabled = !state.isLoading,
                onRefresh = { screenModel.loadData(refresh = true) },
                indicatorPadding = PaddingValues(top = 64.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && !hasFeaturedAnime && !hasResumeItems -> {
                        HomeLoadingSkeleton()
                    }
                    state.error != null && !hasFeaturedAnime && !hasResumeItems -> {
                        HomeErrorState(
                            message = state.error!!,
                            modifier = Modifier.padding(top = 64.dp),
                            onRetry = { screenModel.loadData(refresh = true) },
                        )
                    }
                    else -> {
                        LazyColumn(
                            state = scrollState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(24.dp),
                            contentPadding = PaddingValues(
                                top = if (!hasFeaturedAnime) 72.dp else 0.dp,
                                bottom = 24.dp + LocalFloatingPillPadding.current,
                            ),
                        ) {
                            // 1. Featured Hero (Edge-to-edge under header)
                            if (state.spotlight.isNotEmpty()) {
                                item(key = "spotlight_carousel", contentType = "spotlight_carousel") {
                                    AnimeSpotlightCarousel(
                                        items = state.spotlight,
                                        playLabel = heroLabel,
                                        remainingLabel = heroRemaining,
                                        onPlayClick = { item ->
                                            screenModel.playOrResolveAnime(item, context, navigator)
                                        },
                                        onDetailsClick = { item ->
                                            screenModel.resolveAndOpenAnime(item, navigator)
                                        },
                                    )
                                }
                            } else if (state.heroItem != null) {
                                item(key = "hero", contentType = "hero") {
                                    val hero = state.heroItem!!
                                    AnimeHeroBanner(
                                        item = hero,
                                        playLabel = heroLabel(hero),
                                        remainingTimeLabel = heroRemaining(hero),
                                        onPlayClick = {
                                            screenModel.playOrResolveAnime(hero, context, navigator)
                                        },
                                        onDetailsClick = {
                                            screenModel.resolveAndOpenAnime(hero, navigator)
                                        },
                                    )
                                }
                            }

                            // 2. Continue Watching
                            if (hasResumeItems) {
                                item(key = "continue_watching", contentType = "continue_watching") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        ContinueWatchingRail(
                                            items = state.continueWatching,
                                            onItemClick = { item ->
                                                screenModel.openAnimeDetails(item.animeId, navigator)
                                            },
                                            onResumeClick = { item ->
                                                screenModel.resumePlayback(item, context, navigator)
                                            },
                                            onLongClick = { item ->
                                                screenModel.openAnimeDetails(item.animeId, navigator)
                                            },
                                            onDismissClick = screenModel::dismissContinueWatching,
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 3. Picked for your taste (Asymmetric editorial spotlight)
                            if (state.recommended.isNotEmpty()) {
                                item(key = "recommended", contentType = "recommended") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        PickedForYourTasteSection(
                                            title =
                                            if (state
                                                    .isPersonalizedRecommendation
                                            ) {
                                                "Picked for your taste"
                                            } else {
                                                "Recommended for you"
                                            },
                                            items = state.recommended,
                                            showReasons = showPersonalizedReasons,
                                            onItemClick = { item ->
                                                screenModel.onRecommendationItemSelected(item, null, navigator)
                                            },
                                            onItemDisplayed = { item, index ->
                                                if (tabs.current.key == key) {
                                                    screenModel.onRecommendationItemDisplayed(item, index)
                                                }
                                            },
                                            onItemClickWithIndex = { item, index ->
                                                screenModel.onRecommendationItemSelected(item, index, navigator)
                                            },
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 4. Seasonal highlights (2:3 poster strip)
                            val seasonalItems = state.trending.ifEmpty { state.popular }
                            if (seasonalItems.isNotEmpty()) {
                                item(key = "seasonal_highlights", contentType = "seasonal_highlights") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        AnimeContentRail(
                                            title = "Seasonal highlights",
                                            items = seasonalItems,
                                            onItemClick = { item ->
                                                screenModel.resolveAndOpenAnime(item, navigator)
                                            },
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }

                            // 5. New episodes (Compact #14171D rows)
                            if (state.newReleases.isNotEmpty()) {
                                item(key = "new_episodes", contentType = "new_episodes") {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        NewEpisodesSection(
                                            title = "New episodes",
                                            items = state.newReleases,
                                            onItemClick = { item ->
                                                screenModel.resolveAndOpenAnime(item, navigator)
                                            },
                                            modifier = constrainedModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HomeHeader(
                onSearch = { navigator.push(SearchTab()) },
                solidBackground = headerOpaque,
            )
        }
    }
}
