package eu.kanade.presentation.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicRailPlaceholder
import eu.kanade.presentation.theme.CinematicSectionHeader
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.util.formatChapterNumber
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.home.ContinueReadingItem
import eu.kanade.tachiyomi.ui.home.MangaShowcaseItem
import tachiyomi.domain.entries.manga.model.asMangaCover
import tachiyomi.domain.library.manga.LibraryManga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private fun mangaStatusLabel(status: Long): String? = when (status) {
    SManga.ONGOING.toLong() -> "Ongoing"
    SManga.COMPLETED.toLong() -> "Completed"
    SManga.LICENSED.toLong() -> "Licensed"
    SManga.PUBLISHING_FINISHED.toLong() -> "Publishing finished"
    SManga.CANCELLED.toLong() -> "Cancelled"
    SManga.ON_HIATUS.toLong() -> "On hiatus"
    else -> null
}

private fun formatContinueChapterLabel(item: ContinueReadingItem): String {
    val chLabel = if (item.chapterNumber >= 0.0) {
        "Ch. ${formatChapterNumber(item.chapterNumber)}"
    } else {
        item.chapterName.ifBlank { "Chapter" }
    }
    return if (item.isChapterInProgress) chLabel else "Next: $chLabel"
}

private fun formatContinueProgressLabel(item: ContinueReadingItem): String {
    return if (item.isChapterInProgress) {
        "Page ${item.lastPageRead + 1}"
    } else {
        "Start chapter"
    }
}

