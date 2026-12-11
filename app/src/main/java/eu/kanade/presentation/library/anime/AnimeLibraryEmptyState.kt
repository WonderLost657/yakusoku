package eu.kanade.presentation.library.anime

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun AnimeLibraryEmptyState(onExplore: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CinematicEmptyState(
            title = stringResource(MR.strings.information_empty_library),
            subtitle = stringResource(AYMR.strings.library_empty_subtitle),
            icon = Icons.Outlined.CollectionsBookmark,
            actionText = stringResource(AYMR.strings.library_empty_action),
            onActionClick = onExplore,
        )
    }
}

internal fun openLibraryDiscovery(tabs: TabNavigator) {
    tabs.current = DiscoveryTab
}
