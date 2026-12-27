package eu.kanade.presentation.more.settings.screen

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DataSaverOn
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.domain.source.service.SourcePreferences.DataSaver
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.more.settings.screen.advanced.ClearAnimeDatabaseScreen
import eu.kanade.presentation.more.settings.screen.advanced.ClearDatabaseScreen
import eu.kanade.presentation.more.settings.screen.debug.DebugInfoScreen
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.data.library.anime.AnimeLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.anime.AnimeMetadataUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaLibraryUpdateJob
import eu.kanade.tachiyomi.data.library.manga.MangaMetadataUpdateJob
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.PREF_DOH_360
import eu.kanade.tachiyomi.network.PREF_DOH_ADGUARD
import eu.kanade.tachiyomi.network.PREF_DOH_ALIDNS
import eu.kanade.tachiyomi.network.PREF_DOH_CLOUDFLARE
import eu.kanade.tachiyomi.network.PREF_DOH_CONTROLD
import eu.kanade.tachiyomi.network.PREF_DOH_DNSPOD
import eu.kanade.tachiyomi.network.PREF_DOH_GOOGLE
import eu.kanade.tachiyomi.network.PREF_DOH_LIBREDNS
import eu.kanade.tachiyomi.network.PREF_DOH_MULLVAD
import eu.kanade.tachiyomi.network.PREF_DOH_NJALLA
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD101
import eu.kanade.tachiyomi.network.PREF_DOH_QUAD9
import eu.kanade.tachiyomi.network.PREF_DOH_SHECAN
import eu.kanade.tachiyomi.util.CrashLogUtil
import eu.kanade.tachiyomi.util.system.GLUtil
import eu.kanade.tachiyomi.util.system.powerManager
import eu.kanade.tachiyomi.util.system.setDefaultSettings
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import okhttp3.Headers
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchNonCancellable
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.ImageUtil
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.entries.manga.interactor.ResetMangaViewerFlags
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.File

internal fun formatDohProviderLabel(provider: Int): String = when (provider) {
    PREF_DOH_CLOUDFLARE -> "Cloudflare"
    PREF_DOH_GOOGLE -> "Google"
    PREF_DOH_ADGUARD -> "AdGuard"
    PREF_DOH_QUAD9 -> "Quad9"
    PREF_DOH_ALIDNS -> "AliDNS"
    PREF_DOH_DNSPOD -> "DNSPod"
    PREF_DOH_360 -> "360"
    PREF_DOH_QUAD101 -> "Quad 101"
    PREF_DOH_MULLVAD -> "Mullvad"
    PREF_DOH_CONTROLD -> "Control D"
    PREF_DOH_NJALLA -> "Njalla"
    PREF_DOH_SHECAN -> "Shecan"
    PREF_DOH_LIBREDNS -> "LibreDNS"
    else -> "Off"
}

internal fun formatDohStatusPill(provider: Int): String = "DoH: ${formatDohProviderLabel(provider)}"

internal fun formatLoggingStatusPill(verbose: Boolean): String = if (verbose) "Logs: Verbose" else "Logs: Standard"

internal fun formatDataSaverLabel(mode: DataSaver): String = when (mode) {
    DataSaver.NONE -> "Off"
    DataSaver.BANDWIDTH_HERO -> "Bandwidth Hero"
    DataSaver.WSRV_NL -> "wsrv.nl"
    DataSaver.RESMUSH_IT -> "resmush.it"
}

internal fun formatDataSaverStatusPill(mode: DataSaver): String = "Data Saver: ${formatDataSaverLabel(mode)}"

internal fun isValidUserAgent(value: String): Boolean = try {
    // OkHttp checks for valid HTTP header values internally
    Headers.Builder().add("User-Agent", value)
    true
} catch (_: IllegalArgumentException) {
    false
}

private val DohProviderOptions = persistentListOf(
    -1,
    PREF_DOH_CLOUDFLARE,
    PREF_DOH_GOOGLE,
    PREF_DOH_ADGUARD,
    PREF_DOH_QUAD9,
    PREF_DOH_ALIDNS,
    PREF_DOH_DNSPOD,
    PREF_DOH_360,
    PREF_DOH_QUAD101,
    PREF_DOH_MULLVAD,
    PREF_DOH_CONTROLD,
    PREF_DOH_NJALLA,
    PREF_DOH_SHECAN,
    PREF_DOH_LIBREDNS,
)

private val DataSaverQualityOptions = persistentListOf(10, 20, 40, 50, 70, 80, 90, 95)

object SettingsAdvancedScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_advanced

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val uriHandler = LocalUriHandler.current
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator.takeIf { it.canPop }?.let {
            {
                it.pop()
                Unit
            }
        }

        val basePreferences = remember { Injekt.get<BasePreferences>() }
        val networkPreferences = remember { Injekt.get<NetworkPreferences>() }
        val sourcePreferences = remember { Injekt.get<SourcePreferences>() }
        val networkHelper = remember { Injekt.get<NetworkHelper>() }

        val verboseLoggingPref = remember(networkPreferences) { networkPreferences.verboseLogging() }
        val dohProviderPref = remember(networkPreferences) { networkPreferences.dohProvider() }
        val userAgentPref = remember(networkPreferences) { networkPreferences.defaultUserAgent() }
        val hardwareThresholdPref = remember(basePreferences) { basePreferences.hardwareBitmapThreshold() }
        val alwaysDecodeSSIVPref = remember(basePreferences) { basePreferences.alwaysDecodeLongStripWithSSIV() }
        val displayProfilePref = remember(basePreferences) { basePreferences.displayProfile() }
        val dataSaverPref = remember(sourcePreferences) { sourcePreferences.dataSaver() }
        val dataSaverServerPref = remember(sourcePreferences) { sourcePreferences.dataSaverServer() }
        val dataSaverIgnoreJpegPref = remember(sourcePreferences) { sourcePreferences.dataSaverIgnoreJpeg() }
        val dataSaverIgnoreGifPref = remember(sourcePreferences) { sourcePreferences.dataSaverIgnoreGif() }
        val dataSaverImageQualityPref = remember(sourcePreferences) { sourcePreferences.dataSaverImageQuality() }
        val dataSaverImageFormatJpegPref = remember(sourcePreferences) { sourcePreferences.dataSaverImageFormatJpeg() }
        val dataSaverColorBWPref = remember(sourcePreferences) { sourcePreferences.dataSaverColorBW() }

        val verboseLogging by verboseLoggingPref.collectAsState()
        val dohProvider by dohProviderPref.collectAsState()
        val userAgent by userAgentPref.collectAsState()
        val hardwareThreshold by hardwareThresholdPref.collectAsState()
        val alwaysDecodeSSIV by alwaysDecodeSSIVPref.collectAsState()
        val displayProfile by displayProfilePref.collectAsState()
        val dataSaver by dataSaverPref.collectAsState()
        val dataSaverServer by dataSaverServerPref.collectAsState()
        val dataSaverIgnoreJpeg by dataSaverIgnoreJpegPref.collectAsState()
        val dataSaverIgnoreGif by dataSaverIgnoreGifPref.collectAsState()
        val dataSaverImageQuality by dataSaverImageQualityPref.collectAsState()
        val dataSaverImageFormatJpeg by dataSaverImageFormatJpegPref.collectAsState()
        val dataSaverColorBW by dataSaverColorBWPref.collectAsState()

        val hardwareThresholdEnabled = remember {
            !ImageUtil.HARDWARE_BITMAP_UNSUPPORTED && GLUtil.DEVICE_TEXTURE_LIMIT > GLUtil.SAFE_TEXTURE_LIMIT
        }
        val canResetUserAgent = remember(userAgent) { userAgent != userAgentPref.defaultValue() }

        var showDohDialog by remember { mutableStateOf(false) }
        var showUserAgentDialog by remember { mutableStateOf(false) }
        var showHardwareThresholdDialog by remember { mutableStateOf(false) }
        var showDataSaverDialog by remember { mutableStateOf(false) }
        var showDataSaverServerDialog by remember { mutableStateOf(false) }
        var showDataSaverQualityDialog by remember { mutableStateOf(false) }

        val chooseColorProfile = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            uri?.let {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                displayProfilePref.set(uri.toString())
            }
        }

        val hardwareThresholdEntries = GLUtil.CUSTOM_TEXTURE_LIMIT_OPTIONS.mapIndexed { index, option ->
            val display = if (index == 0) {
                stringResource(MR.strings.pref_hardware_bitmap_threshold_default, option)
            } else {
                option.toString()
            }
            option to display
        }
        val currentThresholdLabel = hardwareThresholdEntries
            .firstOrNull { it.first == hardwareThreshold }
            ?.second
            ?: hardwareThreshold.toString()

        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_advanced),
                    navigateUp = onBackPressed,
                    scrollBehavior = scrollBehavior,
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
                    AdvancedOverviewCard(
                        dohProvider = dohProvider,
                        verboseLogging = verboseLogging,
                        dataSaver = dataSaver,
                        onDumpCrashLogs = {
                            scope.launch {
                                CrashLogUtil(context).dumpLogs()
                            }
                        },
                        onOpenDebugInfo = {
                            navigator.push(DebugInfoScreen())
                        },
                    )

                    AdvancedSectionLabel("Diagnostics & System")
                    SettingsGroup {
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_dump_crash_logs),
                            subtitle = stringResource(MR.strings.pref_dump_crash_logs_summary),
                            icon = Icons.Outlined.Description,
                            onClick = {
                                scope.launch {
                                    CrashLogUtil(context).dumpLogs()
                                }
                            },
                        )
                        SettingsRowDivider()
                        AdvancedSwitchRow(
                            title = stringResource(MR.strings.pref_verbose_logging),
                            subtitle = stringResource(MR.strings.pref_verbose_logging_summary),
                            icon = Icons.Outlined.Terminal,
                            checked = verboseLogging,
                            onCheckedChange = {
                                verboseLoggingPref.set(it)
                                context.toast(MR.strings.requires_app_restart)
                            },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_debug_info),
                            subtitle = "View device, build, and WebView details",
                            icon = Icons.Outlined.BugReport,
                            trailingIcon = Icons.Outlined.ChevronRight,
                            onClick = { navigator.push(DebugInfoScreen()) },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_manage_notifications),
                            subtitle = "Open Android notification controls for Yakusoku",
                            icon = Icons.Outlined.Notifications,
                            trailingIcon = Icons.Outlined.OpenInNew,
                            onClick = {
                                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                                context.startActivity(intent)
                            },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_disable_battery_optimization),
                            subtitle = stringResource(MR.strings.pref_disable_battery_optimization_summary),
                            icon = Icons.Outlined.BatteryChargingFull,
                            onClick = {
                                val packageName: String = context.packageName
                                if (!context.powerManager.isIgnoringBatteryOptimizations(packageName)) {
                                    try {
                                        @SuppressLint("BatteryLife")
                                        val intent = Intent().apply {
                                            action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                            data = "package:$packageName".toUri()
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        context.startActivity(intent)
                                    } catch (e: ActivityNotFoundException) {
                                        context.toast(MR.strings.battery_optimization_setting_activity_not_found)
                                    }
                                } else {
                                    context.toast(MR.strings.battery_optimization_disabled)
                                }
                            },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = "Don't kill my app!",
                            subtitle = stringResource(MR.strings.about_dont_kill_my_app),
                            icon = Icons.Outlined.OpenInNew,
                            trailingIcon = Icons.Outlined.ChevronRight,
                            onClick = { uriHandler.openUri("https://dontkillmyapp.com/") },
                        )
                    }

                    AdvancedSectionLabel("Network & WebView")
                    SettingsGroup {
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_clear_cookies),
                            subtitle = "Remove saved cookies for all sources and sites",
                            icon = Icons.Outlined.Cookie,
                            onClick = {
                                networkHelper.cookieJar.removeAll()
                                context.toast(MR.strings.cookies_cleared)
                            },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_clear_webview_data),
                            subtitle = "Clear WebView cache, history, storage, and SSL preferences",
                            icon = Icons.Outlined.Web,
                            onClick = {
                                try {
                                    WebView(context).run {
                                        setDefaultSettings()
                                        clearCache(true)
                                        clearFormData()
                                        clearHistory()
                                        clearSslPreferences()
                                    }
                                    WebStorage.getInstance().deleteAllData()
                                    context.applicationInfo?.dataDir?.let {
                                        File("$it/app_webview/").deleteRecursively()
                                    }
                                    context.toast(MR.strings.webview_data_deleted)
                                } catch (e: Throwable) {
                                    logcat(LogPriority.ERROR, e)
                                    context.toast(MR.strings.cache_delete_error)
                                }
                            },
                        )
                        SettingsRowDivider()
                        AdvancedValueRow(
                            title = stringResource(MR.strings.pref_dns_over_https),
                            subtitle = "Route DNS lookups over an encrypted provider",
                            icon = Icons.Outlined.Dns,
                            valueText = formatDohProviderLabel(dohProvider),
                            onClick = { showDohDialog = true },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_user_agent_string),
                            subtitle = userAgent,
                            icon = Icons.Outlined.Public,
                            trailingIcon = Icons.Outlined.ChevronRight,
                            onClick = { showUserAgentDialog = true },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_reset_user_agent_string),
                            subtitle = if (canResetUserAgent) {
                                "Restore the default User-Agent header"
                            } else {
                                "Already using the default User-Agent"
                            },
                            icon = Icons.Outlined.RestartAlt,
                            enabled = canResetUserAgent,
                            onClick = {
                                userAgentPref.delete()
                                context.toast(MR.strings.requires_app_restart)
                            },
                        )
                    }

                    AdvancedSectionLabel("Database & Library Maintenance")
                    SettingsGroup {
                        AdvancedActionRow(
                            title = stringResource(AYMR.strings.pref_clear_manga_database),
                            subtitle = stringResource(AYMR.strings.pref_clear_manga_database_summary),
                            icon = Icons.Outlined.DeleteSweep,
                            trailingIcon = Icons.Outlined.ChevronRight,
                            onClick = { navigator.push(ClearDatabaseScreen()) },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(AYMR.strings.pref_clear_anime_database),
                            subtitle = stringResource(AYMR.strings.pref_clear_anime_database_summary),
                            icon = Icons.Outlined.CleaningServices,
                            trailingIcon = Icons.Outlined.ChevronRight,
                            onClick = { navigator.push(ClearAnimeDatabaseScreen()) },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_refresh_library_covers),
                            subtitle = "Queue library and metadata updates for anime and manga",
                            icon = Icons.Outlined.Refresh,
                            onClick = {
                                AnimeLibraryUpdateJob.startNow(context)
                                MangaLibraryUpdateJob.startNow(context)
                                AnimeMetadataUpdateJob.startNow(context)
                                MangaMetadataUpdateJob.startNow(context)
                            },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_reset_viewer_flags),
                            subtitle = stringResource(MR.strings.pref_reset_viewer_flags_summary),
                            icon = Icons.Outlined.RestartAlt,
                            onClick = {
                                scope.launchNonCancellable {
                                    val success = Injekt.get<ResetMangaViewerFlags>().await()
                                    withUIContext {
                                        val message = if (success) {
                                            MR.strings.pref_reset_viewer_flags_success
                                        } else {
                                            MR.strings.pref_reset_viewer_flags_error
                                        }
                                        context.toast(message)
                                    }
                                }
                            },
                        )
                    }

                    AdvancedSectionLabel("Reader Engine")
                    SettingsGroup {
                        AdvancedValueRow(
                            title = stringResource(MR.strings.pref_hardware_bitmap_threshold),
                            subtitle = stringResource(
                                MR.strings.pref_hardware_bitmap_threshold_summary,
                                currentThresholdLabel,
                            ),
                            icon = Icons.Outlined.Memory,
                            valueText = currentThresholdLabel,
                            enabled = hardwareThresholdEnabled,
                            onClick = { showHardwareThresholdDialog = true },
                        )
                        SettingsRowDivider()
                        AdvancedSwitchRow(
                            title = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_2),
                            subtitle = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_summary),
                            icon = Icons.Outlined.Layers,
                            checked = alwaysDecodeSSIV,
                            onCheckedChange = { alwaysDecodeSSIVPref.set(it) },
                        )
                        SettingsRowDivider()
                        AdvancedActionRow(
                            title = stringResource(MR.strings.pref_display_profile),
                            subtitle = displayProfile.ifBlank { "Default" },
                            icon = Icons.Outlined.ColorLens,
                            trailingIcon = Icons.Outlined.ChevronRight,
                            onClick = { chooseColorProfile.launch(arrayOf("*/*")) },
                        )
                    }

                    AdvancedSectionLabel("Data Saver")
                    SettingsGroup {
                        AdvancedValueRow(
                            title = stringResource(AYMR.strings.data_saver),
                            subtitle = stringResource(AYMR.strings.data_saver_summary),
                            icon = Icons.Outlined.DataSaverOn,
                            valueText = formatDataSaverLabel(dataSaver),
                            onClick = { showDataSaverDialog = true },
                        )
                        AnimatedVisibility(visible = dataSaver != DataSaver.NONE) {
                            Column {
                                if (dataSaver == DataSaver.BANDWIDTH_HERO) {
                                    SettingsRowDivider()
                                    AdvancedActionRow(
                                        title = stringResource(AYMR.strings.bandwidth_data_saver_server),
                                        subtitle = dataSaverServer.ifBlank {
                                            stringResource(AYMR.strings.data_saver_server_summary)
                                        },
                                        icon = Icons.Outlined.Language,
                                        trailingIcon = Icons.Outlined.ChevronRight,
                                        onClick = { showDataSaverServerDialog = true },
                                    )
                                }
                                SettingsRowDivider()
                                AdvancedSwitchRow(
                                    title = stringResource(AYMR.strings.data_saver_ignore_jpeg),
                                    subtitle = "Skip compression for JPEG pages",
                                    icon = Icons.Outlined.Image,
                                    checked = dataSaverIgnoreJpeg,
                                    onCheckedChange = { dataSaverIgnoreJpegPref.set(it) },
                                )
                                SettingsRowDivider()
                                AdvancedSwitchRow(
                                    title = stringResource(AYMR.strings.data_saver_ignore_gif),
                                    subtitle = "Keep animated GIF pages untouched",
                                    icon = Icons.Outlined.GifBox,
                                    checked = dataSaverIgnoreGif,
                                    onCheckedChange = { dataSaverIgnoreGifPref.set(it) },
                                )
                                SettingsRowDivider()
                                AdvancedValueRow(
                                    title = stringResource(AYMR.strings.data_saver_image_quality),
                                    subtitle = stringResource(AYMR.strings.data_saver_image_quality_summary),
                                    icon = Icons.Outlined.HighQuality,
                                    valueText = "$dataSaverImageQuality%",
                                    onClick = { showDataSaverQualityDialog = true },
                                )
                                SettingsRowDivider()
                                AdvancedSwitchRow(
                                    title = stringResource(AYMR.strings.data_saver_image_format),
                                    subtitle = if (dataSaverImageFormatJpeg) {
                                        stringResource(AYMR.strings.data_saver_image_format_summary_on)
                                    } else {
                                        stringResource(AYMR.strings.data_saver_image_format_summary_off)
                                    },
                                    icon = Icons.Outlined.Image,
                                    checked = dataSaverImageFormatJpeg,
                                    enabled = dataSaver != DataSaver.RESMUSH_IT,
                                    onCheckedChange = { dataSaverImageFormatJpegPref.set(it) },
                                )
                                if (dataSaver == DataSaver.BANDWIDTH_HERO) {
                                    SettingsRowDivider()
                                    AdvancedSwitchRow(
                                        title = stringResource(AYMR.strings.data_saver_color_bw),
                                        subtitle = "Convert pages to grayscale for smaller transfers",
                                        icon = Icons.Outlined.Contrast,
                                        checked = dataSaverColorBW,
                                        onCheckedChange = { dataSaverColorBWPref.set(it) },
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (showDohDialog) {
            val disabledLabel = stringResource(MR.strings.disabled)
            val options = DohProviderOptions.map { value ->
                value to if (value == -1) disabledLabel else formatDohProviderLabel(value)
            }
            RadioSelectDialog(
                title = stringResource(MR.strings.pref_dns_over_https),
                icon = Icons.Outlined.Dns,
                options = options,
                selected = dohProvider,
                onSelect = { selected ->
                    showDohDialog = false
                    if (selected != dohProvider) {
                        dohProviderPref.set(selected)
                        context.toast(MR.strings.requires_app_restart)
                    }
                },
                onDismiss = { showDohDialog = false },
            )
        }

        if (showUserAgentDialog) {
            TextInputKineticDialog(
                title = stringResource(MR.strings.pref_user_agent_string),
                icon = Icons.Outlined.Public,
                initialValue = userAgent,
                label = "User-Agent",
                onConfirm = { value ->
                    if (!isValidUserAgent(value)) {
                        context.toast(MR.strings.error_user_agent_string_invalid)
                        false
                    } else {
                        userAgentPref.set(value)
                        context.toast(MR.strings.requires_app_restart)
                        showUserAgentDialog = false
                        true
                    }
                },
                onDismiss = { showUserAgentDialog = false },
            )
        }

        if (showHardwareThresholdDialog) {
            RadioSelectDialog(
                title = stringResource(MR.strings.pref_hardware_bitmap_threshold),
                icon = Icons.Outlined.Memory,
                options = hardwareThresholdEntries,
                selected = hardwareThreshold,
                onSelect = { selected ->
                    showHardwareThresholdDialog = false
                    hardwareThresholdPref.set(selected)
                },
                onDismiss = { showHardwareThresholdDialog = false },
            )
        }

        if (showDataSaverDialog) {
            val disabledLabel = stringResource(MR.strings.disabled)
            val options = listOf(
                DataSaver.NONE to disabledLabel,
                DataSaver.BANDWIDTH_HERO to stringResource(AYMR.strings.bandwidth_hero),
                DataSaver.WSRV_NL to stringResource(AYMR.strings.wsrv),
                DataSaver.RESMUSH_IT to stringResource(AYMR.strings.resmush),
            )
            RadioSelectDialog(
                title = stringResource(AYMR.strings.data_saver),
                icon = Icons.Outlined.DataSaverOn,
                options = options,
                selected = dataSaver,
                onSelect = { selected ->
                    showDataSaverDialog = false
                    dataSaverPref.set(selected)
                },
                onDismiss = { showDataSaverDialog = false },
            )
        }

        if (showDataSaverServerDialog) {
            TextInputKineticDialog(
                title = stringResource(AYMR.strings.bandwidth_data_saver_server),
                icon = Icons.Outlined.Language,
                initialValue = dataSaverServer,
                label = "Server URL",
                onConfirm = { value ->
                    dataSaverServerPref.set(value)
                    showDataSaverServerDialog = false
                    true
                },
                onDismiss = { showDataSaverServerDialog = false },
            )
        }

        if (showDataSaverQualityDialog) {
            RadioSelectDialog(
                title = stringResource(AYMR.strings.data_saver_image_quality),
                icon = Icons.Outlined.HighQuality,
                options = DataSaverQualityOptions.map { it to "$it%" },
                selected = dataSaverImageQuality,
                onSelect = { selected ->
                    showDataSaverQualityDialog = false
                    dataSaverImageQualityPref.set(selected)
                },
                onDismiss = { showDataSaverQualityDialog = false },
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val basePreferences = remember { Injekt.get<BasePreferences>() }
        val networkPreferences = remember { Injekt.get<NetworkPreferences>() }

        return listOf(
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_dump_crash_logs),
                subtitle = stringResource(MR.strings.pref_dump_crash_logs_summary),
                onClick = {
                    scope.launch {
                        CrashLogUtil(context).dumpLogs()
                    }
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = networkPreferences.verboseLogging(),
                title = stringResource(MR.strings.pref_verbose_logging),
                subtitle = stringResource(MR.strings.pref_verbose_logging_summary),
                onValueChanged = {
                    context.toast(MR.strings.requires_app_restart)
                    true
                },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_debug_info),
                onClick = { navigator.push(DebugInfoScreen()) },
            ),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.pref_manage_notifications),
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                    context.startActivity(intent)
                },
            ),
            getBackgroundActivityGroup(),
            getDataGroup(),
            getNetworkGroup(networkPreferences = networkPreferences),
            getLibraryGroup(),
            getReaderGroup(basePreferences = basePreferences),
            // SY -->
            getDataSaverGroup(),
            // SY <--
        )
    }

    @Composable
    private fun getBackgroundActivityGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_background_activity),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_disable_battery_optimization),
                    subtitle = stringResource(MR.strings.pref_disable_battery_optimization_summary),
                    onClick = {
                        val packageName: String = context.packageName
                        if (!context.powerManager.isIgnoringBatteryOptimizations(packageName)) {
                            try {
                                @SuppressLint("BatteryLife")
                                val intent = Intent().apply {
                                    action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                                    data = "package:$packageName".toUri()
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            } catch (e: ActivityNotFoundException) {
                                context.toast(MR.strings.battery_optimization_setting_activity_not_found)
                            }
                        } else {
                            context.toast(MR.strings.battery_optimization_disabled)
                        }
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Don't kill my app!",
                    subtitle = stringResource(MR.strings.about_dont_kill_my_app),
                    onClick = { uriHandler.openUri("https://dontkillmyapp.com/") },
                ),
            ),
        )
    }

    @Composable
    private fun getDataGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_data),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.pref_clear_manga_database),
                    subtitle = stringResource(AYMR.strings.pref_clear_manga_database_summary),
                    onClick = { navigator.push(ClearDatabaseScreen()) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(AYMR.strings.pref_clear_anime_database),
                    subtitle = stringResource(AYMR.strings.pref_clear_anime_database_summary),
                    onClick = { navigator.push(ClearAnimeDatabaseScreen()) },
                ),
            ),
        )
    }

    @Composable
    private fun getNetworkGroup(
        networkPreferences: NetworkPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val networkHelper = remember { Injekt.get<NetworkHelper>() }

        val userAgentPref = networkPreferences.defaultUserAgent()
        val userAgent by userAgentPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_network),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_cookies),
                    onClick = {
                        networkHelper.cookieJar.removeAll()
                        context.toast(MR.strings.cookies_cleared)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_clear_webview_data),
                    onClick = {
                        try {
                            WebView(context).run {
                                setDefaultSettings()
                                clearCache(true)
                                clearFormData()
                                clearHistory()
                                clearSslPreferences()
                            }
                            WebStorage.getInstance().deleteAllData()
                            context.applicationInfo?.dataDir?.let { File("$it/app_webview/").deleteRecursively() }
                            context.toast(MR.strings.webview_data_deleted)
                        } catch (e: Throwable) {
                            logcat(LogPriority.ERROR, e)
                            context.toast(MR.strings.cache_delete_error)
                        }
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = networkPreferences.dohProvider(),
                    entries = persistentMapOf(
                        -1 to stringResource(MR.strings.disabled),
                        PREF_DOH_CLOUDFLARE to "Cloudflare",
                        PREF_DOH_GOOGLE to "Google",
                        PREF_DOH_ADGUARD to "AdGuard",
                        PREF_DOH_QUAD9 to "Quad9",
                        PREF_DOH_ALIDNS to "AliDNS",
                        PREF_DOH_DNSPOD to "DNSPod",
                        PREF_DOH_360 to "360",
                        PREF_DOH_QUAD101 to "Quad 101",
                        PREF_DOH_MULLVAD to "Mullvad",
                        PREF_DOH_CONTROLD to "Control D",
                        PREF_DOH_NJALLA to "Njalla",
                        PREF_DOH_SHECAN to "Shecan",
                        PREF_DOH_LIBREDNS to "LibreDNS",
                    ),
                    title = stringResource(MR.strings.pref_dns_over_https),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = userAgentPref,
                    title = stringResource(MR.strings.pref_user_agent_string),
                    onValueChanged = {
                        if (!isValidUserAgent(it)) {
                            context.toast(MR.strings.error_user_agent_string_invalid)
                            return@EditTextPreference false
                        }
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_reset_user_agent_string),
                    enabled = remember(userAgent) { userAgent != userAgentPref.defaultValue() },
                    onClick = {
                        userAgentPref.delete()
                        context.toast(MR.strings.requires_app_restart)
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getLibraryGroup(): Preference.PreferenceGroup {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.label_library),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_refresh_library_covers),
                    onClick = {
                        AnimeLibraryUpdateJob.startNow(context)
                        MangaLibraryUpdateJob.startNow(context)
                        AnimeMetadataUpdateJob.startNow(context)
                        MangaMetadataUpdateJob.startNow(context)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_reset_viewer_flags),
                    subtitle = stringResource(MR.strings.pref_reset_viewer_flags_summary),
                    onClick = {
                        scope.launchNonCancellable {
                            val success = Injekt.get<ResetMangaViewerFlags>().await()
                            withUIContext {
                                val message = if (success) {
                                    MR.strings.pref_reset_viewer_flags_success
                                } else {
                                    MR.strings.pref_reset_viewer_flags_error
                                }
                                context.toast(message)
                            }
                        }
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getReaderGroup(
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val chooseColorProfile = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            uri?.let {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(uri, flags)
                basePreferences.displayProfile().set(uri.toString())
            }
        }
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_reader),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = basePreferences.hardwareBitmapThreshold(),
                    entries = GLUtil.CUSTOM_TEXTURE_LIMIT_OPTIONS
                        .mapIndexed { index, option ->
                            val display = if (index == 0) {
                                stringResource(MR.strings.pref_hardware_bitmap_threshold_default, option)
                            } else {
                                option.toString()
                            }
                            option to display
                        }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_hardware_bitmap_threshold),
                    subtitleProvider = { value, options ->
                        stringResource(MR.strings.pref_hardware_bitmap_threshold_summary, options[value].orEmpty())
                    },
                    enabled = !ImageUtil.HARDWARE_BITMAP_UNSUPPORTED &&
                        GLUtil.DEVICE_TEXTURE_LIMIT > GLUtil.SAFE_TEXTURE_LIMIT,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = basePreferences.alwaysDecodeLongStripWithSSIV(),
                    title = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_2),
                    subtitle = stringResource(MR.strings.pref_always_decode_long_strip_with_ssiv_summary),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_display_profile),
                    subtitle = basePreferences.displayProfile().get(),
                    onClick = {
                        chooseColorProfile.launch(arrayOf("*/*"))
                    },
                ),
            ),
        )
    }

    // SY -->
    @Composable
    private fun getDataSaverGroup(): Preference.PreferenceGroup {
        val sourcePreferences = remember { Injekt.get<SourcePreferences>() }
        val dataSaver by sourcePreferences.dataSaver().collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(AYMR.strings.data_saver),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = sourcePreferences.dataSaver(),
                    entries = persistentMapOf(
                        DataSaver.NONE to stringResource(MR.strings.disabled),
                        DataSaver.BANDWIDTH_HERO to stringResource(AYMR.strings.bandwidth_hero),
                        DataSaver.WSRV_NL to stringResource(AYMR.strings.wsrv),
                        DataSaver.RESMUSH_IT to stringResource(AYMR.strings.resmush),
                    ),
                    title = stringResource(AYMR.strings.data_saver),
                    subtitle = stringResource(AYMR.strings.data_saver_summary),
                ),
                Preference.PreferenceItem.EditTextPreference(
                    preference = sourcePreferences.dataSaverServer(),
                    title = stringResource(AYMR.strings.bandwidth_data_saver_server),
                    subtitle = stringResource(AYMR.strings.data_saver_server_summary),
                    enabled = dataSaver == DataSaver.BANDWIDTH_HERO,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverIgnoreJpeg(),
                    title = stringResource(AYMR.strings.data_saver_ignore_jpeg),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverIgnoreGif(),
                    title = stringResource(AYMR.strings.data_saver_ignore_gif),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = sourcePreferences.dataSaverImageQuality(),
                    entries = listOf(
                        "10%",
                        "20%",
                        "40%",
                        "50%",
                        "70%",
                        "80%",
                        "90%",
                        "95%",
                    ).associateBy { it.trimEnd('%').toInt() }.toPersistentMap(),
                    title = stringResource(AYMR.strings.data_saver_image_quality),
                    subtitle = stringResource(AYMR.strings.data_saver_image_quality_summary),
                    enabled = dataSaver != DataSaver.NONE,
                ),
                kotlin.run {
                    val dataSaverImageFormatJpeg by sourcePreferences.dataSaverImageFormatJpeg().collectAsState()
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.dataSaverImageFormatJpeg(),
                        title = stringResource(AYMR.strings.data_saver_image_format),
                        subtitle = if (dataSaverImageFormatJpeg) {
                            stringResource(AYMR.strings.data_saver_image_format_summary_on)
                        } else {
                            stringResource(AYMR.strings.data_saver_image_format_summary_off)
                        },
                        enabled = dataSaver != DataSaver.NONE && dataSaver != DataSaver.RESMUSH_IT,
                    )
                },
                Preference.PreferenceItem.SwitchPreference(
                    preference = sourcePreferences.dataSaverColorBW(),
                    title = stringResource(AYMR.strings.data_saver_color_bw),
                    enabled = dataSaver == DataSaver.BANDWIDTH_HERO,
                ),
            ),
        )
    }
    // SY <--
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdvancedOverviewCard(
    dohProvider: Int,
    verboseLogging: Boolean,
    dataSaver: DataSaver,
    onDumpCrashLogs: () -> Unit,
    onOpenDebugInfo: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val hasActiveOverride = dohProvider != -1 || verboseLogging || dataSaver != DataSaver.NONE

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (hasActiveOverride) {
                                colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                            } else {
                                colors.elevatedSurface
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (hasActiveOverride) colors.accent else colors.textSecondary,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (hasActiveOverride) "Custom configuration" else "Standard defaults",
                        style = CinematicTokens.TitleMediumStyle.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Diagnostics, networking, database maintenance, and reader engine controls.",
                        style = CinematicTokens.BodySmallStyle.copy(
                            color = colors.textSecondary,
                            lineHeight = 18.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AdvancedStatusPill(
                    text = formatDohStatusPill(dohProvider),
                    highlighted = dohProvider != -1,
                )
                AdvancedStatusPill(
                    text = formatLoggingStatusPill(verboseLogging),
                    highlighted = verboseLogging,
                )
                AdvancedStatusPill(
                    text = formatDataSaverStatusPill(dataSaver),
                    highlighted = dataSaver != DataSaver.NONE,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AdvancedQuickActionChip(
                    label = stringResource(MR.strings.pref_dump_crash_logs),
                    icon = Icons.Outlined.Description,
                    onClick = onDumpCrashLogs,
                    modifier = Modifier.weight(1f),
                )
                AdvancedQuickActionChip(
                    label = stringResource(MR.strings.pref_debug_info),
                    icon = Icons.Outlined.BugReport,
                    onClick = onOpenDebugInfo,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AdvancedStatusPill(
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
private fun AdvancedQuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(CinematicTheme.shapes.medium)
            .cinematicCardAction(label = label, onClick = onClick),
        shape = CinematicTheme.shapes.medium,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.accent,
            )
            Text(
                text = label,
                style = CinematicTokens.LabelLargeStyle.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AdvancedSectionLabel(title: String) {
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
private fun AdvancedActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null,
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
                    Modifier
                },
            )
            .alpha(if (enabled) 1f else 0.5f)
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
        if (trailingIcon != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun AdvancedSwitchRow(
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
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .alpha(if (enabled) 1f else 0.5f)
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
private fun AdvancedValueRow(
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
                    Modifier
                },
            )
            .alpha(if (enabled) 1f else 0.5f)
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
            modifier = Modifier.widthIn(max = 148.dp),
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
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun <T> RadioSelectDialog(
    title: String,
    icon: ImageVector,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = CinematicTheme.colors
    KineticDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = icon,
        confirmText = null,
        onConfirm = null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .selectableGroup(),
        ) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(CinematicTokens.ShapeSmall)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(value) },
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
private fun TextInputKineticDialog(
    title: String,
    icon: ImageVector,
    initialValue: String,
    label: String,
    onConfirm: (String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    var isError by remember { mutableStateOf(false) }

    KineticDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = icon,
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            if (!onConfirm(value)) {
                isError = true
            }
        },
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        OutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = value,
            onValueChange = {
                value = it
                if (isError) isError = false
            },
            label = { Text(text = label) },
            isError = isError,
            colors = cinematicOutlinedTextFieldColors(),
            maxLines = 4,
        )
    }
}
