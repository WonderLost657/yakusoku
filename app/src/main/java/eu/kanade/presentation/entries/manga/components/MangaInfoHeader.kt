package eu.kanade.presentation.entries.manga.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import eu.kanade.domain.entries.manga.model.hasCustomCover
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.entries.anime.components.AnimeActionRow
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicGenreChip
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.system.copyToClipboard
import tachiyomi.domain.entries.manga.model.Manga
import tachiyomi.domain.items.chapter.model.Chapter
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clickableNoIndication
import java.time.Instant

private val whitespaceLineRegex = Regex("[\\r\\n]{2,}", setOf(RegexOption.MULTILINE))
private val htmlBreakRegex =
    Regex("""<\s*(?:br\s*/?|/?p(?:\s+[^>]*)?|/?div(?:\s+[^>]*)?)\s*>""", RegexOption.IGNORE_CASE)
private val htmlTagRegex = Regex("""<[^>]+>""")
private val htmlDecimalEntityRegex = Regex("""&#(\d+);""")
private val htmlHexEntityRegex = Regex("""&#[xX]([0-9a-fA-F]+);""")
private val excessNewlinesRegex = Regex("""\n{3,}""")

/**
 * Strips raw HTML tags (turning line/paragraph breaks into newlines) and decodes
 * common HTML entities so synopses render cleanly without raw markup.
 */
fun sanitizeSynopsis(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    var text = raw
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace(htmlBreakRegex, "\n")
        .replace(htmlTagRegex, "")
    text = text
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
    text = htmlDecimalEntityRegex.replace(text) { match ->
        match.groupValues[1].toIntOrNull()?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) }
            ?: match.value
    }
    text = htmlHexEntityRegex.replace(text) { match ->
        match.groupValues[1].toIntOrNull(16)?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) }
            ?: match.value
    }
    text = text.replace("&amp;", "&")
    return text.lines()
        .joinToString("\n") { it.trimEnd() }
        .replace(excessNewlinesRegex, "\n\n")
        .trim()
}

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
    anilistMedia: AnilistMedia? = null,
) {
    Box(modifier = modifier) {
        val context = LocalContext.current
        val backdropData = remember(anilistMedia?.bannerImageUrl, anilistMedia?.coverImageUrl, manga) {
            anilistMedia?.bannerImageUrl?.takeIf { it.isNotBlank() }
                ?: anilistMedia?.coverImageUrl?.takeIf { it.isNotBlank() && manga.thumbnailUrl.isNullOrBlank() }
                ?: manga
        }
        val backdropImageModel = remember(backdropData, context) {
            ImageRequest.Builder(context)
                .data(backdropData)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTabletUi) 360.dp else 340.dp),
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
                    anilistMedia = anilistMedia,
                )
            } else {
                MangaAndSourceTitlesLarge(
                    appBarPadding = appBarPadding,
                    manga = manga,
                    sourceName = sourceName,
                    isStubSource = isStubSource,
                    onCoverClick = onCoverClick,
                    doSearch = doSearch,
                    anilistMedia = anilistMedia,
                )
            }
        }
    }
}

/**
 * Unified 3-slot action row matching [AnimeActionRow]:
 * [Add to library / In library | Like/Dislike | Tracking].
 */
@Composable
fun MangaActionRow(
    favorite: Boolean,
    trackingCount: Int,
    onAddToLibraryClicked: () -> Unit,
    onTrackingClicked: (() -> Unit)?,
    onEditCategory: (() -> Unit)?,
    modifier: Modifier = Modifier,
    feedback: @Composable () -> Unit = {},
) {
    AnimeActionRow(
        favorite = favorite,
        trackingCount = trackingCount,
        onAddToLibraryClicked = onAddToLibraryClicked,
        onTrackingClicked = onTrackingClicked,
        onEditCategory = onEditCategory,
        modifier = modifier,
        feedback = feedback,
    )
}

/**
 * Backwards-compatible overload delegating to the unified 3-slot action row.
 * Secondary actions (WebView, Update schedule) live in the top-bar overflow menu.
 */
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
    feedback: @Composable () -> Unit = {},
) {
    MangaActionRow(
        favorite = favorite,
        trackingCount = trackingCount,
        onAddToLibraryClicked = onAddToLibraryClicked,
        onTrackingClicked = onTrackingClicked,
        onEditCategory = onEditCategory,
        modifier = modifier,
        feedback = feedback,
    )
}

