package eu.kanade.presentation.more.settings.screen.data

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator
import eu.kanade.tachiyomi.data.tasterank.TasteRankModelStore
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSyncService
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.ytie.model.YtieAnimeAggregateRecord
import tachiyomi.domain.ytie.repository.YtieEventRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

private data class YtieAnimeTargetItem(
    val aggregate: YtieAnimeAggregateRecord,
    val displayTitle: String,
)

private const val YTIE_EXPORT_FILENAME = "yakusoku_ytie_behavioural_export.json"

internal val YTIE_RETENTION_OPTIONS: List<Pair<Int, String>> = listOf(
    30 to "30 days",
    90 to "90 days",
    180 to "180 days",
    365 to "365 days",
    0 to "Keep indefinitely",
)

internal const val YTIE_PRIVACY_INFO =
    "Behavioural recording stays local-first on this device. Clearing history or behavioural data never " +
        "deletes your anime library, watch progress, or backups."

private class YtieBehaviouralState(
    val ytiePreferences: YtiePreferences,
    val ytieEngine: YtieBehaviouralEngine,
    val enabled: Boolean,
    val useTrackerTaste: Boolean,
    val retentionDays: Int,
    val retainSearchQuery: Boolean,
    val statusLabel: String,
    val volumeSummary: String,
    val onToggleEnabled: (Boolean) -> Unit,
    val onToggleUseTrackerTaste: (Boolean) -> Unit,
    val onToggleSearchQuery: (Boolean) -> Unit,
    val onSelectRetention: (Int) -> Unit,
    val onRefresh: () -> Unit,
    val onExport: () -> Unit,
    val onOpenSelectiveDelete: () -> Unit,
    val onOpenClearAll: () -> Unit,
)

