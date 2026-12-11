/*
 * Copyright 2026 Yakusoku Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.kanade.presentation.more

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.StreamQuality
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
import tachiyomi.domain.tastefusion.model.CharacterPreference
import tachiyomi.domain.tastefusion.model.ConditionalPreference
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TemporalProfileSnapshot
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Personalization settings: explicit user preferences are edited here independently
 * from the inferred taste profile that TasteFusion derives from real behaviour.
 *
 * Every number shown for the inferred profile comes from [TasteFusionProfile]; nothing
 * is fabricated when evidence is missing (unknown is not neutral and not a dislike).
 */
object PersonalizationSettingsScreen : Screen {


    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        var page by rememberSaveable { mutableStateOf("overview") }
        BackHandler(page != "overview") { page = "overview" }
        val pageState = rememberSaveableStateHolder()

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
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { if (page == "overview") navigator.pop() else page = "overview" }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = CinematicTokens.TextPrimary,
                    )
                }
                Text(
                    text = when (page) {
                        "taste" -> "Your Anime Taste"
                        "playback" -> "Watching preferences"
                        "content" -> "Content preferences"
                        "discovery" -> "Discovery"
                        "advanced" -> "Advanced and privacy"
                        else -> "Personalization"
                    },
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = CinematicTokens.TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            HorizontalDivider(color = CinematicTokens.Divider)

            pageState.SaveableStateProvider(page) {
                if (page == "taste") {
                    InferredTasteTab()
                } else {
                    ExplicitPreferencesTab(page = page, onNavigate = { page = it })
                }
            }
        }
    }
}

@Composable
private fun PersonalizationLink(title: String, description: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = CinematicTokens.TextPrimary)
        Text(description, style = MaterialTheme.typography.bodySmall, color = CinematicTokens.TextSecondary)
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

// ============================================================================
// Tab 1: Explicit preferences
// ============================================================================

