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
fun HomeHeader(onSettings: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().testTag("home_header")
            .background(Brush.verticalGradient(homeHeaderScrimStops))
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Yakusoku" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(painterResource(R.drawable.yakusoku_home_mark), null, Modifier.size(32.dp, 36.dp))
            Text(
                "Yakusoku",
                style = CinematicTokens.BrandWordmarkStyle.copy(
                    // The wordmark is brand artwork; keep its geometry stable with a spoken accessible name.
                    fontSize = with(LocalDensity.current) { 24.dp.toSp() },
                    lineHeight = with(LocalDensity.current) { 30.dp.toSp() }, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.6).sp, color = Color(0xFFFAF7FF),
                    shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 1f), 4f),
                ),
                maxLines = 1,
            )
        }
        IconButton(onClick = onSettings, modifier = Modifier.size(48.dp).testTag("home_settings")) {
            Icon(Icons.Outlined.Settings, stringResource(MR.strings.label_settings), tint = Color(0xFFFAF7FF))
        }
    }
}
