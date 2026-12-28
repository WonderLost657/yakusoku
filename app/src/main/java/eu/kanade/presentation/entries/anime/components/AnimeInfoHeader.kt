package eu.kanade.presentation.entries.anime.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import eu.kanade.domain.entries.anime.model.hasCustomBackground
import eu.kanade.domain.entries.anime.model.hasCustomCover
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.entries.components.DotSeparatorText
import eu.kanade.presentation.theme.CinematicArtworkTransitionKey
import eu.kanade.presentation.theme.CinematicAsyncArtwork
import eu.kanade.presentation.theme.CinematicBadge
import eu.kanade.presentation.theme.CinematicBadgeVariant
import eu.kanade.presentation.theme.CinematicCircularProgressIndicator
import eu.kanade.presentation.theme.CinematicGenreChip
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.RatingBadge
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.animesource.model.SAnime
import eu.kanade.tachiyomi.data.coil.useBackground
import eu.kanade.tachiyomi.data.track.anilist.Anilist
import eu.kanade.tachiyomi.data.track.anilist.AnilistTrackRefreshResult
import eu.kanade.tachiyomi.metadata.anilist.AnilistMedia
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.openInBrowser
import tachiyomi.domain.entries.anime.model.Anime
import tachiyomi.domain.entries.anime.model.AnimeRelationGroup
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clickableNoIndication
import tachiyomi.presentation.core.util.secondaryItemAlpha
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import kotlin.math.roundToInt

private val whitespaceLineRegex = Regex("[\\r\\n]{2,}", setOf(RegexOption.MULTILINE))

@Composable
fun AnimeInfoBox(
    isTabletUi: Boolean,
    appBarPadding: Dp,
    anime: Anime,
    sourceName: String,
    isStubSource: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    anilistMedia: AnilistMedia? = null,
    anilistTrackingState: AnilistTrackRefreshResult? = null,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
) {
    Box(modifier = modifier) {
        val context = LocalContext.current
        val backdropImageModel = remember(anime, anilistMedia?.bannerImageUrl, context) {
            val data = if (anime.hasCustomBackground()) anime else anilistMedia?.bannerImageUrl ?: anime
            ImageRequest.Builder(context)
                .data(data)
                .useBackground(true)
                .precision(Precision.INEXACT)
                .crossfade(false)
                .build()
        }
        val scrimColor = CinematicTokens.Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTabletUi) 360.dp else 340.dp),
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(anime.id),
                model = backdropImageModel,
                title = anime.title,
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
                    .background(CinematicTokens.heroScrim(scrimColor)),
            )
        }

        // Anime & source info overlay
        CompositionLocalProvider(LocalContentColor provides CinematicTokens.TextPrimary) {
            if (!isTabletUi) {
                AnimeAndSourceTitlesSmall(
                    appBarPadding = appBarPadding,
                    anime = anime,
                    sourceName = sourceName,
                    isStubSource = isStubSource,
                    onCoverClick = onCoverClick,
                    doSearch = doSearch,
                    anilistMedia = anilistMedia,
                    anilistTrackingState = anilistTrackingState,
                    onRefreshAnilistTracking = onRefreshAnilistTracking,
                    onEditAnilistTracking = onEditAnilistTracking,
                )
            } else {
                AnimeAndSourceTitlesLarge(
                    appBarPadding = appBarPadding,
                    anime = anime,
                    sourceName = sourceName,
                    isStubSource = isStubSource,
                    onCoverClick = onCoverClick,
                    doSearch = doSearch,
                    anilistMedia = anilistMedia,
                    anilistTrackingState = anilistTrackingState,
                    onRefreshAnilistTracking = onRefreshAnilistTracking,
                    onEditAnilistTracking = onEditAnilistTracking,
                )
            }
        }
    }
}

@Composable
fun AnimeActionRow(
    favorite: Boolean,
    trackingCount: Int,
    onAddToLibraryClicked: () -> Unit,
    onTrackingClicked: (() -> Unit)?,
    onEditCategory: (() -> Unit)?,
    modifier: Modifier = Modifier,
    feedback: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CinematicTacticalButton(
            title = if (favorite) stringResource(MR.strings.in_library) else stringResource(MR.strings.add_to_library),
            icon = if (favorite) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
            tint = if (favorite) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
            selected = favorite,
            onClick = onAddToLibraryClicked,
            onLongClick = onEditCategory,
            modifier = Modifier.weight(1f),
        )

        Surface(
            shape = CinematicTokens.ShapeCard,
            color = CinematicTokens.Surface,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
            modifier = Modifier.heightIn(min = 56.dp),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                feedback()
            }
        }

        if (onTrackingClicked != null) {
            CinematicTacticalButton(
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
        }
    }
}

