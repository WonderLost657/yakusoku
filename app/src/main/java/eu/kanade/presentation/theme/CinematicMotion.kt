package eu.kanade.presentation.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Additional product preference (e.g. Player). It can only reduce system motion. */
val LocalCinematicReducedMotion = staticCompositionLocalOf { false }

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
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    val durationScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val enabledScale = if (systemScale > 0f && (durationScale?.scaleFactor ?: 1f) > 0f) 1f else 0f
    CompositionLocalProvider(LocalSystemMotionScale provides enabledScale, content = content)
}

/** Compose scales finite animations itself; gate spatial motion and product opt-outs too. */
@Composable
fun cinematicMotionEnabled(): Boolean {
    val provided = LocalSystemMotionScale.current
    if (provided != null) return !LocalCinematicReducedMotion.current && provided > 0f
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
    val fallback = Settings.Global.getFloat(
        LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
    )
    return !LocalCinematicReducedMotion.current && fallback > 0f && (scale?.scaleFactor ?: 1f) > 0f
}

fun <T> cinematicPressSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)

/** Read the animated value in a layer, so frames do not recompose the control or its rail. */
@Composable
internal fun rememberCinematicPressScale(source: InteractionSource, enabled: Boolean = true): State<Float> {
    val pressed by source.collectIsPressedAsState()
    val motion = cinematicMotionEnabled()
    return animateFloatAsState(
        targetValue = if (enabled && pressed && motion) CinematicTokens.PressScale else 1f,
        animationSpec = if (!motion || !enabled) snap() else tween(
            durationMillis = if (pressed) CinematicTokens.DurationPressMs else CinematicTokens.DurationReleaseMs,
            easing = CinematicTokens.EasingStandard,
        ),
        label = "cinematicPress",
    )
}

@Composable
fun Modifier.cinematicPressFeedback(source: InteractionSource, enabled: Boolean = true): Modifier {
    val scale = rememberCinematicPressScale(source, enabled)
    return if (enabled && cinematicMotionEnabled()) graphicsLayer { scaleX = scale.value; scaleY = scale.value } else this
}

/** One click owner; pointer cancellation, scroll slop, focus and ripple stay with Compose. */
fun Modifier.cinematicCardAction(label: String, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    cinematicPressFeedback(source)
        .clickable(interactionSource = source, indication = LocalIndication.current, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }
}

/** One short opacity settle per verified content identity, never per episode or recomposition. */
@Composable
internal fun rememberContentReplacementMotion(identity: Any): androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D> {
    val alpha = remember { androidx.compose.animation.core.Animatable(1f) }
    var previous by remember { mutableStateOf(identity) }
    val motion = cinematicMotionEnabled()
    LaunchedEffect(identity, motion) {
        val changed = previous != identity
        previous = identity
        if (changed && motion) {
            alpha.snapTo(0.88f)
            alpha.animateTo(1f, CinematicTokens.fastTween())
        } else alpha.snapTo(1f)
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
    fun forget(key: String) { live.keys.removeAll { it.first == key } }
}
