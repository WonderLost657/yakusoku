package eu.kanade.presentation.entries.anime.components

import eu.kanade.presentation.theme.cinematicPressFeedback
import eu.kanade.presentation.theme.cinematicMotionEnabled
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import eu.kanade.domain.entries.anime.model.hasCustomBackground
import eu.kanade.domain.entries.anime.model.hasCustomCover
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.entries.components.DotSeparatorText
import eu.kanade.presentation.theme.CinematicBadge
import eu.kanade.presentation.theme.CinematicBadgeVariant
import eu.kanade.presentation.theme.CinematicGenreChip
import eu.kanade.presentation.theme.CinematicPosterCard
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicTag
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.RatingBadge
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
        // Hero Backdrop Visual with Directional Gradient Scrims into ground surface
        val backdropImageModel = if (anime.hasCustomBackground()) anime else anilistMedia?.bannerImageUrl ?: anime
        val scrimColor = MaterialTheme.colorScheme.background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(backdropImageModel)
                    .useBackground(true)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier
                    .matchParentSize()
                    .drawWithContent {
                        drawContent()
                        // Cinematic hero scrim: top dark → transparent → bottom surface fade
                        drawRect(brush = CinematicTokens.heroScrim(scrimColor))
                    }
                    .alpha(1f),
            )
            // Artwork-driven ambient backlight glow mesh
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(
                                CinematicTokens.ElectricViolet.copy(alpha = 0.28f),
                                CinematicTokens.PrimaryCoral.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            radius = 600f,
                        ),
                    ),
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
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. My List / Bookmark (always present)
        CinematicTacticalButton(
            title = if (favorite) stringResource(MR.strings.in_library) else stringResource(MR.strings.add_to_library),
            icon = if (favorite) Icons.Filled.Bookmark else Icons.Outlined.BookmarkAdd,
            tint = if (favorite) CinematicTokens.PrimaryCoral else CinematicTokens.TextSecondary,
            onClick = onAddToLibraryClicked,
            onLongClick = onEditCategory,
            modifier = Modifier.weight(1f),
        )

        // 2. Tracking / AniList (only if tracker service available)
        if (onTrackingClicked != null) {
            CinematicTacticalButton(
                title = if (trackingCount == 0) {
                    stringResource(MR.strings.manga_tracking_tab)
                } else {
                    pluralStringResource(MR.plurals.num_trackers, count = trackingCount, trackingCount)
                },
                icon = if (trackingCount == 0) Icons.Outlined.Sync else Icons.Outlined.Done,
                tint = if (trackingCount == 0) CinematicTokens.TextSecondary else CinematicTokens.PrimaryCoral,
                onClick = onTrackingClicked,
                modifier = Modifier.weight(1f),
            )
        }

        feedback()
    }
}

@Composable
private fun CinematicTacticalButton(
    title: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CinematicTokens.GlassSurface,
        border = BorderStroke(
            1.dp,
            CinematicTokens.specularBorderBrush(highlightAlpha = 0.35f, baseAlpha = 0.08f),
        ),
        modifier = modifier
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .cinematicPressFeedback(source)
            .combinedClickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = CinematicTokens.SpacingSmall),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CinematicTokens.SpacingTiny, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = title,
                style = CinematicTokens.LabelTagStyle.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = CinematicTokens.TextSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * Prominent Cinematic Watch Now / Resume Primary Hero CTA button with luminous gradient and specular border.
 */
