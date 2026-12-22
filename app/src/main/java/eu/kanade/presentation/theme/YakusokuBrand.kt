package eu.kanade.presentation.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R

/** Cinematic Noir brand lockup: Yubikiri promise mark tinted by the active accent + Manrope wordmark. */
@Composable
fun YakusokuBrand(modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Yakusoku" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.yakusoku_home_mark),
            contentDescription = null,
            tint = CinematicTheme.colors.accent,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = "Yakusoku",
            style = CinematicTokens.BrandWordmarkStyle,
            color = CinematicTokens.TextPrimary,
            maxLines = 1,
        )
    }
}
