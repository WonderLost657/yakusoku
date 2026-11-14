package eu.kanade.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.tachiyomi.ui.home.HomeMediaItem

/** One artwork/title action; metadata stays below the image rather than obscuring it. */
@Composable
fun AnimeCatalogCard(item: HomeMediaItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().cinematicCardAction(item.title, onClick)) {
        AsyncImage(
            model = item.coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(CinematicTokens.PosterAspectRatio)
                .clip(CinematicTokens.ShapePoster).background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        Text(
            item.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 8.dp),
        )
        val metadata = listOfNotNull(item.year, item.format).filter { it.isNotBlank() }.joinToString(" • ")
        if (metadata.isNotEmpty()) {
            Text(
                metadata,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
