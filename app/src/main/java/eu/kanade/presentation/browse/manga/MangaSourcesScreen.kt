package eu.kanade.presentation.browse.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.browse.manga.components.BaseMangaSourceItem
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.ListRowsLoadingSkeleton
import eu.kanade.tachiyomi.ui.browse.manga.source.MangaSourcesScreenModel
import eu.kanade.tachiyomi.ui.browse.manga.source.browse.BrowseMangaSourceScreenModel.Listing
import eu.kanade.tachiyomi.util.system.LocaleHelper
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.domain.source.manga.model.Pin
import tachiyomi.domain.source.manga.model.Source
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.topSmallPaddingValues
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.plus
import tachiyomi.source.local.entries.manga.LocalMangaSource

@Composable
fun MangaSourcesScreen(
    state: MangaSourcesScreenModel.State,
    contentPadding: PaddingValues,
    onClickItem: (Source, Listing) -> Unit,
    onClickPin: (Source) -> Unit,
    onLongClickItem: (Source) -> Unit,
    onClickSearch: () -> Unit = {},
    onClickFilters: () -> Unit = {},
    onClickExtensionHub: () -> Unit = {},
    recommendations: @Composable () -> Unit = {},
) {
    val maxWidth = recommendedContentMaxWidth()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinematicTokens.Canvas),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
        ) {
            when {
                state.isLoading -> ListRowsLoadingSkeleton(contentPadding = contentPadding + topSmallPaddingValues)
                state.isEmpty -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CinematicEmptyState(
                                title = stringResource(MR.strings.source_empty_screen),
                                subtitle = "Enable source languages or install manga extensions from the Hub.",
                                icon = Icons.Outlined.Explore,
                                actionText = "Extension Hub",
                                onActionClick = onClickExtensionHub,
                            )
                            CinematicOutlinedButton(
                                text = stringResource(MR.strings.action_filter),
                                icon = Icons.Outlined.FilterList,
                                onClick = onClickFilters,
                            )
                        }
                    }
                }
                else -> {
                    ScrollbarLazyColumn(
                        contentPadding = contentPadding + topSmallPaddingValues + PaddingValues(bottom = 24.dp),
                    ) {
                        item(key = "manga_explore_search_header") {
                            ExploreSearchAndActionsHeader(
                                onClickSearch = onClickSearch,
                                onClickFilters = onClickFilters,
                                onClickExtensionHub = onClickExtensionHub,
                            )
                        }

                        item(key = "reading_matches") { recommendations() }
                        items(
                            items = state.items,
                            contentType = {
                                when (it) {
                                    is MangaSourceUiModel.Header -> "header"
                                    is MangaSourceUiModel.Item -> "item"
                                }
                            },
                            key = {
                                when (it) {
                                    is MangaSourceUiModel.Header -> "header-${it.language}"
                                    is MangaSourceUiModel.Item -> "source-${it.source.key()}"
                                }
                            },
                        ) { model ->
                            when (model) {
                                is MangaSourceUiModel.Header -> {
                                    SourceHeader(
                                        modifier = Modifier.animateItem(),
                                        language = model.language,
                                    )
                                }
                                is MangaSourceUiModel.Item -> SourceItem(
                                    modifier = Modifier.animateItem(),
                                    source = model.source,
                                    onClickItem = onClickItem,
                                    onLongClickItem = onLongClickItem,
                                    onClickPin = onClickPin,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreSearchAndActionsHeader(
    onClickSearch: () -> Unit,
    onClickFilters: () -> Unit,
    onClickExtensionHub: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            onClick = onClickSearch,
            shape = CinematicTokens.ShapeGroupedSurface,
            color = CinematicTokens.Surface,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CinematicTokens.ControlTouchTarget),
        ) {
            Row(
                modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = CinematicTokens.TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Search all manga sources",
                    style = CinematicTokens.BodyMediumStyle,
                    color = CinematicTokens.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onClickFilters,
                    modifier = Modifier.size(CinematicTokens.ControlTouchTarget),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tune,
                        contentDescription = stringResource(MR.strings.action_filter),
                        tint = CinematicTokens.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CinematicFilterChip(
                selected = false,
                onClick = onClickExtensionHub,
                label = "Extension Hub",
                leadingIcon = Icons.Outlined.Extension,
                shape = CinematicTokens.ShapeSmall,
            )
            CinematicFilterChip(
                selected = false,
                onClick = onClickFilters,
                label = "Languages & sources",
                leadingIcon = Icons.Outlined.FilterList,
                shape = CinematicTokens.ShapeSmall,
            )
        }
    }
}

@Composable
private fun SourceHeader(
    language: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = LocaleHelper.getSourceDisplayName(language, context),
            modifier = Modifier
                .padding(
                    horizontal = CinematicTokens.OuterMarginPhone,
                    vertical = 10.dp,
                ),
            style = CinematicTokens.LabelLargeStyle,
            color = CinematicTokens.AccentGoldText,
        )
    }
}

@Composable
private fun SourceItem(
    source: Source,
    onClickItem: (Source, Listing) -> Unit,
    onLongClickItem: (Source) -> Unit,
    onClickPin: (Source) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 3.dp),
    ) {
        Surface(
            shape = CinematicTokens.ShapeCard,
            color = CinematicTokens.Surface,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
        ) {
            BaseMangaSourceItem(
                source = source,
                onClickItem = { onClickItem(source, Listing.Popular) },
                onLongClickItem = { onLongClickItem(source) },
                action = {
                    if (source.supportsLatest) {
                        CinematicTextButton(
                            text = stringResource(MR.strings.latest),
                            onClick = { onClickItem(source, Listing.Latest) },
                            contentColor = CinematicTokens.AccentGoldText,
                        )
                    }
                    SourcePinButton(
                        isPinned = Pin.Pinned in source.pin,
                        onClick = { onClickPin(source) },
                    )
                },
            )
        }
    }
}

