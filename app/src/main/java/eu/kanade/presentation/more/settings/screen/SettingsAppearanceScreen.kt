package eu.kanade.presentation.more.settings.screen

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TabletAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AnimationIntensity
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle
import eu.kanade.domain.ui.model.StartScreen
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.setAppCompatDelegateThemeMode
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.more.settings.screen.appearance.AppLanguageScreen
import eu.kanade.presentation.more.settings.widget.AppThemeModePreferenceWidget
import eu.kanade.presentation.theme.CinematicAppearance
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicRadioColors
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.theme.resolveCinematicAccentColors
import eu.kanade.presentation.theme.resolveCinematicAppearance
import eu.kanade.presentation.theme.resolveCinematicSurfaceColors
import eu.kanade.presentation.theme.resolveDynamicAccentPrimary
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

internal fun formatThemeModePillLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "Theme: System"
    ThemeMode.LIGHT -> "Theme: Light"
    ThemeMode.DARK -> "Theme: Dark"
}

internal fun formatDateFormatPreview(
    pattern: String,
    date: LocalDate,
    defaultLabel: String = "Default",
): String {
    val formattedDate = UiPreferences.dateFormat(pattern).format(date)
    return "${pattern.ifEmpty { defaultLabel }} ($formattedDate)"
}

internal fun formatAnimationIntensityLabel(intensity: AnimationIntensity): String = when (intensity) {
    AnimationIntensity.FULL -> "Full"
    AnimationIntensity.BALANCED -> "Balanced"
    AnimationIntensity.MINIMAL -> "Minimal"
}

internal fun formatAnimationIntensityDescription(intensity: AnimationIntensity): String = when (intensity) {
    AnimationIntensity.FULL -> "Full (Fluid spring physics & elastic gestures)"
    AnimationIntensity.BALANCED -> "Balanced (Standard transitions)"
    AnimationIntensity.MINIMAL -> "Minimal (Instant & reduced motion)"
}

object SettingsAppearanceScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_appearance

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator.takeIf { it.canPop }?.let {
            {
                it.pop()
                Unit
            }
        }

        val uiPreferences = remember { Injekt.get<UiPreferences>() }
        val themeModePref = remember(uiPreferences) { uiPreferences.themeMode() }
        val accentPref = remember(uiPreferences) { uiPreferences.cinematicAccent() }
        val surfacePref = remember(uiPreferences) { uiPreferences.cinematicSurfaceStyle() }
        val cornerPref = remember(uiPreferences) { uiPreferences.cinematicCornerStyle() }
        val motionPref = remember(uiPreferences) { uiPreferences.cinematicMotionStyle() }
        val adaptiveCoverAccentPref = remember(uiPreferences) { uiPreferences.adaptiveCoverAccent() }
        val animationIntensityPref = remember(uiPreferences) { uiPreferences.animationIntensity() }
        val tabletUiModePref = remember(uiPreferences) { uiPreferences.tabletUiMode() }
        val startScreenPref = remember(uiPreferences) { uiPreferences.startScreen() }
        val dateFormatPref = remember(uiPreferences) { uiPreferences.dateFormat() }
        val relativeTimePref = remember(uiPreferences) { uiPreferences.relativeTime() }

        val themeMode by themeModePref.collectAsState()
        val accent by accentPref.collectAsState()
        val surfaceStyle by surfacePref.collectAsState()
        val cornerStyle by cornerPref.collectAsState()
        val motionStyle by motionPref.collectAsState()
        val adaptiveCoverAccent by adaptiveCoverAccentPref.collectAsState()
        val animationIntensity by animationIntensityPref.collectAsState()
        val tabletUiMode by tabletUiModePref.collectAsState()
        val startScreen by startScreenPref.collectAsState()
        val dateFormat by dateFormatPref.collectAsState()
        val relativeTime by relativeTimePref.collectAsState()

        val isDark = when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
        val dynamicPrimary = resolveDynamicAccentPrimary(isDark)
        val previewAppearance = remember(accent, surfaceStyle, cornerStyle, motionStyle, dynamicPrimary, isDark) {
            resolveCinematicAppearance(
                accent = accent,
                surfaceStyle = surfaceStyle,
                cornerStyle = cornerStyle,
                motionStyle = motionStyle,
                dynamicPrimary = dynamicPrimary,
                isDark = isDark,
            )
        }
        val showDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val accents = remember(showDynamic) {
            if (showDynamic) {
                CinematicAccent.entries
            } else {
                CinematicAccent.entries.filterNot { it == CinematicAccent.DYNAMIC }
            }
        }

        val now = remember { LocalDate.now() }
        val defaultLabel = stringResource(MR.strings.label_default)
        val formattedNow = remember(dateFormat, now) {
            UiPreferences.dateFormat(dateFormat).format(now)
        }
        val currentLanguageTag = remember {
            AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag().orEmpty()
        }
        val currentLanguageLabel = remember(currentLanguageTag, defaultLabel) {
            if (currentLanguageTag.isEmpty()) {
                defaultLabel
            } else {
                LocaleHelper.getLocalizedDisplayName(currentLanguageTag).ifBlank { defaultLabel }
            }
        }

        var showAnimationIntensityDialog by remember { mutableStateOf(false) }
        var showTabletUiDialog by remember { mutableStateOf(false) }
        var showStartScreenDialog by remember { mutableStateOf(false) }
        var showDateFormatDialog by remember { mutableStateOf(false) }

        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_appearance),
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
                        .consumeWindowInsets(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(
                            start = CinematicTokens.OuterMarginPhone,
                            end = CinematicTokens.OuterMarginPhone,
                            top = 12.dp,
                            bottom = 24.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AppearanceOverviewCard(
                        themeMode = themeMode,
                        appearance = previewAppearance,
                        onResetDefaults = {
                            accentPref.set(CinematicAccent.CHAMPAGNE_GOLD)
                            surfacePref.set(CinematicSurfaceStyle.OBSIDIAN_NOIR)
                            cornerPref.set(CinematicCornerStyle.SOFT)
                            motionPref.set(CinematicMotionStyle.FLUID)
                        },
                    )

                    AppearanceSectionLabel(stringResource(MR.strings.pref_category_theme))
                    SettingsGroup {
                        AppearanceControlBlock(label = stringResource(MR.strings.pref_app_theme)) {
                            SegmentedAppearanceSelector(
                                options = ThemeModeOrder,
                                selected = themeMode,
                                labelOf = {
                                    when (it) {
                                        ThemeMode.SYSTEM -> "System"
                                        ThemeMode.LIGHT -> "Light"
                                        ThemeMode.DARK -> "Dark"
                                    }
                                },
                                accent = previewAppearance.colors.accent,
                                onAccent = previewAppearance.colors.onAccent,
                                textSecondary = previewAppearance.colors.textSecondary,
                                surface = previewAppearance.colors.elevatedSurface,
                                divider = previewAppearance.colors.divider,
                                shape = previewAppearance.shapes.pill,
                                onSelect = { mode ->
                                    themeModePref.set(mode)
                                    setAppCompatDelegateThemeMode(mode)
                                },
                            )
                        }
                        SettingsRowDivider()
                        AppearanceControlBlock(
                            label = "Accent Palette",
                            horizontalContentPadding = 0.dp,
                        ) {
                            LazyRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectableGroup(),
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(accents, key = { it.name }) { option ->
                                    AccentSwatchItem(
                                        accent = option,
                                        dynamicPrimary = dynamicPrimary,
                                        isDark = previewAppearance.colors.isDark,
                                        selected = previewAppearance.accent == option,
                                        onClick = { accentPref.set(option) },
                                    )
                                }
                            }
                        }
                        SettingsRowDivider()
                        AppearanceControlBlock(label = "Surface Depth") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .selectableGroup(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CinematicSurfaceStyle.entries.forEach { style ->
                                    SurfaceStyleCard(
                                        style = style,
                                        isDark = previewAppearance.colors.isDark,
                                        selected = previewAppearance.surfaceStyle == style,
                                        accentColor = previewAppearance.colors.accent,
                                        cornerShape = previewAppearance.shapes.medium,
                                        onClick = { surfacePref.set(style) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        SettingsRowDivider()
                        AppearanceControlBlock(label = "Corner Curves") {
                            SegmentedAppearanceSelector(
                                options = CinematicCornerStyle.entries,
                                selected = previewAppearance.cornerStyle,
                                labelOf = { it.label },
                                accent = previewAppearance.colors.accent,
                                onAccent = previewAppearance.colors.onAccent,
                                textSecondary = previewAppearance.colors.textSecondary,
                                surface = previewAppearance.colors.elevatedSurface,
                                divider = previewAppearance.colors.divider,
                                shape = previewAppearance.shapes.pill,
                                onSelect = { cornerPref.set(it) },
                            )
                        }
                        SettingsRowDivider()
                        AppearanceSwitchRow(
                            title = "Adaptive Cover Accent",
                            subtitle = "Subtly tint anime and manga detail screens from their cover art",
                            icon = Icons.Outlined.AutoAwesome,
                            checked = adaptiveCoverAccent,
                            onCheckedChange = { adaptiveCoverAccentPref.set(it) },
                        )
                    }

                    AppearanceSectionLabel("Motion & Effects")
                    SettingsGroup {
                        AppearanceControlBlock(label = "Motion Style") {
                            SegmentedAppearanceSelector(
                                options = CinematicMotionStyle.entries,
                                selected = previewAppearance.motionStyle,
                                labelOf = { it.label },
                                accent = previewAppearance.colors.accent,
                                onAccent = previewAppearance.colors.onAccent,
                                textSecondary = previewAppearance.colors.textSecondary,
                                surface = previewAppearance.colors.elevatedSurface,
                                divider = previewAppearance.colors.divider,
                                shape = previewAppearance.shapes.pill,
                                onSelect = { motionPref.set(it) },
                            )
                        }
                        SettingsRowDivider()
                        AppearanceValueRow(
                            title = "Animation Intensity",
                            subtitle = formatAnimationIntensityDescription(animationIntensity),
                            icon = Icons.Outlined.Animation,
                            valueText = formatAnimationIntensityLabel(animationIntensity),
                            onClick = { showAnimationIntensityDialog = true },
                        )
                    }

                    AppearanceSectionLabel(stringResource(MR.strings.pref_category_display))
                    SettingsGroup {
                        AppearanceNavigationRow(
                            title = stringResource(MR.strings.pref_app_language),
                            subtitle = currentLanguageLabel,
                            icon = Icons.Outlined.Language,
                            onClick = { navigator.push(AppLanguageScreen()) },
                        )
                        SettingsRowDivider()
                        AppearanceValueRow(
                            title = stringResource(MR.strings.pref_tablet_ui_mode),
                            subtitle = "Adjust layout behavior on wide screens",
                            icon = Icons.Outlined.TabletAndroid,
                            valueText = stringResource(tabletUiMode.titleRes),
                            onClick = { showTabletUiDialog = true },
                        )
                        SettingsRowDivider()
                        AppearanceValueRow(
                            title = stringResource(AYMR.strings.pref_start_screen),
                            subtitle = "Choose which tab opens on launch",
                            icon = Icons.Outlined.Home,
                            valueText = stringResource(startScreen.titleRes),
                            onClick = { showStartScreenDialog = true },
                        )
                        SettingsRowDivider()
                        AppearanceValueRow(
                            title = stringResource(MR.strings.pref_date_format),
                            subtitle = formatDateFormatPreview(dateFormat, now, defaultLabel),
                            icon = Icons.Outlined.CalendarToday,
                            valueText = formattedNow,
                            onClick = { showDateFormatDialog = true },
                        )
                        SettingsRowDivider()
                        AppearanceSwitchRow(
                            title = stringResource(MR.strings.pref_relative_format),
                            subtitle = stringResource(
                                MR.strings.pref_relative_format_summary,
                                stringResource(MR.strings.relative_time_today),
                                formattedNow,
                            ),
                            icon = Icons.Outlined.Schedule,
                            checked = relativeTime,
                            onCheckedChange = { relativeTimePref.set(it) },
                        )
                    }
                }
            }
        }

        if (showAnimationIntensityDialog) {
            AppearanceRadioDialog(
                title = "Animation Intensity",
                icon = Icons.Outlined.Animation,
                options = AnimationIntensity.entries.map { it to formatAnimationIntensityDescription(it) },
                selected = animationIntensity,
                onSelect = {
                    showAnimationIntensityDialog = false
                    animationIntensityPref.set(it)
                },
                onDismiss = { showAnimationIntensityDialog = false },
            )
        }

        if (showTabletUiDialog) {
            AppearanceRadioDialog(
                title = stringResource(MR.strings.pref_tablet_ui_mode),
                icon = Icons.Outlined.TabletAndroid,
                options = TabletUiMode.entries.map { it to stringResource(it.titleRes) },
                selected = tabletUiMode,
                onSelect = { selected ->
                    showTabletUiDialog = false
                    if (selected != tabletUiMode) {
                        tabletUiModePref.set(selected)
                        context.toast(MR.strings.requires_app_restart)
                    }
                },
                onDismiss = { showTabletUiDialog = false },
            )
        }

        if (showStartScreenDialog) {
            AppearanceRadioDialog(
                title = stringResource(AYMR.strings.pref_start_screen),
                icon = Icons.Outlined.Home,
                options = StartScreen.entries.map { it to stringResource(it.titleRes) },
                selected = startScreen,
                onSelect = { selected ->
                    showStartScreenDialog = false
                    if (selected != startScreen) {
                        startScreenPref.set(selected)
                        context.toast(MR.strings.requires_app_restart)
                    }
                },
                onDismiss = { showStartScreenDialog = false },
            )
        }

        if (showDateFormatDialog) {
            AppearanceRadioDialog(
                title = stringResource(MR.strings.pref_date_format),
                icon = Icons.Outlined.CalendarToday,
                options = DateFormats.map { pattern ->
                    pattern to formatDateFormatPreview(pattern, now, defaultLabel)
                },
                selected = dateFormat,
                onSelect = { selected ->
                    showDateFormatDialog = false
                    dateFormatPref.set(selected)
                },
                onDismiss = { showDateFormatDialog = false },
            )
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val uiPreferences = remember { Injekt.get<UiPreferences>() }

        return listOf(
            getThemeGroup(uiPreferences = uiPreferences),
            getMotionGroup(uiPreferences = uiPreferences),
            getDisplayGroup(uiPreferences = uiPreferences),
        )
    }

    @Composable
    private fun getThemeGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val themeModePref = uiPreferences.themeMode()
        val themeMode by themeModePref.collectAsState()

        val accentPref = uiPreferences.cinematicAccent()
        val surfacePref = uiPreferences.cinematicSurfaceStyle()
        val cornerPref = uiPreferences.cinematicCornerStyle()
        val motionPref = uiPreferences.cinematicMotionStyle()

        val accent by accentPref.collectAsState()
        val surfaceStyle by surfacePref.collectAsState()
        val cornerStyle by cornerPref.collectAsState()
        val motionStyle by motionPref.collectAsState()
        val isDark = when (themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
        }
        val dynamicPrimary = resolveDynamicAccentPrimary(isDark)
        val appearance = remember(accent, surfaceStyle, cornerStyle, motionStyle, dynamicPrimary, isDark) {
            resolveCinematicAppearance(
                accent = accent,
                surfaceStyle = surfaceStyle,
                cornerStyle = cornerStyle,
                motionStyle = motionStyle,
                dynamicPrimary = dynamicPrimary,
                isDark = isDark,
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_theme),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.pref_app_theme),
                ) {
                    AppThemeModePreferenceWidget(
                        value = themeMode,
                        onItemClick = {
                            themeModePref.set(it)
                            setAppCompatDelegateThemeMode(it)
                        },
                    )
                },
                Preference.PreferenceItem.CustomPreference(
                    title = "Appearance customizer",
                ) {
                    CinematicAppearanceCustomizer(
                        appearance = appearance,
                        dynamicPrimary = dynamicPrimary,
                        onSelectAccent = { accentPref.set(it) },
                        onSelectSurface = { surfacePref.set(it) },
                        onSelectCorner = { cornerPref.set(it) },
                        onSelectMotion = { motionPref.set(it) },
                        onResetDefaults = {
                            accentPref.set(CinematicAccent.CHAMPAGNE_GOLD)
                            surfacePref.set(CinematicSurfaceStyle.OBSIDIAN_NOIR)
                            cornerPref.set(CinematicCornerStyle.SOFT)
                            motionPref.set(CinematicMotionStyle.FLUID)
                        },
                    )
                },
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.adaptiveCoverAccent(),
                    title = "Adaptive Cover Accent",
                    subtitle = "Subtly tint anime and manga detail screens from their cover art",
                ),
            ),
        )
    }

    @Composable
    private fun getMotionGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = "Motion & Visual Effects",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.animationIntensity(),
                    entries = AnimationIntensity.entries
                        .associateWith { formatAnimationIntensityDescription(it) }
                        .toImmutableMap(),
                    title = "Animation Intensity",
                    subtitle = "%s",
                ),
            ),
        )
    }

    @Composable
    private fun getDisplayGroup(
        uiPreferences: UiPreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow

        val now = remember { LocalDate.now() }
        val defaultLabel = stringResource(MR.strings.label_default)

        val dateFormat by uiPreferences.dateFormat().collectAsState()
        val formattedNow = remember(dateFormat, now) {
            UiPreferences.dateFormat(dateFormat).format(now)
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_app_language),
                    onClick = { navigator.push(AppLanguageScreen()) },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.tabletUiMode(),
                    entries = TabletUiMode.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_tablet_ui_mode),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.startScreen(),
                    entries = StartScreen.entries
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(AYMR.strings.pref_start_screen),
                    onValueChanged = {
                        context.toast(MR.strings.requires_app_restart)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = uiPreferences.dateFormat(),
                    entries = DateFormats
                        .associateWith { formatDateFormatPreview(it, now, defaultLabel) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_date_format),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.relativeTime(),
                    title = stringResource(MR.strings.pref_relative_format),
                    subtitle = stringResource(
                        MR.strings.pref_relative_format_summary,
                        stringResource(MR.strings.relative_time_today),
                        formattedNow,
                    ),
                ),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceOverviewCard(
    themeMode: ThemeMode,
    appearance: CinematicAppearance,
    onResetDefaults: () -> Unit,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTheme.shapes.groupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppearanceStatusPill(
                        text = formatThemeModePillLabel(themeMode),
                        highlighted = false,
                    )
                    AppearanceStatusPill(
                        text = "Accent: ${appearance.accent.label}",
                        highlighted = true,
                    )
                    AppearanceStatusPill(
                        text = "Surface: ${surfaceLabel(appearance.surfaceStyle, appearance.colors.isDark)}",
                        highlighted = false,
                    )
                }
                if (appearance.isCustomized) {
                    TextButton(
                        onClick = onResetDefaults,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = CinematicTokens.ControlTouchTarget)
                            .testTag("appearance_reset_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = null,
                            tint = appearance.colors.accentText,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Reset to defaults",
                            style = CinematicTokens.LabelMediumStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = appearance.colors.accentText,
                            maxLines = 1,
                        )
                    }
                }
            }

            LiveAppearancePreviewCard(appearance = appearance)
        }
    }
}

