package eu.kanade.presentation.more.settings.screen

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import dev.icerock.moko.resources.StringResource
import eu.kanade.domain.track.model.AutoTrackState
import eu.kanade.domain.track.service.TrackPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.data.track.AnimeTracker
import eu.kanade.tachiyomi.data.track.EnhancedAnimeTracker
import eu.kanade.tachiyomi.data.track.EnhancedMangaTracker
import eu.kanade.tachiyomi.data.track.MangaTracker
import eu.kanade.tachiyomi.data.track.Tracker
import eu.kanade.tachiyomi.data.track.TrackerManager
import eu.kanade.tachiyomi.data.track.anilist.AnilistApi
import eu.kanade.tachiyomi.data.track.bangumi.BangumiApi
import eu.kanade.tachiyomi.data.track.myanimelist.MyAnimeListApi
import eu.kanade.tachiyomi.data.track.shikimori.ShikimoriApi
import eu.kanade.tachiyomi.data.track.simkl.SimklApi
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshot
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSnapshotStore
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSyncResult
import eu.kanade.tachiyomi.data.ytie.tracker.TrackerTasteSyncService
import eu.kanade.tachiyomi.ui.setting.track.TrackerLoginSession
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.domain.source.anime.service.AnimeSourceManager
import tachiyomi.domain.source.manga.service.MangaSourceManager
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal data class ActiveTrackerStatus(
    val connectedPillText: String,
    val activeStatusLine: String,
    val hasActiveTracker: Boolean,
)

internal fun buildActiveTrackerStatus(
    connectedCount: Int,
    activeTrackerId: Long,
    activeTrackerName: String?,
): ActiveTrackerStatus {
    val connectedPillText = if (connectedCount <= 0) {
        "No accounts linked"
    } else {
        "$connectedCount connected"
    }
    val hasActive = activeTrackerId != TrackerManager.TRACKER_ID_DISABLED &&
        activeTrackerId != TrackerManager.TRACKER_ID_NOT_CONFIGURED &&
        !activeTrackerName.isNullOrBlank()
    val activeStatusLine = if (hasActive) {
        "Active tracker: $activeTrackerName"
    } else {
        "Active tracking paused"
    }
    return ActiveTrackerStatus(
        connectedPillText = connectedPillText,
        activeStatusLine = activeStatusLine,
        hasActiveTracker = hasActive,
    )
}

internal fun trackerMediaCapabilityLabel(
    supportsAnime: Boolean,
    supportsManga: Boolean,
): String = when {
    supportsAnime && supportsManga -> "Anime & Manga"
    supportsAnime -> "Anime only"
    supportsManga -> "Manga only"
    else -> "Tracking service"
}

internal fun trackerMediaCapabilityLabel(tracker: Tracker): String = trackerMediaCapabilityLabel(
    supportsAnime = tracker is AnimeTracker,
    supportsManga = tracker is MangaTracker,
)

internal fun autoTrackStateLabel(state: AutoTrackState): String = when (state) {
    AutoTrackState.ALWAYS -> "Always"
    AutoTrackState.ASK -> "Ask"
    AutoTrackState.NEVER -> "Never"
}

internal fun formatTrackerTasteSyncSummary(
    animeCount: Int,
    mangaCount: Int,
    lastSyncedUtcMs: Long,
    nowUtcMs: Long = System.currentTimeMillis(),
    connectedCount: Int,
): String {
    if (connectedCount <= 0) return "Connect a tracker to sync taste"
    if (lastSyncedUtcMs <= 0L) return "Not synced yet"
    val elapsedMs = (nowUtcMs - lastSyncedUtcMs).coerceAtLeast(0L)
    val recency = when {
        elapsedMs < 60_000L -> "Synced just now"
        elapsedMs < 3_600_000L -> "Synced ${elapsedMs / 60_000L}m ago"
        elapsedMs < 86_400_000L -> "Synced ${elapsedMs / 3_600_000L}h ago"
        else -> "Synced ${elapsedMs / 86_400_000L}d ago"
    }
    return "$animeCount anime · $mangaCount manga · $recency"
}

object SettingsTrackingScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_tracking

    @Composable
    override fun RowScope.AppBarAction() {
        var showGuideDialog by remember { mutableStateOf(false) }
        IconButton(onClick = { showGuideDialog = true }) {
            Icon(
                imageVector = Icons.Outlined.HelpOutline,
                contentDescription = stringResource(MR.strings.tracking_guide),
            )
        }
        if (showGuideDialog) {
            TrackingGuideDialog(onDismiss = { showGuideDialog = false })
        }
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.current
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator?.takeIf { it.canPop }?.let {
            {
                it.pop()
                Unit
            }
        }

        val scope = rememberCoroutineScope()
        val trackPreferences = remember { Injekt.get<TrackPreferences>() }
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        val mangaSourceManager = remember { Injekt.get<MangaSourceManager>() }
        val animeSourceManager = remember { Injekt.get<AnimeSourceManager>() }
        val ytiePreferences = remember { Injekt.get<YtiePreferences>() }
        val trackerTasteSnapshotStore = remember { runCatching { Injekt.get<TrackerTasteSnapshotStore>() }.getOrNull() }
        val trackerTasteSyncService = remember { runCatching { Injekt.get<TrackerTasteSyncService>() }.getOrNull() }

        val activeTrackerIdPref = remember(trackPreferences) { trackPreferences.activeTrackerId() }
        val autoUpdatePref = remember(trackPreferences) { trackPreferences.autoUpdateTrack() }
        val trackOnAddPref = remember(trackPreferences) { trackPreferences.trackOnAddingToLibrary() }
        val nextAiringPref = remember(trackPreferences) { trackPreferences.showNextEpisodeAiringTime() }
        val autoUpdateOnMarkPref = remember(trackPreferences) { trackPreferences.autoUpdateTrackOnMarkRead() }
        val useTrackerTastePref = remember(ytiePreferences) { ytiePreferences.useTrackerTaste() }
        val lastTrackerTasteSyncPref = remember(ytiePreferences) { ytiePreferences.lastTrackerTasteSyncUtcMs() }

        val activeTrackerId by activeTrackerIdPref.changes().collectAsState(initial = activeTrackerIdPref.get())
        val autoUpdate by autoUpdatePref.changes().collectAsState(initial = autoUpdatePref.get())
        val trackOnAdd by trackOnAddPref.changes().collectAsState(initial = trackOnAddPref.get())
        val showNextAiring by nextAiringPref.changes().collectAsState(initial = nextAiringPref.get())
        val autoTrackState by autoUpdateOnMarkPref.changes().collectAsState(initial = autoUpdateOnMarkPref.get())
        val useTrackerTaste by useTrackerTastePref.changes().collectAsState(initial = useTrackerTastePref.get())
        val lastTrackerTasteSyncUtcMs by lastTrackerTasteSyncPref.changes()
            .collectAsState(initial = lastTrackerTasteSyncPref.get())
        var tasteSnapshot by remember { mutableStateOf<TrackerTasteSnapshot?>(null) }
        var isSyncingTaste by remember { mutableStateOf(false) }

        val standardTrackers = remember(trackerManager) {
            listOf(
                trackerManager.aniList,
                trackerManager.myAnimeList,
                trackerManager.kitsu,
                trackerManager.mangaUpdates,
                trackerManager.shikimori,
                trackerManager.simkl,
                trackerManager.bangumi,
            )
        }

        val enhancedMangaTrackers = remember(trackerManager, mangaSourceManager) {
            trackerManager.trackers
                .filter { it is EnhancedMangaTracker }
                .partition { service ->
                    val acceptedMangaSources = (service as EnhancedMangaTracker).getAcceptedSources()
                    mangaSourceManager.getCatalogueSources().any { it::class.qualifiedName in acceptedMangaSources }
                }
        }
        val enhancedAnimeTrackers = remember(trackerManager, animeSourceManager) {
            trackerManager.trackers
                .filter { it is EnhancedAnimeTracker }
                .partition { service ->
                    val acceptedAnimeSources = (service as EnhancedAnimeTracker).getAcceptedSources()
                    animeSourceManager.getAll().any { it::class.qualifiedName in acceptedAnimeSources }
                }
        }
        val installedEnhancedTrackers = remember(enhancedMangaTrackers, enhancedAnimeTrackers) {
            enhancedMangaTrackers.first + enhancedAnimeTrackers.first
        }

        val trackedServices = remember(standardTrackers, installedEnhancedTrackers) {
            standardTrackers + installedEnhancedTrackers
        }
        val loginStatesFlow = remember(trackedServices) {
            combine(trackedServices.map { it.isLoggedInFlow }) { states ->
                trackedServices.indices.associate { idx -> trackedServices[idx].id to states[idx] }
            }
        }
        val initialLoginStates = remember(trackedServices) {
            trackedServices.associate { it.id to it.isLoggedIn }
        }
        val loginStates by loginStatesFlow.collectAsState(initial = initialLoginStates)

        val connectedCount = remember(loginStates) { loginStates.values.count { it } }
        LaunchedEffect(trackerTasteSnapshotStore, lastTrackerTasteSyncUtcMs, connectedCount) {
            tasteSnapshot = withContext(Dispatchers.IO) {
                trackerTasteSnapshotStore?.load()
            }
        }
        val activeTrackerName = remember(activeTrackerId, trackerManager) {
            trackerManager.get(activeTrackerId)?.name
        }
        val status = remember(connectedCount, activeTrackerId, activeTrackerName) {
            buildActiveTrackerStatus(
                connectedCount = connectedCount,
                activeTrackerId = activeTrackerId,
                activeTrackerName = activeTrackerName,
            )
        }

        var enhancedTrackerInfo = stringResource(MR.strings.enhanced_tracking_info)
        if (enhancedMangaTrackers.second.isNotEmpty() || enhancedAnimeTrackers.second.isNotEmpty()) {
            val missingSourcesInfo = stringResource(
                MR.strings.enhanced_services_not_installed,
                (enhancedMangaTrackers.second + enhancedAnimeTrackers.second).joinToString { it.name },
            )
            enhancedTrackerInfo += "\n\n$missingSourcesInfo"
        }

        var dialog by remember { mutableStateOf<Any?>(null) }
        var showAutoTrackDialog by remember { mutableStateOf(false) }

        dialog?.run {
            when (this) {
                is LoginDialog -> {
                    TrackingLoginDialog(
                        tracker = tracker,
                        uNameStringRes = uNameStringRes,
                        onDismissRequest = { dialog = null },
                    )
                }
                is LogoutDialog -> {
                    TrackingLogoutDialog(
                        tracker = tracker,
                        onDismissRequest = { dialog = null },
                    )
                }
            }
        }

        if (showAutoTrackDialog) {
            AutoTrackStateDialog(
                selectedState = autoTrackState,
                onSelect = { state ->
                    autoUpdateOnMarkPref.set(state)
                    showAutoTrackDialog = false
                },
                onDismiss = { showAutoTrackDialog = false },
            )
        }

        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = CinematicTheme.colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_tracking),
                    navigateUp = onBackPressed,
                    scrollBehavior = scrollBehavior,
                    actions = { AppBarAction() },
                )
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(CinematicTheme.colors.canvas),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
                        .padding(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TrackingStatusHeroCard(
                        status = status,
                        connectedCount = connectedCount,
                        onDisableActive = {
                            activeTrackerIdPref.set(TrackerManager.TRACKER_ID_DISABLED)
                            context.toast("Active tracking disabled")
                        },
                    )

                    TrackingSectionLabel("Sync Behavior")
                    SettingsGroup {
                        TrackingSwitchRow(
                            title = "Update progress automatically",
                            subtitle = "Sync episodes and chapters after watching or reading",
                            icon = Icons.Outlined.Sync,
                            checked = autoUpdate,
                            onCheckedChange = { autoUpdatePref.set(it) },
                        )
                        SettingsRowDivider()
                        TrackingSwitchRow(
                            title = "Open track menu on library add",
                            subtitle = "Prompt to link a tracker when adding new titles",
                            icon = Icons.Outlined.PlaylistAdd,
                            checked = trackOnAdd,
                            onCheckedChange = { trackOnAddPref.set(it) },
                        )
                        SettingsRowDivider()
                        TrackingSwitchRow(
                            title = "Show next episode airing time",
                            subtitle = "Display countdowns for currently airing anime",
                            icon = Icons.Outlined.Schedule,
                            checked = showNextAiring,
                            onCheckedChange = { nextAiringPref.set(it) },
                        )
                        SettingsRowDivider()
                        TrackingOptionRow(
                            title = "Update when marked as seen/read",
                            subtitle = "Choose how marked items update linked trackers",
                            icon = Icons.Outlined.DoneAll,
                            badgeText = autoTrackStateLabel(autoTrackState),
                            onClick = { showAutoTrackDialog = true },
                        )
                    }

                    TrackingSectionLabel("Personalization")
                    SettingsGroup {
                        TrackingSwitchRow(
                            title = "Use connected trackers for YTIE",
                            subtitle = "Use connected Anime & Manga lists to build your local YTIE taste profile " +
                                "and filter already-seen titles",
                            icon = Icons.Outlined.AutoAwesome,
                            checked = useTrackerTaste,
                            maxSubtitleLines = 2,
                            onCheckedChange = { enabled ->
                                useTrackerTastePref.set(enabled)
                                scope.launchIO {
                                    val service = trackerTasteSyncService ?: return@launchIO
                                    if (enabled) {
                                        runCatching { service.syncConnectedTrackers(force = false) }
                                    } else {
                                        runCatching { service.refreshYtie() }
                                    }
                                }
                            },
                        )
                        SettingsRowDivider()
                        TrackerTasteSyncActionRow(
                            title = "Sync taste from trackers",
                            subtitle = formatTrackerTasteSyncSummary(
                                animeCount = tasteSnapshot?.animeEntries?.size ?: 0,
                                mangaCount = tasteSnapshot?.mangaEntries?.size ?: 0,
                                lastSyncedUtcMs = lastTrackerTasteSyncUtcMs,
                                connectedCount = connectedCount,
                            ),
                            enabled = useTrackerTaste && connectedCount > 0,
                            isSyncing = isSyncingTaste,
                            onClick = {
                                if (isSyncingTaste) return@TrackerTasteSyncActionRow
                                isSyncingTaste = true
                                scope.launchIO {
                                    val service = trackerTasteSyncService
                                    val message = if (service == null) {
                                        "Tracker taste sync unavailable"
                                    } else {
                                        when (
                                            val result = runCatching {
                                                service.syncConnectedTrackers(force = true)
                                            }.getOrNull()
                                        ) {
                                            is TrackerTasteSyncResult.Success -> {
                                                val updated = result.snapshot
                                                withUIContext { tasteSnapshot = updated }
                                                val animeN = updated.animeEntries.size
                                                val mangaN = updated.mangaEntries.size
                                                if (result.failedTrackerIds.isNotEmpty() &&
                                                    result.syncedTrackerIds.isEmpty()
                                                ) {
                                                    "Could not reach trackers; used local data " +
                                                        "($animeN anime, $mangaN manga)"
                                                } else {
                                                    "Synced $animeN anime and $mangaN manga for YTIE"
                                                }
                                            }
                                            TrackerTasteSyncResult.Skipped -> "Tracker taste sync skipped"
                                            null -> "Failed to sync taste from trackers"
                                        }
                                    }
                                    withUIContext {
                                        isSyncingTaste = false
                                        context.toast(message)
                                    }
                                }
                            },
                        )
                    }

                    TrackingSectionLabel("Trackers")
                    SettingsGroup {
                        standardTrackers.forEachIndexed { index, tracker ->
                            if (index > 0) SettingsRowDivider()
                            val isLoggedIn = loginStates[tracker.id] ?: tracker.isLoggedIn
                            val username = remember(tracker, isLoggedIn) {
                                if (isLoggedIn) tracker.getUsername() else ""
                            }
                            val onConnect = {
                                when (tracker.id) {
                                    trackerManager.aniList.id -> {
                                        context.openInBrowser(
                                            TrackerLoginSession.begin(context, AnilistApi.authUrl(), "anilist-auth"),
                                            forceDefaultBrowser = true,
                                        )
                                    }
                                    trackerManager.myAnimeList.id -> {
                                        context.openInBrowser(
                                            TrackerLoginSession.begin(
                                                context,
                                                MyAnimeListApi.authUrl(),
                                                "myanimelist-auth",
                                            ),
                                            forceDefaultBrowser = true,
                                        )
                                    }
                                    trackerManager.kitsu.id -> {
                                        dialog = LoginDialog(trackerManager.kitsu, MR.strings.email)
                                    }
                                    trackerManager.mangaUpdates.id -> {
                                        dialog = LoginDialog(trackerManager.mangaUpdates, MR.strings.username)
                                    }
                                    trackerManager.shikimori.id -> {
                                        context.openInBrowser(
                                            TrackerLoginSession.begin(
                                                context,
                                                ShikimoriApi.authUrl(),
                                                "shikimori-auth",
                                            ),
                                            forceDefaultBrowser = true,
                                        )
                                    }
                                    trackerManager.simkl.id -> {
                                        context.openInBrowser(
                                            TrackerLoginSession.begin(context, SimklApi.authUrl(), "simkl-auth"),
                                            forceDefaultBrowser = true,
                                        )
                                    }
                                    trackerManager.bangumi.id -> {
                                        context.openInBrowser(
                                            TrackerLoginSession.begin(context, BangumiApi.authUrl(), "bangumi-auth"),
                                            forceDefaultBrowser = true,
                                        )
                                    }
                                }
                            }
                            TrackerServiceRow(
                                tracker = tracker,
                                isLoggedIn = isLoggedIn,
                                username = username,
                                isActive = activeTrackerId == tracker.id,
                                onConnect = onConnect,
                                onSetActive = { activeTrackerIdPref.set(tracker.id) },
                                onLogout = { dialog = LogoutDialog(tracker) },
                            )
                        }
                    }

                    if (installedEnhancedTrackers.isNotEmpty()) {
                        TrackingSectionLabel("Enhanced Services")
                        SettingsGroup {
                            installedEnhancedTrackers.forEachIndexed { index, tracker ->
                                if (index > 0) SettingsRowDivider()
                                val isLoggedIn = loginStates[tracker.id] ?: tracker.isLoggedIn
                                val username = remember(tracker, isLoggedIn) {
                                    if (isLoggedIn) tracker.getUsername() else ""
                                }
                                TrackerServiceRow(
                                    tracker = tracker,
                                    isLoggedIn = isLoggedIn,
                                    username = username,
                                    isActive = activeTrackerId == tracker.id,
                                    onConnect = {
                                        when (tracker) {
                                            is EnhancedMangaTracker -> tracker.loginNoop()
                                            is EnhancedAnimeTracker -> tracker.loginNoop()
                                        }
                                    },
                                    onSetActive = { activeTrackerIdPref.set(tracker.id) },
                                    onLogout = { tracker.logout() },
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(MR.strings.tracking_info),
                            style = CinematicTokens.BodySmallStyle.copy(
                                color = CinematicTheme.colors.textSecondary,
                                lineHeight = 18.sp,
                            ),
                        )
                        if (installedEnhancedTrackers.isNotEmpty()) {
                            Text(
                                text = enhancedTrackerInfo,
                                style = CinematicTokens.BodySmallStyle.copy(
                                    color = CinematicTheme.colors.textSecondary,
                                    lineHeight = 18.sp,
                                ),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val trackPreferences = remember { Injekt.get<TrackPreferences>() }
        val trackerManager = remember { Injekt.get<TrackerManager>() }
        val mangaSourceManager = remember { Injekt.get<MangaSourceManager>() }
        val animeSourceManager = remember { Injekt.get<AnimeSourceManager>() }
        val ytiePreferences = remember { Injekt.get<YtiePreferences>() }
        val trackerTasteSyncService = remember { runCatching { Injekt.get<TrackerTasteSyncService>() }.getOrNull() }
        val autoTrackStatePref = trackPreferences.autoUpdateTrackOnMarkRead()
        val activeTrackerId by trackPreferences.activeTrackerId().changes().collectAsState(
            trackPreferences.activeTrackerId().get(),
        )

        var dialog by remember { mutableStateOf<Any?>(null) }
        dialog?.run {
            when (this) {
                is LoginDialog -> {
                    TrackingLoginDialog(
                        tracker = tracker,
                        uNameStringRes = uNameStringRes,
                        onDismissRequest = { dialog = null },
                    )
                }
                is LogoutDialog -> {
                    TrackingLogoutDialog(
                        tracker = tracker,
                        onDismissRequest = { dialog = null },
                    )
                }
            }
        }

        val enhancedMangaTrackers = trackerManager.trackers
            .filter { it is EnhancedMangaTracker }
            .partition { service ->
                val acceptedMangaSources = (service as EnhancedMangaTracker).getAcceptedSources()
                mangaSourceManager.getCatalogueSources().any { it::class.qualifiedName in acceptedMangaSources }
            }
        val enhancedAnimeTrackers = trackerManager.trackers
            .filter { it is EnhancedAnimeTracker }
            .partition { service ->
                val acceptedAnimeSources = (service as EnhancedAnimeTracker).getAcceptedSources()
                animeSourceManager.getAll().any { it::class.qualifiedName in acceptedAnimeSources }
            }

        var enhancedTrackerInfo = stringResource(MR.strings.enhanced_tracking_info)
        if (enhancedMangaTrackers.second.isNotEmpty() || enhancedAnimeTrackers.second.isNotEmpty()) {
            val missingSourcesInfo = stringResource(
                MR.strings.enhanced_services_not_installed,
                (enhancedMangaTrackers.second + enhancedAnimeTrackers.second).joinToString { it.name },
            )
            enhancedTrackerInfo += "\n\n$missingSourcesInfo"
        }

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = trackPreferences.autoUpdateTrack(),
                title = stringResource(AYMR.strings.pref_auto_update_manga_sync),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = trackPreferences.trackOnAddingToLibrary(),
                title = stringResource(AYMR.strings.pref_track_on_add_library),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = trackPreferences.showNextEpisodeAiringTime(),
                title = stringResource(AYMR.strings.pref_show_next_episode_airing_time),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = autoTrackStatePref,
                entries = AutoTrackState.entries
                    .associateWith { stringResource(it.titleRes) }
                    .toPersistentMap(),
                title = stringResource(AYMR.strings.pref_auto_update_manga_on_mark_read),
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = ytiePreferences.useTrackerTaste(),
                title = "Use connected trackers for YTIE",
                subtitle = "Use connected Anime & Manga lists to build your local YTIE taste profile " +
                    "and filter already-seen titles",
                onValueChanged = { enabled ->
                    scope.launchIO {
                        val service = trackerTasteSyncService ?: return@launchIO
                        if (enabled) {
                            runCatching { service.syncConnectedTrackers(force = false) }
                        } else {
                            runCatching { service.refreshYtie() }
                        }
                    }
                    true
                },
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.services),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        title = "Disable Active Tracking",
                        subtitle = if (activeTrackerId == TrackerManager.TRACKER_ID_DISABLED ||
                            activeTrackerId == TrackerManager.TRACKER_ID_NOT_CONFIGURED
                        ) {
                            "No active tracker selected"
                        } else {
                            "Current active tracker: ${trackerManager.get(activeTrackerId)?.name ?: "None"}"
                        },
                        enabled =
                        activeTrackerId != TrackerManager.TRACKER_ID_DISABLED &&
                            activeTrackerId != TrackerManager.TRACKER_ID_NOT_CONFIGURED,
                        onClick = {
                            trackPreferences.activeTrackerId().set(TrackerManager.TRACKER_ID_DISABLED)
                            context.toast("Active tracking disabled")
                        },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.aniList,
                        login = {
                            context.openInBrowser(
                                TrackerLoginSession.begin(context, AnilistApi.authUrl(), "anilist-auth"),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.aniList) },
                        isActive = activeTrackerId == trackerManager.aniList.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.aniList.id) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.myAnimeList,
                        login = {
                            context.openInBrowser(
                                TrackerLoginSession.begin(context, MyAnimeListApi.authUrl(), "myanimelist-auth"),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.myAnimeList) },
                        isActive = activeTrackerId == trackerManager.myAnimeList.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.myAnimeList.id) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.kitsu,
                        login = { dialog = LoginDialog(trackerManager.kitsu, MR.strings.email) },
                        logout = { dialog = LogoutDialog(trackerManager.kitsu) },
                        isActive = activeTrackerId == trackerManager.kitsu.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.kitsu.id) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.mangaUpdates,
                        login = { dialog = LoginDialog(trackerManager.mangaUpdates, MR.strings.username) },
                        logout = { dialog = LogoutDialog(trackerManager.mangaUpdates) },
                        isActive = activeTrackerId == trackerManager.mangaUpdates.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.mangaUpdates.id) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.shikimori,
                        login = {
                            context.openInBrowser(
                                TrackerLoginSession.begin(context, ShikimoriApi.authUrl(), "shikimori-auth"),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.shikimori) },
                        isActive = activeTrackerId == trackerManager.shikimori.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.shikimori.id) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.simkl,
                        login = {
                            context.openInBrowser(
                                TrackerLoginSession.begin(context, SimklApi.authUrl(), "simkl-auth"),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.simkl) },
                        isActive = activeTrackerId == trackerManager.simkl.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.simkl.id) },
                    ),
                    Preference.PreferenceItem.TrackerPreference(
                        tracker = trackerManager.bangumi,
                        login = {
                            context.openInBrowser(
                                TrackerLoginSession.begin(context, BangumiApi.authUrl(), "bangumi-auth"),
                                forceDefaultBrowser = true,
                            )
                        },
                        logout = { dialog = LogoutDialog(trackerManager.bangumi) },
                        isActive = activeTrackerId == trackerManager.bangumi.id,
                        setActive = { trackPreferences.activeTrackerId().set(trackerManager.bangumi.id) },
                    ),
                    Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.tracking_info)),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.enhanced_services),
                preferenceItems = (
                    enhancedMangaTrackers.first
                        .map { service ->
                            Preference.PreferenceItem.TrackerPreference(
                                tracker = service,
                                login = { (service as EnhancedMangaTracker).loginNoop() },
                                logout = service::logout,
                                isActive = activeTrackerId == service.id,
                                setActive = { trackPreferences.activeTrackerId().set(service.id) },
                            )
                        } +
                        enhancedAnimeTrackers.first
                            .map { service ->
                                Preference.PreferenceItem.TrackerPreference(
                                    tracker = service,
                                    login = { (service as EnhancedAnimeTracker).loginNoop() },
                                    logout = service::logout,
                                    isActive = activeTrackerId == service.id,
                                    setActive = { trackPreferences.activeTrackerId().set(service.id) },
                                )
                            } +
                        listOf(Preference.PreferenceItem.InfoPreference(enhancedTrackerInfo))
                    ).toImmutableList(),
            ),
        )
    }

    @Composable
    private fun TrackingLoginDialog(
        tracker: Tracker,
        uNameStringRes: StringResource,
        onDismissRequest: () -> Unit,
    ) {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val colors = CinematicTheme.colors
        val textFieldColors = cinematicOutlinedTextFieldColors()

        var username by remember { mutableStateOf(TextFieldValue(tracker.getUsername())) }
        var password by remember { mutableStateOf(TextFieldValue(tracker.getPassword())) }
        var processing by remember { mutableStateOf(false) }
        var inputError by remember { mutableStateOf(false) }

        KineticDialog(
            onDismissRequest = onDismissRequest,
            title = stringResource(MR.strings.login_title, tracker.name),
            icon = Icons.Outlined.PersonOutline,
            confirmText = stringResource(if (processing) MR.strings.loading else MR.strings.login),
            confirmEnabled = !processing && username.text.isNotBlank() && password.text.isNotBlank(),
            onConfirm = {
                scope.launchIO {
                    processing = true
                    val result = checkLogin(
                        context = context,
                        tracker = tracker,
                        username = username.text,
                        password = password.text,
                    )
                    inputError = !result
                    if (result) onDismissRequest()
                    processing = false
                }
            },
            dismissText = stringResource(MR.strings.action_cancel),
            content = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = username,
                        onValueChange = {
                            username = it
                            if (inputError) inputError = false
                        },
                        label = { Text(text = stringResource(uNameStringRes)) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        singleLine = true,
                        isError = inputError && !processing,
                        colors = textFieldColors,
                    )

                    var hidePassword by remember { mutableStateOf(true) }
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = password,
                        onValueChange = {
                            password = it
                            if (inputError) inputError = false
                        },
                        label = { Text(text = stringResource(MR.strings.password)) },
                        trailingIcon = {
                            IconButton(onClick = { hidePassword = !hidePassword }) {
                                Icon(
                                    imageVector = if (hidePassword) {
                                        Icons.Filled.Visibility
                                    } else {
                                        Icons.Filled.VisibilityOff
                                    },
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                )
                            }
                        },
                        visualTransformation = if (hidePassword) {
                            PasswordVisualTransformation()
                        } else {
                            VisualTransformation.None
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        singleLine = true,
                        isError = inputError && !processing,
                        colors = textFieldColors,
                    )

                    if (inputError && !processing) {
                        Text(
                            text = "Sign-in failed. Check your credentials and try again.",
                            style = CinematicTokens.BodySmallStyle.copy(color = colors.error),
                        )
                    }
                }
            },
        )
    }

    private suspend fun checkLogin(
        context: Context,
        tracker: Tracker,
        username: String,
        password: String,
    ): Boolean {
        return try {
            tracker.login(username, password)
            withUIContext { context.toast(MR.strings.login_success) }
            true
        } catch (e: Throwable) {
            tracker.logout()
            withUIContext { context.toast(e.message.toString()) }
            false
        }
    }

    @Composable
    private fun TrackingLogoutDialog(
        tracker: Tracker,
        onDismissRequest: () -> Unit,
    ) {
        val context = LocalContext.current
        KineticDialog(
            onDismissRequest = onDismissRequest,
            title = stringResource(MR.strings.logout_title, tracker.name),
            icon = Icons.Outlined.Logout,
            message = "Your local token for ${tracker.name} will be removed from this device.",
            confirmText = stringResource(MR.strings.logout),
            onConfirm = {
                tracker.logout()
                onDismissRequest()
                context.toast(MR.strings.logout_success)
            },
            dismissText = stringResource(MR.strings.action_cancel),
            isDestructive = true,
        )
    }
}

