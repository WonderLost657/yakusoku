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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.feedback.FeedbackRecord
import eu.kanade.domain.feedback.FeedbackRepository
import eu.kanade.domain.feedback.Reaction
import eu.kanade.domain.recommendation.service.RecommendationPreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.more.settings.screen.SettingsDataScreen
import eu.kanade.presentation.more.stats.components.StatsMediaSwitcher
import eu.kanade.presentation.theme.CinematicEmptyState
import eu.kanade.presentation.theme.CinematicOutlinedButton
import eu.kanade.presentation.theme.CinematicTextButton
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.KineticDialog
import eu.kanade.presentation.theme.cinematicMotionEnabled
import eu.kanade.presentation.theme.cinematicOutlinedTextFieldColors
import eu.kanade.tachiyomi.data.reading.ReadingStore
import eu.kanade.tachiyomi.data.tastefusion.TasteFusionPipeline
import eu.kanade.tachiyomi.data.tasterank.TasteRankCoordinator
import eu.kanade.tachiyomi.data.tasterank.TasteRankOnDeviceTrainerService
import eu.kanade.tachiyomi.data.ytie.YtiePreferences
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.ui.entries.anime.AdaptiveSourceSelector
import eu.kanade.tachiyomi.ui.player.PreferredAudioLanguage
import eu.kanade.tachiyomi.ui.player.StreamLanguage
import eu.kanade.tachiyomi.ui.player.StreamQuality
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import eu.kanade.tachiyomi.ui.player.settings.SubtitlePreferences
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.behavioursense.model.readingKey
import tachiyomi.domain.contentsense.model.ContentTaxonomyRegistry
import tachiyomi.domain.contentsense.model.TaxonomyDimension
import tachiyomi.domain.tastefusion.model.CharacterPreference
import tachiyomi.domain.tastefusion.model.ConditionalPreference
import tachiyomi.domain.tastefusion.model.ConfidenceCategory
import tachiyomi.domain.tastefusion.model.ExplicitPreferencePolarity
import tachiyomi.domain.tastefusion.model.FeaturePreference
import tachiyomi.domain.tastefusion.model.PlaybackLanguagePreference
import tachiyomi.domain.tastefusion.model.PreferenceStatus
import tachiyomi.domain.tastefusion.model.TasteFusionProfile
import tachiyomi.domain.tastefusion.model.TemporalProfileSnapshot
import tachiyomi.domain.tastefusion.service.MediaTaste
import tachiyomi.domain.tastefusion.service.TasteScope
import tachiyomi.domain.tastefusion.service.transferable
import tachiyomi.domain.tasterank.ml.ModelArtifactValidator
import tachiyomi.domain.tasterank.ml.SerializedModelArtifact
import tachiyomi.domain.tasterank.model.TasteRankEngineMode
import tachiyomi.domain.tasterank.model.UnknownLanguagePolicy
import tachiyomi.domain.ytie.repository.YtieEventRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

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
        var selectedIsManga by rememberSaveable { mutableStateOf(false) }
        BackHandler(page != "overview") { page = "overview" }
        val pageState = rememberSaveableStateHolder()
        val motionEnabled = cinematicMotionEnabled()

        val maxWidth = recommendedContentMaxWidth()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CinematicTokens.Canvas)
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { if (page == "overview") navigator.pop() else page = "overview" },
                        modifier = Modifier.heightIn(min = CinematicTokens.ControlTouchTarget).widthIn(
                            min =
                            CinematicTokens.ControlTouchTarget,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = CinematicTokens.TextPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                        if (page != "overview") {
                            Text(
                                text = "PERSONALIZATION",
                                style = CinematicTokens.OverlineStyle,
                                color = CinematicTokens.AccentGold,
                            )
                        }
                        Text(
                            text = when (page) {
                                "taste" -> "Your Anime Taste"
                                "reading" -> "Manga Taste"
                                "playback" -> "Watching preferences"
                                "content" -> "Content preferences"
                                "discovery" -> "Discovery"
                                "advanced" -> "Advanced and privacy"
                                else -> "Personalization"
                            },
                            style = if (page == "overview") {
                                CinematicTokens.ScreenHeadingStyle
                            } else {
                                CinematicTokens.HeadlineMediumStyle
                            },
                            color = CinematicTokens.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (page == "overview") {
                    StatsMediaSwitcher(
                        selectedIsManga = selectedIsManga,
                        onSelect = { selectedIsManga = it },
                        modifier = Modifier.padding(
                            start = CinematicTokens.OuterMarginPhone,
                            end = CinematicTokens.OuterMarginPhone,
                            top = 8.dp,
                            bottom = 14.dp,
                        ),
                    )
                }

                HorizontalDivider(color = CinematicTokens.Divider)

                pageState.SaveableStateProvider(page) {
                    when (page) {
                        "overview" -> AnimatedContent(
                            targetState = selectedIsManga,
                            transitionSpec = {
                                if (motionEnabled) {
                                    fadeIn(
                                        tween(
                                            CinematicTokens.DurationTabMs,
                                            easing = CinematicTokens.EasingDecelerate,
                                        ),
                                    ) togetherWith
                                        fadeOut(
                                            tween(
                                                CinematicTokens.DurationSelectionMs,
                                                easing = CinematicTokens.EasingAccelerate,
                                            ),
                                        )
                                } else {
                                    EnterTransition.None togetherWith ExitTransition.None
                                }
                            },
                            label = "personalizationMediaContent",
                        ) { isManga ->
                            if (isManga) {
                                ReadingPreferences()
                            } else {
                                AnimePersonalizationTab(onNavigate = { page = it })
                            }
                        }
                        "reading" -> ReadingPreferences()
                        "taste" -> InferredTasteTab()
                        else -> ExplicitPreferencesTab(page = page, onNavigate = { page = it })
                    }
                }
            }
        }
    }
}

@Immutable
internal data class AnimeTasteSummary(
    val likedAnimeCount: Int = 0,
    val dislikedAnimeCount: Int = 0,
    val topFeatures: ImmutableList<String> = persistentListOf(),
    val observationCount: Int = 0,
    val supportingAnimeCount: Int = 0,
    val positiveFeatureCount: Int = 0,
    val negativeFeatureCount: Int = 0,
    val conflictedFeatureCount: Int = 0,
    val unknownFeatureCount: Int = 0,
    val isSignedIn: Boolean = false,
)

internal fun deriveAnimeTasteSummary(
    profile: TasteFusionProfile?,
    feedbackRecords: Collection<FeedbackRecord>,
    feedbackAccount: String?,
): AnimeTasteSummary {
    val validAnimeFeedback = feedbackRecords.filter {
        !it.target.isManga && it.target.episodeKey == null && it.target.isValid()
    }
    val likedCount = validAnimeFeedback.count { it.reaction == Reaction.LIKE }
    val dislikedCount = validAnimeFeedback.count { it.reaction == Reaction.DISLIKE }
    val explicitNames = profile?.explicitPreferences?.preferredFeatureIds.orEmpty()
        .mapNotNull { id -> ContentTaxonomyRegistry.getById(id)?.takeIf { !it.isSpoilerSensitive }?.displayName }
    val inferredNames = profile?.featurePreferences?.values.orEmpty()
        .filter {
            it.longTermAffinity > 0f &&
                (
                    it.status == PreferenceStatus.WEAK_POSITIVE ||
                        it.status == PreferenceStatus.STRONG_POSITIVE ||
                        it.status == PreferenceStatus.EXPLICIT
                    ) &&
                it.confidenceCategory != ConfidenceCategory.INSUFFICIENT &&
                !it.isSpoilerSensitive &&
                !it.explanation.containsSpoilers
        }
        .sortedByDescending { it.longTermAffinity }
        .map { it.displayName }
    val stats = profile?.stats
    return AnimeTasteSummary(
        likedAnimeCount = likedCount,
        dislikedAnimeCount = dislikedCount,
        topFeatures = (explicitNames + inferredNames).distinct().take(5).toImmutableList(),
        observationCount = stats?.totalActiveEvidenceCount ?: 0,
        supportingAnimeCount = stats?.supportingAnimeCount ?: 0,
        positiveFeatureCount = stats?.positiveFeatureCount ?: 0,
        negativeFeatureCount = stats?.negativeFeatureCount ?: 0,
        conflictedFeatureCount = stats?.conflictedFeatureCount ?: 0,
        unknownFeatureCount = stats?.unknownFeatureCount ?: 0,
        isSignedIn = !feedbackAccount.isNullOrBlank() && feedbackAccount != "guest",
    )
}

