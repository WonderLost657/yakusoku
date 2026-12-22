package eu.kanade.presentation.category.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.core.preference.asToggleableState
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.KineticDialogSurface
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import tachiyomi.core.common.preference.CheckboxState
import tachiyomi.domain.category.model.Category
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Duration.Companion.seconds

@Composable
fun CategoryCreateDialog(
    onDismissRequest: () -> Unit,
    onCreate: (String) -> Unit,
    categories: ImmutableList<String>,
) {
    var name by remember { mutableStateOf("") }

    val focusRequester = remember { FocusRequester() }
    val nameAlreadyExists = remember(name) { categories.contains(name) }

    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.action_add_category),
        confirmText = stringResource(MR.strings.action_add),
        confirmEnabled = name.isNotEmpty() && !nameAlreadyExists,
        onConfirm = {
            onCreate(name)
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        content = {
            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                value = name,
                onValueChange = { name = it },
                label = {
                    Text(text = stringResource(MR.strings.name))
                },
                supportingText = {
                    val msgRes = if (name.isNotEmpty() && nameAlreadyExists) {
                        MR.strings.error_category_exists
                    } else {
                        MR.strings.information_required_plain
                    }
                    Text(text = stringResource(msgRes))
                },
                isError = name.isNotEmpty() && nameAlreadyExists,
                singleLine = true,
            )
        },
    )

    LaunchedEffect(focusRequester) {
        // TODO: https://issuetracker.google.com/issues/204502668
        delay(0.1.seconds)
        focusRequester.requestFocus()
    }
}

@Composable
fun CategoryRenameDialog(
    onDismissRequest: () -> Unit,
    onRename: (String) -> Unit,
    categories: ImmutableList<String>,
    category: String,
) {
    var name by remember { mutableStateOf(category) }
    var valueHasChanged by remember { mutableStateOf(false) }

    val focusRequester = remember { FocusRequester() }
    val nameAlreadyExists = remember(name) { categories.contains(name) }

    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.action_rename_category),
        confirmText = stringResource(MR.strings.action_ok),
        confirmEnabled = valueHasChanged && !nameAlreadyExists,
        onConfirm = {
            onRename(name)
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        content = {
            OutlinedTextField(
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                value = name,
                onValueChange = {
                    valueHasChanged = name != it
                    name = it
                },
                label = { Text(text = stringResource(MR.strings.name)) },
                supportingText = {
                    val msgRes = if (valueHasChanged && nameAlreadyExists) {
                        MR.strings.error_category_exists
                    } else {
                        MR.strings.information_required_plain
                    }
                    Text(text = stringResource(msgRes))
                },
                isError = valueHasChanged && nameAlreadyExists,
                singleLine = true,
            )
        },
    )

    LaunchedEffect(focusRequester) {
        // TODO: https://issuetracker.google.com/issues/204502668
        delay(0.1.seconds)
        focusRequester.requestFocus()
    }
}

@Composable
fun CategoryDeleteDialog(
    onDismissRequest: () -> Unit,
    onDelete: () -> Unit,
    category: String,
) {
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.delete_category),
        message = stringResource(MR.strings.delete_category_confirmation, category),
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            onDelete()
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        isDestructive = true,
    )
}

@Composable
fun ChangeCategoryDialog(
    initialSelection: ImmutableList<CheckboxState<Category>>,
    onDismissRequest: () -> Unit,
    onEditCategories: () -> Unit,
    onConfirm: (List<Long>, List<Long>) -> Unit,
) {
    if (initialSelection.isEmpty()) {
        KineticDialog(
            onDismissRequest = onDismissRequest,
            title = stringResource(MR.strings.action_move_category),
            message = stringResource(MR.strings.information_empty_category_dialog),
            confirmText = stringResource(MR.strings.action_edit_categories),
            onConfirm = {
                onDismissRequest()
                onEditCategories()
            },
            dismissText = stringResource(MR.strings.action_cancel),
        )
        return
    }
    var selection by remember { mutableStateOf(initialSelection) }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        KineticDialogSurface(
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
                    text = stringResource(MR.strings.action_move_category),
                    style = CinematicTokens.HeadlineMediumStyle.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 18.sp,
                        color = CinematicTokens.TextPrimary,
                    ),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    selection.forEach { checkbox ->
                        val onChange: (CheckboxState<Category>) -> Unit = {
                            val index = selection.indexOf(it)
                            if (index != -1) {
                                val mutableList = selection.toMutableList()
                                mutableList[index] = it.next()
                                selection = mutableList.toList().toImmutableList()
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChange(checkbox) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            when (checkbox) {
                                is CheckboxState.TriState -> {
                                    TriStateCheckbox(
                                        state = checkbox.asToggleableState(),
                                        onClick = { onChange(checkbox) },
                                    )
                                }
                                is CheckboxState.State -> {
                                    Checkbox(
                                        checked = checkbox.isChecked,
                                        onCheckedChange = { onChange(checkbox) },
                                    )
                                }
                            }

                            Text(
                                text = checkbox.value.visualName,
                                style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextPrimary),
                                modifier = Modifier.padding(horizontal = MaterialTheme.padding.medium),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CinematicTextButton(
                        text = stringResource(MR.strings.action_edit),
                        onClick = {
                            onDismissRequest()
                            onEditCategories()
                        },
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    CinematicTextButton(
                        text = stringResource(MR.strings.action_cancel),
                        onClick = onDismissRequest,
                        contentColor = CinematicTokens.TextSecondary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    CinematicPrimaryButton(
                        text = stringResource(MR.strings.action_ok),
                        onClick = {
                            onDismissRequest()
                            onConfirm(
                                selection
                                    .filter {
                                        it is CheckboxState.State.Checked || it is CheckboxState.TriState.Include
                                    }
                                    .map { it.value.id },
                                selection
                                    .filter { it is CheckboxState.State.None || it is CheckboxState.TriState.None }
                                    .map { it.value.id },
                            )
                        },
                    )
                }
            }
        }
    }
}
