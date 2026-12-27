package eu.kanade.presentation.more.settings.screen.about

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.getSystemService
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsActionRow
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.YakusokuBrand
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.updater.AppUpdateChecker
import eu.kanade.tachiyomi.data.updater.AppUpdateJob
import eu.kanade.tachiyomi.data.updater.GITHUB_URL
import eu.kanade.tachiyomi.data.updater.RELEASE_URL
import eu.kanade.tachiyomi.ui.more.NewUpdateScreen
import eu.kanade.tachiyomi.util.CrashLogUtil
import eu.kanade.tachiyomi.util.lang.toDateTimestampString
import eu.kanade.tachiyomi.util.system.isPreviewBuildType
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.updaterEnabled
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.icons.CustomIcons
import tachiyomi.presentation.core.icons.Github
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

internal const val WEBSITE_URL = "https://getyakusoku.vercel.app/"
internal const val MAX_ISSUE_BODY_LENGTH = 3_500
private const val ISSUE_TRUNCATION_SUFFIX = "\n\n...(truncated)"

enum class IssueCategory(
    val chipLabel: String,
    val githubLabel: String,
    val titlePrefix: String,
) {
    BUG("Bug", "bug", "[Bug] "),
    FEATURE("Feature", "enhancement", "[Feature] "),
    CONTRIBUTE("Contribute", "help wanted", "[Contribute] "),
}

internal fun buildGitHubIssueUrl(
    category: IssueCategory,
    title: String,
    description: String,
    deviceInfo: String?,
): String {
    val trimmedTitle = title.trim()
    val formattedTitle = when {
        trimmedTitle.isEmpty() -> ""
        trimmedTitle.startsWith("[") -> trimmedTitle
        else -> "${category.titlePrefix}$trimmedTitle"
    }

    val trimmedDescription = description.trim()
    val trimmedEnv = deviceInfo?.trim().orEmpty()
    val envSection = if (trimmedEnv.isNotEmpty()) "### Environment\n$trimmedEnv" else ""
    val body = buildIssueBody(trimmedDescription, envSection)

    val params = buildList {
        if (formattedTitle.isNotEmpty()) {
            add("title=${encodeQueryParam(formattedTitle)}")
        }
        add("labels=${encodeQueryParam(category.githubLabel)}")
        if (body.isNotEmpty()) {
            add("body=${encodeQueryParam(body)}")
        }
    }.joinToString("&")

    return "$GITHUB_URL/issues/new?$params"
}

private fun buildIssueBody(description: String, envSection: String): String {
    if (envSection.isEmpty()) {
        return if (description.length <= MAX_ISSUE_BODY_LENGTH) {
            description
        } else {
            description.take((MAX_ISSUE_BODY_LENGTH - ISSUE_TRUNCATION_SUFFIX.length).coerceAtLeast(0)) +
                ISSUE_TRUNCATION_SUFFIX
        }
    }

    if (description.isEmpty()) {
        return envSection.take(MAX_ISSUE_BODY_LENGTH)
    }

    val separator = "\n\n"
    val full = "$description$separator$envSection"
    if (full.length <= MAX_ISSUE_BODY_LENGTH) return full

    val reserved = separator.length + envSection.length + ISSUE_TRUNCATION_SUFFIX.length
    val maxDescriptionLength = MAX_ISSUE_BODY_LENGTH - reserved
    return if (maxDescriptionLength > 0) {
        description.take(maxDescriptionLength) + ISSUE_TRUNCATION_SUFFIX + separator + envSection
    } else {
        full.take((MAX_ISSUE_BODY_LENGTH - ISSUE_TRUNCATION_SUFFIX.length).coerceAtLeast(0)) +
            ISSUE_TRUNCATION_SUFFIX
    }
}

private fun encodeQueryParam(value: String): String =
    URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

