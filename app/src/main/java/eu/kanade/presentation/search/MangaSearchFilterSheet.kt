package eu.kanade.presentation.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kanade.presentation.components.AdaptiveSheet
import eu.kanade.presentation.theme.CinematicBottomSheetDragHandle
import eu.kanade.presentation.theme.CinematicFilterChip
import eu.kanade.presentation.theme.CinematicIconButton
import eu.kanade.presentation.theme.CinematicPrimaryButton
import eu.kanade.presentation.theme.CinematicSecondaryButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.discovery.manga.MangaRegionFilter
import eu.kanade.tachiyomi.ui.discovery.manga.mangaGenres
import eu.kanade.tachiyomi.ui.search.manga.MangaSearchFilterState
import eu.kanade.tachiyomi.ui.search.manga.MangaSearchFilters

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MangaSearchFilterSheet(
    filters: MangaSearchFilterState,
    onApply: (MangaSearchFilterState) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftFilters by remember(filters) { mutableStateOf(filters) }

    AdaptiveSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CinematicTokens.ShapeSheetV2)
                .border(
                    width = 1.dp,
                    color = CinematicTokens.Divider,
                    shape = CinematicTokens.ShapeSheetV2,
                )
                .background(CinematicTokens.Surface)
                .navigationBarsPadding(),
        ) {
            CinematicBottomSheetDragHandle(
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Search Filters",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            ),
                            color = CinematicTokens.TextPrimary,
                        )
                        if (draftFilters.activeFilterCount > 0) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "(${draftFilters.activeFilterCount})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = CinematicTokens.PrimaryCoral,
                            )
                        }
                    }
                    Text(
                        text = "Filter AniList manga discovery and rankings",
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                    )
                }

                if (draftFilters.activeFilterCount > 0) {
                    CinematicTextButton(
                        text = "Reset",
                        onClick = { draftFilters = MangaSearchFilterState() },
                        contentColor = CinematicTokens.PrimaryCoral,
                    )
                }

                CinematicIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "Close",
                    onClick = onDismiss,
                    size = 32.dp,
                    iconSize = 18.dp,
                    containerColor = CinematicTokens.SurfaceContainerHighest,
                    tint = CinematicTokens.TextSecondary,
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FilterSection(title = "Sort Order") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MangaSearchFilters.SORTS.forEach { (display, id) ->
                            CinematicFilterChip(
                                selected = draftFilters.sort == id,
                                onClick = { draftFilters = draftFilters.copy(sort = id) },
                                label = display,
                            )
                        }
                    }
                }

                FilterSection(title = "Format & Region") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MangaRegionFilter.entries.forEach { region ->
                            CinematicFilterChip(
                                selected = draftFilters.region == region,
                                onClick = { draftFilters = draftFilters.copy(region = region) },
                                label = region.displayName,
                            )
                        }
                    }
                }

                FilterSection(title = "Status") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MangaSearchFilters.STATUSES.forEach { (display, apiValue) ->
                            CinematicFilterChip(
                                selected = draftFilters.status == apiValue,
                                onClick = {
                                    draftFilters = draftFilters.copy(
                                        status = if (draftFilters.status == apiValue) null else apiValue,
                                    )
                                },
                                label = display,
                            )
                        }
                    }
                }

                FilterSection(title = "Genres") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        mangaGenres.forEach { genre ->
                            CinematicFilterChip(
                                selected = draftFilters.genre.equals(genre, ignoreCase = true),
                                onClick = {
                                    draftFilters = draftFilters.copy(
                                        genre = if (draftFilters.genre.equals(
                                                genre,
                                                ignoreCase = true,
                                            )
                                        ) {
                                            null
                                        } else {
                                            genre
                                        },
                                    )
                                },
                                label = genre,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinematicTokens.Surface)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CinematicSecondaryButton(
                    text = "Clear All",
                    onClick = {
                        draftFilters = MangaSearchFilterState()
                        onReset()
                    },
                    modifier = Modifier.weight(1f),
                )

                val ctaText = if (draftFilters.activeFilterCount > 0) {
                    "Apply (${draftFilters.activeFilterCount})"
                } else {
                    "Apply"
                }

                CinematicPrimaryButton(
                    text = ctaText,
                    onClick = { onApply(draftFilters) },
                    modifier = Modifier.weight(2f),
                )
            }
        }
    }
}
