package eu.kanade.presentation.entries.manga.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.request.ImageRequest
import coil3.request.crossfade
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.entries.components.DotSeparatorText
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicGenreChip
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.system.copyToClipboard
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clickableNoIndication
import java.time.Instant
import java.time.temporal.ChronoUnit

private val whitespaceLineRegex = Regex("[\\r\\n]{2,}", setOf(RegexOption.MULTILINE))

@Composable
fun MangaInfoBox(
    isTabletUi: Boolean,
    appBarPadding: Dp,
    manga: Manga,
    sourceName: String,
    isStubSource: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        val context = LocalContext.current
        val backdropImageModel = remember(manga, context) {
            ImageRequest.Builder(context)
                .data(manga)
                .crossfade(false)
                .build()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTabletUi) 320.dp else 280.dp),
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-manga.id),
                model = backdropImageModel,
                title = manga.title,
                aspectRatio = null,
                shape = RectangleShape,
                contentDescription = null,
                modifier = Modifier
                    .matchParentSize()
                    .clickable(onClick = onCoverClick),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(CinematicTokens.heroScrim(CinematicTokens.Canvas)),
            )
        }

        CompositionLocalProvider(LocalContentColor provides CinematicTokens.TextPrimary) {
            if (!isTabletUi) {
                MangaAndSourceTitlesSmall(
                    appBarPadding = appBarPadding,
                    manga = manga,
                    sourceName = sourceName,
                    isStubSource = isStubSource,
                    onCoverClick = onCoverClick,
                    doSearch = doSearch,
                )
            } else {
                MangaAndSourceTitlesLarge(
                    appBarPadding = appBarPadding,
                    manga = manga,
                    sourceName = sourceName,
                    isStubSource = isStubSource,
                    onCoverClick = onCoverClick,
                    doSearch = doSearch,
                )
            }
        }
    }
}

