package eu.kanade.presentation.theme

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import cafe.adriel.voyager.navigator.tab.TabNavigator

/** Retain Voyager's per-tab saveable state; no new navigation stack or delayed selection. */
@Composable
fun CinematicTabContent(tabNavigator: TabNavigator, modifier: Modifier = Modifier) {
    val motion = cinematicMotionEnabled()
    val translationPx = with(LocalDensity.current) { 4.dp.roundToPx() }
    val transforms = remember { CinematicContentTransforms() }
    SideEffect { transforms.select(tabNavigator.current.key) }
    AnimatedContent(
        targetState = tabNavigator.current,
        contentKey = { it.key },
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            transforms.get(targetState.key, motion) {
                val transform = if (motion) {
                    (fadeIn(CinematicTokens.tabEnterTween()) +
                        slideInVertically(CinematicTokens.tabEnterTween()) { translationPx }) togetherWith
                        fadeOut(CinematicTokens.tabExitTween())
                } else {
                    EnterTransition.None togetherWith ExitTransition.None
                }
                transform.using(null)
            }
        },
        label = "tabContent",
    ) { tab ->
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