@Composable
private fun AppearanceStatusPill(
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
private fun AppearanceSectionLabel(title: String) {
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
private fun AppearanceControlBlock(
    label: String,
    horizontalContentPadding: Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = label,
            style = CinematicTokens.BodyLargeStyle.copy(
                fontWeight = FontWeight.Medium,
                color = CinematicTheme.colors.textPrimary,
            ),
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Box(modifier = Modifier.padding(horizontal = horizontalContentPadding)) {
            content()
        }
    }
}

@Composable
private fun AppearanceNavigationRow(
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
private fun AppearanceValueRow(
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
private fun AppearanceSwitchRow(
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
private fun <T> AppearanceRadioDialog(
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
}

@Composable
internal fun CinematicAppearanceCustomizer(
    appearance: CinematicAppearance,
    dynamicPrimary: Color? = null,
    showDynamic: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    onSelectAccent: (CinematicAccent) -> Unit,
    onSelectSurface: (CinematicSurfaceStyle) -> Unit,
    onSelectCorner: (CinematicCornerStyle) -> Unit,
    onSelectMotion: (CinematicMotionStyle) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accents = remember(showDynamic) {
        if (showDynamic) {
            CinematicAccent.entries
        } else {
            CinematicAccent.entries.filterNot { it == CinematicAccent.DYNAMIC }
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        LiveAppearancePreviewCard(appearance = appearance)

        CustomizerSection(label = "ACCENT PALETTE") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                accents.forEach { option ->
                    AccentSwatchItem(
                        accent = option,
                        dynamicPrimary = dynamicPrimary,
                        isDark = appearance.colors.isDark,
                        selected = appearance.accent == option,
                        onClick = { onSelectAccent(option) },
                    )
                }
            }
        }

        CustomizerSection(label = "SURFACE DEPTH") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CinematicSurfaceStyle.entries.forEach { style ->
                    SurfaceStyleCard(
                        style = style,
                        isDark = appearance.colors.isDark,
                        selected = appearance.surfaceStyle == style,
                        accentColor = appearance.colors.accent,
                        cornerShape = appearance.shapes.medium,
                        onClick = { onSelectSurface(style) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        CustomizerSection(label = "CORNER CURVES") {
            SegmentedAppearanceSelector(
                options = CinematicCornerStyle.entries,
                selected = appearance.cornerStyle,
                labelOf = { it.label },
                accent = appearance.colors.accent,
                onAccent = appearance.colors.onAccent,
                textSecondary = appearance.colors.textSecondary,
                surface = appearance.colors.surface,
                divider = appearance.colors.divider,
                shape = appearance.shapes.pill,
                onSelect = onSelectCorner,
            )
        }

        CustomizerSection(label = "MOTION & ANIMATIONS") {
            SegmentedAppearanceSelector(
                options = CinematicMotionStyle.entries,
                selected = appearance.motionStyle,
                labelOf = { it.label },
                accent = appearance.colors.accent,
                onAccent = appearance.colors.onAccent,
                textSecondary = appearance.colors.textSecondary,
                surface = appearance.colors.surface,
                divider = appearance.colors.divider,
                shape = appearance.shapes.pill,
                onSelect = onSelectMotion,
            )
        }

        if (appearance.isCustomized) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                TextButton(
                    onClick = onResetDefaults,
                    modifier = Modifier
                        .heightIn(min = CinematicTokens.ControlTouchTarget)
                        .testTag("appearance_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        tint = appearance.colors.accentText,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Reset to defaults",
                        style = CinematicTokens.LabelMediumStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = appearance.colors.accentText,
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomizerSection(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = label,
            style = CinematicTokens.OverlineStyle,
            color = CinematicTheme.colors.textSecondary,
        )
        content()
    }
}

@Composable
private fun LiveAppearancePreviewCard(
    appearance: CinematicAppearance,
) {
    val motion = cinematicMotionEnabled() && !appearance.isReducedMotion
    val colorSpec = if (motion) CinematicTokens.selectionFeedbackTween<Color>() else snap()
    val dpSpec = if (motion) CinematicTokens.selectionFeedbackTween<Dp>() else snap()

    val canvas by animateColorAsState(appearance.colors.canvas, colorSpec, label = "previewCanvas")
    val surface by animateColorAsState(appearance.colors.surface, colorSpec, label = "previewSurface")
    val divider by animateColorAsState(appearance.colors.divider, colorSpec, label = "previewDivider")
    val accent by animateColorAsState(appearance.colors.accent, colorSpec, label = "previewAccent")
    val accentText by animateColorAsState(appearance.colors.accentText, colorSpec, label = "previewAccentText")
    val onAccent by animateColorAsState(appearance.colors.onAccent, colorSpec, label = "previewOnAccent")
    val cardRadius by animateDpAsState(appearance.shapes.radiusLarge, dpSpec, label = "previewCardRadius")
    val posterRadius by animateDpAsState(appearance.shapes.radiusPoster, dpSpec, label = "previewPosterRadius")
    val buttonRadius by animateDpAsState(appearance.shapes.radiusMedium, dpSpec, label = "previewButtonRadius")

    val cardShape = RoundedCornerShape(cardRadius)
    val posterShape = RoundedCornerShape(posterRadius)
    val buttonShape = RoundedCornerShape(buttonRadius)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("appearance_preview_card"),
        shape = cardShape,
        color = canvas,
        border = BorderStroke(1.dp, divider),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .aspectRatio(CinematicTokens.PosterAspectRatio)
                        .clip(posterShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.34f),
                                    surface,
                                ),
                            ),
                        )
                        .border(1.dp, divider, posterShape),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(divider),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(0.68f)
                                .background(accent),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "LIVE PREVIEW",
                        style = CinematicTokens.OverlineStyle.copy(fontSize = 10.sp),
                        color = accentText,
                    )
                    Text(
                        text = "${appearance.accent.label} · ${surfaceLabel(
                            appearance.surfaceStyle,
                            appearance.colors.isDark,
                        )}",
                        style = CinematicTokens.AnimeTitleSmallStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = appearance.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${appearance.cornerStyle.label} curves · ${appearance.motionStyle.label} motion",
                        style = CinematicTokens.BodySmallStyle,
                        color = appearance.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = buttonShape,
                        color = accent,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = onAccent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Watch",
                                style = CinematicTokens.LabelMediumStyle.copy(fontWeight = FontWeight.SemiBold),
                                color = onAccent,
                            )
                        }
                    }
                }
            }

            // Mini floating pill nav preview
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                color = surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, divider),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val icons = listOf(
                        Icons.Filled.Home,
                        Icons.Outlined.Explore,
                        Icons.Outlined.CalendarToday,
                        Icons.Outlined.Person,
                    )
                    icons.forEachIndexed { index, icon ->
                        val active = index == 0
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(if (active) accent.copy(alpha = 0.16f) else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (active) accent else appearance.colors.textSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun surfaceLabel(style: CinematicSurfaceStyle, isDark: Boolean): String = if (isDark) {
    style.label
} else {
    when (style) {
        CinematicSurfaceStyle.OBSIDIAN_NOIR -> "Warm Alabaster"
        CinematicSurfaceStyle.AMOLED_BLACK -> "Pure Paper"
        CinematicSurfaceStyle.MIDNIGHT_SLATE -> "Soft Stone"
    }
}

@Composable
private fun AccentSwatchItem(
    accent: CinematicAccent,
    dynamicPrimary: Color?,
    isDark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = resolveCinematicAccentColors(accent, dynamicPrimary, isDark = isDark)
    val ringColor = if (accent == CinematicAccent.CHAMPAGNE_GOLD) {
        palette.accent
    } else if (isDark) {
        Color.White
    } else {
        Color(0xFF16181D)
    }
    Column(
        modifier = Modifier
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "${accent.label} accent" }
            .testTag("accent_swatch_${accent.name}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, ringColor, CircleShape)
                    } else {
                        Modifier.border(1.dp, CinematicTheme.colors.divider, CircleShape)
                    },
                )
                .padding(if (selected) 3.dp else 0.dp)
                .clip(CircleShape)
                .background(palette.accent),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(18.dp),
                )
            } else if (accent == CinematicAccent.DYNAMIC) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = palette.onAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            text = accent.label,
            style = CinematicTokens.LabelTagStyle.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) CinematicTheme.colors.textPrimary else CinematicTheme.colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