@Composable
private fun CinematicTacticalButton(
    title: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        shape = CinematicTokens.ShapeCard,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
        modifier = modifier
            .heightIn(min = 56.dp)
            .cinematicPressFeedback(source)
            .combinedClickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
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
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = title,
                style = CinematicTokens.LabelTagStyle.copy(
                    color = if (selected) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun AnimePlayResumeHeroButton(
    episode: tachiyomi.domain.items.episode.model.Episode,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isResuming = episode.lastSecondSeen > 0L
    val action = stringResource(
        if (isResuming) MR.strings.action_resume else MR.strings.action_start,
    )
    val episodeLabel = episode.episodeNumber.takeIf { it > 0.0 }?.let { number ->
        stringResource(
            AYMR.strings.display_mode_episode,
            eu.kanade.presentation.util.formatEpisodeNumber(number),
        )
    }
    val remaining = remember(episode.lastSecondSeen, episode.totalSeconds, episode.seen) {
        if (isResuming && episode.totalSeconds > episode.lastSecondSeen) {
            episodeProgressPresentation(episode.lastSecondSeen, episode.totalSeconds, episode.seen).remainingLabel
        } else {
            null
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CinematicPrimaryButton(
            text = listOfNotNull(action, episodeLabel).joinToString(" "),
            onClick = onClick,
            icon = Icons.Filled.PlayArrow,
            modifier = Modifier.weight(1f),
        )
        if (!remaining.isNullOrBlank()) {
            Text(
                text = remaining,
                style = CinematicTokens.LabelMediumStyle.copy(fontFeatureSettings = "tnum"),
                color = CinematicTokens.TextSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ExpandableAnimeDescription(
    defaultExpandState: Boolean,
    description: String?,
    tagsProvider: () -> List<String>?,
    onTagSearch: (String) -> Unit,
    onCopyTagToClipboard: (tag: String) -> Unit,
    relations: List<AnimeRelationGroup>,
    onRelatedClick: (Anime) -> Unit,
    onRelatedLongClick: (Anime) -> Unit,
    relatedDisplayMode: LibraryDisplayMode,
    modifier: Modifier = Modifier,
    anilistMedia: eu.kanade.tachiyomi.metadata.anilist.AnilistMedia? = null,
    showRelatedInline: Boolean = true,
    onSynopsisToggled: ((Boolean) -> Unit)? = null,
) {
    Column(modifier = modifier) {
        val (expanded, onExpanded) = rememberSaveable { mutableStateOf(false) }
        val desc = description.takeIf { !it.isNullOrBlank() } ?: stringResource(MR.strings.description_placeholder)
        val trimmedDescription = remember(desc) { desc.replace(whitespaceLineRegex, "\n").trimEnd() }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 4.dp)
                .semantics {
                    stateDescription = if (expanded) "Expanded" else "Collapsed"
                }
                .clickable(
                    role = Role.Button,
                    onClick = {
                        val next = !expanded
                        onExpanded(next)
                        onSynopsisToggled?.invoke(next)
                    },
                )
                .animateContentSize(
                    if (cinematicMotionEnabled()) {
                        androidx.compose.animation.core.tween(
                            CinematicTokens.DurationExpandCollapseMs,
                            easing = CinematicTokens.EasingEmphasized,
                        )
                    } else {
                        androidx.compose.animation.core.snap()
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
                val infoList = buildList {
                    anilistMedia.englishTitle?.let { add("English" to it) }
                    anilistMedia.nativeTitle?.let { add("Native" to it) }
                    anilistMedia.romajiTitle?.let { add("Romaji" to it) }
                    anilistMedia.startDate?.let { date ->
                        if (date.year != null) {
                            add("Start date" to listOfNotNull(date.year, date.month, date.day).joinToString("-"))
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

        if (showRelatedInline && relations.isNotEmpty()) {
            RelatedAnimeSection(
                relations = relations,
                onRelatedClick = onRelatedClick,
                onRelatedLongClick = onRelatedLongClick,
                relatedDisplayMode = relatedDisplayMode,
            )
        }
    }
}

@Composable
fun RelatedAnimeSection(
    relations: List<AnimeRelationGroup>,
    onRelatedClick: (Anime) -> Unit,
    onRelatedLongClick: (Anime) -> Unit,
    relatedDisplayMode: LibraryDisplayMode,
    modifier: Modifier = Modifier,
) {
    if (relations.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp)) {
        Text(
            text = "Related",
            style = CinematicTokens.SectionHeadingStyle,
            color = CinematicTokens.TextPrimary,
            modifier = Modifier.padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        )
        RelatedAnimeRows(
            relations = relations,
            onRelatedClick = onRelatedClick,
            onRelatedLongClick = onRelatedLongClick,
            displayMode = relatedDisplayMode,
        )
    }
}

@Composable
private fun AnimeAndSourceTitlesLarge(
    appBarPadding: Dp,
    anime: Anime,
    sourceName: String,
    isStubSource: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
    anilistMedia: AnilistMedia? = null,
    anilistTrackingState: AnilistTrackRefreshResult? = null,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = appBarPadding + 16.dp, end = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val coverModel = if (anime.hasCustomCover(Injekt.get())) anime else anilistMedia?.coverImageUrl ?: anime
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
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(anime.id),
                model = coverModel,
                title = anime.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePoster,
                contentDescription = stringResource(MR.strings.manga_cover),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        AnimeContentInfo(
            title = anime.title,
            author = anime.author,
            artist = anime.artist,
            status = anime.status,
            sourceName = sourceName,
            isStubSource = isStubSource,
            doSearch = doSearch,
            textAlign = TextAlign.Center,
            anilistMedia = anilistMedia,
            anilistTrackingState = anilistTrackingState,
            onRefreshAnilistTracking = onRefreshAnilistTracking,
            onEditAnilistTracking = onEditAnilistTracking,
        )
    }
}

@Composable
private fun AnimeAndSourceTitlesSmall(
    appBarPadding: Dp,
    anime: Anime,
    sourceName: String,
    isStubSource: Boolean,
    onCoverClick: () -> Unit,
    doSearch: (query: String, global: Boolean) -> Unit,
    anilistMedia: AnilistMedia? = null,
    anilistTrackingState: AnilistTrackRefreshResult? = null,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone)
            .padding(top = appBarPadding + 196.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val coverModel = if (anime.hasCustomCover(Injekt.get())) anime else anilistMedia?.coverImageUrl ?: anime
        CinematicPosterCard(
            width = 68.dp,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onCoverClick,
        ) {
            CinematicAsyncArtwork(
                transitionKey = CinematicArtworkTransitionKey(anime.id),
                model = coverModel,
                title = anime.title,
                aspectRatio = CinematicTokens.PosterAspectRatio,
                shape = CinematicTokens.ShapePoster,
                contentDescription = stringResource(MR.strings.manga_cover),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            AnimeContentInfo(
                title = anime.title,
                author = anime.author,
                artist = anime.artist,
                status = anime.status,
                sourceName = sourceName,
                isStubSource = isStubSource,
                doSearch = doSearch,
                anilistMedia = anilistMedia,
                anilistTrackingState = anilistTrackingState,
                onRefreshAnilistTracking = onRefreshAnilistTracking,
                onEditAnilistTracking = onEditAnilistTracking,
            )
        }
    }
}

@Composable
private fun ColumnScope.AnimeContentInfo(
    title: String,
    author: String?,
    artist: String?,
    status: Long,
    sourceName: String,
    isStubSource: Boolean,
    doSearch: (query: String, global: Boolean) -> Unit,
    textAlign: TextAlign? = LocalTextStyle.current.textAlign,
    anilistMedia: AnilistMedia? = null,
    anilistTrackingState: AnilistTrackRefreshResult? = null,
    onRefreshAnilistTracking: (() -> Unit)? = null,
    onEditAnilistTracking: (() -> Unit)? = null,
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

    val metadata = listOfNotNull(
        author?.takeIf { it.isNotBlank() },
        anilistMedia?.seasonYear?.toString(),
        anilistMedia?.format?.takeIf { it.isNotBlank() },
        anilistMedia?.averageScore?.takeIf { it > 0 }?.let { "$it%" },
    )
    if (metadata.isNotEmpty()) {
        Text(
            text = metadata.joinToString(", "),
            style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
            color = CinematicTokens.TextSecondary,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
