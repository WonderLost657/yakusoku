package eu.kanade.presentation.browse

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.runtime.Composable
import eu.kanade.presentation.theme.KineticDialog
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun RemoveEntryDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    entryToRemove: String,
) {
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.are_you_sure),
        icon = Icons.Outlined.DeleteOutline,
        message = stringResource(MR.strings.remove_manga, entryToRemove),
        confirmText = stringResource(MR.strings.action_remove),
        onConfirm = {
            onDismissRequest()
            onConfirm()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        isDestructive = true,
    )
}
