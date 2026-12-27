package eu.kanade.presentation.more.settings.screen.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import dev.icerock.moko.resources.StringResource
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.more.settings.screen.SettingsSearchScreen
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.more.settings.screen.player.custombutton.PlayerSettingsCustomButtonScreen
import eu.kanade.presentation.more.settings.screen.player.editor.PlayerSettingsEditorScreen
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.player.settings.AudioPreferences
import eu.kanade.tachiyomi.ui.player.settings.DecoderPreferences
import eu.kanade.tachiyomi.ui.player.settings.PlayerPreferences
import kotlinx.collections.immutable.persistentListOf
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.util.Locale
import java.util.MissingResourceException
import kotlin.math.roundToInt
import cafe.adriel.voyager.core.screen.Screen as VoyagerScreen

internal fun formatHwDecodeLabel(tryHwDecoding: Boolean): String =
    if (tryHwDecoding) "HW Decode: On" else "HW Decode: Off"

internal fun formatPlayerSpeedLabel(speed: Float): String {
    val safeSpeed = if (speed.isFinite() && speed > 0f) speed else 1f
    val roundedHundredths = (safeSpeed * 100f).roundToInt()
    val formatted = if (roundedHundredths % 10 == 0) {
        String.format(Locale.US, "%.1f", safeSpeed)
    } else {
        String.format(Locale.US, "%.2f", safeSpeed).trimEnd('0')
    }
    return "Speed: ${formatted}x"
}

internal fun formatPreferredAudioLabel(rawLanguages: String): String? {
    val codes = rawLanguages
        .split(",")
        .map(String::trim)
        .filter(String::isNotEmpty)
    if (codes.isEmpty()) return null
    val labels = codes.map(::resolveLanguageDisplayName)
    return "Audio: ${labels.joinToString(", ")}"
}

private fun resolveLanguageDisplayName(code: String): String {
    val normalized = code.lowercase(Locale.ROOT)
    val directLocale = Locale.forLanguageTag(normalized)
    val directName = directLocale.getDisplayLanguage(Locale.ENGLISH)
    if (directName.isNotBlank() && !directName.equals(normalized, ignoreCase = true)) {
        return directName
    }
    val isoMatch = Locale.getISOLanguages().firstOrNull { iso2 ->
        try {
            Locale.forLanguageTag(iso2).isO3Language.equals(normalized, ignoreCase = true)
        } catch (_: MissingResourceException) {
            false
        }
    }
    if (isoMatch != null) {
        val matchedName = Locale.forLanguageTag(isoMatch).getDisplayLanguage(Locale.ENGLISH)
        if (matchedName.isNotBlank() && !matchedName.equals(isoMatch, ignoreCase = true)) {
            return matchedName
        }
    }
    return code.uppercase(Locale.ENGLISH)
}

class PlayerSettingsMainScreen(private val mainSettings: Boolean) : Screen() {
    @Composable
    override fun Content() {
        Content(twoPane = false)
    }