@Composable
private fun rememberYtieBehaviouralState(): YtieBehaviouralState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ytiePreferences = remember { Injekt.get<YtiePreferences>() }
    val ytieRepository = remember { Injekt.get<YtieEventRepository>() }
    val ytieEngine = remember { Injekt.get<YtieBehaviouralEngine>() }
    val getAnime = remember { Injekt.get<GetAnime>() }

    val enabledPref = remember(ytiePreferences) { ytiePreferences.enabled() }
    val useTrackerTastePref = remember(ytiePreferences) { ytiePreferences.useTrackerTaste() }
    val searchQueryPref = remember(ytiePreferences) { ytiePreferences.storeSearchQueryText() }
    val retentionPref = remember(ytiePreferences) { ytiePreferences.rawEventRetentionDays() }

    val enabled by enabledPref.collectPrefAsState()
    val useTrackerTaste by useTrackerTastePref.collectPrefAsState()
    val retainSearchQuery by searchQueryPref.collectPrefAsState()
    val retentionDays by retentionPref.collectPrefAsState()
    var refreshSema by remember { mutableIntStateOf(0) }
    val stats by remember(ytieRepository) { ytieRepository.subscribeStorageStats() }.collectAsState(initial = null)
    var showClearAllDialog by remember { mutableStateOf(false) }
    var showSelectiveDeleteDialog by remember { mutableStateOf(false) }
    var animeTargets by remember { mutableStateOf<List<YtieAnimeTargetItem>>(emptyList()) }

    LaunchedEffect(refreshSema, showSelectiveDeleteDialog) {
        if (showSelectiveDeleteDialog) {
            animeTargets = withContext(Dispatchers.IO) {
                ytieRepository.getAllAnimeAggregates().map { agg ->
                    val title = agg.localAnimeId?.let { id -> runCatching { getAnime.await(id)?.title }.getOrNull() }
                        ?: agg.canonicalAnimeKey
                    YtieAnimeTargetItem(agg, title)
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                ytieEngine.flush()
                val doc = withContext(Dispatchers.IO) {
                    ytieRepository.buildExportDocument(ytiePreferences.deviceId())
                }
                val encoded = withContext(Dispatchers.Default) {
                    Json {
                        prettyPrint = true
                        encodeDefaults = true
                    }.encodeToString(doc)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encoded.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
            }.onSuccess {
                context.toast("Behavioural history exported")
            }.onFailure {
                context.toast("Failed to export behavioural data")
            }
        }
    }

    val colors = CinematicTheme.colors

    if (showClearAllDialog) {
        KineticDialog(
            onDismissRequest = { showClearAllDialog = false },
            title = "Clear behavioural history?",
            icon = Icons.Outlined.DeleteOutline,
            message =
            "Deletes all locally recorded behavioural events, playback timelines, sessions, and aggregates. Your " +
                "anime library, watch progress, and backups remain untouched.",
            confirmText = "Clear data",
            onConfirm = {
                showClearAllDialog = false
                scope.launch(Dispatchers.IO) {
                    ytieEngine.clearAllData()
                    runCatching { Injekt.get<SourcePreferences>().clearSourceSelectionStats() }
                    runCatching { Injekt.get<TasteRankModelStore>().clear() }
                    runCatching { Injekt.get<TasteRankCoordinator>().setOptionalModelArtifact(null) }
                    runCatching { Injekt.get<TrackerTasteSnapshotStore>().clear() }
                    ytiePreferences.lastTrackerTasteSyncUtcMs().set(0L)
                    runCatching { Injekt.get<ReadingStore>().invalidateTrackerTaste() }
                    withContext(Dispatchers.Main) {
                        refreshSema++
                        context.toast("Behavioural history cleared")
                    }
                }
            },
            isDestructive = true,
        )
    }

    if (showSelectiveDeleteDialog) {
        Dialog(
            onDismissRequest = { showSelectiveDeleteDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            KineticDialogSurface(
                shape = CinematicTokens.ShapeDialog,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 16.dp),
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Delete anime behavioural data",
                        style = CinematicTokens.HeadlineMediumStyle.copy(
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (animeTargets.isEmpty()) {
                        Text(
                            text = "No anime behavioural records stored.",
                            style = CinematicTokens.BodyMediumStyle,
                            color = colors.textSecondary,
                        )
                    } else {
                        LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                            items(animeTargets, key = { it.aggregate.canonicalAnimeKey }) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            scope.launch(Dispatchers.IO) {
                                                ytieEngine.deleteAnimeData(
                                                    canonicalAnimeKey = item.aggregate.canonicalAnimeKey,
                                                    localAnimeId = item.aggregate.localAnimeId,
                                                )
                                                withContext(Dispatchers.Main) {
                                                    refreshSema++
                                                    animeTargets = animeTargets.filterNot {
                                                        it.aggregate.canonicalAnimeKey == item.aggregate
                                                            .canonicalAnimeKey
                                                    }
                                                    context.toast("Deleted records for ${item.displayTitle}")
                                                }
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.displayTitle,
                                            style = CinematicTokens.BodyMediumStyle,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text =
                                            "${item.aggregate.playbackSessionCount} playback · " +
                                                "${item.aggregate.detailsVisitCount} visits",
                                            style = CinematicTokens.BodySmallStyle,
                                            color = colors.textSecondary,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete records for ${item.displayTitle}",
                                        tint = colors.error,
                                    )
                                }
                                HorizontalDivider(color = colors.divider)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        CinematicTextButton(
                            text = "Close",
                            onClick = { showSelectiveDeleteDialog = false },
                            contentColor = colors.textSecondary,
                        )
                    }
                }
            }
        }
    }

    val volumeSummary = stats?.let { s ->
        val sizeStr = Formatter.formatShortFileSize(context, s.approxSizeBytes)
        "${s.eventCount} events · ${s.playbackSessionCount} playback sessions · ${s.episodeTimelineCount} timelines " +
            "($sizeStr)"
    } ?: "Calculating local storage..."

    val statusLabel = if (enabled) {
        if (ytieEngine.isRecordingActive()) "Active (local-first only)" else "Paused (Incognito active)"
    } else {
        "Disabled"
    }

    return YtieBehaviouralState(
        ytiePreferences = ytiePreferences,
        ytieEngine = ytieEngine,
        enabled = enabled,
        useTrackerTaste = useTrackerTaste,
        retentionDays = retentionDays,
        retainSearchQuery = retainSearchQuery,
        statusLabel = statusLabel,
        volumeSummary = volumeSummary,
        onToggleEnabled = { newValue ->
            enabledPref.set(newValue)
            ytieEngine.onRecordingToggled(newValue)
        },
        onToggleUseTrackerTaste = { newValue ->
            useTrackerTastePref.set(newValue)
            scope.launch(Dispatchers.IO) {
                val service = runCatching { Injekt.get<TrackerTasteSyncService>() }.getOrNull() ?: return@launch
                if (newValue) {
                    runCatching { service.syncConnectedTrackers(force = false) }
                } else {
                    runCatching { service.refreshYtie() }
                }
            }
        },
        onToggleSearchQuery = { newValue ->
            searchQueryPref.set(newValue)
        },
        onSelectRetention = { days ->
            retentionPref.set(days)
            scope.launch {
                ytieEngine.runRetentionPruneNow()
                refreshSema++
            }
        },
        onRefresh = { refreshSema++ },
        onExport = { exportLauncher.launch(YTIE_EXPORT_FILENAME) },
        onOpenSelectiveDelete = { showSelectiveDeleteDialog = true },
        onOpenClearAll = { showClearAllDialog = true },
    )
}

