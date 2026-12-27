package eu.kanade.presentation.more.settings.screen

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.hippo.unifile.UniFile
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.more.settings.screen.data.CreateBackupScreen
import eu.kanade.presentation.more.settings.screen.data.RestoreBackupScreen
import eu.kanade.presentation.more.settings.screen.data.StorageInfo
import eu.kanade.presentation.more.settings.screen.data.YTIE_PRIVACY_INFO
import eu.kanade.presentation.more.settings.screen.data.YtieBehaviouralSettingsCard
import eu.kanade.presentation.more.settings.screen.data.getYtieBehaviouralGroup
import eu.kanade.presentation.more.settings.widget.BasePreferenceWidget
import eu.kanade.presentation.more.settings.widget.PrefsHorizontalPadding
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.KineticDialogSurface
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.data.backup.create.BackupCreateJob
import eu.kanade.tachiyomi.data.backup.restore.BackupRestoreJob
import eu.kanade.tachiyomi.data.cache.ChapterCache
import eu.kanade.tachiyomi.data.export.ExportEntry
import eu.kanade.tachiyomi.data.export.ExportEntry.Companion.toExportEntry
import eu.kanade.tachiyomi.data.export.LibraryExporter
import eu.kanade.tachiyomi.data.export.LibraryExporter.ExportOptions
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.storage.displayablePath
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.backup.service.BackupPreferences
import tachiyomi.domain.entries.anime.interactor.GetAnimeFavorites
import tachiyomi.domain.entries.manga.interactor.GetMangaFavorites
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.storage.service.StoragePreferences
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal const val LIBRARY_CSV_EXPORT_FILENAME = "yakusoku_library.csv"

internal fun formatBackupIntervalLabel(intervalHours: Int): String = when (intervalHours) {
    0 -> "Off"
    168 -> "Weekly"
    else -> "Every ${intervalHours}h"
}

internal fun formatBackupIntervalPillText(intervalHours: Int): String =
    "Backups: ${formatBackupIntervalLabel(intervalHours)}"

internal fun formatStorageStatusPillText(isStorageSet: Boolean): String =
    if (isStorageSet) "Storage: Ready" else "Storage: Not set"

internal fun formatCachePillText(readableSize: String): String =
    "Cache: $readableSize"

object SettingsDataScreen : SearchableSettings {

    val restorePreferenceKeyString = MR.strings.label_backup

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.label_data_storage

