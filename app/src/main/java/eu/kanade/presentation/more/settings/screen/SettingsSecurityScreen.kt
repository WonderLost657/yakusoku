package eu.kanade.presentation.more.settings.screen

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
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal fun formatAppLockStatusPill(authSupported: Boolean, useAuth: Boolean): String = when {
    !authSupported -> "Lock unavailable"
    useAuth -> "App Lock: On"
    else -> "App Lock: Off"
}

internal fun formatSecureScreenModeLabel(mode: SecurityPreferences.SecureScreenMode): String = when (mode) {
    SecurityPreferences.SecureScreenMode.ALWAYS -> "Always"
    SecurityPreferences.SecureScreenMode.INCOGNITO -> "Incognito"
    SecurityPreferences.SecureScreenMode.NEVER -> "Never"
}

internal fun formatSecureScreenStatusPill(mode: SecurityPreferences.SecureScreenMode): String = when (mode) {
    SecurityPreferences.SecureScreenMode.ALWAYS -> "Screen: Always"
    SecurityPreferences.SecureScreenMode.INCOGNITO -> "Screen: Incognito"
    SecurityPreferences.SecureScreenMode.NEVER -> "Screen: Off"
}

internal fun formatNotificationPrivacyPill(hideContent: Boolean): String =
    if (hideContent) "Notifications: Private" else "Notifications: Standard"

internal fun formatLockAfterLabel(minutes: Int): String = when (minutes) {
    -1 -> "Never"
    0 -> "Always"
    1 -> "After 1 min"
    else -> "After $minutes mins"
}

internal fun formatSecurityOverviewTitle(
    authSupported: Boolean,
    useAuth: Boolean,
    secureScreen: SecurityPreferences.SecureScreenMode,
): String {
    val appLockOn = authSupported && useAuth
    val secureScreenOn = secureScreen != SecurityPreferences.SecureScreenMode.NEVER
    return when {
        appLockOn && secureScreen == SecurityPreferences.SecureScreenMode.ALWAYS -> "Full protection active"
        appLockOn || secureScreenOn -> "Protection active"
        !authSupported -> "App lock unavailable"
        else -> "Protection is off"
    }
}

internal fun formatSecurityOverviewSubtitle(
    authSupported: Boolean,
    useAuth: Boolean,
    secureScreen: SecurityPreferences.SecureScreenMode,
    hideNotificationContent: Boolean,
): String {
    val appLockOn = authSupported && useAuth
    return when {
        !authSupported && secureScreen == SecurityPreferences.SecureScreenMode.NEVER && !hideNotificationContent ->
            "Set up a device screen lock in Android settings to enable app lock."
        appLockOn && hideNotificationContent ->
            "Biometric lock and private notifications keep your library discreet."
        appLockOn ->
            "Yakusoku asks to unlock before showing your library."
        secureScreen == SecurityPreferences.SecureScreenMode.ALWAYS ->
            "Screenshots and app switcher previews are blocked everywhere."
        secureScreen == SecurityPreferences.SecureScreenMode.INCOGNITO ->
            "Screenshots and app switcher previews are blocked in incognito mode."
        else ->
            "Turn on app lock or screen protection to keep your library private."
    }
}

object SettingsSecurityScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_security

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

        val securityPreferences = remember { Injekt.get<SecurityPreferences>() }
        val authSupported = remember { context.isAuthenticationSupported() }

        val useAuthPref = remember(securityPreferences) { securityPreferences.useAuthenticator() }
        val lockAppAfterPref = remember(securityPreferences) { securityPreferences.lockAppAfter() }
        val hideNotificationContentPref = remember(securityPreferences) {
            securityPreferences.hideNotificationContent()
        }
        val secureScreenPref = remember(securityPreferences) { securityPreferences.secureScreen() }

        val useAuth by useAuthPref.collectAsState()
        val lockAppAfter by lockAppAfterPref.collectAsState()
        val hideNotificationContent by hideNotificationContentPref.collectAsState()
        val secureScreen by secureScreenPref.collectAsState()

        var isAuthenticating by remember { mutableStateOf(false) }
        var showLockAfterDialog by remember { mutableStateOf(false) }
        var showSecureScreenDialog by remember { mutableStateOf(false) }

        val appLockEnabled = authSupported && useAuth
        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()

        fun runAuthenticatedChange(promptTitle: String, onAuthenticated: () -> Unit) {
            if (isAuthenticating) return
            scope.launch {
                isAuthenticating = true
                try {
                    val authenticated = (context as? FragmentActivity)?.authenticate(title = promptTitle) == true
                    if (authenticated) {
                        onAuthenticated()
                    }
                } finally {
                    isAuthenticating = false
                }
            }
        }

        Scaffold(
            containerColor = colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_security),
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
                    SecurityOverviewCard(
                        authSupported = authSupported,
                        useAuth = useAuth,
                        secureScreen = secureScreen,
                        hideNotificationContent = hideNotificationContent,
                    )

                    SecuritySectionLabel("App Lock")
                    SettingsGroup {
                        SecuritySwitchRow(
                            title = stringResource(MR.strings.lock_with_biometrics),
                            subtitle = if (authSupported) {
                                "Require biometrics or device lock to open Yakusoku"
                            } else {
                                "Set up a screen lock in Android settings to enable"
                            },
                            icon = if (authSupported) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
                            checked = useAuth,
                            enabled = authSupported,
                            onCheckedChange = { newValue ->
                                runAuthenticatedChange(
                                    promptTitle = context.stringResource(MR.strings.lock_with_biometrics),
                                ) {
                                    useAuthPref.set(newValue)
                                }
                            },
                        )
                        SettingsRowDivider()
                        SecurityValueRow(
                            title = stringResource(MR.strings.lock_when_idle),
                            subtitle = if (appLockEnabled) {
                                "Choose how soon Yakusoku re-locks in the background"
                            } else {
                                "Enable app lock to configure idle timeout"
                            },
                            icon = Icons.Outlined.Timer,
                            valueText = formatLockAfterLabel(lockAppAfter),
                            enabled = appLockEnabled,
                            onClick = { showLockAfterDialog = true },
                        )
                    }

                    SecuritySectionLabel("Privacy & Screen Protection")
                    SettingsGroup {
                        SecuritySwitchRow(
                            title = stringResource(MR.strings.hide_notification_content),
                            subtitle = "Hide anime and manga titles from Android notifications",
                            icon = Icons.Outlined.NotificationsOff,
                            checked = hideNotificationContent,
                            onCheckedChange = { hideNotificationContentPref.set(it) },
                        )
                        SettingsRowDivider()
                        SecurityValueRow(
                            title = stringResource(MR.strings.secure_screen),
                            subtitle = "Block screenshots and hide previews in app switcher",
                            icon = Icons.Outlined.VisibilityOff,
                            valueText = formatSecureScreenModeLabel(secureScreen),
                            onClick = { showSecureScreenDialog = true },
                        )
                    }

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
                            text = stringResource(MR.strings.secure_screen_summary),
                            style = CinematicTokens.BodySmallStyle.copy(
                                color = colors.textSecondary,
                                lineHeight = 18.sp,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        if (showLockAfterDialog) {
            LockWhenIdleDialog(
                currentValue = lockAppAfter,
                onConfirm = { selected ->
                    showLockAfterDialog = false
                    if (selected != lockAppAfter) {
                        runAuthenticatedChange(
                            promptTitle = context.stringResource(MR.strings.lock_when_idle),
                        ) {
                            lockAppAfterPref.set(selected)
                        }
                    }
                },
                onDismiss = { showLockAfterDialog = false },
            )
        }

        if (showSecureScreenDialog) {
            SecureScreenDialog(
                currentMode = secureScreen,
                onSelect = { mode ->
                    showSecureScreenDialog = false
                    secureScreenPref.set(mode)
                },
                onDismiss = { showSecureScreenDialog = false },
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val securityPreferences = remember { Injekt.get<SecurityPreferences>() }
        val authSupported = remember { context.isAuthenticationSupported() }

        val useAuthPref = securityPreferences.useAuthenticator()
        val useAuth by useAuthPref.collectAsState()

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                preference = useAuthPref,
                title = stringResource(MR.strings.lock_with_biometrics),
                enabled = authSupported,
                onValueChanged = {
                    (context as? FragmentActivity)?.authenticate(
                        title = context.stringResource(MR.strings.lock_with_biometrics),
                    ) == true
                },
            ),
            Preference.PreferenceItem.ListPreference(
                preference = securityPreferences.lockAppAfter(),
                entries = LockAfterValues
                    .associateWith {
                        when (it) {
                            -1 -> stringResource(MR.strings.lock_never)
                            0 -> stringResource(MR.strings.lock_always)
                            else -> pluralStringResource(
                                MR.plurals.lock_after_mins,
                                count = it,
                                it,
                            )
                        }
                    }
                    .toImmutableMap(),
                title = stringResource(MR.strings.lock_when_idle),
                enabled = authSupported && useAuth,
                onValueChanged = {
                    (context as? FragmentActivity)?.authenticate(
                        title = context.stringResource(MR.strings.lock_when_idle),
                    ) == true
                },
            ),
            Preference.PreferenceItem.SwitchPreference(
                preference = securityPreferences.hideNotificationContent(),
                title = stringResource(MR.strings.hide_notification_content),
            ),
            Preference.PreferenceItem.ListPreference(
                preference = securityPreferences.secureScreen(),
                entries = SecurityPreferences.SecureScreenMode.entries
                    .associateWith { stringResource(it.titleRes) }
                    .toImmutableMap(),
                title = stringResource(MR.strings.secure_screen),
            ),
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.secure_screen_summary)),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityOverviewCard(
    authSupported: Boolean,
    useAuth: Boolean,
    secureScreen: SecurityPreferences.SecureScreenMode,
    hideNotificationContent: Boolean,
) {
    val colors = CinematicTheme.colors
    val appLockActive = authSupported && useAuth
    val secureScreenActive = secureScreen != SecurityPreferences.SecureScreenMode.NEVER
    val isProtected = appLockActive || secureScreenActive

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
                            if (isProtected) {
                                colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
                            } else {
                                colors.elevatedSurface
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = if (isProtected) colors.accent else colors.textSecondary,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = formatSecurityOverviewTitle(authSupported, useAuth, secureScreen),
                        style = CinematicTokens.TitleMediumStyle.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatSecurityOverviewSubtitle(
                            authSupported = authSupported,
                            useAuth = useAuth,
                            secureScreen = secureScreen,
                            hideNotificationContent = hideNotificationContent,
                        ),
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
                SecurityStatusPill(
                    text = formatAppLockStatusPill(authSupported, useAuth),
                    highlighted = appLockActive,
                )
                SecurityStatusPill(
                    text = formatSecureScreenStatusPill(secureScreen),
                    highlighted = secureScreenActive,
                )
                SecurityStatusPill(
                    text = formatNotificationPrivacyPill(hideNotificationContent),
                    highlighted = hideNotificationContent,
                )
            }
        }
    }
}