@Composable
fun YtieBehaviouralSettingsCard() {
    val state = rememberYtieBehaviouralState()
    var showRetentionDialog by remember { mutableStateOf(false) }

    if (showRetentionDialog) {
        YtieRetentionDialog(
            selectedDays = state.retentionDays,
            onSelect = { days ->
                state.onSelectRetention(days)
                showRetentionDialog = false
            },
            onDismiss = { showRetentionDialog = false },
        )
    }

    val retentionLabel = YTIE_RETENTION_OPTIONS.firstOrNull { it.first == state.retentionDays }?.second
        ?: "${state.retentionDays} days"

    SettingsGroup {
        YtieSwitchRow(
            title = "Record viewing & navigation signals",
            subtitle = "Status: ${state.statusLabel}",
            icon = Icons.Outlined.Analytics,
            checked = state.enabled,
            onCheckedChange = state.onToggleEnabled,
        )
        SettingsRowDivider()
        YtieSwitchRow(
            title = "Use connected trackers",
            subtitle = "Use connected Anime & Manga lists for your local taste profile and seen filtering",
            icon = Icons.Outlined.Sync,
            checked = state.useTrackerTaste,
            onCheckedChange = state.onToggleUseTrackerTaste,
        )
        SettingsRowDivider()
        YtieSwitchRow(
            title = "Retain submitted search query text",
            subtitle = "Off by default; resolved anime IDs are recorded without storing typed text",
            icon = Icons.Outlined.Search,
            checked = state.retainSearchQuery,
            enabled = state.enabled,
            onCheckedChange = state.onToggleSearchQuery,
        )
        SettingsRowDivider()
        YtieValueRow(
            title = "Raw event retention",
            subtitle = "Automatically prune older local events",
            icon = Icons.Outlined.History,
            valueText = retentionLabel,
            enabled = state.enabled,
            onClick = { showRetentionDialog = true },
        )
        SettingsRowDivider()
        YtieActionRow(
            title = "Stored behavioural volume",
            subtitle = state.volumeSummary,
            icon = Icons.Outlined.Storage,
            onClick = state.onRefresh,
            showChevron = false,
        )
        SettingsRowDivider()
        YtieActionRow(
            title = "Export behavioural data (JSON)",
            subtitle = "Save portable local event, timeline, and session history",
            icon = Icons.Outlined.FileDownload,
            onClick = state.onExport,
        )
        SettingsRowDivider()
        YtieActionRow(
            title = "Delete data for an anime",
            subtitle = "Remove all recorded signals and timelines for one title",
            icon = Icons.Outlined.DeleteOutline,
            onClick = state.onOpenSelectiveDelete,
        )
        SettingsRowDivider()
        YtieActionRow(
            title = "Clear all behavioural history",
            subtitle = "Erase all YTIE events, sessions, timelines, and aggregates",
            icon = Icons.Outlined.DeleteSweep,
            destructive = true,
            onClick = state.onOpenClearAll,
        )
    }
}

