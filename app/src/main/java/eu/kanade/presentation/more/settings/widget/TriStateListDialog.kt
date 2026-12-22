package eu.kanade.presentation.more.settings.widget

import android.annotation.SuppressLint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DisabledByDefault
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private enum class State {
    CHECKED,
    INVERSED,
    UNCHECKED,
}

@SuppressLint("ComposeParameterOrder")
@Composable
fun <T> TriStateListDialog(
    title: String,
    message: String? = null,
    items: List<T>,
    initialChecked: List<T>,
    initialInversed: List<T>,
    itemLabel: @Composable (T) -> String,
    onDismissRequest: () -> Unit,
    onValueChanged: (newIncluded: List<T>, newExcluded: List<T>) -> Unit,
) {
    val selected = remember {
        items
            .map {
                when (it) {
                    in initialChecked -> State.CHECKED
                    in initialInversed -> State.INVERSED
                    else -> State.UNCHECKED
                }
            }
            .toMutableStateList()
    }
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        message = message,
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            val included = items.mapIndexedNotNull { index, category ->
                if (selected[index] == State.CHECKED) category else null
            }
            val excluded = items.mapIndexedNotNull { index, category ->
                if (selected[index] == State.INVERSED) category else null
            }
            onValueChanged(included, excluded)
        },
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismissRequest,
        content = {
            Box(modifier = Modifier.heightIn(max = 360.dp)) {
                val listState = rememberLazyListState()
                LazyColumn(state = listState) {
                    itemsIndexed(items = items) { index, item ->
                        val state = selected[index]
                        Row(
                            modifier = Modifier
                                .clip(CinematicTheme.shapes.small)
                                .clickable {
                                    selected[index] = when (state) {
                                        State.UNCHECKED -> State.CHECKED
                                        State.CHECKED -> State.INVERSED
                                        State.INVERSED -> State.UNCHECKED
                                    }
                                }
                                .semantics {
                                    stateDescription = when (state) {
                                        State.UNCHECKED -> "Unselected"
                                        State.CHECKED -> "Included"
                                        State.INVERSED -> "Excluded"
                                    }
                                }
                                .defaultMinSize(minHeight = 48.dp)
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                modifier = Modifier.padding(end = 16.dp),
                                imageVector = when (state) {
                                    State.UNCHECKED -> Icons.Rounded.CheckBoxOutlineBlank
                                    State.CHECKED -> Icons.Rounded.CheckBox
                                    State.INVERSED -> Icons.Rounded.DisabledByDefault
                                },
                                tint = if (state == State.UNCHECKED) {
                                    CinematicTokens.TextSecondary
                                } else {
                                    CinematicTheme.colors.accent
                                },
                                contentDescription = null,
                            )
                            Text(
                                text = itemLabel(item),
                                style = CinematicTokens.BodyMediumStyle,
                                color = CinematicTokens.TextPrimary,
                            )
                        }
                    }
                }

                if (listState.canScrollBackward) {
                    HorizontalDivider(
                        color = CinematicTheme.colors.divider,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
                if (listState.canScrollForward) {
                    HorizontalDivider(
                        color = CinematicTheme.colors.divider,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        },
    )
}
