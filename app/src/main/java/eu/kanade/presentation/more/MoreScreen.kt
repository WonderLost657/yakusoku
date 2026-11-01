package eu.kanade.presentation.more

import androidx.compose.runtime.Composable
import eu.kanade.tachiyomi.ui.setting.SettingsScreen

@Composable
fun MoreScreen(
    onClickSettings: () -> Unit = {},
) {
    SettingsScreen().Content()
}
