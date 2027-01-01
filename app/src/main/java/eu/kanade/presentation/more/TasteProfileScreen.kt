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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import eu.kanade.presentation.more.stats.components.WrappedShareSheet
import eu.kanade.presentation.theme.LocalCinematicAppearance
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.stats.EraBucket
import eu.kanade.tachiyomi.ui.stats.StatsCalculator
import eu.kanade.tachiyomi.ui.stats.TasteCardRenderer
import eu.kanade.tachiyomi.ui.stats.YakusokuWrappedCalculator
import eu.kanade.tachiyomi.ui.stats.YakusokuWrappedData
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

object TasteProfileScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val appearance = LocalCinematicAppearance.current
        val colors = appearance.colors
        val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
        val recommendationPreferences = remember { Injekt.get<RecommendationPreferences>() }
        val feedback = remember { Injekt.get<FeedbackRepository>() }
        val fbState by feedback.state.collectAsState()

        val preferredLanguage by playerPreferences.preferredStreamLanguage().collectPrefAsState()
        val showReasons by recommendationPreferences.showPersonalizedReasons().collectPrefAsState()
        var resetConfirmed by remember { mutableStateOf(false) }
        var showWrappedSheet by remember { mutableStateOf(false) }

        val wrapped by produceState<YakusokuWrappedData?>(null, fbState.document.records.size) {
            value = runCatching { TasteCardRenderer.loadWrappedData() }.getOrNull()
        }
        val likedCount = remember(fbState.document.records) {
            fbState.document.records.values.count { it.reaction == Reaction.LIKE }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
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
                        tint = colors.textPrimary,
                    )
                }
                Text(
                    text = "Taste profile",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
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
                val currentWrapped = wrapped
                if (currentWrapped != null) {
                    Surface(
                        color = colors.elevatedSurface,
                        shape = appearance.shapes.card,
                        border = BorderStroke(1.dp, colors.divider),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "WRAPPED PERSONA",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = colors.accentText,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = currentWrapped.personaTitle,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                WrappedMiniStat(
                                    label = "Watch time",
                                    value = "${StatsCalculator.formatCount(currentWrapped.animeWatchMinutes.toInt())}m",
                                    subtext = YakusokuWrappedCalculator.formatMinutesSubtext(
                                        currentWrapped.animeWatchMinutes,
                                        currentWrapped.animeWatchMinutesEstimated,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                WrappedMiniStat(
                                    label = "Chapters read",
                                    value = StatsCalculator.formatCount(currentWrapped.chaptersRead),
                                    subtext = YakusokuWrappedCalculator.formatMinutesSubtext(
                                        currentWrapped.mangaReadMinutes,
                                        currentWrapped.mangaReadMinutesEstimated,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                WrappedMiniStat(
                                    label = "Peak rhythm",
                                    value = currentWrapped.peakWindowLabel,
                                    subtext = "${currentWrapped.animePercent}% anime · " +
                                        "${currentWrapped.mangaPercent}% manga",
                                    modifier = Modifier.weight(1f),
                                )
                                WrappedMiniStat(
                                    label = "Best streak",
                                    value = "${currentWrapped.longestStreakDays}d",
                                    subtext = if (currentWrapped.currentStreakDays > 0) {
                                        "Current ${currentWrapped.currentStreakDays}d"
                                    } else {
                                        "${currentWrapped.completionRatePercent}% completion"
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "User-defined preferences",
                        style = MaterialTheme.typography.headlineSmall.copy(color = colors.textPrimary),
                    )
                    Text(
                        text = "Preferred stream language",
                        style = MaterialTheme.typography.labelLarge.copy(color = colors.textSecondary),
                    )
                    Surface(
                        color = colors.surface,
                        shape = appearance.shapes.card,
                        border = BorderStroke(1.dp, colors.divider),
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
                                            .background(colors.divider),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(if (selected) colors.accent else Color.Transparent)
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
                                            color = if (selected) colors.onAccent else colors.textSecondary,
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
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Switch(
                            checked = showReasons,
                            onCheckedChange = { recommendationPreferences.showPersonalizedReasons().set(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onAccent,
                                checkedTrackColor = colors.accent,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.surface,
                            ),
                        )
                    }
                }

                HorizontalDivider(color = colors.divider)

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Era affinity",
                        style = MaterialTheme.typography.headlineSmall.copy(color = colors.textPrimary),
                    )
                    if (currentWrapped == null) {
                        Text(
                            text = "Analyzing release eras...",
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                        )
                    } else if (currentWrapped.eraAffinity.isEmpty) {
                        Text(
                            text = "Release era preferences appear as tracked or cached AniList dates are saved.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                        )
                    } else {
                        Text(
                            text = currentWrapped.eraAffinity.label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.accentText,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        EraBucket.entries.forEach { bucket ->
                            val share = currentWrapped.eraAffinity.shares[bucket] ?: 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = bucket.shortLabel,
                                        style = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                                    )
                                    Text(
                                        text = "${(share * 100f).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = colors.textSecondary,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(100))
                                        .background(colors.divider),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(share.coerceIn(0f, 1f))
                                            .background(
                                                if (bucket == currentWrapped.eraAffinity.dominantEra) {
                                                    colors.accent
                                                } else {
                                                    colors.accent.copy(alpha = 0.55f)
                                                },
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colors.divider)

                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = "Inferred from library and history",
                        style = MaterialTheme.typography.headlineSmall.copy(color = colors.textPrimary),
                    )
                    when {
                        currentWrapped == null -> {
                            Text(
                                text = "Analyzing local watch and reading signals...",
                                style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                            )
                        }
                        currentWrapped.topGenres.isEmpty() -> {
                            Text(
                                text = "Your top genre affinities will appear here as you save, watch, and read " +
                                    "titles.",
                                style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                            )
                        }
                        else -> {
                            currentWrapped.topGenres.forEach { (genre, fraction) ->
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = genre,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                color = colors.textPrimary,
                                            ),
                                        )
                                        Text(
                                            text = "${(fraction * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = colors.textSecondary,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(100))
                                            .background(colors.divider),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                                                .background(colors.accent),
                                        )
                                    }
                                }
                            }
                            if (currentWrapped.preferredFormats.isNotEmpty()) {
                                Text(
                                    text = "Preferred formats: ${currentWrapped.preferredFormats.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                            if (currentWrapped.topCreator != null) {
                                Text(
                                    text = "Top creator: ${currentWrapped.topCreator}",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                                )
                            }
                            Text(
                                text = "${currentWrapped.animeCompleted} anime completed, " +
                                    "${currentWrapped.mangaCompleted} manga completed, $likedCount liked",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textSecondary,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                    }
                }

                Button(
                    onClick = { showWrappedSheet = true },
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
                        text = "Share Taste Card",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "All insights stay on your device. Zero cloud sync, zero external analytics.",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                    )
                    Text(
                        text = if (resetConfirmed) "Dismissed signals reset" else "Reset dismissed signals",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (resetConfirmed) colors.accentText else colors.textSecondary,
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

        if (showWrappedSheet) {
            WrappedShareSheet(onDismiss = { showWrappedSheet = false })
        }
    }
}

@Composable
private fun WrappedMiniStat(
    label: String,
    value: String,
    subtext: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCinematicAppearance.current.colors
    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, colors.divider),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtext,
                style = MaterialTheme.typography.labelSmall.copy(color = colors.accentText),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
