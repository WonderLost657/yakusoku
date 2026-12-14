package eu.kanade.tachiyomi.ui.home

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Update
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.components.TabbedScreen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.ui.browse.manga.source.mangaSourcesTab
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import eu.kanade.tachiyomi.ui.history.manga.MangaHistoryScreenModel
import eu.kanade.tachiyomi.ui.history.manga.mangaHistoryTab
import eu.kanade.tachiyomi.ui.library.manga.MangaLibraryTab
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.more.MoreTab
import eu.kanade.tachiyomi.ui.updates.manga.mangaUpdatesTab
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

internal val mangaTabs = listOf(MangaHomeTab, MangaExploreTab, MangaLibraryTab, MangaUpdatesTab, MoreTab)

internal data object MangaHomeTab : Tab {
    override val options: TabOptions
        @Composable get() = HomeTab.options

    @Composable
    override fun Content() {
        val model = rememberScreenModel { MangaHistoryScreenModel() }
        TabbedScreen(
            titleRes = MR.strings.label_recent_manga,
            tabs = persistentListOf(mangaHistoryTab(LocalContext.current, fromMore = false)),
            searchQuery = model.query.collectAsState().value,
            onChangeSearchQuery = model::search,
        )
    }
}

internal data object MangaExploreTab : Tab {
    override val options: TabOptions
        @Composable get() = DiscoveryTab.options

    @Composable
    override fun Content() {
        val context = LocalContext.current
        TabbedScreen(AYMR.strings.label_manga_sources, persistentListOf(mangaSourcesTab()))
        LaunchedEffect(Unit) { (context as? MainActivity)?.ready = true }
    }
}

internal data object MangaUpdatesTab : Tab {
    override val options: TabOptions
        @Composable get() = TabOptions(
            index = 3u,
            title = stringResource(MR.strings.label_recent_updates),
            icon = rememberVectorPainter(Icons.Outlined.Update),
        )

    @Composable
    override fun Content() {
        TabbedScreen(
            MR.strings.label_recent_updates,
            persistentListOf(mangaUpdatesTab(LocalContext.current, fromMore = false)),
        )
    }
}
