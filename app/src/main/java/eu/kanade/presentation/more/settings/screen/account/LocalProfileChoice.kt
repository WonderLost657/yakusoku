package eu.kanade.presentation.more.settings.screen.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialogSurface

@Composable
internal fun LocalProfileChoice(hasAccountProfile: Boolean, onAdopt: () -> Unit, onSeparate: () -> Unit, onCancel: () -> Unit) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KineticDialogSurface(
            shape = CinematicTokens.ShapeDialog,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(vertical = 16.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                Text(
                    text = "Choose local data",
                    style = CinematicTokens.SectionHeadingStyle,
                    color = CinematicTokens.TextPrimary,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (hasAccountProfile) {
                        "Open this account's saved local data. The app will close; reopen it to continue."
                    } else {
                        "Use this device's guest data for this account, or keep it separate. This does not enable private data upload. The app will close; reopen it to continue."
                    },
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextSecondary,
                )
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End),
                ) {
                    CinematicTextButton(
                        text = "Cancel sign-in",
                        onClick = onCancel,
                        contentColor = CinematicTokens.TextSecondary,
                    )
                    CinematicTextButton(
                        text = if (hasAccountProfile) "Open account" else "Keep separate",
                        onClick = onSeparate,
                        contentColor = CinematicTokens.TextPrimary,
                    )
                    if (!hasAccountProfile) {
                        CinematicTextButton(
                            text = "Use guest data",
                            onClick = onAdopt,
                            contentColor = CinematicTokens.AccentGoldText,
                        )
                    }
                }
            }
        }
    }
}
