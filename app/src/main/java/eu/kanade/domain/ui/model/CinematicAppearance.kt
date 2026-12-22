package eu.kanade.domain.ui.model

/**
 * Accent palette presets for Cinematic Noir appearance customization.
 */
enum class CinematicAccent(val label: String) {
    CHAMPAGNE_GOLD("Gold"),
    CRIMSON_VELVET("Crimson"),
    SAKURA_ROSE("Sakura"),
    EMERALD_JADE("Emerald"),
    COBALT_DUSK("Cobalt"),
    MOONLIT_SILVER("Silver"),
    DYNAMIC("Dynamic"),
}

/**
 * Dark canvas/surface depth options for Cinematic Noir.
 */
enum class CinematicSurfaceStyle(val label: String) {
    OBSIDIAN_NOIR("Obsidian"),
    AMOLED_BLACK("AMOLED"),
    MIDNIGHT_SLATE("Slate"),
}

/**
 * Global corner radius scaling for cards, posters, buttons, and containers.
 */
enum class CinematicCornerStyle(val label: String, val scale: Float) {
    SOFT("Soft", 1.0f),
    BALANCED("Balanced", 0.75f),
    SHARP("Sharp", 0.45f),
}

/**
 * In-app motion preference layered with the OS reduced-motion setting.
 */
enum class CinematicMotionStyle(val label: String) {
    FLUID("Fluid"),
    REDUCED("Reduced"),
}