@Composable
private fun SecurityStatusPill(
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
private fun SecuritySectionLabel(title: String) {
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
private fun SecuritySwitchRow(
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
private fun SecurityValueRow(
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
private fun LockWhenIdleDialog(
    currentValue: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedValue by remember(currentValue) { mutableIntStateOf(currentValue) }
    KineticDialog(
        onDismissRequest = onDismiss,
        title = stringResource(MR.strings.lock_when_idle),
        icon = Icons.Outlined.Timer,
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = { onConfirm(selectedValue) },
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        RadioOptionList(
            options = LockAfterValues.map { it to formatLockAfterLabel(it) },
            selected = selectedValue,
            onSelect = { selectedValue = it },
        )
    }
}

@Composable
private fun SecureScreenDialog(
    currentMode: SecurityPreferences.SecureScreenMode,
    onSelect: (SecurityPreferences.SecureScreenMode) -> Unit,
    onDismiss: () -> Unit,
) {
    KineticDialog(
        onDismissRequest = onDismiss,
        title = stringResource(MR.strings.secure_screen),
        icon = Icons.Outlined.VisibilityOff,
        confirmText = null,
        onConfirm = null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        RadioOptionList(
            options = SecurityPreferences.SecureScreenMode.entries.map {
                it to formatSecureScreenModeLabel(it)
            },
            selected = currentMode,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun <T> RadioOptionList(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    val colors = CinematicTheme.colors
    Column(modifier = Modifier.selectableGroup()) {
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

private val LockAfterValues = persistentListOf(
    0, // Always
    1,
    2,
    5,
    10,
    -1, // Never
)
