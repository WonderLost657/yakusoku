package eu.kanade.presentation.library

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import eu.kanade.presentation.theme.KineticDialog
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun DeleteLibraryEntryDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    isManga: Boolean,
) {
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.action_remove),
        confirmText = stringResource(MR.strings.action_remove),
        onConfirm = {
            onDismissRequest()
            onConfirm()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismissRequest,
        isDestructive = true,
    ) {
        Text(stringResource(if (isManga) AYMR.strings.manga_from_library else AYMR.strings.anime_from_library))
    }
}
