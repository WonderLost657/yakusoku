package eu.kanade.presentation.entries.anime.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.browse.InLibraryBadge
import eu.kanade.presentation.library.components.CommonEntryItemDefaults
import eu.kanade.presentation.library.components.EntryComfortableGridItem
import eu.kanade.presentation.library.components.EntryCompactGridItem
import eu.kanade.presentation.theme.CinematicTokens
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeRelationGroup
import tachiyomi.domain.entries.anime.model.asAnimeCover
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.presentation.core.components.material.padding
import kotlin.math.ceil

private val RELATED_ITEM_WIDTH = 96.dp
private const val MAX_ITEMS_PER_ROW = 3

@Composable
fun RelatedAnimeRows(
    relations: List<AnimeRelationGroup>,
    displayMode: LibraryDisplayMode,
    onRelatedClick: (Anime) -> Unit,
    onRelatedLongClick: (Anime) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (relations.isEmpty()) return

        val relatedAnimes = relations.flatMap { it.anime }.distinctBy { it.id }
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(relatedAnimes, key = { it.id }) { anime ->
                Column(
                    modifier = Modifier
                        .width(108.dp)
                        .clickable { onRelatedClick(anime) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(CinematicTokens.PosterAspectRatio)
                            .clip(CinematicTokens.ShapePoster)
                            .border(1.dp, CinematicTokens.Divider, CinematicTokens.ShapePoster)
                            .background(CinematicTokens.Surface),
                    ) {
                        coil3.compose.AsyncImage(
                            model = anime.asAnimeCover(),
                            contentDescription = anime.title,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Text(
                        text = anime.title,
                        style = CinematicTokens.LabelMediumStyle,
                        color = CinematicTokens.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
}

@Composable
private fun RelatedAnimeItem(
    anime: Anime,
    displayMode: LibraryDisplayMode,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val coverAlpha = if (anime.favorite) CommonEntryItemDefaults.BrowseFavoriteCoverAlpha else 1f

    when (displayMode) {
        LibraryDisplayMode.ComfortableGrid,
        LibraryDisplayMode.List,
        -> {
            EntryComfortableGridItem(
                title = anime.title,
                titleMaxLines = 3,
                coverData = anime.asAnimeCover(),
                coverAlpha = coverAlpha,
                coverBadgeStart = { InLibraryBadge(enabled = anime.favorite) },
                onClick = onClick,
                onLongClick = onLongClick,
            )
        }
        LibraryDisplayMode.CompactGrid -> {
            EntryCompactGridItem(
                title = anime.title,
                coverData = anime.asAnimeCover(),
                coverAlpha = coverAlpha,
                coverBadgeStart = { InLibraryBadge(enabled = anime.favorite) },
                onClick = onClick,
                onLongClick = onLongClick,
            )
        }
        LibraryDisplayMode.CoverOnlyGrid -> {
            EntryCompactGridItem(
                coverData = anime.asAnimeCover(),
                coverAlpha = coverAlpha,
                coverBadgeStart = { InLibraryBadge(enabled = anime.favorite) },
                onClick = onClick,
                onLongClick = onLongClick,
            )
        }
    }
}

private fun List<AnimeRelationGroup>.packRows(maxPerRow: Int): List<List<AnimeRelationGroup>> {
    if (isEmpty()) return emptyList()

    val total = sumOf { it.anime.size }
    val rowCount = ceil(total / maxPerRow.toDouble()).toInt()
    val base = total / rowCount
    val remainder = total % rowCount

    val rows = mutableListOf<List<AnimeRelationGroup>>()
    var current = mutableListOf<AnimeRelationGroup>()
    var filled = 0
    var cap = base + if (remainder > 0) 1 else 0

    forEach { relation ->
        val size = relation.anime.size
        if (current.isNotEmpty() && filled + size > cap) {
            rows += current
            current = mutableListOf()
            filled = 0
            cap = base + if (rows.size < remainder) 1 else 0
            if (cap < size) cap = maxPerRow
        }
        current += relation
        filled += size
    }
    if (current.isNotEmpty()) rows += current

    return rows
}
