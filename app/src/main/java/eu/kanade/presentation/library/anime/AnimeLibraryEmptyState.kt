package eu.kanade.presentation.library.anime

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.CinematicTextButton
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.tachiyomi.ui.discovery.DiscoveryTab

@Composable
fun AnimeLibraryEmptyState(onExplore: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.CollectionsBookmark, null, tint = CinematicTokens.TextSecondary, modifier = Modifier.size(32.dp))
        Text("Your library is empty", style = CinematicTokens.LabelLargeStyle)
        Text("Save anime to find them here.", style = CinematicTokens.BodyMediumStyle, color = CinematicTokens.TextSecondary)
        CinematicTextButton(text = "Explore anime", onClick = onExplore)
    }
}

internal fun openLibraryDiscovery(tabs: TabNavigator) {
    tabs.current = DiscoveryTab
}
