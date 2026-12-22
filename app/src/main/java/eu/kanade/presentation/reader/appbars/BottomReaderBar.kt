package eu.kanade.presentation.reader.appbars

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.reader.setting.ReaderOrientation
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun BottomReaderBar(
    backgroundColor: Color,
    readingMode: ReadingMode,
    onClickReadingMode: () -> Unit,
    orientation: ReaderOrientation,
    onClickOrientation: () -> Unit,
    cropEnabled: Boolean,
    onClickCropBorder: () -> Unit,
    onClickSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(backgroundColor),
    ) {
        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val readingModeLabel = "${stringResource(MR.strings.viewer)}: ${stringResource(readingMode.stringRes)}"
            IconButton(
                onClick = onClickReadingMode,
                modifier = Modifier
                    .sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    )
                    .semantics {
                        selected = readingMode != ReadingMode.DEFAULT
                        stateDescription = readingModeLabel
                    },
            ) {
                Icon(
                    painter = painterResource(readingMode.iconRes),
                    contentDescription = readingModeLabel,
                    tint = if (readingMode != ReadingMode.DEFAULT) {
                        CinematicTokens.AccentGold
                    } else {
                        CinematicTokens.TextPrimary
                    },
                )
            }

            val orientationLabel = "${stringResource(
                MR.strings.rotation_type,
            )}: ${stringResource(orientation.stringRes)}"
            IconButton(
                onClick = onClickOrientation,
                modifier = Modifier
                    .sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    )
                    .semantics {
                        selected = orientation != ReaderOrientation.DEFAULT
                        stateDescription = orientationLabel
                    },
            ) {
                Icon(
                    imageVector = orientation.icon,
                    contentDescription = orientationLabel,
                    tint = if (orientation != ReaderOrientation.DEFAULT) {
                        CinematicTokens.AccentGold
                    } else {
                        CinematicTokens.TextPrimary
                    },
                )
            }

            val cropState = stringResource(if (cropEnabled) MR.strings.on else MR.strings.off)
            IconButton(
                onClick = onClickCropBorder,
                modifier = Modifier
                    .sizeIn(
                        minWidth = CinematicTokens.ControlTouchTarget,
                        minHeight = CinematicTokens.ControlTouchTarget,
                    )
                    .semantics {
                        selected = cropEnabled
                        stateDescription = cropState
                    },
            ) {
                Icon(
                    painter = painterResource(
                        if (cropEnabled) R.drawable.ic_crop_24dp else R.drawable.ic_crop_off_24dp,
                    ),
                    contentDescription = stringResource(MR.strings.pref_crop_borders),
                    tint = if (cropEnabled) CinematicTokens.AccentGold else CinematicTokens.TextPrimary,
                )
            }

            IconButton(
                onClick = onClickSettings,
                modifier = Modifier.sizeIn(
                    minWidth = CinematicTokens.ControlTouchTarget,
                    minHeight = CinematicTokens.ControlTouchTarget,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(MR.strings.action_settings),
                    tint = CinematicTokens.TextPrimary,
                )
            }
        }
    }
}