@Composable
internal fun AnimePersonalizationTab(
    onNavigate: (String) -> Unit,
    pipeline: TasteFusionPipeline? = remember { runCatching { Injekt.get<TasteFusionPipeline>() }.getOrNull() },
    recommendationPreferences: RecommendationPreferences? = remember {
        runCatching { Injekt.get<RecommendationPreferences>() }.getOrNull()
    },
    ytiePreferences: YtiePreferences? = remember { runCatching { Injekt.get<YtiePreferences>() }.getOrNull() },
    feedbackRepository: FeedbackRepository? = remember {
        runCatching { Injekt.get<FeedbackRepository>() }.getOrNull()
    },
    playerPreferences: PlayerPreferences? = remember {
        runCatching { Injekt.get<PlayerPreferences>() }.getOrNull()
    },
    contentPadding: PaddingValues = PaddingValues(
        start = CinematicTokens.OuterMarginPhone,
        end = CinematicTokens.OuterMarginPhone,
        top = 18.dp,
        bottom = 32.dp,
    ),
) {
    val scope = rememberCoroutineScope()
    val profileFlow = remember(pipeline) { pipeline?.subscribeProfile() ?: kotlinx.coroutines.flow.flowOf(null) }
    val profile by profileFlow.collectAsState(initial = null)
    val recordingPref = remember(ytiePreferences) { ytiePreferences?.enabled() }
    val recording by (recordingPref?.changes() ?: kotlinx.coroutines.flow.flowOf(true))
        .collectAsState(initial = recordingPref?.get() ?: true)
    val showReasonsPref = remember(recommendationPreferences) { recommendationPreferences?.showPersonalizedReasons() }
    val showReasons by (showReasonsPref?.changes() ?: kotlinx.coroutines.flow.flowOf(true))
        .collectAsState(initial = showReasonsPref?.get() ?: true)
    val coordinator = remember { runCatching { Injekt.get<TasteRankCoordinator>() }.getOrNull() }
    val activeArtifact = remember(coordinator) { coordinator?.activeModelArtifact() }
    val engineModePref = remember(recommendationPreferences) { recommendationPreferences?.tasteRankEngineMode() }
    val engineMode by (
        engineModePref?.changes()
            ?: kotlinx.coroutines.flow.flowOf(TasteRankEngineMode.TASTERANK_STATISTICAL)
        )
        .collectAsState(initial = engineModePref?.get() ?: TasteRankEngineMode.TASTERANK_STATISTICAL)
    val dismissedPref = remember(recommendationPreferences) { recommendationPreferences?.dismissedAnimeIds() }
    val dismissedCount by (dismissedPref?.changes() ?: kotlinx.coroutines.flow.flowOf(emptySet()))
        .collectAsState(initial = dismissedPref?.get() ?: emptySet())
    val preferredAudioPref = remember(playerPreferences) { playerPreferences?.preferredAudioLanguage() }
    val preferredAudio by (
        preferredAudioPref?.changes()
            ?: kotlinx.coroutines.flow.flowOf(PreferredAudioLanguage.NO_PREFERENCE)
        )
        .collectAsState(initial = preferredAudioPref?.get() ?: PreferredAudioLanguage.NO_PREFERENCE)
    val feedbackState by (feedbackRepository?.state ?: kotlinx.coroutines.flow.flowOf(null))
        .collectAsState(initial = feedbackRepository?.state?.value)

    var summary by remember { mutableStateOf(AnimeTasteSummary()) }
    LaunchedEffect(profile, feedbackState) {
        summary = withContext(Dispatchers.Default) {
            deriveAnimeTasteSummary(
                profile = profile,
                feedbackRecords = feedbackState?.document?.records?.values.orEmpty(),
                feedbackAccount = feedbackState?.account,
            )
        }
    }

    var diagnosticsExpanded by rememberSaveable { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val privacyNote = "Stored locally on this device · Included in encrypted profile export"

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "anime_taste_overview", contentType = "overview") {
            TasteOverviewCard(
                state = TasteOverviewState(
                    title = "Anime Taste",
                    isActive = recording,
                    likedCount = summary.likedAnimeCount,
                    dislikedCount = summary.dislikedAnimeCount,
                    topGenres = summary.topFeatures,
                ),
            )
        }

        item(key = "anime_controls", contentType = "controls") {
            ControlsGroupCard(privacyNote = privacyNote) {
                if (recordingPref != null) {
                    CardSwitchRow(
                        title = "Learn from viewing history",
                        subtitle = "Personalize Anime Home and Explore from what you watch.",
                        checked = recording,
                        onCheckedChange = { recordingPref.set(it) },
                    )
                }
                if (recordingPref != null && showReasonsPref != null) {
                    CardHairlineDivider()
                }
                if (showReasonsPref != null) {
                    CardSwitchRow(
                        title = "Show personalized reasons",
                        subtitle = "Explain why titles are recommended across Home and Explore.",
                        checked = showReasons,
                        onCheckedChange = { showReasonsPref.set(it) },
                    )
                }
                if (preferredAudioPref != null) {
                    if (recordingPref != null || showReasonsPref != null) {
                        CardHairlineDivider()
                    }
                    PreferredAudioLanguageSelector(
                        selected = preferredAudio,
                        onSelect = { preferredAudioPref.set(it) },
                    )
                }
            }
        }

        item(key = "anime_diagnostics", contentType = "diagnostics") {
            DiagnosticsExpandableCard(
                expanded = diagnosticsExpanded,
                onToggle = { diagnosticsExpanded = !diagnosticsExpanded },
                subtitle = "Viewing stats, engine settings, and fine-tuning",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DiagnosticsMetricRow("Viewing observations", summary.observationCount.toString())
                    DiagnosticsMetricRow("Supporting anime", summary.supportingAnimeCount.toString())
                    DiagnosticsMetricRow("Positive signals", summary.positiveFeatureCount.toString())
                    DiagnosticsMetricRow("Negative signals", summary.negativeFeatureCount.toString())
                    DiagnosticsMetricRow("Conflicted signals", summary.conflictedFeatureCount.toString())
                    DiagnosticsMetricRow("Unknown signals", summary.unknownFeatureCount.toString())
                    DiagnosticsMetricRow("Active engine", engineModeLabel(engineMode, activeArtifact))
                    DiagnosticsMetricRow("Dismissed titles", dismissedCount.size.toString())
                }
                CardHairlineDivider()
                CardLinkRow("Explore inferred taste & evidence", "Inspect signals, patterns, and corrections") {
                    onNavigate("taste")
                }
                CardHairlineDivider()
                CardLinkRow("Anime content preferences", "Likes, dislikes, and exclusions by genre or tag") {
                    onNavigate("content")
                }
                CardHairlineDivider()
                CardLinkRow("Watching preferences", "Audio, subtitles, quality, and stream selection") {
                    onNavigate("playback")
                }
                CardHairlineDivider()
                CardLinkRow("Discovery & ranking", "Language policy, variety, and dismissed titles") {
                    onNavigate("discovery")
                }
                CardHairlineDivider()
                CardLinkRow("Advanced & privacy", "Watch history, engine mode, and stored data") {
                    onNavigate("advanced")
                }
            }
        }

        item(key = "anime_danger_zone", contentType = "danger_zone") {
            TasteDangerZoneCard(
                actionLabel = "Reset anime taste data",
                helperText = "Clears anime taste only. Manga taste is unaffected.",
                onClick = { confirmReset = true },
            )
        }
    }

    if (confirmReset) {
        KineticDialog(
            onDismissRequest = { confirmReset = false },
            title = "Reset anime taste data?",
            icon = Icons.Outlined.DeleteOutline,
            message =
            "Clears your learned anime taste profile and explicit anime preferences. Manga taste data and watch " +
                "history are unaffected.",
            confirmText = "Reset",
            onConfirm = {
                confirmReset = false
                scope.launch { pipeline?.resetInferredProfile(includeExplicit = true) }
            },
            isDestructive = true,
        )
    }
}

@Composable
private fun PersonalizationLink(title: String, description: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = CinematicTokens.AnimeTitleMediumStyle, color = CinematicTokens.TextPrimary)
            Text(description, style = CinematicTokens.BodySmallStyle, color = CinematicTokens.TextSecondary)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = CinematicTokens.TextSecondary)
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

