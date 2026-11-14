package eu.kanade.presentation.feedback

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.forTarget
import eu.kanade.domain.feedback.observeTarget
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Details-only presentation; identity, account isolation, persistence and sync remain repository-owned. */
@Composable
fun AnimeFeedbackButtons(
    target: FeedbackTarget?,
    modifier: Modifier = Modifier,
    repository: FeedbackRepository = Injekt.get(),
) {
    if (target == null) return
    val updates = remember(repository, target.key) { repository.state.observeTarget(target.key) }
    val control by updates.collectAsStateWithLifecycle(initialValue = repository.state.value.forTarget(target.key))
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Reaction.LIKE, Reaction.DISLIKE).forEach { choice ->
            val checked = control.reaction == choice
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val motion = cinematicMotionEnabled()
            val scale by androidx.compose.animation.core.animateFloatAsState(
                if (pressed && motion) 0.94f else 1f,
                animationSpec = CinematicTokens.fastTween(),
                label = "animeReactionPress",
            )
            val tint by animateColorAsState(
                if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = CinematicTokens.fastTween(),
                label = "animeReactionTint",
            )
            IconToggleButton(
                checked = checked,
                onCheckedChange = { repository.toggle(target, choice, control.account) },
                interactionSource = interaction,
                modifier = Modifier.size(48.dp).semantics { selected = checked },
                colors = IconButtonDefaults.iconToggleButtonColors(
                    containerColor = Color.Transparent,
                    checkedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                ),
            ) {
                Icon(
                    if (choice == Reaction.LIKE) Icons.Default.ThumbUp else Icons.Default.ThumbDown,
                    contentDescription = if (choice == Reaction.LIKE) "Like anime" else "Dislike anime",
                    tint = tint,
                    modifier = Modifier.size(20.dp).graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    },
                )
            }
        }
    }
}
