package eu.kanade.tachiyomi.ui.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.library.anime.AnimeLibraryTab

/** Serialization compatibility only: old saved Voyager destinations now display saved Library. */
data object HistoriesTab : Tab {
    override val options: TabOptions
        @Composable get() = AnimeLibraryTab.options

    override suspend fun onReselect(navigator: Navigator) = AnimeLibraryTab.onReselect(navigator)

    @Composable
    override fun Content() {
        RedirectLegacyHistoryTab()
        AnimeLibraryTab.Content()
    }
}

@Composable
internal fun RedirectLegacyHistoryTab() {
    val navigator = LocalTabNavigator.current
    LaunchedEffect(navigator) {
        if (navigator.current == HistoriesTab) navigator.current = AnimeLibraryTab
    }
}