// ============================================================================
// Tab 1: Explicit preferences
// ============================================================================

@Composable
internal fun ExplicitPreferencesTab(
    page: String,
    onNavigate: (String) -> Unit,
    pipeline: TasteFusionPipeline = remember { Injekt.get() },
    playerPreferences: PlayerPreferences = remember { Injekt.get() },
    audioPreferences: AudioPreferences = remember { Injekt.get() },
    subtitlePreferences: SubtitlePreferences = remember { Injekt.get() },
    recommendationPreferences: RecommendationPreferences = remember { Injekt.get() },
    sourcePreferences: SourcePreferences = remember { Injekt.get() },
    extensionManager: AnimeExtensionManager? =
        remember { runCatching { Injekt.get<AnimeExtensionManager>() }.getOrNull() },
    ytieRepository: YtieEventRepository? = remember { runCatching { Injekt.get<YtieEventRepository>() }.getOrNull() },
    ytiePreferences: YtiePreferences? = remember { runCatching { Injekt.get<YtiePreferences>() }.getOrNull() },
) {
    val navigator = LocalNavigator.currentOrThrow
    val scope = rememberCoroutineScope()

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
    val autoSelectPreferredSource by sourcePreferences.autoSelectPreferredAnimeSource().collectPrefAsState()
    var currentPreferredSourceLabel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(page, autoSelectPreferredSource) {
        if (page == "playback") {
            currentPreferredSourceLabel = withContext(Dispatchers.IO) {
                resolvePreferredSourceLabel(
                    extensionManager = extensionManager,
                    ytieRepository = ytieRepository,
                    ytiePreferences = ytiePreferences,
                    sourcePreferences = sourcePreferences,
                )
            }
        }
    }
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
        if (page == "playback") {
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
                item(key = "playback_auto_source") {
                    val autoSourceSubtitle = if (currentPreferredSourceLabel != null) {
                        "Prefer sources you have successfully used most often when opening an anime. Current " +
                            "preferred: $currentPreferredSourceLabel"
                    } else {
                        "Prefer sources you have successfully used most often when opening an anime."
                    }
                    SettingSwitch(
                        title = "Automatically select preferred source",
                        subtitle = autoSourceSubtitle,
                        checked = autoSelectPreferredSource,
                        onCheckedChange = { sourcePreferences.autoSelectPreferredAnimeSource().set(it) },
                    )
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
                        subtitle = "Shared across Anime and Manga Home and Explore.",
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
                        valueRange =
                        RecommendationPreferences.MIN_DIVERSITY_LAMBDA..RecommendationPreferences
                            .MAX_DIVERSITY_LAMBDA,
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
                eu.kanade.presentation.theme.CinematicSearchField(
                    query = query,
                    onQueryChange = { query = it },
                    label = "Search content preferences",
                    placeholder = "Genres, themes, characters",
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            item(key = "content_selected_toggle") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(
                            value = selectedOnly,
                            role = Role.Switch,
                            onValueChange = { selectedOnly = it },
                        )
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Show selected only (${selectedFeatures.size})",
                        style = CinematicTokens.BodyLargeStyle.copy(color = CinematicTokens.TextPrimary),
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                    )
                    Switch(
                        checked = selectedOnly,
                        onCheckedChange = null,
                        colors = cinematicSwitchColors(),
                    )
                }
            }

            if (selectedOnly) {
                if (selectedFeatures.isEmpty()) {
                    item(key = "selected_empty") {
                        CinematicEmptyState(
                            title = "No explicit preferences yet",
                            subtitle =
                            "Mark traits with Like, Dislike, or Exclude to manage them here. Unmarked traits " +
                                "stay unknown.",
                            actionText = "Browse all traits",
                            onActionClick = { selectedOnly = false },
                            icon = Icons.Outlined.Tune,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                        )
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
                    CinematicEmptyState(
                        title = "No matching traits",
                        subtitle = "No traits match \"$query\".",
                        actionText = "Clear search",
                        onActionClick = { query = "" },
                        icon = Icons.Outlined.Search,
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                    )
                }
            } else {
                filteredByDimension.forEach { (dimension, features) ->
                    val expanded = query.isNotBlank() || dimension.name in expandedDimensions
                    val selectedInDim = features.count { explicit?.polarityForFeature(it.id) != null }
                    item(key = "dim-${dimension.name}") {
                        DimensionHeader(
                            dimension = dimension,
                            count = features.size,
                            selectedCount = selectedInDim,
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
                                onPolarity = { p ->
                                    scope.launch {
                                        pipeline.setExplicitFeaturePolarity(
                                            feature.id,
                                            p,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        if (page == "advanced") {
            item("privacy_links") {
                SectionHeader("Your data", "Review and manage saved data.")
                PersonalizationLink(
                    "Watch history",
                    "Export or delete recorded viewing",
                ) { navigator.push(WatchHistoryScreen) }
                PersonalizationLink(
                    "Data settings",
                    "Manage stored application data",
                ) { navigator.push(SettingsDataScreen) }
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
                val coordinator = remember { runCatching { Injekt.get<TasteRankCoordinator>() }.getOrNull() }
                val trainerService = remember {
                    runCatching { Injekt.get<TasteRankOnDeviceTrainerService>() }.getOrNull()
                }
                var activeArtifact by remember { mutableStateOf(coordinator?.activeModelArtifact()) }
                var genuineSignals by remember { mutableStateOf<Int?>(null) }
                var isTraining by remember { mutableStateOf(false) }
                var trainingStatus by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(trainerService, activeArtifact) {
                    if (trainerService != null) {
                        genuineSignals = runCatching { trainerService.countGenuineSignals() }.getOrNull()
                    }
                }
                Column {
                    SettingLabel("Active engine")
                    val currentLabel = engineModeLabel(engineMode, activeArtifact)
                    Text(
                        text = currentLabel,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = CinematicTokens.AccentGoldText,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                    val aiStatusText = activeArtifact?.let { artifact ->
                        val paramCount = artifact.weights.size + artifact.biases.size
                        val modelName = when (artifact.modelKind) {
                            "DEEP_MLP" -> "TasteRank Deep AI"
                            "MLP" -> "TasteRank MLP"
                            else -> "TasteRank Linear AI"
                        }
                        "$modelName active locally · $paramCount params · ${artifact.genuineLabelCount} local signals."
                    } ?: run {
                        val count = genuineSignals
                        if (count != null) {
                            val deepMin = ModelArtifactValidator.MIN_GENUINE_SAMPLES_DEEP_MLP
                            val linearMin = ModelArtifactValidator.MIN_GENUINE_SAMPLES_LINEAR
                            "TasteRank AI (collecting signals): $count/$deepMin " +
                                "for Deep AI ($linearMin for Linear). " +
                                "100% local on this device."
                        } else {
                            "TasteRank AI (collecting signals). Trains locally after 120 signals " +
                                "(200 for Deep AI, 500 for compact MLP)."
                        }
                    }
                    Text(
                        text = aiStatusText,
                        style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                    SegmentedChoice(
                        options = buildList {
                            add(TasteRankEngineMode.TASTERANK_STATISTICAL to "Statistical")
                            add(TasteRankEngineMode.ORIGINAL_LEGACY to "Legacy")
                            add(TasteRankEngineMode.SHADOW_EVALUATION to "Shadow")
                            if (activeArtifact != null || engineMode == TasteRankEngineMode.TASTERANK_LEARNED) {
                                add(TasteRankEngineMode.TASTERANK_LEARNED to "Deep AI")
                            }
                        },
                        selected = engineMode,
                        onSelect = { recommendationPreferences.tasteRankEngineMode().set(it) },
                    )
                    if (engineMode == TasteRankEngineMode.TASTERANK_LEARNED && activeArtifact == null) {
                        Text(
                            text = "No validated on-device model yet. Falling back to statistical ranking.",
                            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextSecondary),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CinematicOutlinedButton(
                            text = if (isTraining) "Training..." else "Train on-device model",
                            enabled = !isTraining && trainerService != null,
                            onClick = {
                                val svc = trainerService ?: return@CinematicOutlinedButton
                                isTraining = true
                                trainingStatus = "Training locally on this device..."
                                scope.launch {
                                    val result = runCatching { svc.trainNow() }
                                    isTraining = false
                                    result.onSuccess { summary ->
                                        activeArtifact = coordinator?.activeModelArtifact()
                                        trainingStatus = if (summary.activated) {
                                            "Activated ${summary.modelKind} (${summary.parameterCount} params, " +
                                                "NDCG +${"%.3f".format(summary.ndcgGain)}, " +
                                                "Pair +${"%.3f".format(summary.pairwiseGain)})"
                                        } else {
                                            summary.reason
                                        }
                                    }.onFailure { err ->
                                        trainingStatus = "Training failed: ${err.message ?: "unknown error"}"
                                    }
                                }
                            },
                        )
                        if (activeArtifact != null && trainerService != null) {
                            CinematicTextButton(
                                text = "Reset learned model",
                                enabled = !isTraining,
                                onClick = {
                                    trainerService.resetLearnedModel()
                                    activeArtifact = null
                                    if (engineMode == TasteRankEngineMode.TASTERANK_LEARNED) {
                                        recommendationPreferences.tasteRankEngineMode()
                                            .set(TasteRankEngineMode.TASTERANK_STATISTICAL)
                                    }
                                    trainingStatus = "Learned model cleared."
                                },
                                contentColor = CinematicTokens.Error,
                            )
                        }
                    }
                    trainingStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.AccentGoldText),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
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
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CinematicTextButton(
                            text = "Reset inferred profile",
                            onClick = { confirmReset = true },
                            contentColor = CinematicTokens.AccentGoldText,
                        )
                        CinematicTextButton(
                            text = "Clear explicit preferences",
                            onClick = { confirmClearExplicit = true },
                            contentColor = CinematicTokens.Error,
                        )
                    }
                    Text(
                        text = "Resetting the profile never deletes your watch history.",
                        style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    if (confirmReset) {
        KineticDialog(
            onDismissRequest = { confirmReset = false },
            title = "Reset inferred profile?",
            icon = Icons.Outlined.DeleteOutline,
            message = "Clears learned preferences. Explicit preferences and watch history are kept.",
            confirmText = "Reset",
            onConfirm = {
                confirmReset = false
                scope.launch { pipeline.resetInferredProfile() }
            },
            isDestructive = true,
        )
    }

    if (confirmClearExplicit) {
        KineticDialog(
            onDismissRequest = { confirmClearExplicit = false },
            title = "Clear explicit preferences?",
            icon = Icons.Outlined.DeleteOutline,
            message = "Removes every like, dislike, exclusion and language override you set. Watch history is kept.",
            confirmText = "Clear",
            onConfirm = {
                confirmClearExplicit = false
                scope.launch { pipeline.clearExplicitPreferences() }
            },
            isDestructive = true,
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
            onDislike = {
                scope.launch {
                    pipeline.setExplicitFeaturePolarity(
                        it,
                        ExplicitPreferencePolarity.DISLIKED,
                    )
                }
            },
            onClearCorrection = { scope.launch { pipeline.clearInferredFeatureCorrection(it) } },
            onResetFeature = { resetFeatureId = it },
            onReset = { confirmReset = true },
        )
    }

    resetFeatureId?.let { featureId ->
        KineticDialog(
            onDismissRequest = { resetFeatureId = null },
            title = "Reset feature choices?",
            icon = Icons.Outlined.DeleteOutline,
            message =
            "Clears your explicit preference and global inference correction for this feature. Feedback for " +
                "individual anime is kept.",
            confirmText = "Reset",
            onConfirm = {
                resetFeatureId = null
                scope.launch { pipeline.resetFeatureChoices(featureId) }
            },
            isDestructive = true,
        )
    }

    if (confirmReset) {
        KineticDialog(
            onDismissRequest = { confirmReset = false },
            title = "Reset inferred profile?",
            icon = Icons.Outlined.DeleteOutline,
            message = "Clears everything learned from behaviour. Explicit preferences and watch history are kept.",
            confirmText = "Reset",
            onConfirm = {
                confirmReset = false
                scope.launch { pipeline.resetInferredProfile() }
            },
            isDestructive = true,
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
        features.filter { it.status == PreferenceStatus.CONFLICTED }.sortedByDescending { it.contradictionLevel }
            .take(6)
    }
    val uncertain = remember(features) {
        features
            .filter {
                it.status != PreferenceStatus.UNKNOWN &&
                    (
                        it.confidenceCategory == ConfidenceCategory.LOW ||
                            it.confidenceCategory == ConfidenceCategory.INSUFFICIENT
                        )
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
                InferredPreferenceRow(
                    pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject,
                    onLike, onDislike, onClearCorrection, onResetFeature,
                )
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
                        PersonalizationLink(
                            dimension?.display() ?: "Other characteristics",
                            "${entries.size} characteristics · ${if (expanded) "Hide" else "Show"}",
                        ) {
                            expandedCategories =
                                if (expanded) expandedCategories - category else expandedCategories + category
                        }
                    }
                    if (expanded) {
                        items(entries, key = { "all-${it.featureId}" }) { pref ->
                            InferredPreferenceRow(
                                pref, profile, registry, pref.featureId in globalRejections,
                                onConfirm, onReject, onLike, onDislike, onClearCorrection, onResetFeature,
                            )
                        }
                    }
                }
            }
        }
        if (recentShifts.isNotEmpty()) {
            item(key = "hdr_recent") {
                SectionHeader(
                    "Recent shifts",
                    "Where your recent viewing differs most from the long term.",
                )
            }
            items(recentShifts, key = { "recent-${it.featureId}" }) { pref ->
                InferredPreferenceRow(
                    pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject,
                    onLike, onDislike, onClearCorrection, onResetFeature,
                )
            }
        }
        if (negatives.isNotEmpty()) {
            item(key = "hdr_neg") {
                SectionHeader(
                    "What you seem to avoid",
                    "Negative affinity, never assumed from absence of data.",
                )
            }
            items(negatives, key = { "neg-${it.featureId}" }) { pref ->
                InferredPreferenceRow(
                    pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject,
                    onLike, onDislike, onClearCorrection, onResetFeature,
                )
            }
        }
        if (conflicted.isNotEmpty()) {
            item(key = "hdr_conflict") { SectionHeader("Conflicted", "Evidence pulls in both directions.") }
            items(conflicted, key = { "conf-${it.featureId}" }) { pref ->
                InferredPreferenceRow(
                    pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject,
                    onLike, onDislike, onClearCorrection, onResetFeature,
                )
            }
        }
        if (uncertain.isNotEmpty()) {
            item(key = "hdr_uncertain") { SectionHeader("Uncertain", "Too little independent evidence to trust yet.") }
            items(uncertain, key = { "unc-${it.featureId}" }) { pref ->
                InferredPreferenceRow(
                    pref, profile, registry, pref.featureId in globalRejections, onConfirm, onReject,
                    onLike, onDislike, onClearCorrection, onResetFeature,
                )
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

        item(key = "hdr_evolution") {
            SectionHeader(
                "Profile evolution",
                "Bounded snapshots captured as the profile changes.",
            )
        }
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
                Spacer(Modifier.height(8.dp))
                CinematicTextButton(
                    text = "Reset inferred profile",
                    onClick = onReset,
                    contentColor = CinematicTokens.Error,
                )
                Text(
                    text = "Explicit preferences and watch history are not deleted.",
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
    }
}

@Composable
private fun ProfileStatsCard(profile: TasteFusionProfile) {
    val stats = profile.stats
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = CinematicTokens.Surface,
        border = BorderStroke(1.dp, CinematicTokens.Divider),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "PROFILE SUMMARY",
                style = CinematicTokens.OverlineStyle,
                color = CinematicTokens.AccentGold,
            )
            Text(
                text = if (profile.isColdStart) {
                    "Starting from your library"
                } else {
                    "Learned from ${stats.supportingAnimeCount} anime"
                },
                style = CinematicTokens.SectionHeadingStyle.copy(color = CinematicTokens.TextPrimary),
            )
            Text(
                text = "${stats.totalActiveEvidenceCount} active observations · " +
                    "${stats.positiveFeatureCount} positive · ${stats.negativeFeatureCount} negative · " +
                    "${stats.conflictedFeatureCount} conflicted · ${stats.unknownFeatureCount} unknown",
                style = CinematicTokens.BodySmallStyle.copy(
                    color = CinematicTokens.TextSecondary,
                    fontFeatureSettings = "tnum",
                ),
            )
            if (profile.coldStartLegacyUsed) {
                Text(
                    text = "Includes library and legacy signals until enough playback is recorded.",
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                )
            }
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
    val motion = cinematicMotionEnabled()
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
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable { expanded = !expanded }
            .heightIn(min = 48.dp)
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

        AnimatedVisibility(
            visible = expanded,
            enter =
            if (motion) {
                fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                    expandVertically(tween(CinematicTokens.DurationExpandCollapseMs))
            } else {
                EnterTransition.None
            },
            exit =
            if (motion) {
                fadeOut(tween(CinematicTokens.DurationFastMs)) +
                    shrinkVertically(tween(CinematicTokens.DurationExpandCollapseMs))
            } else {
                ExitTransition.None
            },
        ) {
            Column(
                modifier = Modifier.padding(top = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (spoilerHidden) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(CinematicTokens.ShapeSmall)
                            .background(CinematicTokens.Surface)
                            .clickable { spoilerRevealed = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Contains spoilers. Tap to reveal.",
                            style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Reveal",
                            style = CinematicTokens.LabelMediumStyle.copy(color = CinematicTokens.AccentGoldText),
                        )
                    }
                } else {
                    Text(
                        text = pref.explanation.summary,
                        style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextPrimary),
                    )
                }

                Text(
                    "Your preference",
                    style = CinematicTokens.AnimeTitleSmallStyle,
                    color = CinematicTokens.TextPrimary,
                )
                EvidenceGrid(
                    rows = listOf(
                        "Affinity" to signed(pref.affinity),
                        "Long-term" to signed(pref.longTermAffinity),
                        "Recent" to signed(pref.recentAffinity),
                        "Confidence" to pref.confidenceCategory.display(),
                    ),
                )
                CinematicTextButton(
                    text = if (evidenceExpanded) "Hide evidence details" else "Evidence details",
                    onClick = { evidenceExpanded = !evidenceExpanded },
                    contentColor = CinematicTokens.AccentGoldText,
                )
                AnimatedVisibility(
                    visible = evidenceExpanded,
                    enter =
                    if (motion) {
                        fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                            expandVertically(tween(CinematicTokens.DurationExpandCollapseMs))
                    } else {
                        EnterTransition.None
                    },
                    exit =
                    if (motion) {
                        fadeOut(tween(CinematicTokens.DurationFastMs)) +
                            shrinkVertically(tween(CinematicTokens.DurationExpandCollapseMs))
                    } else {
                        ExitTransition.None
                    },
                ) {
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

                Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CorrectionAction("Confirm", enabled = !confirmed) { onConfirm(pref.featureId) }
                    CorrectionAction("Reject", enabled = !globallyRejected) { onReject(pref.featureId) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    var expanded by rememberSaveable(cond.conditionId) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(cond.conditionId) { mutableStateOf(false) }
    val motion = cinematicMotionEnabled()
    val spoilerHidden = (
        cond.explanation.containsSpoilers ||
            cond.featureIds.any { registry.getById(it)?.isSpoilerSensitive == true }
        ) &&
        !spoilerRevealed
    val strong = cond.confidenceCategory == ConfidenceCategory.MODERATE ||
        cond.confidenceCategory == ConfidenceCategory.HIGH
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable { expanded = !expanded }
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (spoilerHidden) "Spoiler-sensitive pattern" else cond.displayName,
                    style = CinematicTokens.BodyLargeStyle.copy(color = CinematicTokens.TextPrimary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = (if (strong) "Supported pattern" else "Candidate hypothesis") +
                        " · ${percent(cond.confidence)} confidence · ${cond.distinctAnimeCount} anime",
                    style = CinematicTokens.BodySmallStyle.copy(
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
        AnimatedVisibility(
            visible = expanded,
            enter =
            if (motion) {
                fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                    expandVertically(tween(CinematicTokens.DurationExpandCollapseMs))
            } else {
                EnterTransition.None
            },
            exit =
            if (motion) {
                fadeOut(tween(CinematicTokens.DurationFastMs)) +
                    shrinkVertically(tween(CinematicTokens.DurationExpandCollapseMs))
            } else {
                ExitTransition.None
            },
        ) {
            if (spoilerHidden) {
                CinematicTextButton(
                    text = "Reveal spoiler-sensitive pattern",
                    onClick = { spoilerRevealed = true },
                    contentColor = CinematicTokens.AccentGoldText,
                )
            } else {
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
                    LabeledLine(
                        "Note",
                        "Observed together in your history; this is not proof that one causes the other.",
                    )
                }
            }
        }
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

@Composable
private fun CharacterRow(char: CharacterPreference) {
    var expanded by rememberSaveable(char.characterId) { mutableStateOf(false) }
    var spoilerRevealed by rememberSaveable(char.characterId) { mutableStateOf(false) }
    val motion = cinematicMotionEnabled()
    val spoilerHidden = char.explanation.containsSpoilers && !spoilerRevealed
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable { expanded = !expanded }
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (spoilerHidden) "Spoiler-sensitive character" else char.characterName,
                    style = CinematicTokens.BodyLargeStyle.copy(color = CinematicTokens.TextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${char.role.name.lowercase(Locale.ROOT).replaceFirstChar(Char::titlecase)} · " +
                        "${char.confidenceCategory.display()} confidence",
                    style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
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
        AnimatedVisibility(
            visible = expanded,
            enter =
            if (motion) {
                fadeIn(tween(CinematicTokens.DurationExpandCollapseMs)) +
                    expandVertically(tween(CinematicTokens.DurationExpandCollapseMs))
            } else {
                EnterTransition.None
            },
            exit =
            if (motion) {
                fadeOut(tween(CinematicTokens.DurationFastMs)) +
                    shrinkVertically(tween(CinematicTokens.DurationExpandCollapseMs))
            } else {
                ExitTransition.None
            },
        ) {
            if (spoilerHidden) {
                CinematicTextButton(
                    text = "Reveal spoiler-sensitive character",
                    onClick = { spoilerRevealed = true },
                    contentColor = CinematicTokens.AccentGoldText,
                )
            } else {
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
                        style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
                    )
                }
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
                text = "Long-term: " +
                    snapshot.topLongTermFeatureIds
                        .take(5)
                        .joinToString(", ") { registry.getById(it)?.displayName ?: it },
                style = MaterialTheme.typography.bodySmall.copy(color = CinematicTokens.TextPrimary),
            )
        }
        if (snapshot.topRecentFeatureIds.isNotEmpty()) {
            Text(
                text = "Recent: " +
                    snapshot.topRecentFeatureIds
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
internal fun InferredEmptyState(onReset: () -> Unit) {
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
            text = "Not enough evidence yet",
            style = CinematicTokens.SectionHeadingStyle.copy(color = CinematicTokens.TextPrimary),
            modifier = Modifier.padding(top = 12.dp),
            textAlign = TextAlign.Center,
        )
        Text(
            text = "There is not enough recorded activity to identify reliable patterns yet. " +
                "Your explicit preferences are still applied to recommendations. Unknown traits stay unknown, never " +
                "disliked.",
            style = CinematicTokens.BodyMediumStyle.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.padding(top = 8.dp),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        CinematicTextButton(
            text = "Reset inferred profile",
            onClick = onReset,
            contentColor = CinematicTokens.AccentGoldText,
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
            style = CinematicTokens.SectionHeadingStyle.copy(
                color = CinematicTokens.TextPrimary,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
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
internal fun <T> SegmentedChoice(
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
        Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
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
                        .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(value) }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) CinematicTokens.OnAccent else CinematicTokens.TextSecondary,
                        ),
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
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    color = if (enabled) CinematicTokens.TextPrimary else CinematicTokens.TextSecondary,
                ),
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(
                    color = if (enabled) {
                        CinematicTokens.TextSecondary
                    } else {
                        CinematicTokens.TextSecondary.copy(
                            alpha =
                            0.7f,
                        )
                    },
                ),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = null,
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
            style = CinematicTokens.BodyLargeStyle.copy(color = CinematicTokens.TextPrimary),
        )
        Text(
            text = subtitle,
            style = CinematicTokens.BodySmallStyle.copy(color = CinematicTokens.TextSecondary),
            modifier = Modifier.padding(top = 2.dp),
        )
        OutlinedTextField(
            value = value,
            onValueChange = {
                value = it
                preference.set(it)
            },
            singleLine = true,
            placeholder = { Text(placeholder) },
            shape = CinematicTokens.ShapeGroupedSurface,
            colors = cinematicOutlinedTextFieldColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        )
    }
}

@Composable
private fun DimensionHeader(
    dimension: TaxonomyDimension,
    count: Int,
    selectedCount: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .clickable(onClick = onToggle)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = dimension.display(),
            style = CinematicTokens.AnimeTitleMediumStyle.copy(color = CinematicTokens.TextPrimary),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = if (selectedCount > 0) "$selectedCount selected · $count" else count.toString(),
            style = CinematicTokens.MetadataStyle.copy(
                color = if (selectedCount > 0) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
                fontFeatureSettings = "tnum",
            ),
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
internal fun FeaturePreferenceRow(
    feature: tachiyomi.domain.contentsense.model.TaxonomyFeature,
    polarity: ExplicitPreferencePolarity?,
    onPolarity: (ExplicitPreferencePolarity?) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = feature.displayName,
                style = CinematicTokens.BodyLargeStyle.copy(color = CinematicTokens.TextPrimary),
                modifier = Modifier.weight(1f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (feature.isSpoilerSensitive) {
                Text(
                    text = "Spoiler-prone",
                    style = CinematicTokens.MetadataStyle.copy(color = CinematicTokens.TextSecondary),
                )
            }
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PolarityChip(
                label = "Like",
                symbol = "♥",
                selected = polarity == ExplicitPreferencePolarity.PREFERRED,
                tone = PolarityTone.POSITIVE,
                onClick = { onPolarity(ExplicitPreferencePolarity.PREFERRED) },
            )
            PolarityChip(
                label = "Dislike",
                symbol = "−",
                selected = polarity == ExplicitPreferencePolarity.DISLIKED,
                tone = PolarityTone.NEGATIVE,
                onClick = { onPolarity(ExplicitPreferencePolarity.DISLIKED) },
            )
            PolarityChip(
                label = "Exclude",
                symbol = "⊘",
                selected = polarity == ExplicitPreferencePolarity.HARD_EXCLUDED,
                tone = PolarityTone.EXCLUDED,
                onClick = { onPolarity(ExplicitPreferencePolarity.HARD_EXCLUDED) },
            )
        }
        if (polarity != null) {
            CorrectionAction("Clear explicit preference", enabled = true) { onPolarity(null) }
        }
    }
    HorizontalDivider(color = CinematicTokens.Divider, modifier = Modifier.padding(horizontal = 20.dp))
}

private enum class PolarityTone { POSITIVE, NEGATIVE, EXCLUDED }

@Composable
private fun PolarityChip(
    label: String,
    symbol: String,
    selected: Boolean,
    tone: PolarityTone,
    onClick: () -> Unit,
) {
    val bg = when {
        selected && tone == PolarityTone.POSITIVE -> CinematicTokens.AccentGold
        selected && tone == PolarityTone.EXCLUDED -> CinematicTokens.ErrorContainer
        selected -> CinematicTokens.ElevatedGraphite
        else -> Color.Transparent
    }
    val fg = when {
        selected && tone == PolarityTone.POSITIVE -> CinematicTokens.OnAccent
        selected && tone == PolarityTone.EXCLUDED -> CinematicTokens.Error
        selected -> CinematicTokens.TextPrimary
        else -> CinematicTokens.TextSecondary
    }
    val borderColor = when {
        selected && tone == PolarityTone.POSITIVE -> CinematicTokens.AccentGold
        selected && tone == PolarityTone.EXCLUDED -> CinematicTokens.Error
        selected -> CinematicTokens.Warning
        else -> CinematicTokens.Divider
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .heightIn(min = CinematicTokens.ControlTouchTarget)
            .clip(RoundedCornerShape(12.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = if (selected) "$symbol $label ✓" else "$symbol $label",
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = fg,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
            )
        }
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
    val polarityLabel = if (clamped >= 0f) "Positive" else "Negative"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .padding(end = 8.dp)
            .semantics { contentDescription = "$polarityLabel affinity ${signed(affinity)}" },
    ) {
        Text(
            text = signed(affinity),
            style = CinematicTokens.MetadataStyle.copy(
                color = if (clamped >= 0f) CinematicTokens.AccentGoldText else CinematicTokens.Error,
                fontFeatureSettings = "tnum",
            ),
        )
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
}

@Composable
private fun CorrectionAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    CinematicTextButton(
        text = label,
        onClick = onClick,
        enabled = enabled,
        contentColor = if (enabled) CinematicTokens.AccentGoldText else CinematicTokens.TextSecondary,
    )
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

internal fun statusLabel(status: PreferenceStatus): String = when (status) {
    PreferenceStatus.UNKNOWN -> "Unknown"
    PreferenceStatus.WEAK_POSITIVE -> "Mild interest"
    PreferenceStatus.STRONG_POSITIVE -> "Strong interest"
    PreferenceStatus.WEAK_NEGATIVE -> "Mildly negative"
    PreferenceStatus.STRONG_NEGATIVE -> "Strongly negative"
    PreferenceStatus.CONFLICTED -> "Conflicted"
    PreferenceStatus.EXPLICIT -> "Explicit"
}

private fun engineModeLabel(
    mode: TasteRankEngineMode,
    activeArtifact: SerializedModelArtifact? = null,
): String = when (mode) {
    TasteRankEngineMode.ORIGINAL_LEGACY -> "Legacy local engine"
    TasteRankEngineMode.TASTERANK_STATISTICAL -> "TasteRank statistical"
    TasteRankEngineMode.SHADOW_EVALUATION -> "Shadow evaluation (TasteRank vs legacy)"
    TasteRankEngineMode.TASTERANK_LEARNED -> when (activeArtifact?.modelKind) {
        "DEEP_MLP" -> "TasteRank Deep AI"
        "MLP" -> "TasteRank MLP"
        "LINEAR" -> "TasteRank Linear AI"
        else -> "TasteRank AI (collecting signals)"
    }
}

private fun percent(value: Float): String = "${(value.coerceIn(0f, 1f) * 100).roundToInt()}%"

private fun signed(value: Float): String {
    val v = (value * 100).roundToInt() / 100f
    return if (v > 0f) "+$v" else v.toString()
}

private fun decimal(value: Float): String = ((value * 10).roundToInt() / 10f).toString()

@Volatile
private var cachedTimestampFormat: Triple<Locale, ZoneId, DateTimeFormatter>? = null

private fun timestampFormatter(): DateTimeFormatter {
    val locale = Locale.getDefault()
    val zone = ZoneId.systemDefault()
    val cached = cachedTimestampFormat
    if (cached != null && cached.first == locale && cached.second == zone) {
        return cached.third
    }
    return DateTimeFormatter.ofPattern("MMM d, yyyy", locale)
        .withZone(zone)
        .also { cachedTimestampFormat = Triple(locale, zone, it) }
}

private fun formatTimestamp(utcMs: Long): String {
    if (utcMs <= 0L) return "never"
    return timestampFormatter().format(Instant.ofEpochMilli(utcMs))
}

@androidx.compose.ui.tooling.preview.Preview(name = "Watching preferences", widthDp = 360, heightDp = 420)
@androidx.compose.ui.tooling.preview.Preview(
    name = "Watching preferences large text",
    widthDp = 360,
    heightDp = 420,
    fontScale = 1.6f,
)
@Composable
private fun WatchingPreferencesPreview() {
    MaterialTheme {
        Column(Modifier.fillMaxSize().background(CinematicTokens.Canvas)) {
            SectionHeader("Watching preferences", "Sample preferences for preview")
            SettingLabel("Preferred stream language")
            SegmentedChoice(
                options = listOf("Dub" to "Dub", "Sub" to "Sub", "Other" to "Other"),
                selected = "Sub",
                onSelect = {},
            )
            PersonalizationLink("Content preferences", "Explicit likes, dislikes and exclusions") {}
        }
    }
}

internal suspend fun resolvePreferredSourceLabel(
    extensionManager: AnimeExtensionManager?,
    ytieRepository: YtieEventRepository?,
    ytiePreferences: YtiePreferences?,
    sourcePreferences: SourcePreferences,
): String? {
    if (ytieRepository == null || extensionManager == null) return null
    if (ytiePreferences?.enabled()?.get() == false) return null
    val stats = runCatching { ytieRepository.getSuccessfulSourceUsageStats() }.getOrDefault(emptyList())
    val ranked = AdaptiveSourceSelector.rankCandidates(
        installedExtensions = extensionManager.installedExtensionsFlow.value,
        usageStats = stats,
        disabledSources = sourcePreferences.disabledAnimeSources().get(),
        enabledLanguages = sourcePreferences.enabledLanguages().get(),
        showNsfwSource = sourcePreferences.showNsfwSource().get(),
    )
    val top = ranked.firstOrNull() ?: return null
    return if (top.extensionName.isNotBlank() && top.extensionName != top.source.name) {
        "${top.extensionName} (${top.source.name})"
    } else {
        top.source.name
    }
}

internal suspend fun resolvePreferredMangaSourceLabel(
    extensionManager: eu.kanade.tachiyomi.extension.manga.MangaExtensionManager?,
    readingStore: ReadingStore?,
    sourcePreferences: SourcePreferences,
): String? {
    if (readingStore == null || extensionManager == null) return null
    val stats = runCatching { readingStore.successfulSourceUsageStats() }.getOrDefault(emptyList())
    val ranked = eu.kanade.tachiyomi.ui.entries.manga.MangaAdaptiveSourceSelector.rankCandidates(
        installedExtensions = extensionManager.installedExtensionsFlow.value,
        usageStats = stats,
        disabledSources = sourcePreferences.disabledMangaSources().get(),
        enabledLanguages = sourcePreferences.mangaLanguages().get(),
        showNsfwSource = sourcePreferences.showNsfwSource().get(),
    )
    val top = ranked.firstOrNull() ?: return null
    return if (top.extensionName.isNotBlank() && top.extensionName != top.source.name) {
        "${top.extensionName} (${top.source.name})"
    } else {
        top.source.name
    }
}

@Immutable
internal data class MangaTasteSummary(
    val observationCount: Int = 0,
    val likedMangaCount: Int = 0,
    val dislikedMangaCount: Int = 0,
    val topFeatures: ImmutableList<String> = persistentListOf(),
)

internal suspend fun loadMangaTasteSummary(
    store: ReadingStore,
    feedbackRecords: Collection<FeedbackRecord>,
    projection: MediaTaste?,
): MangaTasteSummary {
    val observations = runCatching { store.events(-1).size }.getOrDefault(0)
    val validMangaFeedback = feedbackRecords.filter { it.target.isManga && it.target.isValid() }
    val likedCount = validMangaFeedback.count { it.reaction == Reaction.LIKE }
    val dislikedCount = validMangaFeedback.count { it.reaction == Reaction.DISLIKE }
    val profile = projection?.profile
    val explicitNames = profile?.explicitPreferences?.preferredFeatureIds.orEmpty()
        .mapNotNull { id -> ContentTaxonomyRegistry.getById(id)?.takeIf { !it.isSpoilerSensitive }?.displayName }
    val inferredNames = profile?.featurePreferences?.values.orEmpty()
        .filter {
            it.longTermAffinity > 0f &&
                it.status in setOf(
                    PreferenceStatus.WEAK_POSITIVE,
                    PreferenceStatus.STRONG_POSITIVE,
                    PreferenceStatus.EXPLICIT,
                ) &&
                !it.isSpoilerSensitive &&
                !it.explanation.containsSpoilers
        }
        .sortedByDescending { it.longTermAffinity * it.confidence }
        .map { it.displayName }
    val topFeatures = (explicitNames + inferredNames).distinct().take(5).toImmutableList()
    return MangaTasteSummary(
        observationCount = observations,
        likedMangaCount = likedCount,
        dislikedMangaCount = dislikedCount,
        topFeatures = topFeatures,
    )
}

@Composable
internal fun ReadingPreferences(
    sourcePreferences: SourcePreferences = remember { Injekt.get() },
    mangaExtensionManager: eu.kanade.tachiyomi.extension.manga.MangaExtensionManager? = remember {
        runCatching { Injekt.get<eu.kanade.tachiyomi.extension.manga.MangaExtensionManager>() }.getOrNull()
    },
    store: ReadingStore = remember { Injekt.get() },
    recommendationPreferences: RecommendationPreferences? = remember {
        runCatching { Injekt.get<RecommendationPreferences>() }.getOrNull()
    },
    feedbackRepository: FeedbackRepository? = remember {
        runCatching { Injekt.get<FeedbackRepository>() }.getOrNull()
    },
    playerPreferences: PlayerPreferences? = remember {
        runCatching { Injekt.get<PlayerPreferences>() }.getOrNull()
    },
    contentPadding: PaddingValues = PaddingValues(
        start = CinematicTokens.OuterMarginPhone,
        end = CinematicTokens.OuterMarginPhone,
        top = 18.dp,
        bottom = 32.dp,
    ),
) {
    val navigator = LocalNavigator.currentOrThrow
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val recording by store.prefs.reading().collectPrefAsState()
    val transfer by store.prefs.transfer().collectPrefAsState()
    val showReasonsPref = remember(recommendationPreferences) { recommendationPreferences?.showPersonalizedReasons() }
    val showReasons by (showReasonsPref?.changes() ?: kotlinx.coroutines.flow.flowOf(true))
        .collectAsState(initial = showReasonsPref?.get() ?: true)
    val feedbackState by (feedbackRepository?.state ?: kotlinx.coroutines.flow.flowOf(null))
        .collectAsState(initial = feedbackRepository?.state?.value)
    val autoSelectPreferredMangaSource by sourcePreferences.autoSelectPreferredMangaSource().collectPrefAsState()
    val revision by store.revision.collectAsState()
    var preferredMangaSourceLabel by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(revision, autoSelectPreferredMangaSource) {
        preferredMangaSourceLabel = withContext(Dispatchers.IO) {
            resolvePreferredMangaSourceLabel(
                extensionManager = mangaExtensionManager,
                readingStore = store,
                sourcePreferences = sourcePreferences,
            )
        }
    }
    var diagnosticsExpanded by rememberSaveable { mutableStateOf(false) }
    var target by rememberSaveable { mutableStateOf(TasteScope.MANGA) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable { mutableStateOf<TaxonomyDimension?>(null) }
    var choices by remember { mutableStateOf<Map<TasteScope, Map<String, String>>>(emptyMap()) }
    var projection by remember { mutableStateOf<MediaTaste?>(null) }
    var summary by remember { mutableStateOf(MangaTasteSummary()) }
    var works by remember { mutableStateOf(emptyList<String>()) }
    var showWorks by rememberSaveable { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    LaunchedEffect(revision, recording, transfer, feedbackState, showWorks) {
        val loadedChoices = withContext(Dispatchers.IO) { store.choices() }
        val loadedProjection = withContext(Dispatchers.Default) { store.project() }
        val loadedSummary = withContext(Dispatchers.IO) {
            loadMangaTasteSummary(
                store = store,
                feedbackRecords = feedbackState?.document?.records?.values.orEmpty(),
                projection = loadedProjection,
            )
        }
        choices = loadedChoices
        projection = loadedProjection
        summary = loadedSummary
        if (showWorks) works = withContext(Dispatchers.IO) { store.events(-1).map { it.work }.distinct() }
    }
    val allMangaFeatures = remember {
        ContentTaxonomyRegistry.allFeatures().filter { !it.isSpoilerSensitive }
    }
    val groupedFeatures = remember(target, allMangaFeatures) {
        allMangaFeatures
            .filter { target == TasteScope.MANGA || transferable(it.id) }
            .groupBy { it.dimension }
    }
    val export = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                status = runCatching {
                    withContext(Dispatchers.IO) {
                        val data = store.export()
                        checkNotNull(
                            context.contentResolver.openOutputStream(
                                uri,
                                "wt",
                            ),
                        ).bufferedWriter().use { it.write(data) }
                    }
                    "Reading data exported"
                }.getOrDefault("Export failed")
            }
        }
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "manga_taste_overview", contentType = "overview") {
            TasteOverviewCard(
                state = TasteOverviewState(
                    title = "Manga Taste",
                    isActive = recording,
                    likedCount = summary.likedMangaCount,
                    dislikedCount = summary.dislikedMangaCount,
                    topGenres = summary.topFeatures,
                ),
            )
        }

        item(key = "manga_controls", contentType = "controls") {
            ControlsGroupCard(privacyNote = "Stored on this device only") {
                CardSwitchRow(
                    title = "Learn from reading history",
                    subtitle = "Personalize Manga Home and Explore using local reading signals. Incognito is skipped.",
                    checked = recording,
                    onCheckedChange = store::setRecording,
                )
                CardHairlineDivider()
                CardSwitchRow(
                    title = "Use anime taste for manga",
                    subtitle = if (recording) {
                        "Blend your local anime taste into manga recommendations on this device."
                    } else {
                        "Turn on reading history to use your anime taste for manga."
                    },
                    checked = transfer,
                    enabled = recording,
                    onCheckedChange = store::setTransfer,
                )
                if (showReasonsPref != null) {
                    CardHairlineDivider()
                    CardSwitchRow(
                        title = "Show personalized reasons",
                        subtitle = "Explain why titles are recommended across Home and Explore.",
                        checked = showReasons,
                        onCheckedChange = { showReasonsPref.set(it) },
                    )
                }
            }
        }

        item(key = "manga_diagnostics", contentType = "diagnostics") {
            DiagnosticsExpandableCard(
                expanded = diagnosticsExpanded,
                onToggle = { diagnosticsExpanded = !diagnosticsExpanded },
                subtitle = "Reading counts, sources, and local data tools",
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DiagnosticsMetricRow("Reading observations", summary.observationCount.toString())
                    DiagnosticsMetricRow("Liked manga", summary.likedMangaCount.toString())
                    DiagnosticsMetricRow("Disliked manga", summary.dislikedMangaCount.toString())
                    Text(
                        text = if (summary.topFeatures.isNotEmpty()) {
                            "Top genres & tags: ${summary.topFeatures.joinToString(" · ")}"
                        } else {
                            "No patterns yet. Read chapters or rate manga to build your profile."
                        },
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                CardHairlineDivider()
                val mangaAutoSourceSubtitle = if (preferredMangaSourceLabel != null) {
                    "Prefer compatible sources based on your successful reading history. Current preferred: " +
                        "$preferredMangaSourceLabel"
                } else {
                    "Prefer compatible sources based on your successful reading history."
                }
                CardSwitchRow(
                    title = "Automatically select preferred manga source",
                    subtitle = mangaAutoSourceSubtitle,
                    checked = autoSelectPreferredMangaSource,
                    onCheckedChange = { sourcePreferences.autoSelectPreferredMangaSource().set(it) },
                )
                CardHairlineDivider()
                CardLinkRow("Reader settings", "Reading mode and page controls") {
                    navigator.push(eu.kanade.presentation.more.settings.screen.SettingsReaderScreen)
                }
                CardHairlineDivider()
                CardLinkRow("Export reading data", "All retained observations and local manga and shared choices") {
                    export.launch("yakusoku-reading.json")
                }
                if (status.isNotEmpty()) {
                    Text(
                        text = status,
                        style = CinematicTokens.BodySmallStyle,
                        color = CinematicTokens.AccentGoldText,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                }
                CardHairlineDivider()
                CardLinkRow("Delete by title", "Remove observations for one source edition") {
                    showWorks = !showWorks
                }
                CardHairlineDivider()
                CardLinkRow("Delete reading activity", "Keep explicit choices, corrections, library and progress") {
                    confirm = "activity"
                }
            }
        }

        if (diagnosticsExpanded && showWorks) {
            if (works.isEmpty()) {
                item(key = "manga_works_empty", contentType = "empty") {
                    InlineEmptyState("No recorded titles")
                }
            } else {
                items(works, key = { "work-$it" }, contentType = { "work_row" }) { work ->
                    val id = work.split(':')[2].toLong()
                    val manga by androidx.compose.runtime.produceState<
                        tachiyomi.domain.entries.manga.model
                            .Manga?,
                        >(null, work) {
                        value =
                            Injekt.get<tachiyomi.domain.entries.manga.interactor.GetManga>()
                                .await(id)?.takeIf { it.readingKey() == work }
                    }
                    Surface(
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeGroupedSurface,
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                    ) {
                        CardLinkRow(
                            title = manga?.title ?: "Local record $id",
                            subtitle = "Source ${work.split(':')[1]} · Delete observations",
                        ) { confirm = work }
                    }
                }
            }
        }

        if (diagnosticsExpanded) {
            item(key = "manga_traits_header", contentType = "traits_header") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "EXPLICIT TRAIT PREFERENCES",
                        style = CinematicTokens.OverlineStyle,
                        color = CinematicTokens.AccentGold,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    SegmentedChoice(listOf(TasteScope.MANGA to "Manga", TasteScope.SHARED to "Shared"), target) {
                        target = it
                        expanded = null
                    }
                    if (target == TasteScope.SHARED && !transfer) {
                        Text(
                            text = "Shared choices are inactive until you combine tastes.",
                            style = CinematicTokens.BodySmallStyle,
                            color = CinematicTokens.TextSecondary,
                        )
                    }
                }
            }
            val selected = choices[target].orEmpty()
            val rejected = choices[TasteScope.MANGA_REJECTION].orEmpty()
            groupedFeatures.forEach { (dimension, group) ->
                item(key = "manga-dim-${dimension.name}", contentType = "dimension_header") {
                    Surface(
                        color = CinematicTokens.Surface,
                        shape = CinematicTokens.ShapeCard,
                        border = BorderStroke(1.dp, CinematicTokens.Divider),
                    ) {
                        DimensionHeader(
                            dimension,
                            group.size,
                            group.count { it.id in selected },
                            expanded == dimension,
                        ) {
                            expanded = if (expanded == dimension) null else dimension
                        }
                    }
                }
                if (expanded == dimension) {
                    items(group, key = { "manga-feat-${it.id}" }, contentType = { "feature_row" }) { feature ->
                        val id = feature.id
                        val polarity = selected[id]?.let { ExplicitPreferencePolarity.valueOf(it) }
                        Surface(
                            color = CinematicTokens.Surface,
                            shape = CinematicTokens.ShapeCard,
                            border = BorderStroke(1.dp, CinematicTokens.Divider),
                        ) {
                            Column {
                                FeaturePreferenceRow(feature, polarity) { value ->
                                    val destination = target
                                    scope.launch { store.choose(destination, id, value?.name) }
                                }
                                if (target == TasteScope.MANGA) {
                                    val taste = projection
                                    val evidence = taste?.profile?.featurePreferences?.get(id)
                                    if (taste != null && id in taste.shared) SettingLabel("Shared choice applies")
                                    if (taste != null && evidence != null) {
                                        val origin =
                                            if (id in
                                                taste
                                                    .transferred
                                            ) {
                                                "Transferred from anime"
                                            } else {
                                                "Manga · ${evidence.originKind.name.lowercase()}"
                                            }
                                        LabeledLine(
                                            origin,
                                            "Affinity ${evidence.affinity} · Confidence ${evidence.confidence}",
                                        )
                                        SettingLabel("${evidence.distinctAnimeCount} supporting works")
                                    }
                                    if (id in rejected || evidence != null && evidence.distinctAnimeCount > 0) {
                                        CorrectionAction(
                                            if (id in rejected) {
                                                "Clear inferred " +
                                                    "correction"
                                            } else {
                                                "Reject inference"
                                            },
                                            true,
                                        ) {
                                            scope.launch {
                                                store.choose(
                                                    TasteScope.MANGA_REJECTION,
                                                    id,
                                                    if (id in rejected) null else System.currentTimeMillis().toString(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "manga_danger_zone", contentType = "danger_zone") {
            TasteDangerZoneCard(
                actionLabel = "Reset manga taste data",
                helperText = "Clears manga reading data and choices only. Anime taste is unaffected.",
                onClick = { confirm = "reset" },
            )
        }
    }
    confirm?.let { action ->
        KineticDialog(
            onDismissRequest = { confirm = null },
            title = if (action == "reset") "Reset manga taste data?" else "Delete reading activity?",
            icon = Icons.Outlined.DeleteOutline,
            message = when (action) {
                "reset" ->
                    "Remove all local reading observations, manga choices, corrections, and shared choices. Anime " +
                        "taste data, anime viewing history, anime consent, and anime feedback remain untouched."
                "activity" -> "Remove all reading observations. Choices, corrections, library and progress stay."
                else -> "Remove this edition’s observations. Choices, corrections, library and progress stay."
            },
            confirmText = if (action == "reset") "Reset" else "Delete",
            onConfirm = {
                confirm = null
                scope.launch { store.delete(action.takeIf { it.startsWith("manga:") }, action == "reset") }
            },
            isDestructive = true,
        )
    }
}
