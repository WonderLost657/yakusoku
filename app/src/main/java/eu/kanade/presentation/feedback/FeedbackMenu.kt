package eu.kanade.presentation.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.feedback.forTarget
import eu.kanade.domain.feedback.observeTarget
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
    key(target.key, account) {
        FeedbackMenuControl(reaction, target.episodeKey != null, modifier) { choice ->
            repository.toggle(target, choice, account)
        }
    }
}

/** Stateless presentation keeps actions and touch bounds independently verifiable. */
@Composable
internal fun FeedbackMenuControl(
    reaction: Reaction,
    isEpisode: Boolean,
    modifier: Modifier = Modifier,
    onReaction: (Reaction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val label = if (isEpisode) "episode" else "anime"
    Box(modifier) {
        eu.kanade.presentation.theme.CinematicIconButton(
            icon = when (reaction) {
                Reaction.LIKE -> Icons.Default.ThumbUp
                Reaction.DISLIKE -> Icons.Default.ThumbDown
                Reaction.NEUTRAL -> Icons.Default.MoreVert
            },
            contentDescription = "$label feedback: ${reaction.name.lowercase()}",
            onClick = { expanded = true },
            shape = CircleShape,
            containerColor = Color.Black.copy(alpha = 0.65f),
            tint = Color.White,
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(Reaction.LIKE, Reaction.DISLIKE).forEach { choice ->
                DropdownMenuItem(
                    text = { Text(if (choice == Reaction.LIKE) "Like $label" else "Dislike $label") },
                    leadingIcon = {
                        Icon(
                            if (choice ==
                                Reaction.LIKE
                            ) {
                                Icons.Default.ThumbUp
                            } else {
                                Icons.Default.ThumbDown
                            },
                            null,
                        )
                    },
                    modifier = Modifier.semantics { selected = reaction == choice },
                    onClick = {
                        onReaction(choice)
                        expanded = false
                    },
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
        val episode = if (episodeId !=
            null
        ) {
            runCatching { Injekt.get<GetEpisode>().await(episodeId) }.getOrNull()
        } else {
            null
        }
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
    if (target != null) {
        FeedbackMenu(target, modifier)
    } else {
        item.localAnimeId?.let { LocalFeedbackMenu(it, modifier = modifier) }
    }
}