@Composable
private fun ExplicitPreferencesTab(page: String, onNavigate: (String) -> Unit) {
    val navigator = LocalNavigator.currentOrThrow
    val scope = rememberCoroutineScope()
    val pipeline = remember { Injekt.get<TasteFusionPipeline>() }
    val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
    val audioPreferences = remember { Injekt.get<AudioPreferences>() }
    val subtitlePreferences = remember { Injekt.get<SubtitlePreferences>() }
    val recommendationPreferences = remember { Injekt.get<RecommendationPreferences>() }

    val profileFlow = remember(pipeline) { pipeline.subscribeProfile() }
    val profile by profileFlow.collectAsState(initial = null)
    val explicit = profile?.explicitPreferences

    var query by rememberSaveable { mutableStateOf("") }
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var expandedDimensions by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var confirmClearExplicit by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val streamLanguage by playerPreferences.preferredStreamLanguage().collectPrefAsState()
    val streamQuality by playerPreferences.preferredStreamQuality().collectPrefAsState()
    val showStreamSelector by playerPreferences.showStreamSelector().collectPrefAsState()
    val rememberStreamSelection by playerPreferences.rememberStreamSelection().collectPrefAsState()
    val showReasons by recommendationPreferences.showPersonalizedReasons().collectPrefAsState()
    val unknownLanguagePolicy by recommendationPreferences.unknownLanguagePolicy().collectPrefAsState()
    val diversityLambda by recommendationPreferences.diversityLambda().collectPrefAsState()
    val dismissedCount by recommendationPreferences.dismissedAnimeIds().collectPrefAsState()
    val engineMode by recommendationPreferences.tasteRankEngineMode().collectPrefAsState()

    val allFeatures = remember { ContentTaxonomyRegistry.allFeatures() }
    val filteredByDimension = remember(query, allFeatures) {
        val q = query.trim().lowercase(Locale.ROOT)
        allFeatures
            .filter { feature ->
                q.isEmpty() ||
                    feature.displayName.lowercase(Locale.ROOT).contains(q) ||
                    feature.id.contains(q) ||
                    feature.synonyms.any { it.lowercase(Locale.ROOT).contains(q) }
            }
            .groupBy { it.dimension }
            .toSortedMap(compareBy { dimensionOrder(it) })
    }
    val selectedFeatures = remember(explicit) {
        allFeatures.filter { explicit?.polarityForFeature(it.id) != null }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        if (page == "overview") {
            item(key = "taste_summary") {
                val interests = profile?.featurePreferences?.values.orEmpty()
                    .filter { it.longTermAffinity > 0f &&
                        (it.status == PreferenceStatus.WEAK_POSITIVE || it.status == PreferenceStatus.STRONG_POSITIVE) &&
                        it.confidenceCategory != ConfidenceCategory.INSUFFICIENT &&
                        !it.isSpoilerSensitive && !it.explanation.containsSpoilers }
                    .sortedByDescending { it.longTermAffinity }.take(3)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp)
                        .clip(CinematicTokens.ShapeSmall).background(CinematicTokens.Surface)
                        .clickable { onNavigate("taste") }.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("Your Anime Taste", style = MaterialTheme.typography.titleLarge, color = CinematicTokens.TextPrimary)
                    Text(
                        if (interests.isEmpty()) "Your taste profile will grow as you watch and share preferences."
                        else interests.joinToString(" · ") { it.displayName },
                        style = MaterialTheme.typography.bodyMedium, color = CinematicTokens.TextSecondary,
                    )
                    Text("Explore your taste", color = CinematicTokens.AccentGoldText)
                }
            }
        }
        if (page == "overview" || page == "playback") {
            // ---------------- Playback ----------------
            item(key = "playback_header") {
                SectionHeader(
                    title = "Watching preferences",
                    subtitle = "Used by the stream selector and player. Language preferences never " +
                        "exclude titles whose language is unknown.",
                )
            }
            item(key = "playback_language") {
                SettingLabel("Preferred stream language")
                SegmentedChoice(
                    options = listOf(
                        StreamLanguage.EnglishDub to "Dub",
                        StreamLanguage.JapaneseSub to "Sub",
                        StreamLanguage.OtherLanguage to "Other",
                    ),
                    selected = streamLanguage,
                    onSelect = { playerPreferences.preferredStreamLanguage().set(it) },
                )
            }
            item(key = "playback_quality") {
                SettingLabel("Preferred resolution")
                SegmentedChoice(
                    options = listOf(
                        StreamQuality.P1080 to "1080p",
                        StreamQuality.P720 to "720p",
                        StreamQuality.P480 to "480p",
                        StreamQuality.Any to "Auto",
                    ),
                    selected = streamQuality,
                    onSelect = { playerPreferences.preferredStreamQuality().set(it) },
                )
            }
            if (page == "playback") {
                item(key = "playback_switches") {
                    Column {
                        SettingSwitch(
                            title = "Show stream selector",
                            subtitle = "Pick a stream manually before playback starts.",
                            checked = showStreamSelector,
                            onCheckedChange = { playerPreferences.showStreamSelector().set(it) },
                        )
                        SettingSwitch(
                            title = "Remember stream selection",
                            subtitle = "Keeps the stream you chose for a specific episode.",
                            checked = rememberStreamSelection,
                            onCheckedChange = { playerPreferences.rememberStreamSelection().set(it) },
                        )
                    }
                }
                item(key = "playback_lang_csv") {
                    Column {
                        PreferenceTextField(
                            title = "Preferred audio languages",
                            subtitle = "Comma-separated language tags, in priority order.",
                            preference = audioPreferences.preferredAudioLanguages(),
                            placeholder = "e.g. jpn, eng",
                        )
                        PreferenceTextField(
                            title = "Preferred subtitle languages",
                            subtitle = "Comma-separated language tags, in priority order.",
                            preference = subtitlePreferences.preferredSubLanguages(),
                            placeholder = "e.g. eng, spa",
                        )
                    }
                }
                item(key = "playback_taste_language") {
                    val current = profile?.explicitPreferences?.playbackLanguageOverride
                    SettingLabel("Taste model language bias")
                    Text(
                        text = "Optional explicit SUB/DUB signal for the taste profile. Leave on " +
                            "\"No preference\" to let observed playback decide.",
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    SegmentedChoice(
                        options = listOf(
                            PlaybackLanguagePreference.SUB to "Sub",
                            PlaybackLanguagePreference.DUB to "Dub",
                            PlaybackLanguagePreference.NO_PREFERENCE to "None",
                        ),
                        selected = current ?: PlaybackLanguagePreference.NO_PREFERENCE,
                        onSelect = { mode ->
                            scope.launch {
                                pipeline.setPlaybackLanguagePreference(
                                    mode.takeUnless { it == PlaybackLanguagePreference.NO_PREFERENCE },
                                )
                            }
                        },
                    )
                }

            }
            if (page == "overview") {
                item("links") {
                    PersonalizationLink("More watching preferences", "Audio, subtitles and stream selection") { onNavigate("playback") }
                    val likes = selectedFeatures.filter {
                        explicit?.polarityForFeature(it.id) == ExplicitPreferencePolarity.PREFERRED && !it.isSpoilerSensitive
                    }.take(3)
                    val summary = if (likes.isEmpty()) "Likes, dislikes and exclusions" else "Liked: ${likes.joinToString(", ") { it.displayName }}"
                    PersonalizationLink("Content preferences", "$summary · ${selectedFeatures.size} selected") { onNavigate("content") }
                    PersonalizationLink("Discovery and recommendations", "Language, variety and dismissed titles") { onNavigate("discovery") }
                    PersonalizationLink("Advanced settings and privacy", "Recording, engine and profile controls") { onNavigate("advanced") }
                }
            }
        }
        if (page == "discovery") {
            // ---------------- Discovery ----------------
            item(key = "discovery_header") {
                SectionHeader(
                    title = "Discovery",
                    subtitle = "Controls that genuinely change how TasteRank orders recommendations.",
                )
            }
            item(key = "discovery_controls") {
                Column {
                    SettingSwitch(
                        title = "Show personalized reasons",
                        subtitle = "Explains why a title was recommended on Home.",
                        checked = showReasons,
                        onCheckedChange = { recommendationPreferences.showPersonalizedReasons().set(it) },
                    )
                    SettingLabel("Unknown language handling")
                    Text(
                        text = "Titles with an unrecognised language are always kept when allowed; " +
                            "a soft preference never silently drops them.",
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    SegmentedChoice(
                        options = listOf(
                            UnknownLanguagePolicy.ALLOW_WITH_NEUTRAL_SCORE to "Keep",
                            UnknownLanguagePolicy.ALLOW_UNKNOWN_EXCLUDE_CONFIRMED_MISMATCH to "Smart",
                            UnknownLanguagePolicy.REQUIRE_CONFIRMED_MATCH to "Strict",
                        ),
                        selected = unknownLanguagePolicy,
                        onSelect = { recommendationPreferences.unknownLanguagePolicy().set(it) },
                    )
                    SettingLabel("Result variety")
                    Text(
                        text = "How much TasteRank spreads results across different titles " +
                            "(${(diversityLambda * 100).roundToInt()}% diversity weight).",
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    Slider(
                        value = diversityLambda,
                        onValueChange = { recommendationPreferences.diversityLambda().set(it) },
                        valueRange = RecommendationPreferences.MIN_DIVERSITY_LAMBDA..RecommendationPreferences.MAX_DIVERSITY_LAMBDA,
                        colors = SliderDefaults.colors(
                            thumbColor = CinematicTokens.AccentGold,
                            activeTrackColor = CinematicTokens.AccentGold,
                            inactiveTrackColor = CinematicTokens.Divider,
                        ),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${dismissedCount.size} dismissed title(s)",
                            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                        )
                        TextButton(
                            enabled = dismissedCount.isNotEmpty(),
                            onClick = { recommendationPreferences.clearDismissedAnime() },
                        ) {
                            Text(
                                text = "Restore all",
                                color = if (dismissedCount.isNotEmpty()) {
                                    CinematicTokens.AccentGoldText
                                } else {
                                    CinematicTokens.TextSecondary
                                },
                            )
                        }
                    }
                }
            }

        }
        if (page == "content") {
            // ---------------- Content preferences ----------------
            item(key = "content_header") {
                SectionHeader(
                    title = "Content preferences",
                    subtitle = "Like boosts a trait, Dislike down-ranks it, Exclude removes it " +
                        "entirely. Unmarked traits stay unknown, never disliked.",
                )
            }
            item(key = "content_search") {
                SearchField(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = "Search genres, themes, characters...",
                )
            }
            item(key = "content_selected_toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Show selected only (${selectedFeatures.size})",
                        style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                    )
                    Switch(
                        checked = selectedOnly,
                        onCheckedChange = { selectedOnly = it },
                        colors = cinematicSwitchColors(),
                    )
                }
            }

            if (selectedOnly) {
                if (selectedFeatures.isEmpty()) {
                    item(key = "selected_empty") {
                        InlineEmptyState("No explicit preferences yet. Mark traits below to see them here.")
                    }
                } else {
                    items(selectedFeatures, key = { "sel-${it.id}" }) { feature ->
                        FeaturePreferenceRow(
                            feature = feature,
                            polarity = explicit?.polarityForFeature(feature.id),
                            onPolarity = { p -> scope.launch { pipeline.setExplicitFeaturePolarity(feature.id, p) } },
                        )
                    }
                }
            } else if (filteredByDimension.isEmpty()) {
                item(key = "search_empty") {
                    InlineEmptyState("No traits match \"$query\".")
                }
            } else {
                filteredByDimension.forEach { (dimension, features) ->
                    val expanded = query.isNotBlank() || dimension.name in expandedDimensions
                    item(key = "dim-${dimension.name}") {
                        DimensionHeader(
                            dimension = dimension,
                            count = features.size,
                            expanded = expanded,
                            onToggle = {
                                expandedDimensions = if (expanded) {
                                    expandedDimensions - dimension.name
                                } else {
                                    expandedDimensions + dimension.name
                                }
                            },
                        )
                    }
                    if (expanded) {
                        items(features, key = { "feat-${it.id}" }) { feature ->
                            FeaturePreferenceRow(
                                feature = feature,
                                polarity = explicit?.polarityForFeature(feature.id),
                                onPolarity = { p -> scope.launch { pipeline.setExplicitFeaturePolarity(feature.id, p) } },
                            )
                        }
                    }
                }
            }

        }
        if (page == "advanced") {
            item("privacy_links") {
                SectionHeader("Your data", "Review and manage saved data.")
                PersonalizationLink("Watch history", "Export or delete recorded viewing") { navigator.push(WatchHistoryScreen) }
                PersonalizationLink("Data settings", "Manage stored application data") { navigator.push(SettingsDataScreen) }
            }
            // ---------------- Recommendation engine ----------------
            item(key = "engine_header") {
                SectionHeader(
                    title = "Recommendation engine",
                    subtitle = "Behavioural recording and which ranking engine produces Home and " +
                        "Discovery results.",
                )
            }
            item(key = "engine_controls") {
                Column {
                    SettingLabel("Active engine")
                    Text(
                        text = engineModeLabel(engineMode),
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = CinematicTokens.AccentGoldText,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    Text(
                        text = "The statistical engine is the default. The learned engine stays " +
                            "disabled until at least 120 genuine labels (500 for the MLP).",
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    SegmentedChoice(
                        options = listOf(
                            TasteRankEngineMode.TASTERANK_STATISTICAL to "Statistical",
                            TasteRankEngineMode.ORIGINAL_LEGACY to "Legacy",
                            TasteRankEngineMode.SHADOW_EVALUATION to "Shadow",
                        ),
                        selected = engineMode,
                        onSelect = { recommendationPreferences.tasteRankEngineMode().set(it) },
                    )
                    if (engineMode == TasteRankEngineMode.TASTERANK_LEARNED) {
                        Text(
                            text = "Learned ranking selected, but it is not available yet. Falling back to statistical.",
                            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.Error),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    val ytiePreferences = remember { Injekt.get<eu.kanade.tachiyomi.data.ytie.YtiePreferences>() }
                    val recording by ytiePreferences.enabled().collectPrefAsState()
                    SettingSwitch(
                        title = "Record behavioural events",
                        subtitle = "Controls recording of playback, search and preference signals.",
                        checked = recording,
                        onCheckedChange = { ytiePreferences.enabled().set(it) },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = "Reset inferred profile",
                            style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.AccentGoldText),
                            modifier = Modifier
                                .clickable { confirmReset = true }
                                .padding(vertical = 8.dp),
                        )
                        Text(
                            text = "Clear explicit preferences",
                            style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.TextSecondary),
                            modifier = Modifier
                                .clickable { confirmClearExplicit = true }
                                .padding(vertical = 8.dp),
                        )
                    }
                    Text(
                        text = "Resetting the profile never deletes your watch history.",
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset inferred profile?") },
            text = { Text("Clears learned preferences. Explicit preferences and watch history are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { pipeline.resetInferredProfile() }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
            containerColor = CinematicTokens.Surface,
        )
    }

    if (confirmClearExplicit) {
        AlertDialog(
            onDismissRequest = { confirmClearExplicit = false },
            title = { Text("Clear explicit preferences?") },
            text = { Text("Removes every like, dislike, exclusion and language override you set. Watch history is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearExplicit = false
                    scope.launch { pipeline.clearExplicitPreferences() }
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearExplicit = false }) { Text("Cancel") }
            },
            containerColor = CinematicTokens.Surface,
        )
    }
}

// ============================================================================
// Tab 2: Inferred profile
// ============================================================================

@Composable
private fun InferredTasteTab() {
    val scope = rememberCoroutineScope()
    val pipeline = remember { Injekt.get<TasteFusionPipeline>() }
    val profileFlow = remember(pipeline) {
        pipeline.subscribeProfile().map { it to pipeline.globalRejectedFeatureIds() }
    }
    val state by profileFlow.collectAsState(initial = null)
    val profile = state?.first
    var confirmReset by remember { mutableStateOf(false) }
    var resetFeatureId by rememberSaveable { mutableStateOf<String?>(null) }

    when {
        state == null -> LoadingState()
        profile == null || (profile.isColdStart && profile.featurePreferences.isEmpty()) -> {
            InferredEmptyState(onReset = { confirmReset = true })
        }
        else -> InferredProfileContent(
            profile = profile,
            globalRejections = state?.second.orEmpty(),
            onConfirm = { scope.launch { pipeline.confirmInferredFeature(it) } },
            onReject = { scope.launch { pipeline.rejectInferredFeature(it) } },
            onLike = { scope.launch { pipeline.setExplicitFeaturePolarity(it, ExplicitPreferencePolarity.PREFERRED) } },
            onDislike = { scope.launch { pipeline.setExplicitFeaturePolarity(it, ExplicitPreferencePolarity.DISLIKED) } },
            onClearCorrection = { scope.launch { pipeline.clearInferredFeatureCorrection(it) } },
            onResetFeature = { resetFeatureId = it },
            onReset = { confirmReset = true },
        )
    }

    resetFeatureId?.let { featureId ->
        AlertDialog(
            onDismissRequest = { resetFeatureId = null },
            title = { Text("Reset feature choices?") },
            text = { Text("Clears your explicit preference and global inference correction for this feature. Feedback for individual anime is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    resetFeatureId = null
                    scope.launch { pipeline.resetFeatureChoices(featureId) }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { resetFeatureId = null }) { Text("Cancel") } },
            containerColor = CinematicTokens.Surface,
        )
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset inferred profile?") },
            text = { Text("Clears everything learned from behaviour. Explicit preferences and watch history are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { pipeline.resetInferredProfile() }
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            },
            containerColor = CinematicTokens.Surface,
        )
    }
}

@Composable
private fun InferredProfileContent(
    profile: TasteFusionProfile,
    globalRejections: Set<String>,
    onConfirm: (String) -> Unit,
    onReject: (String) -> Unit,
    onLike: (String) -> Unit,
    onDislike: (String) -> Unit,
    onClearCorrection: (String) -> Unit,
    onResetFeature: (String) -> Unit,
    onReset: () -> Unit,
) {
    val registry = ContentTaxonomyRegistry
    val features = profile.featurePreferences.values
    var showAll by rememberSaveable { mutableStateOf(false) }
    var expandedCategories by rememberSaveable { mutableStateOf(emptyList<String>()) }

    val strongest = remember(features) {
        features
            .filter { it.affinity > 0f && it.status != PreferenceStatus.UNKNOWN }
            .sortedByDescending { it.longTermAffinity }
            .take(8)
    }
    val recentShifts = remember(features) {
        features
            .filter { it.confidenceCategory != ConfidenceCategory.INSUFFICIENT }
            .sortedByDescending { abs(it.recentAffinity - it.longTermAffinity) }
            .take(5)
    }
    val negatives = remember(features) {
        features
            .filter {
                it.affinity < -0.05f ||
                    it.status == PreferenceStatus.WEAK_NEGATIVE ||
                    it.status == PreferenceStatus.STRONG_NEGATIVE
            }
            .sortedBy { it.affinity }
            .take(8)
    }
    val conflicted = remember(features) {
        features.filter { it.status == PreferenceStatus.CONFLICTED }.sortedByDescending { it.contradictionLevel }.take(6)
    }
    val uncertain = remember(features) {
        features
            .filter {
                it.status != PreferenceStatus.UNKNOWN &&
                    (it.confidenceCategory == ConfidenceCategory.LOW ||
                        it.confidenceCategory == ConfidenceCategory.INSUFFICIENT)
            }
            .sortedByDescending { it.latestObservedUtcMs }
            .take(6)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "profile_stats") { ProfileStatsCard(profile) }

        if (strongest.isNotEmpty()) {
            item(key = "hdr_strong") { SectionHeader("What you seem to like", "Ranked by long-term affinity.") }
            items(strongest, key = { "strong-${it.featureId}" }) { pref ->
                InferredPreferenceRow(pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature)
            }
        }
        item("all_inferred") {
            PersonalizationLink(
                "All inferred characteristics",
                if (showAll) "Hide categories" else "Browse all ${features.size} recorded characteristics by category",
            ) { showAll = !showAll }
        }
        if (showAll) {
            val grouped = features.groupBy { registry.getById(it.featureId)?.dimension }
            (TaxonomyDimension.entries.map { it as TaxonomyDimension? } + listOf(null)).forEach { dimension ->
                val entries = grouped[dimension].orEmpty().sortedByDescending { abs(it.affinity) }
                if (entries.isNotEmpty()) {
                    val category = dimension?.name ?: "OTHER"
                    val expanded = category in expandedCategories
                    item("category-$category") {
                        PersonalizationLink(dimension?.display() ?: "Other characteristics", "${entries.size} characteristics · ${if (expanded) "Hide" else "Show"}") {
                            expandedCategories = if (expanded) expandedCategories - category else expandedCategories + category
                        }
                    }
                    if (expanded) {
                        items(entries, key = { "all-${it.featureId}" }) { pref ->
                            InferredPreferenceRow(pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature)
                        }
                    }
                }
            }
        }
        if (recentShifts.isNotEmpty()) {
            item(key = "hdr_recent") { SectionHeader("Recent shifts", "Where your recent viewing differs most from the long term.") }
            items(recentShifts, key = { "recent-${it.featureId}" }) { pref ->
                InferredPreferenceRow(pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature)
            }
        }
        if (negatives.isNotEmpty()) {
            item(key = "hdr_neg") { SectionHeader("What you seem to avoid", "Negative affinity, never assumed from absence of data.") }
            items(negatives, key = { "neg-${it.featureId}" }) { pref ->
                InferredPreferenceRow(pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature)
            }
        }
        if (conflicted.isNotEmpty()) {
            item(key = "hdr_conflict") { SectionHeader("Conflicted", "Evidence pulls in both directions.") }
            items(conflicted, key = { "conf-${it.featureId}" }) { pref ->
                InferredPreferenceRow(pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature)
            }
        }
        if (uncertain.isNotEmpty()) {
            item(key = "hdr_uncertain") { SectionHeader("Uncertain", "Too little independent evidence to trust yet.") }
            items(uncertain, key = { "unc-${it.featureId}" }) { pref ->
                InferredPreferenceRow(pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature)
            }
        }

        val conditionals = profile.conditionalPreferences.values.toList()
        if (conditionals.isNotEmpty()) {
            item(key = "hdr_cond") {
                SectionHeader(
                    "Patterns that depend on context",
                    "Co-occurrence in your history. These describe correlation, not cause.",
                )
            }
            items(conditionals, key = { "cond-${it.conditionId}" }) { cond -> ConditionalRow(cond, registry) }
        }

        val characters = profile.characterPreferences.values.toList()
        if (characters.isNotEmpty()) {
            item(key = "hdr_char") { SectionHeader("Characters", "Character-level affinity from real observations.") }
            items(characters, key = { "char-${it.characterId}" }) { c -> CharacterRow(c) }
        }

        item(key = "hdr_playback") { SectionHeader("Playback preferences", "Learned from how you watch.") }
        item(key = "playback_prefs") { PlaybackPreferencesCard(profile) }

        item(key = "hdr_evolution") { SectionHeader("Profile evolution", "Bounded snapshots captured as the profile changes.") }
        if (profile.historicalSnapshots.isEmpty()) {
            item(key = "evolution_empty") {
                InlineEmptyState("Not enough history yet. Snapshots appear once your profile changes across sessions.")
            }
        } else {
            items(profile.historicalSnapshots.reversed(), key = { "snap-${it.snapshotId}" }) { snapshot ->
                EvolutionRow(snapshot, registry)
            }
        }

        item(key = "profile_actions") {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                HorizontalDivider(color = CinematicTokens.Divider)
                Text(
                    text = "Reset inferred profile",
                    style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.AccentGoldText),
                    modifier = Modifier
                        .clickable(onClick = onReset)
                        .padding(vertical = 12.dp),
                )
                Text(
                    text = "Explicit preferences and watch history are not deleted.",
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
    }
}

@Composable
private fun ProfileStatsCard(profile: TasteFusionProfile) {
    val stats = profile.stats
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (profile.isColdStart) {
                "Starting from your library"
            } else {
                "Learned from ${stats.supportingAnimeCount} anime"
            },
            style = MaterialTheme.typography.titleMedium.copy(color = CinematicTokens.TextPrimary, fontWeight = FontWeight.SemiBold),
        )
        Text(
            text = "${stats.totalActiveEvidenceCount} active observations · " +
                "${stats.positiveFeatureCount} positive · ${stats.negativeFeatureCount} negative · " +
                "${stats.conflictedFeatureCount} conflicted · ${stats.unknownFeatureCount} unknown",
            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
        )
        if (profile.coldStartLegacyUsed) {
            Text(
                text = "Includes library and legacy signals until enough playback is recorded.",
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
            )
        }
    }
}

