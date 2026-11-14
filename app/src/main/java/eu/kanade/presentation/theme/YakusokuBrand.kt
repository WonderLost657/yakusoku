package eu.kanade.presentation.theme

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.tachiyomi.R

/** The existing Home lockup, shared without changing its symbol, palette or proportions. */
@Composable
fun YakusokuBrand(modifier: Modifier = Modifier) {
    Row(
        modifier.clearAndSetSemantics { contentDescription = "Yakusoku" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(painterResource(R.drawable.yakusoku_home_mark), null, Modifier.size(32.dp, 36.dp))
        Text(
            "Yakusoku",
            style = CinematicTokens.BrandWordmarkStyle.copy(
                fontSize = with(LocalDensity.current) { 24.dp.toSp() },
                lineHeight = with(LocalDensity.current) { 30.dp.toSp() },
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp,
                color = Color(0xFFFAF7FF),
                shadow = Shadow(Color.Black.copy(alpha = 0.4f), Offset(0f, 1f), 4f),
            ),
            maxLines = 1,
        )
    }
}
