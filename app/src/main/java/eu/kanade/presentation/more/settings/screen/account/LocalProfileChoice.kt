package eu.kanade.presentation.more.settings.screen.account

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Row

@Composable
internal fun LocalProfileChoice(hasAccountProfile: Boolean, onAdopt: () -> Unit, onSeparate: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Choose local data") },
        text = {
            Text(if (hasAccountProfile) "Open this account's saved local data. The app will close; reopen it to continue." else "Use this device's guest data for this account, or keep it separate. This does not enable private data upload. The app will close; reopen it to continue.")
        },
        confirmButton = { if (!hasAccountProfile) TextButton(onClick = onAdopt) { Text("Use guest data") } },
        dismissButton = { Row {
            TextButton(onClick = onCancel) { Text("Cancel sign-in") }
            TextButton(onClick = onSeparate) { Text(if (hasAccountProfile) "Open account" else "Keep separate") }
        } },
    )
}
