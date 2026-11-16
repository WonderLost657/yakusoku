package eu.kanade.tachiyomi.ui.player.controls.components.dialogs

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled

/** Bounded side panel keeps the video visible and gives Back/outside tap identical behavior. */
@Composable
internal fun PlayerEpisodeDrawer(title: String, onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    val motion = cinematicMotionEnabled()
    val dismiss by rememberUpdatedState(onDismissRequest)
    var closing by remember { mutableStateOf(false) }
    val progress = animateFloatAsState(
        targetValue = if (visible && !closing) 1f else 0f,
        animationSpec = if (motion) CinematicTokens.springPlayful() else androidx.compose.animation.core.snap(),
        label = "episodeDrawer",
    )
    LaunchedEffect(Unit) { visible = true }
    val close = {
        if (!closing) {
            closing = true
            visible = false
            dismiss()
        }
    }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = close)
        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(Color.Black.copy(alpha = 0.50f * progress.value)) }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = close,
                    ),
            )
            val distance = with(LocalDensity.current) { 48.dp.toPx() }
            Surface(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .systemBarsPadding()
                    .widthIn(max = 380.dp)
                    .fillMaxWidth(0.9f)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = if (motion) distance * (1f - progress.value) else 0f
                        alpha = progress.value
                    }
                    .semantics {
                        paneTitle = title
                        dismiss {
                            close()
                            true
                        }
                    },
                shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                color = CinematicTokens.GlassElevated,
                border = BorderStroke(1.dp, CinematicTokens.glassElevatedBorder()),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        IconButton(
                            onClick = close,
                            modifier = Modifier.semantics { contentDescription = "Close episodes" },
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    }
                    Box(Modifier.weight(1f)) { content() }
                }
            }
        }
    }
}