private fun SurfaceStyleCard(
    style: CinematicSurfaceStyle,
    isDark: Boolean,
    selected: Boolean,
    accentColor: Color,
    cornerShape: RoundedCornerShape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = resolveCinematicSurfaceColors(style, isDark = isDark)
    val labelPrimary = if (isDark) Color(0xFFF4F3EF) else Color(0xFF16181D)
    val labelSecondary = if (isDark) Color(0xFFA5A6AD) else Color(0xFF565B66)
    Column(
        modifier = modifier
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .clip(cornerShape)
            .background(palette.canvas)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accentColor else palette.divider,
                shape = cornerShape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(10.dp)
            .testTag("surface_option_${style.name}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(palette.surface)
                .border(1.dp, palette.divider, RoundedCornerShape(6.dp)),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(width = 22.dp, height = 6.dp)
                    .clip(CircleShape)
                    .background(if (selected) accentColor else palette.divider),
            )
        }
        Text(
            text = surfaceLabel(style, isDark),
            style = CinematicTokens.LabelMediumStyle.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) labelPrimary else labelSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun <T> SegmentedAppearanceSelector(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    accent: Color,
    onAccent: Color,
    textSecondary: Color,
    surface: Color,
    divider: Color,
    shape: RoundedCornerShape,
    onSelect: (T) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = surface,
        border = BorderStroke(1.dp, divider),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = CinematicTokens.ControlTouchTarget)
                        .clip(shape)
                        .background(if (isSelected) accent else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onSelect(option) }
                        .semantics { this.selected = isSelected }
                        .testTag("segment_${labelOf(option).lowercase()}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(option),
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) onAccent else textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private val ThemeModeOrder = listOf(
    ThemeMode.SYSTEM,
    ThemeMode.LIGHT,
    ThemeMode.DARK,
)

private val DateFormats = listOf(
    "", // Default
    "MM/dd/yy",
    "dd/MM/yy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "MMM dd, yyyy",
)
