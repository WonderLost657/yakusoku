package eu.kanade.presentation.history.manga.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.util.lang.toTimestampString
import tachiyomi.domain.history.manga.model.MangaHistoryWithRelations
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun MangaHistoryItem(
    history: MangaHistoryWithRelations,
    onClickCover: () -> Unit,
    onClickResume: () -> Unit,
    onClickDelete: () -> Unit,
    onClickFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    chapterName: String? = null,
    scanlator: String? = null,
    lastPageRead: Long = 0L,
    isChapterRead: Boolean = false,
    sourceName: String = "",
) {
    val pressSource = remember { MutableInteractionSource() }
    val readAt = remember(history.readAt) { history.readAt?.toTimestampString().orEmpty() }

    val chapterIdentity = remember(history.chapterNumber, chapterName) {
        formatHistoryChapterIdentity(history.chapterNumber, chapterName)
    }

    val progressAndTime = remember(isChapterRead, lastPageRead, readAt, scanlator, sourceName) {
        val progressLabel = when {
            !isChapterRead && lastPageRead > 0L -> "Page ${lastPageRead + 1}"
            isChapterRead -> "Finished"
            else -> null
        }
        listOfNotNull(
            progressLabel,
            readAt.takeIf { it.isNotBlank() },
            scanlator?.takeIf { it.isNotBlank() },
            sourceName.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 88.dp)
                .cinematicPressFeedback(pressSource)
                .clickable(
                    interactionSource = pressSource,
                    indication = androidx.compose.foundation.LocalIndication.current,
                    onClick = onClickResume,
                )
                .padding(horizontal = CinematicTokens.RowHorizontalPadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-history.mangaId),
                model = history.coverData,
                title = history.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePosterV2,
                contentDescription = history.title,
                modifier = Modifier
                    .width(54.dp)
                    .clickable(onClick = onClickCover),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = history.title,
                    style = CinematicTokens.AnimeTitleMediumStyle,
                    color = CinematicTokens.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = chapterIdentity,
                    style = CinematicTokens.BodyMediumStyle,
                    color = if (!isChapterRead && lastPageRead > 0L) {
                        CinematicTokens.AccentGoldText
                    } else {
                        CinematicTokens.TextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (progressAndTime.isNotBlank()) {
                    Text(
                        text = progressAndTime,
                        style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!history.coverData.isMangaFavorite) {
                IconButton(
                    onClick = onClickFavorite,
                    modifier = Modifier.sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(MR.strings.add_to_library),
                        tint = CinematicTokens.AccentGold,
                    )
                }
            }

            IconButton(
                onClick = onClickDelete,
                modifier = Modifier.sizeIn(
                    minWidth = CinematicTokens.ControlTouchTarget,
                    minHeight = CinematicTokens.ControlTouchTarget,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(MR.strings.action_delete),
                    tint = CinematicTokens.TextSecondary,
                )
            }
        }
        HorizontalDivider(
            color = CinematicTokens.Divider,
            modifier = Modifier.padding(horizontal = CinematicTokens.RowHorizontalPadding),
        )
    }
}

internal fun formatHistoryChapterIdentity(chapterNumber: Double, chapterName: String?): String {
    val formattedNumber = if (chapterNumber >= 0.0) {
        "Ch. ${formatChapterNumber(chapterNumber)}"
    } else {
        null
    }
    val cleanName = chapterName?.trim()?.takeIf { it.isNotEmpty() }
    return when {
        formattedNumber != null && cleanName != null -> {
            val genericCh = "Chapter ${formatChapterNumber(chapterNumber)}"
            if (cleanName.equals(formattedNumber, ignoreCase = true) ||
                cleanName.equals(genericCh, ignoreCase = true)
            ) {
                formattedNumber
            } else {
                "$formattedNumber · $cleanName"
            }
        }
        formattedNumber != null -> formattedNumber
        cleanName != null -> cleanName
        else -> "Chapter"
    }
}

@PreviewLightDark
@Composable
internal fun HistoryItemPreviews(
    @PreviewParameter(MangaHistoryWithRelationsProvider::class)
    historyWithRelations: MangaHistoryWithRelations,
) {
    TachiyomiPreviewTheme {
        Surface {
            MangaHistoryItem(
                history = historyWithRelations,
                chapterName = "Chapter 10.2",
                lastPageRead = 4L,
                sourceName = "Controlled Source",
                onClickCover = {},
                onClickResume = {},
                onClickDelete = {},
                onClickFavorite = {},
            )
        }
    }
}
