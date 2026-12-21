package eu.kanade.presentation.more.settings.screen.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.kanade.domain.auth.service.AuthManager
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.presentation.more.settings.widget.PreferenceGroupHeader
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.tachiyomi.data.accountsync.AccountSyncCoordinator
import eu.kanade.tachiyomi.data.accountsync.AccountSyncFailure
import eu.kanade.tachiyomi.data.accountsync.AccountSyncPreferences
import eu.kanade.tachiyomi.data.accountsync.AccountSyncWorker
import eu.kanade.tachiyomi.data.accountsync.FirebaseAccountSyncPolicy
import eu.kanade.tachiyomi.data.feedback.FeedbackSyncJob
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
internal fun AccountJournalSection() {
    val context = LocalContext.current
    val preferences = remember { Injekt.get<AccountSyncPreferences>() }
    val policy = remember { Injekt.get<FirebaseAccountSyncPolicy>() }
    val journal = remember { Injekt.get<AccountSyncCoordinator>() }
    val authManager = remember { Injekt.get<AuthManager>() }
    val feedbackRepository = remember { Injekt.get<FeedbackRepository>() }
    val authState by authManager.state.collectAsState()
    val feedbackState by feedbackRepository.state.collectAsState()
    val status by journal.status.collectAsState()
    val enabled by preferences.enabled.changes().collectAsState(preferences.enabled.get())
    val history by preferences.history.changes().collectAsState(preferences.history.get())
    val timeline by preferences.timeline.changes().collectAsState(preferences.timeline.get())
    val unmetered by preferences.unmetered.changes().collectAsState(preferences.unmetered.get())
    val upload by preferences.lastUpload.changes().collectAsState(preferences.lastUpload.get())
    val download by preferences.lastDownload.changes().collectAsState(preferences.lastDownload.get())
    val persistedError by preferences.lastError.changes().collectAsState(preferences.lastError.get())
    var confirmation by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val deleting = status.deleting || status.pendingErases > 0
    val available = remember(authState, policy) { policy.available() }
    val feedbackError = feedbackState.lastError?.takeIf { feedbackState.account != "guest" && it.isNotBlank() }
    val errorDetail = status.lastError?.takeIf { it.isNotBlank() } ?: persistedError.takeIf { it.isNotBlank() } ?: feedbackError
    val summary = when {
        !available -> "Open this account’s local profile to use synchronization."
        status.deleting -> "Deleting synchronized cloud copies."
        status.failedErases > 0 -> "Cloud data changed before deletion could finish. Confirm deletion again to retry."
        status.pendingErases > 0 -> "Cloud deletion queued. Local data is available."
        !enabled && feedbackError != null -> "Last taste synchronization failed."
        !enabled -> "Paused. Data stays available on this device."
        status.isRestoring -> "Restoring ${status.active?.wire.orEmpty()}. ${status.downloaded} records received."
        status.active != null -> "Synchronizing ${status.active?.wire.orEmpty()}."
        status.failure == AccountSyncFailure.AUTHENTICATION -> "Sign in again to resume."
        status.failure == AccountSyncFailure.PERMISSION -> "The server denied access to synchronization."
        status.failure == AccountSyncFailure.RETRYABLE -> "Server or network unavailable. Changes are queued."
        status.failure == AccountSyncFailure.INCOMPATIBLE -> "Synchronization needs a compatible server and app version."
        errorDetail != null -> "Last synchronization failed."
        status.conflicts != 0 -> "${status.conflicts} changes conflicted with newer cloud records."
        download != 0L -> "Synchronization ready"
        else -> "Waiting for first synchronization"
    }
    val (statusIcon, statusTint) = when {
        !available -> Icons.Outlined.CloudOff to CinematicTokens.TextSecondary
        status.failedErases > 0 ||
            status.failure == AccountSyncFailure.AUTHENTICATION ||
            status.failure == AccountSyncFailure.PERMISSION ||
            status.failure == AccountSyncFailure.INCOMPATIBLE ||
            feedbackError != null ||
            (enabled && status.failure == null && errorDetail != null) -> Icons.Outlined.ErrorOutline to CinematicTokens.Error
        status.failure == AccountSyncFailure.RETRYABLE ||
            status.conflicts != 0 ||
            status.isRestoring ||
            status.active != null ||
            status.deleting ||
            status.pendingErases > 0 -> Icons.Outlined.Schedule to CinematicTokens.Warning
        !enabled -> Icons.Outlined.CloudOff to CinematicTokens.TextSecondary
        download != 0L -> Icons.Outlined.CheckCircle to CinematicTokens.Success
        else -> Icons.Outlined.Schedule to CinematicTokens.TextSecondary
    }
    PreferenceGroupHeader("Account synchronization")
    SettingsGroup(Modifier.padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(statusIcon, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(summary, color = CinematicTokens.TextPrimary, style = CinematicTokens.BodyMediumStyle)
                if (available && status.active == null && !deleting && ((enabled && errorDetail != null) || feedbackError != null)) {
                    Text(
                        text = errorDetail ?: feedbackError.orEmpty(),
                        color = CinematicTokens.Error,
                        style = CinematicTokens.BodySmallStyle,
                    )
                }
            }
        }
        SettingsRowDivider()
        JournalSwitch("Sync library, progress and settings", "Portable library entries, categories, progress and settings.", enabled, available && !deleting && status.failedErases == 0L) { checked ->
            if (checked) {
                confirmation = "basic"
            } else {
                preferences.enabled.set(false)
                AccountSyncWorker.configure(context)
            }
        }
        SettingsRowDivider()
        JournalSwitch(
            "Sync recorded watch history",
            "Optional. Share recorded history and measured playback sessions with this account.",
            history,
            available && enabled,
        ) { checked ->
            if (checked) confirmation = "history" else preferences.history.set(false)
        }
        SettingsRowDivider()
        JournalSwitch(
            "Sync detailed playback timelines",
            "Optional. Share watched intervals, pauses and seeks. Requires watch history sync.",
            timeline,
            available && enabled && history,
        ) { checked ->
            if (checked) confirmation = "timeline" else preferences.timeline.set(false)
        }
        SettingsRowDivider()
        JournalSwitch("Unmetered networks only", "Wait for an unmetered connection before transferring data.", unmetered, available) {
            preferences.unmetered.set(it)
            AccountSyncWorker.configure(context)
        }
        SettingsRowDivider()
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            JournalDetail("Last upload", formatSyncTime(upload))
            JournalDetail("Last download", formatSyncTime(download))
            JournalDetail("Queued changes", status.pending.toString())
            JournalDetail("Cloud storage", "Usage information unavailable")
            Text(
                text = "Library, progress, settings, and anime taste/feedback sync to your signed-in Firebase account. Manga reading and manga feedback stay local-only.",
                color = CinematicTokens.TextSecondary,
                style = CinematicTokens.BodySmallStyle,
                modifier = Modifier.padding(top = 2.dp),
            )
            CinematicPrimaryButton(
                text = "Sync now",
                icon = Icons.Outlined.Sync,
                onClick = {
                    AccountSyncWorker.enqueue(context, replace = true)
                    FeedbackSyncJob.enqueue(context)
                },
                enabled = available && enabled && status.active == null && !deleting,
                modifier = Modifier.fillMaxWidth(),
            )
            CinematicTextButton(
                text = "Delete synchronized cloud copies",
                onClick = { confirmation = "erase" },
                enabled = available && !deleting,
                contentColor = CinematicTokens.Error,
            )
        }
    }
    confirmation?.let { request ->
        val isHistory = request == "history"
        val isTimeline = request == "timeline"
        val isErase = request == "erase"
        KineticDialog(
            onDismissRequest = { confirmation = null },
            title = when {
                isErase -> "Delete synchronized cloud copies?"
                isHistory -> "Share recorded watch history?"
                isTimeline -> "Share detailed playback timelines?"
                else -> "Enable account synchronization?"
            },
            icon = if (isErase) Icons.Outlined.DeleteOutline else Icons.Outlined.Sync,
            message = when {
                isErase -> "Pause sync and delete this account’s synchronized copies. Local data on this device stays available. Other devices may remove their synchronized copies when they reconnect."
                isHistory -> "Upload existing and future watch-history entries, playback session times and measured viewing durations to this account."
                isTimeline -> "Upload existing and future watched intervals, pause positions and seek observations for each playback edition."
                else -> "Merge library, categories, episode progress and portable settings on this device with this account."
            },
            confirmText = if (isErase) "Delete cloud copies" else "Enable",
            onConfirm = {
                confirmation = null
                if (isErase) {
                    preferences.enabled.set(false)
                    scope.launch {
                        journal.requestCloudDeletion()
                        AccountSyncWorker.configure(context)
                    }
                } else {
                    when {
                        isHistory -> preferences.history.set(true)
                        isTimeline -> preferences.timeline.set(true)
                        else -> preferences.enabled.set(true)
                    }
                    AccountSyncWorker.configure(context)
                    AccountSyncWorker.enqueue(context, replace = true)
                }
            },
            isDestructive = isErase,
        )
    }
}

@Composable
private fun JournalSwitch(label: String, description: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.55f)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = change,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, color = CinematicTokens.TextPrimary, style = CinematicTokens.BodyLargeStyle)
            Text(description, color = CinematicTokens.TextSecondary, style = CinematicTokens.BodySmallStyle)
        }
        Switch(checked, onCheckedChange = null, enabled = enabled, colors = cinematicSwitchColors())
    }
}

@Composable
private fun JournalDetail(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = CinematicTokens.TextSecondary, style = CinematicTokens.BodySmallStyle, modifier = Modifier.weight(1f))
        Text(
            value,
            color = CinematicTokens.TextPrimary,
            style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun formatSyncTime(time: Long): String =
    if (time == 0L) "None yet" else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(time))
