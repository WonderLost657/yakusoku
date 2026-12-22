package eu.kanade.presentation.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.canonicalAnimeTransitionKey
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.tachiyomi.ui.home.HomeMediaItem

/** Clean Cinematic Noir 2:3 anime poster card with zero overlaid badges or text. */
@Composable
fun AnimeCatalogCard(
    item: HomeMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitleOverride: String? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .cinematicCardAction(item.title, onClick),
    ) {
        CinematicAsyncArtwork(
            transitionKey = canonicalAnimeTransitionKey(item.localAnimeId, item.anilistId?.toLong(), item.id),
            model = item.coverUrl,
            title = item.title,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            shape = CinematicTheme.shapes.poster,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = item.title,
            style = CinematicTokens.LabelLargeStyle,
            color = CinematicTokens.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        val metadata = subtitleOverride ?: listOfNotNull(item.studio, item.year, item.format)
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString(", ")
        if (metadata.isNotEmpty()) {
            Text(
                text = metadata,
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
