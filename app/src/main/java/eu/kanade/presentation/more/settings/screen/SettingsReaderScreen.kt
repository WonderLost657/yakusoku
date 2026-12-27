package eu.kanade.presentation.more.settings.screen

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.ChromeReaderMode
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CenterFocusWeak
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Numbers
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Rotate90DegreesCcw
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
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
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.text.NumberFormat
import kotlin.math.roundToInt

private const val READER_GLOBAL_DEFAULTS_NOTE =
    "Global defaults apply to all manga unless overridden per series inside the reader. " +
        "Color filter and brightness controls live inside the reader settings sheet."

internal enum class ReaderViewerTab(val label: String) {
    PAGED("Paged"),
    WEBTOON("Webtoon"),
}

internal fun defaultViewerLayoutTab(readingModeFlag: Int): ReaderViewerTab {
    return when (ReadingMode.fromPreference(readingModeFlag).type) {
        ReadingMode.ViewerType.Webtoon -> ReaderViewerTab.WEBTOON
        else -> ReaderViewerTab.PAGED
    }
}

internal fun formatReadingModePillText(modeLabel: String): String =
    "Mode: $modeLabel"

internal fun formatReaderThemePillText(themeLabel: String): String =
    "Theme: $themeLabel"

internal fun formatReaderOrientationPillText(orientationLabel: String): String =
    "Orientation: $orientationLabel"

private enum class ReaderDialog {
    DEFAULT_READING_MODE,
    READER_THEME,
    DEFAULT_ORIENTATION,
    DOUBLE_TAP_ANIM_SPEED,
    PAGER_NAV_MODE,
    PAGER_NAV_INVERTED,
    IMAGE_SCALE_TYPE,
    ZOOM_START,
    WEBTOON_NAV_MODE,
    WEBTOON_NAV_INVERTED,
    READER_HIDE_THRESHOLD,
    FLASH_COLOR,
}

object SettingsReaderScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_reader

    @Composable
    override fun Content() {
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator.takeIf { it.canPop }?.let { nav ->
            { nav.pop() }
        }

        val readerPref = remember { Injekt.get<ReaderPreferences>() }
        val numberFormat = remember { NumberFormat.getPercentInstance() }

        // Group 1 — General & Display
        val defaultReadingModePref = remember(readerPref) { readerPref.defaultReadingMode() }
        val readerThemePref = remember(readerPref) { readerPref.readerTheme() }
        val defaultOrientationPref = remember(readerPref) { readerPref.defaultOrientationType() }
        val doubleTapAnimSpeedPref = remember(readerPref) { readerPref.doubleTapAnimSpeed() }
        val fullscreenPref = remember(readerPref) { readerPref.fullscreen() }
        val cutoutShortPref = remember(readerPref) { readerPref.cutoutShort() }
        val keepScreenOnPref = remember(readerPref) { readerPref.keepScreenOn() }
        val showPageNumberPref = remember(readerPref) { readerPref.showPageNumber() }
        val showReadingModePref = remember(readerPref) { readerPref.showReadingMode() }
        val showNavOverlayOnStartPref = remember(readerPref) { readerPref.showNavigationOverlayOnStart() }
        val pageTransitionsPref = remember(readerPref) { readerPref.pageTransitions() }

        val defaultReadingMode by defaultReadingModePref.collectAsState()
        val readerTheme by readerThemePref.collectAsState()
        val defaultOrientation by defaultOrientationPref.collectAsState()
        val doubleTapAnimSpeed by doubleTapAnimSpeedPref.collectAsState()
        val fullscreen by fullscreenPref.collectAsState()
        val cutoutShort by cutoutShortPref.collectAsState()
        val keepScreenOn by keepScreenOnPref.collectAsState()
        val showPageNumber by showPageNumberPref.collectAsState()
        val showReadingMode by showReadingModePref.collectAsState()
        val showNavOverlayOnStart by showNavOverlayOnStartPref.collectAsState()
        val pageTransitions by pageTransitionsPref.collectAsState()

        val hasCutout = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            LocalView.current.rootWindowInsets?.displayCutout != null
        val cutoutEnabled = fullscreen && hasCutout

        // Group 2 — Reading Flow
        val skipReadPref = remember(readerPref) { readerPref.skipRead() }
        val skipFilteredPref = remember(readerPref) { readerPref.skipFiltered() }
        val skipDupePref = remember(readerPref) { readerPref.skipDupe() }
        val alwaysShowChapterTransitionPref = remember(readerPref) { readerPref.alwaysShowChapterTransition() }
        val preserveReadingPositionPref = remember(readerPref) { readerPref.preserveReadingPosition() }

        val skipRead by skipReadPref.collectAsState()
        val skipFiltered by skipFilteredPref.collectAsState()
        val skipDupe by skipDupePref.collectAsState()
        val alwaysShowChapterTransition by alwaysShowChapterTransitionPref.collectAsState()
        val preserveReadingPosition by preserveReadingPositionPref.collectAsState()

        // Group 3 — Viewer Layout (Paged)
        val pagerNavModePref = remember(readerPref) { readerPref.navigationModePager() }
        val pagerNavInvertedPref = remember(readerPref) { readerPref.pagerNavInverted() }
        val imageScaleTypePref = remember(readerPref) { readerPref.imageScaleType() }
        val zoomStartPref = remember(readerPref) { readerPref.zoomStart() }
        val cropBordersPref = remember(readerPref) { readerPref.cropBorders() }
        val landscapeZoomPref = remember(readerPref) { readerPref.landscapeZoom() }
        val navigateToPanPref = remember(readerPref) { readerPref.navigateToPan() }
        val dualPageSplitPagedPref = remember(readerPref) { readerPref.dualPageSplitPaged() }
        val dualPageInvertPagedPref = remember(readerPref) { readerPref.dualPageInvertPaged() }
        val dualPageRotateToFitPref = remember(readerPref) { readerPref.dualPageRotateToFit() }
        val dualPageRotateToFitInvertPref = remember(readerPref) { readerPref.dualPageRotateToFitInvert() }

        val pagerNavMode by pagerNavModePref.collectAsState()
        val pagerNavInverted by pagerNavInvertedPref.collectAsState()
        val imageScaleType by imageScaleTypePref.collectAsState()
        val zoomStart by zoomStartPref.collectAsState()
        val cropBorders by cropBordersPref.collectAsState()
        val landscapeZoom by landscapeZoomPref.collectAsState()
        val navigateToPan by navigateToPanPref.collectAsState()
        val dualPageSplitPaged by dualPageSplitPagedPref.collectAsState()
        val dualPageInvertPaged by dualPageInvertPagedPref.collectAsState()
        val dualPageRotateToFit by dualPageRotateToFitPref.collectAsState()
        val dualPageRotateToFitInvert by dualPageRotateToFitInvertPref.collectAsState()

        // Group 3 — Viewer Layout (Webtoon)
        val webtoonNavModePref = remember(readerPref) { readerPref.navigationModeWebtoon() }
        val webtoonNavInvertedPref = remember(readerPref) { readerPref.webtoonNavInverted() }
        val webtoonSidePaddingPref = remember(readerPref) { readerPref.webtoonSidePadding() }
        val readerHideThresholdPref = remember(readerPref) { readerPref.readerHideThreshold() }
        val cropBordersWebtoonPref = remember(readerPref) { readerPref.cropBordersWebtoon() }
        val dualPageSplitWebtoonPref = remember(readerPref) { readerPref.dualPageSplitWebtoon() }
        val dualPageInvertWebtoonPref = remember(readerPref) { readerPref.dualPageInvertWebtoon() }
        val dualPageRotateToFitWebtoonPref = remember(readerPref) { readerPref.dualPageRotateToFitWebtoon() }
        val dualPageRotateToFitInvertWebtoonPref =
            remember(readerPref) { readerPref.dualPageRotateToFitInvertWebtoon() }
        val webtoonDoubleTapZoomPref = remember(readerPref) { readerPref.webtoonDoubleTapZoomEnabled() }
        val webtoonDisableZoomOutPref = remember(readerPref) { readerPref.webtoonDisableZoomOut() }

        val webtoonNavMode by webtoonNavModePref.collectAsState()
        val webtoonNavInverted by webtoonNavInvertedPref.collectAsState()
        val webtoonSidePadding by webtoonSidePaddingPref.collectAsState()
        val readerHideThreshold by readerHideThresholdPref.collectAsState()
        val cropBordersWebtoon by cropBordersWebtoonPref.collectAsState()
        val dualPageSplitWebtoon by dualPageSplitWebtoonPref.collectAsState()
        val dualPageInvertWebtoon by dualPageInvertWebtoonPref.collectAsState()
        val dualPageRotateToFitWebtoon by dualPageRotateToFitWebtoonPref.collectAsState()
        val dualPageRotateToFitInvertWebtoon by dualPageRotateToFitInvertWebtoonPref.collectAsState()
        val webtoonDoubleTapZoom by webtoonDoubleTapZoomPref.collectAsState()
        val webtoonDisableZoomOut by webtoonDisableZoomOutPref.collectAsState()

        // Group 4 — Navigation & Actions
        val readWithVolumeKeysPref = remember(readerPref) { readerPref.readWithVolumeKeys() }
        val readWithVolumeKeysInvertedPref = remember(readerPref) { readerPref.readWithVolumeKeysInverted() }
        val readWithLongTapPref = remember(readerPref) { readerPref.readWithLongTap() }
        val folderPerMangaPref = remember(readerPref) { readerPref.folderPerManga() }

        val readWithVolumeKeys by readWithVolumeKeysPref.collectAsState()
        val readWithVolumeKeysInverted by readWithVolumeKeysInvertedPref.collectAsState()
        val readWithLongTap by readWithLongTapPref.collectAsState()
        val folderPerManga by folderPerMangaPref.collectAsState()

        // Group 5 — E-Ink
        val flashOnPageChangePref = remember(readerPref) { readerPref.flashOnPageChange() }
        val flashMillisPref = remember(readerPref) { readerPref.flashDurationMillis() }
        val flashIntervalPref = remember(readerPref) { readerPref.flashPageInterval() }
        val flashColorPref = remember(readerPref) { readerPref.flashColor() }

        val flashPageState by flashOnPageChangePref.collectAsState()
        val flashMillis by flashMillisPref.collectAsState()
        val flashInterval by flashIntervalPref.collectAsState()
        val flashColor by flashColorPref.collectAsState()

        // Entry lists
        val readingModeEntries = ReadingMode.entries.drop(1)
            .map { it.flagValue to stringResource(it.stringRes) }
        val readerThemeEntries = listOf(
            1 to stringResource(MR.strings.black_background),
            2 to stringResource(MR.strings.gray_background),
            0 to stringResource(MR.strings.white_background),
            3 to stringResource(MR.strings.automatic_background),
        )
        val orientationEntries = ReaderOrientation.entries.drop(1)
            .map { it.flagValue to stringResource(it.stringRes) }
        val doubleTapAnimSpeedEntries = listOf(
            1 to stringResource(MR.strings.double_tap_anim_speed_0),
            500 to stringResource(MR.strings.double_tap_anim_speed_normal),
            250 to stringResource(MR.strings.double_tap_anim_speed_fast),
        )
        val tapZoneEntries = ReaderPreferences.TapZones
            .mapIndexed { index, res -> index to stringResource(res) }
        val tappingInvertEntries = listOf(
            ReaderPreferences.TappingInvertMode.NONE,
            ReaderPreferences.TappingInvertMode.HORIZONTAL,
            ReaderPreferences.TappingInvertMode.VERTICAL,
            ReaderPreferences.TappingInvertMode.BOTH,
        ).map { it to stringResource(it.titleRes) }
        val imageScaleTypeEntries = ReaderPreferences.ImageScaleType
            .mapIndexed { index, res -> index + 1 to stringResource(res) }
        val zoomStartEntries = ReaderPreferences.ZoomStart
            .mapIndexed { index, res -> index + 1 to stringResource(res) }
        val hideThresholdEntries = listOf(
            ReaderPreferences.ReaderHideThreshold.HIGHEST to stringResource(MR.strings.pref_highest),
            ReaderPreferences.ReaderHideThreshold.HIGH to stringResource(MR.strings.pref_high),
            ReaderPreferences.ReaderHideThreshold.LOW to stringResource(MR.strings.pref_low),
            ReaderPreferences.ReaderHideThreshold.LOWEST to stringResource(MR.strings.pref_lowest),
        )
        val flashColorEntries = listOf(
            ReaderPreferences.FlashColor.BLACK to stringResource(MR.strings.pref_flash_style_black),
            ReaderPreferences.FlashColor.WHITE to stringResource(MR.strings.pref_flash_style_white),
            ReaderPreferences.FlashColor.WHITE_BLACK to stringResource(MR.strings.pref_flash_style_white_black),
        )

        val currentModeLabel = readingModeEntries.firstOrNull { it.first == defaultReadingMode }?.second
            ?: readingModeEntries.first().second
        val currentThemeLabel = readerThemeEntries.firstOrNull { it.first == readerTheme }?.second
            ?: readerThemeEntries.first().second
        val currentOrientationLabel = orientationEntries.firstOrNull { it.first == defaultOrientation }?.second
            ?: orientationEntries.first().second

        var selectedViewerTab by rememberSaveable {
            mutableStateOf(defaultViewerLayoutTab(defaultReadingMode))
        }
        var activeDialog by rememberSaveable { mutableStateOf<ReaderDialog?>(null) }

        when (activeDialog) {
            ReaderDialog.DEFAULT_READING_MODE -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_viewer_type),
                    icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                    entries = readingModeEntries,
                    selected = defaultReadingMode,
                    onSelect = {
                        defaultReadingModePref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.READER_THEME -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_reader_theme),
                    icon = Icons.Outlined.Palette,
                    entries = readerThemeEntries,
                    selected = readerTheme,
                    onSelect = {
                        readerThemePref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.DEFAULT_ORIENTATION -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_rotation_type),
                    icon = Icons.Outlined.ScreenRotation,
                    entries = orientationEntries,
                    selected = defaultOrientation,
                    onSelect = {
                        defaultOrientationPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.DOUBLE_TAP_ANIM_SPEED -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_double_tap_anim_speed),
                    icon = Icons.Outlined.Speed,
                    entries = doubleTapAnimSpeedEntries,
                    selected = doubleTapAnimSpeed,
                    onSelect = {
                        doubleTapAnimSpeedPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.PAGER_NAV_MODE -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_viewer_nav),
                    icon = Icons.Outlined.TouchApp,
                    entries = tapZoneEntries,
                    selected = pagerNavMode,
                    onSelect = {
                        pagerNavModePref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.PAGER_NAV_INVERTED -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                    icon = Icons.Outlined.SwapHoriz,
                    entries = tappingInvertEntries,
                    selected = pagerNavInverted,
                    onSelect = {
                        pagerNavInvertedPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.IMAGE_SCALE_TYPE -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_image_scale_type),
                    icon = Icons.Outlined.AspectRatio,
                    entries = imageScaleTypeEntries,
                    selected = imageScaleType,
                    onSelect = {
                        imageScaleTypePref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.ZOOM_START -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_zoom_start),
                    icon = Icons.Outlined.CenterFocusWeak,
                    entries = zoomStartEntries,
                    selected = zoomStart,
                    onSelect = {
                        zoomStartPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.WEBTOON_NAV_MODE -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_viewer_nav),
                    icon = Icons.Outlined.TouchApp,
                    entries = tapZoneEntries,
                    selected = webtoonNavMode,
                    onSelect = {
                        webtoonNavModePref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.WEBTOON_NAV_INVERTED -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                    icon = Icons.Outlined.SwapHoriz,
                    entries = tappingInvertEntries,
                    selected = webtoonNavInverted,
                    onSelect = {
                        webtoonNavInvertedPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.READER_HIDE_THRESHOLD -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_hide_threshold),
                    icon = Icons.Outlined.VisibilityOff,
                    entries = hideThresholdEntries,
                    selected = readerHideThreshold,
                    onSelect = {
                        readerHideThresholdPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            ReaderDialog.FLASH_COLOR -> {
                ReaderRadioDialog(
                    title = stringResource(MR.strings.pref_flash_with),
                    icon = Icons.Outlined.InvertColors,
                    entries = flashColorEntries,
                    selected = flashColor,
                    onSelect = {
                        flashColorPref.set(it)
                        activeDialog = null
                    },
                    onDismiss = { activeDialog = null },
                )
            }
            null -> Unit
        }

        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_reader),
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
                    ReaderOverviewCard(
                        modeLabel = currentModeLabel,
                        themeLabel = currentThemeLabel,
                        orientationLabel = currentOrientationLabel,
                        onPickReadingMode = { activeDialog = ReaderDialog.DEFAULT_READING_MODE },
                        onPickBackground = { activeDialog = ReaderDialog.READER_THEME },
                    )

                    ReaderSectionLabel("General & Display")
                    SettingsGroup {
                        ReaderValueRow(
                            title = stringResource(MR.strings.pref_viewer_type),
                            icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                            valueText = currentModeLabel,
                            onClick = { activeDialog = ReaderDialog.DEFAULT_READING_MODE },
                        )
                        SettingsRowDivider()
                        ReaderValueRow(
                            title = stringResource(MR.strings.pref_reader_theme),
                            icon = Icons.Outlined.Palette,
                            valueText = currentThemeLabel,
                            onClick = { activeDialog = ReaderDialog.READER_THEME },
                        )
                        SettingsRowDivider()
                        ReaderValueRow(
                            title = stringResource(MR.strings.pref_rotation_type),
                            icon = Icons.Outlined.ScreenRotation,
                            valueText = currentOrientationLabel,
                            onClick = { activeDialog = ReaderDialog.DEFAULT_ORIENTATION },
                        )
                        SettingsRowDivider()
                        ReaderValueRow(
                            title = stringResource(MR.strings.pref_double_tap_anim_speed),
                            icon = Icons.Outlined.Speed,
                            valueText = doubleTapAnimSpeedEntries
                                .firstOrNull { it.first == doubleTapAnimSpeed }?.second.orEmpty(),
                            onClick = { activeDialog = ReaderDialog.DOUBLE_TAP_ANIM_SPEED },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_fullscreen),
                            icon = Icons.Outlined.Fullscreen,
                            checked = fullscreen,
                            onCheckedChange = { fullscreenPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_cutout_short),
                            icon = Icons.Outlined.FitScreen,
                            checked = cutoutShort,
                            enabled = cutoutEnabled,
                            onCheckedChange = { cutoutShortPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_keep_screen_on),
                            icon = Icons.Outlined.LightMode,
                            checked = keepScreenOn,
                            onCheckedChange = { keepScreenOnPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_show_page_number),
                            icon = Icons.Outlined.Numbers,
                            checked = showPageNumber,
                            onCheckedChange = { showPageNumberPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_show_reading_mode),
                            subtitle = stringResource(MR.strings.pref_show_reading_mode_summary),
                            icon = Icons.Outlined.Visibility,
                            checked = showReadingMode,
                            onCheckedChange = { showReadingModePref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_show_navigation_mode),
                            subtitle = stringResource(MR.strings.pref_show_navigation_mode_summary),
                            icon = Icons.Outlined.TouchApp,
                            checked = showNavOverlayOnStart,
                            onCheckedChange = { showNavOverlayOnStartPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_page_transitions),
                            icon = Icons.Outlined.Animation,
                            checked = pageTransitions,
                            onCheckedChange = { pageTransitionsPref.set(it) },
                        )
                    }

                    ReaderSectionLabel("Reading Flow")
                    SettingsGroup {
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_skip_read_chapters),
                            icon = Icons.Outlined.SkipNext,
                            checked = skipRead,
                            onCheckedChange = { skipReadPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_skip_filtered_chapters),
                            icon = Icons.Outlined.FilterAltOff,
                            checked = skipFiltered,
                            onCheckedChange = { skipFilteredPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_skip_dupe_chapters),
                            icon = Icons.Outlined.ContentCopy,
                            checked = skipDupe,
                            onCheckedChange = { skipDupePref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_always_show_chapter_transition),
                            icon = Icons.Outlined.AutoStories,
                            checked = alwaysShowChapterTransition,
                            onCheckedChange = { alwaysShowChapterTransitionPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(AYMR.strings.pref_preserve_reading_position),
                            icon = Icons.Outlined.BookmarkBorder,
                            checked = preserveReadingPosition,
                            onCheckedChange = { preserveReadingPositionPref.set(it) },
                        )
                    }

                    ReaderSectionLabel("Viewer Layout")
                    SettingsGroup {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            ReaderSegmentedSwitcher(
                                options = ReaderViewerTab.entries,
                                selected = selectedViewerTab,
                                onSelect = { selectedViewerTab = it },
                            )
                        }
                        SettingsRowDivider()

                        when (selectedViewerTab) {
                            ReaderViewerTab.PAGED -> {
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_viewer_nav),
                                    icon = Icons.Outlined.TouchApp,
                                    valueText = tapZoneEntries.firstOrNull {
                                        it.first == pagerNavMode
                                    }?.second.orEmpty(),
                                    onClick = { activeDialog = ReaderDialog.PAGER_NAV_MODE },
                                )
                                SettingsRowDivider()
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                                    icon = Icons.Outlined.SwapHoriz,
                                    valueText = tappingInvertEntries
                                        .firstOrNull { it.first == pagerNavInverted }?.second.orEmpty(),
                                    enabled = pagerNavMode != 5,
                                    onClick = { activeDialog = ReaderDialog.PAGER_NAV_INVERTED },
                                )
                                SettingsRowDivider()
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_image_scale_type),
                                    icon = Icons.Outlined.AspectRatio,
                                    valueText = imageScaleTypeEntries
                                        .firstOrNull { it.first == imageScaleType }?.second.orEmpty(),
                                    onClick = { activeDialog = ReaderDialog.IMAGE_SCALE_TYPE },
                                )
                                SettingsRowDivider()
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_zoom_start),
                                    icon = Icons.Outlined.CenterFocusWeak,
                                    valueText = zoomStartEntries.firstOrNull {
                                        it.first == zoomStart
                                    }?.second.orEmpty(),
                                    onClick = { activeDialog = ReaderDialog.ZOOM_START },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_crop_borders),
                                    icon = Icons.Outlined.Crop,
                                    checked = cropBorders,
                                    onCheckedChange = { cropBordersPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_landscape_zoom),
                                    icon = Icons.Outlined.ZoomIn,
                                    checked = landscapeZoom,
                                    enabled = imageScaleType == 1,
                                    onCheckedChange = { landscapeZoomPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_navigate_pan),
                                    icon = Icons.Outlined.PanTool,
                                    checked = navigateToPan,
                                    enabled = pagerNavMode != 5,
                                    onCheckedChange = { navigateToPanPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_dual_page_split),
                                    icon = Icons.Outlined.VerticalSplit,
                                    checked = dualPageSplitPaged,
                                    onCheckedChange = { enabled ->
                                        dualPageSplitPagedPref.set(enabled)
                                        dualPageRotateToFitPref.set(false)
                                    },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_dual_page_invert),
                                    subtitle = stringResource(MR.strings.pref_dual_page_invert_summary),
                                    icon = Icons.Outlined.SwapHoriz,
                                    checked = dualPageInvertPaged,
                                    enabled = dualPageSplitPaged,
                                    onCheckedChange = { dualPageInvertPagedPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_page_rotate),
                                    icon = Icons.Outlined.Rotate90DegreesCcw,
                                    checked = dualPageRotateToFit,
                                    onCheckedChange = { enabled ->
                                        dualPageRotateToFitPref.set(enabled)
                                        dualPageSplitPagedPref.set(false)
                                    },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_page_rotate_invert),
                                    icon = Icons.Outlined.Rotate90DegreesCw,
                                    checked = dualPageRotateToFitInvert,
                                    enabled = dualPageRotateToFit,
                                    onCheckedChange = { dualPageRotateToFitInvertPref.set(it) },
                                )
                            }

                            ReaderViewerTab.WEBTOON -> {
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_viewer_nav),
                                    icon = Icons.Outlined.TouchApp,
                                    valueText = tapZoneEntries
                                        .firstOrNull { it.first == webtoonNavMode }?.second.orEmpty(),
                                    onClick = { activeDialog = ReaderDialog.WEBTOON_NAV_MODE },
                                )
                                SettingsRowDivider()
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                                    icon = Icons.Outlined.SwapHoriz,
                                    valueText = tappingInvertEntries
                                        .firstOrNull { it.first == webtoonNavInverted }?.second.orEmpty(),
                                    enabled = webtoonNavMode != 5,
                                    onClick = { activeDialog = ReaderDialog.WEBTOON_NAV_INVERTED },
                                )
                                SettingsRowDivider()
                                ReaderSliderRow(
                                    title = stringResource(MR.strings.pref_webtoon_side_padding),
                                    icon = Icons.Outlined.SpaceBar,
                                    value = webtoonSidePadding,
                                    valueRange =
                                    ReaderPreferences.WEBTOON_PADDING_MIN..ReaderPreferences.WEBTOON_PADDING_MAX,
                                    valueLabel = numberFormat.format(webtoonSidePadding / 100f),
                                    onValueChange = { webtoonSidePaddingPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_hide_threshold),
                                    icon = Icons.Outlined.VisibilityOff,
                                    valueText = hideThresholdEntries
                                        .firstOrNull { it.first == readerHideThreshold }?.second.orEmpty(),
                                    onClick = { activeDialog = ReaderDialog.READER_HIDE_THRESHOLD },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_crop_borders),
                                    icon = Icons.Outlined.Crop,
                                    checked = cropBordersWebtoon,
                                    onCheckedChange = { cropBordersWebtoonPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_dual_page_split),
                                    icon = Icons.Outlined.VerticalSplit,
                                    checked = dualPageSplitWebtoon,
                                    onCheckedChange = { enabled ->
                                        dualPageSplitWebtoonPref.set(enabled)
                                        dualPageRotateToFitWebtoonPref.set(false)
                                    },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_dual_page_invert),
                                    subtitle = stringResource(MR.strings.pref_dual_page_invert_summary),
                                    icon = Icons.Outlined.SwapHoriz,
                                    checked = dualPageInvertWebtoon,
                                    enabled = dualPageSplitWebtoon,
                                    onCheckedChange = { dualPageInvertWebtoonPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_page_rotate),
                                    icon = Icons.Outlined.Rotate90DegreesCcw,
                                    checked = dualPageRotateToFitWebtoon,
                                    onCheckedChange = { enabled ->
                                        dualPageRotateToFitWebtoonPref.set(enabled)
                                        dualPageSplitWebtoonPref.set(false)
                                    },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_page_rotate_invert),
                                    icon = Icons.Outlined.Rotate90DegreesCw,
                                    checked = dualPageRotateToFitInvertWebtoon,
                                    enabled = dualPageRotateToFitWebtoon,
                                    onCheckedChange = { dualPageRotateToFitInvertWebtoonPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_double_tap_zoom),
                                    icon = Icons.Outlined.ZoomIn,
                                    checked = webtoonDoubleTapZoom,
                                    onCheckedChange = { webtoonDoubleTapZoomPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderSwitchRow(
                                    title = stringResource(MR.strings.pref_webtoon_disable_zoom_out),
                                    icon = Icons.Outlined.ZoomOutMap,
                                    checked = webtoonDisableZoomOut,
                                    onCheckedChange = { webtoonDisableZoomOutPref.set(it) },
                                )
                            }
                        }
                    }

                    ReaderSectionLabel("Navigation & Actions")
                    SettingsGroup {
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_read_with_volume_keys),
                            icon = Icons.AutoMirrored.Outlined.VolumeUp,
                            checked = readWithVolumeKeys,
                            onCheckedChange = { readWithVolumeKeysPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_read_with_volume_keys_inverted),
                            icon = Icons.Outlined.SwapVert,
                            checked = readWithVolumeKeysInverted,
                            enabled = readWithVolumeKeys,
                            onCheckedChange = { readWithVolumeKeysInvertedPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_read_with_long_tap),
                            icon = Icons.Outlined.TouchApp,
                            checked = readWithLongTap,
                            onCheckedChange = { readWithLongTapPref.set(it) },
                        )
                        SettingsRowDivider()
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_create_folder_per_manga),
                            subtitle = stringResource(MR.strings.pref_create_folder_per_manga_summary),
                            icon = Icons.Outlined.Folder,
                            checked = folderPerManga,
                            onCheckedChange = { folderPerMangaPref.set(it) },
                        )
                    }

                    ReaderSectionLabel("E-Ink")
                    SettingsGroup {
                        ReaderSwitchRow(
                            title = stringResource(MR.strings.pref_flash_page),
                            subtitle = stringResource(MR.strings.pref_flash_page_summ),
                            icon = Icons.Outlined.FlashOn,
                            checked = flashPageState,
                            onCheckedChange = { flashOnPageChangePref.set(it) },
                        )
                        AnimatedVisibility(visible = flashPageState) {
                            Column {
                                SettingsRowDivider()
                                ReaderSliderRow(
                                    title = stringResource(MR.strings.pref_flash_duration),
                                    subtitle = stringResource(MR.strings.pref_flash_duration_summary, flashMillis),
                                    icon = Icons.Outlined.Timer,
                                    value = flashMillis / ReaderPreferences.MILLI_CONVERSION,
                                    valueRange = 1..15,
                                    valueLabel = "${flashMillis}ms",
                                    onValueChange = { flashMillisPref.set(it * ReaderPreferences.MILLI_CONVERSION) },
                                )
                                SettingsRowDivider()
                                ReaderSliderRow(
                                    title = stringResource(MR.strings.pref_flash_page_interval),
                                    subtitle = pluralStringResource(
                                        MR.plurals.pref_pages,
                                        flashInterval,
                                        flashInterval,
                                    ),
                                    icon = Icons.Outlined.Layers,
                                    value = flashInterval,
                                    valueRange = 1..10,
                                    valueLabel = flashInterval.toString(),
                                    onValueChange = { flashIntervalPref.set(it) },
                                )
                                SettingsRowDivider()
                                ReaderValueRow(
                                    title = stringResource(MR.strings.pref_flash_with),
                                    icon = Icons.Outlined.InvertColors,
                                    valueText = flashColorEntries.firstOrNull {
                                        it.first == flashColor
                                    }?.second.orEmpty(),
                                    onClick = { activeDialog = ReaderDialog.FLASH_COLOR },
                                )
                            }
                        }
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
                            text = READER_GLOBAL_DEFAULTS_NOTE,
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
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val readerPref = remember { Injekt.get<ReaderPreferences>() }

        return listOf(
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_general),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.ListPreference(
                        preference = readerPref.defaultReadingMode(),
                        entries = ReadingMode.entries.drop(1)
                            .associate { it.flagValue to stringResource(it.stringRes) }
                            .toImmutableMap(),
                        title = stringResource(MR.strings.pref_viewer_type),
                    ),
                    Preference.PreferenceItem.ListPreference(
                        preference = readerPref.doubleTapAnimSpeed(),
                        entries = persistentMapOf(
                            1 to stringResource(MR.strings.double_tap_anim_speed_0),
                            500 to stringResource(MR.strings.double_tap_anim_speed_normal),
                            250 to stringResource(MR.strings.double_tap_anim_speed_fast),
                        ),
                        title = stringResource(MR.strings.pref_double_tap_anim_speed),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = readerPref.showReadingMode(),
                        title = stringResource(MR.strings.pref_show_reading_mode),
                        subtitle = stringResource(MR.strings.pref_show_reading_mode_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = readerPref.showNavigationOverlayOnStart(),
                        title = stringResource(MR.strings.pref_show_navigation_mode),
                        subtitle = stringResource(MR.strings.pref_show_navigation_mode_summary),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = readerPref.pageTransitions(),
                        title = stringResource(MR.strings.pref_page_transitions),
                    ),
                    Preference.PreferenceItem.InfoPreference(
                        title = READER_GLOBAL_DEFAULTS_NOTE,
                    ),
                ),
            ),
            getDisplayGroup(readerPreferences = readerPref),
            getEInkGroup(readerPreferences = readerPref),
            getReadingGroup(readerPreferences = readerPref),
            getPagedGroup(readerPreferences = readerPref),
            getWebtoonGroup(readerPreferences = readerPref),
            getNavigationGroup(readerPreferences = readerPref),
            getActionsGroup(readerPreferences = readerPref),
        )
    }

    @Composable
    private fun getDisplayGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val fullscreenPref = readerPreferences.fullscreen()
        val fullscreen by fullscreenPref.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_display),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.defaultOrientationType(),
                    entries = ReaderOrientation.entries.drop(1)
                        .associate { it.flagValue to stringResource(it.stringRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_rotation_type),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.readerTheme(),
                    entries = persistentMapOf(
                        1 to stringResource(MR.strings.black_background),
                        2 to stringResource(MR.strings.gray_background),
                        0 to stringResource(MR.strings.white_background),
                        3 to stringResource(MR.strings.automatic_background),
                    ),
                    title = stringResource(MR.strings.pref_reader_theme),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = fullscreenPref,
                    title = stringResource(MR.strings.pref_fullscreen),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.cutoutShort(),
                    title = stringResource(MR.strings.pref_cutout_short),
                    enabled = fullscreen &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                        LocalView.current.rootWindowInsets?.displayCutout != null, // has cutout
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.keepScreenOn(),
                    title = stringResource(MR.strings.pref_keep_screen_on),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.showPageNumber(),
                    title = stringResource(MR.strings.pref_show_page_number),
                ),
            ),
        )
    }

    @Composable
    private fun getEInkGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val flashPageState by readerPreferences.flashOnPageChange().collectAsState()

        val flashMillisPref = readerPreferences.flashDurationMillis()
        val flashMillis by flashMillisPref.collectAsState()

        val flashIntervalPref = readerPreferences.flashPageInterval()
        val flashInterval by flashIntervalPref.collectAsState()

        val flashColorPref = readerPreferences.flashColor()

        return Preference.PreferenceGroup(
            title = "E-Ink",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.flashOnPageChange(),
                    title = stringResource(MR.strings.pref_flash_page),
                    subtitle = stringResource(MR.strings.pref_flash_page_summ),
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = flashMillis / ReaderPreferences.MILLI_CONVERSION,
                    valueRange = 1..15,
                    title = stringResource(MR.strings.pref_flash_duration),
                    subtitle = stringResource(MR.strings.pref_flash_duration_summary, flashMillis),
                    enabled = flashPageState,
                    onValueChanged = {
                        flashMillisPref.set(it * ReaderPreferences.MILLI_CONVERSION)
                        true
                    },
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = flashInterval,
                    valueRange = 1..10,
                    title = stringResource(MR.strings.pref_flash_page_interval),
                    subtitle = pluralStringResource(MR.plurals.pref_pages, flashInterval, flashInterval),
                    enabled = flashPageState,
                    onValueChanged = {
                        flashIntervalPref.set(it)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = flashColorPref,
                    entries = persistentMapOf(
                        ReaderPreferences.FlashColor.BLACK to stringResource(MR.strings.pref_flash_style_black),
                        ReaderPreferences.FlashColor.WHITE to stringResource(MR.strings.pref_flash_style_white),
                        ReaderPreferences.FlashColor.WHITE_BLACK
                            to stringResource(MR.strings.pref_flash_style_white_black),
                    ),
                    title = stringResource(MR.strings.pref_flash_with),
                    enabled = flashPageState,
                ),
            ),
        )
    }

    @Composable
    private fun getReadingGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_category_reading),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.skipRead(),
                    title = stringResource(MR.strings.pref_skip_read_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.skipFiltered(),
                    title = stringResource(MR.strings.pref_skip_filtered_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.skipDupe(),
                    title = stringResource(MR.strings.pref_skip_dupe_chapters),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.alwaysShowChapterTransition(),
                    title = stringResource(MR.strings.pref_always_show_chapter_transition),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.preserveReadingPosition(),
                    title = stringResource(AYMR.strings.pref_preserve_reading_position),
                ),
            ),
        )
    }

    @Composable
    private fun getPagedGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val navModePref = readerPreferences.navigationModePager()
        val imageScaleTypePref = readerPreferences.imageScaleType()
        val dualPageSplitPref = readerPreferences.dualPageSplitPaged()
        val rotateToFitPref = readerPreferences.dualPageRotateToFit()

        val navMode by navModePref.collectAsState()
        val imageScaleType by imageScaleTypePref.collectAsState()
        val dualPageSplit by dualPageSplitPref.collectAsState()
        val rotateToFit by rotateToFitPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pager_viewer),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = navModePref,
                    entries = ReaderPreferences.TapZones
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_viewer_nav),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.pagerNavInverted(),
                    entries = persistentListOf(
                        ReaderPreferences.TappingInvertMode.NONE,
                        ReaderPreferences.TappingInvertMode.HORIZONTAL,
                        ReaderPreferences.TappingInvertMode.VERTICAL,
                        ReaderPreferences.TappingInvertMode.BOTH,
                    )
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                    enabled = navMode != 5,
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = imageScaleTypePref,
                    entries = ReaderPreferences.ImageScaleType
                        .mapIndexed { index, it -> index + 1 to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_image_scale_type),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.zoomStart(),
                    entries = ReaderPreferences.ZoomStart
                        .mapIndexed { index, it -> index + 1 to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_zoom_start),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.cropBorders(),
                    title = stringResource(MR.strings.pref_crop_borders),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.landscapeZoom(),
                    title = stringResource(MR.strings.pref_landscape_zoom),
                    enabled = imageScaleType == 1,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.navigateToPan(),
                    title = stringResource(MR.strings.pref_navigate_pan),
                    enabled = navMode != 5,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = dualPageSplitPref,
                    title = stringResource(MR.strings.pref_dual_page_split),
                    onValueChanged = {
                        rotateToFitPref.set(false)
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageInvertPaged(),
                    title = stringResource(MR.strings.pref_dual_page_invert),
                    subtitle = stringResource(MR.strings.pref_dual_page_invert_summary),
                    enabled = dualPageSplit,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = rotateToFitPref,
                    title = stringResource(MR.strings.pref_page_rotate),
                    onValueChanged = {
                        dualPageSplitPref.set(false)
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageRotateToFitInvert(),
                    title = stringResource(MR.strings.pref_page_rotate_invert),
                    enabled = rotateToFit,
                ),
            ),
        )
    }

    @Composable
    private fun getWebtoonGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val numberFormat = remember { NumberFormat.getPercentInstance() }

        val navModePref = readerPreferences.navigationModeWebtoon()
        val dualPageSplitPref = readerPreferences.dualPageSplitWebtoon()
        val rotateToFitPref = readerPreferences.dualPageRotateToFitWebtoon()
        val webtoonSidePaddingPref = readerPreferences.webtoonSidePadding()

        val navMode by navModePref.collectAsState()
        val dualPageSplit by dualPageSplitPref.collectAsState()
        val rotateToFit by rotateToFitPref.collectAsState()
        val webtoonSidePadding by webtoonSidePaddingPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.webtoon_viewer),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    preference = navModePref,
                    entries = ReaderPreferences.TapZones
                        .mapIndexed { index, it -> index to stringResource(it) }
                        .toMap()
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_viewer_nav),
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.webtoonNavInverted(),
                    entries = persistentListOf(
                        ReaderPreferences.TappingInvertMode.NONE,
                        ReaderPreferences.TappingInvertMode.HORIZONTAL,
                        ReaderPreferences.TappingInvertMode.VERTICAL,
                        ReaderPreferences.TappingInvertMode.BOTH,
                    )
                        .associateWith { stringResource(it.titleRes) }
                        .toImmutableMap(),
                    title = stringResource(MR.strings.pref_read_with_tapping_inverted),
                    enabled = navMode != 5,
                ),
                Preference.PreferenceItem.SliderPreference(
                    value = webtoonSidePadding,
                    valueRange = ReaderPreferences.let {
                        it.WEBTOON_PADDING_MIN..it.WEBTOON_PADDING_MAX
                    },
                    title = stringResource(MR.strings.pref_webtoon_side_padding),
                    subtitle = numberFormat.format(webtoonSidePadding / 100f),
                    onValueChanged = {
                        webtoonSidePaddingPref.set(it)
                        true
                    },
                ),
                Preference.PreferenceItem.ListPreference(
                    preference = readerPreferences.readerHideThreshold(),
                    entries = persistentMapOf(
                        ReaderPreferences.ReaderHideThreshold.HIGHEST to stringResource(MR.strings.pref_highest),
                        ReaderPreferences.ReaderHideThreshold.HIGH to stringResource(MR.strings.pref_high),
                        ReaderPreferences.ReaderHideThreshold.LOW to stringResource(MR.strings.pref_low),
                        ReaderPreferences.ReaderHideThreshold.LOWEST to stringResource(MR.strings.pref_lowest),
                    ),
                    title = stringResource(MR.strings.pref_hide_threshold),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.cropBordersWebtoon(),
                    title = stringResource(MR.strings.pref_crop_borders),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = dualPageSplitPref,
                    title = stringResource(MR.strings.pref_dual_page_split),
                    onValueChanged = {
                        rotateToFitPref.set(false)
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageInvertWebtoon(),
                    title = stringResource(MR.strings.pref_dual_page_invert),
                    subtitle = stringResource(MR.strings.pref_dual_page_invert_summary),
                    enabled = dualPageSplit,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = rotateToFitPref,
                    title = stringResource(MR.strings.pref_page_rotate),
                    onValueChanged = {
                        dualPageSplitPref.set(false)
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.dualPageRotateToFitInvertWebtoon(),
                    title = stringResource(MR.strings.pref_page_rotate_invert),
                    enabled = rotateToFit,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webtoonDoubleTapZoomEnabled(),
                    title = stringResource(MR.strings.pref_double_tap_zoom),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.webtoonDisableZoomOut(),
                    title = stringResource(MR.strings.pref_webtoon_disable_zoom_out),
                ),
            ),
        )
    }

    @Composable
    private fun getNavigationGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        val readWithVolumeKeysPref = readerPreferences.readWithVolumeKeys()
        val readWithVolumeKeys by readWithVolumeKeysPref.collectAsState()
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_reader_navigation),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readWithVolumeKeysPref,
                    title = stringResource(MR.strings.pref_read_with_volume_keys),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.readWithVolumeKeysInverted(),
                    title = stringResource(MR.strings.pref_read_with_volume_keys_inverted),
                    enabled = readWithVolumeKeys,
                ),
            ),
        )
    }

    @Composable
    private fun getActionsGroup(readerPreferences: ReaderPreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_reader_actions),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.readWithLongTap(),
                    title = stringResource(MR.strings.pref_read_with_long_tap),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = readerPreferences.folderPerManga(),
                    title = stringResource(MR.strings.pref_create_folder_per_manga),
                    subtitle = stringResource(MR.strings.pref_create_folder_per_manga_summary),
                ),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderOverviewCard(
    modeLabel: String,
    themeLabel: String,
    orientationLabel: String,
    onPickReadingMode: () -> Unit,
    onPickBackground: () -> Unit,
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
                ReaderStatusPill(
                    text = formatReadingModePillText(modeLabel),
                    highlighted = true,
                )
                ReaderStatusPill(
                    text = formatReaderThemePillText(themeLabel),
                    highlighted = false,
                )
                ReaderStatusPill(
                    text = formatReaderOrientationPillText(orientationLabel),
                    highlighted = false,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ReaderQuickActionChip(
                    label = "Reading mode",
                    icon = Icons.AutoMirrored.Outlined.ChromeReaderMode,
                    onClick = onPickReadingMode,
                    modifier = Modifier.weight(1f),
                )
                ReaderQuickActionChip(
                    label = "Background",
                    icon = Icons.Outlined.Palette,
                    onClick = onPickBackground,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReaderStatusPill(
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
private fun ReaderQuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .cinematicCardAction(label = label, onClick = onClick),
        shape = CinematicTokens.ShapeMedium,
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
                modifier = Modifier.size(17.dp),
                tint = colors.accentText,
            )
            Text(
                text = label,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ReaderSegmentedSwitcher(
    options: List<ReaderViewerTab>,
    selected: ReaderViewerTab,
    onSelect: (ReaderViewerTab) -> Unit,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapePill,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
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
                        .heightIn(min = 40.dp)
                        .clip(CinematicTokens.ShapePill)
                        .background(if (isSelected) colors.accent else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onSelect(option) }
                        .semantics { this.selected = isSelected },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (isSelected) colors.onAccent else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderSectionLabel(title: String) {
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
private fun ReaderValueRow(
    title: String,
    icon: ImageVector,
    valueText: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (enabled) {
                    Modifier.cinematicCardAction(label = "$title: $valueText", onClick = onClick)
                } else {
                    Modifier.semantics { disabled() }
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
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ReaderValuePill(
            text = valueText,
            modifier = Modifier.widthIn(max = 152.dp),
        )
    }
}

@Composable
private fun ReaderSwitchRow(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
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
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
            colors = cinematicSwitchColors(),
        )
    }
}

@Composable
private fun ReaderSliderRow(
    title: String,
    icon: ImageVector,
    value: Int,
    valueRange: IntRange,
    valueLabel: String,
    onValueChange: (Int) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = CinematicTheme.colors
    val safeValue = value.coerceIn(valueRange.first, valueRange.last)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ReaderValuePill(text = valueLabel)
        }
        Slider(
            value = safeValue.toFloat(),
            onValueChange = { updated ->
                onValueChange(updated.roundToInt().coerceIn(valueRange.first, valueRange.last))
            },
            valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
            steps = (valueRange.last - valueRange.first - 1).coerceAtLeast(0),
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 35.dp),
            colors = SliderDefaults.colors(
                thumbColor = colors.accent,
                activeTrackColor = colors.accent,
                activeTickColor = Color.Transparent,
                inactiveTrackColor = colors.divider,
                inactiveTickColor = Color.Transparent,
                disabledThumbColor = colors.accent.copy(alpha = 0.45f),
                disabledActiveTrackColor = colors.accent.copy(alpha = 0.4f),
                disabledInactiveTrackColor = colors.divider.copy(alpha = 0.5f),
            ),
        )
    }
}

@Composable
private fun ReaderValuePill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier,
        shape = CinematicTokens.ShapePill,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        Text(
            text = text,
            style = CinematicTokens.LabelMediumStyle.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun <T> ReaderRadioDialog(
    title: String,
    icon: ImageVector,
    entries: List<Pair<T, String>>,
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
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState())
                .selectableGroup(),
        ) {
            entries.forEach { (value, label) ->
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
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
