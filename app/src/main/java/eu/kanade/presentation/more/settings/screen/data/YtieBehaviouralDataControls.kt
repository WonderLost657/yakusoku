package eu.kanade.presentation.more.settings.screen.data

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator
import eu.kanade.tachiyomi.data.tasterank.TasteRankModelStore
import eu.kanade.tachiyomi.data.ytie.YtieBehaviouralEngine
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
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

@Composable
fun getYtieBehaviouralGroup(): Preference.PreferenceGroup {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ytiePreferences = remember { Injekt.get<YtiePreferences>() }
    val ytieRepository = remember { Injekt.get<YtieEventRepository>() }
    val ytieEngine = remember { Injekt.get<YtieBehaviouralEngine>() }
    val getAnime = remember { Injekt.get<GetAnime>() }

    val enabled by ytiePreferences.enabled().collectPrefAsState()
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
                            color = CinematicTokens.TextPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (animeTargets.isEmpty()) {
                        Text(
                            text = "No anime behavioural records stored.",
                            style = CinematicTokens.BodyMediumStyle,
                            color = CinematicTokens.TextSecondary,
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
                                            color = CinematicTokens.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text =
                                            "${item.aggregate.playbackSessionCount} playback · " +
                                                "${item.aggregate.detailsVisitCount} visits",
                                            style = CinematicTokens.BodySmallStyle,
                                            color = CinematicTokens.TextSecondary,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete records for ${item.displayTitle}",
                                        tint = CinematicTokens.Error,
                                    )
                                }
                                HorizontalDivider(color = CinematicTokens.Divider)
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
                            contentColor = CinematicTokens.TextSecondary,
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

    return Preference.PreferenceGroup(
        title = "Behavioural intelligence data (local-first)",
        preferenceItems = persistentListOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = ytiePreferences.enabled(),
                title = "Record viewing & navigation signals",
                subtitle = "Status: $statusLabel",
                onValueChanged = { newValue ->
                    ytieEngine.onRecordingToggled(newValue)
                    true
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = ytiePreferences.storeSearchQueryText(),
                title = "Retain submitted search query text",
                subtitle = "Off by default; resolved anime IDs are recorded without storing typed text",
                enabled = enabled,
            ),
            Preference.PreferenceItem.ListPreference(
                preference = ytiePreferences.rawEventRetentionDays(),
                entries = persistentMapOf(
                    30 to "30 days",
                    90 to "90 days",
                    180 to "180 days",
                    365 to "365 days",
                    0 to "Keep indefinitely",
                ),
                title = "Raw event retention",
                enabled = enabled,
                onValueChanged = {
                    scope.launch {
                        ytieEngine.runRetentionPruneNow()
                        refreshSema++
                    }
                    true
                },
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Stored behavioural volume",
                subtitle = volumeSummary,
                onClick = { refreshSema++ },
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Export behavioural data (JSON)",
                subtitle = "Save portable local event, timeline, and session history",
                onClick = { exportLauncher.launch("yakusoku_ytie_behavioural_export.json") },
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Delete data for an anime",
                subtitle = "Remove all recorded signals and timelines for one title",
                onClick = { showSelectiveDeleteDialog = true },
            ),
            Preference.PreferenceItem.TextPreference(
                title = "Clear all behavioural history",
                subtitle = "Erase all YTIE events, sessions, timelines, and aggregates",
                onClick = { showClearAllDialog = true },
            ),
            Preference.PreferenceItem.InfoPreference(
                "Behavioural recording stays local-first on this device. Clearing history or behavioural data never " +
                    "deletes your anime library, watch progress, or backups.",
            ),
        ),
    )
}