    @Composable
    override fun RowScope.AppBarAction() {
        var showGuideDialog by remember { mutableStateOf(false) }
        IconButton(onClick = { showGuideDialog = true }) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = "Backup and storage guide",
            )
        }
        if (showGuideDialog) {
            BackupStorageGuideDialog(onDismiss = { showGuideDialog = false })
        }
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator.takeIf { it.canPop }?.let {
            {
                it.pop()
                Unit
            }
        }

        val backupPreferences = remember { Injekt.get<BackupPreferences>() }
        val storagePreferences = remember { Injekt.get<StoragePreferences>() }
        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }
        val recommendationPreferences = remember { Injekt.get<RecommendationPreferences>() }
        val chapterCache = remember { Injekt.get<ChapterCache>() }
        val getAnimeFavorites = remember { Injekt.get<GetAnimeFavorites>() }
        val getMangaFavorites = remember { Injekt.get<GetMangaFavorites>() }

        val baseStorageDirPref = remember(storagePreferences) { storagePreferences.baseStorageDirectory() }
        val backupIntervalPref = remember(backupPreferences) { backupPreferences.backupInterval() }
        val lastAutoBackupPref = remember(backupPreferences) { backupPreferences.lastAutoBackupTimestamp() }
        val autoClearCachePref = remember(libraryPreferences) { libraryPreferences.autoClearItemCache() }

        val storageDir by baseStorageDirPref.collectAsState()
        val isStorageSet = remember(storageDir) { baseStorageDirPref.isSet() }
        val backupInterval by backupIntervalPref.collectAsState()
        val lastAutoBackup by lastAutoBackupPref.collectAsState()
        val autoClearCache by autoClearCachePref.collectAsState()

        var cacheReadableSizeSema by remember { mutableIntStateOf(0) }
        val cacheReadableSize = remember(cacheReadableSizeSema) { chapterCache.readableSize }

        var showBackupIntervalDialog by remember { mutableStateOf(false) }
        var showExportDialog by remember { mutableStateOf(false) }
        var exportOptions by remember {
            mutableStateOf(
                ExportOptions(
                    includeTitle = true,
                    includeType = true,
                    includeAuthor = true,
                    includeArtist = true,
                ),
            )
        }

        var favorites by remember { mutableStateOf<List<ExportEntry>>(emptyList()) }
        LaunchedEffect(Unit) {
            favorites = getAnimeFavorites.await().map { it.toExportEntry() } +
                getMangaFavorites.await().map { it.toExportEntry() }
        }

        val pickStorageLocation = storageLocationPicker(baseStorageDirPref)

        val chooseBackup = rememberLauncherForActivityResult(
            object : ActivityResultContracts.GetContent() {
                override fun createIntent(context: Context, input: String): Intent {
                    val intent = super.createIntent(context, input)
                    return Intent.createChooser(intent, context.stringResource(MR.strings.file_select_backup))
                }
            },
        ) {
            if (it == null) {
                context.toast(MR.strings.file_null_uri_error)
                return@rememberLauncherForActivityResult
            }

            navigator.push(RestoreBackupScreen(it.toString()))
        }

        val saveFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri?.let {
                scope.launch {
                    LibraryExporter.exportToCsv(
                        context = context,
                        uri = it,
                        favorites = favorites,
                        options = exportOptions,
                        onExportComplete = {
                            scope.launch(Dispatchers.Main) {
                                context.toast(MR.strings.library_exported)
                            }
                        },
                    )
                }
            }
        }

        val backupIntervalEntries = listOf(
            0 to stringResource(MR.strings.off),
            6 to stringResource(MR.strings.update_6hour),
            12 to stringResource(MR.strings.update_12hour),
            24 to stringResource(MR.strings.update_24hour),
            48 to stringResource(MR.strings.update_48hour),
            168 to stringResource(MR.strings.update_weekly),
        )

        if (showBackupIntervalDialog) {
            BackupIntervalDialog(
                entries = backupIntervalEntries,
                selectedInterval = backupInterval,
                onSelect = { interval ->
                    backupIntervalPref.set(interval)
                    BackupCreateJob.setupTask(context, interval)
                    showBackupIntervalDialog = false
                },
                onDismiss = { showBackupIntervalDialog = false },
            )
        }

        if (showExportDialog) {
            ColumnSelectionDialog(
                options = exportOptions,
                onConfirm = { options ->
                    exportOptions = options
                    saveFileLauncher.launch(LIBRARY_CSV_EXPORT_FILENAME)
                },
                onDismissRequest = { showExportDialog = false },
            )
        }

        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.label_data_storage),
                    navigateUp = onBackPressed,
                    scrollBehavior = scrollBehavior,
                    actions = { AppBarAction() },
                )
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas),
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
                    BackupOverviewCard(
                        backupInterval = backupInterval,
                        cacheReadableSize = cacheReadableSize,
                        isStorageSet = isStorageSet,
                        onCreateBackup = { navigator.push(CreateBackupScreen()) },
                        onRestoreBackup = {
                            if (!BackupRestoreJob.isRunning(context)) {
                                if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                    context.toast(MR.strings.restore_miui_warning)
                                }

                                // no need to catch because it's wrapped with a chooser
                                chooseBackup.launch("*/*")
                            } else {
                                context.toast(MR.strings.restore_in_progress)
                            }
                        },
                    )

                    DataSectionLabel("Storage & Automatic Backups")
                    SettingsGroup {
                        DataActionRow(
                            title = stringResource(MR.strings.pref_storage_location),
                            subtitle = storageLocationText(baseStorageDirPref),
                            icon = Icons.Outlined.Folder,
                            onClick = {
                                try {
                                    pickStorageLocation.launch(null)
                                } catch (e: ActivityNotFoundException) {
                                    context.toast(MR.strings.file_picker_error)
                                }
                            },
                        )
                        SettingsRowDivider()
                        DataValueRow(
                            title = stringResource(MR.strings.pref_backup_interval),
                            subtitle = "Create local backups automatically on a schedule",
                            icon = Icons.Outlined.Schedule,
                            valueText = formatBackupIntervalLabel(backupInterval),
                            onClick = { showBackupIntervalDialog = true },
                        )
                    }
                    DataInfoFooter(
                        text = stringResource(
                            MR.strings.last_auto_backup_info,
                            relativeTimeSpanString(lastAutoBackup),
                        ) +
                            "\n\n" +
                            stringResource(MR.strings.backup_info),
                    )

                    DataSectionLabel("Storage Usage & Cache")
                    SettingsGroup {
                        StorageInfo(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                        SettingsRowDivider()
                        DataValueRow(
                            title = stringResource(AYMR.strings.pref_clear_chapter_cache),
                            subtitle = stringResource(MR.strings.used_cache, cacheReadableSize),
                            icon = Icons.Outlined.CleaningServices,
                            valueText = cacheReadableSize,
                            onClick = {
                                scope.launchNonCancellable {
                                    try {
                                        val deletedFiles = chapterCache.clear()
                                        withUIContext {
                                            context.toast(
                                                context.stringResource(MR.strings.cache_deleted, deletedFiles),
                                            )
                                            cacheReadableSizeSema++
                                        }
                                    } catch (e: Throwable) {
                                        logcat(LogPriority.ERROR, e)
                                        withUIContext { context.toast(MR.strings.cache_delete_error) }
                                    }
                                }
                            },
                        )
                        SettingsRowDivider()
                        DataSwitchRow(
                            title = stringResource(AYMR.strings.pref_auto_clear_chapter_cache),
                            subtitle = "Automatically remove cached chapters when closing",
                            icon = Icons.Outlined.AutoDelete,
                            checked = autoClearCache,
                            onCheckedChange = { autoClearCachePref.set(it) },
                        )
                        SettingsRowDivider()
                        DataActionRow(
                            title = "Reset recommendation feedback",
                            subtitle = "Clear dismissed anime and restore all recommendations",
                            icon = Icons.Outlined.RestartAlt,
                            onClick = {
                                recommendationPreferences.clearDismissedAnime()
                                context.toast("Recommendation feedback reset")
                            },
                        )
                    }

                    DataSectionLabel("On-Device Personalization")
                    YtieBehaviouralSettingsCard()
                    DataInfoFooter(text = YTIE_PRIVACY_INFO)

                    DataSectionLabel("Export Library")
                    SettingsGroup {
                        DataActionRow(
                            title = "Export library list (CSV)",
                            subtitle = "Save your anime and manga favorites as a CSV file",
                            icon = Icons.Outlined.FileDownload,
                            onClick = { showExportDialog = true },
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val backupPreferences = Injekt.get<BackupPreferences>()
        val storagePreferences = Injekt.get<StoragePreferences>()

        return persistentListOf(
            getStorageLocationPref(storagePreferences = storagePreferences),
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.pref_storage_location_info)),

            getBackupAndRestoreGroup(backupPreferences = backupPreferences),
            getDataGroup(),
            getYtieBehaviouralGroup(),
            getExportGroup(),
        )
    }

    @Composable
    fun storageLocationPicker(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): ManagedActivityResultLauncher<Uri?, Uri?> {
        val context = LocalContext.current

        return rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { uri ->
            if (uri != null) {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION

                // For some reason InkBook devices do not implement the SAF properly. Persistable URI grants do not
                // work. However, simply retrieving the URI and using it works fine for these devices. Access is not
                // revoked after the app is closed or the device is restarted.
                // This also holds for some Samsung devices. Thus, we simply execute inside of a try-catch block and
                // ignore the exception if it is thrown.
                try {
                    context.contentResolver.takePersistableUriPermission(uri, flags)
                } catch (e: SecurityException) {
                    logcat(LogPriority.ERROR, e)
                    context.toast(MR.strings.file_picker_uri_permission_unsupported)
                }

                UniFile.fromUri(context, uri)?.let {
                    storageDirPref.set(it.uri.toString())
                }
            }
        }
    }

    @Composable
    fun storageLocationText(
        storageDirPref: tachiyomi.core.common.preference.Preference<String>,
    ): String {
        val context = LocalContext.current
        val storageDir by storageDirPref.collectAsState()

        if (!storageDirPref.isSet()) {
            return stringResource(MR.strings.no_location_set)
        }

        return remember(storageDir) {
            val file = UniFile.fromUri(context, storageDir.toUri())
            file?.displayablePath
        } ?: stringResource(MR.strings.invalid_location, storageDir)
    }

    @Composable
    private fun getStorageLocationPref(
        storagePreferences: StoragePreferences,
    ): Preference.PreferenceItem.TextPreference {
        val context = LocalContext.current
        val pickStorageLocation = storageLocationPicker(storagePreferences.baseStorageDirectory())

        return Preference.PreferenceItem.TextPreference(
            title = stringResource(MR.strings.pref_storage_location),
            subtitle = storageLocationText(storagePreferences.baseStorageDirectory()),
            onClick = {
                try {
                    pickStorageLocation.launch(null)
                } catch (e: ActivityNotFoundException) {
                    context.toast(MR.strings.file_picker_error)
                }
            },
        )
    }

    @Composable
    private fun getBackupAndRestoreGroup(backupPreferences: BackupPreferences): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val lastAutoBackup by backupPreferences.lastAutoBackupTimestamp().collectAsState()

        val chooseBackup = rememberLauncherForActivityResult(
            object : ActivityResultContracts.GetContent() {
                override fun createIntent(context: Context, input: String): Intent {
                    val intent = super.createIntent(context, input)
                    return Intent.createChooser(intent, context.stringResource(MR.strings.file_select_backup))
                }
            },
        ) {
            if (it == null) {
                context.toast(MR.strings.file_null_uri_error)
                return@rememberLauncherForActivityResult
            }

            navigator.push(RestoreBackupScreen(it.toString()))
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_backup),
            preferenceItems = persistentListOf(
                // Manual actions
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(restorePreferenceKeyString),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            MultiChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(intrinsicSize = IntrinsicSize.Min)
                                    .padding(horizontal = PrefsHorizontalPadding),
                            ) {
                                SegmentedButton(
                                    modifier = Modifier.fillMaxHeight(),
                                    checked = false,
                                    onCheckedChange = { navigator.push(CreateBackupScreen()) },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                ) {
                                    Text(stringResource(MR.strings.pref_create_backup))
                                }
                                SegmentedButton(
                                    modifier = Modifier.fillMaxHeight(),
                                    checked = false,
                                    onCheckedChange = {
                                        if (!BackupRestoreJob.isRunning(context)) {
                                            if (DeviceUtil.isMiui && DeviceUtil.isMiuiOptimizationDisabled()) {
                                                context.toast(MR.strings.restore_miui_warning)
                                            }

                                            // no need to catch because it's wrapped with a chooser
                                            chooseBackup.launch("*/*")
                                        } else {
                                            context.toast(MR.strings.restore_in_progress)
                                        }
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                ) {
                                    Text(stringResource(MR.strings.pref_restore_backup))
                                }
                            }
                        },
                    )
                },

                // Automatic backups
                Preference.PreferenceItem.ListPreference(
                    preference = backupPreferences.backupInterval(),
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.off),
                        6 to stringResource(MR.strings.update_6hour),
                        12 to stringResource(MR.strings.update_12hour),
                        24 to stringResource(MR.strings.update_24hour),
                        48 to stringResource(MR.strings.update_48hour),
                        168 to stringResource(MR.strings.update_weekly),
                    ),
                    title = stringResource(MR.strings.pref_backup_interval),
                    onValueChanged = {
                        BackupCreateJob.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.InfoPreference(
                    stringResource(MR.strings.backup_info) +
                        "\n\n" +
                        stringResource(MR.strings.last_auto_backup_info, relativeTimeSpanString(lastAutoBackup)),
                ),
            ),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }

        val chapterCache = remember { Injekt.get<ChapterCache>() }
        var cacheReadableSizeSema by remember { mutableIntStateOf(0) }
        val cacheReadableSize = remember(cacheReadableSizeSema) { chapterCache.readableSize }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_storage_usage),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_storage_usage),
                ) {
                    BasePreferenceWidget(
                        subcomponent = {
                            StorageInfo(
                                modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
                            )
                        },
                    )
                },

                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.pref_clear_chapter_cache),
                    subtitle = stringResource(MR.strings.used_cache, cacheReadableSize),
                    onClick = {
                        scope.launchNonCancellable {
                            try {
                                val deletedFiles = chapterCache.clear()
                                withUIContext {
                                    context.toast(context.stringResource(MR.strings.cache_deleted, deletedFiles))
                                    cacheReadableSizeSema++
                                }
                            } catch (e: Throwable) {
                                logcat(LogPriority.ERROR, e)
                                withUIContext { context.toast(MR.strings.cache_delete_error) }
                            }
                        }
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = libraryPreferences.autoClearItemCache(),
                    title = stringResource(AYMR.strings.pref_auto_clear_chapter_cache),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Reset recommendation feedback",
                    subtitle = "Clear dismissed anime and restore all recommendations",
                    onClick = {
                        Injekt.get<RecommendationPreferences>().clearDismissedAnime()
                        context.toast("Recommendation feedback reset")
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getExportGroup(): Preference.PreferenceGroup {
        var showDialog by remember { mutableStateOf(false) }
        var exportOptions by remember {
            mutableStateOf(
                ExportOptions(
                    includeTitle = true,
                    includeType = true,
                    includeAuthor = true,
                    includeArtist = true,
                ),
            )
        }

        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val getAnimeFavorites = remember { Injekt.get<GetAnimeFavorites>() }
        val getMangaFavorites = remember { Injekt.get<GetMangaFavorites>() }

        var favorites by remember { mutableStateOf<List<ExportEntry>>(emptyList()) }
        LaunchedEffect(Unit) {
            favorites = getAnimeFavorites.await().map { it.toExportEntry() } +
                getMangaFavorites.await().map { it.toExportEntry() }
        }

        val saveFileLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv"),
        ) { uri ->
            uri?.let {
                scope.launch {
                    LibraryExporter.exportToCsv(
                        context = context,
                        uri = it,
                        favorites = favorites,
                        options = exportOptions,
                        onExportComplete = {
                            scope.launch(Dispatchers.Main) {
                                context.toast(MR.strings.library_exported)
                            }
                        },
                    )
                }
            }
        }

        if (showDialog) {
            ColumnSelectionDialog(
                options = exportOptions,
                onConfirm = { options ->
                    exportOptions = options
                    saveFileLauncher.launch(LIBRARY_CSV_EXPORT_FILENAME)
                },
                onDismissRequest = { showDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.export),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.library_list),
                    onClick = { showDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun ColumnSelectionDialog(
        options: ExportOptions,
        onConfirm: (ExportOptions) -> Unit,
        onDismissRequest: () -> Unit,
    ) {
        val colors = CinematicTheme.colors
        val checkboxColors = CheckboxDefaults.colors(
            checkedColor = colors.accent,
            uncheckedColor = colors.textSecondary,
            checkmarkColor = colors.onAccent,
            disabledCheckedColor = colors.accent.copy(alpha = 0.5f),
            disabledUncheckedColor = colors.textSecondary.copy(alpha = 0.5f),
        )
        var titleSelected by remember { mutableStateOf(options.includeTitle) }
        var typeSelected by remember { mutableStateOf(options.includeType) }
        var authorSelected by remember { mutableStateOf(options.includeAuthor) }
        var artistSelected by remember { mutableStateOf(options.includeArtist) }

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
                        text = stringResource(MR.strings.migration_dialog_what_to_include),
                        style = CinematicTokens.HeadlineMediumStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = colors.textPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Column {
                        ExportColumnRow(
                            label = stringResource(MR.strings.title),
                            checked = titleSelected,
                            enabled = true,
                            checkboxColors = checkboxColors,
                            onCheckedChange = { checked ->
                                titleSelected = checked
                                if (!checked) {
                                    authorSelected = false
                                    artistSelected = false
                                    typeSelected = false
                                }
                            },
                        )
                        ExportColumnRow(
                            label = stringResource(AYMR.strings.type),
                            checked = typeSelected,
                            enabled = titleSelected,
                            checkboxColors = checkboxColors,
                            onCheckedChange = { typeSelected = it },
                        )
                        ExportColumnRow(
                            label = stringResource(MR.strings.author),
                            checked = authorSelected,
                            enabled = titleSelected,
                            checkboxColors = checkboxColors,
                            onCheckedChange = { authorSelected = it },
                        )
                        ExportColumnRow(
                            label = stringResource(MR.strings.artist),
                            checked = artistSelected,
                            enabled = titleSelected,
                            checkboxColors = checkboxColors,
                            onCheckedChange = { artistSelected = it },
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    ) {
                        CinematicTextButton(
                            text = stringResource(MR.strings.action_cancel),
                            onClick = onDismissRequest,
                            contentColor = colors.textSecondary,
                        )
                        CinematicPrimaryButton(
                            text = stringResource(MR.strings.action_save),
                            onClick = {
                                onConfirm(
                                    ExportOptions(
                                        includeTitle = titleSelected,
                                        includeType = typeSelected,
                                        includeAuthor = authorSelected,
                                        includeArtist = artistSelected,
                                    ),
                                )
                                onDismissRequest()
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BackupOverviewCard(
    backupInterval: Int,
    cacheReadableSize: String,
    isStorageSet: Boolean,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DataStatusPill(
                    text = formatBackupIntervalPillText(backupInterval),
                    highlighted = backupInterval > 0,
                )
                DataStatusPill(
                    text = formatCachePillText(cacheReadableSize),
                    highlighted = false,
                )
                DataStatusPill(
                    text = formatStorageStatusPillText(isStorageSet),
                    highlighted = isStorageSet,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CinematicPrimaryButton(
                    text = stringResource(MR.strings.pref_create_backup),
                    icon = Icons.Outlined.Backup,
                    onClick = onCreateBackup,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = onRestoreBackup,
                    shape = CinematicTheme.shapes.medium,
                    border = BorderStroke(1.dp, colors.divider),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = colors.elevatedSurface,
                        contentColor = colors.textPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(MR.strings.pref_restore_backup),
                        style = CinematicTokens.LabelLargeStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun DataStatusPill(
    text: String,
    highlighted: Boolean,
) {
    val colors = CinematicTheme.colors
    Surface(
        shape = CinematicTokens.ShapePill,
        color = if (highlighted) {
            colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
        } else {
            colors.elevatedSurface
        },
        border = BorderStroke(
            1.dp,
            if (highlighted) colors.accent.copy(alpha = 0.45f) else colors.divider,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
            Text(
                text = text,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = if (highlighted) colors.accentText else colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DataSectionLabel(title: String) {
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
private fun DataInfoFooter(text: String) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(16.dp),
            tint = colors.textSecondary,
        )
        Text(
            text = text,
            style = CinematicTokens.BodySmallStyle.copy(
                color = colors.textSecondary,
                lineHeight = 18.sp,
            ),
        )
    }
}

@Composable
private fun DataActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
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
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.textSecondary,
        )
    }
}

@Composable
private fun DataValueRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    valueText: String,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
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
private fun DataSwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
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
            colors = cinematicSwitchColors(),
        )
    }
}

@Composable
private fun ExportColumnRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    checkboxColors: androidx.compose.material3.CheckboxColors,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CinematicTokens.ShapeSmall)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Checkbox,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors = checkboxColors,
        )
        Text(
            text = label,
            style = CinematicTokens.BodyLargeStyle.copy(
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            ),
        )
    }
}

@Composable
private fun BackupIntervalDialog(
    entries: List<Pair<Int, String>>,
    selectedInterval: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CinematicTheme.colors
    KineticDialog(
        onDismissRequest = onDismiss,
        title = stringResource(MR.strings.pref_backup_interval),
        icon = Icons.Outlined.Schedule,
        confirmText = null,
        onConfirm = null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            entries.forEach { (interval, label) ->
                val isSelected = interval == selectedInterval
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CinematicTokens.ShapeSmall)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(interval) },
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
private fun BackupStorageGuideDialog(
    onDismiss: () -> Unit,
) {
    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Backup & storage guide",
        icon = Icons.AutoMirrored.Outlined.HelpOutline,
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
            BackupGuidePoint(
                heading = "Local backups (.tachibk)",
                body = "Yakusoku stores backups locally in your chosen storage folder. Backup files use the " +
                    ".tachibk format compatible with Aniyomi and Mihon.",
            )
            BackupGuidePoint(
                heading = "Automatic schedules",
                body = "Automatic backups run locally on-device on your chosen schedule without uploading your " +
                    "library to any server.",
            )
            BackupGuidePoint(
                heading = "On-device personalization & cache",
                body = "Personalization and YTIE data as well as your chapter cache stay strictly on-device " +
                    "and can be cleared anytime.",
            )
        }
    }
}

@Composable
private fun BackupGuidePoint(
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
