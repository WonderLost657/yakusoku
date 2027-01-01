package eu.kanade.presentation.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.LocalCinematicAppearance
import eu.kanade.tachiyomi.ui.home.LocalAnimeRecommendationEngine
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.stats.TasteCardPalette
import eu.kanade.tachiyomi.ui.stats.TasteCardRenderer
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import tachiyomi.domain.entries.anime.interactor.GetLibraryAnime
import tachiyomi.domain.history.anime.interactor.GetAnimeHistory
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

private data class TasteProfileSummary(
    val topGenres: List<Pair<String, Float>>,
    val preferredFormats: List<String>,
    val completedCount: Int,
    val libraryCount: Int,
    val likedCount: Int,
)

object TasteProfileScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val colors = LocalCinematicAppearance.current.colors
        val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
        val recommendationPreferences = remember { Injekt.get<RecommendationPreferences>() }
        val feedback = remember { Injekt.get<FeedbackRepository>() }

        val preferredLanguage by playerPreferences.preferredStreamLanguage().collectPrefAsState()
        val showReasons by recommendationPreferences.showPersonalizedReasons().collectPrefAsState()
        var resetConfirmed by remember { mutableStateOf(false) }
        var isSharingCard by remember { mutableStateOf(false) }

        val summaryFlow = remember(feedback) {
            val engine = LocalAnimeRecommendationEngine()
            combine(
                Injekt.get<GetLibraryAnime>().subscribe(),
                Injekt.get<GetAnimeHistory>().subscribe(""),
                feedback.state,
            ) { entries, history, fbState ->
                val library = entries.distinctBy { it.id }
                val taste = engine.buildTasteProfile(
                    library = library,
                    history = history,
                    localAnimeById = library.associate { it.id to it.anime },
                    feedback = fbState.document.records.values,
                    remoteModels = fbState.document.remoteModels.filterKeys { it != feedback.deviceId }.values,
                )
                val positives = taste.positiveGenreWeights.entries
                    .filter { it.value > 0.0 }
                    .sortedByDescending { it.value }
                    .take(5)
                val totalWeight = positives.sumOf { it.value }.takeIf { it > 0.0 } ?: 1.0
                val normalized = positives.map { (genre, weight) ->
                    genre.replaceFirstChar(Char::titlecase) to (weight / totalWeight).toFloat()
                }
                val formats = taste.preferredFormats.entries
                    .filter { it.value > 0.0 }
                    .sortedByDescending { it.value }
                    .take(3)
                    .map { it.key }
                val liked = fbState.document.records.values.count { it.reaction == Reaction.LIKE }
                TasteProfileSummary(
                    topGenres = normalized,
                    preferredFormats = formats,
                    completedCount = taste.completedAnimeIds.size,
                    libraryCount = library.size,
                    likedCount = liked,
                )
            }.flowOn(Dispatchers.Default)
        }
        val summary by summaryFlow.collectAsState(initial = null)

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
                    text = "Taste profile",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = CinematicTokens.TextPrimary,
                    ),
                    modifier = Modifier.padding(start = 4.dp),
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "User-defined preferences",
                        style = MaterialTheme.typography.headlineSmall.copy(color = CinematicTokens.TextPrimary),
                    )
                    Text(
                        text = "Preferred stream language",
                        style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.TextSecondary),
                    )
                    Surface(
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeCard,
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            listOf(
                                StreamLanguage.EnglishDub to "English Dub",
                                StreamLanguage.JapaneseSub to "Japanese Sub",
                                StreamLanguage.OtherLanguage to "Other",
                            ).forEachIndexed { idx, (lang, label) ->
                                val selected = preferredLanguage == lang
                                if (idx > 0) {
                                    Box(
                                        modifier = Modifier
                                            .height(40.dp)
                                            .padding(vertical = 4.dp)
                                            .background(CinematicTokens.Divider),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(if (selected) CinematicTokens.AccentGold else Color.Transparent)
                                        .clickable(role = Role.RadioButton) {
                                            playerPreferences.preferredStreamLanguage().set(lang)
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color =
                                            if (selected) {
                                                CinematicTokens.OnAccent
                                            } else {
                                                CinematicTokens
                                                    .TextSecondary
                                            },
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Show personalized reasons on Home",
                            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Switch(
                            checked = showReasons,
                            onCheckedChange = { recommendationPreferences.showPersonalizedReasons().set(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = CinematicTokens.OnAccent,
                                checkedTrackColor = CinematicTokens.AccentGold,
                                uncheckedThumbColor = CinematicTokens.TextSecondary,
                                uncheckedTrackColor = CinematicTokens.Surface,
                            ),
                        )
                    }
                }

                HorizontalDivider(color = CinematicTokens.Divider)

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Inferred from library and watch history",
                        style = MaterialTheme.typography.headlineSmall.copy(color = CinematicTokens.TextPrimary),
                    )
                    val currentSummary = summary
                    when {
                        currentSummary == null -> {
                            Text(
                                text = "Analyzing local watch signals...",
                                style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
                            )
                        }
                        currentSummary.topGenres.isEmpty() -> {
                            Text(
                                text = "Your top genre affinities will appear here as you save and watch anime.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
                            )
                        }
                        else -> {
                            currentSummary.topGenres.forEach { (genre, fraction) ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = genre,
                                            style =
                                            MaterialTheme.typography.bodyMedium.copy(
                                                color =
                                                CinematicTokens.TextPrimary,
                                            ),
                                        )
                                        Text(
                                            text = "${(fraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = CinematicTokens.TextSecondary,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(100))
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
                            if (currentSummary.preferredFormats.isNotEmpty()) {
                                Text(
                                    text = "Preferred formats: ${currentSummary.preferredFormats.joinToString(", ")}",
                                    style =
                                    MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            Text(
                                text =
                                "${currentSummary.completedCount} completed, ${currentSummary.libraryCount} in " +
                                    "library, ${currentSummary.likedCount} liked",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = CinematicTokens.TextSecondary,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (!isSharingCard) {
                            isSharingCard = true
                            val palette = TasteCardPalette.from(colors)
                            scope.launch {
                                try {
                                    val data = TasteCardRenderer.loadTasteCardData()
                                    TasteCardRenderer.renderAndShare(context, data, palette)
                                } catch (_: Exception) {
                                    context.toast("Could not share Taste Card")
                                } finally {
                                    isSharingCard = false
                                }
                            }
                        }
                    },
                    enabled = !isSharingCard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Text(
                        text = if (isSharingCard) "Rendering Taste Card..." else "Share Taste Card",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Boosted/muted genre overrides & theme tags are planned for future updates.",
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                    )
                    Text(
                        text = if (resetConfirmed) "Dismissed signals reset" else "Reset dismissed signals",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (resetConfirmed) CinematicTokens.AccentGold else CinematicTokens.TextSecondary,
                        ),
                        modifier = Modifier
                            .clickable {
                                recommendationPreferences.clearDismissedAnime()
                                resetConfirmed = true
                            }
                            .padding(vertical = 6.dp),
                    )
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
