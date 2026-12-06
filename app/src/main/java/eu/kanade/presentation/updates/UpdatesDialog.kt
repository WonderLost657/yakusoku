package eu.kanade.presentation.updates

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.runtime.Composable
import eu.kanade.presentation.theme.KineticDialog
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun UpdatesDeleteConfirmationDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    isManga: Boolean,
) {
    val title = if (isManga) MR.strings.confirm_delete_chapters else AYMR.strings.confirm_delete_episodes
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.are_you_sure),
        icon = Icons.Outlined.DeleteOutline,
        message = stringResource(title),
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            onConfirm()
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        isDestructive = true,
    )
}
