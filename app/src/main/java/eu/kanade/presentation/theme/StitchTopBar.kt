package eu.kanade.presentation.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shared root header; the host owns system insets so the hero never competes with it. */
@Composable
fun StitchTopBar(title: String = "YAKUSOKU", onSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground,
        )
        TextButton(onClick = onSettings, shape = CinematicTokens.ShapeSmall) {
            Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
            Text(
                tachiyomi.presentation.core.i18n.stringResource(tachiyomi.i18n.MR.strings.label_settings),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
