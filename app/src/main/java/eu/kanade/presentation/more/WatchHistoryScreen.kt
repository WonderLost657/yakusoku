package eu.kanade.presentation.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import eu.kanade.presentation.entries.anime.components.episodeProgressPresentation
import eu.kanade.presentation.history.HistoryDeleteAllDialog
import eu.kanade.presentation.history.HistoryDeleteDialog
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.ui.entries.anime.AnimeScreen
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import tachiyomi.domain.history.anime.interactor.RemoveAnimeHistory
import tachiyomi.domain.history.anime.model.AnimeHistoryWithRelations
import tachiyomi.domain.items.episode.interactor.GetEpisode
import tachiyomi.domain.items.episode.model.Episode
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object WatchHistoryScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val getAnimeHistory = remember { Injekt.get<GetAnimeHistory>() }
        val removeAnimeHistory = remember { Injekt.get<RemoveAnimeHistory>() }
        val getEpisode = remember { Injekt.get<GetEpisode>() }
        val playerPreferences = remember { Injekt.get<PlayerPreferences>() }

        var searchOpen by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        var pendingDelete by remember { mutableStateOf<AnimeHistoryWithRelations?>(null) }
        var showClearAllDialog by remember { mutableStateOf(false) }

        val historyFlow = remember(searchQuery) { getAnimeHistory.subscribe(searchQuery) }
        val historyList by historyFlow.collectAsState(initial = emptyList())
        val episodeDetails = remember { mutableStateMapOf<Long, Episode>() }

        LaunchedEffect(historyList) {
            val missing = historyList.map { it.episodeId }.distinct().filter { it !in episodeDetails }
            if (missing.isNotEmpty()) {
                val loaded = withContext(Dispatchers.IO) {
                    missing.mapNotNull { id -> getEpisode.await(id)?.let { id to it } }
                }
                loaded.forEach { (id, ep) -> episodeDetails[id] = ep }
            }
        }

        val zoneId = remember { ZoneId.systemDefault() }
        val today = remember { LocalDate.now(zoneId) }
        val yesterday = remember(today) { today.minusDays(1) }
        val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()) }

        val groupedHistory = remember(historyList, today) {
            historyList.groupBy { item ->
                val seenDate = item.seenAt?.let {
                    Instant.ofEpochMilli(it.time).atZone(zoneId).toLocalDate()
                }
                when (seenDate) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    null -> "Earlier"
                    else -> seenDate.format(dateFormatter)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = navigator::pop) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = CinematicTokens.TextPrimary,
                    )
                }
                Text(
                    text = "Watch history",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = CinematicTokens.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.weight(1f).padding(start = 4.dp),
                )
                IconButton(onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                }) {
                    Icon(
                        imageVector = if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search,
                        contentDescription = "Search watch history",
                        tint = CinematicTokens.TextSecondary,
                    )
                }
                IconButton(
                    onClick = { showClearAllDialog = true },
                    enabled = historyList.isNotEmpty(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Clear watch history",
                        tint = if (historyList.isNotEmpty()) CinematicTokens.TextSecondary else CinematicTokens.Divider,
                    )
                }
            }
            HorizontalDivider(color = CinematicTokens.Divider)

            AnimatedVisibility(visible = searchOpen) {
                Column {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeCard,
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = CinematicTokens.TextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                cursorBrush = SolidColor(CinematicTokens.AccentGold),
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                                decorationBox = { inner ->
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = "Filter watch history...",
                                            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
                                        )
                                    }
                                    inner()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear",
                                    tint = CinematicTokens.TextSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { searchQuery = "" },
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = CinematicTokens.Divider)
                }
            }

            if (historyList.isEmpty()) {
                CinematicEmptyState(
                    title = if (searchQuery.isBlank()) "No watch history" else "No matching episodes",
                    subtitle = if (searchQuery.isBlank()) {
                        "Episodes you stream will appear here grouped by date."
                    } else {
                        "Try another search query."
                    },
                    icon = Icons.Outlined.History,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    groupedHistory.forEach { (dateLabel, rows) ->
                        item(key = "hdr-$dateLabel") {
                            Text(
                                text = dateLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = CinematicTokens.TextSecondary,
                                ),
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
                            )
                            HorizontalDivider(color = CinematicTokens.Divider)
                        }
                        items(rows, key = { "hist-${it.id}" }) { item ->
                            val ep = episodeDetails[item.episodeId]
                            val progress = remember(ep?.lastSecondSeen, ep?.totalSeconds, ep?.seen) {
                                episodeProgressPresentation(
                                    positionMs = ep?.lastSecondSeen ?: 0L,
                                    durationMs = ep?.totalSeconds ?: 0L,
                                    seen = ep?.seen ?: false,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { navigator.push(AnimeScreen(item.animeId)) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(124.dp)
                                        .aspectRatio(16f / 9f)
                                        .clip(CinematicTokens.ShapeCard)
                                        .background(CinematicTokens.Surface),
                                ) {
                                    AsyncImage(
                                        model = item.coverData,
                                        contentDescription = item.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    val fraction = progress.progressFraction
                                    if (fraction != null && fraction > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(CinematicTokens.Divider),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                                                    .background(CinematicTokens.AccentGold),
                                            )
                                        }
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = CinematicTokens.TextPrimary,
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val epNum = if (item.episodeNumber > 0) item.episodeNumber.toInt() else 1
                                    Text(
                                        text = "Episode $epNum",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = CinematicTokens.TextSecondary,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        maxLines = 1,
                                    )
                                    val durationSec = (ep?.totalSeconds ?: 0L) / 1000L
                                    val watchedSec = (ep?.lastSecondSeen ?: 0L) / 1000L
                                    if (durationSec > 0L) {
                                        Text(
                                            text = "${formatSecondsMmSs(watchedSec)} / ${formatSecondsMmSs(durationSec)}",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = CinematicTokens.TextSecondary,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val extPlayer = playerPreferences.alwaysUseExternalPlayer().get()
                                        scope.launch {
                                            MainActivity.startPlayerActivity(context, item.animeId, item.episodeId, extPlayer)
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Resume ${item.title}",
                                        tint = CinematicTokens.AccentGold,
                                    )
                                }
                                IconButton(onClick = { pendingDelete = item }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Remove",
                                        tint = CinematicTokens.TextSecondary,
                                    )
                                }
                            }
                            HorizontalDivider(color = CinematicTokens.Divider)
                        }
                    }
                }
            }
        }

        pendingDelete?.let { item ->
            HistoryDeleteDialog(
                onDismissRequest = { pendingDelete = null },
                onDelete = { deleteAllForAnime ->
                    scope.launch(Dispatchers.IO) {
                        if (deleteAllForAnime) {
                            removeAnimeHistory.await(item.animeId)
                        } else {
                            removeAnimeHistory.await(item)
                        }
                    }
                },
                isManga = false,
            )
        }

        if (showClearAllDialog) {
            HistoryDeleteAllDialog(
                onDismissRequest = { showClearAllDialog = false },
                onDelete = {
                    scope.launch(Dispatchers.IO) {
                        removeAnimeHistory.awaitAll()
                    }
                },
            )
        }
    }
}

private fun formatSecondsMmSs(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0L)
    val m = safe / 60L
    val s = safe % 60L
    return "%02d:%02d".format(Locale.US, m, s)
}