@Composable
private fun InferredPreferenceRow(
    pref: FeaturePreference,
    profile: TasteFusionProfile,
    registry: ContentTaxonomyRegistry,
    globallyRejected: Boolean,
    onConfirm: (String) -> Unit,
    onReject: (String) -> Unit,
    onLike: (String) -> Unit,
    onDislike: (String) -> Unit,
    onClearCorrection: (String) -> Unit,
    onResetFeature: (String) -> Unit,
) {
    var expanded by rememberSaveable(pref.featureId) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(pref.featureId) { mutableStateOf(false) }
    var evidenceExpanded by rememberSaveable(pref.featureId) { mutableStateOf(false) }
    val feature = registry.getById(pref.featureId)
    val explicit = profile.explicitPreferences
    val confirmed = pref.featureId in explicit.confirmedInferredFeatureIds
    val rejected = explicit.rejectedInferredFeatures.containsKey(pref.featureId)
    val explicitPolarity = explicit.polarityForFeature(pref.featureId)
    val spoilerHidden = (pref.isSpoilerSensitive || pref.explanation.containsSpoilers) && !spoilerRevealed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clickable { expanded = !expanded }
            .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (spoilerHidden) "Spoiler-sensitive preference" else pref.displayName,
                    style = MaterialTheme.typography.bodyLarge.copy(color = CinematicTokens.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${statusLabel(pref.status)} · ${pref.confidenceCategory.display()} confidence · " +
                        "${pref.distinctAnimeCount} anime",
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (confirmed || rejected || explicitPolarity != null) {
                Text(
                    text = when {
                        rejected -> "Rejected"
                        confirmed -> "Confirmed"
                        explicitPolarity == ExplicitPreferencePolarity.PREFERRED -> "Liked"
                        explicitPolarity == ExplicitPreferencePolarity.DISLIKED -> "Disliked"
                        explicitPolarity == ExplicitPreferencePolarity.HARD_EXCLUDED -> "Excluded"
                        else -> ""
                    },
                    style = MaterialTheme.typography.labelSmall.copy(color = CinematicTokens.AccentGoldText),
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            AffinityBar(pref.affinity)
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = CinematicTokens.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        if (expanded) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (spoilerHidden) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CinematicTokens.ShapeSmall)
                            .background(CinematicTokens.Surface)
                            .clickable { spoilerRevealed = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Contains spoilers. Tap to reveal.",
                            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Reveal",
                            style = MaterialTheme.typography.labelMedium.copy(color = CinematicTokens.AccentGoldText),
                        )
                    }
                } else {
                    Text(
                        text = pref.explanation.summary,
                        style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                    )
                }

                Text("Your preference", style = MaterialTheme.typography.titleSmall, color = CinematicTokens.TextPrimary)
                EvidenceGrid(
                    rows = listOf(
                        "Affinity" to signed(pref.affinity),
                        "Long-term" to signed(pref.longTermAffinity),
                        "Recent" to signed(pref.recentAffinity),
                        "Confidence" to pref.confidenceCategory.display(),
                    ),
                )
                TextButton(onClick = { evidenceExpanded = !evidenceExpanded }) {
                    Text(if (evidenceExpanded) "Hide evidence details" else "Evidence details", color = CinematicTokens.AccentGoldText)
                }
                if (evidenceExpanded) {
                    EvidenceGrid(
                        rows = listOf(
                            "Confidence score" to percent(pref.confidence),
                            "Positive evidence" to decimal(pref.positiveEvidenceMass),
                            "Negative evidence" to decimal(pref.negativeEvidenceMass),
                            "Independent evidence" to decimal(pref.effectiveIndependentEvidenceCount),
                            "Distinct anime" to pref.distinctAnimeCount.toString(),
                            "Episodes / scenes" to pref.distinctEpisodeOrSceneCount.toString(),
                            "Contradiction" to percent(pref.contradictionLevel),
                            "Source" to pref.originKind.name.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase),
                            "Last observation" to formatTimestamp(pref.latestObservedUtcMs),
                        ),
                    )
                }

                if (!spoilerHidden && pref.explanation.distinctSupportingAnime.isNotEmpty()) {
                    LabeledLine("Supporting anime", pref.explanation.distinctSupportingAnime.joinToString(", "))
                }
                if (!spoilerHidden && pref.explanation.contradictoryObservations.isNotEmpty()) {
                    LabeledLine("Contradictions", pref.explanation.contradictoryObservations.take(3).joinToString("; "))
                }
                if (!spoilerHidden && pref.explanation.limitations.isNotEmpty()) {
                    LabeledLine("Limits", pref.explanation.limitations.joinToString("; "))
                }
                if (feature == null) {
                    LabeledLine("Metadata", "No taxonomy metadata for this trait.")
                }

                Row(modifier = Modifier.padding(top = 6.dp)) {
                    CorrectionAction("Confirm", enabled = !confirmed) { onConfirm(pref.featureId) }
                    CorrectionAction("Reject", enabled = !globallyRejected) { onReject(pref.featureId) }
                }
                Row {
                    CorrectionAction("Like", enabled = explicitPolarity != ExplicitPreferencePolarity.PREFERRED) {
                        onLike(pref.featureId)
                    }
                    CorrectionAction("Dislike", enabled = explicitPolarity != ExplicitPreferencePolarity.DISLIKED) {
                        onDislike(pref.featureId)
                    }
                }
                if (confirmed || globallyRejected) {
                    CorrectionAction("Clear inference correction", enabled = true) { onClearCorrection(pref.featureId) }
                }
                if (explicitPolarity != null && (confirmed || globallyRejected)) {
                    CorrectionAction("Reset feature choices", enabled = true) { onResetFeature(pref.featureId) }
                }
            }
        }
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun ConditionalRow(cond: ConditionalPreference, registry: ContentTaxonomyRegistry) {
    var expanded by remember(cond.conditionId) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(cond.conditionId) { mutableStateOf(false) }
    val spoilerHidden = (cond.explanation.containsSpoilers || cond.featureIds.any { registry.getById(it)?.isSpoilerSensitive == true }) && !spoilerRevealed
    val strong = cond.confidenceCategory == ConfidenceCategory.MODERATE ||
        cond.confidenceCategory == ConfidenceCategory.HIGH
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (spoilerHidden) "Spoiler-sensitive pattern" else cond.displayName,
                    style = MaterialTheme.typography.bodyLarge.copy(color = CinematicTokens.TextPrimary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = (if (strong) "Supported pattern" else "Candidate hypothesis") +
                        " · ${percent(cond.confidence)} confidence · ${cond.distinctAnimeCount} anime",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (strong) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                    ),
                )
            }
            AffinityBar(cond.affinity)
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = CinematicTokens.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded && spoilerHidden) {
            TextButton(onClick = { spoilerRevealed = true }) { Text("Reveal spoiler-sensitive pattern") }
        } else if (expanded) {
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LabeledLine(
                    "Constituents",
                    cond.featureIds.map { registry.getById(it)?.displayName ?: it }.joinToString(" + "),
                )
                EvidenceGrid(
                    rows = listOf(
                        "Affinity" to signed(cond.affinity),
                        "Interaction lift" to decimal(cond.interactionLift),
                        "Confidence" to "${cond.confidenceCategory.display()} (${percent(cond.confidence)})",
                        "Independent anime" to cond.distinctAnimeCount.toString(),
                        "Independent evidence" to decimal(cond.effectiveIndependentEvidenceCount),
                        "Contradiction" to percent(cond.contradictionLevel),
                        "Last observation" to formatTimestamp(cond.latestObservedUtcMs),
                    ),
                )
                if (cond.explanation.limitations.isNotEmpty()) {
                    LabeledLine("Limits", cond.explanation.limitations.joinToString("; "))
                }
                LabeledLine("Note", "Observed together in your history; this is not proof that one causes the other.")
            }
        }
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun CharacterRow(char: CharacterPreference) {
    var expanded by remember(char.characterId) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(char.characterId) { mutableStateOf(false) }
    val spoilerHidden = char.explanation.containsSpoilers && !spoilerRevealed
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (spoilerHidden) "Spoiler-sensitive character" else char.characterName,
                    style = MaterialTheme.typography.bodyLarge.copy(color = CinematicTokens.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${char.role.name.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)} · " +
                        "${char.confidenceCategory.display()} confidence",
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                )
            }
            AffinityBar(char.affinity)
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = CinematicTokens.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (expanded && spoilerHidden) {
            TextButton(onClick = { spoilerRevealed = true }) { Text("Reveal spoiler-sensitive character") }
        } else if (expanded) {
            Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (char.archetypes.isNotEmpty()) {
                    LabeledLine("Archetypes", char.archetypes.joinToString(", "))
                }
                EvidenceGrid(
                    rows = listOf(
                        "Affinity" to signed(char.affinity),
                        "Confidence" to "${char.confidenceCategory.display()} (${percent(char.confidence)})",
                        "Positive evidence" to decimal(char.positiveEvidenceMass),
                        "Negative evidence" to decimal(char.negativeEvidenceMass),
                        "Contradiction" to percent(char.contradictionLevel),
                        "Last observation" to formatTimestamp(char.latestObservedUtcMs),
                    ),
                )
                Text(
                    text = char.explanation.summary,
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun PlaybackPreferencesCard(profile: TasteFusionProfile) {
    val p = profile.playbackPreferences
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        EvidenceGrid(
            rows = listOf(
                "Explicit mode" to (p.explicitLanguageMode?.name?.lowercase(Locale.ROOT) ?: "none"),
                "Inferred mode" to p.inferredLanguageMode.name.lowercase(Locale.ROOT),
                "Language confidence" to percent(p.languageConfidence),
                "Samples" to p.sampleCount.toString(),
                "Preferred audio" to p.preferredAudioLanguages.ifEmpty { listOf("unknown") }.joinToString(", "),
                "Preferred subtitles" to p.preferredSubtitleLanguages.ifEmpty { listOf("unknown") }.joinToString(", "),
                "Quality" to (p.preferredQuality ?: "unknown"),
            ),
        )
        if (p.strictExcludedAudioLanguages.isNotEmpty() || p.strictExcludedSubtitleLanguages.isNotEmpty()) {
            LabeledLine(
                "Excluded",
                (p.strictExcludedAudioLanguages + p.strictExcludedSubtitleLanguages).joinToString(", "),
            )
        }
        if (p.sampleCount == 0) {
            Text(
                text = "No playback observations yet. Unknown stays unknown.",
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun EvolutionRow(snapshot: TemporalProfileSnapshot, registry: ContentTaxonomyRegistry) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            text = formatTimestamp(snapshot.capturedAtUtcMs),
            style = MaterialTheme.typography.labelMedium.copy(color = CinematicTokens.TextSecondary),
        )
        if (snapshot.topLongTermFeatureIds.isNotEmpty()) {
            Text(
                text = "Long-term: " + snapshot.topLongTermFeatureIds
                    .take(5)
                    .joinToString(", ") { registry.getById(it)?.displayName ?: it },
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextPrimary),
            )
        }
        if (snapshot.topRecentFeatureIds.isNotEmpty()) {
            Text(
                text = "Recent: " + snapshot.topRecentFeatureIds
                    .take(5)
                    .joinToString(", ") { registry.getById(it)?.displayName ?: it },
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
            )
        }
        Text(
            text = "${snapshot.activeAnimeCount} anime · ${snapshot.activeEvidenceCount} evidence",
            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
        )
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun InferredEmptyState(onReset: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.Tune,
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = "Nothing inferred yet",
            style = MaterialTheme.typography.titleMedium.copy(color = CinematicTokens.TextPrimary),
            modifier = Modifier.padding(top = 12.dp),
        )
        Text(
            text = "Watch a few episodes and your taste profile will build here from real observations. " +
                "Unknown traits stay unknown, never disliked.",
            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            text = "Reset inferred profile",
            style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.AccentGoldText),
            modifier = Modifier
                .clickable(onClick = onReset)
                .padding(top = 16.dp, bottom = 8.dp),
        )
    }
}