@Composable
private fun SourcePinButton(
    isPinned: Boolean,
    onClick: () -> Unit,
) {
    val icon = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin
    val tint = if (isPinned) CinematicTokens.AccentGold else CinematicTokens.TextSecondary
    val description = stringResource(if (isPinned) MR.strings.action_unpin else MR.strings.action_pin)
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(CinematicTokens.ControlTouchTarget)
            .semantics { contentDescription = description },
    ) {
        Icon(
            imageVector = icon,
            tint = tint,
            contentDescription = description,
        )
    }
}

@Composable
fun MangaSourceOptionsDialog(
    source: Source,
    onClickPin: () -> Unit,
    onClickDisable: () -> Unit,
    // SY -->
    onClickToggleDataSaver: (() -> Unit)?,
    // SY <--
    onDismiss: () -> Unit,
) {
    KineticDialog(
        onDismissRequest = onDismiss,
        title = source.visualName,
        confirmText = null,
        dismissText = stringResource(MR.strings.action_cancel),
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            val textId = if (Pin.Pinned in source.pin) MR.strings.action_unpin else MR.strings.action_pin
            SourceOptionRow(
                label = stringResource(textId),
                onClick = onClickPin,
            )
            if (source.id != LocalMangaSource.ID) {
                HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                SourceOptionRow(
                    label = stringResource(MR.strings.action_disable),
                    onClick = onClickDisable,
                )
            }
            if (onClickToggleDataSaver != null) {
                HorizontalDivider(color = CinematicTokens.Divider, thickness = 1.dp)
                SourceOptionRow(
                    label = if (source.isExcludedFromDataSaver) {
                        stringResource(AYMR.strings.data_saver_stop_exclude)
                    } else {
                        stringResource(AYMR.strings.data_saver_exclude)
                    },
                    onClick = onClickToggleDataSaver,
                )
            }
        }
    }
}

@Composable
private fun SourceOptionRow(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = label,
            style = CinematicTokens.BodyMediumStyle,
            color = CinematicTokens.TextPrimary,
        )
    }
}

sealed interface MangaSourceUiModel {
    data class Item(val source: Source) : MangaSourceUiModel
    data class Header(val language: String) : MangaSourceUiModel
}
