package eu.kanade.presentation.more.settings.screen

import android.os.Build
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.appearance.AppLanguageScreen
import eu.kanade.presentation.more.settings.widget.AppThemeModePreferenceWidget
import eu.kanade.presentation.theme.CinematicAppearance
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.resolveCinematicAccentColors
import eu.kanade.presentation.theme.resolveCinematicAppearance
import eu.kanade.presentation.theme.resolveCinematicSurfaceColors
import eu.kanade.presentation.theme.resolveDynamicAccentPrimary
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.LocalDate

object SettingsAppearanceScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_appearance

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
                        .associateWith {
                            when (it) {
                                AnimationIntensity.FULL -> "Full (Fluid spring physics & elastic gestures)"
                                AnimationIntensity.BALANCED -> "Balanced (Standard transitions)"
                                AnimationIntensity.MINIMAL -> "Minimal (Instant & reduced motion)"
                            }
                        }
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

        val dateFormat by uiPreferences.dateFormat().collectAsState()
        val formattedNow = remember(dateFormat) {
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
                        .associateWith {
                            val formattedDate = UiPreferences.dateFormat(it).format(now)
                            "${it.ifEmpty { stringResource(MR.strings.label_default) }} ($formattedDate)"
                        }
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
            SegmentedNoirSelector(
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
            SegmentedNoirSelector(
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
            color = CinematicTokens.TextSecondary,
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
    val dpSpec = if (motion) CinematicTokens.selectionFeedbackTween<androidx.compose.ui.unit.Dp>() else snap()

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
            color = if (selected) CinematicTokens.TextPrimary else CinematicTokens.TextSecondary,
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
private fun <T> SegmentedNoirSelector(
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

private val DateFormats = listOf(
    "", // Default
    "MM/dd/yy",
    "dd/MM/yy",
    "yyyy-MM-dd",
    "dd MMM yyyy",
    "MMM dd, yyyy",
)
