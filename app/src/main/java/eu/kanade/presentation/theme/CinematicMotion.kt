package eu.kanade.presentation.theme

import androidx.compose.runtime.getValue
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import android.provider.Settings

/** Compose scales finite animations itself; explicitly gate spatial and repeating motion. */
@Composable
fun cinematicMotionEnabled(): Boolean {
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor
    val context = LocalContext.current
    return (scale ?: Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)) > 0f
}

fun <T> cinematicPressSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

/** One action and one focus target for the artwork plus its caption; feedback stays contextual. */
fun androidx.compose.ui.Modifier.cinematicCardAction(label: String, onClick: () -> Unit): androidx.compose.ui.Modifier =
    composed {
        val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        val pressed by source.collectIsPressedAsState()
        val motion = cinematicMotionEnabled()
        val scale by androidx.compose.animation.core.animateFloatAsState(
            if (pressed && motion) 0.98f else 1f,
            cinematicPressSpring(),
            label = "contentCardPress",
        )
        this.graphicsLayer { scaleX = scale; scaleY = scale }
            .clickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick,
            ).semantics { contentDescription = label }
    }
