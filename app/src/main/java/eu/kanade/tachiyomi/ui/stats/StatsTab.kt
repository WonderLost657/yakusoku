package eu.kanade.tachiyomi.ui.stats

import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import eu.kanade.presentation.more.SegmentedChoice
import eu.kanade.tachiyomi.data.reading.ReadingStore
import tachiyomi.domain.behavioursense.model.ReadingKind
import tachiyomi.domain.behavioursense.model.ReadingObservation
import tachiyomi.domain.tasterank.service.RecommendationQualityEvaluator
import tachiyomi.domain.tasterank.service.readingFollowUps
import tachiyomi.domain.tasterank.service.readingQuality
import uy.kohesive.injekt.api.get
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.main.MainActivity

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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        ) {
            val manga = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
            SegmentedChoice(listOf(false to "Anime", true to "Manga"), manga.value) { manga.value = it }
            if (manga.value) ReadingOverview() else ViewingIntelligenceContent(navigator)
        }

        LaunchedEffect(Unit) {
            (context as? MainActivity)?.ready = true
        }
    }
}

@Composable
internal fun ReadingOverview() {
    val store = androidx.compose.runtime.remember { uy.kohesive.injekt.Injekt.get<ReadingStore>() }
    val revision by store.revision.collectAsState()
    val rows by androidx.compose.runtime.produceState(emptyList<ReadingObservation>(), revision) {
        value = store.events()
    }
    val active = rows.filter { it.kind == ReadingKind.ENGAGED }
    val quality = androidx.compose.runtime.remember(rows) { RecommendationQualityEvaluator().readingQuality(rows) }
    val followUps = androidx.compose.runtime.remember(rows) { readingFollowUps(rows) }
    androidx.compose.foundation.lazy.LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(CinematicTokens.OuterMarginPhone),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(CinematicTokens.OuterMarginPhone),
    ) {
        item {
            Text("Reading activity", style = CinematicTokens.HeadlineMediumStyle, color = CinematicTokens.TextPrimary)
            Text("Latest 2,048 retained observations. Sessions require navigation between visible pages. A chapter visit does not mean completion.", color = CinematicTokens.TextSecondary)
        }
        item {
            Text("${active.distinctBy { it.session }.size} sessions · ${active.distinctBy { it.work }.size} titles · ${active.distinctBy { it.work to it.chapter }.size} chapters visited", color = CinematicTokens.TextPrimary)
        }
        item {
            Text("Recommendations", style = CinematicTokens.HeadlineMediumStyle, color = CinematicTokens.TextPrimary)
            if (quality.isEmpty()) Text("No recorded recommendations", color = CinematicTokens.TextSecondary)
        }
        quality.forEach { (context, result) ->
            item {
                val mode = if (context.endsWith(":true")) "combined" else "separate"
                Text("${context.substringBefore(':')} · $mode", color = CinematicTokens.TextPrimary)
                Text("${result.selections} selections from ${result.impressions} impressions", color = CinematicTokens.TextSecondary)
                val actions = followUps[context].orEmpty()
                Text("Within 24 hours of selection · ${actions[ReadingKind.DETAILS] ?: 0} details visits · ${actions[ReadingKind.LIBRARY_ADD] ?: 0} library adds · ${actions[ReadingKind.ENGAGED] ?: 0} reading starts", color = CinematicTokens.TextSecondary)
                if (!result.isInterpretable) Text("Insufficient observations for comparison", color = CinematicTokens.TextSecondary)
            }
        }
    }
}