private fun buildIssueEnvironmentInfo(): String = buildString {
    appendLine("- App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    appendLine("- Commit SHA: ${BuildConfig.COMMIT_SHA}")
    appendLine("- Build type: ${BuildConfig.BUILD_TYPE}")
    appendLine("- Android version: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    append("- Device: ${listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }.joinToString(" ")}")
}

private fun copyDebugInfo(context: Context) {
    val deviceInfo = CrashLogUtil(context).getDebugInfo()
    if (deviceInfo.isBlank()) return
    try {
        val clipboard = context.getSystemService<ClipboardManager>()!!
        clipboard.setPrimaryClip(ClipData.newPlainText("Debug information", deviceInfo))
        context.toast("Debug info copied")
    } catch (e: Throwable) {
        context.logcat(LogPriority.ERROR, e)
        context.toast(MR.strings.clipboard_copy_error)
    }
}

object AboutScreen : Screen() {

    @Composable
    override fun Content() {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val uriHandler = LocalUriHandler.current
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        var isCheckingUpdates by remember { mutableStateOf(false) }
        var showIssueDialog by remember { mutableStateOf(false) }
        var showPrivacyDialog by remember { mutableStateOf(false) }
        val basePreferences = remember { Injekt.get<BasePreferences>() }
        val autoCheckPref = remember(basePreferences) { basePreferences.autoCheckAppUpdates() }
        val autoCheckEnabled by autoCheckPref.changes().collectAsState(initial = autoCheckPref.get())
        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = CinematicTheme.colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_about),
                    navigateUp = handleBack?.let { { it() } },
                    scrollBehavior = scrollBehavior,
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
                    AboutHeroCard(
                        versionText = getVersionName(withBuildDate = true),
                        onCopyDebugInfo = { copyDebugInfo(context) },
                    )

                    val updateRows = buildList<@Composable () -> Unit> {
                        if (updaterEnabled) {
                            add {
                                AboutStatusActionRow(
                                    title = stringResource(MR.strings.check_for_updates),
                                    description = "Check GitHub Releases for a newer build",
                                    icon = Icons.Outlined.SystemUpdate,
                                    inProgress = isCheckingUpdates,
                                    onClick = {
                                        if (!isCheckingUpdates) {
                                            scope.launch {
                                                isCheckingUpdates = true
                                                checkVersion(
                                                    context = context,
                                                    onAvailableUpdate = { result ->
                                                        navigator.push(
                                                            NewUpdateScreen(
                                                                versionName = result.release.version,
                                                                changelogInfo = result.release.info,
                                                                releaseLink = result.release.releaseLink,
                                                                downloadLink = result.release.downloadLink,
                                                                publishedAt = result.release.publishedAt,
                                                            ),
                                                        )
                                                    },
                                                    onFinish = {
                                                        isCheckingUpdates = false
                                                    },
                                                )
                                            }
                                        }
                                    },
                                )
                            }
                            add {
                                AboutSwitchRow(
                                    title = "Check for updates automatically",
                                    description = "Check GitHub Releases once a day when online",
                                    icon = Icons.Outlined.Autorenew,
                                    checked = autoCheckEnabled,
                                    onCheckedChange = { enabled ->
                                        autoCheckPref.set(enabled)
                                        AppUpdateJob.setupTask(context, enabled = enabled)
                                    },
                                )
                            }
                        }

                        if (!BuildConfig.DEBUG) {
                            add {
                                SettingsActionRow(
                                    title = stringResource(MR.strings.whats_new),
                                    description = "View release notes on GitHub",
                                    icon = Icons.Outlined.NewReleases,
                                    onClick = { uriHandler.openUri(RELEASE_URL) },
                                )
                            }
                        }

                        add {
                            SettingsActionRow(
                                title = "Backup, restore and cache",
                                description = "Manage library backups, exports and storage",
                                icon = Icons.Outlined.Backup,
                                onClick = { navigator.push(SettingsDataScreen) },
                            )
                        }

                        if (isUpdatePreviewAvailable()) {
                            add {
                                SettingsActionRow(
                                    title = "Preview update screen",
                                    description = "View sample release notes without downloading an APK",
                                    icon = Icons.Outlined.Preview,
                                    onClick = { navigator.push(createPreviewUpdateScreen()) },
                                )
                            }
                        }
                    }

                    AboutSectionLabel("Updates & Data")
                    SettingsGroup {
                        updateRows.forEachIndexed { index, row ->
                            if (index > 0) SettingsRowDivider()
                            row()
                        }
                    }

                    AboutSectionLabel("Community & Legal")
                    SettingsGroup {
                        SettingsActionRow(
                            title = "Report an issue / Contribute",
                            description = "Open a pre-filled issue on GitHub",
                            icon = Icons.Outlined.BugReport,
                            onClick = { showIssueDialog = true },
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            title = stringResource(MR.strings.privacy_policy),
                            description = "How Yakusoku keeps your data local",
                            icon = Icons.Outlined.PrivacyTip,
                            onClick = { showPrivacyDialog = true },
                        )
                        SettingsRowDivider()
                        SettingsActionRow(
                            title = stringResource(MR.strings.licenses),
                            description = "Aniyomi, Mihon and open-source libraries",
                            icon = Icons.Outlined.Description,
                            onClick = { navigator.push(OpenSourceLicensesScreen()) },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AboutLinkPill(
                            label = stringResource(MR.strings.website),
                            icon = Icons.Outlined.Public,
                            modifier = Modifier.weight(1f),
                            onClick = { uriHandler.openUri(WEBSITE_URL) },
                        )
                        AboutLinkPill(
                            label = "GitHub",
                            icon = CustomIcons.Github,
                            modifier = Modifier.weight(1f),
                            onClick = { uriHandler.openUri(GITHUB_URL) },
                        )
                    }

                    Text(
                        text = "Built on Aniyomi & Mihon · Apache License 2.0",
                        style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 12.dp),
                    )
                }
            }
        }

        if (showIssueDialog) {
            IssueComposerDialog(
                onDismiss = { showIssueDialog = false },
                onSubmit = { url ->
                    showIssueDialog = false
                    uriHandler.openUri(url)
                },
            )
        }

        if (showPrivacyDialog) {
            PrivacySummaryDialog(
                onDismiss = { showPrivacyDialog = false },
                onViewRepo = {
                    showPrivacyDialog = false
                    uriHandler.openUri(GITHUB_URL)
                },
            )
        }
    }

    /**
     * Checks version and shows a user prompt if an update is available.
     */
    private suspend fun checkVersion(
        context: Context,
        onAvailableUpdate: (GetApplicationRelease.Result.NewUpdate) -> Unit,
        onFinish: () -> Unit,
    ) {
        val updateChecker = AppUpdateChecker()
        withUIContext {
            try {
                when (
                    val result = withIOContext {
                        updateChecker.checkForUpdate(
                            context,
                            forceCheck = true,
                        )
                    }
                ) {
                    is GetApplicationRelease.Result.NewUpdate -> {
                        onAvailableUpdate(result)
                    }
                    is GetApplicationRelease.Result.NoNewUpdate -> {
                        context.toast(MR.strings.update_check_no_new_updates)
                    }
                    is GetApplicationRelease.Result.NoReleases -> {
                        context.toast("No releases available yet")
                    }
                    is GetApplicationRelease.Result.OsTooOld -> {
                        context.toast(MR.strings.update_check_eol)
                    }
                }
            } catch (e: Exception) {
                context.toast(e.message)
                context.logcat(LogPriority.ERROR, e)
            } finally {
                onFinish()
            }
        }
    }

    fun getVersionName(withBuildDate: Boolean): String {
        return when {
            BuildConfig.DEBUG -> {
                "Debug ${BuildConfig.COMMIT_SHA}".let {
                    if (withBuildDate) {
                        "$it (${getFormattedBuildTime()})"
                    } else {
                        it
                    }
                }
            }
            isPreviewBuildType -> {
                "Preview r${BuildConfig.COMMIT_COUNT}".let {
                    if (withBuildDate) {
                        "$it (${BuildConfig.COMMIT_SHA}, ${getFormattedBuildTime()})"
                    } else {
                        "$it (${BuildConfig.COMMIT_SHA})"
                    }
                }
            }
            else -> {
                "Stable ${BuildConfig.VERSION_NAME}".let {
                    if (withBuildDate) {
                        "$it (${getFormattedBuildTime()})"
                    } else {
                        it
                    }
                }
            }
        }
    }

    internal fun isUpdatePreviewAvailable(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        buildType != "release"

    internal fun createPreviewUpdateScreen(): NewUpdateScreen = NewUpdateScreen(
        versionName = "v1.0.0",
        changelogInfo = """
            ## Highlights
            - Redesigned 4-step local-first onboarding with encrypted profile import
            - Unified Extension Hub layout across Anime and Manga
            - Live-themed GitHub Releases updater with in-app progress tracking

            ## Fixes
            - Improved reduced-motion support across screens and dialogs
            - Better local personalization defaults with full toggle control
        """.trimIndent(),
        releaseLink = RELEASE_URL,
        downloadLink = "",
        publishedAt = "2026-12-22T10:00:00Z",
        previewMode = true,
        currentVersionOverride = "0.18.2.1",
    )

    internal fun getFormattedBuildTime(): String {
        return try {
            LocalDateTime.ofInstant(
                Instant.parse(BuildConfig.BUILD_TIME),
                ZoneId.systemDefault(),
            )
                .toDateTimestampString(
                    UiPreferences.dateFormat(
                        Injekt.get<UiPreferences>().dateFormat().get(),
                    ),
                )
        } catch (e: Exception) {
            BuildConfig.BUILD_TIME
        }
    }
}

