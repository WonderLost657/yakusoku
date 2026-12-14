package eu.kanade.tachiyomi.ui.history.manga

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.model.rememberScreenModel
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.util.Screen
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.aniyomi.AYMR

class MangaReadingHistoryScreen : Screen() {

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val model = rememberScreenModel { MangaHistoryScreenModel() }
        TabbedScreen(
            titleRes = AYMR.strings.label_history,
            tabs = persistentListOf(mangaHistoryTab(context, fromMore = true)),
            searchQuery = model.query.collectAsState().value,
            onChangeSearchQuery = model::search,
            useScreenHeadingTitle = true,
        )
    }
}
