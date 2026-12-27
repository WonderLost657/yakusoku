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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicBottomSheetDragHandle
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.source.MangaSource
import eu.kanade.tachiyomi.source.model.SManga

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaSourcePicker(
    selectedSourceId: Long?,
    availableSources: List<MangaSource>,
    onSourceSelected: (Long?) -> Unit,
    modifier: Modifier = Modifier,
    fallbackSourceName: String? = null,
    mangaTitle: String? = null,
    isAutoSelected: Boolean = false,
    isLoading: Boolean = false,
    errorText: String? = null,
    resetLabel: String = "Reset to original source",
    manualCandidates: List<SManga> = emptyList(),
    manualSourceId: Long? = null,
    isManualSearching: Boolean = false,
    manualSearchError: String? = null,
    onSearchManualCandidates: ((sourceId: Long, query: String) -> Unit)? = null,
    onSelectManualCandidate: ((sourceId: Long, candidate: SManga) -> Unit)? = null,
    openRequestKey: Int = 0,
) {
    var sheetOpen by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(openRequestKey) {
        if (openRequestKey > 0) {
            sheetOpen = true
        }
    }
    var pendingSourceId by remember(selectedSourceId) { mutableStateOf(selectedSourceId) }
    var manualPickerSourceId by remember { mutableStateOf<Long?>(null) }
    var manualQuery by remember(mangaTitle, manualPickerSourceId) { mutableStateOf(mangaTitle.orEmpty()) }
    val selectedSource = remember(selectedSourceId, availableSources) {
        availableSources.find { it.id == selectedSourceId }
    }
    val displaySource = selectedSource?.name ?: fallbackSourceName ?: "None selected"
    val canPickManually = onSearchManualCandidates != null && onSelectManualCandidate != null
    val activeManualSource = remember(manualPickerSourceId, availableSources) {
        manualPickerSourceId?.let { id -> availableSources.find { it.id == id } }
    }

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
                        manualPickerSourceId = null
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
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isAutoSelected && selectedSource != null) {
                        Surface(
                            modifier = Modifier.padding(start = 6.dp),
                            shape = RoundedCornerShape(4.dp),
                            color = CinematicTokens.AccentGold.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CinematicTokens.AccentGold.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = "Auto",
                                style = CinematicTokens.LabelTagStyle,
                                color = CinematicTokens.AccentGold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "Switch",
                    style = CinematicTokens.LabelMediumStyle,
                    color = CinematicTokens.AccentGold,
                )
            }
        }
        if (!errorText.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = errorText,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (canPickManually && manualSourceId != null) {
                    Text(
                        text = "Pick match manually",
                        style = CinematicTokens.LabelMediumStyle,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier
                            .clickable {
                                pendingSourceId = manualSourceId
                                manualPickerSourceId = manualSourceId
                                manualQuery = mangaTitle.orEmpty()
                                sheetOpen = true
                            }
                            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
                    )
                }
            }
        }
    }

    if (sheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                sheetOpen = false
                manualPickerSourceId = null
            },
            sheetState = sheetState,
            shape = CinematicTokens.ShapeSheetV2,
            containerColor = CinematicTokens.Surface,
            contentColor = CinematicTokens.TextPrimary,
            scrimColor = CinematicTokens.Scrim,
            dragHandle = { CinematicBottomSheetDragHandle() },
        ) {
            if (canPickManually && activeManualSource != null) {
                ManualCandidatePickerContent(
                    source = activeManualSource,
                    query = manualQuery,
                    onQueryChange = { manualQuery = it },
                    candidates = if (manualSourceId == activeManualSource.id) manualCandidates else emptyList(),
                    isSearching = isManualSearching,
                    errorText = if (manualSourceId == activeManualSource.id) manualSearchError else null,
                    onSearch = { onSearchManualCandidates(activeManualSource.id, manualQuery) },
                    onCandidateSelected = { candidate ->
                        onSelectManualCandidate(activeManualSource.id, candidate)
                        sheetOpen = false
                        manualPickerSourceId = null
                    },
                    onBack = { manualPickerSourceId = null },
                )
            } else {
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
                        if (canPickManually && pendingSourceId != null) {
                            CinematicTextButton(
                                text = "Pick match manually",
                                onClick = {
                                    val targetId = pendingSourceId ?: return@CinematicTextButton
                                    manualPickerSourceId = targetId
                                    manualQuery = mangaTitle.orEmpty()
                                    if (manualSourceId != targetId || manualCandidates.isEmpty()) {
                                        onSearchManualCandidates(targetId, manualQuery)
                                    }
                                },
                                contentColor = CinematicTokens.AccentGold,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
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
}

@Composable
private fun ManualCandidatePickerContent(
    source: MangaSource,
    query: String,
    onQueryChange: (String) -> Unit,
    candidates: List<SManga>,
    isSearching: Boolean,
    errorText: String?,
    onSearch: () -> Unit,
    onCandidateSelected: (SManga) -> Unit,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pick match manually",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = CinematicTokens.TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Text(
                        text = "${source.name} (${source.lang.uppercase()})",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = CinematicTokens.TextSecondary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CinematicTextButton(
                    text = "Sources",
                    onClick = onBack,
                    contentColor = CinematicTokens.TextSecondary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = { Text("Search alternate title") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CinematicTokens.AccentGold,
                        unfocusedBorderColor = CinematicTokens.Divider,
                        focusedTextColor = CinematicTokens.TextPrimary,
                        unfocusedTextColor = CinematicTokens.TextPrimary,
                        cursorColor = CinematicTokens.AccentGold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                CinematicTextButton(
                    text = "Search",
                    onClick = onSearch,
                    enabled = query.isNotBlank() && !isSearching,
                    contentColor = CinematicTokens.AccentGold,
                )
            }
        }
        if (isSearching) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = CinematicTokens.AccentGold,
            )
        }
        HorizontalDivider(color = CinematicTokens.Divider)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            when {
                !errorText.isNullOrBlank() -> {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = CinematicTokens.TextSecondary,
                        ),
                        modifier = Modifier.padding(20.dp),
                    )
                }
                !isSearching && candidates.isEmpty() -> {
                    Text(
                        text = "No results yet. Try an alternate scanlation title.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = CinematicTokens.TextSecondary,
                        ),
                        modifier = Modifier.padding(20.dp),
                    )
                }
                else -> {
                    candidates.forEach { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCandidateSelected(candidate) }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = candidate.thumbnail_url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(62.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CinematicTokens.Divider),
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = candidate.title,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = CinematicTokens.TextPrimary,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = listOfNotNull(
                                    candidate.author?.takeIf { it.isNotBlank() },
                                    formatStatus(candidate.status),
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = CinematicTokens.TextSecondary,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = CinematicTokens.Divider)
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            CinematicTextButton(
                text = "Cancel",
                onClick = onBack,
                contentColor = CinematicTokens.TextSecondary,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun formatStatus(status: Int): String? = when (status) {
    SManga.ONGOING -> "Ongoing"
    SManga.COMPLETED -> "Completed"
    SManga.LICENSED -> "Licensed"
    SManga.PUBLISHING_FINISHED -> "Publishing finished"
    SManga.CANCELLED -> "Cancelled"
    SManga.ON_HIATUS -> "On hiatus"
    else -> null
}
