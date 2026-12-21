package eu.kanade.tachiyomi.ui.stats.manga

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.TabContent
import eu.kanade.presentation.more.stats.MangaStatsScreenContent
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.components.StatsLoadingSkeleton
import tachiyomi.i18n.aniyomi.AYMR

@Composable
fun Screen.mangaStatsTab(): TabContent {
    val navigator = LocalNavigator.currentOrThrow

    val screenModel = rememberScreenModel { MangaStatsScreenModel() }
    val state by screenModel.state.collectAsState()

    return TabContent(
        titleRes = AYMR.strings.label_manga,
        content = { contentPadding, _ ->
            when (val current = state) {
                is StatsScreenState.SuccessManga -> MangaStatsScreenContent(
                    state = current,
                    paddingValues = contentPadding,
                )
                else -> StatsLoadingSkeleton(paddingValues = contentPadding)
            }
        },
        navigateUp = navigator::pop,
    )
}
