package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens

@Composable
fun PreferenceGroupHeader(title: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = PrefsHorizontalPadding)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = title,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() },
            style = CinematicTokens.SectionHeadingStyle,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
