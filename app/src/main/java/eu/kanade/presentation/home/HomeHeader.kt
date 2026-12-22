package eu.kanade.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.YakusokuBrand
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

internal val homeHeaderScrimStops = listOf(CinematicTokens.Canvas.copy(alpha = 0.65f), Color.Transparent)
private val homeHeaderScrimBrush = Brush.verticalGradient(homeHeaderScrimStops)

/** Cinematic Noir Home header: Yakusoku wordmark left + single Search button right. */
@Composable
fun HomeHeader(
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
) {
    val canvas = CinematicTheme.colors.canvas
    val backdrop = if (solidBackground) {
        Modifier.background(canvas)
    } else if (canvas == CinematicTokens.Canvas) {
        Modifier.background(homeHeaderScrimBrush)
    } else {
        Modifier.background(Brush.verticalGradient(listOf(canvas.copy(alpha = 0.65f), Color.Transparent)))
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("home_header")
            .then(backdrop)
            .statusBarsPadding()
            .heightIn(min = 56.dp)
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        YakusokuBrand(Modifier.weight(1f))
        IconButton(
            onClick = onSearch,
            modifier = Modifier
                .size(48.dp)
                .testTag("home_search"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = stringResource(MR.strings.action_search),
                tint = CinematicTokens.TextSecondary,
            )
        }
    }
}

internal fun cafe.adriel.voyager.navigator.Navigator.openHomeSettings() {
    push(eu.kanade.tachiyomi.ui.setting.SettingsScreen())
}