@Composable
private fun TrackingStatusHeroCard(
    status: ActiveTrackerStatus,
    connectedCount: Int,
    onDisableActive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = CinematicTokens.ShapePill,
                    color = if (connectedCount > 0) {
                        colors.success.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                    } else {
                        colors.elevatedSurface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (connectedCount > 0) {
                            colors.success.copy(alpha = 0.35f)
                        } else {
                            colors.divider
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (connectedCount > 0) colors.success else colors.textSecondary),
                        )
                        Text(
                            text = status.connectedPillText,
                            style = CinematicTokens.LabelMediumStyle.copy(
                                color = if (connectedCount > 0) colors.textPrimary else colors.textSecondary,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = status.activeStatusLine,
                    style = CinematicTokens.TitleMediumStyle.copy(color = colors.textPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (status.hasActiveTracker) {
                Surface(
                    shape = CinematicTokens.ShapePill,
                    color = colors.elevatedSurface,
                    border = BorderStroke(1.dp, colors.divider),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .cinematicCardAction(label = "Disable active tracking", onClick = onDisableActive),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Disable",
                            style = CinematicTokens.LabelMediumStyle.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackingSectionLabel(title: String) {
    Text(
        text = title,
        style = CinematicTokens.LabelMediumStyle.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = CinematicTheme.colors.accentText,
        modifier = Modifier
            .padding(top = 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun TrackingSwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    maxSubtitleLines: Int = 1,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                maxLines = maxSubtitleLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = cinematicSwitchColors(),
        )
    }
}

@Composable
private fun TrackerTasteSyncActionRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    isSyncing: Boolean,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val clickable = enabled && !isSyncing
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (clickable) {
                    Modifier.cinematicCardAction(label = title, onClick = onClick)
                } else {
                    Modifier.semantics { if (!enabled) disabled() }
                },
            )
            .alpha(if (enabled) 1f else 0.55f)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Sync,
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
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = colors.accent,
            )
        } else {
            Surface(
                shape = CinematicTokens.ShapePill,
                color = colors.elevatedSurface,
                border = BorderStroke(1.dp, colors.divider),
            ) {
                Text(
                    text = "Sync",
                    style = CinematicTokens.LabelMediumStyle.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TrackingOptionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeText: String,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cinematicCardAction(label = "$title: $badgeText", onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Surface(
            shape = CinematicTokens.ShapePill,
            color = colors.elevatedSurface,
            border = BorderStroke(1.dp, colors.divider),
        ) {
            Text(
                text = badgeText,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun TrackerServiceRow(
    tracker: Tracker,
    isLoggedIn: Boolean,
    username: String,
    isActive: Boolean,
    onConnect: () -> Unit,
    onSetActive: () -> Unit,
    onLogout: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val capabilityLabel = remember(tracker) { trackerMediaCapabilityLabel(tracker) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .padding(start = 16.dp, end = if (isLoggedIn) 6.dp else 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(color = Color(tracker.getLogoColor()), shape = RoundedCornerShape(12.dp))
                .padding(5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(tracker.getLogo()),
                contentDescription = tracker.name,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = tracker.name,
                style = CinematicTokens.TitleMediumStyle.copy(color = colors.textPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isLoggedIn) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(colors.success),
                    )
                    Text(
                        text = username.ifBlank { "Connected" },
                        style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = capabilityLabel,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!isLoggedIn) {
            Surface(
                shape = CinematicTokens.ShapePill,
                color = colors.accent.copy(alpha = if (colors.isDark) 0.14f else 0.12f),
                border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .cinematicCardAction(label = "Connect ${tracker.name}", onClick = onConnect),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Connect",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            color = colors.accentText,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                    )
                }
            }
        } else {
            if (isActive) {
                Surface(
                    shape = CinematicTokens.ShapePill,
                    color = colors.accent,
                    modifier = Modifier.heightIn(min = 32.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Active",
                            style = CinematicTokens.LabelMediumStyle.copy(
                                color = colors.onAccent,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Surface(
                    shape = CinematicTokens.ShapePill,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, colors.divider),
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .cinematicCardAction(label = "Set ${tracker.name} active", onClick = onSetActive),
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Set active",
                            style = CinematicTokens.LabelMediumStyle.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }

            IconButton(
                onClick = onLogout,
                modifier = Modifier.size(CinematicTokens.ControlTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Logout,
                    contentDescription = stringResource(MR.strings.logout_title, tracker.name),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AutoTrackStateDialog(
    selectedState: AutoTrackState,
    onSelect: (AutoTrackState) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CinematicTheme.colors
    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Update when marked as seen/read",
        icon = Icons.Outlined.DoneAll,
        confirmText = null,
        onConfirm = null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            AutoTrackState.entries.forEach { state ->
                val isSelected = state == selectedState
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CinematicTokens.ShapeSmall)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(state) },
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
                        text = autoTrackStateLabel(state),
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
private fun TrackingGuideDialog(
    onDismiss: () -> Unit,
) {
    KineticDialog(
        onDismissRequest = onDismiss,
        title = stringResource(MR.strings.tracking_guide),
        icon = Icons.Outlined.HelpOutline,
        confirmText = "Got it",
        onConfirm = onDismiss,
        dismissText = null,
        onDismiss = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TrackingGuidePoint(
                heading = "One-way progress sync",
                body = "Linking a tracker syncs watched episodes and read chapters one-way from Yakusoku " +
                    "to your tracker service.",
            )
            TrackingGuidePoint(
                heading = "Active tracker",
                body = "Your active tracker supplies primary metadata and sync defaults. " +
                    "You can switch between connected accounts or disable active tracking anytime.",
            )
            TrackingGuidePoint(
                heading = "Local-first privacy",
                body = "Credentials and auth tokens stay stored locally on-device and are sent only to " +
                    "the tracker services you choose to connect.",
            )
        }
    }
}

@Composable
private fun TrackingGuidePoint(
    heading: String,
    body: String,
) {
    val colors = CinematicTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = heading,
            style = CinematicTokens.BodyLargeStyle.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Text(
            text = body,
            style = CinematicTokens.BodyMediumStyle.copy(
                color = colors.textSecondary,
                lineHeight = 20.sp,
            ),
        )
    }
}

private data class LoginDialog(
    val tracker: Tracker,
    val uNameStringRes: StringResource,
)

private data class LogoutDialog(
    val tracker: Tracker,
)
