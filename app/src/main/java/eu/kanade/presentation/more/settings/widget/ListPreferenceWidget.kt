package eu.kanade.presentation.more.settings.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.cinematicRadioColors
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun <T> ListPreferenceWidget(
    value: T,
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    entries: Map<out T, String>,
    onValueChange: (T) -> Unit,
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown) {
        Dialog(
            onDismissRequest = { isDialogShown = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            KineticDialogSurface(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .padding(vertical = 16.dp),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = title,
                        style = CinematicTokens.TitleMediumStyle.copy(
                            color = CinematicTokens.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                        ),
                    )
                    Spacer(Modifier.height(14.dp))
                    Box(modifier = Modifier.heightIn(max = 360.dp)) {
                        val state = rememberLazyListState()
                        ScrollbarLazyColumn(state = state) {
                            entries.forEach { current ->
                                val isSelected = value == current.key
                                item {
                                    DialogRow(
                                        label = current.value,
                                        isSelected = isSelected,
                                        onSelected = {
                                            onValueChange(current.key!!)
                                            isDialogShown = false
                                        },
                                    )
                                }
                            }
                        }
                        if (state.canScrollBackward) {
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.TopCenter),
                                color = CinematicTheme.colors.divider,
                            )
                        }
                        if (state.canScrollForward) {
                            HorizontalDivider(
                                modifier = Modifier.align(Alignment.BottomCenter),
                                color = CinematicTheme.colors.divider,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End,
                    ) {
                        CinematicTextButton(
                            text = stringResource(MR.strings.action_cancel),
                            onClick = { isDialogShown = false },
                            contentColor = CinematicTheme.colors.accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogRow(
    label: String,
    isSelected: Boolean,
    onSelected: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(
                selected = isSelected,
                onClick = { if (!isSelected) onSelected() },
            )
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = cinematicRadioColors(),
        )
        Text(
            text = label,
            style = CinematicTokens.BodyLargeStyle.copy(color = CinematicTokens.TextPrimary),
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}