    @Composable
    fun Content(twoPane: Boolean) {
        val navigator = LocalNavigator.currentOrThrow
        val backPress = LocalBackPress.currentOrThrow
        val playerPreferences = remember { Injekt.get<PlayerPreferences>() }
        val decoderPreferences = remember { Injekt.get<DecoderPreferences>() }
        val audioPreferences = remember { Injekt.get<AudioPreferences>() }

        val tryHwDecoding by remember(decoderPreferences) {
            decoderPreferences.tryHWDecoding()
        }.collectAsState()
        val playerSpeed by remember(playerPreferences) {
            playerPreferences.playerSpeed()
        }.collectAsState()
        val preferredAudioLanguages by remember(audioPreferences) {
            audioPreferences.preferredAudioLanguages()
        }.collectAsState()

        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()
        val topBarState = rememberTopAppBarState()

        Scaffold(
            topBarScrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(topBarState),
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(
                        if (mainSettings) {
                            AYMR.strings.label_player
                        } else {
                            AYMR.strings.label_player_settings
                        },
                    ),
                    navigateUp = backPress::invoke,
                    actions = {
                        AppBarActions(
                            persistentListOf(
                                AppBar.Action(
                                    title = stringResource(MR.strings.action_search),
                                    icon = Icons.Outlined.Search,
                                    onClick = { navigator.navigate(SettingsSearchScreen(true), twoPane) },
                                ),
                            ),
                        )
                    },
                    scrollBehavior = scrollBehavior,
                )
            },
            containerColor = colors.canvas,
            content = { contentPadding ->
                val listState = rememberLazyListState()
                val activeScreenClass = if (twoPane) {
                    navigator.items.firstOrNull()?.let { it::class }
                } else {
                    null
                }
                val selectedSectionIndex = if (twoPane && activeScreenClass != null) {
                    sections.indexOfFirst { section ->
                        section.items.any { it.screen::class == activeScreenClass }
                    }.also { index ->
                        LaunchedEffect(index) {
                            if (index <= 0) return@LaunchedEffect
                            listState.scrollToItem(index + 1)
                            topBarState.contentOffset = topBarState.heightOffsetLimit
                        }
                    }
                } else {
                    -1
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.canvas),
                    contentAlignment = if (twoPane) Alignment.TopStart else Alignment.TopCenter,
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!twoPane && maxWidth != Dp.Unspecified) {
                                    Modifier.widthIn(max = maxWidth)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(contentPadding),
                        contentPadding = PaddingValues(
                            horizontal = CinematicTokens.OuterMarginPhone,
                            vertical = 12.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        item(key = "overview") {
                            PlayerOverviewCard(
                                tryHwDecoding = tryHwDecoding,
                                playerSpeed = playerSpeed,
                                preferredAudioLanguages = preferredAudioLanguages,
                                onOpenInternalPlayer = {
                                    navigator.navigate(PlayerSettingsPlayerScreen, twoPane)
                                },
                                onOpenSubtitles = {
                                    navigator.navigate(PlayerSettingsSubtitleScreen, twoPane)
                                },
                            )
                        }

                        itemsIndexed(
                            items = sections,
                            key = { _, section -> section.titleRes.resourceId },
                        ) { sectionIndex, section ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PlayerSectionLabel(stringResource(section.titleRes))
                                SettingsGroup {
                                    section.items.forEachIndexed { itemIndex, item ->
                                        val isSelected = twoPane &&
                                            sectionIndex == selectedSectionIndex &&
                                            item.screen::class == activeScreenClass
                                        PlayerSettingsRow(
                                            title = stringResource(item.titleRes),
                                            subtitle = item.formatSubtitle(),
                                            icon = item.icon,
                                            selected = isSelected,
                                            onClick = { navigator.navigate(item.screen, twoPane) },
                                        )
                                        if (itemIndex < section.items.lastIndex) {
                                            SettingsRowDivider()
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "bottom_spacer") {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            },
        )
    }

    private fun Navigator.navigate(screen: VoyagerScreen, twoPane: Boolean) {
        if (twoPane) replaceAll(screen) else push(screen)
    }

    private data class Section(
        val titleRes: StringResource,
        val items: List<Item>,
    )

    private data class Item(
        val titleRes: StringResource,
        val subtitleRes: StringResource? = null,
        val formatSubtitle: @Composable () -> String? = { subtitleRes?.let { stringResource(it) } },
        val icon: ImageVector,
        val screen: VoyagerScreen,
    )

    private val sections = listOf(
        Section(
            titleRes = AYMR.strings.player_settings_watching,
            items = listOf(
                Item(
                    titleRes = AYMR.strings.pref_player_internal,
                    subtitleRes = AYMR.strings.pref_player_internal_summary,
                    icon = Icons.Outlined.PlayCircleOutline,
                    screen = PlayerSettingsPlayerScreen,
                ),
                Item(
                    titleRes = AYMR.strings.pref_player_gestures,
                    subtitleRes = AYMR.strings.pref_player_gestures_summary,
                    icon = Icons.Outlined.Gesture,
                    screen = PlayerSettingsGesturesScreen,
                ),
                Item(
                    titleRes = MR.strings.label_sources,
                    formatSubtitle = { "Jellyfin & playback provider configuration" },
                    icon = Icons.Outlined.Dns,
                    screen = PlayerSettingsPlaybackScreen,
                ),
            ),
        ),
        Section(
            titleRes = AYMR.strings.player_settings_audio_and_subtitles,
            items = listOf(
                Item(
                    titleRes = AYMR.strings.pref_player_audio,
                    subtitleRes = AYMR.strings.pref_player_audio_summary,
                    icon = Icons.Outlined.Audiotrack,
                    screen = PlayerSettingsAudioScreen,
                ),
                Item(
                    titleRes = AYMR.strings.pref_player_subtitle,
                    subtitleRes = AYMR.strings.pref_player_subtitle_summary,
                    icon = Icons.Outlined.Subtitles,
                    screen = PlayerSettingsSubtitleScreen,
                ),
            ),
        ),
        Section(
            titleRes = AYMR.strings.player_settings_device_and_tools,
            items = listOf(
                Item(
                    titleRes = AYMR.strings.pref_player_decoder,
                    subtitleRes = AYMR.strings.pref_player_decoder_summary,
                    icon = Icons.Outlined.Memory,
                    screen = PlayerSettingsDecoderScreen,
                ),
                Item(
                    titleRes = AYMR.strings.pref_player_custom_button,
                    subtitleRes = AYMR.strings.pref_player_custom_button_summary,
                    icon = Icons.Outlined.Terminal,
                    screen = PlayerSettingsCustomButtonScreen,
                ),
                Item(
                    titleRes = AYMR.strings.pref_player_editor,
                    subtitleRes = AYMR.strings.pref_player_editor_summary,
                    icon = Icons.Outlined.EditNote,
                    screen = PlayerSettingsEditorScreen,
                ),
                Item(
                    titleRes = AYMR.strings.pref_player_advanced,
                    subtitleRes = AYMR.strings.pref_player_advanced_summary,
                    icon = Icons.Outlined.Code,
                    screen = PlayerSettingsAdvancedScreen,
                ),
            ),
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerOverviewCard(
    tryHwDecoding: Boolean,
    playerSpeed: Float,
    preferredAudioLanguages: String,
    onOpenInternalPlayer: () -> Unit,
    onOpenSubtitles: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val preferredAudioLabel = remember(preferredAudioLanguages) {
        formatPreferredAudioLabel(preferredAudioLanguages)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CinematicTokens.ShapeGroupedSurface,
        color = colors.surface,
        border = BorderStroke(1.dp, colors.divider),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlayerStatusPill(
                    text = formatHwDecodeLabel(tryHwDecoding),
                    highlighted = tryHwDecoding,
                )
                PlayerStatusPill(
                    text = formatPlayerSpeedLabel(playerSpeed),
                    highlighted = playerSpeed != 1f,
                )
                if (preferredAudioLabel != null) {
                    PlayerStatusPill(
                        text = preferredAudioLabel,
                        highlighted = true,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PlayerQuickActionChip(
                    label = stringResource(AYMR.strings.pref_player_internal),
                    icon = Icons.Outlined.PlayCircleOutline,
                    onClick = onOpenInternalPlayer,
                    modifier = Modifier.weight(1f),
                )
                PlayerQuickActionChip(
                    label = stringResource(AYMR.strings.pref_player_subtitle),
                    icon = Icons.Outlined.Subtitles,
                    onClick = onOpenSubtitles,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun PlayerStatusPill(
    text: String,
    highlighted: Boolean,
) {
    val colors = CinematicTheme.colors
    Surface(
        shape = CinematicTokens.ShapePill,
        color = if (highlighted) {
            colors.accent.copy(alpha = if (colors.isDark) 0.16f else 0.12f)
        } else {
            colors.elevatedSurface
        },
        border = BorderStroke(
            1.dp,
            if (highlighted) colors.accent.copy(alpha = 0.45f) else colors.divider,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (highlighted) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
            Text(
                text = text,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = if (highlighted) colors.accentText else colors.textPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlayerQuickActionChip(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = CinematicTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 42.dp)
            .cinematicCardAction(label = label, onClick = onClick),
        shape = CinematicTokens.ShapeMedium,
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = colors.accentText,
            )
            Text(
                text = label,
                style = CinematicTokens.LabelMediumStyle.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlayerSectionLabel(title: String) {
    Text(
        text = title,
        style = CinematicTokens.LabelMediumStyle.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = CinematicTheme.colors.accentText,
        modifier = Modifier
            .padding(top = 6.dp)
            .semantics { heading() },
    )
}

@Composable
private fun PlayerSettingsRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = CinematicTheme.colors
    val rowBackground = if (selected) colors.accent.copy(alpha = 0.12f) else Color.Transparent
    val iconContainerBackground = if (selected) colors.accent.copy(alpha = 0.12f) else colors.elevatedSurface
    val accentTint = if (selected) colors.accent else colors.textSecondary
    val titleColor = if (selected) colors.accent else colors.textPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBackground)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (selected) Modifier.semantics { this.selected = true } else Modifier)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(CinematicTokens.CompactIconSurface)
                .clip(CinematicTokens.ShapeSmall)
                .background(iconContainerBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(CinematicTokens.CompactIcon),
                tint = accentTint,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = CinematicTokens.TitleMediumStyle.copy(color = titleColor),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Outlined.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = accentTint,
        )
    }
}
