package eu.kanade.presentation.entries.manga.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicBottomSheetDragHandle
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.source.MangaSource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaSourcePicker(
    selectedSourceId: Long?,
    availableSources: List<MangaSource>,
    onSourceSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    fallbackSourceName: String? = null,
    mangaTitle: String? = null,
    isLoading: Boolean = false,
    errorText: String? = null,
    resetLabel: String = "Reset to original source",
) {
    var sheetOpen by remember { mutableStateOf(false) }
    var pendingSourceId by remember(selectedSourceId, sheetOpen) { mutableStateOf(selectedSourceId) }
    val selectedSource = remember(selectedSourceId, availableSources) {
        availableSources.find { it.id == selectedSourceId }
    }
    val displaySource = selectedSource?.name ?: fallbackSourceName ?: "None selected"

    Column(modifier = modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
            shape = CinematicTokens.ShapeCard,
            color = CinematicTokens.Surface,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        pendingSourceId = selectedSourceId
                        sheetOpen = true
                    }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Source: ",
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                    )
                    Text(
                        text = if (isLoading) "$displaySource · Loading..." else displaySource,
                        style = CinematicTokens.BodySmallStyle.copy(fontWeight = FontWeight.Medium),
                        color = CinematicTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "Switch",
                    style = CinematicTokens.LabelMediumStyle,
                    color = CinematicTokens.AccentGold,
                )
            }
        }
        if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText,
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                modifier = Modifier.padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 2.dp),
            )
        }
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { sheetOpen = false },
            sheetState = sheetState,
            shape = CinematicTokens.ShapeSheetV2,
            containerColor = CinematicTokens.Surface,
            contentColor = CinematicTokens.TextPrimary,
            scrimColor = CinematicTokens.Scrim,
            dragHandle = { CinematicBottomSheetDragHandle() },
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp),
                ) {
                    Text(
                        text = "Select reading source",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = CinematicTokens.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    if (!mangaTitle.isNullOrBlank()) {
                        Text(
                            text = mangaTitle,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = CinematicTokens.TextSecondary,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                HorizontalDivider(color = CinematicTokens.Divider)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .selectableGroup()
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (availableSources.isEmpty()) {
                        Text(
                            text = "No compatible installed sources available.",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = CinematicTokens.TextSecondary,
                            ),
                            modifier = Modifier.padding(20.dp),
                        )
                    } else {
                        availableSources.forEach { source ->
                            val isSelected = source.id == pendingSourceId
                            val isCurrentSaved = source.id == selectedSourceId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.RadioButton,
                                        onClick = { pendingSourceId = source.id },
                                    )
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = source.name,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = CinematicTokens.TextPrimary,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = if (isCurrentSaved) {
                                        "Currently selected · ${source.lang.uppercase()}"
                                    } else {
                                        "Available · ${source.lang.uppercase()}"
                                    }
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = if (isSelected) {
                                                CinematicTokens.AccentGold
                                            } else {
                                                CinematicTokens.TextSecondary
                                            },
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) {
                                                CinematicTokens.AccentGold
                                            } else {
                                                CinematicTokens.Divider
                                            },
                                            shape = CircleShape,
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(CinematicTokens.AccentGold),
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = CinematicTokens.Divider)
                        }
                        if (selectedSourceId != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectable(
                                        selected = pendingSourceId == null,
                                        role = Role.RadioButton,
                                        onClick = { pendingSourceId = null },
                                    )
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = resetLabel,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = CinematicTokens.TextSecondary,
                                    ),
                                )
                            }
                            HorizontalDivider(color = CinematicTokens.Divider)
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CinematicPrimaryButton(
                        text = "Confirm source",
                        onClick = {
                            onSourceSelected(pendingSourceId)
                            sheetOpen = false
                        },
                        enabled = availableSources.isNotEmpty() || selectedSourceId != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CinematicTextButton(
                        text = "Cancel",
                        onClick = { sheetOpen = false },
                        contentColor = CinematicTokens.TextSecondary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}
