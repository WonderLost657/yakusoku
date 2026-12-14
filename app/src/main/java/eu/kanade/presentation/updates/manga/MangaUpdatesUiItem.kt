package eu.kanade.presentation.updates.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.relativeDateText
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.util.animateItemFastScroll
import eu.kanade.presentation.util.relativeTimeSpanString
import eu.kanade.tachiyomi.ui.updates.manga.MangaUpdatesItem
import eu.kanade.tachiyomi.util.lang.toLocalDate
import tachiyomi.domain.updates.manga.model.MangaUpdatesWithRelations
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

internal fun LazyListScope.mangaUpdatesLastUpdatedItem(
    lastUpdated: Long,
) {
    item(key = "mangaUpdates-lastUpdated") {
        val label = if (lastUpdated > 0L) {
            stringResource(MR.strings.updates_last_update_info, relativeTimeSpanString(lastUpdated))
        } else {
            "Library has not been refreshed yet"
        }
        Text(
            text = label,
            style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
            color = CinematicTokens.TextSecondary,
            modifier = Modifier
                .animateItem(fadeInSpec = null, fadeOutSpec = null)
                .padding(horizontal = CinematicTokens.RowHorizontalPadding, vertical = 6.dp),
        )
    }
}

internal fun LazyListScope.mangaUpdatesUiItems(
    uiModels: List<MangaUpdatesUiModel>,
    selectionMode: Boolean,
    onUpdateSelected: (MangaUpdatesItem, Boolean, Boolean, Boolean) -> Unit,
    onClickCover: (MangaUpdatesItem) -> Unit,
    onClickUpdate: (MangaUpdatesItem) -> Unit,
) {
    items(
        items = uiModels,
        contentType = {
            when (it) {
                is MangaUpdatesUiModel.Header -> "header"
                is MangaUpdatesUiModel.MangaGroup -> "manga_group"
            }
        },
        key = {
            when (it) {
                is MangaUpdatesUiModel.Header -> "mangaUpdatesHeader-${it.date}"
                is MangaUpdatesUiModel.MangaGroup -> "mangaUpdatesGroup-${it.date}-${it.mangaId}"
            }
        },
    ) { model ->
        when (model) {
            is MangaUpdatesUiModel.Header -> {
                Text(
                    text = "Discovered · ${relativeDateText(model.date)}",
                    style = CinematicTokens.OverlineStyle,
                    color = CinematicTokens.AccentGold,
                    modifier = Modifier
                        .animateItemFastScroll()
                        .semantics { heading() }
                        .padding(
                            start = CinematicTokens.RowHorizontalPadding,
                            end = CinematicTokens.RowHorizontalPadding,
                            top = 14.dp,
                            bottom = 6.dp,
                        ),
                )
            }
            is MangaUpdatesUiModel.MangaGroup -> {
                MangaUpdatesGroupCard(
                    group = model,
                    selectionMode = selectionMode,
                    onClickSeries = { onClickCover(model.items.first()) },
                    onClickChapter = { updatesItem ->
                        if (selectionMode) {
                            onUpdateSelected(updatesItem, !updatesItem.selected, true, false)
                        } else {
                            onClickUpdate(updatesItem)
                        }
                    },
                    onLongClickChapter = { updatesItem ->
                        onUpdateSelected(updatesItem, !updatesItem.selected, true, true)
                    },
                    modifier = Modifier
                        .animateItemFastScroll()
                        .padding(horizontal = CinematicTokens.RowHorizontalPadding, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun MangaUpdatesGroupCard(
    group: MangaUpdatesUiModel.MangaGroup,
    selectionMode: Boolean,
    onClickSeries: () -> Unit,
    onClickChapter: (MangaUpdatesItem) -> Unit,
    onLongClickChapter: (MangaUpdatesItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val headerSource = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .cinematicPressFeedback(headerSource, enabled = !selectionMode)
                    .clickable(
                        enabled = !selectionMode,
                        interactionSource = headerSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClickSeries,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CinematicAsyncArtwork(
                    transitionKey = CinematicArtworkTransitionKey(-group.mangaId),
                    model = group.coverData,
                    title = group.mangaTitle,
                    aspectRatio = CinematicTokens.PosterAspectRatio,
                    shape = CinematicTokens.ShapePosterV2,
                    contentDescription = null,
                    modifier = Modifier.width(44.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = group.mangaTitle,
                        style = CinematicTokens.AnimeTitleMediumStyle,
                        color = CinematicTokens.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val seriesMeta = buildList {
                        if (group.sourceName.isNotBlank()) add(group.sourceName)
                        if (group.items.size > 1) add("${group.items.size} chapters")
                    }.joinToString(" · ")
                    if (seriesMeta.isNotBlank()) {
                        Text(
                            text = seriesMeta,
                            style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
                            color = CinematicTokens.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            group.items.forEach { updatesItem ->
                HorizontalDivider(color = CinematicTokens.Divider)
                MangaUpdatesChapterRow(
                    update = updatesItem.update,
                    selected = updatesItem.selected,
                    selectionMode = selectionMode,
                    onClick = { onClickChapter(updatesItem) },
                    onLongClick = { onLongClickChapter(updatesItem) },
                )
            }
        }
    }
}

@Composable
private fun MangaUpdatesChapterRow(
    update: MangaUpdatesWithRelations,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val rowBg = if (selected) CinematicTokens.ElevatedGraphite else CinematicTokens.Surface
    val titleColor = if (update.read) CinematicTokens.Disabled else CinematicTokens.TextPrimary
    val metaColor = if (update.read) CinematicTokens.Disabled else CinematicTokens.TextSecondary

    val readStatusText = when {
        update.read -> "Read"
        update.lastPageRead > 0L -> stringResource(MR.strings.chapter_progress, update.lastPageRead + 1)
        else -> "Unread"
    }
    val timestampText = formatUpdateTimestampLabel(
        dateUpload = update.dateUpload,
        dateFetch = update.dateFetch,
    )
    val metadataLine = listOfNotNull(
        readStatusText,
        update.scanlator?.takeIf { it.isNotBlank() },
        timestampText,
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .semantics { this.selected = selected }
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .heightIn(min = 56.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!update.read) {
                    Icon(
                        imageVector = Icons.Filled.Circle,
                        contentDescription = stringResource(MR.strings.unread),
                        modifier = Modifier.size(8.dp),
                        tint = CinematicTokens.AccentGold,
                    )
                }
                if (update.bookmark) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = stringResource(MR.strings.action_filter_bookmarked),
                        modifier = Modifier.size(14.dp),
                        tint = CinematicTokens.AccentGold,
                    )
                }
                Text(
                    text = update.chapterName,
                    style = CinematicTokens.BodyMediumStyle,
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Text(
                text = metadataLine,
                style = CinematicTokens.MetadataStyle.copy(fontFeatureSettings = "tnum"),
                color = if (!update.read && update.lastPageRead > 0L) CinematicTokens.AccentGoldText else metaColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (selectionMode) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .then(
                        if (selected) {
                            Modifier.background(CinematicTokens.AccentGold)
                        } else {
                            Modifier.border(1.5.dp, CinematicTokens.TextSecondary, CircleShape)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = CinematicTokens.OnAccent,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

/**
 * Distinguishes source-provided publication timestamps from Yakusoku discovery time.
 * SyncChaptersWithSource populates dateUpload == nowMillis (~dateFetch) when the source
 * omits publication dates, so only treat dateUpload as a source release timestamp when
 * it materially precedes discovery time.
 */
@Composable
internal fun formatUpdateTimestampLabel(
    dateUpload: Long,
    dateFetch: Long,
): String? {
    val hasDistinctPublicationTime = dateUpload > 0L && (dateFetch <= 0L || dateUpload < dateFetch - 60_000L)
    return when {
        hasDistinctPublicationTime -> "Published ${relativeDateText(dateUpload.toLocalDate())}"
        dateFetch > 0L -> "Discovered ${relativeTimeSpanString(dateFetch)}"
        else -> null
    }
}