@Composable
private fun LoadingState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "Loading your profile...",
            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
        )
    }
}

// ============================================================================
// Shared building blocks
// ============================================================================

@Composable
private fun SectionHeader(title: String, subtitle: String? = null) {
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                color = CinematicTokens.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(color = CinematicTokens.TextSecondary),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
    )
}

@Composable
private fun <T> SegmentedChoice(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        color = CinematicTokens.Surface,
        shape = CinematicTokens.ShapeCard,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { idx, (value, label) ->
                val isSelected = value == selected
                if (idx > 0) {
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(40.dp)
                            .background(CinematicTokens.Divider),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(if (isSelected) CinematicTokens.AccentGold else Color.Transparent)
                        .clickable(role = Role.RadioButton) { onSelect(value) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) CinematicTokens.OnAccent else CinematicTokens.TextSecondary,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(color = CinematicTokens.TextPrimary),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = cinematicSwitchColors(),
        )
    }
}

@Composable
private fun cinematicSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = CinematicTokens.OnAccent,
    checkedTrackColor = CinematicTokens.AccentGold,
    uncheckedThumbColor = CinematicTokens.TextSecondary,
    uncheckedTrackColor = CinematicTokens.Surface,
    uncheckedBorderColor = CinematicTokens.Divider,
)

