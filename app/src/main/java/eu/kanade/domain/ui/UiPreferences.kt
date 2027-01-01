package eu.kanade.domain.ui

import eu.kanade.domain.ui.model.AnimationIntensity
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.CinematicAccent
import eu.kanade.domain.ui.model.CinematicCornerStyle
import eu.kanade.domain.ui.model.CinematicMotionStyle
import eu.kanade.domain.ui.model.CinematicSurfaceStyle
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.domain.ui.model.StartScreen
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.system.isDynamicColorAvailable
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

enum class MediaMode { ANIME, MANGA }

class UiPreferences(
    private val preferenceStore: PreferenceStore,
) {

    fun themeMode() = preferenceStore.getEnum("pref_theme_mode_key", ThemeMode.DARK)

    fun appTheme() = preferenceStore.getEnum(
        "pref_app_theme",
        AppTheme.DEFAULT,
    )

    fun themeDarkAmoled() = preferenceStore.getBoolean("pref_theme_dark_amoled_key", false)

    fun relativeTime() = preferenceStore.getBoolean("relative_time_v2", true)

    fun dateFormat() = preferenceStore.getString("app_date_format", "")

    fun tabletUiMode() = preferenceStore.getEnum("tablet_ui_mode", TabletUiMode.AUTOMATIC)

    fun mediaMode() = preferenceStore.getEnum("media_mode", MediaMode.ANIME)

    fun startScreen() = preferenceStore.getEnum("start_screen", StartScreen.HOME)

    fun navStyle() = preferenceStore.getEnum("bottom_rail_nav_style", NavStyle.MOVE_HISTORY_TO_MORE)

    fun animationIntensity() = preferenceStore.getEnum("pref_animation_intensity", AnimationIntensity.FULL)

    fun cinematicAccent() = preferenceStore.getEnum("pref_cinematic_accent", CinematicAccent.CHAMPAGNE_GOLD)

    fun cinematicSurfaceStyle() = preferenceStore.getEnum(
        "pref_cinematic_surface_style",
        CinematicSurfaceStyle.OBSIDIAN_NOIR,
    )

    fun cinematicCornerStyle() = preferenceStore.getEnum("pref_cinematic_corner_style", CinematicCornerStyle.SOFT)

    fun cinematicMotionStyle() = preferenceStore.getEnum("pref_cinematic_motion_style", CinematicMotionStyle.FLUID)

    fun adaptiveCoverAccent() = preferenceStore.getBoolean("pref_adaptive_cover_accent", false)

    companion object {
        fun dateFormat(format: String): DateTimeFormatter = when (format) {
            "" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
            else -> DateTimeFormatter.ofPattern(format, Locale.getDefault())
        }
    }
}
