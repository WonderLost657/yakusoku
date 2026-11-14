package eu.kanade.presentation.feedback

import androidx.compose.animation.Crossfade
import eu.kanade.presentation.theme.CinematicTokens
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.kanade.domain.feedback.observeTarget
import eu.kanade.domain.feedback.forTarget
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import tachiyomi.domain.entries.anime.interactor.GetAnime
import tachiyomi.domain.items.episode.interactor.GetEpisode
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@Composable
fun FeedbackMenu(target: FeedbackTarget?, modifier: Modifier = Modifier) {
    if (target == null) return
    val repository = remember { runCatching { Injekt.get<FeedbackRepository>() }.getOrNull() } ?: return
    val key = target.key
    val updates = remember(repository, key) { repository.state.observeTarget(key) }
    val control by updates.collectAsStateWithLifecycle(initialValue = repository.state.value.forTarget(key))
    val account = control.account
    val reaction = control.reaction
    var expanded by remember(target.key, account) { mutableStateOf(false) }
    val label = if (target.episodeKey == null) "anime" else "episode"
    Box(modifier) {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(48.dp).background(Color.Black.copy(alpha = 0.65f), CircleShape).semantics { contentDescription = "$label feedback: ${reaction.name.lowercase()}" }) {
            Crossfade(targetState = reaction, animationSpec = CinematicTokens.fastTween(), label = "feedbackReaction") { shown ->
                Icon(when (shown) {
                    Reaction.LIKE -> Icons.Default.ThumbUp
                    Reaction.DISLIKE -> Icons.Default.ThumbDown
                    Reaction.NEUTRAL -> Icons.Default.MoreVert
                }, contentDescription = null,
                    tint = if (shown == Reaction.NEUTRAL) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(Reaction.LIKE, Reaction.DISLIKE).forEach { choice ->
                DropdownMenuItem(
                    text = { Text(if (choice == Reaction.LIKE) "Like $label" else "Dislike $label") },
                    leadingIcon = { Icon(if (choice == Reaction.LIKE) Icons.Default.ThumbUp else Icons.Default.ThumbDown, null) },
                    modifier = Modifier.semantics { selected = reaction == choice },
                    onClick = { repository.toggle(target, choice, account); expanded = false },
                    trailingIcon = { if (reaction == choice) Text("✓") },
                )
            }
        }
    }
}

/** Resolve local row IDs to the actual provider/canonical identity before offering a reaction. */
@Composable
fun LocalFeedbackMenu(animeId: Long, episodeId: Long? = null, modifier: Modifier = Modifier) {
    val target by produceState<FeedbackTarget?>(null, animeId, episodeId) {
        value = null
        val animeLookup = runCatching { Injekt.get<GetAnime>() }.getOrNull() ?: return@produceState
        val episode = if (episodeId != null) runCatching { Injekt.get<GetEpisode>().await(episodeId) }.getOrNull() else null
        if (episodeId != null && episode == null) return@produceState
        animeLookup.subscribe(animeId).collect { anime ->
            value = if (episode != null) FeedbackTarget.episode(anime, episode) else FeedbackTarget.anime(anime)
        }
    }
    FeedbackMenu(target, modifier)
}

@Composable
fun MediaFeedbackMenu(item: eu.kanade.tachiyomi.ui.home.HomeMediaItem, modifier: Modifier = Modifier) {
    val target = remember(item) { FeedbackTarget.anime(item) }
    if (target != null) FeedbackMenu(target, modifier)
    else item.localAnimeId?.let { LocalFeedbackMenu(it, modifier = modifier) }
}