@Composable
internal fun AboutHeroCard(
    versionText: String,
    onCopyDebugInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTheme.colors.surface,
        border = BorderStroke(1.dp, CinematicTheme.colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            YakusokuBrand()
            Text(
                text = "Free, open-source, local-first Anime & Manga",
                style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextSecondary),
                textAlign = TextAlign.Center,
            )
            Surface(
                shape = CinematicTokens.ShapePill,
                color = CinematicTheme.colors.elevatedSurface,
                border = BorderStroke(1.dp, CinematicTheme.colors.divider),
                modifier = Modifier.cinematicCardAction(
                    label = "Copy debug info",
                    onClick = onCopyDebugInfo,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = versionText,
                        style = CinematicTokens.LabelMediumStyle.copy(
                            color = CinematicTokens.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = null,
                        tint = CinematicTheme.colors.accent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutSectionLabel(title: String) {
    Text(
        text = title,
        style = CinematicTokens.LabelMediumStyle.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = CinematicTheme.colors.accent,
        modifier = Modifier
            .padding(top = 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun AboutStatusActionRow(
    title: String,
    description: String,
    icon: ImageVector,
    inProgress: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .cinematicCardAction(title, onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = CinematicTokens.TextSecondary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = CinematicTokens.TextPrimary,
                ),
            )
            if (description.isNotBlank()) {
                Text(
                    description,
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
        AnimatedVisibility(visible = inProgress) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = CinematicTheme.colors.accent,
            )
        }
        if (!inProgress) {
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = CinematicTokens.TextSecondary)
        }
    }
}

@Composable
private fun AboutSwitchRow(
    title: String,
    description: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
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
        Icon(icon, null, Modifier.size(21.dp), tint = CinematicTokens.TextSecondary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = CinematicTokens.TextPrimary,
                ),
            )
            Text(
                description,
                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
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
private fun AboutLinkPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .cinematicCardAction(label, onClick),
        shape = CinematicTokens.ShapePill,
        color = CinematicTheme.colors.surface,
        border = BorderStroke(1.dp, CinematicTheme.colors.divider),
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CinematicTheme.colors.accent,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = CinematicTokens.LabelLargeStyle.copy(
                    color = CinematicTokens.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun IssueComposerDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var category by remember { mutableStateOf(IssueCategory.BUG) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var includeDeviceInfo by remember { mutableStateOf(true) }
    val canSubmit = title.isNotBlank() || description.isNotBlank()

    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Report an issue / Contribute",
        icon = Icons.Outlined.BugReport,
        confirmText = "Open on GitHub",
        confirmEnabled = canSubmit,
        onConfirm = {
            val envInfo = if (includeDeviceInfo) buildIssueEnvironmentInfo() else null
            onSubmit(
                buildGitHubIssueUrl(
                    category = category,
                    title = title,
                    description = description,
                    deviceInfo = envInfo,
                ),
            )
        },
        dismissText = "Cancel",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IssueCategory.entries.forEach { option ->
                    CinematicFilterChip(
                        selected = category == option,
                        onClick = { category = option },
                        label = option.chipLabel,
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                placeholder = { Text("Short summary") },
                singleLine = true,
                colors = cinematicOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                placeholder = { Text("Describe what happened or what you'd like to improve…") },
                minLines = 4,
                maxLines = 8,
                colors = cinematicOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = includeDeviceInfo,
                        role = Role.Switch,
                        onValueChange = { includeDeviceInfo = it },
                    )
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Include app & device info",
                    style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextPrimary),
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = includeDeviceInfo,
                    onCheckedChange = null,
                    colors = cinematicSwitchColors(),
                )
            }

            Text(
                text = "Opens GitHub with your report pre-filled so you can review and submit.",
                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                modifier = Modifier.alpha(0.9f),
            )
        }
    }
}

@Composable
private fun PrivacySummaryDialog(
    onDismiss: () -> Unit,
    onViewRepo: () -> Unit,
) {
    KineticDialog(
        onDismissRequest = onDismiss,
        title = "Privacy policy",
        icon = Icons.Outlined.PrivacyTip,
        confirmText = "View Repo",
        onConfirm = onViewRepo,
        dismissText = "Close",
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrivacyPoint(
                heading = "100% On-Device",
                body = "No Yakusoku accounts, cloud sync servers, analytics, crash telemetry, or ad SDKs.",
            )
            PrivacyPoint(
                heading = "Local Personalization (YTIE)",
                body = "Watch/reading preferences and recommendations stay strictly on your device " +
                    "and can be paused or wiped anytime in Settings.",
            )
            PrivacyPoint(
                heading = "Third-Party Requests",
                body = "Only direct requests you initiate (AniList metadata/tracking if linked, " +
                    "user-added extension repositories/sources, and optional GitHub Releases update checks).",
            )
            PrivacyPoint(
                heading = "Encrypted Backups",
                body = "Profile exports use local password-protected AES-256-GCM encryption.",
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun PrivacyPoint(
    heading: String,
    body: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = heading,
            style = CinematicTokens.BodyLargeStyle.copy(
                color = CinematicTokens.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Text(
            text = body,
            style = CinematicTokens.BodyMediumStyle.copy(
                color = CinematicTokens.TextSecondary,
                lineHeight = 20.sp,
            ),
        )
    }
}
