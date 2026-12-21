package eu.kanade.tachiyomi.ui.stats.anime

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.TabContent
import eu.kanade.presentation.more.stats.AnimeStatsScreenContent
import eu.kanade.presentation.more.stats.StatsScreenState
import eu.kanade.presentation.more.stats.components.StatsLoadingSkeleton
import tachiyomi.i18n.aniyomi.AYMR

@Composable
fun Screen.animeStatsTab(): TabContent {
    val navigator = LocalNavigator.currentOrThrow

    val screenModel = rememberScreenModel { AnimeStatsScreenModel() }
    val state by screenModel.state.collectAsState()

    return TabContent(
        titleRes = AYMR.strings.label_anime,
        content = { contentPadding, _ ->
            when (val current = state) {
                is StatsScreenState.SuccessAnime -> AnimeStatsScreenContent(
                    state = current,
                    paddingValues = contentPadding,
                )
                else -> StatsLoadingSkeleton(paddingValues = contentPadding)
            }
        },
        navigateUp = navigator::pop,
    )
}
