package eu.kanade.presentation.entries.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import coil3.compose.AsyncImage
import eu.kanade.domain.feedback.FeedbackTarget
import eu.kanade.presentation.feedback.FeedbackMenu
import eu.kanade.presentation.feedback.LocalFeedbackMenu
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.util.rememberResourceBitmapPainter
import eu.kanade.tachiyomi.R
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeCover

enum class ItemCover(val ratio: Float) {
    Square(1f / 1f),
    Book(2f / 3f),
    Thumb(16f / 9f),
    ;

    @Composable
    operator fun invoke(
        data: Any?,
        modifier: Modifier = Modifier,
        contentDescription: String = "",
        shape: Shape = CinematicTokens.ShapePoster,
        onClick: (() -> Unit)? = null,
        showFeedback: Boolean = true,
    ) {
        val clickModifier = if (onClick != null) {
            Modifier.clickable(
                role = Role.Button,
                onClick = onClick,
            )
        } else {
            Modifier
        }
        Box(modifier = modifier.aspectRatio(ratio).clip(shape)) {
            when (data) {
                is AnimeCover -> {
                    CinematicAsyncArtwork(
                        transitionKey = CinematicArtworkTransitionKey(data.animeId),
                        model = data,
                        title = contentDescription.ifBlank { "Anime" },
                        aspectRatio = ratio,
                        shape = shape,
                        contentDescription = contentDescription.ifBlank { null },
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize().then(clickModifier),
                    )
                }
                is Anime -> {
                    CinematicAsyncArtwork(
                        transitionKey = CinematicArtworkTransitionKey(data.id),
                        model = data,
                        title = data.title,
                        aspectRatio = ratio,
                        shape = shape,
                        contentDescription = contentDescription.ifBlank { null },
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize().then(clickModifier),
                    )
                }
                else -> {
                    AsyncImage(
                        model = data,
                        placeholder = ColorPainter(CoverPlaceholderColor),
                        error = rememberResourceBitmapPainter(id = R.drawable.cover_error),
                        contentDescription = contentDescription,
                        modifier = Modifier.fillMaxSize().then(clickModifier),
                        contentScale = ContentScale.Crop,
                        filterQuality = FilterQuality.Medium,
                    )
                }
            }
            if (showFeedback) {
                when (data) {
                    is Anime -> FeedbackMenu(FeedbackTarget.anime(data), Modifier.align(Alignment.TopEnd))
                    is AnimeCover -> LocalFeedbackMenu(data.animeId, modifier = Modifier.align(Alignment.TopEnd))
                }
            }
        }
    }
}

private val CoverPlaceholderColor = CinematicTokens.SurfaceContainer
