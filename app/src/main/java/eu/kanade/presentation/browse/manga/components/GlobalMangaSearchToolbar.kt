package eu.kanade.presentation.browse.manga.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicLinearProgressIndicator
import eu.kanade.presentation.theme.CinematicSearchField
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.browse.manga.source.globalsearch.MangaSourceFilter
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.clearFocusOnSoftKeyboardHide
import tachiyomi.presentation.core.util.runOnEnterKeyPressed

@Composable
fun GlobalMangaSearchToolbar(
    searchQuery: String?,
    progress: Int,
    total: Int,
    navigateUp: () -> Unit,
    onChangeSearchQuery: (String?) -> Unit,
    onSearch: (String) -> Unit,
    sourceFilter: MangaSourceFilter,
    onChangeSearchFilter: (MangaSourceFilter) -> Unit,
    onlyShowHasResults: Boolean,
    onToggleResults: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    onCancelSearch: (() -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val isSearching = progress in 0..<total && total > 0
    val submitSearch: () -> Unit = {
        val query = searchQuery?.trim().orEmpty()
        if (query.isNotEmpty()) {
            onSearch(query)
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CinematicTokens.Canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = navigateUp,
                modifier = Modifier.size(CinematicTokens.ControlTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = stringResource(MR.strings.action_bar_up_description),
                    tint = CinematicTokens.TextPrimary,
                )
            }
            CinematicSearchField(
                query = searchQuery.orEmpty(),
                onQueryChange = { onChangeSearchQuery(it) },
                label = stringResource(MR.strings.action_global_search),
                placeholder = "Title, author, or tag across sources",
                clearLabel = stringResource(MR.strings.action_close),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                modifier = Modifier
                    .weight(1f)
                    .runOnEnterKeyPressed(action = submitSearch)
                    .clearFocusOnSoftKeyboardHide(),
            )
            if (isSearching && onCancelSearch != null) {
                CinematicTextButton(
                    text = stringResource(MR.strings.action_cancel),
                    onClick = onCancelSearch,
                    contentColor = CinematicTokens.AccentGoldText,
                )
            }
        }

        if (isSearching) {
            Box(modifier = Modifier.fillMaxWidth()) {
                CinematicLinearProgressIndicator(
                    progress = progress.toFloat() / total.coerceAtLeast(1).toFloat(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CinematicTokens.ProgressTrackHeight),
                )
            }
        }

        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CinematicFilterChip(
                selected = sourceFilter == MangaSourceFilter.PinnedOnly,
                onClick = { onChangeSearchFilter(MangaSourceFilter.PinnedOnly) },
                leadingIcon = Icons.Outlined.PushPin,
                label = stringResource(MR.strings.pinned_sources),
                shape = CinematicTokens.ShapeSmall,
            )
            CinematicFilterChip(
                selected = sourceFilter == MangaSourceFilter.All,
                onClick = { onChangeSearchFilter(MangaSourceFilter.All) },
                leadingIcon = Icons.Outlined.DoneAll,
                label = stringResource(MR.strings.all),
                shape = CinematicTokens.ShapeSmall,
            )
            CinematicFilterChip(
                selected = onlyShowHasResults,
                onClick = onToggleResults,
                leadingIcon = Icons.Outlined.FilterList,
                label = stringResource(MR.strings.has_results),
                shape = CinematicTokens.ShapeSmall,
            )
            if (isSearching) {
                Text(
                    text = "$progress / $total",
                    style = CinematicTokens.BodySmallStyle.copy(fontFeatureSettings = "tnum"),
                    color = CinematicTokens.TextSecondary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }

        HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
    }
}
