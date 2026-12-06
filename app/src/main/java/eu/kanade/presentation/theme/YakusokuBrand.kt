package eu.kanade.presentation.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AllInclusive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

/** Approved Cinematic Noir brand lockup: champagne gold mark + Manrope wordmark. */
@Composable
fun YakusokuBrand(modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Yakusoku" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.AllInclusive,
            contentDescription = null,
            tint = CinematicTokens.AccentGold,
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
