package eu.kanade.presentation.library.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import eu.kanade.presentation.theme.CinematicTextButton
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource

@Composable
internal fun GlobalSearchItem(
    searchQuery: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CinematicTextButton(
        text = stringResource(MR.strings.action_global_search_query, searchQuery),
        onClick = onClick,
        modifier = modifier.zIndex(99f),
    )
}
