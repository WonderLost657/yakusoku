package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import kotlinx.coroutines.launch
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun EditTextPreferenceWidget(
    title: String,
    subtitle: String?,
    dialogSubtitle: String? = null,
    icon: ImageVector?,
    value: String,
    onConfirm: suspend (String) -> Boolean,
    singleLine: Boolean = true,
    canBeBlank: Boolean = false,
    formatSubtitle: Boolean = true,
    validate: (String) -> Boolean = { true },
    errorMessage: @Composable ((String) -> String)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = if (formatSubtitle) subtitle?.format(value) else subtitle,
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown) {
        val scope = rememberCoroutineScope()
        val onDismissRequest = { isDialogShown = false }
        var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(value))
        }
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            KineticDialogSurface(
                shape = CinematicTokens.ShapeDialog,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 16.dp),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(text = title, style = CinematicTokens.SectionHeadingStyle, color = CinematicTokens.TextPrimary)
                    if (dialogSubtitle != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = dialogSubtitle,
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = textFieldValue,
                        onValueChange = { textFieldValue = it },
                        colors = cinematicOutlinedTextFieldColors(),
                        shape = CinematicTokens.ShapeGroupedSurface,
                        trailingIcon = {
                            if ((textFieldValue.text.isBlank() && !canBeBlank) || !validate(textFieldValue.text)) {
                                Icon(
                                    imageVector = Icons.Filled.Error,
                                    contentDescription = null,
                                    tint = CinematicTokens.Error,
                                )
                            } else {
                                IconButton(onClick = { textFieldValue = TextFieldValue("") }) {
                                    Icon(
                                        imageVector = Icons.Filled.Cancel,
                                        contentDescription = "Clear",
                                        tint = CinematicTokens.TextSecondary,
                                    )
                                }
                            }
                        },
                        supportingText = {
                            if (!validate(textFieldValue.text) && errorMessage != null) {
                                Text(errorMessage(textFieldValue.text), color = CinematicTokens.Error)
                            }
                        },
                        keyboardOptions = keyboardOptions,
                        isError = (textFieldValue.text.isBlank() && !canBeBlank) || !validate(textFieldValue.text),
                        singleLine = singleLine,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        CinematicTextButton(
                            text = stringResource(MR.strings.action_cancel),
                            onClick = onDismissRequest,
                            contentColor = CinematicTokens.TextSecondary,
                        )
                        CinematicPrimaryButton(
                            text = stringResource(MR.strings.action_ok),
                            enabled = textFieldValue.text != value &&
                                (textFieldValue.text.isNotBlank() || canBeBlank) &&
                                validate(textFieldValue.text),
                            onClick = {
                                scope.launch {
                                    if (onConfirm(textFieldValue.text)) {
                                        onDismissRequest()
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