@Composable
fun MangaActionRow(
    favorite: Boolean,
    trackingCount: Int,
    nextUpdate: Instant?,
    isUserIntervalMode: Boolean,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: () -> Unit,
    onEditIntervalClicked: (() -> Unit)?,
    onEditCategory: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val nextUpdateDays = remember(nextUpdate) {
        if (nextUpdate != null) {
            Instant.now().until(nextUpdate, ChronoUnit.DAYS).toInt().coerceAtLeast(0)
        } else {
            null
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MangaTacticalActionButton(
            title = if (favorite) {
                stringResource(MR.strings.in_library)
            } else {
                stringResource(MR.strings.add_to_library)
            },
            icon = if (favorite) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
            tint = if (favorite) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
            selected = favorite,
            onClick = onAddToLibraryClicked,
            onLongClick = onEditCategory,
            modifier = Modifier.weight(1f),
        )
        MangaTacticalActionButton(
            title = when (nextUpdateDays) {
                null -> stringResource(MR.strings.not_applicable)
                0 -> stringResource(MR.strings.manga_interval_expected_update_soon)
                else -> pluralStringResource(
                    MR.plurals.day,
                    count = nextUpdateDays,
                    nextUpdateDays,
                )
            },
            icon = Icons.Default.HourglassEmpty,
            tint = if (isUserIntervalMode) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
            selected = isUserIntervalMode,
            enabled = onEditIntervalClicked != null,
            onClick = { onEditIntervalClicked?.invoke() },
            modifier = Modifier.weight(1f),
        )
        MangaTacticalActionButton(
            title = if (trackingCount == 0) {
                stringResource(MR.strings.manga_tracking_tab)
            } else {
                pluralStringResource(MR.plurals.num_trackers, count = trackingCount, trackingCount)
            },
            icon = if (trackingCount == 0) Icons.Outlined.Sync else Icons.Outlined.Done,
            tint = if (trackingCount == 0) CinematicTokens.TextSecondary else CinematicTokens.AccentGold,
            selected = trackingCount > 0,
            onClick = onTrackingClicked,
            modifier = Modifier.weight(1f),
        )
        if (onWebViewClicked != null) {
            MangaTacticalActionButton(
                title = stringResource(MR.strings.action_web_view),
                icon = Icons.Outlined.Public,
                tint = CinematicTokens.TextSecondary,
                selected = false,
                onClick = onWebViewClicked,
                onLongClick = onWebViewLongClicked,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun MangaPrimaryReadActionRow(
    nextUnreadChapter: Chapter?,
    hasAnyReadProgress: Boolean,
    totalChapters: Int,
    onContinueReading: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (nextUnreadChapter == null) {
        if (totalChapters > 0 && hasAnyReadProgress) {
            Text(
                text = "All $totalChapters chapters read",
                style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                color = CinematicTokens.TextSecondary,
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
            )
        }
        return
    }

    val isInProgress = !nextUnreadChapter.read && nextUnreadChapter.lastPageRead > 0L
    val actionPrefix = when {
        isInProgress -> "Continue reading"
        hasAnyReadProgress -> "Read next chapter"
        else -> "Start reading"
    }
    val chapterLabel = if (nextUnreadChapter.chapterNumber >= 0.0) {
        "Ch. ${formatChapterNumber(nextUnreadChapter.chapterNumber)}"
    } else {
        nextUnreadChapter.name.take(24)
    }
    val progressNote = if (isInProgress) {
        "Page ${nextUnreadChapter.lastPageRead + 1}"
    } else {
        null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CinematicPrimaryButton(
            text = "$actionPrefix · $chapterLabel",
            onClick = onContinueReading,
            icon = Icons.Filled.PlayArrow,
            modifier = Modifier.weight(1f),
        )
        if (progressNote != null) {
            Text(
                text = progressNote,
                style = CinematicTokens.LabelMediumStyle.copy(fontFeatureSettings = "tnum"),
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun MangaTacticalActionButton(
    title: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        shape = CinematicTokens.ShapeCard,
        color = CinematicTokens.Surface,
        border = BorderStroke(
            1.dp,
            if (selected) CinematicTokens.AccentGold.copy(alpha = 0.5f) else CinematicTokens.Divider,
        ),
        modifier = modifier
            .heightIn(min = 56.dp)
            .cinematicPressFeedback(source, enabled = enabled)
            .combinedClickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) tint else CinematicTokens.Disabled,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = CinematicTokens.LabelTagStyle.copy(
                    color = when {
                        !enabled -> CinematicTokens.Disabled
                        selected -> CinematicTokens.AccentGoldText
                        else -> CinematicTokens.TextSecondary
                    },
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun ExpandableMangaDescription(
    defaultExpandState: Boolean,
    description: String?,
    tagsProvider: () -> List<String>?,
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        val (expanded, onExpanded) = rememberSaveable {
            mutableStateOf(defaultExpandState)
        }
        val desc = description.takeIf { !it.isNullOrBlank() }
            ?: stringResource(MR.strings.description_placeholder)
        val trimmedDescription = remember(desc) {
            desc.replace(whitespaceLineRegex, "\n").trimEnd()
        }
        val motionEnabled = cinematicMotionEnabled()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp)
                .semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }
                .clickable(
                    role = Role.Button,
                    onClick = { onExpanded(!expanded) },
                )
                .animateContentSize(
                    if (motionEnabled) {
                        tween(
                            durationMillis = CinematicTokens.DurationExpandCollapseMs,
                            easing = CinematicTokens.EasingEmphasized,
                        )
                    } else {
                        snap()
                    },
                ),
        ) {
            Text(
                text = if (expanded) desc else trimmedDescription,
                style = CinematicTokens.BodyMediumStyle,
                color = CinematicTokens.TextSecondary,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(if (expanded) MR.strings.manga_info_collapse else MR.strings.manga_info_expand),
                style = CinematicTokens.LabelMediumStyle,
                color = CinematicTokens.AccentGoldText,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
        }

        val tags = tagsProvider()
        if (!tags.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .animateContentSize(
                        if (motionEnabled) {
                            tween(
                                durationMillis = CinematicTokens.DurationExpandCollapseMs,
                                easing = CinematicTokens.EasingEmphasized,
                            )
                        } else {
                            snap()
                        },
                    )
                    .fillMaxWidth(),
            ) {
                var showMenu by remember { mutableStateOf(false) }
                var tagSelected by remember { mutableStateOf("") }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(MR.strings.action_search)) },
                        onClick = {
                            onTagSearch(tagSelected)
                            showMenu = false
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(MR.strings.action_copy_to_clipboard)) },
                        onClick = {
                            onCopyTagToClipboard(tagSelected)
                            showMenu = false
                        },
                    )
                }
                if (expanded) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = CinematicTokens.OuterMarginPhone),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tags.forEach { tag ->
                            CinematicGenreChip(
                                text = tag,
                                onClick = {
                                    tagSelected = tag
                                    showMenu = true
                                },
                            )
                        }
                    }
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(items = tags) { tag ->
                            CinematicGenreChip(
                                text = tag,
                                onClick = {
                                    tagSelected = tag
                                    showMenu = true
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaAndSourceTitlesLarge(
    appBarPadding: Dp,
    manga: Manga,
    sourceName: String,
    isStubSource: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = appBarPadding + 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CinematicPosterCard(
            width = 160.dp,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onCoverClick,
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-manga.id),
                model = ImageRequest.Builder(context).data(manga).crossfade(false).build(),
                title = manga.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePosterV2,
                contentDescription = stringResource(MR.strings.manga_cover),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        MangaContentInfo(
            title = manga.title,
            author = manga.author,
            artist = manga.artist,
            status = manga.status,
            sourceName = sourceName,
            isStubSource = isStubSource,
            doSearch = doSearch,
            textAlign = TextAlign.Center,
            centered = true,
        )
    }
}

@Composable
private fun MangaAndSourceTitlesSmall(
    appBarPadding: Dp,
    manga: Manga,
    sourceName: String,
    isStubSource: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone)
            .padding(top = appBarPadding + 116.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        CinematicPosterCard(
            width = 96.dp,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onCoverClick,
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-manga.id),
                model = ImageRequest.Builder(context).data(manga).crossfade(false).build(),
                title = manga.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePosterV2,
                contentDescription = stringResource(MR.strings.manga_cover),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            MangaContentInfo(
                title = manga.title,
                author = manga.author,
                artist = manga.artist,
                status = manga.status,
                sourceName = sourceName,
                isStubSource = isStubSource,
                doSearch = doSearch,
            )
        }
    }
}

@Composable
private fun ColumnScope.MangaContentInfo(
    title: String,
    author: String?,
    artist: String?,
    status: Long,
    sourceName: String,
    isStubSource: Boolean,
    doSearch: (query: String, global: Boolean) -> Unit,
    textAlign: TextAlign? = LocalTextStyle.current.textAlign,
    centered: Boolean = false,
) {
    val context = LocalContext.current
    val horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val rowArrangement = if (centered) Arrangement.Center else Arrangement.Start

    Text(
        text = title.ifBlank { stringResource(MR.strings.unknown_title) },
        style = CinematicTokens.ScreenHeadingStyle,
        color = CinematicTokens.TextPrimary,
        modifier = Modifier
            .align(horizontalAlignment)
            .clickableNoIndication(
                onLongClick = {
                    if (title.isNotBlank()) {
                        context.copyToClipboard(title, title)
                    }
                },
                onClick = { if (title.isNotBlank()) doSearch(title, true) },
            ),
        textAlign = textAlign,
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = rowArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.PersonOutline,
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(16.dp),
        )
        Text(
            text = author?.takeIf { it.isNotBlank() } ?: stringResource(MR.strings.unknown_author),
            style = CinematicTokens.BodySmallStyle,
            color = CinematicTokens.TextSecondary,
            modifier = Modifier.clickableNoIndication(
                onLongClick = {
                    if (!author.isNullOrBlank()) {
                        context.copyToClipboard(author, author)
                    }
                },
                onClick = { if (!author.isNullOrBlank()) doSearch(author, true) },
            ),
            textAlign = textAlign,
        )
    }

    if (!artist.isNullOrBlank() && author != artist) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = rowArrangement,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Brush,
                contentDescription = null,
                tint = CinematicTokens.TextSecondary,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(16.dp),
            )
            Text(
                text = artist,
                style = CinematicTokens.BodySmallStyle,
                color = CinematicTokens.TextSecondary,
                modifier = Modifier.clickableNoIndication(
                    onLongClick = { context.copyToClipboard(artist, artist) },
                    onClick = { doSearch(artist, true) },
                ),
                textAlign = textAlign,
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = rowArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = when (status) {
                SManga.ONGOING.toLong() -> Icons.Outlined.Schedule
                SManga.COMPLETED.toLong() -> Icons.Outlined.DoneAll
                SManga.LICENSED.toLong() -> Icons.Outlined.AttachMoney
                SManga.PUBLISHING_FINISHED.toLong() -> Icons.Outlined.Done
                SManga.CANCELLED.toLong() -> Icons.Outlined.Close
                SManga.ON_HIATUS.toLong() -> Icons.Outlined.Pause
                else -> Icons.Outlined.Block
            },
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier
                .padding(end = 4.dp)
                .size(16.dp),
        )
        Text(
            text = when (status) {
                SManga.ONGOING.toLong() -> stringResource(MR.strings.ongoing)
                SManga.COMPLETED.toLong() -> stringResource(MR.strings.completed)
                SManga.LICENSED.toLong() -> stringResource(MR.strings.licensed)
                SManga.PUBLISHING_FINISHED.toLong() -> stringResource(MR.strings.publishing_finished)
                SManga.CANCELLED.toLong() -> stringResource(MR.strings.cancelled)
                SManga.ON_HIATUS.toLong() -> stringResource(MR.strings.on_hiatus)
                else -> stringResource(MR.strings.unknown)
            },
            style = CinematicTokens.BodySmallStyle,
            color = CinematicTokens.TextSecondary,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
        )
        DotSeparatorText()
        if (isStubSource) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(16.dp),
                tint = CinematicTokens.Error,
            )
        }
        Text(
            text = sourceName,
            style = CinematicTokens.BodySmallStyle,
            color = if (isStubSource) CinematicTokens.Error else CinematicTokens.AccentGoldText,
            modifier = Modifier.clickableNoIndication {
                doSearch(sourceName, false)
            },
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
        )
    }
}
