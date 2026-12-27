package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.presentation.more.settings.screen.account.SettingsActionRow
import eu.kanade.presentation.more.settings.screen.account.SettingsGroup
import eu.kanade.presentation.more.settings.screen.account.SettingsRowDivider
import eu.kanade.presentation.theme.CinematicTheme
import eu.kanade.presentation.theme.CinematicTokens
import eu.kanade.presentation.theme.cinematicCardAction
import eu.kanade.presentation.theme.cinematicSwitchColors
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.tachiyomi.extension.anime.AnimeExtensionManager
import eu.kanade.tachiyomi.extension.manga.MangaExtensionManager
import eu.kanade.tachiyomi.ui.browse.anime.extension.ExtensionHubScreen
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import mihon.core.designsystem.utils.recommendedContentMaxWidth
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal fun formatInstalledExtensionsSummary(animeCount: Int, mangaCount: Int): String = when {
    animeCount <= 0 && mangaCount <= 0 -> "No extensions installed yet"
    animeCount > 0 && mangaCount <= 0 -> "$animeCount anime installed"
    animeCount <= 0 && mangaCount > 0 -> "$mangaCount manga installed"
    else -> "$animeCount anime · $mangaCount manga installed"
}

internal fun formatNsfwStatusLabel(showNsfw: Boolean): String =
    if (showNsfw) "NSFW: Shown" else "NSFW: Hidden"

object SettingsBrowseScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.browse

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val onBackPressed: (() -> Unit)? = handleBack ?: navigator.takeIf { it.canPop }?.let {
            {
                it.pop()
                Unit
            }
        }

        val sourcePreferences = remember { Injekt.get<SourcePreferences>() }
        val animeExtensionManager = remember { Injekt.get<AnimeExtensionManager>() }
        val mangaExtensionManager = remember { Injekt.get<MangaExtensionManager>() }

        val animeExtensions by animeExtensionManager.installedExtensionsFlow.collectAsState()
        val mangaExtensions by mangaExtensionManager.installedExtensionsFlow.collectAsState()

        val autoSelectAnimePref = remember(sourcePreferences) { sourcePreferences.autoSelectPreferredAnimeSource() }
        val autoSelectMangaPref = remember(sourcePreferences) { sourcePreferences.autoSelectPreferredMangaSource() }
        val hideAnimeInLibraryPref = remember(sourcePreferences) { sourcePreferences.hideInAnimeLibraryItems() }
        val hideMangaInLibraryPref = remember(sourcePreferences) { sourcePreferences.hideInMangaLibraryItems() }
        val showNsfwPref = remember(sourcePreferences) { sourcePreferences.showNsfwSource() }

        val autoSelectAnime by autoSelectAnimePref.collectAsState()
        val autoSelectManga by autoSelectMangaPref.collectAsState()
        val hideAnimeInLibrary by hideAnimeInLibraryPref.collectAsState()
        val hideMangaInLibrary by hideMangaInLibraryPref.collectAsState()
        val showNsfw by showNsfwPref.collectAsState()

        var isAuthenticating by remember { mutableStateOf(false) }

        val colors = CinematicTheme.colors
        val maxWidth = recommendedContentMaxWidth()

        Scaffold(
            containerColor = colors.canvas,
            topBar = { scrollBehavior ->
                AppBar(
                    title = "Discovery",
                    navigateUp = onBackPressed,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.canvas),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
                        .padding(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = CinematicTokens.OuterMarginPhone, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    DiscoveryOverviewCard(
                        animeCount = animeExtensions.size,
                        mangaCount = mangaExtensions.size,
                        showNsfw = showNsfw,
                        onOpenAnimeExtensions = { navigator.push(ExtensionHubScreen(startManga = false)) },
                        onOpenMangaExtensions = { navigator.push(ExtensionHubScreen(startManga = true)) },
                    )

                    DiscoverySectionLabel("Extensions & Smart Sources")
                    SettingsGroup {
                        SettingsActionRow(
                            title = "Extension Hub",
                            description = "Manage repositories, recommended providers, and installed extensions",
                            icon = Icons.Outlined.Extension,
                            onClick = { navigator.push(ExtensionHubScreen()) },
                        )
                        SettingsRowDivider()
                        DiscoverySwitchRow(
                            title = "Auto-select preferred anime source",
                            subtitle = "Automatically use your most-used anime extension when opening titles",
                            icon = Icons.Outlined.AutoAwesome,
                            checked = autoSelectAnime,
                            onCheckedChange = { autoSelectAnimePref.set(it) },
                        )
                        SettingsRowDivider()
                        DiscoverySwitchRow(
                            title = "Auto-select preferred manga source",
                            subtitle = "Automatically use your most-used manga extension when opening titles",
                            icon = Icons.Outlined.AutoAwesome,
                            checked = autoSelectManga,
                            onCheckedChange = { autoSelectMangaPref.set(it) },
                        )
                    }

                    DiscoverySectionLabel("Source Catalogs")
                    SettingsGroup {
                        DiscoverySwitchRow(
                            title = "Hide anime already in library",
                            subtitle = "Filter out anime already in your library while browsing sources",
                            icon = Icons.Outlined.VisibilityOff,
                            checked = hideAnimeInLibrary,
                            onCheckedChange = { hideAnimeInLibraryPref.set(it) },
                        )
                        SettingsRowDivider()
                        DiscoverySwitchRow(
                            title = "Hide manga already in library",
                            subtitle = "Filter out manga already in your library while browsing sources",
                            icon = Icons.Outlined.VisibilityOff,
                            checked = hideMangaInLibrary,
                            onCheckedChange = { hideMangaInLibraryPref.set(it) },
                        )
                    }

                    DiscoverySectionLabel("Content Filtering")
                    SettingsGroup {
                        DiscoverySwitchRow(
                            title = "Show NSFW sources & extensions",
                            subtitle = stringResource(MR.strings.requires_app_restart),
                            icon = Icons.Outlined.Shield,
                            checked = showNsfw,
                            onCheckedChange = { newValue ->
                                if (!isAuthenticating) {
                                    scope.launch {
                                        isAuthenticating = true
                                        try {
                                            val authenticated = (context as? FragmentActivity)?.authenticate(
                                                title = context.stringResource(MR.strings.pref_category_nsfw_content),
                                            ) == true
                                            if (authenticated) {
                                                showNsfwPref.set(newValue)
                                            }
                                        } finally {
                                            isAuthenticating = false
                                        }
                                    }
                                }
                            },
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(16.dp),
                            tint = colors.textSecondary,
                        )
                        Text(
                            text = stringResource(MR.strings.parental_controls_info),
                            style = CinematicTokens.BodySmallStyle.copy(
                                color = colors.textSecondary,
                                lineHeight = 18.sp,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val navigator = LocalNavigator.currentOrThrow
        val sourcePreferences = remember { Injekt.get<SourcePreferences>() }

        return listOf(
            Preference.PreferenceGroup(
                title = "Extensions",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.TextPreference(
                        title = "Extension Hub",
                        subtitle = "Manage repositories, recommended providers, and installed extensions",
                        onClick = {
                            navigator.push(ExtensionHubScreen())
                        },
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.autoSelectPreferredAnimeSource(),
                        title = "Auto-select preferred anime source",
                        subtitle = "Automatically use your most-used anime extension when opening titles",
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.autoSelectPreferredMangaSource(),
                        title = "Auto-select preferred manga source",
                        subtitle = "Automatically use your most-used manga extension when opening titles",
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.label_sources),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInAnimeLibraryItems(),
                        title = stringResource(AYMR.strings.pref_hide_in_anime_library_items),
                    ),
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.hideInMangaLibraryItems(),
                        title = stringResource(AYMR.strings.pref_hide_in_manga_library_items),
                    ),
                ),
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_category_nsfw_content),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        preference = sourcePreferences.showNsfwSource(),
                        title = stringResource(MR.strings.pref_show_nsfw_source),
                        subtitle = stringResource(MR.strings.requires_app_restart),
                        onValueChanged = {
                            (context as? FragmentActivity)?.authenticate(
                                title = context.stringResource(MR.strings.pref_category_nsfw_content),
                            ) == true
                        },
                    ),
                    Preference.PreferenceItem.InfoPreference(
                        stringResource(MR.strings.parental_controls_info),
                    ),
                ),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoveryOverviewCard(
    animeCount: Int,
    mangaCount: Int,
    showNsfw: Boolean,
    onOpenAnimeExtensions: () -> Unit,
    onOpenMangaExtensions: () -> Unit,
) {
    val colors = CinematicTheme.colors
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
                DiscoveryStatusPill(
                    text = formatInstalledExtensionsSummary(animeCount, mangaCount),
                    highlighted = animeCount > 0 || mangaCount > 0,
                )
                DiscoveryStatusPill(
                    text = formatNsfwStatusLabel(showNsfw),
                    highlighted = showNsfw,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DiscoveryQuickActionChip(
                    label = "Anime Extensions",
                    icon = Icons.Outlined.VideoLibrary,
                    onClick = onOpenAnimeExtensions,
                    modifier = Modifier.weight(1f),
                )
                DiscoveryQuickActionChip(
                    label = "Manga Extensions",
                    icon = Icons.Outlined.Book,
                    onClick = onOpenMangaExtensions,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun DiscoveryStatusPill(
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
private fun DiscoveryQuickActionChip(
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
private fun DiscoverySectionLabel(title: String) {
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
private fun DiscoverySwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = CinematicTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = colors.textSecondary,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CinematicTokens.BodyLargeStyle.copy(
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary,
                ),
            )
            Text(
                text = subtitle,
                style = CinematicTokens.BodySmallStyle.copy(color = colors.textSecondary),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = cinematicSwitchColors(),
        )
    }
}
