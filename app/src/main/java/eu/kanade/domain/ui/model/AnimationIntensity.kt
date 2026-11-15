package eu.kanade.domain.ui.model

/**
 * Configurable animation and motion intensity for Project Kinetic.
 *
 * FULL: Complete kinetic cinema experience (spring physics, glossy lighting, scale feedback, staggered reveals).
 * BALANCED: Essential motion with reduced decorative animations.
 * MINIMAL: Functional state transitions without decorative motion; ideal for low-power or maximum efficiency.
 */
enum class AnimationIntensity(val title: String) {
    FULL("Full (Kinetic Cinema)"),
    BALANCED("Balanced"),
    MINIMAL("Minimal"),
}
