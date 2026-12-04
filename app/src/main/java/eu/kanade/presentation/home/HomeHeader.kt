package eu.kanade.presentation.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.R
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

internal val homeHeaderScrimStops = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)

/** Home-only overlay. The host applies status-bar insets once, to artwork and header together. */
@Composable
fun HomeHeader(
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    solidBackground: Boolean = false,
) {
    val backdrop = if (solidBackground) {
        Modifier.background(androidx.compose.material3.MaterialTheme.colorScheme.background)
    } else {
        Modifier.background(Brush.verticalGradient(homeHeaderScrimStops))
    }
    Row(
        modifier.fillMaxWidth().testTag("home_header")
            .then(backdrop)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        eu.kanade.presentation.theme.YakusokuBrand(Modifier.weight(1f))
        IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("home_settings")) {
            Icon(Icons.Outlined.Settings, stringResource(MR.strings.label_settings), tint = Color(0xFFFAF7FF))
        }
    }
}

internal fun cafe.adriel.voyager.navigator.Navigator.openHomeSettings() {
    push(eu.kanade.tachiyomi.ui.setting.SettingsScreen())
}