@Composable
fun MangaHeroBanner(
    item: MangaShowcaseItem,
    continueItem: ContinueReadingItem?,
    onPrimaryAction: () -> Unit,
    onDetailsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val configuration = LocalConfiguration.current
    val cover = remember(item.manga) { item.manga.asMangaCover() }
    val hasArtwork = !cover.url.isNullOrBlank()
    val stageHeight = if (hasArtwork) {
        (configuration.screenHeightDp * 0.36f).coerceIn(240f, 340f).dp
    } else {
        200.dp
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = stageHeight)
            .testTag("manga_hero_banner")
            .clickable(onClick = onDetailsClick),
    ) {
        HeroArtworkLayers(
            banner = null,
            poster = cover,
            modifier = Modifier
                .fillMaxWidth()
                .height(stageHeight)
                .align(Alignment.TopCenter),
        )
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to CinematicTokens.Canvas.copy(alpha = 0.55f),
                        0.22f to Color.Transparent,
                        0.48f to Color.Transparent,
                        0.74f to CinematicTokens.Canvas.copy(alpha = 0.88f),
                        1.0f to CinematicTokens.Canvas,
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = CinematicTokens.OuterMarginPhone)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = item.manga.title.ifBlank { stringResource(MR.strings.unknown_title) },
                style = CinematicTokens.ScreenHeadingStyle,
                color = CinematicTokens.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(
                item.sourceName.takeIf { it.isNotBlank() },
                item.manga.author?.takeIf { it.isNotBlank() },
                mangaStatusLabel(item.manga.status),
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            val desc = remember(item.manga.description) {
                item.manga.description?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
            }
            if (desc != null) {
                Text(
                    text = desc,
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextPrimary.copy(alpha = 0.90f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val primaryText = when {
                    continueItem != null && continueItem.isChapterInProgress -> "Resume reading"
                    continueItem != null -> "Read next"
                    else -> "View details"
                }
                CinematicPrimaryButton(
                    text = primaryText,
                    icon = Icons.Default.PlayArrow,
                    onClick = onPrimaryAction,
                )
                if (continueItem != null) {
                    Text(
                        text = "${formatContinueChapterLabel(continueItem)} · ${formatContinueProgressLabel(continueItem)}",
                        style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun MangaQuickAccessStrip(
    libraryCount: Int,
    onOpenLibrary: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenLocalManga: () -> Unit,
    onOpenExtensions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("quick_history") {
            MangaQuickActionChip(
                label = stringResource(MR.strings.history),
                icon = Icons.Outlined.History,
                onClick = onOpenHistory,
            )
        }
        item("quick_library") {
            val label = if (libraryCount > 0) {
                "${stringResource(MR.strings.label_library)} ($libraryCount)"
            } else {
                stringResource(MR.strings.label_library)
            }
            MangaQuickActionChip(
                label = label,
                icon = Icons.Outlined.CollectionsBookmark,
                onClick = onOpenLibrary,
            )
        }
        item("quick_local") {
            MangaQuickActionChip(
                label = "Local manga",
                icon = Icons.Outlined.Folder,
                onClick = onOpenLocalManga,
            )
        }
        item("quick_extensions") {
            MangaQuickActionChip(
                label = "Extension Hub",
                icon = Icons.Outlined.Extension,
                onClick = onOpenExtensions,
            )
        }
    }
}

@Composable
private fun MangaQuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        shape = CinematicTokens.ShapeSmall,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        modifier = Modifier
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .cinematicPressFeedback(source)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CinematicTokens.AccentGold,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = CinematicTokens.LabelLargeStyle,
                color = CinematicTokens.TextPrimary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ContinueReadingRail(
    items: List<ContinueReadingItem>,
    onCardClick: (ContinueReadingItem) -> Unit,
    onResumeClick: (ContinueReadingItem) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        CinematicSectionHeader(
            title = "Continue reading",
            actionText = stringResource(MR.strings.history),
            onActionClick = onOpenHistory,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { "continue-${it.mangaId}-${it.chapterId}" },
            ) { item ->
                ContinueReadingCard(
                    item = item,
                    onClick = { onCardClick(item) },
                    onResumeClick = { onResumeClick(item) },
                )
            }
        }
    }
}

@Composable
fun ContinueReadingCard(
    item: ContinueReadingItem,
    onClick: () -> Unit,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pressSource = remember { MutableInteractionSource() }
    Surface(
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        modifier = modifier
            .width(276.dp)
            .cinematicPressFeedback(pressSource)
            .clickable(
                interactionSource = pressSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                CinematicAsyncArtwork(
                    transitionKey = CinematicArtworkTransitionKey(-item.mangaId),
                    model = item.coverData,
                    title = item.mangaTitle,
                    aspectRatio = CinematicTokens.PosterAspectRatio,
                    shape = CinematicTokens.ShapePosterV2,
                    contentDescription = null,
                    modifier = Modifier.width(68.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.mangaTitle,
                        style = CinematicTokens.LabelLargeStyle,
                        color = CinematicTokens.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatContinueChapterLabel(item),
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.AccentGoldText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatContinueProgressLabel(item),
                        style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                        color = CinematicTokens.TextSecondary,
                        maxLines = 1,
                    )
                    val attribution = listOfNotNull(
                        item.sourceName.takeIf { it.isNotBlank() },
                        item.scanlator,
                    ).joinToString(" · ")
                    if (attribution.isNotEmpty()) {
                        Text(
                            text = attribution,
                            style = CinematicTokens.MetadataStyle,
                            color = CinematicTokens.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            CinematicPrimaryButton(
                text = if (item.isChapterInProgress) "Resume reading" else "Read next",
                icon = Icons.Default.PlayArrow,
                onClick = onResumeClick,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun MangaShowcaseRail(
    title: String,
    items: List<MangaShowcaseItem>,
    onItemClick: (MangaShowcaseItem) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
    onImpression: ((MangaShowcaseItem) -> Unit)? = null,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        CinematicSectionHeader(
            title = title,
            subtitle = subtitle,
            actionText = actionText,
            onActionClick = onActionClick,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { "showcase-${it.sourceId}-${it.manga.id}-${it.manga.url}" },
            ) { item ->
                MangaShowcasePosterCard(
                    modifier = if (onImpression == null) Modifier else impressionModifier(item, onImpression),
                    item = item,
                    onClick = { onItemClick(item) },
                )
            }
        }
    }
}

@Composable
fun MangaShowcasePosterCard(
    item: MangaShowcaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(CinematicTokens.PosterWidth)
            .cinematicPressFeedback(source)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        CinematicAsyncArtwork(
            transitionKey = CinematicArtworkTransitionKey(-item.manga.id),
            model = remember(item.manga) { item.manga.asMangaCover() },
            title = item.manga.title,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            shape = CinematicTokens.ShapePosterV2,
            contentDescription = item.manga.title,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.manga.title.ifBlank { stringResource(MR.strings.unknown_title) },
            style = CinematicTokens.LabelLargeStyle,
            color = CinematicTokens.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.reason?.let { "$it · ${item.sourceName}" } ?: item.sourceName,
            style = CinematicTokens.BodySmallStyle,
            color = CinematicTokens.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
fun MangaLibraryHighlightsRail(
    items: List<LibraryManga>,
    onItemClick: (LibraryManga) -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        CinematicSectionHeader(
            title = stringResource(MR.strings.label_library),
            actionText = "See all",
            onActionClick = onOpenLibrary,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = items,
                key = { "library-${it.manga.id}" },
            ) { lib ->
                val source = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .width(CinematicTokens.PosterWidth)
                        .cinematicPressFeedback(source)
                        .clickable(
                            interactionSource = source,
                            indication = androidx.compose.foundation.LocalIndication.current,
                            role = Role.Button,
                            onClick = { onItemClick(lib) },
                        ),
                ) {
                    CinematicAsyncArtwork(
                        transitionKey = CinematicArtworkTransitionKey(-lib.manga.id),
                        model = remember(lib.manga) { lib.manga.asMangaCover() },
                        title = lib.manga.title,
                        aspectRatio = CinematicTokens.PosterAspectRatio,
                        shape = CinematicTokens.ShapePosterV2,
                        contentDescription = lib.manga.title,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = lib.manga.title,
                        style = CinematicTokens.LabelLargeStyle,
                        color = CinematicTokens.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val unreadLabel = when {
                        lib.unreadCount > 0 -> "${lib.unreadCount} unread"
                        lib.totalChapters > 0 -> "Caught up"
                        else -> null
                    }
                    if (unreadLabel != null) {
                        Text(
                            text = unreadLabel,
                            style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                            color = if (lib.unreadCount > 0) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MangaNoOnlineSourceBanner(
    onOpenExplore: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenLocalManga: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Read locally or add manga sources",
                style = CinematicTokens.SectionHeadingStyle,
                color = CinematicTokens.TextPrimary,
            )
            Text(
                text = "No online manga sources are currently enabled. Browse your local manga folders or manage manga extensions in the Hub.",
                style = CinematicTokens.BodyMediumStyle,
                color = CinematicTokens.TextSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CinematicPrimaryButton(
                    text = "Extension Hub",
                    icon = Icons.Outlined.Extension,
                    onClick = onOpenExtensions,
                    modifier = Modifier.weight(1f),
                )
                CinematicSecondaryButton(
                    text = "Local manga",
                    icon = Icons.Outlined.Folder,
                    onClick = onOpenLocalManga,
                    modifier = Modifier.weight(1f),
                )
            }
            CinematicOutlinedButton(
                text = "Open Manga Explore",
                icon = Icons.Outlined.Explore,
                onClick = onOpenExplore,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun MangaHomeCatalogueErrorBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Source catalogue unavailable",
                    style = CinematicTokens.LabelLargeStyle,
                    color = CinematicTokens.TextPrimary,
                )
                Text(
                    text = message,
                    style = CinematicTokens.BodySmallStyle,
                    color = CinematicTokens.TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CinematicSecondaryButton(
                text = stringResource(MR.strings.action_retry),
                icon = Icons.Outlined.Refresh,
                onClick = onRetry,
            )
        }
    }
}

@Composable
fun MangaHomeEmptyState(
    onOpenExplore: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenLocalManga: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CinematicEmptyState(
            title = "Start your manga shelf",
            subtitle = "Add local manga folders or enable a trusted manga source to discover and read chapters.",
            icon = Icons.AutoMirrored.Outlined.MenuBook,
            actionText = "Explore sources",
            onActionClick = onOpenExplore,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CinematicSecondaryButton(
                text = "Local manga",
                icon = Icons.Outlined.Folder,
                onClick = onOpenLocalManga,
                modifier = Modifier.weight(1f),
            )
            CinematicOutlinedButton(
                text = "Extension Hub",
                icon = Icons.Outlined.Extension,
                onClick = onOpenExtensions,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun MangaHomeLoadingPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CinematicRailPlaceholder(itemCount = 4, isLandscape = false)
    }
}

@Composable
private fun impressionModifier(item: MangaShowcaseItem, observe: (MangaShowcaseItem) -> Unit): Modifier {
    val visible = remember(item) { mutableStateOf(false) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(item, visible.value, focused) {
        if (!visible.value || !focused) return@LaunchedEffect
        kotlinx.coroutines.delay(600)
        if (visible.value && owner.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED) observe(item)
    }
    return Modifier.onGloballyPositioned {
        val bounds = it.boundsInWindow()
        visible.value = bounds.width * bounds.height >= it.size.width * it.size.height * 0.75f &&
            bounds.width > 0 && bounds.height > 0
    }
}
