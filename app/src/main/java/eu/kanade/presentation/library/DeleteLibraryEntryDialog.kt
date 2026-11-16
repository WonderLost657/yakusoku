package eu.kanade.presentation.library

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.icerock.moko.resources.StringResource
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.LabeledCheckbox
import tachiyomi.presentation.core.i18n.stringResource

import eu.kanade.presentation.theme.KineticDialog

@Composable
fun DeleteLibraryEntryDialog(
    containsLocalEntry: Boolean,
    onDismissRequest: () -> Unit,
    onConfirm: (Boolean, Boolean) -> Unit,
    isManga: Boolean,
) {
    var list by remember {
        mutableStateOf(
            buildList<CheckboxState.State<StringResource>> {
                val checkbox1 = if (isManga) AYMR.strings.manga_from_library else AYMR.strings.anime_from_library
                add(CheckboxState.State.None(checkbox1))
                if (!containsLocalEntry) {
                    val checkbox2 = if (isManga) MR.strings.downloaded_chapters else AYMR.strings.downloaded_episodes
                    add(CheckboxState.State.None(checkbox2))
                }
            },
        )
    }
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.action_remove),
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = if (list.any { it.isChecked }) {
            {
                onDismissRequest()
                onConfirm(
                    list[0].isChecked,
                    list.getOrElse(1) { CheckboxState.State.None(0) }.isChecked,
                )
            }
        } else null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismissRequest,
        isDestructive = true,
    ) {
        Column {
            list.forEach { state ->
                LabeledCheckbox(
                    label = stringResource(state.value),
                    checked = state.isChecked,
                    onCheckedChange = {
                        val index = list.indexOf(state)
                        if (index != -1) {
                            val mutableList = list.toMutableList()
                            mutableList[index] = state.next() as CheckboxState.State<StringResource>
                            list = mutableList.toList()
                        }
                    },
                )
            }
        }
    }
}
