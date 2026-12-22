package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens

@Composable
fun PreferenceGroupHeader(title: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = PrefsHorizontalPadding)) {
        Text(
            text = title,
            modifier = Modifier
                .padding(top = 18.dp, bottom = 8.dp)
                .semantics { heading() },
            style = CinematicTokens.LabelMediumStyle.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = CinematicTheme.colors.accent,
        )
    }
}
