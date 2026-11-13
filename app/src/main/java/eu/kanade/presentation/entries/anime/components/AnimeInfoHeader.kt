package eu.kanade.presentation.entries.anime.components

import eu.kanade.presentation.feedback.FeedbackMenu
import eu.kanade.domain.feedback.FeedbackTarget
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Schedule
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
import androidx.compose.ui.semantics.Role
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
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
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
import java.time.Instant
import java.time.temporal.ChronoUnit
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
                .height(280.dp),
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
                    .alpha(0.45f),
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
    nextUpdate: Instant?,
    isUserIntervalMode: Boolean,
    onAddToLibraryClicked: () -> Unit,
    onWebViewClicked: (() -> Unit)?,
    onWebViewLongClicked: (() -> Unit)?,
    onTrackingClicked: (() -> Unit)?,
    onEditIntervalClicked: (() -> Unit)?,
    onEditCategory: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val nextUpdateDays = remember(nextUpdate) {
        if (nextUpdate != null) {
            val now = Instant.now()
            now.until(nextUpdate, ChronoUnit.DAYS).toInt().coerceAtLeast(0)
        } else {
            null
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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

        // 3. Expected Update Interval (only if in library and editable)
        if (onEditIntervalClicked != null) {
            val intervalTitle = when (nextUpdateDays) {
                null -> stringResource(MR.strings.not_applicable)
                0 -> stringResource(MR.strings.manga_interval_expected_update_soon)
                else -> pluralStringResource(MR.plurals.day, count = nextUpdateDays, nextUpdateDays)
            }
            CinematicTacticalButton(
                title = intervalTitle,
                icon = Icons.Outlined.Schedule,
                tint = if (isUserIntervalMode) CinematicTokens.PrimaryCoral else CinematicTokens.TextSecondary,
                onClick = onEditIntervalClicked,
                modifier = Modifier.weight(1f),
            )
        }

        // 4. Web View / Source Hub (only if source provides web url)
        if (onWebViewClicked != null) {
            CinematicTacticalButton(
                title = stringResource(MR.strings.action_web_view),
                icon = Icons.Outlined.Public,
                tint = CinematicTokens.TextSecondary,
                onClick = onWebViewClicked,
                onLongClick = onWebViewLongClicked,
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
    onLongClick: (() -> Unit)? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CinematicTokens.SurfaceContainer,
        border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
        modifier = modifier
            .height(52.dp)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = title,
                style = CinematicTokens.LabelTagStyle.copy(
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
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
 * Prominent Cinematic Watch Now / Resume Primary Hero CTA button.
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

    CinematicPrimaryButton(
        text = mainText,
        icon = Icons.Filled.PlayArrow,
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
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
) {
    Column(modifier = modifier) {
        val (expanded, onExpanded) = rememberSaveable {
            mutableStateOf(defaultExpandState)
        }
        val desc = description.takeIf { !it.isNullOrBlank() } ?: stringResource(MR.strings.description_placeholder)
        val trimmedDescription = remember(desc) {
            desc.replace(whitespaceLineRegex, "\n").trimEnd()
        }

        // Stitch Synopsis Module
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = CinematicTokens.Surface,
            border = BorderStroke(1.dp, CinematicTokens.SubtleBorder),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clickable(
                    role = Role.Button,
                    onClick = { onExpanded(!expanded) },
                ),
        ) {
            Column(modifier = Modifier.padding(14.dp).animateContentSize(CinematicTokens.fastTween())) {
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

                if (relations.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    RelatedAnimeRows(
                        relations = relations,
                        onRelatedClick = onRelatedClick,
                        onRelatedLongClick = onRelatedLongClick,
                        displayMode = relatedDisplayMode,
                    )
                }
            }
        }

        // Stitch Genre Tags Strip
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
            topBadge = { FeedbackMenu(FeedbackTarget.anime(anime)) },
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = appBarPadding + 56.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val coverModel = if (anime.hasCustomCover(Injekt.get())) anime else anilistMedia?.coverImageUrl ?: anime
        // 2:3 Vertical Poster Card
        CinematicPosterCard(
            width = 112.dp,
            aspectRatio = CinematicTokens.PosterAspectRatio,
            onClick = onCoverClick,
            topBadge = {
                Column {
                    CinematicTag(
                        text = "4K UHD",
                        backgroundColor = CinematicTokens.CoralContainer,
                        textColor = CinematicTokens.PrimaryCoral,
                    )
                    FeedbackMenu(FeedbackTarget.anime(anime))
                }
            },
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

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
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

    // Japanese / Kanji Title
    val kanjiTitle = anilistMedia?.nativeTitle?.takeIf { it.isNotBlank() }
    if (kanjiTitle != null) {
        Text(
            text = kanjiTitle,
            style = CinematicTokens.JapaneseSubtitleStyle.copy(
                color = CinematicTokens.PrimaryCoral,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign ?: TextAlign.Start,
        )
    }

    // Main Title
    Text(
        text = title.ifBlank { stringResource(MR.strings.unknown_title) },
        style = CinematicTokens.ScreenHeadingStyle.copy(
            color = CinematicTokens.TextPrimary,
            fontWeight = FontWeight.ExtraBold,
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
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
