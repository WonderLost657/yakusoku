package eu.kanade.presentation.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cafe.adriel.voyager.navigator.tab.Tab
import cafe.adriel.voyager.navigator.tab.TabNavigator
import eu.kanade.domain.ui.MediaMode

internal val LocalFloatingPillPadding = compositionLocalOf { 0.dp }

internal data class MediaDestination(val mode: MediaMode, val tab: Tab)

/** Retain Voyager's per-tab saveable state; no new navigation stack or delayed selection. */
@Composable
internal fun CinematicTabContent(
    tabNavigator: TabNavigator,
    modifier: Modifier = Modifier,
    transition: Transition<MediaDestination> =
        updateTransition(MediaDestination(MediaMode.ANIME, tabNavigator.current)),
) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val distance = with(LocalDensity.current) { 6.dp.roundToPx() }
    val motion = cinematicMotionEnabled()
    val translationPx = with(LocalDensity.current) { 6.dp.roundToPx() }
    val transforms = remember { CinematicContentTransforms() }
    SideEffect { transforms.select(tabNavigator.current.key) }
    transition.AnimatedContent(
        contentKey = { it.tab.key },
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            val switching = initialState.mode != targetState.mode
            transforms.get(targetState.tab.key, motion to switching) {
                val transform = if (motion && switching) {
                    val offset = distance * direction * if (targetState.mode == MediaMode.MANGA) 1 else -1
                    (
                        fadeIn(tween(200, easing = CinematicTokens.EasingDecelerate)) +
                            slideInHorizontally(tween(200, easing = CinematicTokens.EasingDecelerate)) {
                                offset
                            }
                        ) togetherWith
                        fadeOut(tween(140, easing = CinematicTokens.EasingAccelerate))
                } else if (motion) {
                    (
                        fadeIn(CinematicTokens.tabEnterTween()) +
                            slideInVertically(CinematicTokens.tabEnterTween()) { translationPx }
                        ) togetherWith
                        fadeOut(CinematicTokens.tabExitTween())
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
                transform.using(null)
            }
        },
    ) { destination ->
        val tab = destination.tab
        DisposableEffect(tab.key) { onDispose { transforms.forget(tab.key) } }
        val active = tab.key == tabNavigator.current.key
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(if (active) 1f else 0f)
                .then(
                    if (active) {
                        Modifier
                    } else {
                        Modifier
                            .clearAndSetSemantics {}
                            .pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                    },
                ),
        ) {
            tabNavigator.saveableState(key = "currentTab", tab) { tab.Content() }
        }
    }
}