@Composable
private fun PreferenceTextField(
    title: String,
    subtitle: String,
    preference: Preference<String>,
    placeholder: String,
) {
    var value by remember(preference) { mutableStateOf(preference.get()) }
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(color = CinematicTokens.TextPrimary),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.padding(top = 2.dp),
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            color = CinematicTokens.Surface,
            shape = CinematicTokens.ShapeCard,
            border = BorderStroke(1.dp, CinematicTokens.Divider),
        ) {
            BasicTextField(
                value = value,
                onValueChange = {
                    value = it
                    preference.set(it)
                },
                singleLine = true,
                cursorBrush = SolidColor(CinematicTokens.AccentGold),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                decorationBox = { inner ->
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
                            )
                        }
                        inner()
                    }
                },
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, placeholder: String) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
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
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                cursorBrush = SolidColor(CinematicTokens.AccentGold),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextSecondary),
                        )
                    }
                    inner()
                },
                modifier = Modifier.weight(1f),
            )
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Clear",
                    tint = CinematicTokens.TextSecondary,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onQueryChange("") },
                )
            }
        }
    }
}

@Composable
private fun DimensionHeader(
    dimension: TaxonomyDimension,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dimension.display(),
            style = MaterialTheme.typography.titleSmall.copy(color = CinematicTokens.TextPrimary),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.padding(end = 8.dp),
        )
        Icon(
            imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = CinematicTokens.TextSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
    HorizontalDivider(color = CinematicTokens.Divider)
}

