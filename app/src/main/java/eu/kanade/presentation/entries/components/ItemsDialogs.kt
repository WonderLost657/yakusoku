package eu.kanade.presentation.entries.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.tachiyomi.util.system.isReleaseBuildType
import kotlinx.collections.immutable.toImmutableList
import tachiyomi.domain.entries.anime.interactor.AnimeFetchInterval
import tachiyomi.domain.entries.manga.interactor.MangaFetchInterval
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.WheelTextPicker
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.absoluteValue

@Composable
fun DeleteItemsDialog(
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
    isManga: Boolean,
) {
    val subtitle = if (isManga) MR.strings.confirm_delete_chapters else AYMR.strings.confirm_delete_episodes
    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.are_you_sure),
        icon = Icons.Outlined.DeleteOutline,
        message = stringResource(subtitle),
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            onDismissRequest()
            onConfirm()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        isDestructive = true,
    )
}

@Composable
fun SetIntervalDialog(
    interval: Int,
    nextUpdate: Instant?,
    onDismissRequest: () -> Unit,
    isManga: Boolean,
    onValueChanged: ((Int) -> Unit)? = null,
) {
    var selectedInterval by rememberSaveable { mutableIntStateOf(if (interval < 0) -interval else 0) }

    val nextUpdateDays = remember(nextUpdate) {
        return@remember if (nextUpdate != null) {
            val now = Instant.now()
            now.until(nextUpdate, ChronoUnit.DAYS).toInt().coerceAtLeast(0)
        } else {
            null
        }
    }

    KineticDialog(
        onDismissRequest = onDismissRequest,
        title = stringResource(MR.strings.pref_library_update_smart_update),
        icon = Icons.Outlined.Schedule,
        confirmText = stringResource(MR.strings.action_ok),
        onConfirm = {
            onValueChanged?.invoke(selectedInterval)
            onDismissRequest()
        },
        dismissText = stringResource(MR.strings.action_cancel),
        content = {
            Column {
                if (nextUpdateDays != null && nextUpdateDays >= 0 && interval >= 0) {
                    Text(
                        stringResource(
                            if (isManga) {
                                MR.strings.manga_interval_expected_update
                            } else {
                                AYMR.strings.anime_interval_expected_update
                            },
                            pluralStringResource(
                                MR.plurals.day,
                                count = nextUpdateDays,
                                nextUpdateDays,
                            ),
                            pluralStringResource(
                                MR.plurals.day,
                                count = interval.absoluteValue,
                                interval.absoluteValue,
                            ),
                        ),
                        style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextSecondary),
                    )
                } else {
                    Text(
                        stringResource(
                            if (isManga) {
                                MR.strings.manga_interval_expected_update_null
                            } else {
                                AYMR.strings.anime_interval_expected_update_null
                            },
                        ),
                        style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextSecondary),
                    )
                }
                Spacer(Modifier.height(MaterialTheme.padding.small))

                if (onValueChanged != null && (!isReleaseBuildType)) {
                    Text(
                        text = stringResource(MR.strings.manga_interval_custom_amount),
                        style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextPrimary),
                    )

                    BoxWithConstraints(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val size = DpSize(width = maxWidth / 2, height = 128.dp)
                        val maxInterval = if (isManga) {
                            MangaFetchInterval.MAX_INTERVAL
                        } else {
                            AnimeFetchInterval.MAX_INTERVAL
                        }
                        val items = (0..maxInterval)
                            .map {
                                if (it == 0) {
                                    stringResource(MR.strings.label_default)
                                } else {
                                    it.toString()
                                }
                            }
                            .toImmutableList()
                        WheelTextPicker(
                            items = items,
                            size = size,
                            startIndex = selectedInterval,
                            onSelectionChanged = { selectedInterval = it },
                        )
                    }
                }
            }
        },
    )
}
