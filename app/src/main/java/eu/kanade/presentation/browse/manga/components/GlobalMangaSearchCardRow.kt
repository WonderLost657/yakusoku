package eu.kanade.presentation.browse.manga.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.browse.InLibraryBadge
import eu.kanade.presentation.library.components.CommonEntryItemDefaults
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicPressFeedback
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.entries.manga.model.MangaCover
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun GlobalMangaSearchCardRow(
    titles: List<Manga>,
    getManga: @Composable (Manga) -> State<Manga>,
    onClick: (Manga) -> Unit,
    onLongClick: (Manga) -> Unit,
) {
    if (titles.isEmpty()) {
        EmptyResultItem()
        return
    }

    LazyRow(
        contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(
            items = titles,
            key = { "${it.source}-${it.id}-${it.url}" },
        ) {
            val title by getManga(it)
            MangaItem(
                mangaId = title.id,
                title = title.title,
                cover = title.asMangaCover(),
                isFavorite = title.favorite,
                onClick = { onClick(title) },
                onLongClick = { onLongClick(title) },
            )
        }
    }
}

@Composable
private fun MangaItem(
    mangaId: Long,
    title: String,
    cover: MangaCover,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val pressSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(104.dp)
            .cinematicPressFeedback(pressSource)
            .combinedClickable(
                interactionSource = pressSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-mangaId),
                model = cover,
                title = title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePosterV2,
                contentDescription = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isFavorite) CommonEntryItemDefaults.BrowseFavoriteCoverAlpha else 1f),
            )
            if (isFavorite) {
                Box(modifier = Modifier.padding(6.dp)) {
                    InLibraryBadge(enabled = true)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = title.ifBlank { stringResource(MR.strings.unknown_title) },
            style = CinematicTokens.BodySmallStyle,
            color = CinematicTokens.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyResultItem() {
    Text(
        text = stringResource(MR.strings.no_results_found),
        style = CinematicTokens.BodySmallStyle,
        color = CinematicTokens.TextSecondary,
        modifier = Modifier.padding(
            horizontal = CinematicTokens.OuterMarginPhone,
            vertical = 10.dp,
        ),
    )
}
