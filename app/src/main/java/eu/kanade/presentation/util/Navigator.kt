package eu.kanade.presentation.util

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.zIndex
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.ScreenModelStore
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.core.screen.uniqueScreenKey
import cafe.adriel.voyager.core.stack.StackEvent
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.ScreenTransitionContent
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.domain.ui.model.NavStyle
import eu.kanade.presentation.theme.CinematicContentTransforms
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.plus
import soup.compose.material.motion.animation.materialSharedAxisX
import soup.compose.material.motion.animation.rememberSlideDistance
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/**
 * For invoking back press to the parent activity
 */
val LocalBackPress: ProvidableCompositionLocal<(() -> Unit)?> = staticCompositionLocalOf { null }

private val uiPreferences: UiPreferences by lazy { Injekt.get() }

interface Tab : cafe.adriel.voyager.navigator.tab.Tab {
    suspend fun onReselect(navigator: Navigator) {}

    @Composable
    fun currentNavigationStyle(): NavStyle = uiPreferences.navStyle().collectAsState().value
}

abstract class Screen : Screen {

    override val key: ScreenKey = uniqueScreenKey
}

/**
 * A variant of ScreenModel.coroutineScope except with the IO dispatcher instead of the
 * main dispatcher.
 */
val ScreenModel.ioCoroutineScope: CoroutineScope
    get() = ScreenModelStore.getOrPutDependency(
        screenModel = this,
        name = "ScreenModelIoCoroutineScope",
        factory = { key -> CoroutineScope(Dispatchers.IO + SupervisorJob()) + CoroutineName(key) },
        onDispose = { scope -> scope.cancel() },
    )

interface AssistContentScreen {
    fun onProvideAssistUrl(): String?
}

@Composable
fun DefaultNavigatorScreenTransition(
    navigator: Navigator,
    modifier: Modifier = Modifier,
) {
    val motionEnabled = cinematicMotionEnabled()
    ScreenTransition(
        navigator = navigator,
        transition = {
            val direction = if (navigator.lastEvent != StackEvent.Pop) 1 else -1
            val transform = if (motionEnabled) {
                (
                    fadeIn(CinematicTokens.screenEnterTween()) +
                        slideInHorizontally(CinematicTokens.screenEnterTween()) { direction * (it / 20) }
                    ) togetherWith
                    (
                        fadeOut(CinematicTokens.screenExitTween()) +
                            slideOutHorizontally(CinematicTokens.screenEnterTween()) { -direction * (it / 32) }
                        )
            } else {
                EnterTransition.None togetherWith ExitTransition.None
            }
            transform.using(null)
        },
        modifier = modifier,
    )
}

@Composable
fun ScreenTransition(
    navigator: Navigator,
    transition: AnimatedContentTransitionScope<Screen>.() -> ContentTransform,
    modifier: Modifier = Modifier,
    content: ScreenTransitionContent = { it.Content() },
) {
    val transforms = remember { CinematicContentTransforms() }
    val motion = cinematicMotionEnabled()
    SideEffect { transforms.select(navigator.lastItem.key) }
    AnimatedContent(
        targetState = navigator.lastItem,
        transitionSpec = { transforms.get(targetState.key, navigator.lastEvent to motion) { transition() } },
        modifier = modifier.fillMaxSize(),
        contentKey = { it.key },
        label = "transition",
    ) { screen ->
        DisposableEffect(screen.key) { onDispose { transforms.forget(screen.key) } }
        val active = screen.key == navigator.lastItem.key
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
            navigator.saveableState("transition", screen) { content(screen) }
        }
    }
}