@Composable
private fun YtieRetentionDialog(
    selectedDays: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CinematicTheme.colors
    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Raw event retention",
        icon = Icons.Outlined.History,
        confirmText = null,
        onConfirm = null,
        dismissText = "Cancel",
        onDismiss = onDismiss,
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            YTIE_RETENTION_OPTIONS.forEach { (days, label) ->
                val isSelected = days == selectedDays
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CinematicTokens.ShapeSmall)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(days) },
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(
                        selected = isSelected,
                        onClick = null,
                        colors = cinematicRadioColors(),
                    )
                    Text(
                        text = label,
                        style = CinematicTokens.BodyLargeStyle.copy(
                            color = colors.textPrimary,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun YtieSwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (enabled) {
                    Modifier.toggleable(
                        value = checked,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier.semantics { disabled() }
                },
            )
            .alpha(if (enabled) 1f else 0.55f)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = cinematicSwitchColors(),
        )
    }
}

@Composable
private fun YtieValueRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    valueText: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (enabled) {
                    Modifier.cinematicCardAction(label = title, onClick = onClick)
                } else {
                    Modifier.semantics { disabled() }
                },
            )
            .alpha(if (enabled) 1f else 0.55f)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = CinematicTokens.ShapePill,
            color = colors.elevatedSurface,
            border = BorderStroke(1.dp, colors.divider),
        ) {
            Text(
                text = valueText,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun YtieActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    destructive: Boolean = false,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val iconTint = if (destructive) colors.error else colors.textSecondary
    val titleColor = if (destructive) colors.error else colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cinematicCardAction(label = title, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = iconTint,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = titleColor,
                ),
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(
                    color = colors.textSecondary,
                    lineHeight = 17.sp,
                ),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (destructive) colors.error.copy(alpha = 0.8f) else colors.textSecondary,
            )
        }
    }
}

@Composable
fun getYtieBehaviouralGroup(): Preference.PreferenceGroup {
    val state = rememberYtieBehaviouralState()

    return Preference.PreferenceGroup(
        title = "Behavioural intelligence data (local-first)",
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = state.ytiePreferences.enabled(),
                title = "Record viewing & navigation signals",
                subtitle = "Status: ${state.statusLabel}",
                onValueChanged = { newValue ->
                    state.ytieEngine.onRecordingToggled(newValue)
                    true
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = state.ytiePreferences.useTrackerTaste(),
                title = "Use connected trackers",
                subtitle = "Use connected Anime & Manga lists for your local taste profile and seen filtering",
                onValueChanged = { newValue ->
                    state.onToggleUseTrackerTaste(newValue)
                    true
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = state.ytiePreferences.storeSearchQueryText(),
                title = "Retain submitted search query text",
                subtitle = "Off by default; resolved anime IDs are recorded without storing typed text",
                enabled = state.enabled,
            ),
            Preference.PreferenceItem.ListPreference(
                preference = state.ytiePreferences.rawEventRetentionDays(),
                entries = YTIE_RETENTION_OPTIONS.toMap().toPersistentMap(),
                title = "Raw event retention",
                enabled = state.enabled,
                onValueChanged = {
                    state.onSelectRetention(it)
                    true
                },
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Stored behavioural volume",
                subtitle = state.volumeSummary,
                onClick = state.onRefresh,
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Export behavioural data (JSON)",
                subtitle = "Save portable local event, timeline, and session history",
                onClick = state.onExport,
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Delete data for an anime",
                subtitle = "Remove all recorded signals and timelines for one title",
                onClick = state.onOpenSelectiveDelete,
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Clear all behavioural history",
                subtitle = "Erase all YTIE events, sessions, timelines, and aggregates",
                onClick = state.onOpenClearAll,
            ),
            Preference.PreferenceItem.InfoPreference(YTIE_PRIVACY_INFO),
        ),
    )
}
