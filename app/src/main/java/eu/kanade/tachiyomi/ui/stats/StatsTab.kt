package eu.kanade.tachiyomi.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.more.stats.AnimeStatsScreenContent
import eu.kanade.presentation.more.stats.MangaStatsScreenContent
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.components.StatsLoadingSkeleton
import eu.kanade.presentation.more.stats.components.StatsMediaSwitcher
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalCinematicAppearance
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.stats.anime.AnimeStatsScreenModel
import eu.kanade.tachiyomi.ui.stats.manga.MangaStatsScreenModel
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.launch
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator
import tachiyomi.domain.tasterank.service.readingFollowUps
import tachiyomi.domain.tasterank.service.readingQuality
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data object StatsTab : Tab {

    override val options: TabOptions
        @Composable
        get() = TabOptions(
            index = 8u,
            title = "Statistics",
            icon = rememberVectorPainter(Icons.Outlined.BarChart),
        )

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val appearanceColors = LocalCinematicAppearance.current.colors
        val animeScreenModel = rememberScreenModel { AnimeStatsScreenModel() }
        val mangaScreenModel = rememberScreenModel { MangaStatsScreenModel() }
        val animeState by animeScreenModel.state.collectAsState()
        val mangaState by mangaScreenModel.state.collectAsState()

        var selectedIsManga by rememberSaveable { mutableStateOf(false) }
        var isSharingCard by remember { mutableStateOf(false) }

        val motionEnabled = cinematicMotionEnabled()
        val maxWidth = recommendedContentMaxWidth()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { navigator.pop() },
                            modifier = Modifier.sizeIn(
                                minWidth = CinematicTokens.ControlTouchTarget,
                                minHeight = CinematicTokens.ControlTouchTarget,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                tint = CinematicTokens.TextPrimary,
                            )
                        }
                        Text(
                            text = "Statistics",
                            style = CinematicTokens.ScreenHeadingStyle,
                            color = CinematicTokens.TextPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 4.dp),
                        )
                        IconButton(
                            onClick = {
                                if (!isSharingCard) {
                                    isSharingCard = true
                                    val palette = TasteCardPalette.from(appearanceColors)
                                    scope.launch {
                                        try {
                                            val data = TasteCardRenderer.loadTasteCardData()
                                            TasteCardRenderer.renderAndShare(context, data, palette)
                                        } catch (_: Exception) {
                                            context.toast("Could not share Taste Card")
                                        } finally {
                                            isSharingCard = false
                                        }
                                    }
                                }
                            },
                            enabled = !isSharingCard,
                            modifier = Modifier.sizeIn(
                                minWidth = CinematicTokens.ControlTouchTarget,
                                minHeight = CinematicTokens.ControlTouchTarget,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share Taste Card",
                                tint = appearanceColors.accentText,
                            )
                        }
                    }

                    StatsMediaSwitcher(
                        selectedIsManga = selectedIsManga,
                        onSelect = { selectedIsManga = it },
                        modifier = Modifier.padding(
                            start = CinematicTokens.OuterMarginPhone,
                            end = CinematicTokens.OuterMarginPhone,
                            top = 8.dp,
                            bottom = 14.dp,
                        ),
                    )

                    HorizontalDivider(color = CinematicTokens.Divider)

                    val contentPadding = PaddingValues(
                        start = CinematicTokens.OuterMarginPhone,
                        end = CinematicTokens.OuterMarginPhone,
                        top = 18.dp,
                        bottom = 32.dp,
                    )

                    AnimatedContent(
                        targetState = selectedIsManga,
                        transitionSpec = {
                            if (motionEnabled) {
                                fadeIn(
                                    tween(CinematicTokens.DurationTabMs, easing = CinematicTokens.EasingDecelerate),
                                ) togetherWith
                                    fadeOut(
                                        tween(
                                            CinematicTokens.DurationSelectionMs,
                                            easing = CinematicTokens.EasingAccelerate,
                                        ),
                                    )
                            } else {
                                EnterTransition.None togetherWith ExitTransition.None
                            }
                        },
                        label = "statsMediaContent",
                    ) { isManga ->
                        if (isManga) {
                            when (val current = mangaState) {
                                is StatsScreenState.SuccessManga -> MangaStatsScreenContent(
                                    state = current,
                                    paddingValues = contentPadding,
                                )
                                else -> StatsLoadingSkeleton(paddingValues = contentPadding)
                            }
                        } else {
                            when (val current = animeState) {
                                is StatsScreenState.SuccessAnime -> AnimeStatsScreenContent(
                                    state = current,
                                    paddingValues = contentPadding,
                                )
                                else -> StatsLoadingSkeleton(paddingValues = contentPadding)
                            }
                        }
                    }
                }
            }
        }

        LaunchedEffect(Unit) {
            (context as? MainActivity)?.ready = true
        }
    }
}

@Composable
internal fun ReadingOverview() {
    val store = remember { Injekt.get<ReadingStore>() }
    val revision by store.revision.collectAsState()
    val rows by produceState(emptyList<ReadingObservation>(), revision) {
        value = store.events()
    }
    val active = rows.filter { it.kind == ReadingKind.ENGAGED }
    val quality = remember(rows) { RecommendationQualityEvaluator().readingQuality(rows) }
    val followUps = remember(rows) { readingFollowUps(rows) }
    LazyColumn(
        contentPadding = PaddingValues(CinematicTokens.OuterMarginPhone),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(CinematicTokens.OuterMarginPhone),
    ) {
        item {
            Text("Reading activity", style = CinematicTokens.HeadlineMediumStyle, color = CinematicTokens.TextPrimary)
            Text(
                "Latest 2,048 retained observations. Sessions require navigation between visible pages. A chapter visit does not mean completion.",
                color = CinematicTokens.TextSecondary,
            )
        }
        item {
            Text(
                "${active.distinctBy {
                    it.session
                }.size} sessions · ${active.distinctBy {
                    it.work
                }.size} titles · ${active.distinctBy {
                    it.work to it.chapter
                }.size} chapters visited",
                color = CinematicTokens.TextPrimary,
            )
        }
        item {
            Text("Recommendations", style = CinematicTokens.HeadlineMediumStyle, color = CinematicTokens.TextPrimary)
            if (quality.isEmpty()) Text("No recorded recommendations", color = CinematicTokens.TextSecondary)
        }
        quality.forEach { (context, result) ->
            item {
                val mode = if (context.endsWith(":true")) "combined" else "separate"
                Text("${context.substringBefore(':')} · $mode", color = CinematicTokens.TextPrimary)
                Text(
                    "${result.selections} selections from ${result.impressions} impressions",
                    color = CinematicTokens.TextSecondary,
                )
                val actions = followUps[context].orEmpty()
                Text(
                    "Within 24 hours of selection · ${actions[ReadingKind.DETAILS] ?: 0} details visits · ${actions[ReadingKind.LIBRARY_ADD] ?: 0} library adds · ${actions[ReadingKind.ENGAGED] ?: 0} reading starts",
                    color = CinematicTokens.TextSecondary,
                )
                if (!result.isInterpretable) {
                    Text(
                        "Insufficient observations for comparison",
                        color = CinematicTokens.TextSecondary,
                    )
                }
            }
        }
    }
}
