package eu.kanade.presentation.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.AnimationIntensity
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Additional product preference (e.g. Player). It can only reduce system motion. */
val LocalCinematicReducedMotion = staticCompositionLocalOf { false }

/** Current user-configured kinetic animation intensity level (FULL, BALANCED, MINIMAL). */
val LocalAnimationIntensity = staticCompositionLocalOf { AnimationIntensity.FULL }

private val LocalSystemMotionScale = staticCompositionLocalOf<Float?> { null }

/** One settings observer per theme, never per lazy item. */
@Composable
fun CinematicMotionProvider(content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    var systemScale by remember(resolver) {
        mutableFloatStateOf(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
    }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemScale = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    val uiPreferences = remember { runCatching { Injekt.get<UiPreferences>() }.getOrNull() }
    val intensityState = uiPreferences?.animationIntensity()?.collectAsState()
    val intensity = intensityState?.value ?: AnimationIntensity.FULL

    val durationScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val enabledScale = if (systemScale > 0f && (durationScale?.scaleFactor ?: 1f) > 0f) 1f else 0f

    CompositionLocalProvider(
        LocalSystemMotionScale provides enabledScale,
        LocalAnimationIntensity provides intensity,
        content = content,
    )
}

/** Compose scales finite animations itself; gate spatial motion and product opt-outs too. */
@Composable
fun cinematicMotionEnabled(): Boolean {
    if (LocalCinematicReducedMotion.current) return false
    if (LocalCinematicAppearance.current.isReducedMotion) return false
    if (LocalAnimationIntensity.current == AnimationIntensity.MINIMAL) return false
    val provided = LocalSystemMotionScale.current
    if (provided != null) return provided > 0f
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val fallback = Settings.Global.getFloat(
        LocalContext.current.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return fallback > 0f && (scale?.scaleFactor ?: 1f) > 0f
}

/** Check if full kinetic decorative animations are active. */
@Composable
fun isKineticFullMotion(): Boolean {
    return cinematicMotionEnabled() && LocalAnimationIntensity.current == AnimationIntensity.FULL
}

/** Default Kinetic Cinema spring curve for responsive physical settling. */
fun <T> cinematicPressSpring() = spring<T>(
    dampingRatio = CinematicTokens.SpringDampingBouncy,
    stiffness = CinematicTokens.SpringStiffnessResponsive,
)

/** Read the animated value in a layer, so frames do not recompose the control or its rail. */
@Composable
internal fun rememberCinematicPressScale(
    source: InteractionSource,
    enabled: Boolean = true,
    pressScale: Float = CinematicTokens.PressScale,
): State<Float> {
    val pressed by source.collectIsPressedAsState()
    val motion = cinematicMotionEnabled()
    val intensity = LocalAnimationIntensity.current
    val effectiveScale = if (intensity == AnimationIntensity.BALANCED) 0.99f else pressScale

    return animateFloatAsState(
        targetValue = if (enabled && pressed && motion) effectiveScale else 1f,
        animationSpec = if (!motion || !enabled) {
            snap()
        } else if (pressed) {
            tween(
                durationMillis = CinematicTokens.DurationPressMs,
                easing = FastOutSlowInEasing,
            )
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
        },
        label = "cinematicPress",
    )
}

@Composable
fun Modifier.cinematicPressFeedback(
    source: InteractionSource,
    enabled: Boolean = true,
    pressScale: Float = CinematicTokens.PressScale,
): Modifier {
    val scale = rememberCinematicPressScale(source, enabled, pressScale)
    return if (enabled && cinematicMotionEnabled()) {
        graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
    } else {
        this
    }
}

/**
 * Lightweight reusable GPU-only spring press scale (0.97f default), strictly gated on motion prefs.
 * Pass the same [MutableInteractionSource] used by clickable/Surface to avoid duplicate listeners.
 */
fun Modifier.cinematicPressScale(
    interactionSource: MutableInteractionSource? = null,
    enabled: Boolean = true,
    pressScale: Float = CinematicTokens.PressScaleElastic,
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    cinematicPressFeedback(source = source, enabled = enabled, pressScale = pressScale)
}

/** One click owner; pointer cancellation, scroll slop, focus and ripple stay with Compose. */
fun Modifier.cinematicCardAction(
    label: String,
    onClick: () -> Unit,
    pressScale: Float = CinematicTokens.PressScaleElastic,
    hapticFeedback: Boolean = false,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    cinematicPressFeedback(source, pressScale = pressScale)
        .clickable(
            interactionSource = source,
            indication = LocalIndication.current,
            role = Role.Button,
            onClick = {
                if (hapticFeedback) {
                    runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                }
                onClick()
            },
        )
        .semantics { contentDescription = label }
}

/** Standard interactive action with subtle press compression and optional meaningful haptic feedback. */
fun Modifier.cinematicAction(
    onClick: () -> Unit,
    role: Role = Role.Button,
    enabled: Boolean = true,
    pressScale: Float = CinematicTokens.PressScale,
    hapticFeedback: Boolean = false,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val haptic = LocalHapticFeedback.current
    cinematicPressFeedback(source, enabled = enabled, pressScale = pressScale)
        .clickable(
            interactionSource = source,
            indication = androidx.compose.material3.ripple(bounded = true),
            enabled = enabled,
            role = role,
            onClick = {
                if (hapticFeedback) {
                    runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                }
                onClick()
            },
        )
}

/** One short opacity settle per verified content identity, never per episode or recomposition. */
@Composable
internal fun rememberContentReplacementMotion(
    identity: Any,
): androidx.compose.animation.core.Animatable<Float, AnimationVector1D> {
    val alpha = remember { androidx.compose.animation.core.Animatable(1f) }
    var previous by remember { mutableStateOf(identity) }
    val motion = cinematicMotionEnabled()
    LaunchedEffect(identity, motion) {
        val changed = previous != identity
        previous = identity
        if (changed && motion) {
            alpha.snapTo(0.88f)
            alpha.animateTo(1f, CinematicTokens.fastTween())
        } else {
            alpha.snapTo(1f)
        }
    }
    return alpha
}

/**
 * Compose 1.10 keeps an interrupted destination in its original placement order.
 * Reuse each live enter transform so its placement z-order can follow the selected destination.
 * Entries are released with the outgoing content, not accumulated across navigation history.
 */
internal class CinematicContentTransforms {
    private val live = mutableMapOf<Pair<String, Any>, androidx.compose.animation.ContentTransform>()
    fun get(key: String, variant: Any, create: () -> androidx.compose.animation.ContentTransform) =
        live.getOrPut(key to variant, create)
    fun select(key: String) {
        live.forEach { (identity, transform) -> transform.targetContentZIndex = if (identity.first == key) 1f else 0f }
    }
    fun forget(key: String) {
        live.keys.removeAll { it.first == key }
    }
}

/**
 * Top-level kineticSpring helper specification for Project Kinetic animations.
 */
fun <T> kineticSpring(): androidx.compose.animation.core.SpringSpec<T> = CinematicTokens.kineticSpring()
fun <T> springPlayful(): androidx.compose.animation.core.SpringSpec<T> = CinematicTokens.springPlayful()
fun <T> springBalanced(): androidx.compose.animation.core.SpringSpec<T> = CinematicTokens.springBalanced()
fun <T> springRestrained(): androidx.compose.animation.core.SpringSpec<T> = CinematicTokens.springRestrained()
