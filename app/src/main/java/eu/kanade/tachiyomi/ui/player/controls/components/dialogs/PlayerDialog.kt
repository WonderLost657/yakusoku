package eu.kanade.tachiyomi.ui.player.controls.components.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicTokens
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun PlayerDialog(
    title: String,
    modifier: Modifier = Modifier,
    onConfirmRequest: (() -> Unit)? = null,
    onDismissRequest: () -> Unit,
    content: @Composable (() -> Unit)? = null,
) {
    val onConfirm = {
        onConfirmRequest?.invoke()
        onDismissRequest()
    }

    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            shape = CinematicTokens.ShapeLarge,
            color = CinematicTokens.DarkElevatedSurface,
            border = BorderStroke(1.dp, CinematicTokens.DarkDivider),
            modifier = Modifier.fillMaxWidth(),
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = title,
                    style = CinematicTokens.SectionHeadingStyle.copy(
                        fontWeight = FontWeight.Bold,
                        color = CinematicTokens.DarkTextPrimary,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))

                content?.invoke()

                if (onConfirmRequest != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = onDismissRequest,
                            colors = ButtonDefaults.textButtonColors(contentColor = CinematicTokens.DarkTextSecondary),
                        ) {
                            Text(stringResource(MR.strings.action_cancel))
                        }

                        TextButton(
                            onClick = onConfirm,
                            colors = ButtonDefaults.textButtonColors(contentColor = CinematicTokens.DarkAccentGold),
                        ) {
                            Text(
                                text = stringResource(MR.strings.action_ok),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}
