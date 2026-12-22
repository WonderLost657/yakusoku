package eu.kanade.presentation.reader.appbars

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.reader.components.ChapterNavigator
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.ui.reader.viewer.Viewer
import eu.kanade.tachiyomi.ui.reader.viewer.pager.R2LPagerViewer
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

private val overlaySlideSpec = tween<IntOffset>(CinematicTokens.DurationFastMs)
private val overlayFadeSpec = tween<Float>(CinematicTokens.DurationFastMs)

@Composable
fun ReaderAppBars(
    visible: Boolean,
    fullscreen: Boolean,

    mangaTitle: String?,
    chapterTitle: String?,
    navigateUp: () -> Unit,
    onClickTopAppBar: () -> Unit,
    bookmarked: Boolean,
    onToggleBookmarked: () -> Unit,
    onOpenInWebView: (() -> Unit)?,
    onOpenInBrowser: (() -> Unit)?,
    onShare: (() -> Unit)?,

    viewer: Viewer?,
    onNextChapter: () -> Unit,
    enabledNext: Boolean,
    onPreviousChapter: () -> Unit,
    enabledPrevious: Boolean,
    currentPage: Int,
    totalPages: Int,
    onPageIndexChange: (Int) -> Unit,

    readingMode: ReadingMode,
    onClickReadingMode: () -> Unit,
    orientation: ReaderOrientation,
    onClickOrientation: () -> Unit,
    cropEnabled: Boolean,
    onClickCropBorder: () -> Unit,
    onClickSettings: () -> Unit,
) {
    val isRtl = viewer is R2LPagerViewer
    val motionEnabled = cinematicMotionEnabled()
    val backgroundColor = CinematicTokens.Canvas.copy(alpha = 0.92f)

    val modifierWithInsetsPadding = if (fullscreen) {
        Modifier.systemBarsPadding()
    } else {
        Modifier
    }

    Column(
        modifier = Modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = if (motionEnabled) {
                slideInVertically(
                    initialOffsetY = { -it / 3 },
                    animationSpec = overlaySlideSpec,
                ) +
                    fadeIn(animationSpec = overlayFadeSpec)
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                slideOutVertically(
                    targetOffsetY = { -it / 3 },
                    animationSpec = overlaySlideSpec,
                ) +
                    fadeOut(animationSpec = overlayFadeSpec)
            } else {
                ExitTransition.None
            },
        ) {
            Column(modifier = modifierWithInsetsPadding) {
                AppBar(
                    modifier = Modifier.clickable(onClick = onClickTopAppBar),
                    backgroundColor = backgroundColor,
                    title = mangaTitle,
                    subtitle = chapterTitle,
                    navigateUp = navigateUp,
                    actions = {
                        AppBarActions(
                            actions = persistentListOf<AppBar.AppBarAction>().builder()
                                .apply {
                                    add(
                                        AppBar.Action(
                                            title = stringResource(
                                                if (bookmarked) {
                                                    MR.strings.action_remove_bookmark
                                                } else {
                                                    MR.strings.action_bookmark
                                                },
                                            ),
                                            icon = if (bookmarked) {
                                                Icons.Outlined.Bookmark
                                            } else {
                                                Icons.Outlined.BookmarkBorder
                                            },
                                            iconTint = if (bookmarked) {
                                                CinematicTokens.AccentGold
                                            } else {
                                                null
                                            },
                                            onClick = onToggleBookmarked,
                                        ),
                                    )
                                    add(
                                        AppBar.Action(
                                            title = stringResource(MR.strings.action_settings),
                                            icon = Icons.Outlined.Settings,
                                            onClick = onClickSettings,
                                        ),
                                    )
                                    onOpenInWebView?.let {
                                        add(
                                            AppBar.OverflowAction(
                                                title = stringResource(MR.strings.action_open_in_web_view),
                                                onClick = it,
                                            ),
                                        )
                                    }
                                    onOpenInBrowser?.let {
                                        add(
                                            AppBar.OverflowAction(
                                                title = stringResource(MR.strings.action_open_in_browser),
                                                onClick = it,
                                            ),
                                        )
                                    }
                                    onShare?.let {
                                        add(
                                            AppBar.OverflowAction(
                                                title = stringResource(MR.strings.action_share),
                                                onClick = it,
                                            ),
                                        )
                                    }
                                }
                                .build(),
                        )
                    },
                )
                HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        AnimatedVisibility(
            visible = visible,
            enter = if (motionEnabled) {
                slideInVertically(
                    initialOffsetY = { it / 3 },
                    animationSpec = overlaySlideSpec,
                ) +
                    fadeIn(animationSpec = overlayFadeSpec)
            } else {
                EnterTransition.None
            },
            exit = if (motionEnabled) {
                slideOutVertically(
                    targetOffsetY = { it / 3 },
                    animationSpec = overlaySlideSpec,
                ) +
                    fadeOut(animationSpec = overlayFadeSpec)
            } else {
                ExitTransition.None
            },
        ) {
            Column(
                modifier = modifierWithInsetsPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChapterNavigator(
                    isRtl = isRtl,
                    onNextChapter = onNextChapter,
                    enabledNext = enabledNext,
                    onPreviousChapter = onPreviousChapter,
                    enabledPrevious = enabledPrevious,
                    currentPage = currentPage,
                    totalPages = totalPages,
                    onPageIndexChange = onPageIndexChange,
                )
                BottomReaderBar(
                    backgroundColor = backgroundColor,
                    readingMode = readingMode,
                    onClickReadingMode = onClickReadingMode,
                    orientation = orientation,
                    onClickOrientation = onClickOrientation,
                    cropEnabled = cropEnabled,
                    onClickCropBorder = onClickCropBorder,
                    onClickSettings = onClickSettings,
                )
            }
        }
    }
}