@Composable
private fun FeaturePreferenceRow(
    feature: tachiyomi.domain.contentsense.model.TaxonomyFeature,
    polarity: ExplicitPreferencePolarity?,
    onPolarity: (ExplicitPreferencePolarity?) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = feature.displayName,
                style = MaterialTheme.typography.bodyMedium.copy(color = CinematicTokens.TextPrimary),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (feature.isSpoilerSensitive) {
                Text(
                    text = "spoiler-prone",
                    style = MaterialTheme.typography.labelSmall.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PolarityChip(
                label = "Like",
                selected = polarity == ExplicitPreferencePolarity.PREFERRED,
                accent = true,
                onClick = { onPolarity(ExplicitPreferencePolarity.PREFERRED) },
            )
            PolarityChip(
                label = "Dislike",
                selected = polarity == ExplicitPreferencePolarity.DISLIKED,
                accent = false,
                onClick = { onPolarity(ExplicitPreferencePolarity.DISLIKED) },
            )
            PolarityChip(
                label = "Exclude",
                selected = polarity == ExplicitPreferencePolarity.HARD_EXCLUDED,
                accent = false,
                onClick = { onPolarity(ExplicitPreferencePolarity.HARD_EXCLUDED) },
            )
        }
        if (polarity != null) {
            CorrectionAction("Clear explicit preference", enabled = true) { onPolarity(null) }
        }
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun PolarityChip(
    label: String,
    selected: Boolean,
    accent: Boolean,
    onClick: () -> Unit,
) {
    val bg = when {
        selected && accent -> CinematicTokens.AccentGold
        selected -> CinematicTokens.ElevatedSurface
        else -> Color.Transparent
    }
    val fg = when {
        selected && accent -> CinematicTokens.OnAccent
        selected -> CinematicTokens.TextPrimary
        else -> CinematicTokens.TextSecondary
    }
    Surface(
        color = bg,
        shape = CinematicTokens.ShapePill,
        border = BorderStroke(1.dp, if (selected) CinematicTokens.AccentGold else CinematicTokens.Divider),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = fg, fontWeight = FontWeight.Medium),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun EvidenceGrid(rows: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEach { (label, value) ->
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = CinematicTokens.TextPrimary,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }
    }
}

@Composable
private fun LabeledLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = CinematicTokens.TextSecondary),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextPrimary),
        )
    }
}

