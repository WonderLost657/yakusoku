package eu.kanade.presentation.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.PreviewLightDark
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.random.Random

@Composable
fun HistoryDeleteDialog(
    onDismissRequest: () -> Unit,
    onDelete: (Boolean) -> Unit,
    isManga: Boolean,
) {
    var removeEverything by remember { mutableStateOf(false) }

    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.action_remove),
        icon = Icons.Outlined.DeleteOutline,
        confirmText = stringResource(MR.strings.action_remove),
        onConfirm = {
            onDelete(removeEverything)
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        isDestructive = true,
        content = {
            Column(
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
            ) {
                val subtitle = if (isManga) {
                    "Remove this entry from Reading History and Continue Reading. Your library membership, bookmarks, and chapter progress will not be changed."
                } else {
                    stringResource(AYMR.strings.dialog_with_checkbox_remove_description_anime)
                }
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextSecondary),
                )

                LabeledCheckbox(
                    label = if (isManga) {
                        "Remove all reading history entries for this manga"
                    } else {
                        stringResource(AYMR.strings.dialog_with_checkbox_reset_anime)
                    },
                    checked = removeEverything,
                    onCheckedChange = { removeEverything = it },
                )
            }
        },
    )
}

@Composable
fun HistoryDeleteAllDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    isManga: Boolean = false,
) {
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.action_remove_everything),
        icon = Icons.Outlined.DeleteOutline,
        message = if (isManga) {
            "Remove all reading history entries? Titles in your library, chapter read states, and bookmarks will not be deleted."
        } else {
            stringResource(MR.strings.clear_history_confirmation)
        },
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            onDelete()
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        isDestructive = true,
    )
}

@PreviewLightDark
@Composable
private fun HistoryDeleteDialogPreview() {
    TachiyomiPreviewTheme {
        HistoryDeleteDialog(
            onDismissRequest = {},
            onDelete = {},
            isManga = Random.nextBoolean(),
        )
    }
}