@Composable
fun MangaPrimaryReadActionRow(
    nextUnreadChapter: Chapter?,
    hasAnyReadProgress: Boolean,
    totalChapters: Int,
    onContinueReading: () -> Unit,
    modifier: Modifier = Modifier,
    customActionText: String? = null,
    onCustomAction: (() -> Unit)? = null,
) {
    if (customActionText != null && onCustomAction != null) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CinematicPrimaryButton(
                text = customActionText,
                onClick = onCustomAction,
                icon = Icons.Filled.PlayArrow,
                modifier = Modifier.weight(1f),
            )
        }
        return
    }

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
    val chapterLabel = if (nextUnreadChapter.chapterNumber >= 0.0) {
        "Ch. ${formatChapterNumber(nextUnreadChapter.chapterNumber)}"
    } else {
        nextUnreadChapter.name.take(24)
    }
    val ctaText = when {
        isInProgress -> "Continue reading · $chapterLabel"
        hasAnyReadProgress -> "Read next chapter · $chapterLabel"
        nextUnreadChapter.chapterNumber == 1.0 -> "Start Chapter 1"
        nextUnreadChapter.chapterNumber >= 0.0 -> "Start $chapterLabel"
        else -> "Start reading · $chapterLabel"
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
            text = ctaText,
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
fun ExpandableMangaDescription(
    defaultExpandState: Boolean,
    description: String?,
    tagsProvider: () -> List<String>?,
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,
    modifier: Modifier = Modifier,
    anilistMedia: AnilistMedia? = null,
) {
    Column(modifier = modifier) {
        val (expanded, onExpanded) = rememberSaveable {
            mutableStateOf(defaultExpandState)
        }
        val cleanDescription = remember(description) { sanitizeSynopsis(description) }
        val desc = cleanDescription.ifBlank { stringResource(MR.strings.description_placeholder) }
        val trimmedDescription = remember(desc) {
            desc.replace(whitespaceLineRegex, "\n").trimEnd()
        }
        val motionEnabled = cinematicMotionEnabled()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp)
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
                text = if (expanded) "Less" else "More",
                style = CinematicTokens.LabelMediumStyle,
                color = CinematicTokens.AccentGold,
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )
        }

        val tags = tagsProvider()
        if (expanded && !tags.isNullOrEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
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
                LazyRow(
                    contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = tags,
                        key = { it },
                        contentType = { "genre_chip" },
                    ) { tag ->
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

        if (expanded && anilistMedia != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
            ) {
                Text(
                    text = "Information",
                    style = CinematicTokens.LabelMediumStyle.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.TextPrimary,
                    ),
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                val infoList = remember(anilistMedia) {
                    buildList {
                        anilistMedia.englishTitle?.let { add("English" to it) }
                        anilistMedia.nativeTitle?.let { add("Native" to it) }
                        anilistMedia.romajiTitle?.let { add("Romaji" to it) }
                        anilistMedia.startDate?.let { date ->
                            if (date.year != null) {
                                add("Start date" to listOfNotNull(date.year, date.month, date.day).joinToString("-"))
                            }
                        }
                    }
                }
                infoList.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = label,
                            style = CinematicTokens.BodySmallStyle,
                            color = CinematicTokens.TextSecondary,
                            modifier = Modifier.width(80.dp),
                        )
                        Text(
                            text = value,
                            style = CinematicTokens.BodySmallStyle,
                            color = CinematicTokens.TextPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MangaChaptersSectionHeader(
    enabled: Boolean,
    hasFilters: Boolean,
    onFilterClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSortClick: (() -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Chapters",
                style = CinematicTokens.SectionHeadingStyle,
                color = CinematicTokens.TextPrimary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onSortClick ?: onFilterClick,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Sort,
                        contentDescription = "Sort chapters",
                        tint = CinematicTokens.TextSecondary,
                    )
                }
                IconButton(
                    onClick = onFilterClick,
                    enabled = enabled,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FilterList,
                        contentDescription = stringResource(MR.strings.action_filter),
                        tint = if (hasFilters) {
                            CinematicTokens.AccentGold
                        } else {
                            CinematicTokens.TextSecondary
                        },
                    )
                }
            }
        }
        HorizontalDivider(
            color = CinematicTokens.Divider,
            thickness = 1.dp,
            modifier = Modifier.padding(horizontal = CinematicTokens.OuterMarginPhone),
        )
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
    anilistMedia: AnilistMedia? = null,
) {
    val context = LocalContext.current
    val hasCustomCover = remember(manga) { runCatching { manga.hasCustomCover() }.getOrDefault(false) }
    val coverData = if (hasCustomCover) manga else anilistMedia?.coverImageUrl?.takeIf { it.isNotBlank() } ?: manga
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = appBarPadding + 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CinematicPosterCard(
            width = 160.dp,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onCoverClick,
            bottomOverlay = anilistMedia?.format?.takeIf { it.isNotBlank() }?.let { format ->
                {
                    CinematicTag(
                        text = format,
                        backgroundColor = CinematicTokens.SurfaceContainerLowest.copy(alpha = 0.9f),
                        textColor = CinematicTokens.AccentGold,
                    )
                }
            },
        ) {
            val coverRequest = remember(coverData, context) {
                ImageRequest.Builder(context)
                    .data(coverData)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-manga.id),
                model = coverRequest,
                title = manga.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePoster,
                contentDescription = stringResource(MR.strings.manga_cover),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        MangaContentInfo(
            title = manga.title,
            author = manga.author,
            status = manga.status,
            sourceName = sourceName,
            isStubSource = isStubSource,
            doSearch = doSearch,
            textAlign = TextAlign.Center,
            anilistMedia = anilistMedia,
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
    anilistMedia: AnilistMedia? = null,
) {
    val context = LocalContext.current
    val hasCustomCover = remember(manga) { runCatching { manga.hasCustomCover() }.getOrDefault(false) }
    val coverData = if (hasCustomCover) manga else anilistMedia?.coverImageUrl?.takeIf { it.isNotBlank() } ?: manga
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone)
            .padding(top = appBarPadding + 196.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        CinematicPosterCard(
            width = 68.dp,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onCoverClick,
        ) {
            val coverRequest = remember(coverData, context) {
                ImageRequest.Builder(context)
                    .data(coverData)
                    .precision(Precision.INEXACT)
                    .crossfade(false)
                    .build()
            }
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(-manga.id),
                model = coverRequest,
                title = manga.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePoster,
                contentDescription = stringResource(MR.strings.manga_cover),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            MangaContentInfo(
                title = manga.title,
                author = manga.author,
                status = manga.status,
                sourceName = sourceName,
                isStubSource = isStubSource,
                doSearch = doSearch,
                anilistMedia = anilistMedia,
            )
        }
    }
}

@Composable
private fun ColumnScope.MangaContentInfo(
    title: String,
    author: String?,
    status: Long,
    sourceName: String,
    isStubSource: Boolean,
    doSearch: (query: String, global: Boolean) -> Unit,
    textAlign: TextAlign? = LocalTextStyle.current.textAlign,
    anilistMedia: AnilistMedia? = null,
) {
    val context = LocalContext.current

    Text(
        text = title.ifBlank { stringResource(MR.strings.unknown_title) },
        style = CinematicTokens.ScreenHeadingStyle,
        color = CinematicTokens.TextPrimary,
        modifier = Modifier.clickableNoIndication(
            onLongClick = {
                if (title.isNotBlank()) {
                    context.copyToClipboard(title, title)
                }
            },
            onClick = { if (title.isNotBlank()) doSearch(title, true) },
        ),
        textAlign = textAlign,
    )

    val metadataLine = if (anilistMedia != null) {
        listOfNotNull(
            author?.takeIf { it.isNotBlank() },
            (anilistMedia.seasonYear ?: anilistMedia.startDate?.year)?.toString(),
            anilistMedia.format?.takeIf { it.isNotBlank() }?.replace('_', ' '),
            anilistMedia.averageScore?.takeIf { it > 0 }?.let { "$it%" },
        ).joinToString(", ")
    } else {
        val statusLabel = when (status) {
            SManga.ONGOING.toLong() -> stringResource(MR.strings.ongoing)
            SManga.COMPLETED.toLong() -> stringResource(MR.strings.completed)
            SManga.LICENSED.toLong() -> stringResource(MR.strings.licensed)
            SManga.PUBLISHING_FINISHED.toLong() -> stringResource(MR.strings.publishing_finished)
            SManga.CANCELLED.toLong() -> stringResource(MR.strings.cancelled)
            SManga.ON_HIATUS.toLong() -> stringResource(MR.strings.on_hiatus)
            else -> stringResource(MR.strings.unknown)
        }
        listOfNotNull(
            statusLabel,
            sourceName.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    if (metadataLine.isNotBlank()) {
        Text(
            text = metadataLine,
            style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
            color = if (anilistMedia == null && isStubSource) CinematicTokens.Error else CinematicTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
