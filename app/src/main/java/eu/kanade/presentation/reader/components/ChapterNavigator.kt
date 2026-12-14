package eu.kanade.presentation.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.TachiyomiPreviewTheme
import eu.kanade.presentation.util.isTabletUi
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Slider
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun ChapterNavigator(
    isRtl: Boolean,
    onNextChapter: () -> Unit,
    enabledNext: Boolean,
    onPreviousChapter: () -> Unit,
    enabledPrevious: Boolean,
    currentPage: Int,
    totalPages: Int,
    onPageIndexChange: (Int) -> Unit,
) {
    val isTabletUi = isTabletUi()
    val horizontalPadding = if (isTabletUi) 24.dp else 12.dp
    val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val haptic = LocalHapticFeedback.current

    val containerColor = CinematicTokens.Surface.copy(alpha = 0.94f)
    val buttonColor = IconButtonDefaults.filledIconButtonColors(
        containerColor = containerColor,
        contentColor = CinematicTokens.TextPrimary,
        disabledContainerColor = containerColor.copy(alpha = 0.65f),
        disabledContentColor = CinematicTokens.Disabled,
    )

    // We explicitly handle direction based on the reader viewer rather than the system direction
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledIconButton(
                enabled = if (isRtl) enabledNext else enabledPrevious,
                onClick = if (isRtl) onNextChapter else onPreviousChapter,
                colors = buttonColor,
                modifier = Modifier
                    .sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    )
                    .border(BorderStroke(1.dp, CinematicTokens.Divider), androidx.compose.foundation.shape.CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SkipPrevious,
                    contentDescription = stringResource(
                        if (isRtl) MR.strings.action_next_chapter else MR.strings.action_previous_chapter,
                    ),
                )
            }

            if (totalPages > 1) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    val safeCurrentPage = currentPage.coerceIn(1, totalPages)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .heightIn(min = CinematicTokens.ControlTouchTarget)
                            .clip(RoundedCornerShape(24.dp))
                            .background(containerColor)
                            .border(BorderStroke(1.dp, CinematicTokens.Divider), RoundedCornerShape(24.dp))
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(contentAlignment = Alignment.CenterEnd) {
                            Text(
                                text = safeCurrentPage.toString(),
                                style = CinematicTokens.LabelMediumStyle.copy(fontFeatureSettings = "tnum"),
                                color = CinematicTokens.TextPrimary,
                            )
                            // Taking up full length so the slider doesn't shift when 'currentPage' length changes
                            Text(
                                text = totalPages.toString(),
                                style = CinematicTokens.LabelMediumStyle.copy(fontFeatureSettings = "tnum"),
                                color = Color.Transparent,
                            )
                        }

                        val interactionSource = remember { MutableInteractionSource() }
                        val sliderDragged by interactionSource.collectIsDraggedAsState()
                        LaunchedEffect(safeCurrentPage) {
                            if (sliderDragged) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }

                        Slider(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            value = safeCurrentPage,
                            valueRange = 1..totalPages,
                            onValueChange = f@{
                                if (it == safeCurrentPage) return@f
                                onPageIndexChange(it - 1)
                            },
                            interactionSource = interactionSource,
                        )

                        Text(
                            text = totalPages.toString(),
                            style = CinematicTokens.LabelMediumStyle.copy(fontFeatureSettings = "tnum"),
                            color = CinematicTokens.TextSecondary,
                        )
                    }
                }
            } else if (totalPages == 1) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = containerColor,
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                    ) {
                        Text(
                            text = "1 / 1",
                            style = CinematicTokens.LabelMediumStyle.copy(fontFeatureSettings = "tnum"),
                            color = CinematicTokens.TextPrimary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            FilledIconButton(
                enabled = if (isRtl) enabledPrevious else enabledNext,
                onClick = if (isRtl) onPreviousChapter else onNextChapter,
                colors = buttonColor,
                modifier = Modifier
                    .sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    )
                    .border(BorderStroke(1.dp, CinematicTokens.Divider), androidx.compose.foundation.shape.CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = stringResource(
                        if (isRtl) MR.strings.action_previous_chapter else MR.strings.action_next_chapter,
                    ),
                )
            }
        }
    }
}

@Preview
@Composable
private fun ChapterNavigatorPreview() {
    var currentPage by remember { mutableIntStateOf(1) }
    TachiyomiPreviewTheme {
        ChapterNavigator(
            isRtl = false,
            onNextChapter = {},
            enabledNext = true,
            onPreviousChapter = {},
            enabledPrevious = true,
            currentPage = currentPage,
            totalPages = 10,
            onPageIndexChange = { currentPage = (it + 1) },
        )
    }
}
