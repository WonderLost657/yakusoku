package eu.kanade.presentation.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import cafe.adriel.voyager.navigator.tab.TabNavigator

/** Retain Voyager's per-tab saveable state; no new navigation stack or delayed selection. */
@Composable
fun CinematicTabContent(tabNavigator: TabNavigator, modifier: Modifier = Modifier) {
    val motion = cinematicMotionEnabled()
    val transforms = remember { CinematicContentTransforms() }
    SideEffect { transforms.select(tabNavigator.current.key) }
    AnimatedContent(
        targetState = tabNavigator.current,
        contentKey = { it.key },
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            transforms.get(targetState.key, motion) { (fadeIn(tween(if (motion) CinematicTokens.DurationTabMs else 0, easing = CinematicTokens.EasingDecelerate)) togetherWith
                fadeOut(tween(if (motion) CinematicTokens.DurationFastMs else 0)))
                .using(null) }
        },
        label = "tabContent",
    ) { tab ->
        DisposableEffect(tab.key) { onDispose { transforms.forget(tab.key) } }
        val active = tab.key == tabNavigator.current.key
        Box(Modifier.fillMaxSize().zIndex(if (active) 1f else 0f)
            .then(if (active) Modifier else Modifier.clearAndSetSemantics {})) {
            tabNavigator.saveableState(key = "currentTab", tab) { tab.Content() }
        }
    }
}