@Composable
fun AnimePlayResumeHeroButton(
    isWatching: Boolean,
    nextEpisodeLabel: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mainText = if (isWatching) {
        if (nextEpisodeLabel != null) "Resume $nextEpisodeLabel" else stringResource(MR.strings.action_resume)
    } else {
        if (nextEpisodeLabel != null) "Watch $nextEpisodeLabel" else stringResource(MR.strings.action_start)
    }

    val source = remember { MutableInteractionSource() }
    val gradientBrush = if (isWatching) {
        CinematicTokens.luminousGlowBrush(CinematicTokens.ElectricViolet, CinematicTokens.LuminousIndigo)
    } else {
        CinematicTokens.luminousGlowBrush(CinematicTokens.PrimaryCoral, CinematicTokens.AccentCoral)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(gradientBrush)
            .border(
                1.dp,
                CinematicTokens.specularBorderBrush(highlightAlpha = 0.45f, baseAlpha = 0.15f),
                RoundedCornerShape(14.dp),
            )
            .cinematicPressFeedback(source)
            .clickable(
                interactionSource = source,
                indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = mainText,
                style = CinematicTokens.LabelLargeStyle.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    letterSpacing = 0.4.sp,
                ),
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
) {
    Column(modifier = modifier) {
        val (expanded, onExpanded) = rememberSaveable { mutableStateOf(false) }
        val desc = description.takeIf { !it.isNullOrBlank() } ?: stringResource(MR.strings.description_placeholder)
        val trimmedDescription = remember(desc) { desc.replace(whitespaceLineRegex, "\n").trimEnd() }

        // Section A & D: Quick Info
        if (anilistMedia != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                anilistMedia.averageScore?.let { score ->
                    CinematicGenreChip(text = "⭐ $score%")
                }
                anilistMedia.seasonYear?.let { year ->
                    CinematicGenreChip(text = "$year")
                }
                anilistMedia.format?.let { format ->
                    CinematicGenreChip(text = format)
                }
                anilistMedia.episodes?.let { eps ->
                    CinematicGenreChip(text = "$eps Eps")
                }
            }
        }

        // Section B: Rich Synopsis
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clickable(
                    role = Role.Button,
                    onClick = { onExpanded(!expanded) },
                ),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp).animateContentSize(if (cinematicMotionEnabled()) CinematicTokens.mediumTween() else androidx.compose.animation.core.snap())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Synopsis",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = CinematicTokens.TextPrimary,
                        ),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (expanded) desc else trimmedDescription,
                    style = CinematicTokens.BodySmallStyle.copy(
                        color = CinematicTokens.TextSecondary,
                        lineHeight = 20.sp,
                    ),
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = if (expanded) "Show less" else "Read more",
                        style = CinematicTokens.LabelTagStyle.copy(
                            color = CinematicTokens.PrimaryCoral,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CinematicTokens.PrimaryCoral,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Section C: Genres and Themes
        val tags = tagsProvider()
        if (!tags.isNullOrEmpty()) {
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
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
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

        // Section D: Anime Information (Rich Metadata)
        if (expanded && anilistMedia != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Information",
                    style = CinematicTokens.LabelMediumStyle.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = CinematicTokens.TextPrimary,
                    ),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                
                val infoList = buildList {
                    anilistMedia.englishTitle?.let { add("English" to it) }
                    anilistMedia.nativeTitle?.let { add("Native" to it) }
                    anilistMedia.romajiTitle?.let { add("Romaji" to it) }
                    anilistMedia.startDate?.let { date -> 
                        if (date.year != null) {
                            add("Start Date" to "${date.year}-${date.month?.toString()?.padStart(2, '0') ?: "01"}-${date.day?.toString()?.padStart(2, '0') ?: "01"}")
                        }
                    }
                }
                
                infoList.forEach { (label, value) ->
                    Row(
                        modifier = Modifier.padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = label,
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = CinematicTokens.TextSecondary,
                                fontWeight = FontWeight.Medium
                            ),
                            modifier = Modifier.width(80.dp)
                        )
                        Text(
                            text = value,
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = CinematicTokens.TextPrimary
                            )
                        )
                    }
                }
            }
        }

        // Section E: Related Anime
        if (relations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = Color.Transparent
            ) {
                Column {
                    Text(
                        text = "Related Anime",
                        style = CinematicTokens.LabelMediumStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = CinematicTokens.TextPrimary,
                        ),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    RelatedAnimeRows(
                        relations = relations,
                        onRelatedClick = onRelatedClick,
                        onRelatedLongClick = onRelatedLongClick,
                        displayMode = relatedDisplayMode,
                    )
                }
            }
        }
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
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(coverModel)
                    .crossfade(true)
                    .build(),
                contentDescription = stringResource(MR.strings.manga_cover),
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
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
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            .padding(top = appBarPadding + 168.dp),
    ) {
        AnimeContentInfo(
            title = anime.title, author = anime.author, artist = anime.artist,
            status = anime.status, sourceName = sourceName, isStubSource = isStubSource,
            doSearch = doSearch, anilistMedia = anilistMedia,
            anilistTrackingState = anilistTrackingState,
            onRefreshAnilistTracking = onRefreshAnilistTracking,
            onEditAnilistTracking = onEditAnilistTracking,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.TextButton(onClick = onCoverClick) { Text("Artwork") }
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

    // Main Title
    Text(
        text = title.ifBlank { stringResource(MR.strings.unknown_title) },
        style = CinematicTokens.ScreenHeadingStyle.copy(
            color = CinematicTokens.TextPrimary,
            fontWeight = FontWeight.ExtraBold,
        ),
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

    Row(
        modifier = Modifier.padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        anilistMedia?.format?.let { format ->
            if (format.isNotBlank()) {
                CinematicBadge(
                    text = format,
                    variant = CinematicBadgeVariant.Outline,
                )
            }
        }
        anilistMedia?.seasonYear?.let { year ->
            CinematicBadge(
                text = year.toString(),
                variant = CinematicBadgeVariant.Neutral,
            )
        }
        anilistMedia?.averageScore?.let { score ->
            if (score > 0) {
                RatingBadge(
                    score = "${score}%",
                )
            }
        }
    }
    var metadataExpanded by rememberSaveable { mutableStateOf(false) }
    androidx.compose.material3.TextButton(onClick = { metadataExpanded = !metadataExpanded }) {
        Text(if (metadataExpanded) "Hide details" else "Details")
    }
    androidx.compose.animation.AnimatedVisibility(visible = metadataExpanded) {
        Column {
            // Subtitle / Romaji / English Title
            val altSubtitle = if (!anilistMedia?.romajiTitle.isNullOrBlank() && anilistMedia?.romajiTitle != title) {
                anilistMedia?.romajiTitle
            } else if (!anilistMedia?.englishTitle.isNullOrBlank() && anilistMedia?.englishTitle != title) {
                anilistMedia?.englishTitle
            } else {
                null
            }
            if (altSubtitle != null) {
                Text(
                    text = altSubtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = textAlign ?: TextAlign.Start,
                )
            }

            // AniList Rating & Production Pill Row
            FlowRow(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Community Score rating badge
                val score = anilistMedia?.averageScore
                if (score != null && score > 0) {
                    val formattedScore = String.format(java.util.Locale.US, "%.1f", score / 10.0)
                    RatingBadge(score = formattedScore)
                }

                // Status pill
                val statusText = when (status) {
                    SAnime.ONGOING.toLong() -> stringResource(MR.strings.ongoing)
                    SAnime.COMPLETED.toLong() -> stringResource(MR.strings.completed)
                    SAnime.LICENSED.toLong() -> stringResource(MR.strings.licensed)
                    SAnime.PUBLISHING_FINISHED.toLong() -> stringResource(MR.strings.publishing_finished)
                    SAnime.CANCELLED.toLong() -> stringResource(MR.strings.cancelled)
                    SAnime.ON_HIATUS.toLong() -> stringResource(MR.strings.on_hiatus)
                    SAnime.UPCOMING.toLong() -> stringResource(AYMR.strings.upcoming)
                    else -> stringResource(MR.strings.unknown)
                }
                CinematicTag(
                    text = statusText,
                    backgroundColor = CinematicTokens.SurfaceContainer,
                    textColor = CinematicTokens.TextSecondary,
                )

                // Year pill
                if (anilistMedia?.seasonYear != null) {
                    CinematicTag(
                        text = anilistMedia.seasonYear.toString(),
                        backgroundColor = CinematicTokens.SurfaceContainer,
                        textColor = CinematicTokens.TextSecondary,
                    )
                }

                // Studio / Author pill
                val studio = author?.takeIf { it.isNotBlank() } ?: sourceName.takeIf { it.isNotBlank() }
                if (studio != null) {
                    CinematicTag(
                        text = studio,
                        backgroundColor = CinematicTokens.SurfaceContainer,
                        textColor = CinematicTokens.PrimaryCoral,
                    )
                }
            }
        }
    }

    // AniList Tracking State Chip
    if (anilistTrackingState != null) {
        Box(modifier = Modifier.padding(top = 4.dp)) {
            when (val state = anilistTrackingState) {
                is AnilistTrackRefreshResult.Loading -> {
                    Surface(
                        shape = CinematicTokens.ShapePill,
                        color = CinematicTokens.SurfaceContainer,
                        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = CinematicTokens.PrimaryCoral,
                            )
                            Text(
                                text = "AniList Syncing...",
                                style = CinematicTokens.LabelTagStyle.copy(color = CinematicTokens.TextSecondary),
                            )
                        }
                    }
                }
                is AnilistTrackRefreshResult.Tracked -> {
                    val track = state.track
                    val trackStatus = when (track.status) {
                        Anilist.WATCHING -> "Watching"
                        Anilist.PLAN_TO_WATCH -> "Plan to Watch"
                        Anilist.COMPLETED -> "Completed"
                        Anilist.REWATCHING -> "Rewatching"
                        Anilist.ON_HOLD -> "Paused"
                        Anilist.DROPPED -> "Dropped"
                        else -> "Tracked"
                    }
                    val progressText = if (track.totalEpisodes > 0) {
                        "Ep. ${track.lastEpisodeSeen.toInt()}/${track.totalEpisodes}"
                    } else if (track.lastEpisodeSeen > 0) {
                        "Ep. ${track.lastEpisodeSeen.toInt()}"
                    } else {
                        null
                    }
                    val scoreText = if (track.score > 0) {
                        "★ ${if (track.score % 1.0 == 0.0) track.score.toInt().toString() else track.score.toString()}"
                    } else {
                        null
                    }
                    val displayText = buildString {
                        append("AniList: $trackStatus")
                        if (progressText != null) append(" • $progressText")
                        if (scoreText != null) append(" • $scoreText")
                    }

                    Surface(
                        shape = CinematicTokens.ShapePill,
                        color = CinematicTokens.CoralContainer,
                        border = BorderStroke(1.dp, CinematicTokens.PrimaryCoral.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .clip(CinematicTokens.ShapePill)
                            .clickable {
                                if (onEditAnilistTracking != null) {
                                    onEditAnilistTracking.invoke()
                                } else {
                                    val url = track.remoteUrl.ifBlank { "https://anilist.co/anime/${track.remoteId}" }
                                    context.openInBrowser(url)
                                }
                            },
                    ) {
                        Text(
                            text = displayText,
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = CinematicTokens.PrimaryCoral,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                is AnilistTrackRefreshResult.Untracked -> {
                    Surface(
                        shape = CinematicTokens.ShapePill,
                        color = CinematicTokens.SurfaceContainer,
                        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                        modifier = Modifier
                            .clip(CinematicTokens.ShapePill)
                            .clickable {
                                if (onEditAnilistTracking != null) {
                                    onEditAnilistTracking.invoke()
                                } else {
                                    context.openInBrowser("https://anilist.co/anime/${state.mediaId}")
                                }
                            },
                    ) {
                        Text(
                            text = "AniList: + Add to list",
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = CinematicTokens.TextSecondary,
                                fontWeight = FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                is AnilistTrackRefreshResult.Error -> {
                    Surface(
                        shape = CinematicTokens.ShapePill,
                        color = CinematicTokens.SurfaceContainer,
                        border = BorderStroke(1.dp, CinematicTokens.PrimaryCoral.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .clip(CinematicTokens.ShapePill)
                            .clickable {
                                if (state.isRetryable) {
                                    onRefreshAnilistTracking?.invoke()
                                } else {
                                    onEditAnilistTracking?.invoke()
                                }
                            },
                    ) {
                        Text(
                            text = if (state.isRetryable) "AniList: Sync error (Tap to retry)" else "AniList: Auth required",
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = CinematicTokens.PrimaryCoral,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                is AnilistTrackRefreshResult.SignedOut -> {
                    Surface(
                        shape = CinematicTokens.ShapePill,
                        color = CinematicTokens.SurfaceContainer,
                        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
                        modifier = Modifier
                            .clip(CinematicTokens.ShapePill)
                            .clickable { onEditAnilistTracking?.invoke() },
                    ) {
                        Text(
                            text = "AniList: Sign in to track",
                            style = CinematicTokens.LabelTagStyle.copy(
                                color = CinematicTokens.TextSecondary,
                                fontWeight = FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
