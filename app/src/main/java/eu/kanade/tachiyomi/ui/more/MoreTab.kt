package eu.kanade.tachiyomi.ui.more

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.tab.LocalTabNavigator
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.presentation.more.MoreScreen
import eu.kanade.presentation.util.Tab
import eu.kanade.tachiyomi.R

data object MoreTab : Tab {

    override val options: TabOptions
        @Composable
        get() {
            val isSelected = LocalTabNavigator.current.current.key == key
            val icon = if (isSelected) Icons.Filled.Person else Icons.Outlined.Person
            return TabOptions(
                index = 4u,
                title = androidx.compose.ui.res.stringResource(R.string.nav_you),
                icon = rememberVectorPainter(icon),
            )
        }

    override suspend fun onReselect(navigator: Navigator) {
        // Already on You hub destination
    }

    @Composable
    override fun Content() {
        MoreScreen()
    }
}