@Composable
private fun AffinityBar(affinity: Float) {
    val clamped = affinity.coerceIn(-1f, 1f)
    Box(
        modifier = Modifier
            .width(44.dp)
            .height(6.dp)
            .clip(RoundedCornerShape(100))
            .background(CinematicTokens.Divider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(kotlin.math.abs(clamped))
                .background(if (clamped >= 0f) CinematicTokens.AccentGold else CinematicTokens.Error),
        )
    }
}

@Composable
private fun CorrectionAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(label, color = if (enabled) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary)
    }
}

@Composable
private fun InlineEmptyState(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

// ============================================================================
// Formatting helpers
// ============================================================================

private fun dimensionOrder(dimension: TaxonomyDimension): Int = when (dimension) {
    TaxonomyDimension.GENRE -> 0
    TaxonomyDimension.NARRATIVE_THEME -> 1
    TaxonomyDimension.STORYTELLING -> 2
    TaxonomyDimension.SETTING -> 3
    TaxonomyDimension.CHARACTER_TRAIT -> 4
    TaxonomyDimension.SCENE_CHARACTERISTIC -> 5
    TaxonomyDimension.TONE_MOOD -> 6
    TaxonomyDimension.FORMAT_STRUCTURE -> 7
}

private fun TaxonomyDimension.display(): String = when (this) {
    TaxonomyDimension.GENRE -> "Genres"
    TaxonomyDimension.NARRATIVE_THEME -> "Themes"
    TaxonomyDimension.CHARACTER_TRAIT -> "Character traits"
    TaxonomyDimension.STORYTELLING -> "Storytelling"
    TaxonomyDimension.SETTING -> "Settings"
    TaxonomyDimension.SCENE_CHARACTERISTIC -> "Scenes"
    TaxonomyDimension.TONE_MOOD -> "Tone & mood"
    TaxonomyDimension.FORMAT_STRUCTURE -> "Format & structure"
}

private fun ConfidenceCategory.display(): String = when (this) {
    ConfidenceCategory.INSUFFICIENT -> "Very low"
    ConfidenceCategory.LOW -> "Low"
    ConfidenceCategory.MODERATE -> "Moderate"
    ConfidenceCategory.HIGH -> "High"
    ConfidenceCategory.EXPLICIT_CONFIRMED -> "Explicit"
}

private fun statusLabel(status: PreferenceStatus): String = when (status) {
    PreferenceStatus.UNKNOWN -> "Unknown"
    PreferenceStatus.WEAK_POSITIVE -> "Mildly positive"
    PreferenceStatus.STRONG_POSITIVE -> "Strongly positive"
    PreferenceStatus.WEAK_NEGATIVE -> "Mildly negative"
    PreferenceStatus.STRONG_NEGATIVE -> "Strongly negative"
    PreferenceStatus.CONFLICTED -> "Conflicted"
    PreferenceStatus.EXPLICIT -> "Explicit"
}

private fun engineModeLabel(mode: TasteRankEngineMode): String = when (mode) {
    TasteRankEngineMode.ORIGINAL_LEGACY -> "Legacy local engine"
    TasteRankEngineMode.TASTERANK_STATISTICAL -> "TasteRank statistical"
    TasteRankEngineMode.SHADOW_EVALUATION -> "Shadow evaluation (TasteRank vs legacy)"
    TasteRankEngineMode.TASTERANK_LEARNED -> "TasteRank learned (not available yet)"
}

private fun percent(value: Float): String = "${(value.coerceIn(0f, 1f) * 100).roundToInt()}%"

private fun signed(value: Float): String {
    val v = (value * 100).roundToInt() / 100f
    return if (v > 0f) "+$v" else v.toString()
}

private fun decimal(value: Float): String = ((value * 10).roundToInt() / 10f).toString()

private fun formatTimestamp(utcMs: Long): String {
    if (utcMs <= 0L) return "never"
    return Instant.ofEpochMilli(utcMs)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
}
